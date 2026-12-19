package com.guri.core.model

/**
 * Data class representing a user in the app
 *
 * `is`-prefixed Booleans are `@JvmField` so Firebase stores and reads them under that exact name (see CLAUDE.md).
 */
data class User(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    @JvmField val isAnonymous: Boolean = false
) 