package com.guri.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.guri.core.model.Report

/** How a [Report.Reason] reads in the app. */
fun Report.Reason.label(): String = when (this) {
    Report.Reason.SPAM -> "Spam"
    Report.Reason.HARASSMENT -> "Bullying or harassment"
    Report.Reason.INAPPROPRIATE_DRAWING -> "Inappropriate drawing"
    Report.Reason.INAPPROPRIATE_MESSAGE -> "Inappropriate message"
    Report.Reason.OTHER -> "Something else"
}

/**
 * Who (and, for a chat message, what) the open report dialog is about.
 * Held by a screen while the dialog is showing.
 */
data class ReportTarget(
    val userId: String,
    val userName: String,
    val messageId: String? = null,
    val messageText: String? = null
)

/** Longest text a reporter can add, so a report document stays small. */
const val REPORT_DETAILS_MAX_LENGTH = 500

/**
 * Asks why [userName] is being reported. [messageText] is set when a chat message is being
 * reported; it is shown so the reporter can see what they are reporting.
 *
 * [onSubmit] gets the chosen reason, the optional details and whether to block the person too.
 * "Also block" starts unticked: reporting and blocking are separate choices, so a report (say,
 * one child reporting another) never hides someone's drawings without the reporter asking for it.
 */
@Composable
fun ReportDialog(
    userName: String,
    onDismiss: () -> Unit,
    onSubmit: (reason: Report.Reason, details: String, alsoBlock: Boolean) -> Unit,
    messageText: String? = null,
    isAlreadyBlocked: Boolean = false
) {
    var reason by rememberSaveable { mutableStateOf<Report.Reason?>(null) }
    var details by rememberSaveable { mutableStateOf("") }
    var alsoBlock by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(if (messageText != null) "Report message?" else "Report $userName?") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (messageText != null) {
                    Text(
                        text = "$userName: \u201C$messageText\u201D",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Reports go to the Guri Canvas team for review. $userName isn't told who reported them.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(modifier = Modifier.selectableGroup()) {
                    Report.Reason.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = reason == option,
                                    onClick = { reason = option },
                                    role = Role.RadioButton
                                )
                                .padding(vertical = 2.dp)
                        ) {
                            RadioButton(selected = reason == option, onClick = null)
                            Text(
                                text = option.label(),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(REPORT_DETAILS_MAX_LENGTH) },
                    label = { Text("Anything else? (optional)") },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isAlreadyBlocked) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = alsoBlock,
                                onValueChange = { alsoBlock = it },
                                role = Role.Checkbox
                            )
                    ) {
                        Checkbox(checked = alsoBlock, onCheckedChange = null)
                        Text(
                            text = "Also block $userName",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { reason?.let { onSubmit(it, details.trim(), alsoBlock && !isAlreadyBlocked) } },
                enabled = reason != null,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text("Report") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
