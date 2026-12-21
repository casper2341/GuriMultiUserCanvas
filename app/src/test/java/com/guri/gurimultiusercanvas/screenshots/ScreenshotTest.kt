package com.guri.gurimultiusercanvas.screenshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.guri.core.common.game.GuessGame
import com.guri.core.model.BlockedUser
import com.guri.core.model.CanvasState
import com.guri.core.model.ChatMessage
import com.guri.core.model.CursorPosition
import com.guri.core.model.DrawPath
import com.guri.core.model.DrawPath.ToolType
import com.guri.core.model.DrawRoom
import com.guri.core.model.GameState
import com.guri.core.model.Participant
import com.guri.core.model.Result
import com.guri.core.model.User
import com.guri.core.testing.FakeCanvasRepository
import com.guri.core.testing.FakeGameRepository
import com.guri.core.testing.FakeModerationRepository
import com.guri.core.testing.FakeRoomRepository
import com.guri.core.testing.FakeUserRepository
import com.guri.core.testing.MainDispatcherRule
import com.guri.feature.auth.AuthViewModel
import com.guri.feature.auth.SignInScreen
import com.guri.feature.canvas.CanvasScreen
import com.guri.feature.canvas.CanvasViewModel
import com.guri.feature.canvas.export.CanvasImageRenderer
import com.guri.feature.room.create.CreateRoomScreen
import com.guri.feature.room.create.CreateRoomViewModel
import com.guri.feature.room.join.JoinRoomScreen
import com.guri.feature.room.join.JoinRoomViewModel
import com.guri.feature.room.lobby.RoomLobbyScreen
import com.guri.feature.room.lobby.RoomLobbyViewModel
import com.guri.gurimultiusercanvas.HomeScreen
import com.guri.gurimultiusercanvas.ui.theme.GuriMultiUserCanvasTheme
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every screen, as a user sees it, to app/build/screenshots/ (curated copies live in
 * docs/screenshots/). The screens are the real composables with real ViewModels; only the
 * repositories are the core:testing fakes, filled with a believable session: host "Guri" with
 * guests Ana and Sam, a drawing in progress, live cursors and a short chat.
 *
 * Runs on the JVM with Robolectric's native graphics, so no emulator or Firebase is needed.
 * Phone size: 411 x 891 dp at xxhdpi (a typical 6.3" phone). A plain Application replaces the
 * Hilt one, since the ViewModels are built here by hand.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class ScreenshotTest {

    @get:Rule(order = 0)
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    // ---- Sample session ----

    private val guri = User(id = "me", name = "Guri")
    private val host = Participant(userId = "me", userName = "Guri", roomId = "r1", isAdmin = true, color = 0xFFF2603D.toInt())
    private val ana = Participant(userId = "ana", userName = "Ana", roomId = "r1", color = 0xFF00A99D.toInt())
    private val sam = Participant(userId = "sam", userName = "Sam", roomId = "r1", color = 0xFF7B4FD6.toInt())
    private val room = DrawRoom(
        id = "r1",
        code = "K7MP2QX9R",
        name = "Family Sketch Night",
        creatorId = "me",
        creatorName = "Guri",
        participantIds = listOf("me", "ana", "sam")
    )

    private val game = FakeGameRepository()

    private fun roomRepository() = FakeRoomRepository().apply {
        this.room.value = Result.success(this@ScreenshotTest.room)
        participants.value = Result.success(listOf(host, ana, sam))
    }

    private fun canvasRepository(paths: List<DrawPath> = sampleDrawing()) = FakeCanvasRepository().apply {
        canvasState.value = Result.success(CanvasState(roomId = "r1", paths = paths))
        cursors.value = Result.success(
            listOf(
                CursorPosition(roomId = "r1", userId = "ana", userName = "Ana", x = 860f, y = 1120f, color = ana.color),
                CursorPosition(roomId = "r1", userId = "sam", userName = "Sam", x = 330f, y = 470f, color = sam.color)
            )
        )
        chat.value = Result.success(
            listOf(
                chat("c1", "ana", "Ana", "Love the sun!"),
                chat("c2", "me", "Guri", "Adding a door to the house now"),
                chat("c3", "sam", "Sam", "Can I draw the tree?"),
                chat("c4", "ana", "Ana", "Go for it, I'm on the clouds")
            )
        )
    }

    private fun chat(id: String, userId: String, name: String, text: String) =
        ChatMessage(id = id, roomId = "r1", userId = userId, userName = name, message = text)

    /** A house under a sun, a tree, a cloud and grass, plus a caption. Coordinates are canvas px. */
    private fun sampleDrawing(): List<DrawPath> {
        var n = 0
        fun stroke(tool: ToolType, color: Long, width: Float, vararg xy: Float, text: String? = null) = DrawPath(
            id = "p${++n}", roomId = "r1", userId = "me", toolType = tool, color = color.toInt(),
            strokeWidth = width, text = text,
            points = xy.toList().chunked(2).map { (x, y) -> DrawPath.Point(x, y) }
        )
        val grass = (0..22).flatMap { i -> listOf(40f + i * 48f, if (i % 2 == 0) 1480f else 1430f) }.toFloatArray()
        val cloud = floatArrayOf(110f, 330f, 170f, 260f, 260f, 240f, 330f, 270f, 400f, 230f, 490f, 260f, 540f, 330f, 470f, 360f, 300f, 360f, 160f, 360f, 110f, 330f)
        return listOf(
            stroke(ToolType.SHAPE_CIRCLE, 0xFFFFA500, 16f, 840f, 120f, 1080f, 360f),             // sun
            stroke(ToolType.SHAPE_LINE, 0xFFFFA500, 10f, 960f, 60f, 960f, 20f),
            stroke(ToolType.SHAPE_LINE, 0xFFFFA500, 10f, 790f, 240f, 740f, 240f),
            stroke(ToolType.SHAPE_LINE, 0xFFFFA500, 10f, 960f, 420f, 960f, 470f),
            stroke(ToolType.SHAPE_LINE, 0xFFFFA500, 10f, 840f, 120f, 800f, 80f),
            stroke(ToolType.SHAPE_LINE, 0xFFFFA500, 10f, 840f, 360f, 800f, 400f),
            stroke(ToolType.MARKER, 0xFF00FFFF, 26f, *cloud),                                  // cloud
            stroke(ToolType.SHAPE_RECTANGLE, 0xFF0000FF, 16f, 160f, 900f, 640f, 1440f),          // house
            stroke(ToolType.SHAPE_LINE, 0xFFFF0000, 16f, 120f, 920f, 400f, 620f),                // roof
            stroke(ToolType.SHAPE_LINE, 0xFFFF0000, 16f, 400f, 620f, 680f, 920f),
            stroke(ToolType.SHAPE_RECTANGLE, 0xFF800080, 14f, 340f, 1180f, 460f, 1440f),         // door
            stroke(ToolType.SHAPE_RECTANGLE, 0xFF0000FF, 10f, 210f, 990f, 300f, 1080f),          // window
            stroke(ToolType.SHAPE_CIRCLE, 0xFF00FF00, 18f, 780f, 760f, 1060f, 1080f),            // tree
            stroke(ToolType.PEN, 0xFF8B4513, 22f, 920f, 1080f, 925f, 1250f, 915f, 1440f),
            stroke(ToolType.PEN, 0xFF00FF00, 12f, *grass),                                       // grass
            stroke(ToolType.TEXT, 0xFF000000, 16f, 120f, 1640f, text = "Our happy house"),
        )
    }

    // ---- Helpers ----

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        composeRule.setContent { GuriMultiUserCanvasTheme(darkTheme = dark) { content() } }
        composeRule.waitForIdle()
    }

    private fun shoot(name: String) = composeRule.onRoot().captureRoboImage("build/screenshots/$name.png")

    /** Includes popups (bottom sheets, dialogs), which live in their own windows. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shootScreen(name: String) = captureScreenRoboImage("build/screenshots/$name.png")

    private fun canvasViewModel(userId: String = "me", paths: List<DrawPath> = sampleDrawing()) = CanvasViewModel(
        canvasRepository(paths),
        roomRepository(),
        FakeUserRepository(Result.success(if (userId == "me") guri else User(id = userId, name = "Ana"))),
        FakeModerationRepository(),
        game,
        NoImageRenderer,
        CoroutineScope(mainDispatcherRule.testDispatcher),
        SavedStateHandle(mapOf("roomId" to "r1"))
    )

    /** Screenshots never save or share, so nothing is ever rendered. */
    private object NoImageRenderer : CanvasImageRenderer {
        override suspend fun renderPng(paths: List<DrawPath>, width: Int, height: Int) = ByteArray(0)
    }

    private fun lobbyViewModel(
        userId: String,
        moderation: FakeModerationRepository = FakeModerationRepository()
    ) = RoomLobbyViewModel(
        roomRepository(),
        FakeUserRepository(Result.success(User(id = userId))),
        moderation,
        game,
        CoroutineScope(mainDispatcherRule.testDispatcher),
        SavedStateHandle(mapOf("roomId" to "r1"))
    )

    // ---- Screens, in the order a user meets them ----

    @Test
    fun s01_signIn() {
        val viewModel = AuthViewModel(FakeUserRepository())
        show { SignInScreen(onSignedIn = {}, viewModel = viewModel) }
        shoot("01_sign_in")
    }

    @Test
    fun s02_home() {
        show { HomeScreen(onCreateRoom = {}, onJoinRoom = {}) }
        shoot("02_home")
    }

    @Test
    fun s03_createRoom() {
        val viewModel = CreateRoomViewModel(FakeRoomRepository(), FakeUserRepository())
        viewModel.onRoomNameChanged("Family Sketch Night")
        show { CreateRoomScreen(onRoomCreated = {}, onBack = {}, viewModel = viewModel) }
        shoot("03_create_room")
    }

    @Test
    fun s04_joinRoom() {
        val viewModel = JoinRoomViewModel(FakeRoomRepository(), FakeUserRepository(), SavedStateHandle())
        viewModel.onCodeChanged("k7mp2qx9r")
        show { JoinRoomScreen(onRoomJoined = {}, onBack = {}, viewModel = viewModel) }
        shoot("04_join_room")
    }

    @Test
    fun s05_lobbyAsHost() {
        val viewModel = lobbyViewModel("me")
        show { RoomLobbyScreen(onEnterCanvas = {}, onLeaveRoom = {}, viewModel = viewModel) }
        shoot("05_lobby_host")
    }

    @Test
    fun s06_lobbyAsGuest() {
        val viewModel = lobbyViewModel("ana")
        show { RoomLobbyScreen(onEnterCanvas = {}, onLeaveRoom = {}, viewModel = viewModel) }
        shoot("06_lobby_guest")
    }

    @Test
    fun s07_canvas() {
        val viewModel = canvasViewModel()
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        shoot("07_canvas")
    }

    @Test
    fun s08_canvasWithChat() {
        val viewModel = canvasViewModel()
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        composeRule.onNodeWithContentDescription("Chat").performClick()
        composeRule.waitForIdle()
        shoot("08_canvas_chat")
    }

    @Test
    fun s09_canvasParticipantsSheet() {
        val viewModel = canvasViewModel()
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        composeRule.onNodeWithContentDescription("Participants").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        shootScreen("09_canvas_participants")
    }

    @Test
    fun s10_canvasClearConfirmation() {
        val viewModel = canvasViewModel()
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        composeRule.onNodeWithContentDescription("Clear canvas").performClick()
        composeRule.waitForIdle()
        shootScreen("10_canvas_clear_dialog")
    }

    @Test
    fun s13_canvasBrushSizes() {
        val viewModel = canvasViewModel()
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        composeRule.onNodeWithContentDescription("Brush size").performClick()
        composeRule.waitForIdle()
        shootScreen("13_canvas_brush_sizes")
    }

    @Test
    fun s14_canvasColours() {
        val viewModel = canvasViewModel()
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        composeRule.onNodeWithContentDescription("Brush colour").performClick()
        composeRule.waitForIdle()
        shootScreen("14_canvas_colours")
    }

    @Test
    fun s15_lobbyParticipantMenu() {
        val moderation = FakeModerationRepository().apply {
            blockedUsers.value = Result.success(listOf(BlockedUser(userId = "sam", userName = "Sam")))
        }
        val viewModel = lobbyViewModel("me", moderation)
        show { RoomLobbyScreen(onEnterCanvas = {}, onLeaveRoom = {}, viewModel = viewModel) }
        composeRule.onNodeWithContentDescription("More options for Ana").performClick()
        composeRule.waitForIdle()
        shootScreen("15_lobby_participant_menu")
    }

    @Test
    fun s17_lobbyInvite() {
        val viewModel = lobbyViewModel("me", FakeModerationRepository())
        show { RoomLobbyScreen(onEnterCanvas = {}, onLeaveRoom = {}, viewModel = viewModel) }
        composeRule.onNodeWithText("Invite friends").performClick()
        composeRule.waitForIdle()
        shootScreen("17_lobby_invite")
    }

    // ---- Guess the drawing ----
    // The screen's game clock ticks with the real time, so phases end relative to it.

    private val gamePlayers = listOf("me" to "Guri", "ana" to "Ana", "sam" to "Sam")

    @Test
    fun s18_gameChoosingAWord() {
        // Seed the word choice before the game arrives: the ViewModel picks the words as soon as
        // it sees a turn to choose, so a seed set after that is ignored and the words change each run.
        game.game.value = Result.success(null)
        val viewModel = canvasViewModel(paths = emptyList()).apply { wordRandom = Random(4) }
        game.game.value = Result.success(
            GuessGame.newGame(gamePlayers, rounds = 2, now = System.currentTimeMillis())
        )
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        shoot("18_game_choosing")
    }

    @Test
    fun s19_gameGuessing() {
        val start = GuessGame.newGame(gamePlayers, rounds = 2, now = 0L)
        val anaDraws = start.copy(turn = 1, drawerId = "ana", drawers = mapOf("t0" to "me", "t1" to "ana"))
        game.game.value = Result.success(
            GuessGame.wordChosen("r1", anaDraws, "house", now = System.currentTimeMillis() - 38_000L)
                .copy(guesses = mapOf("t1" to mapOf("sam" to 1L)))
        )
        // Without the sample's caption, which would give the word away.
        val viewModel = canvasViewModel(paths = sampleDrawing().filter { it.toolType != ToolType.TEXT })
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        shoot("19_game_guessing")
    }

    @Test
    fun s20_gameResults() {
        val finished = GuessGame.newGame(gamePlayers, rounds = 1, now = 0L).copy(
            status = GameState.Status.FINISHED,
            turn = 3,
            drawers = mapOf("t0" to "me", "t1" to "ana", "t2" to "sam"),
            guesses = mapOf(
                "t0" to mapOf("ana" to 1L, "sam" to 2L),
                "t1" to mapOf("me" to 1L, "sam" to 2L),
                "t2" to mapOf("ana" to 1L)
            )
        )
        game.game.value = Result.success(finished)
        val viewModel = canvasViewModel()
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        shoot("20_game_results")
    }

    @Test
    fun s21_lobbyStartGame() {
        val viewModel = lobbyViewModel("me")
        show { RoomLobbyScreen(onEnterCanvas = {}, onLeaveRoom = {}, viewModel = viewModel) }
        composeRule.onNodeWithText("Play").performClick()
        composeRule.waitForIdle()
        shootScreen("21_lobby_start_game")
    }

    // No screenshot of the report dialog: under Robolectric a text field inside a dialog never
    // lets Compose report idle, so the capture times out (the app's "Add text" dialog is the same).

    @Test
    fun s16_chatMessageMenu() {
        val viewModel = canvasViewModel()
        show { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        composeRule.onNodeWithContentDescription("Chat").performClick()
        composeRule.onNodeWithText("Love the sun!").performTouchInput { longClick() }
        composeRule.waitForIdle()
        shootScreen("16_chat_message_menu")
    }

    @Test
    fun s11_homeDark() {
        show(dark = true) { HomeScreen(onCreateRoom = {}, onJoinRoom = {}) }
        shoot("11_home_dark")
    }

    @Test
    fun s12_canvasDark() {
        val viewModel = canvasViewModel()
        show(dark = true) { CanvasScreen(onLeaveRoom = {}, viewModel = viewModel) }
        shoot("12_canvas_dark")
    }
}
