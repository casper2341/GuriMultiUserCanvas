package com.guri.core.testing

import com.guri.core.data.repository.RoomRepository
import com.guri.core.model.DrawRoom
import com.guri.core.model.Participant
import com.guri.core.model.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * In-memory [RoomRepository].
 *
 * - [room] and [participants] are what `observeRoom` / `observeParticipants` emit: assign a new
 *   value to push a live update, as a Firestore snapshot listener would.
 * - The `*Result` fields choose what one-shot calls return.
 * - Calls that change a room are recorded in the `*Calls` lists so tests can assert on them.
 */
class FakeRoomRepository : RoomRepository {

    val room = MutableStateFlow<Result<DrawRoom>>(Result.success(DrawRoom()))
    val participants = MutableStateFlow<Result<List<Participant>>>(Result.success(emptyList()))

    var generateRoomCodeResult: Result<String> = Result.success("ABCDEFGHJ")
    /** null: echo the room back with id "room-1", as a successful Firestore write would. */
    var createRoomResult: Result<DrawRoom>? = null
    var getRoomByCodeResult: Result<DrawRoom> = Result.error(NoSuchElementException("Room not found"))
    var joinRoomResult: Result<Participant> = Result.success(Participant())

    val createdRooms = mutableListOf<DrawRoom>()
    val requestedCodes = mutableListOf<String>()
    val joinCalls = mutableListOf<JoinCall>()
    val leaveCalls = mutableListOf<Pair<String, String>>()
    val kickCalls = mutableListOf<Pair<String, String>>()
    val lockCalls = mutableListOf<Pair<String, Boolean>>()

    data class JoinCall(val roomId: String, val userId: String, val userName: String, val photoUrl: String?)

    override suspend fun createRoom(room: DrawRoom): Result<DrawRoom> {
        createdRooms += room
        return createRoomResult ?: Result.success(room.copy(id = "room-1"))
    }

    override suspend fun getRoomById(roomId: String): Result<DrawRoom> = room.value

    override suspend fun getRoomByCode(code: String): Result<DrawRoom> {
        requestedCodes += code
        return getRoomByCodeResult
    }

    override suspend fun joinRoom(
        roomId: String,
        userId: String,
        userName: String,
        photoUrl: String?
    ): Result<Participant> {
        joinCalls += JoinCall(roomId, userId, userName, photoUrl)
        return joinRoomResult
    }

    override suspend fun leaveRoom(roomId: String, userId: String): Result<Unit> {
        leaveCalls += roomId to userId
        return Result.success(Unit)
    }

    override fun observeRoom(roomId: String): Flow<Result<DrawRoom>> = room

    override fun observeParticipants(roomId: String): Flow<Result<List<Participant>>> = participants

    override suspend fun setRoomLocked(roomId: String, locked: Boolean): Result<Unit> {
        lockCalls += roomId to locked
        return Result.success(Unit)
    }

    override suspend fun endRoom(roomId: String): Result<Unit> = Result.success(Unit)

    override fun observeUserRooms(userId: String): Flow<Result<List<DrawRoom>>> =
        MutableStateFlow(Result.success(emptyList()))

    override suspend fun generateRoomCode(): Result<String> = generateRoomCodeResult

    override suspend fun kickParticipant(roomId: String, participantId: String): Result<Unit> {
        kickCalls += roomId to participantId
        return Result.success(Unit)
    }
}
