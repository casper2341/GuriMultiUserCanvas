# Publishing Guri Canvas on Google Play

What's in the repo already:
- The app targets API 36 (Play's minimum for new apps) and is called "Guri Canvas".
- Release builds are signed with an upload key read from environment variables (`app/build.gradle.kts`), so no key or password is ever in git.
- Release builds are shrunk with R8 (about 4 MB instead of 18 MB). The Firebase model classes are kept as they are (`core/model/consumer-rules.pro`), because Firebase reads them by name.
- `.github/workflows/ci.yml` runs every unit test on each push and pull request.
- `.github/workflows/release.yml` builds a signed app bundle when you push a `v*` tag and uploads it to the **internal testing** track as a draft.
- `firebase/public/privacy.html` is the privacy policy page.

What only you can do is below, in order. Steps 1–5 are one-time.

## 1. Create the upload key (on your Mac, once)

```
keytool -genkeypair -v -keystore ~/guri-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

It asks for a password and your name. **Keep `guri-upload.jks` and the password safe and out of the project folder** (a password manager plus a backup). Never commit it; `.gitignore` already refuses `*.jks`.

Play App Signing keeps the real app signing key at Google. This upload key only proves an upload is yours, and Google can reset it if you lose it.

## 2. Privacy policy

1. In `firebase/public/privacy.html`, replace both `CONTACT_EMAIL` with the address you want users to write to.
2. From `firebase/`, run `firebase deploy --only hosting`.
3. The policy is then at `https://gurimultiusercanvas.web.app/privacy.html`.

## 3. Create the app in Play Console and upload the first bundle by hand

Play's API can't create an app or accept its very first bundle, so the first one goes in by hand.

1. Play Console → Create app: name "Guri Canvas", App, Free.
2. Build the first bundle on your Mac. In the project folder:
   ```
   export UPLOAD_KEYSTORE_FILE=~/guri-upload.jks UPLOAD_KEY_ALIAS=upload
   read -s UPLOAD_KEYSTORE_PASSWORD && export UPLOAD_KEYSTORE_PASSWORD UPLOAD_KEY_PASSWORD=$UPLOAD_KEYSTORE_PASSWORD
   ./gradlew :app:bundleRelease -PversionCode=100 -PversionName=1.0.0
   ```
   The bundle is `app/build/outputs/bundle/release/app-release.aab`.
3. **Try the shrunk build on the emulators first.** Release builds are shrunk by R8, and only a real run shows a mistake in its keep rules (rooms, strokes or games that come back empty). In the same shell:
   1. `keytool -list -v -keystore ~/guri-upload.jks -alias upload` prints the upload key's SHA-1 and SHA-256. Add both in the **Firebase console** (Project settings → your Android app → Add fingerprint), and the SHA-1 to the **Android API key** in Google Cloud console (APIs & Services → Credentials), next to the debug one. Without that, Firebase refuses the build's sign-in.
   2. `./gradlew :app:assembleRelease -PversionCode=100 -PversionName=1.0.0` builds `app/build/outputs/apk/release/app-release.apk`.
   3. Ask Claude to "run the two-phone test on the release build". Invite links open the browser page instead of the app for this build (`assetlinks.json` doesn't list the upload key); typing the code works.
4. Testing → Internal testing → Create new release → upload the `.aab`. (The bundle carries R8's name map inside, so Play Console shows crashes with the real names.) Accept Play App Signing when asked.

## 4. Fix sign-in and invite links for Play's signing key

This app's three keys (fingerprints are public; record a new one here if a key ever changes):

| Key | SHA-1 | SHA-256 |
|---|---|---|
| Debug (owner's Mac) | `40:D1:71:F0:B8:07:06:D5:0B:EA:F9:54:9C:26:68:13:70:AD:57:9E` | `C7:99:A0:16:DD:6E:C8:B3:28:61:66:BF:A9:33:B2:6D:FD:6E:55:D4:99:1A:DA:26:F7:67:A9:71:99:0B:03:AC` |
| Upload (`~/guri-upload.jks`, alias `upload`) | `3D:71:EB:53:A6:BD:E1:43:03:45:25:2E:6C:99:DB:EB:41:3C:C9:69` | `71:E1:0D:9B:54:33:36:39:25:F4:E5:67:CA:52:AD:AB:4B:68:25:7D:6C:9F:02:61:95:A9:C6:AC:EE:B2:95:DB` |
| Play app signing (installs from Play) | `FE:C6:58:85:94:03:1D:BF:A7:36:21:92:FC:26:33:EC:78:2A:B3:59` | `1C:B4:F9:FB:47:C8:A6:B0:18:9E:56:42:06:A0:B8:86:65:BE:62:AF:64:AF:6A:68:D4:B1:F7:E8:F9:B2:EB:21` |

`assetlinks.json` lists the debug and Play keys (not the upload key, so invite links open the browser page for a release build you install yourself).

Once Play signs the app, installs from Play carry Google's key, not your Mac's debug key. In Play Console → Test and release → App integrity → App signing, copy the **app signing key** certificate's SHA-1 and SHA-256, then:

1. **Firebase console** → Project settings → your Android app → Add fingerprint: add the SHA-1 and SHA-256.
2. **Google Cloud console** → APIs & Services → Credentials → the Android API key: add the package with the new SHA-1 (it's restricted to your Mac's debug SHA-1 today, so Play builds would be refused without this).
3. **Invite links:** add the SHA-256 to `firebase/public/.well-known/assetlinks.json` (next to the debug one) and redeploy hosting. Tell Claude and it will make the change.

## 5. Let GitHub publish

1. **Service account:** Google Cloud console (project `gurimultiusercanvas`) → IAM & Admin → Service accounts → Create (e.g. `play-publisher`), no roles → Keys → Add key → JSON. Then enable the "Google Play Android Developer API" for the project.
2. **Play Console** → Users and permissions → Invite new users → the service account's email → app permissions for Guri Canvas: "Release to testing tracks" (add "Release to production" later if you want GitHub to do production too).
3. **GitHub** → repository → Settings → Secrets and variables → Actions → New repository secret, one for each:

   | Secret | Value |
   |---|---|
   | `GOOGLE_SERVICES_JSON_BASE64` | output of `base64 -i app/google-services.json` |
   | `UPLOAD_KEYSTORE_BASE64` | output of `base64 -i ~/guri-upload.jks` |
   | `UPLOAD_KEYSTORE_PASSWORD` | the keystore password |
   | `UPLOAD_KEY_ALIAS` | `upload` |
   | `UPLOAD_KEY_PASSWORD` | the key password (the same one if you didn't set a separate one) |
   | `PLAY_SERVICE_ACCOUNT_JSON` | the whole service account JSON file, pasted as text |

   Delete the downloaded service account JSON from your Mac afterwards; GitHub keeps the only copy it needs.

## 6. Every release after that

```
git tag v1.0.1
git push origin v1.0.1
```

GitHub runs the tests, builds and signs the bundle, and uploads it to internal testing as a draft. In Play Console, review the draft and roll it out (or promote it to closed testing / production). Version codes go up by themselves (100 + the workflow's run number).

After the app's first review, change `status: draft` to `status: completed` in `release.yml` so uploads roll out to internal testers straight away.

## 7. Store listing and app content (Play Console → Policy → App content)

- **Privacy policy:** the URL from step 2.
- **App access:** all features available without special access (sign-in is anonymous).
- **Ads:** no ads.
- **Content rating:** answer the questionnaire; say yes to "users can interact / exchange messages" (chat) and "users can share content" (drawings).
- **Target audience:** see the note on children below before answering.
- **Data safety:**
  - Data collected: *App activity → Other user-generated content* (drawings), *Messages → Other in-app messages* (chat), *App info and performance*: none, *Device or other IDs*: none, *Personal info → User IDs* (the anonymous ID).
  - Purpose: App functionality. Not shared with third parties. Encrypted in transit: yes. Users can request deletion: yes (by email, see the policy).
- **Store listing:** everything is ready in `docs/store/`: the name, short and full description to paste (`listing.md`), the 512×512 icon, the 1024×500 feature graphic and six phone screenshots.

## 8. Before production: the closed test

New personal developer accounts must run a **closed test with at least 12 testers who stay opted in for 14 days in a row** before they can apply for production. Create a closed testing track, add testers by email (a Google Group is easiest), share the opt-in link, and keep them opted in for the full 14 days.

## Children (under 13)

Including children in the target audience brings in Play's Families policy. For an app with chat and shared drawings that means, before submitting with children in the audience:
- an in-app online-safety reminder before children can share freeform content;
- adult action (for example a parent PIN or birthdate check) before children can exchange personal information;
- a way for a parent to manage social features (for example turn chat off);
- Families-compliant data practices (the app already has no ads and no analytics).

These are app changes still to build. Until they exist, declare the target audience as 13 and over.
