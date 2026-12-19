package com.guri.core.model

/**
 * Data class representing a drawing room
 *
 * `is`-prefixed Booleans are `@JvmField` so Firebase stores and reads them under that exact name (see CLAUDE.md).
 */
data class DrawRoom(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    @JvmField val isActive: Boolean = true,
    @JvmField val isLocked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val participantIds: List<String> = emptyList(),
    val maxParticipants: Int = 5
) 