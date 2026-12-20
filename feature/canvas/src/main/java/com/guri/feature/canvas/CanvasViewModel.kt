package com.guri.feature.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guri.core.common.AppConstants
import com.guri.core.common.RoomInvite
import com.guri.core.common.di.ApplicationScope
import com.guri.core.data.repository.CanvasRepository
import com.guri.core.data.repository.ModerationRepository
import com.guri.core.data.repository.RoomRepository
import com.guri.core.data.repository.UserRepository
import com.guri.core.model.BlockedUser
import com.guri.core.model.CanvasState
import com.guri.core.model.ChatMessage
import com.guri.core.model.CursorPosition
import com.guri.core.model.DrawAction
import com.guri.core.model.DrawPath
import com.guri.core.model.DrawRoom
import com.guri.core.model.Participant
import com.guri.core.model.Report
import com.guri.core.model.Result
import com.guri.core.ui.components.ModerationMessages
import com.guri.core.ui.components.ModerationNotice
import com.guri.feature.canvas.export.CanvasImageRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CanvasUiState(
    val currentUserId: String = "",
    val currentUserName: String = "",
    val room: DrawRoom? = null,
    val participants: List<Participant> = emptyList(),
    val isAdmin: Boolean = false,
    val paths: List<DrawPath> = emptyList(),
    val isLocked: Boolean = false,
    val cursorPositions: List<CursorPosition> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val currentTool: DrawPath.ToolType = DrawPath.ToolType.PEN,
    val currentColor: Long = AppConstants.DEFAULT_COLORS[0],
    val currentStrokeWidth: Float = AppConstants.DEFAULT_STROKE_WIDTH,
    val pendingTextOffset: Offset? = null,
    val canvasSizePx: IntSize = IntSize.Zero,
    val isSavingImage: Boolean = false,
    val savedImageUrl: String? = null,
    val isPreparingShare: Boolean = false,
    /** One-shot: a rendered drawing for the screen to hand to the share sheet. */
    val imageToShare: SharedImage? = null,
    val showClearConfirmation: Boolean = false,
    val errorMessage: String? = null,
    val wasKickedOrEnded: Boolean = false,
    val blockedUserIds: Set<String> = emptySet(),
    val moderationNotice: ModerationNotice? = null
)

/** A rendered drawing ready to share. A plain class (not data): compared by identity, so each share is new. */
class SharedImage(val png: ByteArray, val message: String)

private data class CanvasCombinedSnapshot(
    val canvasStateResult: Result<CanvasState>,
    val cursorsResult: Result<List<CursorPosition>>,
    val chatResult: Result<List<ChatMessage>>,
    val participantsResult: Result<List<Participant>>,
    val roomResult: Result<DrawRoom>
)

@HiltViewModel
class CanvasViewModel @Inject constructor(
    private val canvasRepository: CanvasRepository,
    private val roomRepository: RoomRepository,
    private val userRepository: UserRepository,
    private val moderationRepository: ModerationRepository,
    private val imageRenderer: CanvasImageRenderer,
    @ApplicationScope private val applicationScope: CoroutineScope,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val roomId: String = checkNotNull(savedStateHandle["roomId"])

    private val _uiState = MutableStateFlow(CanvasUiState())
    val uiState: StateFlow<CanvasUiState> = _uiState.asStateFlow()

    // See RoomLobbyViewModel: absence only means "kicked" once we've been seen present,
    // so a stale cached participant list right after joining doesn't eject the user.
    private var hasBeenPresent = false

    // Names of blocked users, for the "Unblocked …" message after they've left the room.
    // Declared above init on purpose: init starts collecting the block list, and a property
    // declared below init would be reset to empty once init has run.
    private var blockedNames: Map<String, String> = emptyMap()

    // Everything as received, before hiding blocked users, so unblocking shows it again at once.
    private var allPaths: List<DrawPath> = emptyList()
    private var allCursors: List<CursorPosition> = emptyList()
    private var allChat: List<ChatMessage> = emptyList()

    private var lastCursorSentAt = 0L
    private val cursorThrottleMs = 80L

    init {
        viewModelScope.launch {
            val user = (userRepository.getCurrentUser() as? Result.Success)?.data
            _uiState.value = _uiState.value.copy(
                currentUserId = user?.id.orEmpty(),
                currentUserName = user?.name.orEmpty()
            )
            observeBlockedUsers(user?.id.orEmpty())

            combine(
                canvasRepository.observeCanvasState(roomId),
                canvasRepository.observeCursorPositions(roomId),
                canvasRepository.observeChatMessages(roomId),
                roomRepository.observeParticipants(roomId),
                roomRepository.observeRoom(roomId)
            ) { canvasStateResult, cursorsResult, chatResult, participantsResult, roomResult ->
                CanvasCombinedSnapshot(canvasStateResult, cursorsResult, chatResult, participantsResult, roomResult)
            }.collect { snapshot ->
                val canvasState = (snapshot.canvasStateResult as? Result.Success)?.data
                val cursors = (snapshot.cursorsResult as? Result.Success)?.data.orEmpty()
                val chat = (snapshot.chatResult as? Result.Success)?.data.orEmpty()
                val participants = (snapshot.participantsResult as? Result.Success)?.data.orEmpty()
                val room = (snapshot.roomResult as? Result.Success)?.data
                val userId = _uiState.value.currentUserId
                val participantsLoaded = snapshot.participantsResult is Result.Success
                val stillPresent = participants.any { it.userId == userId }
                if (stillPresent) hasBeenPresent = true
                val wasKicked = participantsLoaded && hasBeenPresent && !stillPresent
                // Only show cursors of users still in the room. This hides a cursor as soon as
                // its owner leaves or is kicked, even if their cursor node is still in the
                // database (a kicked user's node can't be deleted by anyone else). If the
                // participant list failed to load, fall back to showing every cursor.
                val participantIds = participants.map { it.userId }.toSet()
                val visibleCursors = cursors.filter {
                    it.userId != userId && (!participantsLoaded || it.userId in participantIds)
                }

                allPaths = canvasState?.paths.orEmpty()
                allCursors = visibleCursors
                allChat = chat
                val blocked = _uiState.value.blockedUserIds
                _uiState.value = _uiState.value.copy(
                    paths = allPaths.withoutBlocked(blocked) { it.userId },
                    isLocked = canvasState?.isLocked ?: false,
                    cursorPositions = allCursors.withoutBlocked(blocked) { it.userId },
                    chatMessages = allChat.withoutBlocked(blocked) { it.userId },
                    participants = participants,
                    room = room,
                    isAdmin = room?.creatorId == userId,
                    wasKickedOrEnded = wasKicked || (room != null && !room.isActive)
                )
            }
        }
    }

    fun selectTool(tool: DrawPath.ToolType) {
        _uiState.value = _uiState.value.copy(currentTool = tool)
    }

    fun selectColor(color: Long) {
        _uiState.value = _uiState.value.copy(currentColor = color)
    }

    fun selectStrokeWidth(width: Float) {
        _uiState.value = _uiState.value.copy(currentStrokeWidth = width)
    }

    fun onPathDrawn(points: List<DrawPath.Point>) {
        val state = _uiState.value
        val path = DrawPath(
            roomId = roomId,
            userId = state.currentUserId,
            userName = state.currentUserName,
            color = state.currentColor.toInt(),
            strokeWidth = state.currentStrokeWidth,
            points = points,
            toolType = state.currentTool
        )
        addPathAndRecordAction(path)
    }

    fun onTextRequested(offset: Offset) {
        _uiState.value = _uiState.value.copy(pendingTextOffset = offset)
    }

    fun onTextCancelled() {
        _uiState.value = _uiState.value.copy(pendingTextOffset = null)
    }

    fun onTextConfirmed(text: String) {
        val offset = _uiState.value.pendingTextOffset
        _uiState.value = _uiState.value.copy(pendingTextOffset = null)
        if (offset == null || text.isBlank()) return

        val state = _uiState.value
        val path = DrawPath(
            roomId = roomId,
            userId = state.currentUserId,
            userName = state.currentUserName,
            color = state.currentColor.toInt(),
            strokeWidth = state.currentStrokeWidth,
            points = listOf(DrawPath.Point(offset.x, offset.y)),
            toolType = DrawPath.ToolType.TEXT,
            text = text
        )
        addPathAndRecordAction(path)
    }

    private fun addPathAndRecordAction(path: DrawPath) {
        viewModelScope.launch {
            when (val result = canvasRepository.addPath(path)) {
                is Result.Success -> canvasRepository.recordAction(
                    DrawAction(
                        roomId = roomId,
                        userId = path.userId,
                        pathId = result.data.id,
                        actionType = DrawAction.ActionType.ADD
                    )
                )
                is Result.Error -> _uiState.value = _uiState.value.copy(errorMessage = result.exception.message)
                Result.Loading -> Unit
            }
        }
    }

    fun onCursorMoved(x: Float, y: Float) {
        val now = System.currentTimeMillis()
        if (now - lastCursorSentAt < cursorThrottleMs) return
        lastCursorSentAt = now

        val state = _uiState.value
        if (state.currentUserId.isBlank()) return
        viewModelScope.launch {
            canvasRepository.updateCursorPosition(
                CursorPosition(
                    roomId = roomId,
                    userId = state.currentUserId,
                    userName = state.currentUserName,
                    x = x,
                    y = y,
                    color = state.currentColor.toInt(),
                    visible = true
                )
            )
        }
    }

    fun undo() {
        val userId = _uiState.value.currentUserId
        if (userId.isBlank()) return
        viewModelScope.launch { canvasRepository.undoAction(roomId, userId) }
    }

    fun redo() {
        val userId = _uiState.value.currentUserId
        if (userId.isBlank()) return
        viewModelScope.launch { canvasRepository.redoAction(roomId, userId) }
    }

    fun requestClearCanvas() {
        _uiState.value = _uiState.value.copy(showClearConfirmation = true)
    }

    fun cancelClearCanvas() {
        _uiState.value = _uiState.value.copy(showClearConfirmation = false)
    }

    fun confirmClearCanvas() {
        _uiState.value = _uiState.value.copy(showClearConfirmation = false)
        viewModelScope.launch { canvasRepository.clearCanvas(roomId) }
    }

    fun toggleLock() {
        if (!_uiState.value.isAdmin) return
        val locked = _uiState.value.isLocked
        viewModelScope.launch { roomRepository.setRoomLocked(roomId, !locked) }
    }

    fun kick(participantId: String) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch { roomRepository.kickParticipant(roomId, participantId) }
    }

    /**
     * Leave the room (for the creator this ends it). Runs in [applicationScope] because the
     * caller navigates away immediately, which cancels [viewModelScope] and used to drop the
     * request before it reached Firebase.
     */
    fun leaveRoom() {
        val userId = _uiState.value.currentUserId
        if (userId.isBlank()) return
        applicationScope.launch { roomRepository.leaveRoom(roomId, userId) }
    }

    /**
     * The canvas screen is gone for good (left, kicked, or room ended): take our cursor off
     * everyone else's canvas. Uses [applicationScope] since [viewModelScope] is already cancelled.
     */
    override fun onCleared() {
        val userId = _uiState.value.currentUserId
        if (userId.isNotBlank()) {
            applicationScope.launch { canvasRepository.removeCursorPosition(roomId, userId) }
        }
        super.onCleared()
    }

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val state = _uiState.value
        viewModelScope.launch {
            canvasRepository.addChatMessage(
                ChatMessage(
                    roomId = roomId,
                    userId = state.currentUserId,
                    userName = state.currentUserName,
                    message = trimmed
                )
            )
        }
    }

    fun onCanvasSizeChanged(size: IntSize) {
        _uiState.value = _uiState.value.copy(canvasSizePx = size)
    }

    fun saveCanvasImage() {
        val state = _uiState.value
        if (state.isSavingImage || !state.canvasSizePx.hasArea()) return

        _uiState.value = state.copy(isSavingImage = true)
        viewModelScope.launch {
            val bytes = renderVisibleCanvas(state)
            when (val result = canvasRepository.saveCanvasImage(roomId, bytes)) {
                is Result.Success -> _uiState.value = _uiState.value.copy(
                    isSavingImage = false,
                    savedImageUrl = result.data
                )
                is Result.Error -> _uiState.value = _uiState.value.copy(
                    isSavingImage = false,
                    errorMessage = result.exception.message
                )
                Result.Loading -> _uiState.value = _uiState.value.copy(isSavingImage = false)
            }
        }
    }

    /** Render the drawing as it looks to this user and hand it to the screen for the share sheet. */
    fun shareCanvasImage() {
        val state = _uiState.value
        if (state.isPreparingShare || !state.canvasSizePx.hasArea()) return

        _uiState.value = state.copy(isPreparingShare = true)
        viewModelScope.launch {
            val bytes = renderVisibleCanvas(state)
            _uiState.value = _uiState.value.copy(
                isPreparingShare = false,
                imageToShare = SharedImage(bytes, shareMessage(state.room))
            )
        }
    }

    fun consumeImageToShare() {
        _uiState.value = _uiState.value.copy(imageToShare = null)
    }

    private suspend fun renderVisibleCanvas(state: CanvasUiState): ByteArray =
        imageRenderer.renderPng(state.paths, state.canvasSizePx.width, state.canvasSizePx.height)

    private fun IntSize.hasArea() = width > 0 && height > 0

    fun consumeSavedImageUrl() {
        _uiState.value = _uiState.value.copy(savedImageUrl = null)
    }

    fun consumeError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    /** A blocked user's strokes, cursor and messages are hidden for this user only. */
    private fun onBlockedUsersChanged(blockedUserIds: Set<String>) {
        _uiState.value = _uiState.value.copy(
            blockedUserIds = blockedUserIds,
            paths = allPaths.withoutBlocked(blockedUserIds) { it.userId },
            cursorPositions = allCursors.withoutBlocked(blockedUserIds) { it.userId },
            chatMessages = allChat.withoutBlocked(blockedUserIds) { it.userId }
        )
    }

    private inline fun <T> List<T>.withoutBlocked(blocked: Set<String>, userId: (T) -> String): List<T> =
        if (blocked.isEmpty()) this else filterNot { userId(it) in blocked }

    // --- Reporting and blocking ---

    private fun observeBlockedUsers(userId: String) {
        if (userId.isBlank()) return
        viewModelScope.launch {
            moderationRepository.observeBlockedUsers(userId).collect { result ->
                // A failed read (offline, or rules not yet published) keeps the last known list.
                val blocked = (result as? Result.Success)?.data ?: return@collect
                blockedNames = blocked.associate { it.userId to it.userName }
                onBlockedUsersChanged(blocked.map { it.userId }.toSet())
            }
        }
    }

    /**
     * Report [userId] for the project owner to review, and optionally block them too.
     * [messageId]/[messageText] are set when a chat message is being reported.
     */
    fun reportUser(
        userId: String,
        userName: String,
        reason: Report.Reason,
        details: String,
        alsoBlock: Boolean,
        messageId: String? = null,
        messageText: String? = null
    ) {
        val reporterId = _uiState.value.currentUserId
        if (reporterId.isBlank() || userId.isBlank() || userId == reporterId) return
        viewModelScope.launch {
            val report = Report(
                reporterId = reporterId,
                reportedUserId = userId,
                reportedUserName = userName,
                roomId = roomId,
                reason = reason,
                details = details,
                messageId = messageId,
                messageText = messageText
            )
            if (moderationRepository.submitReport(report) !is Result.Success) {
                showModerationNotice(ModerationNotice(ModerationMessages.REPORT_FAILED))
                return@launch
            }
            val blocked = alsoBlock &&
                moderationRepository.blockUser(reporterId, BlockedUser(userId, userName)) is Result.Success
            showModerationNotice(ModerationNotice(ModerationMessages.reported(userName, blocked)))
        }
    }

    fun blockUser(userId: String, userName: String) {
        val ownerId = _uiState.value.currentUserId
        if (ownerId.isBlank() || userId.isBlank() || userId == ownerId) return
        viewModelScope.launch {
            val notice = if (moderationRepository.blockUser(ownerId, BlockedUser(userId, userName)) is Result.Success) {
                ModerationNotice(ModerationMessages.blocked(userName), undoBlockUserId = userId)
            } else {
                ModerationNotice(ModerationMessages.blockFailed(userName))
            }
            showModerationNotice(notice)
        }
    }

    fun unblockUser(userId: String) {
        val ownerId = _uiState.value.currentUserId
        if (ownerId.isBlank() || userId.isBlank()) return
        val userName = blockedNames[userId]
            ?: _uiState.value.participants.firstOrNull { it.userId == userId }?.userName
            ?: "them"
        viewModelScope.launch {
            val message = if (moderationRepository.unblockUser(ownerId, userId) is Result.Success) {
                ModerationMessages.unblocked(userName)
            } else {
                ModerationMessages.unblockFailed(userName)
            }
            showModerationNotice(ModerationNotice(message))
        }
    }

    private fun showModerationNotice(notice: ModerationNotice) {
        _uiState.value = _uiState.value.copy(moderationNotice = notice)
    }

    fun consumeModerationNotice() {
        _uiState.value = _uiState.value.copy(moderationNotice = null)
    }
}

/** The text sent along with a shared drawing, with an invite link while the room is still open. */
internal fun shareMessage(room: DrawRoom?): String {
    val name = room?.name
    val caption = if (name.isNullOrBlank()) "Look what we drew on Guri Canvas!"
    else "Look what we drew in \u201C$name\u201D on Guri Canvas!"
    val code = room?.code?.takeIf { room.isActive && RoomInvite.codeFrom(it) != null }
    return if (code == null) caption else "$caption Join in: ${RoomInvite.link(code)}"
}
