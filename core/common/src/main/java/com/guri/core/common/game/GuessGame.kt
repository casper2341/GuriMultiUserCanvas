package com.guri.core.common.game

import com.guri.core.model.GameState
import com.guri.core.model.GameState.Status
import java.security.MessageDigest
import kotlin.random.Random

/**
 * The rules of "Guess the drawing", as pure functions over [GameState] so every phone agrees and
 * the rules can be unit tested.
 *
 * Who writes what (there is no server code):
 * - The host's app moves the game on: [newGame], then [hostStep] on a clock tick.
 * - The drawer's app picks the word ([wordChosen]) and reveals it when the turn ends.
 * - A guesser's app checks a guess against the hash ([isCorrectGuess]) and records it.
 * Every write is conditional on the turn and status it was computed from, so the host and the
 * drawer can't overwrite each other's step.
 */
object GuessGame {
    const val MIN_PLAYERS = 2
    val ROUND_CHOICES = listOf(1, 2, 3)
    const val DEFAULT_ROUNDS = 2
    const val WORD_CHOICES = 3

    const val CHOOSE_MILLIS = 20_000L
    const val DRAW_MILLIS = 80_000L
    const val REVEAL_MILLIS = 6_000L

    /** Points for the first correct guess; each later guesser gets [GUESS_POINTS_STEP] fewer. */
    const val FIRST_GUESS_POINTS = 100
    const val GUESS_POINTS_STEP = 20
    const val MIN_GUESS_POINTS = 50
    /** The drawer's points for each person who guessed their word. */
    const val DRAWER_POINTS_PER_GUESS = 25

    fun turnKey(turn: Int): String = "t$turn"

    /** Lower case, letters and single spaces only: "  Ice-Cream! " and "ice cream" are the same guess. */
    fun normalize(text: String): String =
        text.lowercase()
            .replace(Regex("[^a-z ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** What's stored in place of the word. The room and turn are mixed in so a hash can't be reused. */
    fun hash(roomId: String, turn: Int, word: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("$roomId:$turn:${normalize(word)}".toByteArray())
            .joinToString("") { "%02x".format(it) }

    /** The word's shape, one underscore per letter: "ice cream" → "___ _____". */
    fun pattern(word: String): String = normalize(word).map { if (it == ' ') ' ' else '_' }.joinToString("")

    fun isCorrectGuess(roomId: String, game: GameState, guess: String): Boolean =
        normalize(guess).isNotEmpty() && hash(roomId, game.turn, guess) == game.wordHash

    /** Whether [text] gives [word] away: it contains the word as whole words ("cat" is not in "catch"). */
    fun spoils(text: String, word: String): Boolean {
        val needle = normalize(word)
        return needle.isNotEmpty() && " ${normalize(text)} ".contains(" $needle ")
    }

    /** [WORD_CHOICES] different words for the drawer to choose from. */
    fun wordChoices(random: Random = Random.Default): List<String> =
        GameWords.ALL.shuffled(random).take(WORD_CHOICES)

    /** A new game, its first drawer choosing. [players] are (userId, name) in drawing order. */
    fun newGame(players: List<Pair<String, String>>, rounds: Int, now: Long): GameState {
        val ids = players.map { it.first }
        return GameState(
            gameId = now.toString(),
            status = Status.CHOOSING,
            players = ids,
            playerNames = players.toMap(),
            totalTurns = ids.size * rounds,
            turn = 0,
            drawerId = ids.first(),
            phaseEndsAt = now + CHOOSE_MILLIS,
            drawers = mapOf(turnKey(0) to ids.first())
        )
    }

    /** The drawer picked [word]: drawing starts. */
    fun wordChosen(roomId: String, game: GameState, word: String, now: Long): GameState = game.copy(
        status = Status.DRAWING,
        wordHash = hash(roomId, game.turn, word),
        wordPattern = pattern(word),
        phaseEndsAt = now + DRAW_MILLIS
    )

    /**
     * The host's next move, or null if there is nothing to do yet. [presentIds] are the users in
     * the room now: a drawer who left is skipped, and a turn ends once everyone present has guessed.
     */
    fun hostStep(game: GameState, now: Long, presentIds: Set<String>): GameState? {
        val drawerPresent = game.drawerId in presentIds
        return when (game.status) {
            Status.CHOOSING ->
                if (now >= game.phaseEndsAt || !drawerPresent) startTurn(game, game.turn + 1, now, presentIds) else null
            Status.DRAWING ->
                if (now >= game.phaseEndsAt || !drawerPresent || everyoneGuessed(game, presentIds)) {
                    game.copy(status = Status.ROUND_OVER, phaseEndsAt = now + REVEAL_MILLIS)
                } else null
            Status.ROUND_OVER ->
                if (now >= game.phaseEndsAt) startTurn(game, game.turn + 1, now, presentIds) else null
            Status.FINISHED -> null
        }
    }

    /** Who has guessed this turn's word, earliest first. */
    fun guessersThisTurn(game: GameState): List<String> =
        game.guesses[turnKey(game.turn)].orEmpty().entries.sortedBy { it.value }.map { it.key }

    private fun everyoneGuessed(game: GameState, presentIds: Set<String>): Boolean {
        val guessers = presentIds - game.drawerId
        val guessed = game.guesses[turnKey(game.turn)].orEmpty().keys
        return guessers.isNotEmpty() && guessed.containsAll(guessers)
    }

    /** The first turn from [from] whose drawer is still here, or the end of the game. */
    private fun startTurn(game: GameState, from: Int, now: Long, presentIds: Set<String>): GameState {
        val next = (from until game.totalTurns).firstOrNull { game.players[it % game.players.size] in presentIds }
            ?: return game.copy(
                status = Status.FINISHED,
                turn = game.totalTurns,
                drawerId = "",
                wordHash = "",
                wordPattern = "",
                revealedWord = "",
                phaseEndsAt = 0
            )
        val drawer = game.players[next % game.players.size]
        return game.copy(
            status = Status.CHOOSING,
            turn = next,
            drawerId = drawer,
            wordHash = "",
            wordPattern = "",
            revealedWord = "",
            phaseEndsAt = now + CHOOSE_MILLIS,
            drawers = game.drawers + (turnKey(next) to drawer)
        )
    }

    /**
     * Everyone's points: guessers score by how early they guessed, drawers for each person who got
     * their word. Every player appears, with 0 if they scored nothing.
     */
    fun scores(game: GameState): Map<String, Int> {
        val scores = game.players.associateWith { 0 }.toMutableMap()
        game.guesses.forEach { (turnKey, guesses) ->
            guesses.entries.sortedBy { it.value }.forEachIndexed { rank, (userId, _) ->
                val points = (FIRST_GUESS_POINTS - GUESS_POINTS_STEP * rank).coerceAtLeast(MIN_GUESS_POINTS)
                scores[userId] = (scores[userId] ?: 0) + points
            }
            game.drawers[turnKey]?.let { drawer ->
                scores[drawer] = (scores[drawer] ?: 0) + DRAWER_POINTS_PER_GUESS * guesses.size
            }
        }
        return scores
    }

    /** (userId, points) from the highest score down; ties keep the drawing order. */
    fun leaderboard(game: GameState): List<Pair<String, Int>> {
        val order = game.players.withIndex().associate { it.value to it.index }
        return scores(game).toList().sortedWith(
            compareByDescending<Pair<String, Int>> { it.second }.thenBy { order[it.first] ?: Int.MAX_VALUE }
        )
    }

    /** Everyone with the top score, in drawing order; nobody if nobody scored. */
    fun winners(game: GameState): List<String> {
        val board = leaderboard(game)
        val top = board.firstOrNull()?.second ?: return emptyList()
        if (top <= 0) return emptyList()
        return board.takeWhile { it.second == top }.map { it.first }
    }
}
