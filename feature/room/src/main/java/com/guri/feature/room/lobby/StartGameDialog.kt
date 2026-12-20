package com.guri.feature.room.lobby

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.guri.core.common.game.GuessGame

/** The host picks how many rounds before starting "Guess the drawing". */
@Composable
fun StartGameDialog(
    playerCount: Int,
    onDismiss: () -> Unit,
    onStart: (rounds: Int) -> Unit
) {
    var rounds by rememberSaveable { mutableIntStateOf(GuessGame.DEFAULT_ROUNDS) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Guess the drawing") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Take turns drawing a secret word while everyone else guesses. " +
                        "Guess fast for more points!",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Rounds",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Column(Modifier.selectableGroup()) {
                    GuessGame.ROUND_CHOICES.forEach { choice ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = rounds == choice,
                                    onClick = { rounds = choice },
                                    role = Role.RadioButton
                                )
                                .padding(vertical = 2.dp)
                        ) {
                            RadioButton(selected = rounds == choice, onClick = null)
                            Text(
                                roundsLabel(choice, playerCount),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onStart(rounds) }) { Text("Start game") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun roundsLabel(rounds: Int, players: Int): String {
    val minutes = (rounds * players * (GuessGame.CHOOSE_MILLIS / 2 + GuessGame.DRAW_MILLIS + GuessGame.REVEAL_MILLIS) / 60_000.0)
        .let { kotlin.math.ceil(it).toInt() }
    val each = if (rounds == 1) "Everyone draws once" else "Everyone draws $rounds times"
    return "$each · about $minutes min"
}
