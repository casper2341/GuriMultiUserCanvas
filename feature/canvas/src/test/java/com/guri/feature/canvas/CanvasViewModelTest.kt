package com.guri.feature.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.SavedStateHandle
import com.guri.core.common.AppConstants
import com.guri.core.common.game.GameWords
import com.guri.core.common.game.GuessGame
import com.guri.core.model.BlockedUser
import com.guri.core.model.CanvasState
import com.guri.core.model.ChatMessage
import com.guri.core.model.CursorPosition
import com.guri.core.model.DrawAction
import com.guri.core.model.DrawPath
import com.guri.core.model.DrawRoom
import com.guri.core.model.GameState
import com.guri.core.model.Participant
import com.guri.core.model.Report
import com.guri.core.model.Result
import com.guri.core.testing.FakeCanvasRepository
import com.guri.core.testing.FakeGameRepository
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
    private val gameRepository = FakeGameRepository()

    private val me = Participant(userId = "me", roomId = "r1")
    private val other = Participant(userId = "other", roomId = "r1")

    // Created inside each test, after the rule has replaced Dispatchers.Main: init starts collecting.
    private fun createViewModel() = CanvasViewModel(
        canvasRepository,
        roomRepository,
        userRepository,
        moderationRepository,
        gameRepository,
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

    // ---- Guess the drawing ----

    /** A two-player game at t=0: "me" draws first, then "other". */
    private fun newGame(): GameState = GuessGame.newGame(listOf("me" to "Me", "other" to "Ana"), rounds = 1, now = 0L)

    private fun drawingGame(drawer: String = "other", word: String = "cat"): GameState {
        val game = newGame()
        val turn = if (drawer == "me") 0 else 1
        return GuessGame.wordChosen("r1", game.copy(turn = turn, drawerId = drawer), word, now = 1_000L)
    }

    private fun inGame(game: GameState, host: String = "me") {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = host))
        roomRepository.participants.value = Result.success(listOf(me, other))
        gameRepository.game.value = Result.success(game)
    }

    @Test
    fun choosing_theDrawerIsOfferedThreeWords_andNobodyCanDrawYet() {
        inGame(newGame())
        val viewModel = createViewModel()

        val state = viewModel.uiState.value
        assertEquals(GuessGame.WORD_CHOICES, state.wordChoices.toSet().size)
        assertTrue(GameWords.ALL.containsAll(state.wordChoices))
        assertTrue(state.isMyTurnToDraw)
        assertFalse(state.canDrawInGame)
    }

    @Test
    fun choosing_someoneElsesTurn_offersNoWords() {
        inGame(newGame().copy(drawerId = "other"))
        val viewModel = createViewModel()

        assertTrue(viewModel.uiState.value.wordChoices.isEmpty())
    }

    @Test
    fun chooseWord_startsDrawingWithOnlyAHashOfTheWord() {
        inGame(newGame())
        val viewModel = createViewModel()
        viewModel.onClockTick(5_000L)
        val word = viewModel.uiState.value.wordChoices.first()

        viewModel.chooseWord(word)

        val state = viewModel.uiState.value
        val game = state.game!!
        assertEquals(GameState.Status.DRAWING, game.status)
        assertEquals(GuessGame.hash("r1", 0, word), game.wordHash)
        assertEquals(GuessGame.pattern(word), game.wordPattern)
        assertEquals(5_000L + GuessGame.DRAW_MILLIS, game.phaseEndsAt)
        assertEquals(word, state.myWord)
        assertTrue(state.wordChoices.isEmpty())
        assertTrue(state.canDrawInGame)
    }

    @Test
    fun chooseWord_aWordThatWasNotOffered_isIgnored() {
        inGame(newGame())
        val viewModel = createViewModel()

        viewModel.chooseWord("definitely not offered")

        assertEquals(GameState.Status.CHOOSING, viewModel.uiState.value.game?.status)
        assertTrue(gameRepository.updates.isEmpty())
    }

    @Test
    fun guessing_aCorrectGuessIsRecordedAndAnnouncedButNotSent() {
        inGame(drawingGame(drawer = "other", word = "ice cream"))
        val viewModel = createViewModel()
        viewModel.onClockTick(2_000L)

        viewModel.sendChatMessage("Ice-cream!")

        assertEquals(listOf(Triple(1, "me", 2_000L)), gameRepository.recordedGuesses)
        val sent = canvasRepository.sentMessages.single()
        assertEquals(ChatMessage.MessageType.SYSTEM, sent.type)
        assertEquals("Me guessed the word!", sent.message)
        assertEquals("ice cream", viewModel.uiState.value.myCorrectGuess)
    }

    @Test
    fun guessing_aWrongGuessIsAnOrdinaryChatMessage() {
        inGame(drawingGame(drawer = "other", word = "cat"))
        val viewModel = createViewModel()

        viewModel.sendChatMessage("is it a dog?")

        assertTrue(gameRepository.recordedGuesses.isEmpty())
        assertEquals("is it a dog?", canvasRepository.sentMessages.single().message)
        assertEquals(ChatMessage.MessageType.TEXT, canvasRepository.sentMessages.single().type)
    }

    @Test
    fun guessing_onceYouKnowTheWordYouCannotLeakIt() {
        inGame(drawingGame(drawer = "other", word = "cat"))
        val viewModel = createViewModel()
        viewModel.sendChatMessage("cat")
        canvasRepository.sentMessages.clear()

        viewModel.sendChatMessage("the answer is CAT")

        assertTrue(canvasRepository.sentMessages.isEmpty())
        assertEquals(NO_SPOILERS, viewModel.uiState.value.errorMessage)
        assertEquals(1, gameRepository.recordedGuesses.size)
    }

    @Test
    fun drawer_cannotSayOrWriteTheWord() {
        inGame(newGame())
        val viewModel = createViewModel()
        val word = viewModel.uiState.value.wordChoices.first()
        viewModel.chooseWord(word)

        viewModel.sendChatMessage("hint: $word")
        assertTrue(canvasRepository.sentMessages.isEmpty())
        assertEquals(NO_SPOILERS, viewModel.uiState.value.errorMessage)

        viewModel.onTextRequested(Offset(10f, 10f))
        viewModel.onTextConfirmed(word.uppercase())
        assertTrue(canvasRepository.addedPaths.isEmpty())
        assertEquals(NO_WRITING_THE_WORD, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun guessers_cannotDraw() {
        inGame(drawingGame(drawer = "other"))
        val viewModel = createViewModel()

        viewModel.onPathDrawn(listOf(DrawPath.Point(1f, 1f), DrawPath.Point(2f, 2f)))

        assertFalse(viewModel.uiState.value.canDrawInGame)
        assertTrue(canvasRepository.addedPaths.isEmpty())
    }

    @Test
    fun host_endsTheTurnWhenTimeRunsOut() {
        val game = drawingGame(drawer = "other")
        inGame(game, host = "me")
        val viewModel = createViewModel()

        viewModel.onClockTick(game.phaseEndsAt - 1)
        assertEquals(GameState.Status.DRAWING, viewModel.uiState.value.game?.status)

        viewModel.onClockTick(game.phaseEndsAt)
        assertEquals(GameState.Status.ROUND_OVER, viewModel.uiState.value.game?.status)
    }

    @Test
    fun guest_neverMovesTheGameOn() {
        val game = drawingGame(drawer = "me")
        inGame(game, host = "other")
        val viewModel = createViewModel()

        viewModel.onClockTick(game.phaseEndsAt + 60_000L)

        assertTrue(gameRepository.updates.isEmpty())
    }

    @Test
    fun host_usesTheServerClock() {
        val game = drawingGame(drawer = "other")
        inGame(game, host = "me")
        gameRepository.serverTimeOffset.value = 500L
        val viewModel = createViewModel()

        viewModel.onClockTick(game.phaseEndsAt - 500L)

        assertEquals(GameState.Status.ROUND_OVER, viewModel.uiState.value.game?.status)
    }

    @Test
    fun gameSecondsLeft_roundsUp() {
        inGame(drawingGame(drawer = "other"))
        val viewModel = createViewModel()

        viewModel.onClockTick(1_000L + GuessGame.DRAW_MILLIS - 1_500L)

        assertEquals(2, viewModel.uiState.value.gameSecondsLeft)
    }

    @Test
    fun drawer_revealsTheWordWhenTheTurnEnds() {
        inGame(newGame(), host = "other")
        val viewModel = createViewModel()
        val word = viewModel.uiState.value.wordChoices.first()
        viewModel.chooseWord(word)
        val drawing = viewModel.uiState.value.game!!

        gameRepository.game.value = Result.success(drawing.copy(status = GameState.Status.ROUND_OVER))

        assertEquals(word, viewModel.uiState.value.game?.revealedWord)
    }

    @Test
    fun host_clearsTheCanvasOncePerTurn() {
        inGame(newGame(), host = "me")
        val viewModel = createViewModel()
        viewModel.onClockTick(1_000L)
        viewModel.onClockTick(1_500L)
        assertEquals(listOf("r1"), canvasRepository.clearedRooms)

        gameRepository.game.value = Result.success(newGame().copy(turn = 1, drawerId = "other"))

        assertEquals(listOf("r1", "r1"), canvasRepository.clearedRooms)
    }

    @Test
    fun guest_neverClearsTheCanvas() {
        inGame(newGame(), host = "other")
        val viewModel = createViewModel()
        viewModel.onClockTick(1_000L)

        assertTrue(canvasRepository.clearedRooms.isEmpty())
    }

    @Test
    fun playAgain_hostRestartsWithEveryoneHere() {
        inGame(newGame().copy(status = GameState.Status.FINISHED), host = "me")
        val viewModel = createViewModel()

        viewModel.playAgain()

        val restarted = gameRepository.startedGames.single()
        assertEquals(listOf("me", "other"), restarted.players)
        assertEquals(2, restarted.totalTurns)
        assertEquals(GameState.Status.CHOOSING, viewModel.uiState.value.game?.status)
    }

    @Test
    fun playAgain_aLongFinishedGameStillGivesTheFirstDrawerTheirFullTurn() {
        inGame(newGame().copy(status = GameState.Status.FINISHED), host = "me")
        val viewModel = createViewModel()
        // The clock last ticked as the old game ended, ten minutes ago.
        viewModel.onClockTick(System.currentTimeMillis() - 10 * 60_000)

        viewModel.playAgain()

        val restarted = gameRepository.startedGames.single()
        assertTrue(restarted.phaseEndsAt > System.currentTimeMillis())
    }

    @Test
    fun startGame_theHostStartsAGameFromTheCanvas() {
        inGame(newGame(), host = "me")
        gameRepository.game.value = Result.success(null)
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.canOfferGame)

        viewModel.startGame(rounds = 3)

        val started = gameRepository.startedGames.single()
        assertEquals(listOf("me", "other"), started.players)
        assertEquals(6, started.totalTurns)
        assertTrue(started.phaseEndsAt > System.currentTimeMillis())
        assertEquals(GameState.Status.CHOOSING, viewModel.uiState.value.game?.status)
        assertFalse(viewModel.uiState.value.canOfferGame)
    }

    @Test
    fun startGame_notForGuests_norWhileAGameRuns() {
        inGame(newGame(), host = "other")
        gameRepository.game.value = Result.success(null)
        val guest = createViewModel()
        assertFalse(guest.uiState.value.canOfferGame)
        guest.startGame(rounds = 1)

        inGame(drawingGame(), host = "me")
        val host = createViewModel()
        assertFalse(host.uiState.value.canOfferGame)
        host.startGame(rounds = 1)

        assertTrue(gameRepository.startedGames.isEmpty())
    }

    @Test
    fun startGame_aloneOrOfflineExplainsWhy() {
        inGame(newGame(), host = "me")
        gameRepository.game.value = Result.success(null)
        roomRepository.participants.value = Result.success(listOf(me))
        val viewModel = createViewModel()

        viewModel.startGame(rounds = 1)
        assertEquals(NEEDS_MORE_PLAYERS, viewModel.uiState.value.errorMessage)

        viewModel.consumeError()
        roomRepository.participants.value = Result.success(listOf(me, other))
        gameRepository.startError = RuntimeException("offline")
        viewModel.startGame(rounds = 1)
        assertEquals(COULD_NOT_START_GAME, viewModel.uiState.value.errorMessage)
        assertTrue(gameRepository.startedGames.isEmpty())
    }

    @Test
    fun endGame_isForTheHostOnly() {
        inGame(newGame().copy(status = GameState.Status.FINISHED), host = "other")
        val viewModel = createViewModel()

        viewModel.endGame()
        viewModel.playAgain()

        assertEquals(0, gameRepository.endGameCalls)
        assertTrue(gameRepository.startedGames.isEmpty())
    }

    @Test
    fun leaveRoom_hostEndsTheGameToo() {
        inGame(drawingGame(), host = "me")
        val viewModel = createViewModel()

        viewModel.leaveRoom()

        assertEquals(1, gameRepository.endGameCalls)
        assertNull(viewModel.uiState.value.game)
    }

    private fun clear(viewModel: CanvasViewModel) {
        CanvasViewModel::class.java.getDeclaredMethod("onCleared")
            .apply { isAccessible = true }
            .invoke(viewModel)
    }
}
