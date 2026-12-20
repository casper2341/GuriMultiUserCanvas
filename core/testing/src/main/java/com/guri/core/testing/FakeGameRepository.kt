package com.guri.core.testing

import com.guri.core.data.repository.GameRepository
import com.guri.core.model.GameState
import com.guri.core.model.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * An in-memory game that behaves like the real one: [updateGame] only applies when the turn and
 * status still match, and keeps the guesses already recorded. Tests assign [game] to push an
 * update from "another phone".
 */
class FakeGameRepository : GameRepository {

    val game = MutableStateFlow<Result<GameState?>>(Result.success(null))
    val serverTimeOffset = MutableStateFlow(0L)

    val startedGames = mutableListOf<GameState>()
    val updates = mutableListOf<GameState>()
    val recordedGuesses = mutableListOf<Triple<Int, String, Long>>()
    var endGameCalls = 0

    var startError: Throwable? = null

    private val current: GameState? get() = (game.value as? Result.Success)?.data

    override fun observeGame(roomId: String): Flow<Result<GameState?>> = game

    override suspend fun startGame(roomId: String, game: GameState): Result<Unit> {
        startError?.let { return Result.error(it) }
        startedGames += game
        this.game.value = Result.success(game)
        return Result.success(Unit)
    }

    override suspend fun updateGame(
        roomId: String,
        expectedTurn: Int,
        expectedStatus: GameState.Status,
        next: GameState
    ): Result<Boolean> {
        val now = current
        if (now == null || now.turn != expectedTurn || now.status != expectedStatus) return Result.success(false)
        updates += next
        game.value = Result.success(next.copy(guesses = now.guesses))
        return Result.success(true)
    }

    override suspend fun recordCorrectGuess(roomId: String, turn: Int, userId: String, at: Long): Result<Unit> {
        recordedGuesses += Triple(turn, userId, at)
        current?.let { now ->
            val key = "t$turn"
            val turnGuesses = now.guesses[key].orEmpty() + (userId to at)
            game.value = Result.success(now.copy(guesses = now.guesses + (key to turnGuesses)))
        }
        return Result.success(Unit)
    }

    override suspend fun endGame(roomId: String): Result<Unit> {
        endGameCalls++
        game.value = Result.success(null)
        return Result.success(Unit)
    }

    override fun observeServerTimeOffset(): Flow<Long> = serverTimeOffset
}
