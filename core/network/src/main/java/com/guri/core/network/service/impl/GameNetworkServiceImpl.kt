package com.guri.core.network.service.impl

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import com.guri.core.common.AppConstants
import com.guri.core.common.game.GuessGame
import com.guri.core.model.GameState
import com.guri.core.model.Result
import com.guri.core.network.service.GameNetworkService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class GameNetworkServiceImpl @Inject constructor(
    private val database: FirebaseDatabase
) : GameNetworkService {

    private fun gameRef(roomId: String) =
        database.getReference(AppConstants.FIREBASE_GAMES_PATH).child(roomId)

    override fun observeGame(roomId: String): Flow<Result<GameState?>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val game = try {
                    snapshot.getValue(GameState::class.java)
                } catch (e: Exception) {
                    trySend(Result.error(e))
                    return
                }
                trySend(Result.success(game))
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(Result.error(error.toException()))
            }
        }
        val ref = gameRef(roomId)
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    override suspend fun startGame(roomId: String, game: GameState): Result<Unit> = try {
        gameRef(roomId).setValue(game.toMap()).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.error(e)
    }

    override suspend fun updateGame(
        roomId: String,
        expectedTurn: Int,
        expectedStatus: GameState.Status,
        next: GameState
    ): Result<Boolean> = suspendCancellableCoroutine { continuation ->
        // doTransaction can run several times (first on the local cache, which may be empty, then
        // on the server's value): only its last run counts.
        var applied = false
        gameRef(roomId).runTransaction(object : Transaction.Handler {
            override fun doTransaction(currentData: MutableData): Transaction.Result {
                applied = false
                val turn = (currentData.child("turn").value as? Number)?.toInt()
                val status = currentData.child("status").value as? String
                if (turn != expectedTurn || status != expectedStatus.name) {
                    // Nothing to change; with an empty local cache the server's value comes back for another run.
                    return Transaction.success(currentData)
                }
                next.phaseFields().forEach { (key, value) -> currentData.child(key).value = value }
                applied = true
                return Transaction.success(currentData)
            }

            override fun onComplete(error: DatabaseError?, committed: Boolean, currentData: DataSnapshot?) {
                if (!continuation.isActive) return
                continuation.resume(
                    if (error != null) Result.error(error.toException()) else Result.success(committed && applied)
                )
            }
        })
    }

    override suspend fun recordCorrectGuess(roomId: String, turn: Int, userId: String, at: Long): Result<Unit> = try {
        gameRef(roomId).child("guesses").child(GuessGame.turnKey(turn)).child(userId).setValue(at).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.error(e)
    }

    override suspend fun endGame(roomId: String): Result<Unit> = try {
        gameRef(roomId).removeValue().await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.error(e)
    }

    override fun observeServerTimeOffset(): Flow<Long> = callbackFlow {
        val ref = database.getReference(".info/serverTimeOffset")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend((snapshot.value as? Number)?.toLong() ?: 0L)
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }
}

/** Everything but the guesses, which guessers write themselves. Enums as their names, as Firebase reads them. */
private fun GameState.phaseFields(): Map<String, Any?> = mapOf(
    "gameId" to gameId,
    "status" to status.name,
    "players" to players,
    "playerNames" to playerNames,
    "totalTurns" to totalTurns,
    "turn" to turn,
    "drawerId" to drawerId,
    "wordHash" to wordHash,
    "wordPattern" to wordPattern,
    "revealedWord" to revealedWord,
    "phaseEndsAt" to phaseEndsAt,
    "drawers" to drawers
)

private fun GameState.toMap(): Map<String, Any?> = phaseFields() + ("guesses" to guesses)
