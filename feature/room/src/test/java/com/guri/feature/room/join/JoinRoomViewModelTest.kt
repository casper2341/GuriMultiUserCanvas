package com.guri.feature.room.join

import androidx.lifecycle.SavedStateHandle
import com.guri.core.model.DrawRoom
import com.guri.core.model.Result
import com.guri.core.model.User
import com.guri.core.testing.FakeRoomRepository
import com.guri.core.testing.FakeUserRepository
import com.guri.core.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class JoinRoomViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val roomRepository = FakeRoomRepository()
    private val userRepository = FakeUserRepository(
        Result.success(User(id = "u2", name = "Ana", photoUrl = "https://example.invalid/ana.png"))
    )
    private val viewModel = JoinRoomViewModel(roomRepository, userRepository, SavedStateHandle())

    private fun createViewModel(inviteCode: String?) =
        JoinRoomViewModel(roomRepository, userRepository, SavedStateHandle(mapOf("code" to inviteCode)))

    @Test
    fun inviteLink_fillsTheCodeAndJoins() {
        roomRepository.getRoomByCodeResult = Result.success(DrawRoom(id = "r1", code = "ABCDEFGHJ"))

        val viewModel = createViewModel("abc-def-ghj")

        assertEquals("ABCDEFGHJ", viewModel.uiState.value.code)
        assertEquals(listOf("ABCDEFGHJ"), roomRepository.requestedCodes)
        assertEquals("r1", viewModel.uiState.value.joinedRoomId)
    }

    @Test
    fun inviteLink_toAnEndedRoom_showsTheErrorWithTheCodeFilledIn() {
        val viewModel = createViewModel("ABCDEFGHJ")

        assertEquals("ABCDEFGHJ", viewModel.uiState.value.code)
        assertEquals("Room not found", viewModel.uiState.value.errorMessage)
        assertNull(viewModel.uiState.value.joinedRoomId)
    }

    @Test
    fun inviteLink_withAMalformedCode_isIgnored() {
        val viewModel = createViewModel("not-a-code")

        assertEquals("", viewModel.uiState.value.code)
        assertTrue(roomRepository.requestedCodes.isEmpty())
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun inviteLink_isUsedOnlyOnce() {
        val handle = SavedStateHandle(mapOf("code" to "ABCDEFGHJ"))
        JoinRoomViewModel(roomRepository, userRepository, handle)

        JoinRoomViewModel(roomRepository, userRepository, handle)

        assertEquals(listOf("ABCDEFGHJ"), roomRepository.requestedCodes)
    }

    @Test
    fun code_isUppercasedAsTyped() {
        viewModel.onCodeChanged("abc12")

        assertEquals("ABC12", viewModel.uiState.value.code)
    }

    @Test
    fun emptyCode_showsErrorAndLooksNothingUp() {
        viewModel.joinRoom()

        assertEquals("Enter a room code", viewModel.uiState.value.errorMessage)
        assertTrue(roomRepository.requestedCodes.isEmpty())
    }

    @Test
    fun unknownCode_showsRoomNotFound() {
        viewModel.onCodeChanged("nope")

        viewModel.joinRoom()

        assertEquals(listOf("NOPE"), roomRepository.requestedCodes)
        assertEquals("Room not found", viewModel.uiState.value.errorMessage)
        assertTrue(roomRepository.joinCalls.isEmpty())
    }

    @Test
    fun success_joinsAsTheUserAndNavigates() {
        roomRepository.getRoomByCodeResult = Result.success(DrawRoom(id = "r1", code = "ABCDEFGHJ"))
        viewModel.onCodeChanged(" abcdefghj ")

        viewModel.joinRoom()

        assertEquals(listOf("ABCDEFGHJ"), roomRepository.requestedCodes)
        assertEquals(
            FakeRoomRepository.JoinCall("r1", "u2", "Ana", "https://example.invalid/ana.png"),
            roomRepository.joinCalls.single()
        )
        val state = viewModel.uiState.value
        assertEquals("r1", state.joinedRoomId)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    @Test
    fun codeTypedAsTheLobbyShowsIt_isLookedUpWithoutTheDashes() {
        roomRepository.getRoomByCodeResult = Result.success(DrawRoom(id = "r1", code = "D3SGBSHBY"))
        viewModel.onCodeChanged("d3s-gbs-hby")

        viewModel.joinRoom()

        assertEquals(listOf("D3SGBSHBY"), roomRepository.requestedCodes)
        assertEquals("r1", viewModel.uiState.value.joinedRoomId)
    }

    @Test
    fun pastedInviteLink_isLookedUpByItsCode() {
        roomRepository.getRoomByCodeResult = Result.success(DrawRoom(id = "r1", code = "D3SGBSHBY"))
        viewModel.onCodeChanged("https://gurimultiusercanvas.web.app/join/D3SGBSHBY")

        viewModel.joinRoom()

        assertEquals(listOf("D3SGBSHBY"), roomRepository.requestedCodes)
        assertEquals("r1", viewModel.uiState.value.joinedRoomId)
    }

    @Test
    fun joinRefused_showsTheReason() {
        roomRepository.getRoomByCodeResult = Result.success(DrawRoom(id = "r1"))
        roomRepository.joinRoomResult = Result.error(IllegalStateException("Room is full"))
        viewModel.onCodeChanged("ABCDEFGHJ")

        viewModel.joinRoom()

        assertEquals("Room is full", viewModel.uiState.value.errorMessage)
        assertNull(viewModel.uiState.value.joinedRoomId)
    }

    @Test
    fun signedOut_showsErrorAndLooksNothingUp() {
        userRepository.currentUserResult = Result.error(IllegalStateException("No user"))
        viewModel.onCodeChanged("ABCDEFGHJ")

        viewModel.joinRoom()

        assertEquals("You need to be signed in to join a room", viewModel.uiState.value.errorMessage)
        assertTrue(roomRepository.requestedCodes.isEmpty())
    }

    @Test
    fun onNavigatedToRoom_consumesTheNavigationEvent() {
        roomRepository.getRoomByCodeResult = Result.success(DrawRoom(id = "r1"))
        viewModel.onCodeChanged("ABCDEFGHJ")
        viewModel.joinRoom()

        viewModel.onNavigatedToRoom()

        assertNull(viewModel.uiState.value.joinedRoomId)
    }
}
