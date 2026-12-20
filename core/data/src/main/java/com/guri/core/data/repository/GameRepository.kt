package com.guri.core.data.repository

import com.guri.core.model.GameState
import com.guri.core.model.Result
import kotlinx.coroutines.flow.Flow

/** "Guess the drawing" games. The rules are in `core:common`'s `GuessGame`. */
interface GameRepository {

    /** The room's game, or null while there is none. */
    fun observeGame(roomId: String): Flow<Result<GameState?>>

    /** Replace the room's game with [game]. */
    suspend fun startGame(roomId: String, game: GameState): Result<Unit>

    /** Move the game on to [next] if it is still at [expectedTurn]/[expectedStatus]; Success(false) if not. */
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

    /** This phone's clock offset from the server's, in milliseconds. */
    fun observeServerTimeOffset(): Flow<Long>
}
