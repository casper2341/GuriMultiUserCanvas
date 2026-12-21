package com.guri.core.network

import com.guri.core.common.AppConstants
import com.guri.core.model.DrawRoom
import com.guri.core.model.Result
import com.guri.core.network.service.impl.RoomNetworkServiceImpl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeout

/** Helpers shared by the emulator tests. */

fun <T> Result<T>.get(): T = when (this) {
    is Result.Success -> data
    is Result.Error -> throw AssertionError("expected success", exception)
    Result.Loading -> throw AssertionError("expected success, got Loading")
}

fun <T> Result<T>.assertRefused() {
    if (this !is Result.Error) throw AssertionError("expected the write to be refused, got $this")
}

/** The first value of a live listener that matches [predicate], as another phone would see it. */
suspend fun <T> Flow<Result<T>>.awaitValue(timeoutMillis: Long = 20_000, predicate: (T) -> Boolean = { true }): T =
    withTimeout(timeoutMillis) { filterIsInstance<Result.Success<T>>().map { it.data }.first(predicate) }

/** The first error a live listener sends, e.g. when the rules refuse to let this user read. */
suspend fun <T> Flow<Result<T>>.awaitError(timeoutMillis: Long = 20_000): Throwable =
    withTimeout(timeoutMillis) { filterIsInstance<Result.Error>().first().exception }

/** A room code no other test has used (the emulator's data lasts the whole run). */
fun uniqueCode(): String =
    (1..AppConstants.ROOM_CODE_LENGTH).map { AppConstants.ROOM_CODE_CHARS.random() }.joinToString("")

fun FirebaseEmulator.rooms() = RoomNetworkServiceImpl(firestore, database)

fun FirebaseEmulator.newRoom(code: String = "") =
    DrawRoom(code = code, name = "Test room", creatorId = uid, creatorName = "Alice")

/** A room created by this user, as the app does it (with the canvas node the canvas rules read). */
suspend fun FirebaseEmulator.createdRoom(): DrawRoom = rooms().createRoom(newRoom(uniqueCode())).get()
