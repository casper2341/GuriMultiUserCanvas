package com.guri.core.common.game

import com.guri.core.model.GameState
import com.guri.core.model.GameState.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GuessGameTest {

    private val players = listOf("me" to "Guri", "ana" to "Ana", "sam" to "Sam")
    private val everyone = setOf("me", "ana", "sam")

    private fun drawing(word: String = "ice cream", now: Long = 1_000L): GameState =
        GuessGame.wordChosen("r1", GuessGame.newGame(players, rounds = 1, now = 0L), word, now)

    // ---- Words and guesses ----

    @Test
    fun normalize_keepsLettersAndSingleSpaces() {
        assertEquals("ice cream", GuessGame.normalize("  Ice-Cream! "))
        assertEquals("ice cream", GuessGame.normalize("ICE   cream"))
    }

    @Test
    fun pattern_showsTheWordsShape() {
        assertEquals("___ _____", GuessGame.pattern("Ice cream"))
    }

    @Test
    fun hash_neverContainsTheWord_andDependsOnRoomAndTurn() {
        val hash = GuessGame.hash("r1", 0, "cat")
        assertFalse(hash.contains("cat"))
        assertNotEquals(hash, GuessGame.hash("r2", 0, "cat"))
        assertNotEquals(hash, GuessGame.hash("r1", 1, "cat"))
    }

    @Test
    fun isCorrectGuess_ignoresCaseSpacesAndPunctuation() {
        val game = drawing("ice cream")
        assertTrue(GuessGame.isCorrectGuess("r1", game, "Ice Cream!"))
        assertTrue(GuessGame.isCorrectGuess("r1", game, " ice-cream "))
        assertFalse(GuessGame.isCorrectGuess("r1", game, "ice"))
        assertFalse(GuessGame.isCorrectGuess("r1", game, "!!!"))
        assertFalse(GuessGame.isCorrectGuess("r2", game, "ice cream"))
    }

    @Test
    fun spoils_matchesWholeWordsOnly() {
        assertTrue(GuessGame.spoils("it's a CAT!", "cat"))
        assertTrue(GuessGame.spoils("I love ice-cream", "ice cream"))
        assertFalse(GuessGame.spoils("catch it", "cat"))
        assertFalse(GuessGame.spoils("anything", ""))
    }

    @Test
    fun wordChoices_areDifferentWordsFromTheList() {
        val choices = GuessGame.wordChoices(Random(7))
        assertEquals(GuessGame.WORD_CHOICES, choices.toSet().size)
        assertTrue(GameWords.ALL.containsAll(choices))
    }

    @Test
    fun everyWord_survivesNormalizing() {
        GameWords.ALL.forEach { assertEquals(it, GuessGame.normalize(it)) }
        assertEquals(GameWords.ALL.size, GameWords.ALL.toSet().size)
    }

    // ---- Turns ----

    @Test
    fun newGame_firstPlayerChoosesAndEveryoneDrawsEachRound() {
        val game = GuessGame.newGame(players, rounds = 2, now = 5_000L)

        assertEquals(Status.CHOOSING, game.status)
        assertEquals("me", game.drawerId)
        assertEquals(6, game.totalTurns)
        assertEquals(5_000L + GuessGame.CHOOSE_MILLIS, game.phaseEndsAt)
        assertEquals(mapOf("t0" to "me"), game.drawers)
        assertEquals("Ana", game.playerNames["ana"])
    }

    @Test
    fun wordChosen_startsDrawingWithoutStoringTheWord() {
        val game = drawing("ice cream", now = 1_000L)

        assertEquals(Status.DRAWING, game.status)
        assertEquals("___ _____", game.wordPattern)
        assertEquals(1_000L + GuessGame.DRAW_MILLIS, game.phaseEndsAt)
        assertFalse(game.toString().contains("ice cream"))
    }

    @Test
    fun hostStep_waitsUntilThePhaseRunsOut() {
        val game = drawing(now = 1_000L)
        assertNull(GuessGame.hostStep(game, now = 2_000L, presentIds = everyone))
    }

    @Test
    fun hostStep_endsTheTurnWhenTimeIsUp() {
        val game = drawing(now = 1_000L)

        val next = GuessGame.hostStep(game, now = game.phaseEndsAt, presentIds = everyone)

        assertEquals(Status.ROUND_OVER, next?.status)
        assertEquals(game.phaseEndsAt + GuessGame.REVEAL_MILLIS, next?.phaseEndsAt)
    }

    @Test
    fun hostStep_endsTheTurnEarlyOnceEveryoneHasGuessed() {
        val oneGuessed = drawing().copy(guesses = mapOf("t0" to mapOf("ana" to 1_500L)))
        assertNull(GuessGame.hostStep(oneGuessed, now = 2_000L, presentIds = everyone))

        val allGuessed = oneGuessed.copy(guesses = mapOf("t0" to mapOf("ana" to 1_500L, "sam" to 1_800L)))
        assertEquals(Status.ROUND_OVER, GuessGame.hostStep(allGuessed, now = 2_000L, presentIds = everyone)?.status)
    }

    @Test
    fun hostStep_someoneWhoLeftDoesNotHoldUpTheTurn() {
        val game = drawing().copy(guesses = mapOf("t0" to mapOf("ana" to 1_500L)))

        val next = GuessGame.hostStep(game, now = 2_000L, presentIds = setOf("me", "ana"))

        assertEquals(Status.ROUND_OVER, next?.status)
    }

    @Test
    fun hostStep_endsTheTurnWhenTheDrawerLeaves() {
        val next = GuessGame.hostStep(drawing(), now = 2_000L, presentIds = setOf("ana", "sam"))
        assertEquals(Status.ROUND_OVER, next?.status)
    }

    @Test
    fun hostStep_afterTheRevealTheNextPlayerChooses() {
        val over = drawing().copy(status = Status.ROUND_OVER, revealedWord = "ice cream", phaseEndsAt = 9_000L)

        val next = GuessGame.hostStep(over, now = 9_000L, presentIds = everyone)!!

        assertEquals(Status.CHOOSING, next.status)
        assertEquals(1, next.turn)
        assertEquals("ana", next.drawerId)
        assertEquals("", next.wordHash)
        assertEquals("", next.revealedWord)
        assertEquals("ana", next.drawers["t1"])
    }

    @Test
    fun hostStep_skipsADrawerWhoLeft() {
        val over = drawing().copy(status = Status.ROUND_OVER, phaseEndsAt = 9_000L)

        val next = GuessGame.hostStep(over, now = 9_000L, presentIds = setOf("me", "sam"))!!

        assertEquals(2, next.turn)
        assertEquals("sam", next.drawerId)
    }

    @Test
    fun hostStep_movesOnWhenTheDrawerDoesNotChoose() {
        val choosing = GuessGame.newGame(players, rounds = 1, now = 0L)

        val next = GuessGame.hostStep(choosing, now = GuessGame.CHOOSE_MILLIS, presentIds = everyone)!!

        assertEquals(Status.CHOOSING, next.status)
        assertEquals("ana", next.drawerId)
    }

    @Test
    fun hostStep_finishesAfterTheLastTurn() {
        val last = drawing().copy(status = Status.ROUND_OVER, turn = 2, drawerId = "sam", phaseEndsAt = 9_000L)

        val next = GuessGame.hostStep(last, now = 9_000L, presentIds = everyone)!!

        assertEquals(Status.FINISHED, next.status)
        assertNull(GuessGame.hostStep(next, now = 99_000L, presentIds = everyone))
    }

    // ---- Scores ----

    @Test
    fun scores_rewardEarlyGuessesAndTheDrawer() {
        val game = drawing().copy(
            drawers = mapOf("t0" to "me", "t1" to "ana"),
            guesses = mapOf(
                "t0" to mapOf("sam" to 2_000L, "ana" to 1_000L),
                "t1" to mapOf("sam" to 5_000L)
            )
        )

        val scores = GuessGame.scores(game)

        assertEquals(100, scores["ana"]!! - 25)  // 100 for guessing first, 25 for Sam guessing her word
        assertEquals(80 + 100, scores["sam"])
        assertEquals(50, scores["me"])  // two people guessed my word
    }

    @Test
    fun scores_neverGoBelowTheMinimum() {
        val many = (1..6).associate { "p$it" to it.toLong() }
        val game = drawing().copy(guesses = mapOf("t0" to many))

        assertEquals(GuessGame.MIN_GUESS_POINTS, GuessGame.scores(game)["p6"])
    }

    @Test
    fun leaderboard_highestFirstAndTiesInDrawingOrder() {
        val game = drawing().copy(guesses = mapOf("t0" to mapOf("sam" to 1_000L)))

        assertEquals(
            listOf("sam" to 100, "me" to 25, "ana" to 0),
            GuessGame.leaderboard(game)
        )
        assertEquals(
            listOf("me" to 0, "ana" to 0, "sam" to 0),
            GuessGame.leaderboard(drawing())
        )
    }

    @Test
    fun winners_topScorersOnlyAndNobodyWhenNobodyScored() {
        val oneGuess = drawing().copy(guesses = mapOf("t0" to mapOf("sam" to 1_000L)))
        assertEquals(listOf("sam"), GuessGame.winners(oneGuess))

        // "me" drew turn 0 (25 for sam's guess) and sam drew turn 1 (25 for my guess): a tie.
        val tie = drawing().copy(
            drawers = mapOf("t0" to "me", "t1" to "sam"),
            guesses = mapOf("t0" to mapOf("sam" to 1_000L), "t1" to mapOf("me" to 1_000L))
        )
        val board = GuessGame.leaderboard(tie)
        val top = board.first().second
        assertEquals(board.filter { it.second == top }.map { it.first }, GuessGame.winners(tie))
        assertEquals(2, GuessGame.winners(tie).size)

        assertEquals(emptyList<String>(), GuessGame.winners(drawing()))
    }
}
