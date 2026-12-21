package com.guri.core.network

import com.guri.core.common.game.GuessGame
import com.guri.core.model.GameState
import com.guri.core.network.service.impl.GameNetworkServiceImpl
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** GameNetworkServiceImpl against the emulators: who may move the game on, and the transactions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameNetworkServiceImplTest {

    @Before
    fun skipWithoutEmulators() = FirebaseEmulator.assumeRunning()

    private fun FirebaseEmulator.games() = GameNetworkServiceImpl(database)

    /** Alice hosts, Bob draws first. */
    private fun newGame(host: FirebaseEmulator, drawer: FirebaseEmulator) = GameState(
        gameId = "g1",
        status = GameState.Status.CHOOSING,
        players = listOf(drawer.uid, host.uid),
        playerNames = mapOf(drawer.uid to "Bob", host.uid to "Alice"),
        totalTurns = 2,
        turn = 0,
        drawerId = drawer.uid,
        phaseEndsAt = 10_000,
        drawers = mapOf(GuessGame.turnKey(0) to drawer.uid)
    )

    @Test
    fun aStartedGame_readsBackTheSameOnEveryPhone() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()
        val game = newGame(alice, bob)

        alice.games().startGame(room.id, game).get()

        // Lists, maps keyed "t0" and the enum all survive the trip.
        assertEquals(game, bob.games().observeGame(room.id).awaitValue { it != null })
    }

    @Test
    fun onlyTheHost_canStartAGame() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()

        bob.games().startGame(room.id, newGame(alice, bob)).assertRefused()
    }

    @Test
    fun updateGame_movesOnOnlyFromTheExpectedPhase() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()
        val game = newGame(alice, bob)
        alice.games().startGame(room.id, game).get()
        val drawing = game.copy(status = GameState.Status.DRAWING, wordHash = "abc", wordPattern = "___", phaseEndsAt = 20_000)

        // The drawer picks a word.
        assertTrue(bob.games().updateGame(room.id, 0, GameState.Status.CHOOSING, drawing).get())
        // The host's timeout for the choosing phase comes too late and changes nothing.
        val timedOut = game.copy(status = GameState.Status.ROUND_OVER)
        assertFalse(alice.games().updateGame(room.id, 0, GameState.Status.CHOOSING, timedOut).get())

        assertEquals(drawing, alice.games().observeGame(room.id).awaitValue { it?.status == GameState.Status.DRAWING })
    }

    @Test
    fun twoStepsAtOnce_onlyOneWins() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()
        val game = newGame(alice, bob)
        alice.games().startGame(room.id, game).get()
        val chosen = game.copy(status = GameState.Status.DRAWING, wordHash = "abc", wordPattern = "___")
        val timedOut = game.copy(status = GameState.Status.ROUND_OVER, revealedWord = "")

        val drawerWon = async { bob.games().updateGame(room.id, 0, GameState.Status.CHOOSING, chosen).get() }
        val hostWon = async { alice.games().updateGame(room.id, 0, GameState.Status.CHOOSING, timedOut).get() }

        assertEquals("exactly one step applied", 1, listOf(drawerWon.await(), hostWon.await()).count { it })
        val stored = alice.games().observeGame(room.id).awaitValue { it?.status != GameState.Status.CHOOSING }
        assertEquals(if (drawerWon.await()) chosen else timedOut, stored)
    }

    @Test
    fun aCorrectGuess_isRecordedOnce_andKeptByLaterSteps() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val carol = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()
        val game = newGame(alice, bob).copy(status = GameState.Status.DRAWING)
        alice.games().startGame(room.id, game).get()

        carol.games().recordCorrectGuess(room.id, 0, carol.uid, 12_345).get()
        // A guesser can't change their time, guess for someone else, or touch the rest of the game.
        // (The host and the drawer can write the whole node, guesses included: that is how they move it on.)
        carol.games().recordCorrectGuess(room.id, 0, carol.uid, 99_999).assertRefused()
        carol.games().recordCorrectGuess(room.id, 0, alice.uid, 1).assertRefused()
        carol.games().endGame(room.id).assertRefused()

        val over = game.copy(status = GameState.Status.ROUND_OVER, revealedWord = "cat")
        assertTrue(bob.games().updateGame(room.id, 0, GameState.Status.DRAWING, over).get())

        val stored = alice.games().observeGame(room.id).awaitValue { it?.status == GameState.Status.ROUND_OVER }
        assertEquals(mapOf(GuessGame.turnKey(0) to mapOf(carol.uid to 12_345L)), stored?.guesses)
        assertEquals("cat", stored?.revealedWord)
    }

    @Test
    fun endGame_backToFreeDrawing() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.createdRoom()
        alice.games().startGame(room.id, newGame(alice, bob)).get()

        alice.games().endGame(room.id).get()

        assertNull(bob.games().observeGame(room.id).awaitValue { it == null })
    }

    @Test
    fun serverTimeOffset_isReported() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()

        withTimeout(20_000) { alice.games().observeServerTimeOffset().first() }
    }
}
