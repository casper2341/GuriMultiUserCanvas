# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project overview

GuriMultiUserCanvas is a native Android app, published as **SlateBoard** (the name users see: launcher, screens, share and invite messages, web pages, Play listing; the package, `guricanvas://` scheme, web host, code and repo keep the Guri names, and the package can never change), (Kotlin + Jetpack Compose) for real-time collaborative drawing. Users create or join a "room" via a short code and draw together on a shared canvas, with strokes, live cursors, and chat synced through Firebase (Firestore for users/rooms/participants, Realtime Database for canvas paths/actions/cursors/chat, Storage for saved canvas images, Auth for anonymous sign-in).

As of this pass, the full pipeline is implemented end-to-end and `:app:assembleDebug` builds successfully. See "Outstanding TODOs" below for what still needs a real Firebase project to actually run.

## Commands

Developed on macOS: run Gradle as `./gradlew`.

**Toolchain:** JDK 25 · Gradle 9.9.4 · AGP 9.5.3 · Kotlin 2.4.21 · KSP 2.3.16 · Hilt 2.61. Gradle and the compilers run on **JDK 25**; Android Studio's bundled JBR (2026.2.2+) is JDK 25 and is what `org.gradle.java.home` / Android Studio's Gradle JDK should point at. Code is compiled to **Java 17 bytecode** (`compileOptions` = `VERSION_17`; under built-in Kotlin, Kotlin's `jvmTarget` follows it), since Android can't run newer class files. Opening the project needs Android Studio 2026.2.2 or newer (the first that supports AGP 9.5).

```
# Build the whole project (builds both debug and release variants — slow)
./gradlew build

# Assemble debug APK only (faster, what to use for iteration)
./gradlew :app:assembleDebug

# Compile-check a single module without a full assemble (fastest feedback loop)
./gradlew :core:data:compileDebugKotlin

# Run JVM unit tests (all modules / one module)
./gradlew test
./gradlew :core:data:test

# Run a single test class / method
./gradlew :app:testDebugUnitTest --tests "com.guri.gurimultiusercanvas.ExampleUnitTest"
./gradlew :app:testDebugUnitTest --tests "com.guri.gurimultiusercanvas.ExampleUnitTest.addition_isCorrect"

# Instrumented (device/emulator) tests
./gradlew :app:connectedDebugAndroidTest

# Lint / clean
./gradlew lint
./gradlew clean
```

Every module (including `core:model`) is an `android-library`/`android-application`, so all builds go through AGP and require an Android SDK — there's no pure-JVM module.

**SDK levels:** every module compiles against API 37.2 (`compileSdk = 37` plus `compileSdkMinor = 2`: the AndroidX and Compose releases of December 2026 require at least 37.1; install it with `sdkmanager "platforms;android-37.2"`, the name has the minor version) while the app still targets 36 (Google Play's minimum for new apps), so runtime behaviour is unchanged; `minSdk` is 24. Robolectric screenshot tests stay pinned to `sdk = [34]`.

**Releases (Google Play):** see `docs/play-release.md`. Release builds are signed with the upload key named by the environment variables `UPLOAD_KEYSTORE_FILE`, `UPLOAD_KEYSTORE_PASSWORD`, `UPLOAD_KEY_ALIAS` and `UPLOAD_KEY_PASSWORD` (no key or password in git; without them the release build is unsigned). `versionCode`/`versionName` come from `-PversionCode`/`-PversionName`. `.github/workflows/ci.yml` runs `./gradlew testDebugUnitTest` then `lintDebug` (fails on lint errors only) on JDK 25 on pushes and pull requests to master, and a second job, `rules`, runs the Firebase rules tests in `firebase/rules-tests/`, then `core:network`'s emulator tests (`npm run test:android`), and fails if any of those were skipped. Robolectric must stay at 4.18+: 4.12 couldn't read Java 25 classes, so `ScreenshotTest` crashed (`NoClassDefFoundError` from ASM's `ClassReader`) and the test JVM hung; every `Test` task has a 15-minute timeout in the root `build.gradle.kts` for that reason; `.github/workflows/release.yml` runs on a `v*` tag: tests, signed `bundleRelease` (versionCode = 100 + run number), upload to Play's internal track as a draft. Release builds are shrunk by R8 (`isMinifyEnabled` and `isShrinkResources`; 18 MB → 4 MB). Firebase maps `core:model` by reflection, so `core/model/consumer-rules.pro` keeps every class there with all its members, and `Signature` for the generic List/Map types: a new model class goes in `core:model` or needs its own keep rule. The other modules' `consumer-rules.pro` are empty (they were once missing, so no release build had ever worked). The bundle carries R8's `mapping.txt` (in `BUNDLE-METADATA`), so Play deobfuscates crashes without a separate upload. Shrinking has been checked from R8's output (nothing in `core:model` removed or renamed), not yet on a device: `docs/play-release.md` step 3 runs the two-phone test on the release build before the first upload. The privacy policy is `firebase/public/privacy.html`; the store listing text and graphics are in `docs/store/` (`listing.md`, rendered by `make_store.js` from `icon.svg` and `docs/screenshots/`). The launcher icon (`drawable/ic_launcher_background|foreground|monochrome.xml` plus WebP `mipmap-*` for API 24–25) has the same shapes as `docs/store/icon.svg`: change them together.

**Cloud sessions (claude.ai/code):** use the personal "GuriMultiUserCanvas" environment. It allows `dl.google.com`, and its setup script installs the Android SDK into `/opt/android-sdk` and writes `local.properties`. Its JDK is 21, which is enough for compiling and running the unit tests. `:app` tasks still need `app/google-services.json`, which is never in git, so cloud sessions run module tasks such as `./gradlew :feature:canvas:testDebugUnitTest`, not `:app:assembleDebug`.

## Module architecture

```
app
├── feature:auth   ─┐
├── feature:canvas  ├─→ core:ui, core:data, core:model, core:common
├── feature:room   ─┘
core:data   → core:network, core:model, core:common
core:network→ core:model, core:common
core:ui     → core:model, core:common
core:common → core:model
core:model  → (no project deps; plain Kotlin data classes only)
core:testing→ core:data, core:model   (test-only: testImplementation in feature modules)
```

- **core:model** — data classes (`User`, `DrawRoom`, `DrawPath`, `CanvasState`, `CursorPosition`, `ChatMessage`, `DrawAction`, `Participant`, `GameState`) and the `Result<T>` sealed class.
- **core:common** — `AppConstants` (room code length and alphabet, brush sizes, colors, Firebase path segment names), `RoomInvite` (invite link, share message and `codeFrom`, which reads a code out of either link form or a typed code), `game/GuessGame` (the rules of Guess the drawing as pure functions: hashing, turns, `hostStep`, scores) and `game/GameWords`, `ResultUtil` (`Flow<T>.asResult()`, `safeCall {}`), and `di/CoroutineScopeModule` (the `@ApplicationScope` `CoroutineScope`).
- **core:network** — Firebase-facing service impls: `UserNetworkServiceImpl` (Firestore), `RoomNetworkServiceImpl` (Firestore + RTDB for the room→canvas lock mirror; `createRoom` claims `roomCodes/{code}` in the same transaction as the room, and retries with a fresh code if another phone got there first), `CanvasNetworkServiceImpl` (RTDB + Storage), `ModerationNetworkServiceImpl` (Firestore `reports` and `users/{uid}/blocked`), `GameNetworkServiceImpl` (RTDB `games/{roomId}`, phase changes as transactions, and `.info/serverTimeOffset`). Hilt DI in `NetworkModule` (Firebase singletons) and `NetworkServiceModule` (interface bindings).
- **core:data** — repository layer (`UserRepository`, `RoomRepository`, `CanvasRepository`, `ModerationRepository`, `GameRepository`), thin pass-throughs to `core:network`, bound in `DataModule`. Feature modules depend on repositories, never on `core:network` directly.
- **core:ui** — shared Compose components: `DrawingCanvas` (branches rendering/gestures per `DrawPath.ToolType`), `ColorSelector`, `BrushSizeSelector`, `DrawingToolSelector`, `UserCursor`, `ParticipantsList` (with a per-row report/block menu), `ReportDialog`, `StartGameDialog` (Guess the drawing rounds, used by the lobby and the canvas), `QrCode` (ZXing encoder drawn on a Compose `Canvas`, always black on white), and `ModerationNotice`/`ModerationNoticeEffect` (the report/block snackbar with Undo).
- **feature:auth** — `AuthViewModel` + `SignInScreen` (anonymous sign-in only).
- **feature:room** — `create/`, `join/`, `lobby/` packages (ViewModel + Screen each); `lobby/InviteDialog` (QR code, link, Copy and Share). `JoinRoomViewModel` reads the optional `code` nav argument and joins at once.
- **feature:canvas** — `CanvasViewModel`/`CanvasScreen` (drawing, undo/redo, chat, cursors, save, share), `chat/ChatPanel`, `game/GameBanner` (the game strip above the canvas: word choice, timer, guess field, results), `export/CanvasImageExporter` (rasterizes `DrawPath` list to a `Bitmap` via `android.graphics.Canvas`, not composable capture: written when the pinned Compose BOM predated `GraphicsLayer` capture, and it also keeps blocked users' strokes out); `export/CanvasImageRenderer` (injected interface, `BitmapCanvasImageRenderer` turns the visible paths into PNG bytes off the main thread, so ViewModel tests use a fake), and `export/CanvasImageSharer` (`Context.shareCanvasPng` writes the PNG to `cacheDir/shared_images/` and opens the share sheet through the module's own `FileProvider`, authority `${applicationId}.canvasimages`, declared in `feature/canvas`'s manifest). Save and Share both render only what you see, so blocked users' strokes are left out.
- **core:testing** — shared unit-test helpers, only ever a `testImplementation` dependency: `FakeUserRepository`, `FakeRoomRepository`, `FakeCanvasRepository`, `FakeModerationRepository`, `FakeGameRepository` (its `updateGame` only applies when turn and status match, like the real transaction) (observed data is a public `MutableStateFlow` a test assigns to push a live update; writes are recorded in lists) and `MainDispatcherRule` (an `UnconfinedTestDispatcher` as `Dispatchers.Main`).
- **app** — `CanvasApp` (`@HiltAndroidApp`), `MainActivity` with the full Compose `NavHost` (`sign_in → home → create_room/join_room?code={code} → room_lobby/{roomId} → canvas/{roomId}`).
- **firebase/** (not a Gradle module; was `hosting/`, and the rules were pasted from README.md until 2026-12-21: the files hold the same rules that were published) — the Firebase CLI project (`firebase.json`, `.firebaserc`): the security rules `firestore.rules`, `database.rules.json` and `storage.rules` (published with `firebase deploy --only firestore:rules,database,storage`; the console is never edited by hand), their tests in `rules-tests/` (Node, `node:test` + `@firebase/rules-unit-testing` on the emulators with project `demo-guri-canvas`; `npm ci && npm test` there; the Firebase CLI needs Java 25 on the PATH), and the Hosting site in `public/`: `join.html` (invite links, served for `/join/**`), `privacy.html` (the Play privacy policy) and `.well-known/assetlinks.json`. A rule change goes with a test change in `rules-tests/*.test.js`, and the tests' writes should match what `core:network` actually sends.

### Tests

JVM unit tests live in `src/test` of `core:data` (repository → network-service delegation, with MockK) and of each feature module (one `XxxViewModelTest` per ViewModel, using the `core:testing` fakes).

`core:network`'s tests (`XxxNetworkServiceImplTest`, Robolectric) run the real services against the Firebase emulators with the real rules: from `firebase/rules-tests/`, `npm run test:android` starts the emulators and runs `./gradlew :core:network:testDebugUnitTest`. Without the emulators' environment variables they skip themselves (`FirebaseEmulator.assumeRunning`), so `./gradlew test` works anywhere. Each phone is `FirebaseEmulator.signedInUser()` (its own `FirebaseApp` and anonymous account); every test body is `= FirebaseEmulator.runOnEmulators { ... }`, which runs it off the main thread while pumping the main looper (Firebase Auth answers on the main thread, so a plain `runBlocking` deadlocks) and never deletes an app (firebase-auth 25 keeps them in a process-wide object, and once one is deleted, `useEmulator` fails for every later app). A test that writes straight after a sign-in found a real bug: a plain `set()` sent before Firestore has heard of the new user is queued for the previous user and never sent, so `UserNetworkServiceImpl.signInAnonymously` writes the profile in a transaction. The emulator's data lasts the whole run, so use `uniqueCode()`/`createdRoom()` rather than fixed ids. `saveCanvasImage` can't be tested this way: the Storage SDK's case-sensitive `X-Goog-Upload-URL` lookup fails on the desktop JVM's HTTP stack.

ViewModel tests follow these rules:
- Construct a ViewModel whose `init` launches work *inside the test method* (a `createViewModel()` helper), never in a property initializer: `MainDispatcherRule` only replaces `Dispatchers.Main` once the test starts.
- Pass `CoroutineScope(mainDispatcherRule.testDispatcher)` as the `@ApplicationScope` scope and `SavedStateHandle(mapOf("roomId" to "r1"))` for nav arguments.
- Assert on `uiState.value` right after the call or fake update: the unconfined dispatcher runs everything eagerly, so no `advanceUntilIdle()` is needed.
- `CanvasViewModelTest` calls `onCleared()` by reflection (`ViewModelStore.put` is restricted API whose visibility varies across lifecycle versions).

End to end, the project skill `two-phone-test` (`.claude/skills/two-phone-test/`: `SKILL.md` plus the `ui.py` adb/uiautomator helper) runs the app on two emulators on the owner's Mac against the real Firebase project and walks the full checklist, including the Android 16 screen check. Update its steps when a label or flow it names changes.

### Conventions established across the codebase (follow these when adding to any vertical)

- Every async network call returns `Result<T>` (`core.model.Result`) — wrap Firebase calls in `try/catch` returning `Result.success(...)`/`Result.error(...)`.
- Realtime listeners (Firestore snapshot listeners, RTDB `ValueEventListener`/`ChildEventListener`, `FirebaseAuth.AuthStateListener`) are exposed as `Flow<Result<T>>` via `callbackFlow { ... awaitClose { ... } }`.
- DI is Hilt throughout: `@Binds` for interface→impl bindings, `@Provides` for external SDK instances, all in `SingletonComponent`.
- Firebase collection/path names live in `AppConstants` (`FIREBASE_USERS_PATH`, `FIREBASE_ROOMS_PATH`, etc.) — use these constants instead of string literals.
- ViewModels use a single `MutableStateFlow<XxxUiState>` exposed as `StateFlow`, with one-shot events (navigation, kicked-from-room) modeled as nullable fields in the state that the screen consumes via `LaunchedEffect` and then clears with a `consumeXxx()`/`onNavigatedXxx()` call — not a separate `Channel`/`SharedFlow`.
- Light-theme colour roles (`app/.../ui/theme/Color.kt`) are deeper tones of the brand trio, chosen to pass WCAG AA: text 4.5:1 on white `surface`, the cream `background` and the beige `surfaceVariant`, and white text 4.5:1 on `primary`/`secondary`/`error`; icon-only colours (the host star in `tertiary`) 3:1. The full-brightness brand constants (`Tangerine`, `Turquoise`, `Marigold`) are too light for that, so don't put them back into the light scheme; re-check any new pair before adding it. Since Material 3.5, dialogs, sheets, menus and switches take their colour from the `surfaceContainer*` roles and outlined buttons their border from `outlineVariant` (and their text from `onSurfaceVariant`), and raised cards are no longer tinted by elevation: both schemes define those roles with the tints Material used to compute (white or the dark surface mixed with `primary` at 1, 3 and 6 dp), `outlineVariant` equals `outline`, raised cards that should look tinted use `surfaceContainer`, and an `OutlinedButton` that should stay in the brand colour passes `ButtonDefaults.outlinedButtonColors(contentColor = primary)`. Without them Material's default lavender shows through. After a Compose update, compare the screenshots before and after.
- Compose `Color` from a stored ARGB `Int`/`Long` is `Color(x)` directly — **never** `Color(x.toULong())` (that resolves to Compose's unrelated 64-bit packed-color constructor and produces wrong colors; this was a real pre-existing bug, fixed everywhere it appeared).
- Build setup (AGP 9): Kotlin is compiled by AGP itself ("built-in Kotlin"), so modules must **not** apply `org.jetbrains.kotlin.android`; the root `build.gradle.kts` declares it `apply false` only to pin the Kotlin version. Annotation processing (Hilt, Room) uses **KSP** (`ksp(...)`), never kapt. Compose modules apply `alias(libs.plugins.kotlin.compose)` plus `buildFeatures { compose = true }` (no `composeOptions`). There's no `kotlinOptions` block: the JVM target comes from `compileOptions`.
- Kotlin is capped at **2.4.x** because Hilt 2.61 can't read Kotlin 2.5 class metadata (`hiltJavaCompileDebug` fails with "maximum supported version is 2.4.0"). Bump Kotlin only together with a Hilt release that supports it.
- Any `Boolean` property named `isXxx` in a model that goes through Firebase (`toObject`/`getValue`/`set`/`setValue`) **must** be `@JvmField val isXxx`. Without it, Firebase's class mapper writes the key as `xxx` (from the `isXxx()` getter) but can't map `xxx` back onto the private `isXxx` field, so the value always reads back as its default. The code also writes these keys by literal name (`"isDeleted"`, `"isLocked"`, `"isActive"`), so `@JvmField` keeps the key and the field name the same. This was a real bug: undo/clear never hid strokes, and room end/lock were never seen by the lobby.
- Work that must finish after its screen closes (e.g. `leaveRoom`, which runs while the UI is already navigating away) is launched in the injected `@ApplicationScope` `CoroutineScope`, **not** `viewModelScope`. Navigating away clears the ViewModel and cancels `viewModelScope`, which used to drop leave requests before they reached Firebase and leave "ghost" participants behind.
- Reporting and blocking (needed for Google Play's user-generated-content policy): every participant row except your own has a "More" menu (Report / Block or Unblock), and long-pressing someone else's chat message offers Report message / Block. A report is a Firestore `reports/{id}` document that the app can create but never read; the owner reviews them in the Firebase console. Blocking is personal and client-side: `CanvasViewModel` keeps the unfiltered paths, cursors and chat (`allPaths` etc.) and hides the blocked users' items, so unblocking shows them again at once; it does not stop the blocked person from seeing you or joining your rooms.
- Invite links: `https://gurimultiusercanvas.web.app/join/{code}` (verified App Link) and `guricanvas://join/{code}` (the web page's button) are both intent filters on `MainActivity`, which is `singleTask` so a link tapped while the app runs arrives in `onNewIntent`. The host and scheme are written in `RoomInvite`, the manifest and `firebase/`: change all three together. `AppNavHost` opens `join_room?code=…` only from `home`, `create_room` or `join_room`; on the sign-in screen, a lobby or a canvas it waits, so an invite never pulls someone out of a room without `leaveRoom()`.
- Guess the drawing (`games/{roomId}` in RTDB; no node = free drawing). There is no server code, so who writes what matters:
  - The host starts a game from the lobby's Play button or the canvas's game icon (top bar, host only, while no game runs). The **host's** `CanvasViewModel` moves the game on: the screen calls `onClockTick` every 500 ms while a game runs, and `GuessGame.hostStep` decides. The host also clears the canvas once per turn. A game started from the lobby moves everyone in the lobby to the canvas.
  - The **drawer's** phone picks the word and is the only one that knows it: the node holds `wordHash` (SHA-256 of room, turn and word) and `wordPattern`, and the drawer writes `revealedWord` when the turn ends. A drawer who leaves mid-turn means the word is never shown ("Time's up!").
  - A **guesser's** phone checks the guess against the hash and writes only `guesses/t{turn}/{uid}`. Correct guesses are never sent as chat; messages containing the word are refused for whoever knows it, and the drawer can't write it with the text tool.
  - Every phase change goes through `updateGame(expectedTurn, expectedStatus, next)`, a transaction, so the host's timeout and the drawer's choice can't overwrite each other. Map keys are `t{turn}`, never bare numbers (RTDB would turn them into a list). Times are server time (`observeServerTimeOffset`).
  - Scores aren't stored: `GuessGame.scores` derives them from `guesses` and `drawers`, so every phone agrees. A modified app could read the hash and try every listed word; that's accepted for a family game.
- Leaving a room: the lobby's back arrow, the canvas "Leave room" arrow and the system back button (`BackHandler`) on both screens all call `leaveRoom()`, which for the creator ends the room (on the canvas, an open chat panel takes the first back press and just closes). The kicked/ended auto-navigation only navigates (no leave call).
- "Kicked" detection (`RoomLobbyViewModel`, `CanvasViewModel`): only treat "I'm not in the participant list" as a kick once the user has been seen in a successfully loaded list (`hasBeenPresent`). Right after a (re)join, the first Firestore snapshot can come from the local cache and still lack the user, so checking presence on every snapshot bounced anyone rejoining after a kick straight back home.
- Modules using icons beyond the small default set (`Icons.Filled.*` core icons) need `implementation(libs.androidx.material.icons.extended)` declared directly in *their own* `build.gradle.kts` — it's an `implementation` dep in `core:ui`, so it does not propagate transitively to feature modules.

## Outstanding TODOs

**Blocking real usage (needs the project owner, not something Claude can do):**
1. ~~Create a Firebase project, register the Android app (package `com.guri.gurimultiusercanvas`), download `google-services.json` into `app/`.~~ Done — `app/google-services.json` is present and the package name matches.
2. ~~Uncomment `alias(libs.plugins.google.services)` in `app/build.gradle.kts`'s `plugins {}` block.~~ Done — plugin is enabled and `:app:assembleDebug` builds successfully with it applied.
3. ~~Enable **Anonymous Auth** in the Firebase console.~~ Done — confirmed enabled.
4. ~~Create the **Firestore** database in the Firebase console and paste the Firestore rules from `README.md`.~~ Done — database created, rules published.
5. ~~Create the **Storage** bucket in the Firebase console and paste the Storage rules from `README.md`.~~ Done — project upgraded to the Blaze plan (required for Storage), bucket `gurimultiusercanvas.firebasestorage.app` created, rules published. A budget alert was set as a spend tripwire.
6. ~~Create the Realtime Database and paste the RTDB rules from `README.md`.~~ Done — `google-services.json` was re-downloaded after creation and now includes `project_info.firebase_url`; rules are published.
7. ~~**Republish the Firestore rules from `README.md`.**~~ Done 2026-12-20. The old rules let only a room's creator update the room document, so `joinRoom`/`leaveRoom` (which update `participantIds`) were denied for everyone else.
8. ~~**Deploy `firebase/` with the signing SHA-256 in `assetlinks.json`**~~ Done 2026-12-20: the join page and `assetlinks.json` (debug key of the owner's Mac) are live. Play's app signing key was added on 2026-12-26 (the three keys' fingerprints are in `docs/play-release.md`, step 4). A build signed by another key (another computer, or Google Play's app signing key) needs its SHA-256 added to the same list and a redeploy.
9. ~~**Publish the Realtime Database rules from `README.md`** (the `games` rules).~~ Done 2026-12-20.
10. ~~**Republish the Firestore rules from `README.md`** (the `users/{uid}/blocked` and `reports` rules).~~ Done 2026-12-20.
11. ~~Real two-device sync testing~~ Done 2026-12-20 on two emulators (debug build, real Firebase): sign-in, room creation, verified App Link, invite link (cold and while running), live strokes and cursors, chat, block/unblock, report, Share, host leaving (guest sent home), Guess the drawing (start from the lobby moves everyone in, word choice, wrong and right guesses, early reveal, spoiler refusal, scores, play again). Found and fixed: back with chat open left the room; "Play again" skipped the first turn (stale clock); a 0–0 game named a winner. Since then the host can also start a game from the canvas. Run again in full on 2026-12-21 on the new build (the library update, unique room codes and the sign-in fix): everything passed, with no crashes or refused writes.
12. ~~**Publish the Firestore rules from `firebase/firestore.rules` together with the next app build**~~ Done 2026-12-21 (`firebase deploy --only firestore:rules`). They add `roomCodes/{code}` and refuse a room created without claiming its code, so builds before 2026-12-21 can't create rooms any more (none was ever released). Rooms created before keep working (joining by code still reads the room's `code` field).
13. ~~**Decide the report dialog's "Also block" default.**~~ Decided 2026-12-26: it starts unticked, so reporting and blocking are separate choices (`ReportDialog`).

**Secrets:** `app/google-services.json` is git-ignored (along with signing keys and `.env`/credential files, see `.gitignore`) and must be downloaded from the Firebase console on each machine. It was once committed and pushed to the public GitHub repo. On 2026-12-20 the history was rewritten to remove it from every commit and both branches were force-pushed: `7af357d`→`13d1e80` (`windows-wip`), `3b7c643`→`c6cdb34` (`master`). GitHub still serves the old commits by direct SHA until GitHub Support purges them, and the key was public before that, so the key was restricted in Google Cloud console (done: Android apps only, package `com.guri.gurimultiusercanvas` plus the owner's Mac debug SHA-1; a build signed by another key, such as Play's app signing key, needs its SHA-1 added there too). Any clone made before the rewrite must be reset to the new `origin/*` branches, never pushed from as-is. Never commit this file, or any other credential, again. A project hook enforces this for Claude Code: `.claude/settings.json` runs `.claude/hooks/block_secrets.py` before every Read, Edit, Write, Grep and Bash call. It refuses to read, write or show `google-services.json`, `GoogleService-Info.plist`, keystores (`.jks`, `.keystore`, `.p12`, `.pfx`), `.env` files and service-account JSON; refuses commands that print the upload-key passwords or dump the whole environment; and refuses a `git commit` or `git push` that would carry one of those files. `rm`, `ls` and `test` on them are allowed, and so is writing the CI placeholder `google-services.json` (project id `placeholder`) when no real one is there. Change the hook rather than work around it.

**Deliberately deferred (see the approved plan for full rationale — not oversights):**
- Email/Google sign-in UI (`firebase-ui-auth` dependency stays unused for now).
- Voice chat (`ChatMessage.MessageType.VOICE` unhandled).
- A "my rooms" browsing screen (`RoomRepository.observeUserRooms` implemented but unused by any screen).
- Real vector eraser (current eraser paints over in the background color rather than hit-testing/removing strokes).
- Undo of "Clear Canvas" (irreversible by design — confirmation-dialog gated instead).
- The redo "stale toggle" edge case: undo/redo target the most-recently-touched stroke per user, not a strict linear history, since `undoAction`/`redoAction` take no path/action id in their interface signatures.
- Automatic system chat messages on join/leave/kick, profile-editing UI (`UserRepository.updateUserProfile` unused), local Room persistence/offline support, canvas pan/zoom or multi-page boards, backend cleanup jobs for stale rooms.

**Known pre-existing gaps not yet addressed:**
- Unit tests cover the repositories, all ViewModels and (on the emulators) the Firebase network services, not Compose UI beyond the screenshots; there are no instrumented tests beyond the template.
- Found by the two-phone test on 2026-12-21, left for later by the owner: on "Create a Room" and "Join a Room" the keyboard covers half of the Create Room / Join Room button while typing (it can still be tapped); and after blocking from the participants sheet, the "Blocked … / Undo" snackbar shows behind the sheet (it belongs to the canvas `Scaffold`), so it has usually gone by the time the sheet is closed.
- The report dialog has no screenshot: under Robolectric an `OutlinedTextField` inside an `AlertDialog` never lets Compose report idle, so the capture times out (the "Add text" dialog has the same limitation).
