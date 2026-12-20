package com.guri.core.data.repository.impl

import com.guri.core.data.repository.GameRepository
import com.guri.core.model.GameState
import com.guri.core.model.Result
import com.guri.core.network.service.GameNetworkService
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GameRepositoryImpl @Inject constructor(
    private val gameNetworkService: GameNetworkService
) : GameRepository {

    override fun observeGame(roomId: String): Flow<Result<GameState?>> =
        gameNetworkService.observeGame(roomId)

    override suspend fun startGame(roomId: String, game: GameState): Result<Unit> =
        gameNetworkService.startGame(roomId, game)

    override suspend fun updateGame(
        roomId: String,
        expectedTurn: Int,
        expectedStatus: GameState.Status,
        next: GameState
    ): Result<Boolean> = gameNetworkService.updateGame(roomId, expectedTurn, expectedStatus, next)

    override suspend fun recordCorrectGuess(roomId: String, turn: Int, userId: String, at: Long): Result<Unit> =
        gameNetworkService.recordCorrectGuess(roomId, turn, userId, at)

    override suspend fun endGame(roomId: String): Result<Unit> = gameNetworkService.endGame(roomId)

    override fun observeServerTimeOffset(): Flow<Long> = gameNetworkService.observeServerTimeOffset()
}
