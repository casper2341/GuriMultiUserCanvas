package com.guri.feature.room.lobby

import androidx.lifecycle.SavedStateHandle
import com.guri.core.model.BlockedUser
import com.guri.core.model.DrawRoom
import com.guri.core.model.GameState
import com.guri.core.model.Participant
import com.guri.core.model.Report
import com.guri.core.model.Result
import com.guri.core.testing.FakeGameRepository
import com.guri.core.testing.FakeModerationRepository
import com.guri.core.testing.FakeRoomRepository
import com.guri.core.testing.FakeUserRepository
import com.guri.core.testing.MainDispatcherRule
import com.guri.core.ui.components.ModerationMessages
import com.guri.core.ui.components.ModerationNotice
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RoomLobbyViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val roomRepository = FakeRoomRepository()
    private val userRepository = FakeUserRepository() // signed in as "me"
    private val moderationRepository = FakeModerationRepository()
    private val gameRepository = FakeGameRepository()

    private val me = Participant(userId = "me", roomId = "r1")
    private val other = Participant(userId = "other", roomId = "r1")

    // Created inside each test, after the rule has replaced Dispatchers.Main: init starts collecting.
    private fun createViewModel() = RoomLobbyViewModel(
        roomRepository,
        userRepository,
        moderationRepository,
        gameRepository,
        CoroutineScope(mainDispatcherRule.testDispatcher),
        SavedStateHandle(mapOf("roomId" to "r1"))
    )

    @Test
    fun showsRoomAndParticipants() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", name = "Sketch", creatorId = "other"))
        roomRepository.participants.value = Result.success(listOf(me, other))

        val state = createViewModel().uiState.value

        assertEquals("Sketch", state.room?.name)
        assertEquals(listOf(me, other), state.participants)
        assertEquals("me", state.currentUserId)
        assertFalse(state.isLoading)
        assertFalse(state.isAdmin)
    }

    @Test
    fun creator_isAdmin() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "me"))

        assertTrue(createViewModel().uiState.value.isAdmin)
    }

    @Test
    fun staleListWithoutMeRightAfterJoining_isNotAKick() {
        // The first snapshot after a (re)join can come from the local cache and lack this user.
        roomRepository.participants.value = Result.success(listOf(other))

        val viewModel = createViewModel()

        assertFalse(viewModel.uiState.value.wasKicked)
    }

    @Test
    fun disappearingAfterBeingSeen_isAKick() {
        roomRepository.participants.value = Result.success(listOf(other))
        val viewModel = createViewModel()
        roomRepository.participants.value = Result.success(listOf(me, other))
        assertFalse(viewModel.uiState.value.wasKicked)

        roomRepository.participants.value = Result.success(listOf(other))

        assertTrue(viewModel.uiState.value.wasKicked)
    }

    @Test
    fun participantLoadError_isNotAKick() {
        roomRepository.participants.value = Result.success(listOf(me))
        val viewModel = createViewModel()

        roomRepository.participants.value = Result.error(IllegalStateException("offline"))

        assertFalse(viewModel.uiState.value.wasKicked)
    }

    @Test
    fun inactiveRoom_isReportedAsEnded() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1"))
        val viewModel = createViewModel()
        assertFalse(viewModel.uiState.value.roomEnded)

        roomRepository.room.value = Result.success(DrawRoom(id = "r1", isActive = false))

        assertTrue(viewModel.uiState.value.roomEnded)
    }

    @Test
    fun leaveRoom_leavesAsTheCurrentUser() {
        val viewModel = createViewModel()

        viewModel.leaveRoom()

        assertEquals(listOf("r1" to "me"), roomRepository.leaveCalls)
    }

    @Test
    fun leaveRoom_whenSignedOut_doesNothing() {
        userRepository.currentUserResult = Result.error(IllegalStateException("No user"))
        val viewModel = createViewModel()

        viewModel.leaveRoom()

        assertTrue(roomRepository.leaveCalls.isEmpty())
    }

    @Test
    fun toggleLock_byAdmin_flipsTheLock() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "me", isLocked = false))
        val viewModel = createViewModel()

        viewModel.toggleLock()

        assertEquals(listOf("r1" to true), roomRepository.lockCalls)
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

    // ---- Reporting and blocking ----

    @Test
    fun blockList_isObservedForMeAndShown() {
        moderationRepository.blockedUsers.value = Result.success(listOf(BlockedUser("other", "Ana")))

        val state = createViewModel().uiState.value

        assertEquals(listOf("me"), moderationRepository.observedOwners)
        assertEquals(setOf("other"), state.blockedUserIds)
    }

    @Test
    fun blockList_failingToLoad_keepsTheLastKnownList() {
        val viewModel = createViewModel()
        moderationRepository.blockedUsers.value = Result.success(listOf(BlockedUser("other", "Ana")))
        moderationRepository.blockedUsers.value = Result.error(IllegalStateException("offline"))

        assertEquals(setOf("other"), viewModel.uiState.value.blockedUserIds)
    }

    @Test
    fun blockUser_blocksAndOffersUndo() {
        val viewModel = createViewModel()

        viewModel.blockUser("other", "Ana")

        val state = viewModel.uiState.value
        assertEquals(setOf("other"), state.blockedUserIds)
        assertEquals(ModerationNotice(ModerationMessages.blocked("Ana"), undoBlockUserId = "other"), state.moderationNotice)
    }

    @Test
    fun blockUser_failure_saysSoWithoutUndo() {
        moderationRepository.blockError = IllegalStateException("offline")
        val viewModel = createViewModel()

        viewModel.blockUser("other", "Ana")

        assertTrue(viewModel.uiState.value.blockedUserIds.isEmpty())
        assertEquals(ModerationNotice(ModerationMessages.blockFailed("Ana")), viewModel.uiState.value.moderationNotice)
    }

    @Test
    fun blockUser_myself_doesNothing() {
        val viewModel = createViewModel()

        viewModel.blockUser("me", "Me")

        assertTrue(viewModel.uiState.value.blockedUserIds.isEmpty())
        assertNull(viewModel.uiState.value.moderationNotice)
    }

    @Test
    fun unblockUser_usesTheBlockedNameAndConfirms() {
        moderationRepository.blockedUsers.value = Result.success(listOf(BlockedUser("other", "Ana")))
        val viewModel = createViewModel()

        viewModel.unblockUser("other")

        assertTrue(viewModel.uiState.value.blockedUserIds.isEmpty())
        assertEquals(ModerationNotice(ModerationMessages.unblocked("Ana")), viewModel.uiState.value.moderationNotice)
    }

    @Test
    fun reportUser_submitsAReportForThisRoom() {
        val viewModel = createViewModel()

        viewModel.reportUser("other", "Ana", Report.Reason.HARASSMENT, "rude", alsoBlock = false)

        val report = moderationRepository.submittedReports.single()
        assertEquals("me", report.reporterId)
        assertEquals("other", report.reportedUserId)
        assertEquals("Ana", report.reportedUserName)
        assertEquals("r1", report.roomId)
        assertEquals(Report.Reason.HARASSMENT, report.reason)
        assertEquals("rude", report.details)
        assertNull(report.messageId)
        assertTrue(viewModel.uiState.value.blockedUserIds.isEmpty())
        assertEquals(
            ModerationNotice(ModerationMessages.reported("Ana", alsoBlocked = false)),
            viewModel.uiState.value.moderationNotice
        )
    }

    @Test
    fun reportUser_withAlsoBlock_blocksToo() {
        val viewModel = createViewModel()

        viewModel.reportUser("other", "Ana", Report.Reason.SPAM, "", alsoBlock = true)

        assertEquals(setOf("other"), viewModel.uiState.value.blockedUserIds)
        assertEquals(
            ModerationNotice(ModerationMessages.reported("Ana", alsoBlocked = true)),
            viewModel.uiState.value.moderationNotice
        )
    }

    @Test
    fun reportUser_failure_saysSoAndDoesNotBlock() {
        moderationRepository.reportError = IllegalStateException("offline")
        val viewModel = createViewModel()

        viewModel.reportUser("other", "Ana", Report.Reason.SPAM, "", alsoBlock = true)

        assertTrue(viewModel.uiState.value.blockedUserIds.isEmpty())
        assertEquals(ModerationNotice(ModerationMessages.REPORT_FAILED), viewModel.uiState.value.moderationNotice)
    }

    @Test
    fun reportUser_myself_doesNothing() {
        val viewModel = createViewModel()

        viewModel.reportUser("me", "Me", Report.Reason.SPAM, "", alsoBlock = false)

        assertTrue(moderationRepository.submittedReports.isEmpty())
    }

    @Test
    fun consumeModerationNotice_clearsIt() {
        val viewModel = createViewModel()
        viewModel.blockUser("other", "Ana")

        viewModel.consumeModerationNotice()

        assertNull(viewModel.uiState.value.moderationNotice)
    }

    // ---- Guess the drawing ----

    private fun hostWithGuest() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "me"))
        roomRepository.participants.value = Result.success(
            listOf(me.copy(userName = "Me", joinedAt = 1L), other.copy(userName = "Ana", joinedAt = 2L))
        )
    }

    @Test
    fun startGame_hostStartsWithEveryoneInJoinOrder() {
        hostWithGuest()
        gameRepository.serverTimeOffset.value = 0L
        val viewModel = createViewModel()

        viewModel.startGame(rounds = 3)

        val game = gameRepository.startedGames.single()
        assertEquals(listOf("me", "other"), game.players)
        assertEquals(mapOf("me" to "Me", "other" to "Ana"), game.playerNames)
        assertEquals(6, game.totalTurns)
        assertEquals(GameState.Status.CHOOSING, game.status)
        assertTrue(viewModel.uiState.value.isGameRunning)
        assertTrue(viewModel.uiState.value.enterCanvasForGame)
    }

    @Test
    fun startGame_needsTwoPlayers() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "me"))
        roomRepository.participants.value = Result.success(listOf(me))
        val viewModel = createViewModel()

        assertFalse(viewModel.uiState.value.canStartGame)
        viewModel.startGame(rounds = 1)

        assertTrue(gameRepository.startedGames.isEmpty())
    }

    @Test
    fun startGame_guestsCannot() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "other"))
        roomRepository.participants.value = Result.success(listOf(me, other))
        val viewModel = createViewModel()

        viewModel.startGame(rounds = 1)

        assertFalse(viewModel.uiState.value.canStartGame)
        assertTrue(gameRepository.startedGames.isEmpty())
    }

    @Test
    fun startGame_failureShowsAnError() {
        hostWithGuest()
        gameRepository.startError = IllegalStateException("offline")
        val viewModel = createViewModel()

        viewModel.startGame(rounds = 1)

        assertFalse(viewModel.uiState.value.isStartingGame)
        assertEquals(
            "Couldn't start the game. Check your connection and try again.",
            viewModel.uiState.value.errorMessage
        )
    }

    @Test
    fun aGameStartedByTheHost_sendsGuestsToTheCanvas() {
        roomRepository.room.value = Result.success(DrawRoom(id = "r1", creatorId = "other"))
        roomRepository.participants.value = Result.success(listOf(me, other))
        val viewModel = createViewModel()
        assertFalse(viewModel.uiState.value.enterCanvasForGame)

        gameRepository.game.value = Result.success(GameState(gameId = "g1", players = listOf("other", "me")))

        assertTrue(viewModel.uiState.value.enterCanvasForGame)
        viewModel.onEnteredCanvasForGame()
        assertFalse(viewModel.uiState.value.enterCanvasForGame)
    }

    @Test
    fun aGameAlreadyOnWhenYouArrive_offersToJoinWithoutMovingYou() {
        gameRepository.game.value = Result.success(GameState(gameId = "g1"))
        val viewModel = createViewModel()

        assertTrue(viewModel.uiState.value.isGameRunning)
        assertFalse(viewModel.uiState.value.enterCanvasForGame)
    }

    @Test
    fun aFinishedGame_isNotRunning() {
        gameRepository.game.value = Result.success(GameState(gameId = "g1", status = GameState.Status.FINISHED))
        val viewModel = createViewModel()

        assertFalse(viewModel.uiState.value.isGameRunning)
    }
}
