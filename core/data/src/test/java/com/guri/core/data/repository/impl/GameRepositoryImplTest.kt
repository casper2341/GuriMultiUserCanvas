package com.guri.core.data.repository.impl

import com.guri.core.model.GameState
import com.guri.core.model.Result
import com.guri.core.network.service.GameNetworkService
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

/** GameRepositoryImpl passes every call straight to [GameNetworkService], results unchanged. */
class GameRepositoryImplTest {

    private val service = mockk<GameNetworkService>()
    private val repository = GameRepositoryImpl(service)
    private val game = GameState(gameId = "g1", players = listOf("me", "ana"), totalTurns = 2)

    @Test
    fun observeGame_isTheServicesFlow() = runTest {
        every { service.observeGame("r1") } returns flowOf(Result.success(game))

        assertEquals(Result.success(game), repository.observeGame("r1").first())
    }

    @Test
    fun startGame_passesTheGame() = runTest {
        coEvery { service.startGame("r1", game) } returns Result.success(Unit)

        assertEquals(Result.success(Unit), repository.startGame("r1", game))
        coVerify(exactly = 1) { service.startGame("r1", game) }
    }

    @Test
    fun updateGame_passesTheExpectedPhaseAndTheResult() = runTest {
        coEvery { service.updateGame("r1", 3, GameState.Status.DRAWING, game) } returns Result.success(false)

        assertEquals(Result.success(false), repository.updateGame("r1", 3, GameState.Status.DRAWING, game))
    }

    @Test
    fun recordCorrectGuess_passesErrorsThrough() = runTest {
        val error = Result.error(IllegalStateException("PERMISSION_DENIED"))
        coEvery { service.recordCorrectGuess("r1", 0, "ana", 42L) } returns error

        assertSame(error, repository.recordCorrectGuess("r1", 0, "ana", 42L))
    }

    @Test
    fun endGame_andServerTimeOffset_delegate() = runTest {
        coEvery { service.endGame("r1") } returns Result.success(Unit)
        every { service.observeServerTimeOffset() } returns flowOf(-120L)

        assertEquals(Result.success(Unit), repository.endGame("r1"))
        assertEquals(-120L, repository.observeServerTimeOffset().first())
    }
}
