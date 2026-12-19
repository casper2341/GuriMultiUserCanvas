package com.guri.core.model

/**
 * Data class representing a participant in a drawing room
 *
 * `is`-prefixed Booleans are `@JvmField` so Firebase stores and reads them under that exact name (see CLAUDE.md).
 */
data class Participant(
    val userId: String = "",
    val userName: String = "",
    val userPhotoUrl: String? = null,
    val roomId: String = "",
    val joinedAt: Long = System.currentTimeMillis(),
    @JvmField val isAdmin: Boolean = false,
    @JvmField val isActive: Boolean = true,
    val color: Int = -1 // The color assigned to the user in the room
) 