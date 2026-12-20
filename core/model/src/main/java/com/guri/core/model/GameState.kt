package com.guri.core.model

/**
 * A "Guess the drawing" game in a room, stored at `games/{roomId}` in the Realtime Database.
 * No game node means no game: the canvas is free drawing.
 *
 * Turn by turn, one player draws a word only they know and everyone else guesses it. The word
 * itself is never stored: [wordHash] lets a guesser's app check a guess, [wordPattern] shows its
 * shape ("___ _____"), and the drawer's app fills in [revealedWord] when the turn ends.
 *
 * Map keys are "t{turn}", not bare numbers: the Realtime Database turns a map with keys 0, 1, 2…
 * into a list.
 */
data class GameState(
    /** Tells one game from the next in the same room (the host's start time). */
    val gameId: String = "",
    val status: Status = Status.CHOOSING,
    /** Who draws, in order: the room's participants when the game started. */
    val players: List<String> = emptyList(),
    val playerNames: Map<String, String> = emptyMap(),
    val totalTurns: Int = 0,
    val turn: Int = 0,
    val drawerId: String = "",
    val wordHash: String = "",
    val wordPattern: String = "",
    val revealedWord: String = "",
    /** Server time when the current phase runs out: choosing, drawing, or the pause after a turn. */
    val phaseEndsAt: Long = 0,
    /** "t{turn}" → who drew that turn. */
    val drawers: Map<String, String> = emptyMap(),
    /** "t{turn}" → (userId → server time of their correct guess). */
    val guesses: Map<String, Map<String, Long>> = emptyMap()
) {
    enum class Status {
        /** The drawer is picking one of three words. */
        CHOOSING,
        DRAWING,
        /** The word is shown for a few seconds before the next turn. */
        ROUND_OVER,
        FINISHED
    }
}
