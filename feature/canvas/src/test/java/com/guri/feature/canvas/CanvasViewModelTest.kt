package com.guri.feature.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.SavedStateHandle
import com.guri.core.common.AppConstants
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
import com.guri.core.testing.FakeCanvasRepository
import com.guri.core.testing.FakeModerationRepository
import com.guri.core.testing.FakeRoomRepository
import com.guri.core.testing.FakeUserRepository
import com.guri.core.testing.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CanvasViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val canvasRepository = FakeCanvasRepository()
    private val roomRepository = FakeRoomRepository()
    private val userRepository = FakeUserRepository() // signed in as "me" / "Me"
    private val moderationRepository = FakeModerationRepository()
    private val imageRenderer = FakeCanvasImageRenderer()

    private val me = Participant(userId = "me", roomId = "r1")
    private val other = Participant(userId = "other", roomId = "r1")

    // Created inside each test, after the rule has replaced Dispatchers.Main: init starts collecting.
    private fun createViewModel() = CanvasViewModel(
        canvasRepository,
        roomRepository,
        userRepository,
        moderationRepository,
        imageRenderer,
        CoroutineScope(mainDispatcherRule.testDispatcher),
        SavedStateHandle(mapOf("roomId" to "r1"))
    )

    private fun cursor(userId: String) = CursorPosition(roomId = "r1", userId = userId, x = 1f, y = 2f)

    // ---- Live state ----

    @Test
    fun mirrorsCanvasChatAndRoom() {
        val path = DrawPath(id = "p1", roomId = "r1", userId = "other")
        val message = ChatMessage(id = "m1", roomId = "r1", message = "hi")
        canvasRepository.canvasState.value = Result.success(CanvasState(paths = listOf(path), isLocked = true))
        canvasRepository.chat.value = Result.success(listOf(message))
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", name = "Sketch", creatorId = "other"))
        roomRepository.participants.value = Result.success(listOf(me, other))

        val state = createViewModel().uiState.value

        assertEquals("me", state.currentUserId)
        assertEquals(listOf(path), state.paths)
        assertTrue(state.isLocked)
        assertEquals(listOf(message), state.chatMessages)
        assertEquals("Sketch", state.room?.name)
        assertFalse(state.isAdmin)
    }

    @Test
    fun creator_isAdmin() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "me"))

        assertTrue(createViewModel().uiState.value.isAdmin)
    }

    // ---- Cursors ----

    @Test
    fun cursors_hideMyOwnCursor() {
        roomRepository.participants.value = Result.success(listOf(me, other))
        canvasRepository.cursors.value = Result.success(listOf(cursor("me"), cursor("other")))

        val cursors = createViewModel().uiState.value.cursorPositions

        assertEquals(listOf("other"), cursors.map { it.userId })
    }

    @Test
    fun cursors_ofUsersWhoLeftOrWereKicked_areHidden() {
        roomRepository.participants.value = Result.success(listOf(me, other))
        canvasRepository.cursors.value = Result.success(listOf(cursor("other"), cursor("gone")))
        val viewModel = createViewModel()
        assertEquals(listOf("other"), viewModel.uiState.value.cursorPositions.map { it.userId })

        // "other" leaves, but their cursor node is still in the database.
        roomRepository.participants.value = Result.success(listOf(me))

        assertTrue(viewModel.uiState.value.cursorPositions.isEmpty())
    }

    @Test
    fun cursors_whenParticipantsFailToLoad_showEveryoneElse() {
        roomRepository.participants.value = Result.error(IllegalStateException("offline"))
        canvasRepository.cursors.value = Result.success(listOf(cursor("me"), cursor("other")))

        val cursors = createViewModel().uiState.value.cursorPositions

        assertEquals(listOf("other"), cursors.map { it.userId })
    }

    @Test
    fun onCursorMoved_sendsMyPositionAndColor() {
        val viewModel = createViewModel()
        viewModel.selectColor(AppConstants.DEFAULT_COLORS[2])

        viewModel.onCursorMoved(10f, 20f)

        val sent = canvasRepository.cursorUpdates.single()
        assertEquals("r1", sent.roomId)
        assertEquals("me", sent.userId)
        assertEquals("Me", sent.userName)
        assertEquals(10f, sent.x)
        assertEquals(20f, sent.y)
        assertEquals(AppConstants.DEFAULT_COLORS[2].toInt(), sent.color)
    }

    @Test
    fun onCursorMoved_isThrottled() {
        val viewModel = createViewModel()

        viewModel.onCursorMoved(1f, 1f)
        viewModel.onCursorMoved(2f, 2f) // well within the 80 ms throttle window

        assertEquals(1, canvasRepository.cursorUpdates.size)
    }

    @Test
    fun clearingTheViewModel_removesMyCursor() {
        val viewModel = createViewModel()

        clear(viewModel)

        assertEquals(listOf("r1" to "me"), canvasRepository.removedCursors)
    }

    // ---- Kicked / ended ----

    @Test
    fun staleListWithoutMeRightAfterJoining_isNotAKick() {
        roomRepository.participants.value = Result.success(listOf(other))

        assertFalse(createViewModel().uiState.value.wasKickedOrEnded)
    }

    @Test
    fun disappearingAfterBeingSeen_isAKick() {
        roomRepository.participants.value = Result.success(listOf(me, other))
        val viewModel = createViewModel()

        roomRepository.participants.value = Result.success(listOf(other))

        assertTrue(viewModel.uiState.value.wasKickedOrEnded)
    }

    @Test
    fun roomEnding_isReported() {
        roomRepository.participants.value = Result.success(listOf(me))
        val viewModel = createViewModel()

        roomRepository.room.value = Result.success(DrawRoom(id = "r1", isActive = false))

        assertTrue(viewModel.uiState.value.wasKickedOrEnded)
    }

    // ---- Drawing ----

    @Test
    fun onPathDrawn_savesPathWithCurrentToolAndRecordsAnAddAction() {
        val viewModel = createViewModel()
        viewModel.selectTool(DrawPath.ToolType.MARKER)
        viewModel.selectColor(AppConstants.DEFAULT_COLORS[1])
        viewModel.selectStrokeWidth(15f)
        val points = listOf(DrawPath.Point(0f, 0f), DrawPath.Point(5f, 5f))

        viewModel.onPathDrawn(points)

        val path = canvasRepository.addedPaths.single()
        assertEquals("r1", path.roomId)
        assertEquals("me", path.userId)
        assertEquals(DrawPath.ToolType.MARKER, path.toolType)
        assertEquals(AppConstants.DEFAULT_COLORS[1].toInt(), path.color)
        assertEquals(15f, path.strokeWidth)
        assertEquals(points, path.points)

        val action = canvasRepository.recordedActions.single()
        assertEquals(path.id, action.pathId)
        assertEquals("me", action.userId)
        assertEquals(DrawAction.ActionType.ADD, action.actionType)
    }

    @Test
    fun onPathDrawn_failure_showsErrorAndRecordsNoAction() {
        canvasRepository.addPathError = IllegalStateException("Permission denied")
        val viewModel = createViewModel()

        viewModel.onPathDrawn(listOf(DrawPath.Point(0f, 0f)))

        assertEquals("Permission denied", viewModel.uiState.value.errorMessage)
        assertTrue(canvasRepository.recordedActions.isEmpty())

        viewModel.consumeError()
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun text_confirmed_addsATextPathAtTheTappedSpot() {
        val viewModel = createViewModel()
        viewModel.onTextRequested(Offset(30f, 40f))
        assertEquals(Offset(30f, 40f), viewModel.uiState.value.pendingTextOffset)

        viewModel.onTextConfirmed("Hello")

        val path = canvasRepository.addedPaths.single()
        assertEquals(DrawPath.ToolType.TEXT, path.toolType)
        assertEquals("Hello", path.text)
        assertEquals(listOf(DrawPath.Point(30f, 40f)), path.points)
        assertNull(viewModel.uiState.value.pendingTextOffset)
    }

    @Test
    fun text_blankOrCancelled_addsNothing() {
        val viewModel = createViewModel()
        viewModel.onTextRequested(Offset(1f, 1f))
        viewModel.onTextConfirmed("   ")
        viewModel.onTextRequested(Offset(1f, 1f))
        viewModel.onTextCancelled()

        assertTrue(canvasRepository.addedPaths.isEmpty())
        assertNull(viewModel.uiState.value.pendingTextOffset)
    }

    @Test
    fun undoAndRedo_actForTheCurrentUser() {
        val viewModel = createViewModel()

        viewModel.undo()
        viewModel.redo()

        assertEquals(listOf("r1" to "me"), canvasRepository.undoCalls)
        assertEquals(listOf("r1" to "me"), canvasRepository.redoCalls)
    }

    @Test
    fun clearCanvas_needsConfirmation() {
        val viewModel = createViewModel()

        viewModel.requestClearCanvas()
        assertTrue(viewModel.uiState.value.showClearConfirmation)
        assertTrue(canvasRepository.clearedRooms.isEmpty())

        viewModel.confirmClearCanvas()
        assertFalse(viewModel.uiState.value.showClearConfirmation)
        assertEquals(listOf("r1"), canvasRepository.clearedRooms)
    }

    @Test
    fun clearCanvas_cancelled_clearsNothing() {
        val viewModel = createViewModel()

        viewModel.requestClearCanvas()
        viewModel.cancelClearCanvas()

        assertFalse(viewModel.uiState.value.showClearConfirmation)
        assertTrue(canvasRepository.clearedRooms.isEmpty())
    }

    // ---- Chat ----

    @Test
    fun sendChatMessage_trimsAndSendsAsMe() {
        val viewModel = createViewModel()

        viewModel.sendChatMessage("  hello there  ")

        val sent = canvasRepository.sentMessages.single()
        assertEquals("hello there", sent.message)
        assertEquals("r1", sent.roomId)
        assertEquals("me", sent.userId)
        assertEquals("Me", sent.userName)
    }

    @Test
    fun sendChatMessage_blank_sendsNothing() {
        createViewModel().sendChatMessage("   ")

        assertTrue(canvasRepository.sentMessages.isEmpty())
    }

    // ---- Room controls ----

    @Test
    fun leaveRoom_leavesAsTheCurrentUser() {
        val viewModel = createViewModel()

        viewModel.leaveRoom()

        assertEquals(listOf("r1" to "me"), roomRepository.leaveCalls)
    }

    @Test
    fun toggleLock_byAdmin_flipsTheCanvasLock() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "me"))
        canvasRepository.canvasState.value = Result.success(CanvasState(isLocked = true))
        val viewModel = createViewModel()

        viewModel.toggleLock()

        assertEquals(listOf("r1" to false), roomRepository.lockCalls)
    }

    @Test
    fun adminActions_byNonAdmin_doNothing() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "other"))
        val viewModel = createViewModel()

        viewModel.toggleLock()
        viewModel.kick("other")

        assertTrue(roomRepository.lockCalls.isEmpty())
        assertTrue(roomRepository.kickCalls.isEmpty())
    }

    @Test
    fun kick_byAdmin_kicksThatParticipant() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "me"))
        val viewModel = createViewModel()

        viewModel.kick("other")

        assertEquals(listOf("r1" to "other"), roomRepository.kickCalls)
    }

    /**
     * Runs [CanvasViewModel.onCleared], as the framework does when the canvas screen leaves the
     * back stack. It's protected and the public way in (ViewModelStore.put) is restricted API
     * whose visibility changed between lifecycle versions, so call it reflectively.
     */
    // ---- Blocking hides a person for me only ----

    @Test
    fun blockedUser_strokesCursorAndMessages_areHidden() {
        val mine = DrawPath(id = "p1", roomId = "r1", userId = "me")
        val theirs = DrawPath(id = "p2", roomId = "r1", userId = "other")
        val myMessage = ChatMessage(id = "m1", roomId = "r1", userId = "me", message = "hi")
        val theirMessage = ChatMessage(id = "m2", roomId = "r1", userId = "other", message = "rude")
        canvasRepository.canvasState.value = Result.success(CanvasState(paths = listOf(mine, theirs)))
        canvasRepository.cursors.value = Result.success(listOf(cursor("other")))
        canvasRepository.chat.value = Result.success(listOf(myMessage, theirMessage))
        roomRepository.participants.value = Result.success(listOf(me, other))
        moderationRepository.blockedUsers.value = Result.success(listOf(BlockedUser("other", "Ana")))

        val state = createViewModel().uiState.value

        assertEquals(listOf(mine), state.paths)
        assertTrue(state.cursorPositions.isEmpty())
        assertEquals(listOf(myMessage), state.chatMessages)
        assertEquals(setOf("other"), state.blockedUserIds)
    }

    @Test
    fun blockingAndUnblocking_hidesAndRestoresAtOnce() {
        val theirs = DrawPath(id = "p2", roomId = "r1", userId = "other")
        val theirMessage = ChatMessage(id = "m2", roomId = "r1", userId = "other", message = "hi")
        canvasRepository.canvasState.value = Result.success(CanvasState(paths = listOf(theirs)))
        canvasRepository.chat.value = Result.success(listOf(theirMessage))
        roomRepository.participants.value = Result.success(listOf(me, other))
        val viewModel = createViewModel()

        viewModel.blockUser("other", "Ana")
        assertTrue(viewModel.uiState.value.paths.isEmpty())
        assertTrue(viewModel.uiState.value.chatMessages.isEmpty())

        viewModel.unblockUser("other")
        assertEquals(listOf(theirs), viewModel.uiState.value.paths)
        assertEquals(listOf(theirMessage), viewModel.uiState.value.chatMessages)
    }

    @Test
    fun newStrokesFromABlockedUser_stayHidden() {
        moderationRepository.blockedUsers.value = Result.success(listOf(BlockedUser("other", "Ana")))
        val viewModel = createViewModel()

        canvasRepository.canvasState.value =
            Result.success(CanvasState(paths = listOf(DrawPath(id = "p9", roomId = "r1", userId = "other"))))

        assertTrue(viewModel.uiState.value.paths.isEmpty())
    }

    @Test
    fun reportingAMessage_includesTheMessage() {
        val viewModel = createViewModel()

        viewModel.reportUser(
            userId = "other",
            userName = "Ana",
            reason = Report.Reason.INAPPROPRIATE_MESSAGE,
            details = "",
            alsoBlock = false,
            messageId = "m2",
            messageText = "rude"
        )

        val report = moderationRepository.submittedReports.single()
        assertEquals("r1", report.roomId)
        assertEquals("m2", report.messageId)
        assertEquals("rude", report.messageText)
        assertEquals(Report.Reason.INAPPROPRIATE_MESSAGE, report.reason)
    }

    @Test
    fun blockUser_offersUndo() {
        val viewModel = createViewModel()

        viewModel.blockUser("other", "Ana")

        assertEquals("other", viewModel.uiState.value.moderationNotice?.undoBlockUserId)
    }

    // ---- Saving and sharing the drawing ----

    @Test
    fun shareCanvasImage_rendersWhatIsVisibleAndOffersIt() {
        val mine = DrawPath(id = "p1", roomId = "r1", userId = "me")
        val blocked = DrawPath(id = "p2", roomId = "r1", userId = "other")
        canvasRepository.canvasState.value = Result.success(CanvasState(paths = listOf(mine, blocked)))
        val room = DrawRoom(id = "r1", name = "Sketch")
        roomRepository.room.value = Result.success(room)
        moderationRepository.blockedUsers.value = Result.success(listOf(BlockedUser("other", "Ana")))
        val viewModel = createViewModel()
        viewModel.onCanvasSizeChanged(IntSize(400, 600))

        viewModel.shareCanvasImage()

        assertEquals(Triple(listOf(mine), 400, 600), imageRenderer.calls.single())
        val shared = viewModel.uiState.value.imageToShare
        assertSame(imageRenderer.png, shared?.png)
        assertEquals(shareMessage(room), shared?.message)
        assertFalse(viewModel.uiState.value.isPreparingShare)
    }

    @Test
    fun shareCanvasImage_beforeTheCanvasHasASize_doesNothing() {
        val viewModel = createViewModel()

        viewModel.shareCanvasImage()

        assertTrue(imageRenderer.calls.isEmpty())
        assertNull(viewModel.uiState.value.imageToShare)
    }

    @Test
    fun consumeImageToShare_clearsIt() {
        val viewModel = createViewModel()
        viewModel.onCanvasSizeChanged(IntSize(400, 600))
        viewModel.shareCanvasImage()

        viewModel.consumeImageToShare()

        assertNull(viewModel.uiState.value.imageToShare)
    }

    @Test
    fun shareMessage_namesTheRoomWhenThereIsOne() {
        assertEquals("Look what we drew in \u201CSketch\u201D on Guri Canvas!", shareMessage(DrawRoom(name = "Sketch")))
        assertEquals("Look what we drew on Guri Canvas!", shareMessage(null))
        assertEquals("Look what we drew on Guri Canvas!", shareMessage(DrawRoom(name = " ")))
    }

    @Test
    fun shareMessage_invitesToAnOpenRoomOnly() {
        assertEquals(
            "Look what we drew in \u201CSketch\u201D on Guri Canvas! " +
                "Join in: https://gurimultiusercanvas.web.app/join/ABCDEFGHJ",
            shareMessage(DrawRoom(name = "Sketch", code = "ABCDEFGHJ"))
        )
        assertEquals(
            "Look what we drew in \u201CSketch\u201D on Guri Canvas!",
            shareMessage(DrawRoom(name = "Sketch", code = "ABCDEFGHJ", isActive = false))
        )
    }

    @Test
    fun saveCanvasImage_uploadsTheRenderedPng() {
        val viewModel = createViewModel()
        viewModel.onCanvasSizeChanged(IntSize(400, 600))

        viewModel.saveCanvasImage()

        assertSame(imageRenderer.png, canvasRepository.savedImages.single().second)
        assertEquals("r1", canvasRepository.savedImages.single().first)
        assertFalse(viewModel.uiState.value.isSavingImage)
    }

    private fun clear(viewModel: CanvasViewModel) {
        CanvasViewModel::class.java.getDeclaredMethod("onCleared")
            .apply { isAccessible = true }
            .invoke(viewModel)
    }
}
