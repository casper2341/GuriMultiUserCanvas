package com.guri.feature.room.lobby

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guri.core.common.di.ApplicationScope
import com.guri.core.common.game.GuessGame
import com.guri.core.data.repository.GameRepository
import com.guri.core.data.repository.ModerationRepository
import com.guri.core.data.repository.RoomRepository
import com.guri.core.data.repository.UserRepository
import com.guri.core.model.BlockedUser
import com.guri.core.model.DrawRoom
import com.guri.core.model.GameState
import com.guri.core.model.Participant
import com.guri.core.model.Report
import com.guri.core.model.Result
import com.guri.core.ui.components.ModerationMessages
import com.guri.core.ui.components.ModerationNotice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RoomLobbyUiState(
    val room: DrawRoom? = null,
    val participants: List<Participant> = emptyList(),
    val currentUserId: String = "",
    val isAdmin: Boolean = false,
    val isLoading: Boolean = true,
    val wasKicked: Boolean = false,
    val roomEnded: Boolean = false,
    val blockedUserIds: Set<String> = emptySet(),
    val moderationNotice: ModerationNotice? = null,
    /** A "Guess the drawing" game is being played on the canvas. */
    val isGameRunning: Boolean = false,
    val isStartingGame: Boolean = false,
    /** One-shot: a game just started, so go to the canvas to play. */
    val enterCanvasForGame: Boolean = false,
    val errorMessage: String? = null
) {
    val canStartGame: Boolean
        get() = isAdmin && room != null && participants.size >= GuessGame.MIN_PLAYERS && !isStartingGame
}

@HiltViewModel
class RoomLobbyViewModel @Inject constructor(
    private val roomRepository: RoomRepository,
    private val userRepository: UserRepository,
    private val moderationRepository: ModerationRepository,
    private val gameRepository: GameRepository,
    @ApplicationScope private val applicationScope: CoroutineScope,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val roomId: String = checkNotNull(savedStateHandle["roomId"])

    private val _uiState = MutableStateFlow(RoomLobbyUiState())
    val uiState: StateFlow<RoomLobbyUiState> = _uiState.asStateFlow()

    // Only a user who has been seen in the participant list can be "kicked". Right after a
    // (re)join, the first snapshot can come from the local cache, which may still be missing
    // this user; treating that as a kick bounced rejoining users straight back home.
    private var hasBeenPresent = false

    // Names of blocked users, for the "Unblocked …" message after they've left the room.
    // Declared above init on purpose: init starts collecting the block list, and a property
    // declared below init would be reset to empty once init has run.
    private var blockedNames: Map<String, String> = emptyMap()

    // The game, if any, that was already there when the lobby opened: only a game that starts
    // after that sends everyone to the canvas.
    private var gameSeen = false
    private var knownGameId: String? = null
    private var serverTimeOffset = 0L

    init {
        viewModelScope.launch { gameRepository.observeServerTimeOffset().collect { serverTimeOffset = it } }
        viewModelScope.launch {
            gameRepository.observeGame(roomId).collect { result ->
                if (result is Result.Success) onGameChanged(result.data)
            }
        }
        viewModelScope.launch {
            val userResult = userRepository.getCurrentUser()
            val userId = (userResult as? Result.Success)?.data?.id.orEmpty()
            _uiState.value = _uiState.value.copy(currentUserId = userId)
            observeBlockedUsers(userId)

            combine(
                roomRepository.observeRoom(roomId),
                roomRepository.observeParticipants(roomId)
            ) { roomResult, participantsResult ->
                roomResult to participantsResult
            }.collect { (roomResult, participantsResult) ->
                val room = (roomResult as? Result.Success)?.data
                val participants = (participantsResult as? Result.Success)?.data.orEmpty()
                val participantsLoaded = participantsResult is Result.Success
                val stillPresent = participants.any { it.userId == userId }
                if (stillPresent) hasBeenPresent = true

                _uiState.value = _uiState.value.copy(
                    room = room,
                    participants = participants,
                    isAdmin = room?.creatorId == userId,
                    isLoading = false,
                    wasKicked = participantsLoaded && hasBeenPresent && !stillPresent,
                    roomEnded = room != null && !room.isActive
                )
            }
        }
    }

    /**
     * Leave the room (for the creator this ends it). Runs in [applicationScope] because the
     * caller navigates away immediately, which cancels [viewModelScope].
     */
    fun leaveRoom() {
        val userId = _uiState.value.currentUserId
        if (userId.isBlank()) return
        applicationScope.launch { roomRepository.leaveRoom(roomId, userId) }
    }

    fun toggleLock() {
        val room = _uiState.value.room ?: return
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            roomRepository.setRoomLocked(room.id, !room.isLocked)
        }
    }

    fun kick(participantId: String) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            roomRepository.kickParticipant(roomId, participantId)
        }
    }

    /**
     * The host starts "Guess the drawing" with everyone here, in the order they joined. Everyone
     * in the lobby is taken to the canvas, the host too.
     */
    fun startGame(rounds: Int) {
        val state = _uiState.value
        if (!state.canStartGame) return
        val players = state.participants.sortedBy { it.joinedAt }.map { it.userId to it.userName }
        val safeRounds = rounds.coerceIn(GuessGame.ROUND_CHOICES.first(), GuessGame.ROUND_CHOICES.last())
        val game = GuessGame.newGame(players, safeRounds, System.currentTimeMillis() + serverTimeOffset)
        _uiState.value = state.copy(isStartingGame = true)
        viewModelScope.launch {
            val result = gameRepository.startGame(roomId, game)
            _uiState.value = _uiState.value.copy(
                isStartingGame = false,
                errorMessage = (result as? Result.Error)?.let { "Couldn't start the game. Check your connection and try again." }
            )
        }
    }

    fun onEnteredCanvasForGame() {
        _uiState.value = _uiState.value.copy(enterCanvasForGame = false)
    }

    fun consumeError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    private fun onGameChanged(game: GameState?) {
        val running = game != null && game.status != GameState.Status.FINISHED
        val isNew = running && gameSeen && game?.gameId != knownGameId
        gameSeen = true
        knownGameId = game?.gameId
        _uiState.value = _uiState.value.copy(
            isGameRunning = running,
            enterCanvasForGame = _uiState.value.enterCanvasForGame || isNew
        )
    }

    private fun onBlockedUsersChanged(blockedUserIds: Set<String>) {
        _uiState.value = _uiState.value.copy(blockedUserIds = blockedUserIds)
    }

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
