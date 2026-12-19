package com.guri.feature.room.lobby

import androidx.lifecycle.SavedStateHandle
import com.guri.core.model.DrawRoom
import com.guri.core.model.Participant
import com.guri.core.model.Result
import com.guri.core.testing.FakeRoomRepository
import com.guri.core.testing.FakeUserRepository
import com.guri.core.testing.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RoomLobbyViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val roomRepository = FakeRoomRepository()
    private val userRepository = FakeUserRepository() // signed in as "me"

    private val me = Participant(userId = "me", roomId = "r1")
    private val other = Participant(userId = "other", roomId = "r1")

    // Created inside each test, after the rule has replaced Dispatchers.Main: init starts collecting.
    private fun createViewModel() = RoomLobbyViewModel(
        roomRepository,
        userRepository,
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
}
