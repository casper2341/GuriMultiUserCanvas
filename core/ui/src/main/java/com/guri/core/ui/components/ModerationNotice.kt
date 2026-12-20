package com.guri.core.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/**
 * A one-shot message after reporting or blocking someone, shown in a snackbar.
 * When [undoBlockUserId] is set, the snackbar offers "Undo", which unblocks that user.
 */
data class ModerationNotice(
    val message: String,
    val undoBlockUserId: String? = null
)

/** Snackbar text for the common moderation outcomes, shared by the lobby and the canvas. */
object ModerationMessages {
    fun reported(userName: String, alsoBlocked: Boolean): String =
        if (alsoBlocked) "Thanks for reporting. You won't see $userName's drawings or messages anymore."
        else "Thanks for reporting. We'll review it."

    const val REPORT_FAILED = "Couldn't send the report. Check your connection and try again."

    fun blocked(userName: String) = "Blocked $userName. You won't see their drawings or messages."

    fun blockFailed(userName: String) = "Couldn't block $userName. Try again."

    fun unblocked(userName: String) = "Unblocked $userName."

    fun unblockFailed(userName: String) = "Couldn't unblock $userName. Try again."
}

/**
 * Shows [notice] in [snackbarHostState] (with "Undo" when it offers one), then calls [onShown]
 * so the ViewModel can clear it.
 */
@Composable
fun ModerationNoticeEffect(
    notice: ModerationNotice?,
    snackbarHostState: SnackbarHostState,
    onUndoBlock: (userId: String) -> Unit,
    onShown: () -> Unit
) {
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = notice.message,
            actionLabel = if (notice.undoBlockUserId != null) "Undo" else null,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) notice.undoBlockUserId?.let(onUndoBlock)
        onShown()
    }
}
