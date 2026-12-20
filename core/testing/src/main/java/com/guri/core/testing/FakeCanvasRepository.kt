package com.guri.core.testing

import com.guri.core.data.repository.CanvasRepository
import com.guri.core.model.CanvasState
import com.guri.core.model.ChatMessage
import com.guri.core.model.CursorPosition
import com.guri.core.model.DrawAction
import com.guri.core.model.DrawPath
import com.guri.core.model.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * In-memory [CanvasRepository].
 *
 * [canvasState], [cursors] and [chat] are what the `observe*` calls emit: assign a new value to
 * push a live update. Writes are recorded in the lists below; [addPathError], when set, makes
 * `addPath` fail with it.
 */
class FakeCanvasRepository : CanvasRepository {

    val canvasState = MutableStateFlow<Result<CanvasState>>(Result.success(CanvasState()))
    val cursors = MutableStateFlow<Result<List<CursorPosition>>>(Result.success(emptyList()))
    val chat = MutableStateFlow<Result<List<ChatMessage>>>(Result.success(emptyList()))

    var addPathError: Throwable? = null

    val addedPaths = mutableListOf<DrawPath>()
    val recordedActions = mutableListOf<DrawAction>()
    val cursorUpdates = mutableListOf<CursorPosition>()
    val removedCursors = mutableListOf<Pair<String, String>>()
    val sentMessages = mutableListOf<ChatMessage>()
    val undoCalls = mutableListOf<Pair<String, String>>()
    val savedImages = mutableListOf<Pair<String, ByteArray>>()
    val redoCalls = mutableListOf<Pair<String, String>>()
    val clearedRooms = mutableListOf<String>()

    override suspend fun addPath(path: DrawPath): Result<DrawPath> {
        addPathError?.let { return Result.error(it) }
        val saved = path.copy(id = "path-${addedPaths.size + 1}")
        addedPaths += saved
        return Result.success(saved)
    }

    override suspend fun removePath(pathId: String, roomId: String): Result<Unit> = Result.success(Unit)

    override suspend fun clearCanvas(roomId: String): Result<Unit> {
        clearedRooms += roomId
        return Result.success(Unit)
    }

    override suspend fun updateCursorPosition(position: CursorPosition): Result<Unit> {
        cursorUpdates += position
        return Result.success(Unit)
    }

    override suspend fun removeCursorPosition(roomId: String, userId: String): Result<Unit> {
        removedCursors += roomId to userId
        return Result.success(Unit)
    }

    override fun observeCanvasState(roomId: String): Flow<Result<CanvasState>> = canvasState

    override fun observeCursorPositions(roomId: String): Flow<Result<List<CursorPosition>>> = cursors

    override suspend fun addChatMessage(message: ChatMessage): Result<ChatMessage> {
        sentMessages += message
        return Result.success(message)
    }

    override fun observeChatMessages(roomId: String): Flow<Result<List<ChatMessage>>> = chat

    override suspend fun recordAction(action: DrawAction): Result<DrawAction> {
        recordedActions += action
        return Result.success(action)
    }

    override suspend fun undoAction(roomId: String, userId: String): Result<Unit> {
        undoCalls += roomId to userId
        return Result.success(Unit)
    }

    override suspend fun redoAction(roomId: String, userId: String): Result<Unit> {
        redoCalls += roomId to userId
        return Result.success(Unit)
    }

    override suspend fun saveCanvasImage(roomId: String, imageBytes: ByteArray): Result<String> {
        savedImages += roomId to imageBytes
        return Result.success("https://example.invalid/$roomId.png")
    }
}
