package com.guri.core.network

import com.guri.core.model.ChatMessage
import com.guri.core.model.CursorPosition
import com.guri.core.model.DrawAction
import com.guri.core.model.DrawPath
import com.guri.core.network.service.impl.CanvasNetworkServiceImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * CanvasNetworkServiceImpl against the emulators: strokes, undo, cursors and chat.
 *
 * saveCanvasImage isn't tested here: the Storage SDK finds its upload URL with a case-sensitive
 * header lookup that works on Android's HTTP stack but not on the desktop JVM's, which Robolectric
 * uses, so every upload fails in a JVM test. The Storage rules are tested in firebase/rules-tests.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CanvasNetworkServiceImplTest {

    @Before
    fun skipWithoutEmulators() = FirebaseEmulator.assumeRunning()

    private fun FirebaseEmulator.canvas() = CanvasNetworkServiceImpl(database, storage)

    private fun FirebaseEmulator.stroke(roomId: String, x: Float = 1f) = DrawPath(
        roomId = roomId, userId = uid, userName = "Alice", color = 0xFFE5533D.toInt(), strokeWidth = 8f,
        points = listOf(DrawPath.Point(x, 2f), DrawPath.Point(x + 10f, 20.5f)),
        toolType = DrawPath.ToolType.PEN
    )

    /** Draws a stroke and records it for undo, as CanvasViewModel does. */
    private suspend fun FirebaseEmulator.draw(roomId: String, x: Float = 1f, at: Long = System.currentTimeMillis()): DrawPath {
        val path = canvas().addPath(stroke(roomId, x).copy(timestamp = at)).get()
        canvas().recordAction(DrawAction(roomId = roomId, userId = uid, pathId = path.id, timestamp = at)).get()
        return path
    }

    @Test
    fun aStroke_reachesTheOtherPhoneIntact() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()

        val drawn = alice.draw(room.id)

        val seen = bob.canvas().observeCanvasState(room.id).awaitValue { it.paths.isNotEmpty() }.paths.single()
        assertEquals(drawn, seen)
        assertEquals(0xFFE5533D.toInt(), seen.color)
        assertFalse(seen.isDeleted)
    }

    @Test
    fun undo_hidesYourNewestStroke_andRedoShowsItAgain() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()
        bob.rooms().joinRoom(room.id, bob.uid, "Bob", null).get()
        val older = alice.draw(room.id, x = 1f, at = 1_000)
        val newer = alice.draw(room.id, x = 50f, at = 2_000)
        val bobs = bob.draw(room.id, x = 90f, at = 3_000)

        alice.canvas().undoAction(room.id, alice.uid).get()

        // isDeleted must survive the round trip (it once always read back false: see CLAUDE.md).
        val afterUndo = bob.canvas().observeCanvasState(room.id)
            .awaitValue { state -> state.paths.size == 3 && state.paths.any { it.id == newer.id && it.isDeleted } }
        assertEquals(setOf(newer.id), afterUndo.paths.filter { it.isDeleted }.map { it.id }.toSet())
        assertFalse(afterUndo.paths.first { it.id == older.id }.isDeleted)
        assertFalse(afterUndo.paths.first { it.id == bobs.id }.isDeleted)

        alice.canvas().redoAction(room.id, alice.uid).get()

        val afterRedo = bob.canvas().observeCanvasState(room.id)
            .awaitValue { state -> state.paths.size == 3 && state.paths.none { it.isDeleted } }
        assertEquals(listOf(older.id, newer.id, bobs.id), afterRedo.paths.map { it.id })
    }

    @Test
    fun clearCanvas_hidesEveryStroke() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()
        repeat(3) { alice.draw(room.id, x = it * 10f) }

        alice.canvas().clearCanvas(room.id).get()

        val state = alice.canvas().observeCanvasState(room.id).awaitValue { s -> s.paths.size == 3 && s.paths.all { it.isDeleted } }
        assertEquals(3, state.paths.size)
    }

    @Test
    fun aLockedCanvas_onlyTakesTheCreatorsStrokes() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()
        bob.rooms().joinRoom(room.id, bob.uid, "Bob", null).get()
        alice.rooms().setRoomLocked(room.id, true).get()

        assertTrue(bob.canvas().observeCanvasState(room.id).awaitValue { it.isLocked }.isLocked)
        bob.canvas().addPath(bob.stroke(room.id)).assertRefused()
        alice.canvas().addPath(alice.stroke(room.id)).get()
    }

    @Test
    fun cursors_appearAndGoAway() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()
        val cursor = CursorPosition(roomId = room.id, userId = alice.uid, userName = "Alice", x = 12.5f, y = 40f, color = 7)

        alice.canvas().updateCursorPosition(cursor).get()
        assertEquals(cursor, bob.canvas().observeCursorPositions(room.id).awaitValue { it.isNotEmpty() }.single())

        alice.canvas().removeCursorPosition(room.id, alice.uid).get()
        bob.canvas().observeCursorPositions(room.id).awaitValue { it.isEmpty() }

        // Nobody can move someone else's cursor.
        bob.canvas().updateCursorPosition(cursor).assertRefused()
    }

    @Test
    fun chat_arrivesInOrder() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()

        bob.canvas().addChatMessage(ChatMessage(roomId = room.id, userId = bob.uid, userName = "Bob", message = "second", timestamp = 2_000)).get()
        alice.canvas().addChatMessage(ChatMessage(roomId = room.id, userId = alice.uid, userName = "Alice", message = "first", timestamp = 1_000)).get()

        val messages = alice.canvas().observeChatMessages(room.id).awaitValue { it.size == 2 }
        assertEquals(listOf("first", "second"), messages.map { it.message })
        assertTrue(messages.all { it.id.isNotBlank() && it.type == ChatMessage.MessageType.TEXT })
    }
}
