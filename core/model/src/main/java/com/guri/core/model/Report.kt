package com.guri.core.model

/**
 * A report about another user's behaviour, written to Firestore `reports/{id}`.
 * Nobody can read reports from the app (see the Firestore rules in README.md): the
 * project owner reviews them in the Firebase console.
 */
data class Report(
    val id: String = "",
    val reporterId: String = "",
    val reportedUserId: String = "",
    val reportedUserName: String = "",
    val roomId: String = "",
    val reason: Reason = Reason.OTHER,
    val details: String = "",
    /** Set when a chat message was reported, so the reviewer sees what was said. */
    val messageId: String? = null,
    val messageText: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    enum class Reason {
        SPAM,
        HARASSMENT,
        INAPPROPRIATE_DRAWING,
        INAPPROPRIATE_MESSAGE,
        OTHER
    }
}
