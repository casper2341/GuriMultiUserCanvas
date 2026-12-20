package com.guri.core.network.service

import com.guri.core.model.GameState
import com.guri.core.model.Result
import kotlinx.coroutines.flow.Flow

/** "Guess the drawing" games, at `games/{roomId}` in the Realtime Database. */
interface GameNetworkService {

    /** The room's game, or null while there is none. */
    fun observeGame(roomId: String): Flow<Result<GameState?>>

    /** Replace the room's game with [game] (starting or restarting one). */
    suspend fun startGame(roomId: String, game: GameState): Result<Unit>

    /**
     * Move the game on to [next], but only if it is still at [expectedTurn] and [expectedStatus]
     * (a transaction): someone else's step may have got there first. Correct guesses are kept as
     * they are, never overwritten. Success(false) means the game had already moved on.
     */
    suspend fun updateGame(
        roomId: String,
        expectedTurn: Int,
        expectedStatus: GameState.Status,
        next: GameState
    ): Result<Boolean>

    /** Record [userId]'s correct guess on [turn] at server time [at]. */
    suspend fun recordCorrectGuess(roomId: String, turn: Int, userId: String, at: Long): Result<Unit>

    /** Back to free drawing. */
    suspend fun endGame(roomId: String): Result<Unit>

    /** How far this phone's clock is behind the server's, in milliseconds, so every phone shows the same timer. */
    fun observeServerTimeOffset(): Flow<Long>
}
