package com.guri.feature.canvas.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guri.core.common.game.GuessGame
import com.guri.core.model.GameState
import com.guri.core.model.GameState.Status

/** How many leaderboard rows the end-of-game card shows. */
private const val LEADERBOARD_ROWS = 5

/**
 * The game's strip above the canvas: whose turn it is, the timer, and what this player can do now
 * (choose a word, guess, wait), or the results once the game is over.
 */
@Composable
fun GameBanner(
    game: GameState,
    currentUserId: String,
    secondsLeft: Int,
    wordChoices: List<String>,
    myWord: String?,
    myCorrectGuess: String?,
    isHost: Boolean,
    nameOf: (String) -> String,
    onChooseWord: (String) -> Unit,
    onGuess: (String) -> Unit,
    onPlayAgain: () -> Unit,
    onEndGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDrawer = game.drawerId == currentUserId
    val drawerName = nameOf(game.drawerId)
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (game.status != Status.FINISHED) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Turn ${game.turn + 1} of ${game.totalTurns} · ${if (isDrawer) "You're" else "$drawerName is"} drawing",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TimerChip(secondsLeft)
                }
            }

            when (game.status) {
                Status.CHOOSING -> if (isDrawer) {
                    Headline("Pick a word to draw")
                    wordChoices.forEach { word ->
                        Button(
                            onClick = { onChooseWord(word) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(word.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium) }
                    }
                } else {
                    Headline("$drawerName is choosing a word…")
                }

                Status.DRAWING -> when {
                    isDrawer -> {
                        Headline("Draw: ${myWord?.uppercase() ?: "your word"}")
                        GuessedCount(game, nameOf)
                    }
                    myCorrectGuess != null -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Headline("You got it: ${myCorrectGuess.uppercase()}")
                        }
                        GuessedCount(game, nameOf)
                    }
                    else -> {
                        WordPattern(game.wordPattern)
                        GuessField(onGuess)
                    }
                }

                Status.ROUND_OVER -> {
                    Headline(
                        if (game.revealedWord.isNotEmpty()) "The word was ${game.revealedWord.uppercase()}"
                        else "Time's up!"
                    )
                    val guessers = GuessGame.guessersThisTurn(game)
                    Text(
                        if (guessers.isEmpty()) "Nobody guessed it this time."
                        else "Guessed by ${guessers.joinToString { nameOf(it) }}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Status.FINISHED -> Results(game, currentUserId, isHost, nameOf, onPlayAgain, onEndGame)
            }
        }
    }
}

@Composable
private fun Headline(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun TimerChip(secondsLeft: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surface, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$secondsLeft seconds left" }
    ) {
        Icon(
            Icons.Filled.Timer,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "$secondsLeft",
            style = MaterialTheme.typography.labelLarge,
            color = if (secondsLeft <= 10) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** "_ _ _   _ _ _ _ _" plus the letter count: the only clue a guesser gets besides the drawing. */
@Composable
private fun WordPattern(pattern: String) {
    val letters = pattern.count { it == '_' }
    val words = pattern.split(' ')
    Column {
        Text(
            words.joinToString("   ") { word -> word.toCharArray().joinToString(" ") },
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.semantics {
                contentDescription = if (words.size > 1) "$letters letters, ${words.size} words" else "$letters letters"
            }
        )
        Text(
            if (words.size > 1) "$letters letters, ${words.size} words" else "$letters letters",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun GuessField(onGuess: (String) -> Unit) {
    var guess by rememberSaveable { mutableStateOf("") }
    val send = {
        if (guess.isNotBlank()) {
            onGuess(guess)
            guess = ""
        }
    }
    OutlinedTextField(
        value = guess,
        onValueChange = { guess = it },
        placeholder = { Text("Type your guess") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { send() }),
        trailingIcon = {
            IconButton(onClick = send, enabled = guess.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send guess")
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun GuessedCount(game: GameState, nameOf: (String) -> String) {
    val guessers = GuessGame.guessersThisTurn(game)
    Text(
        when (guessers.size) {
            0 -> "Nobody has guessed yet"
            1 -> "${nameOf(guessers.first())} guessed it"
            else -> "${guessers.size} people guessed it"
        },
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun Results(
    game: GameState,
    currentUserId: String,
    isHost: Boolean,
    nameOf: (String) -> String,
    onPlayAgain: () -> Unit,
    onEndGame: () -> Unit
) {
    val board = GuessGame.leaderboard(game)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        val winners = GuessGame.winners(game)
        Headline(
            when (winners.size) {
                0 -> "Game over! Nobody scored"
                1 -> "${nameOf(winners.single())} wins!"
                else -> "It's a tie!"
            }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        board.take(LEADERBOARD_ROWS).forEachIndexed { index, (userId, points) ->
            val isMe = userId == currentUserId
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                ) { Text("${index + 1}", style = MaterialTheme.typography.labelMedium) }
                Spacer(Modifier.width(10.dp))
                Text(
                    if (isMe) "${nameOf(userId)} (you)" else nameOf(userId),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isMe) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text("$points", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    if (isHost) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onEndGame,
                // Material 3.5 made outlined buttons grey; keep this one in the brand colour.
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f)
            ) { Text("Free drawing") }
            FilledTonalButton(
                onClick = onPlayAgain,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.weight(1f)
            ) { Text("Play again") }
        }
    } else {
        Text("Waiting for the host to play again…", style = MaterialTheme.typography.bodyMedium)
    }
}
