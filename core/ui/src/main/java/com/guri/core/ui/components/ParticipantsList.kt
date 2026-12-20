package com.guri.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.guri.core.model.Participant

/**
 * Displays the participants of a room, with an admin-only kick affordance and, on everyone
 * else's row, a "More" menu to report or block them.
 * Reused both in the room lobby and in the in-canvas participants sheet.
 */
@Composable
fun ParticipantsList(
    participants: List<Participant>,
    currentUserId: String,
    isCurrentUserAdmin: Boolean,
    onKick: (String) -> Unit,
    modifier: Modifier = Modifier,
    blockedUserIds: Set<String> = emptySet(),
    onReport: (Participant) -> Unit = {},
    onBlock: (Participant) -> Unit = {},
    onUnblock: (Participant) -> Unit = {}
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(participants, key = { it.userId }) { participant ->
            val isSelf = participant.userId == currentUserId
            ParticipantRow(
                participant = participant,
                canKick = isCurrentUserAdmin && !isSelf,
                onKick = { onKick(participant.userId) },
                isBlocked = participant.userId in blockedUserIds,
                showMoreMenu = !isSelf,
                onReport = { onReport(participant) },
                onBlock = { onBlock(participant) },
                onUnblock = { onUnblock(participant) }
            )
        }
    }
}

@Composable
private fun ParticipantRow(
    participant: Participant,
    canKick: Boolean,
    onKick: () -> Unit,
    isBlocked: Boolean,
    showMoreMenu: Boolean,
    onReport: () -> Unit,
    onBlock: () -> Unit,
    onUnblock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val avatarColor = Color(participant.color.takeIf { it != -1 } ?: 0xFF808080.toInt())

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(avatarColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = participant.userName.take(1).uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        text = participant.userName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val status = when {
                        isBlocked -> "Blocked"
                        !participant.isActive -> "Offline"
                        else -> null
                    }
                    if (status != null) {
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                if (participant.isAdmin) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Admin",
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(16.dp),
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canKick) {
                    IconButton(onClick = onKick) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Kick ${participant.userName}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (showMoreMenu) {
                    ParticipantMoreMenu(
                        userName = participant.userName,
                        isBlocked = isBlocked,
                        onReport = onReport,
                        onBlock = onBlock,
                        onUnblock = onUnblock
                    )
                }
            }
        }
    }
}

@Composable
private fun ParticipantMoreMenu(
    userName: String,
    isBlocked: Boolean,
    onReport: () -> Unit,
    onBlock: () -> Unit,
    onUnblock: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "More options for $userName",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Report $userName") },
                leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null) },
                onClick = {
                    expanded = false
                    onReport()
                }
            )
            if (isBlocked) {
                DropdownMenuItem(
                    text = { Text("Unblock $userName") },
                    leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onUnblock()
                    }
                )
            } else {
                DropdownMenuItem(
                    text = { Text("Block $userName") },
                    leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onBlock()
                    }
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ParticipantsListPreview() {
    ParticipantsList(
        participants = listOf(
            Participant(userId = "1", userName = "Alex", isAdmin = true, color = 0xFFFF0000.toInt()),
            Participant(userId = "2", userName = "Sam", color = 0xFF0000FF.toInt())
        ),
        currentUserId = "1",
        isCurrentUserAdmin = true,
        onKick = {}
    )
}
