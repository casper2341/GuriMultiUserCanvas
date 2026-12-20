package com.guri.core.model

/**
 * Someone the current user has blocked, stored at `users/{ownerId}/blocked/{userId}`.
 * Blocking is personal: the blocked person's strokes, cursor and chat messages are hidden
 * for the user who blocked them only.
 */
data class BlockedUser(
    val userId: String = "",
    val userName: String = "",
    val blockedAt: Long = System.currentTimeMillis()
)
