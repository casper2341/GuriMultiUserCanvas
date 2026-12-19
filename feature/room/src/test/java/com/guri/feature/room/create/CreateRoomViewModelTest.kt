package com.guri.feature.room.create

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

class CreateRoomViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val roomRepository = FakeRoomRepository()
    private val userRepository = FakeUserRepository(Result.success(User(id = "u1", name = "Guri")))
    private val viewModel = CreateRoomViewModel(roomRepository, userRepository)

    @Test
    fun blankName_showsErrorAndCreatesNothing() {
        viewModel.onRoomNameChanged("   ")

        viewModel.createRoom()

        assertEquals("Enter a room name", viewModel.uiState.value.errorMessage)
        assertTrue(roomRepository.createdRooms.isEmpty())
    }

    @Test
    fun typing_clearsThePreviousError() {
        viewModel.createRoom()

        viewModel.onRoomNameChanged("S")

        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun success_createsTrimmedRoomOwnedByUserAndNavigates() {
        roomRepository.generateRoomCodeResult = Result.success("XYZ123ABC")
        viewModel.onRoomNameChanged("  Sketch night  ")

        viewModel.createRoom()

        val room = roomRepository.createdRooms.single()
        assertEquals("Sketch night", room.name)
        assertEquals("XYZ123ABC", room.code)
        assertEquals("u1", room.creatorId)
        assertEquals("Guri", room.creatorName)
        val state = viewModel.uiState.value
        assertEquals("room-1", state.createdRoomId)
        assertFalse(state.isLoading)
    }

    @Test
    fun onNavigatedToRoom_consumesTheNavigationEvent() {
        viewModel.onRoomNameChanged("Sketch")
        viewModel.createRoom()

        viewModel.onNavigatedToRoom()

        assertNull(viewModel.uiState.value.createdRoomId)
    }

    @Test
    fun signedOut_showsErrorAndCreatesNothing() {
        userRepository.currentUserResult = Result.error(IllegalStateException("No user"))
        viewModel.onRoomNameChanged("Sketch")

        viewModel.createRoom()

        assertEquals("You need to be signed in to create a room", viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(roomRepository.createdRooms.isEmpty())
    }

    @Test
    fun codeGenerationFailure_showsErrorAndCreatesNothing() {
        roomRepository.generateRoomCodeResult = Result.error(IllegalStateException("boom"))
        viewModel.onRoomNameChanged("Sketch")

        viewModel.createRoom()

        assertEquals("Failed to generate a room code", viewModel.uiState.value.errorMessage)
        assertTrue(roomRepository.createdRooms.isEmpty())
    }

    @Test
    fun createFailure_showsTheErrorAndDoesNotNavigate() {
        roomRepository.createRoomResult = Result.error(IllegalStateException("Permission denied"))
        viewModel.onRoomNameChanged("Sketch")

        viewModel.createRoom()

        val state = viewModel.uiState.value
        assertEquals("Permission denied", state.errorMessage)
        assertNull(state.createdRoomId)
        assertFalse(state.isLoading)
    }
}
