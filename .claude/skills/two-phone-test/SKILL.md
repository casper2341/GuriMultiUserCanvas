---
name: two-phone-test
description: Runs Guri Canvas on two Android emulators against the real Firebase project and walks the full two-player checklist (sign-in, rooms, invite links, live drawing, chat, report/block, share, leaving, Guess the drawing), then reports pass/fail with screenshots. Use when asked to test the app end to end, on two phones or emulators, before a release, or after a change to sync, rooms, moderation or the game. Optional argument names a part to run alone ("game", "invite", "moderation", "screens").
---

# Two-phone test

The unit tests use fakes, so only this test proves that two real phones see each other through
Firebase. It first passed in full on 2026-12-20 (see CLAUDE.md, TODO 11), finding three bugs, and again on
2026-12-21 on the build with the library update and unique room codes.

## Where it runs

It needs the Android emulator, so it runs on the owner's Mac (`macbook-air`, project folder
`~/AndroidStudioProjects/GuriMultiUserCanvas`), never in a cloud container (no `/dev/kvm`, no
`google-services.json`).

- In a Claude Code session on the Mac: run the commands as they are.
- In a cloud session: every command needs `_host: "macbook-air"`. If the Mac isn't attached, ask for
  the folder once with `request_computer_folder`; if the owner declines, stop and say the test needs it.
  Bring the Mac copy up to date only by the reviewed git route (fetch, show the commit and the diff,
  wait for the owner's go-ahead) before building there.

## 1. Build and start

```
./gradlew :app:assembleDebug        # needs app/google-services.json, which is only on the Mac
emulator -list-avds                  # expect GuriTest_A and GuriTest_B
```
If either AVD is missing, create it from an installed phone image (`sdkmanager --list_installed`),
for example:
`avdmanager create avd -n GuriTest_A -k "system-images;android-36;google_apis;arm64-v8a" -d pixel_7`.

Start both as **background** commands (they run until stopped), then wait for boot:
```
emulator -avd GuriTest_A -port 5554 -no-boot-anim -no-snapshot-save
emulator -avd GuriTest_B -port 5556 -no-boot-anim -no-snapshot-save
adb -s emulator-5554 wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done'
adb -s emulator-5556 wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done'
```
For the **release build** (asked as "on the release build", to check R8's shrinking), install
`app/build/outputs/apk/release/app-release.apk` instead, built as in `docs/play-release.md` step 3.
Then step 3 below is expected to fail (`assetlinks.json` lists only the debug key), and steps 4–5 use
`guricanvas://join/<CODE>` instead of the https link. Empty rooms, strokes or games, or a crash on
opening a room, point at the keep rules in `core/model/consumer-rules.pro`.

Fresh install on both, so each starts signed out as a new anonymous user:
```
for s in emulator-5554 emulator-5556; do
  adb -s $s uninstall com.guri.gurimultiusercanvas
  adb -s $s install -r app/build/outputs/apk/debug/app-debug.apk
done
adb -s emulator-5554 shell am start -n com.guri.gurimultiusercanvas/.MainActivity
```

## 2. Drive the phones

Use the helper next to this file (A = `emulator-5554`, the host; B = `emulator-5556`, the guest):
```
UI=.claude/skills/two-phone-test/ui.py
python3 $UI emulator-5554 texts            # what's on screen: "x,y  text | description"
python3 $UI emulator-5554 tap "Create a Room"
python3 $UI emulator-5554 tap "Room name" && python3 $UI emulator-5554 type "Two phone test"
python3 $UI emulator-5554 swipe 300 1500 800 1900 600   # a stroke on the canvas
python3 $UI emulator-5554 shot a_lobby                  # /tmp/guri/a_lobby.png; look at it with Read
```
- Read the screen with `texts` after every step and `sleep 2`–`6` after anything that waits for
  Firebase. Tap by label, not coordinates, whenever a label exists.
- `tap "<text>" 1` picks the second match (a dialog's "Report" button after the menu's "Report").
- Look at screenshots of each new screen yourself (Read the PNG); text alone misses overlaps.
- When something fails, check `adb -s <serial> logcat -d | grep -iE "PERMISSION_DENIED|Exception|guri" | tail -20`
  before deciding why: a denied write means the rules in `firebase/` and the app disagree.
- Back on the canvas with the chat open only closes the chat; a second back leaves the room. Don't
  press back on B unless the step is about leaving: a guest who left makes later steps fail for the
  wrong reason ("A game needs at least 2 players.").
- `tap` takes the first element containing the text, so a heading can win over the field or button
  you meant: "Room code" hits "Enter a room code to join friends", and the report dialog's "Report"
  needs `find Report` and `tapxy` on the button. Check `texts` when a typed value doesn't appear.
- The drawer has 20 seconds to pick a word (`GuessGame.CHOOSE_MILLIS`); after that the turn is skipped. Pick it in the
  same command that reads the choices rather than after a long `sleep`.
- A snackbar raised while a bottom sheet is open shows behind the sheet: to see the block/unblock
  message, close the sheet (`back`) straight after the tap and read `texts` at once.

## 3. Checklist

Run the parts in order (later parts reuse the room); with an argument, run only that part, setting
up what it needs. Record each line as PASS, FAIL (with what happened) or SKIPPED (with why).

**Basics**
1. A: "Start Drawing" signs in anonymously; the home screen shows.
2. A: Create a Room; the lobby shows the room code and A as host (star).

**Invite** (`invite`)
3. `adb -s emulator-5556 shell pm get-app-links com.guri.gurimultiusercanvas` says `verified` for
   `gurimultiusercanvas.web.app`. If not, `assetlinks.json` lacks this build's SHA-256 (README, Invite links).
4. Cold start: B not running, `adb -s emulator-5556 shell am start -a android.intent.action.VIEW -d "https://gurimultiusercanvas.web.app/join/<CODE>"`.
   B goes through sign-in and lands in A's lobby; A's list shows B.
5. While running: B leaves, then open the link again; B joins without restarting.

**Drawing** 
6. Both "Enter Canvas". A draws a stroke: it appears on B. B draws: it appears on A.
7. While one draws, the other sees a live cursor with the drawer's name.
8. Undo on A removes A's last stroke on both phones.

**Chat**
9. A opens Chat, sends "Hello from A"; B's chat shows it.

**Moderation** (`moderation`)
10. B: Participants → "More options for" A → "Block <A's name>" (`tap "Block "`). A's strokes, cursor and messages vanish on B;
    a snackbar offers Undo (behind the sheet: see the note in part 2). Unblock: they come back at once.
11. B: long-press A's chat message (`longpress x y` at its centre) → Report message → pick a reason →
    Report. The "Thanks for reporting" notice shows (the report is only visible in the Firebase console).
    "Also block" starts unticked (the owner's choice); leave it so, and B keeps seeing A for later steps.

**Share**
12. A: "Share drawing" opens the share sheet with the image and a "Join in" link. Back out.

**Guess the drawing** (`game`)
13. From the lobby: A taps Play → "Everyone draws once" → Start game. Both phones move to the canvas.
14. The drawer (read `texts` to see who) gets three word choices; the other phone doesn't see them.
15. The drawer picks a word and draws. The guesser sends a wrong guess ("Type your guess", then
    "Send guess"): it shows as an ordinary chat message on both phones, nothing is revealed. Then the
    right word: the guesser sees "You got it: …", chat says "… guessed the word!" (the word itself
    is never sent), and with everyone guessed the turn ends early with "The word was …" on both.
16. Spoiler: whoever knows the word types it in chat; it's refused ("No spoilers!") and never reaches
    the other phone.
17. After the last turn: results with scores and the right headline (a winner, a tie, or "Nobody
    scored" for 0–0). "Play again" starts at turn 1 with the full timer.
18. From the canvas: with no game running, the host's top bar shows the game icon ("Play Guess the
    drawing"), the guest's doesn't; starting there works like the lobby.

**Leaving**
19. A (the host) taps "Leave room": the room ends and B is sent home (no message is shown; the
    app only navigates).

**Screens** (`screens`; the Android 16 edge-to-edge check)
20. Screenshot every screen on both phones: sign-in, home, create, join, lobby, invite dialog,
    canvas (both toolbar rows), chat open with the keyboard up, participants sheet, report dialog,
    start-game dialog, game banner in each phase, results. Look at each for content under the status
    bar or navigation bar, a keyboard covering the text field, or clipped buttons. Repeat the canvas
    and lobby in dark mode: `adb -s <serial> shell cmd uimode night yes` (and `no` to undo).

## 4. Finish

- Stop both emulators by their background task ids (or `adb -s <serial> emu kill`).
- Report a table: step, PASS/FAIL/SKIPPED, a note; attach the screenshots that show a failure or a
  new screen. For each FAIL, say whether it's the app, the rules or the test, with the evidence
  (logcat line, screenshot). Fix bugs only if the owner asks.
- If the steps above went stale (a label renamed, a new feature), update this file in the same change.
