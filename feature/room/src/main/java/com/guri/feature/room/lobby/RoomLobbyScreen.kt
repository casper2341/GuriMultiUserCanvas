package com.guri.feature.room.lobby

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.guri.core.common.AppConstants
import com.guri.core.common.RoomInvite
import com.guri.core.ui.components.ModerationNoticeEffect
import com.guri.core.ui.components.ParticipantsList
import com.guri.core.ui.components.ReportDialog
import com.guri.core.ui.components.ReportTarget
import com.guri.core.ui.components.StartGameDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomLobbyScreen(
    onEnterCanvas: (String) -> Unit,
    onLeaveRoom: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoomLobbyViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val clipboard = LocalClipboard.current
    val snackbarHostState = remember { SnackbarHostState() }
    var reportTarget by remember { mutableStateOf<ReportTarget?>(null) }
    var showInvite by remember { mutableStateOf(false) }
    var showStartGame by remember { mutableStateOf(false) }

    // A game just started: everyone in the lobby goes to the canvas to play.
    LaunchedEffect(uiState.enterCanvasForGame) {
        if (uiState.enterCanvasForGame) {
            viewModel.onEnteredCanvasForGame()
            uiState.room?.let { onEnterCanvas(it.id) }
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeError()
        }
    }
    val scope = rememberCoroutineScope()

    ModerationNoticeEffect(
        notice = uiState.moderationNotice,
        snackbarHostState = snackbarHostState,
        onUndoBlock = viewModel::unblockUser,
        onShown = viewModel::consumeModerationNotice
    )

    LaunchedEffect(uiState.wasKicked, uiState.roomEnded) {
        if (uiState.wasKicked || uiState.roomEnded) {
            onLeaveRoom()
        }
    }

    // The back arrow and the system back button both leave the room (ending it for the creator),
    // so nobody is left behind as a "ghost" participant.
    val leaveRoom = {
        viewModel.leaveRoom()
        onLeaveRoom()
    }
    BackHandler(onBack = leaveRoom)

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(uiState.room?.name ?: "Room", style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = leaveRoom) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            uiState.room?.let { room ->
                // Room code "ticket" card — the visual centerpiece for sharing with friends.
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "ROOM CODE",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = RoomInvite.displayCode(room.code),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            IconButton(onClick = {
                                scope.launch { clipboard.setClipEntry(ClipData.newPlainText("Room code", room.code).toClipEntry()) }
                            }) {
                                Icon(
                                    Icons.Filled.ContentCopy,
                                    contentDescription = "Copy room code",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = { showInvite = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null)
                            Text("Invite friends", modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }

                if (uiState.isAdmin) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Text("Lock room", style = MaterialTheme.typography.titleMedium)
                            }
                            Switch(
                                checked = room.isLocked,
                                onCheckedChange = { viewModel.toggleLock() },
                                colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            }

            GameCard(
                isGameRunning = uiState.isGameRunning,
                isHost = uiState.isAdmin,
                canStart = uiState.canStartGame,
                onJoinGame = { uiState.room?.let { onEnterCanvas(it.id) } },
                onStartGame = { showStartGame = true }
            )

            Text(
                text = "Participants (${uiState.participants.size}/" +
                    "${uiState.room?.maxParticipants ?: AppConstants.MAX_ROOM_PARTICIPANTS})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)
            )

            ParticipantsList(
                participants = uiState.participants,
                currentUserId = uiState.currentUserId,
                isCurrentUserAdmin = uiState.isAdmin,
                onKick = viewModel::kick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                blockedUserIds = uiState.blockedUserIds,
                onReport = { reportTarget = ReportTarget(it.userId, it.userName) },
                onBlock = { viewModel.blockUser(it.userId, it.userName) },
                onUnblock = { viewModel.unblockUser(it.userId) }
            )

            Button(
                onClick = { uiState.room?.let { onEnterCanvas(it.id) } },
                enabled = uiState.room != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
            ) {
                Icon(Icons.Filled.Brush, contentDescription = null)
                Text(
                    "Enter Canvas",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
        }
    }

    if (showStartGame) {
        StartGameDialog(
            playerCount = uiState.participants.size,
            onDismiss = { showStartGame = false },
            onStart = { rounds ->
                showStartGame = false
                viewModel.startGame(rounds)
            }
        )
    }

    val invitedRoom = uiState.room
    if (showInvite && invitedRoom != null) {
        InviteDialog(
            room = invitedRoom,
            onDismiss = { showInvite = false },
            onLinkCopied = { scope.launch { snackbarHostState.showSnackbar("Invite link copied") } }
        )
    }

    reportTarget?.let { target ->
        ReportDialog(
            userName = target.userName,
            isAlreadyBlocked = target.userId in uiState.blockedUserIds,
            onDismiss = { reportTarget = null },
            onSubmit = { reason, details, alsoBlock ->
                viewModel.reportUser(target.userId, target.userName, reason, details, alsoBlock)
                reportTarget = null
            }
        )
    }
}

/**
 * "Guess the drawing": the host starts it from here; while it's on, everyone can jump in.
 * Guests see nothing until a game is running.
 */
@Composable
private fun GameCard(
    isGameRunning: Boolean,
    isHost: Boolean,
    canStart: Boolean,
    onJoinGame: () -> Unit,
    onStartGame: () -> Unit
) {
    if (!isGameRunning && !isHost) return
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Extension,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("Guess the drawing", style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        isGameRunning -> "A game is on!"
                        canStart -> "Take turns drawing a secret word"
                        else -> "Needs at least 2 players"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isGameRunning) {
                FilledTonalButton(onClick = onJoinGame) { Text("Join game") }
            } else {
                FilledTonalButton(onClick = onStartGame, enabled = canStart) { Text("Play") }
            }
        }
    }
}
