# Guri Multi-User Canvas

A native Android app for real-time collaborative drawing. Multiple users join a shared "room" via a room code and draw together on the same canvas, with strokes, cursors, and chat synced live through Firebase.

> **Status:** in active development. Rooms, real-time drawing, live cursors, chat, host controls, PNG export and sharing are implemented — see [Project status](#project-status).

## Features

- Real-time synchronized canvas for collaborative drawing
- User authentication (anonymous or email)
- Room creation and joining via unique codes, invite links and QR codes
- Chat messaging between participants
- Admin controls for room moderation
- Undo/redo functionality
- Guess the drawing: a turn-based party game on the shared canvas
- Canvas saving and exporting

## Tech stack

- **Kotlin** + **Jetpack Compose** (Material 3) for UI
- **Hilt** for dependency injection
- **Coroutines / Flow** for async and real-time streams
- **Firebase**: Authentication, Firestore, Realtime Database, Storage
- **Navigation Compose** for in-app navigation
- **Coil** for image loading
- **Room** (local persistence — dependency present, not yet used)

## Project structure

The app follows a modular, clean-architecture-style layout:

```
app                 → Application entry point, navigation host (incl. invite links), theme
feature/auth        → Anonymous sign-in
feature/room        → Create / join a room, lobby (invites, host controls, starting a game)
feature/canvas      → Drawing screen: tools, chat, cursors, save / share, the Guess the drawing game
core/ui             → Shared Compose components (DrawingCanvas, ColorSelector, ParticipantsList, QrCode, ...)
core/data           → Repository layer, sits between features and core/network
core/network        → Firebase-backed service implementations
core/model          → Plain Kotlin data models (User, DrawRoom, DrawPath, GameState, ...) and the Result<T> type
core/common         → Shared constants and utilities, invite links, the game's rules
core/testing        → Fakes and test helpers for unit tests
firebase/           → Firebase security rules and their tests, and the website (invite links, privacy policy); not a Gradle module
```

Dependencies flow one direction only: `app` → `feature:*` → `core:ui` / `core:data` → `core:network` → `core:model` / `core:common`.

## Getting started

### Prerequisites

- Android Studio 2026.2.2 or newer (needed for AGP 9.5)
- JDK 25: Android Studio's bundled JBR is fine. Gradle 9.9.4 runs on it; the app is compiled to Java 17 bytecode for Android.
- An Android device or emulator running API 24+

### Firebase setup

This app requires a Firebase project for authentication, real-time sync, and storage.

1. ~~**Create a Firebase project** at the [Firebase Console](https://console.firebase.google.com/).~~ Done.
2. ~~**Register the Android app** with package name `com.guri.gurimultiusercanvas`.~~ Done.
3. **Download `google-services.json`** (Firebase console → Project settings → Your apps) and place it in the `app/` module directory. **Needed on every machine:** the file holds the project's API key, so it is git-ignored and not in the repo, and the build fails without it.
4. ~~**Apply the Google Services Gradle plugin** — uncomment `alias(libs.plugins.google.services)` in `app/build.gradle.kts`'s `plugins {}` block.~~ Done — `:app:assembleDebug` builds successfully with it applied.
5. **Enable the following in the Firebase Console:**
   - **Authentication** → enable the Anonymous sign-in provider — Done, confirmed enabled
   - **Cloud Firestore** → create a database — Done
   - **Realtime Database** → create a database — Done (`google-services.json` was re-downloaded afterward so it includes `project_info.firebase_url`)
   - **Storage** → set up a bucket for saved canvas images — Done (project upgraded to Blaze plan)

#### Security rules

The rules live in files in `firebase/`, next to `firebase.json`:

| File | Protects |
|---|---|
| `firebase/firestore.rules` | Firestore: profiles, block lists, reports, rooms, room codes and participants |
| `firebase/database.rules.json` | Realtime Database: canvas strokes and the room lock, cursors, chat, Guess the drawing |
| `firebase/storage.rules` | Storage: saved canvas images |

**Publish them** (with the Firebase CLI, logged in, see [Invite links](#invite-links-firebase-hosting)):
```
cd firebase
firebase deploy --only firestore:rules,database,storage
```
This replaces the rules in the console, so change the files, not the console. Deploying only these three targets
leaves the website and any Firestore indexes alone.

**Test them** before publishing. `firebase/rules-tests/` checks every rule on the Firebase emulators (a `demo-`
project, so no real data and no login); CI runs the same tests on every push. Needs Node 22 and Java 25 (the Firebase CLI refuses older):
```
cd firebase/rules-tests
npm ci
npm test
```
A rule change goes with a test change: a test that should now pass or fail, in `firestore.test.js`,
`database.test.js` or `storage.test.js`.

**Publish the rules together with an app update that needs them.** Since 2026-12-21 a room is created in one
transaction with its `roomCodes/{code}` document, which keeps codes unique, and the rules refuse a room without
one: an older build of the app can't create rooms under the new Firestore rules, and the new build can't
under the old ones.

#### Firebase code tests

The app's own Firebase code (`core:network`: rooms, canvas, game, moderation, users) has tests that run the real
services, as several signed-in phones at once, against the same emulators and rules. Without the emulators they
are skipped, so `./gradlew test` works anywhere. To run them (Node 22 and Java 25, as above):
```
cd firebase/rules-tests
npm ci
npm run test:android
```
CI runs them after the rules tests and fails if any were skipped. Saving the canvas to Storage isn't covered:
the Storage SDK can't upload from a desktop JVM, only from a phone.

### Invite links (Firebase Hosting)

Invite links look like `https://gurimultiusercanvas.web.app/join/K7MP2QX9R`. The app makes them and opens them; the
website that serves them lives in `firebase/public/`. Until it is deployed, a tapped link or a scanned QR code (which holds the same link) shows Firebase's
"Site not found" page; typing the code on the Join a Room screen always works.

1. **Deploy the site** (once, and again whenever `firebase/public/` changes). On your Mac:
   ```
   npm install -g firebase-tools
   firebase login
   cd firebase
   firebase deploy --only hosting
   ```
   The link then opens a page with the room code and an **Open in Guri Canvas** button.
2. **Let Android open links straight in the app.** Android only does this once the site's `assetlinks.json` lists
   the fingerprint of the key the app is signed with.
   - Print it: `./gradlew :app:signingReport` and copy the `SHA-256` line of the `debug` variant.
   - Paste it over `REPLACE_WITH_YOUR_DEBUG_SHA256` in `firebase/public/.well-known/assetlinks.json` and deploy again.
   - When the app goes on Google Play, add Play's **App signing key** SHA-256 (Play Console → Test and release →
     App integrity) as a second entry in the same list.
   - Check it: `adb shell pm verify-app-links --re-verify com.guri.gurimultiusercanvas`, then
     `adb shell pm get-app-links com.guri.gurimultiusercanvas` should say `verified`.

The fingerprint is public by design (it identifies the app, it can't sign anything), so committing it is fine.

### Build and run

```
# Build the whole project
./gradlew build

# Assemble a debug APK
./gradlew :app:assembleDebug

# Install and run on a connected device/emulator
./gradlew :app:installDebug
```

### Testing

```
# Run all JVM unit tests
./gradlew test

# Run unit tests for a single module
./gradlew :core:data:test

# core:network's tests need the Firebase emulators (skipped otherwise), see "Firebase code tests"

# Run instrumented tests (requires a connected device/emulator)
./gradlew :app:connectedDebugAndroidTest
```

## Project status

- ✅ Module graph, Hilt DI wiring and shared data models (`core:model`, `core:common`)
- ✅ Anonymous sign-in, end to end (`core:network` → `core:data` → `feature:auth`)
- ✅ Rooms — create with a unique code, join by code, lobby with live participants (Firestore)
- ✅ Canvas — strokes synced through Realtime Database child events, per-user undo/redo, freehand / line / rectangle / oval / text tools
- ✅ Live cursors and in-room chat
- ✅ Host controls — lock the canvas, kick a participant, end the session — enforced in the security rules
- ✅ Export — render the canvas to PNG and upload it to Firebase Storage
- ✅ Invite friends — a QR code, a link and the share sheet from the lobby; a link opens the app and joins the room (after sign-in if needed). The website in `firebase/` is deployed; `assetlinks.json` has the debug build's fingerprint, so links open the app directly, see [Invite links](#invite-links-firebase-hosting)
- ✅ Guess the drawing — a party game: the host starts it from the lobby, players take turns drawing a secret word while the rest guess in the banner or the chat, with a timer, points for fast guesses and a leaderboard
- ✅ Share as image — send the drawing as a PNG to any app (WhatsApp, Instagram, Gmail…) through the Android share sheet, with an invite link while the room is open; nothing is uploaded
- ✅ Report and block — report a participant or a chat message (stored in Firestore `reports` for review in the console); block someone to hide their strokes, cursor and messages for you
- ✅ Firebase project set up, all rules published; Blaze plan with a budget alert

See `CLAUDE.md` for a deeper architectural breakdown intended for contributors working with AI coding assistants.
