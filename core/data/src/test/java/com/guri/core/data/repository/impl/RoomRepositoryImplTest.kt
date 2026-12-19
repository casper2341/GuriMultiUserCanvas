package com.guri.core.data.repository.impl

import com.guri.core.model.DrawRoom
import com.guri.core.model.Participant
import com.guri.core.model.Result
import com.guri.core.network.service.RoomNetworkService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** RoomRepositoryImpl passes every call straight to [RoomNetworkService], results unchanged. */
class RoomRepositoryImplTest {

    private val service = mockk<RoomNetworkService>()
    private val repository = RoomRepositoryImpl(service)
    private val room = DrawRoom(id = "r1", code = "ABCDEFGHJ", name = "Sketch", creatorId = "u1")

    @Test
    fun createRoom_passesTheRoom() = runTest {
        val result = Result.success(room)
        coEvery { service.createRoom(room) } returns result

        assertSame(result, repository.createRoom(room))
    }

    @Test
    fun getRoomById_passesTheId() = runTest {
        val result = Result.success(room)
        coEvery { service.getRoomById("r1") } returns result

        assertSame(result, repository.getRoomById("r1"))
    }

    @Test
    fun getRoomByCode_passesTheCode() = runTest {
        val error = Result.error(NoSuchElementException("Room not found"))
        coEvery { service.getRoomByCode("NOPE") } returns error

        assertSame(error, repository.getRoomByCode("NOPE"))
    }

    @Test
    fun joinRoom_passesEveryArgument() = runTest {
        val participant = Result.success(Participant(userId = "u2", roomId = "r1"))
        coEvery { service.joinRoom("r1", "u2", "Ana", null) } returns participant

        assertSame(participant, repository.joinRoom("r1", "u2", "Ana", null))
        coVerify(exactly = 1) { service.joinRoom("r1", "u2", "Ana", null) }
    }

    @Test
    fun leaveRoom_passesRoomAndUser() = runTest {
        coEvery { service.leaveRoom("r1", "u2") } returns Result.success(Unit)

        repository.leaveRoom("r1", "u2")

        coVerify(exactly = 1) { service.leaveRoom("r1", "u2") }
    }

    @Test
    fun observeRoom_returnsServiceFlow() = runTest {
        every { service.observeRoom("r1") } returns flowOf(Result.success(room))

        assertEquals(Result.success(room), repository.observeRoom("r1").first())
    }

    @Test
    fun observeParticipants_returnsServiceFlow() = runTest {
        val participants = Result.success(listOf(Participant(userId = "u1")))
        every { service.observeParticipants("r1") } returns flowOf(participants)

        assertEquals(participants, repository.observeParticipants("r1").first())
    }

    @Test
    fun setRoomLocked_passesTheFlag() = runTest {
        coEvery { service.setRoomLocked("r1", true) } returns Result.success(Unit)

        repository.setRoomLocked("r1", true)

        coVerify(exactly = 1) { service.setRoomLocked("r1", true) }
    }

    @Test
    fun endRoom_delegates() = runTest {
        coEvery { service.endRoom("r1") } returns Result.success(Unit)

        repository.endRoom("r1")

        coVerify(exactly = 1) { service.endRoom("r1") }
    }

    @Test
    fun observeUserRooms_returnsServiceFlow() = runTest {
        every { service.observeUserRooms("u1") } returns flowOf(Result.success(listOf(room)))

        assertEquals(Result.success(listOf(room)), repository.observeUserRooms("u1").first())
    }

    @Test
    fun generateRoomCode_returnsServiceResult() = runTest {
        coEvery { service.generateRoomCode() } returns Result.success("ABCDEFGHJ")

        assertEquals(Result.success("ABCDEFGHJ"), repository.generateRoomCode())
    }

    @Test
    fun kickParticipant_passesRoomAndParticipant() = runTest {
        coEvery { service.kickParticipant("r1", "u2") } returns Result.success(Unit)

        repository.kickParticipant("r1", "u2")

        coVerify(exactly = 1) { service.kickParticipant("r1", "u2") }
    }
}
