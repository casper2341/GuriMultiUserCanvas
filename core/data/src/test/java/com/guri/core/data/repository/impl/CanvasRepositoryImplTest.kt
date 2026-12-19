package com.guri.core.data.repository.impl

import com.guri.core.model.CanvasState
import com.guri.core.model.ChatMessage
import com.guri.core.model.CursorPosition
import com.guri.core.model.DrawAction
import com.guri.core.model.DrawPath
import com.guri.core.model.Result
import com.guri.core.network.service.CanvasNetworkService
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

/** CanvasRepositoryImpl passes every call straight to [CanvasNetworkService], results unchanged. */
class CanvasRepositoryImplTest {

    private val service = mockk<CanvasNetworkService>()
    private val repository = CanvasRepositoryImpl(service)
    private val path = DrawPath(id = "p1", roomId = "r1", userId = "u1")

    @Test
    fun addPath_returnsServiceResult() = runTest {
        val result = Result.success(path)
        coEvery { service.addPath(path) } returns result

        assertSame(result, repository.addPath(path))
    }

    @Test
    fun addPath_passesErrorsThrough() = runTest {
        val error = Result.error(IllegalStateException("Permission denied"))
        coEvery { service.addPath(path) } returns error

        assertSame(error, repository.addPath(path))
    }

    @Test
    fun removePath_keepsArgumentOrder() = runTest {
        coEvery { service.removePath("p1", "r1") } returns Result.success(Unit)

        repository.removePath("p1", "r1")

        coVerify(exactly = 1) { service.removePath("p1", "r1") }
    }

    @Test
    fun clearCanvas_delegates() = runTest {
        coEvery { service.clearCanvas("r1") } returns Result.success(Unit)

        repository.clearCanvas("r1")

        coVerify(exactly = 1) { service.clearCanvas("r1") }
    }

    @Test
    fun updateCursorPosition_passesThePosition() = runTest {
        val position = CursorPosition(roomId = "r1", userId = "u1", x = 10f, y = 20f)
        coEvery { service.updateCursorPosition(position) } returns Result.success(Unit)

        repository.updateCursorPosition(position)

        coVerify(exactly = 1) { service.updateCursorPosition(position) }
    }

    @Test
    fun removeCursorPosition_passesRoomAndUser() = runTest {
        coEvery { service.removeCursorPosition("r1", "u1") } returns Result.success(Unit)

        repository.removeCursorPosition("r1", "u1")

        coVerify(exactly = 1) { service.removeCursorPosition("r1", "u1") }
    }

    @Test
    fun observeCanvasState_returnsServiceFlow() = runTest {
        val state = Result.success(CanvasState(roomId = "r1", paths = listOf(path)))
        every { service.observeCanvasState("r1") } returns flowOf(state)

        assertEquals(state, repository.observeCanvasState("r1").first())
    }

    @Test
    fun observeCursorPositions_returnsServiceFlow() = runTest {
        val cursors = Result.success(listOf(CursorPosition(userId = "u2")))
        every { service.observeCursorPositions("r1") } returns flowOf(cursors)

        assertEquals(cursors, repository.observeCursorPositions("r1").first())
    }

    @Test
    fun addChatMessage_returnsServiceResult() = runTest {
        val message = ChatMessage(roomId = "r1", userId = "u1", message = "hi")
        val result = Result.success(message.copy(id = "m1"))
        coEvery { service.addChatMessage(message) } returns result

        assertSame(result, repository.addChatMessage(message))
    }

    @Test
    fun observeChatMessages_returnsServiceFlow() = runTest {
        val chat = Result.success(listOf(ChatMessage(id = "m1", message = "hi")))
        every { service.observeChatMessages("r1") } returns flowOf(chat)

        assertEquals(chat, repository.observeChatMessages("r1").first())
    }

    @Test
    fun recordAction_returnsServiceResult() = runTest {
        val action = DrawAction(roomId = "r1", userId = "u1", pathId = "p1")
        val result = Result.success(action.copy(id = "a1"))
        coEvery { service.recordAction(action) } returns result

        assertSame(result, repository.recordAction(action))
    }

    @Test
    fun undoAndRedo_passRoomAndUser() = runTest {
        coEvery { service.undoAction("r1", "u1") } returns Result.success(Unit)
        coEvery { service.redoAction("r1", "u1") } returns Result.success(Unit)

        repository.undoAction("r1", "u1")
        repository.redoAction("r1", "u1")

        coVerify(exactly = 1) { service.undoAction("r1", "u1") }
        coVerify(exactly = 1) { service.redoAction("r1", "u1") }
    }

    @Test
    fun saveCanvasImage_passesTheBytes() = runTest {
        val bytes = byteArrayOf(1, 2, 3)
        coEvery { service.saveCanvasImage("r1", bytes) } returns Result.success("https://example.invalid/r1.png")

        assertEquals(Result.success("https://example.invalid/r1.png"), repository.saveCanvasImage("r1", bytes))
        coVerify(exactly = 1) { service.saveCanvasImage("r1", bytes) }
    }
}
