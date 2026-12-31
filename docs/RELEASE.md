# Releasing on Google Play

What is ready in the repo, and the steps only the owner can do. Steps 1–3 come first.

## 1. Server online
See [deploy/README.md](../deploy/README.md). `deploy/deploy.sh <ip>` prints the server address,
`https://<ip-with-dashes>.sslip.io`.
- Privacy policy: `https://<ip-with-dashes>.sslip.io/privacy`, served from
  [deploy/site/privacy.html](../deploy/site/privacy.html).
- Until there is a server, the same page is on Firebase Hosting (free, online since 2026-12-27): build the website (below), then `firebase deploy --only hosting` in the main folder puts both at
  `https://speako-380b5.web.app/privacy`.
- **Owner:** read the policy and replace `[CONTACT EMAIL]` with a support address (a new Gmail address is fine). Then
  redeploy.

## 2. Upload key (owner, once)
Google Play signs the app for users. We sign uploads with our own **upload key**. Make it once, keep two copies
outside the repo (for example a USB stick and a password manager), and never share it:
```
keytool -genkeypair -v -keystore D:\keys\multilingo-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```
Then create `keystore.properties` in the repo root. Git ignores it.
```
storeFile=D:/keys/multilingo-upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```
If the upload key is lost, Google can reset it, but that takes days.

## 3. Target Android version (done 2026-12-22)
The app targets API 36 (Android 16), which Google Play requires for new apps and updates from 31 August 2026.
`compileSdk` and `targetSdk` are 36 in `app/build.gradle.kts`; AGP 8.10 supports it. The app already draws edge to edge,
locks no orientation and uses no old `onBackPressed`, so the Android 16 changes needed no code. Unit tests and a phone pass
(Home, lessons, rewards) were green. Check the Play Console's rule again before each upload: it rises every year.

## 4. Build the bundle
```
server/.venv/Scripts/python tools/content/compile.py --release
.\gradlew.bat :app:bundleRelease -PapiBaseUrl=https://<ip-with-dashes>.sslip.io
```
Output: `app/build/outputs/bundle/release/app-release.aab`. Raise `versionCode` in `app/build.gradle.kts` for every
upload.

## 5. Play Console (owner)
- **Developer account:** a one-time US$25 fee, which needs the owner's approval.
- **App content forms:**
  - Privacy policy: the URL from step 1.
  - Data safety: answers below.
  - Ads: none.
  - Target audience: see the note on children.
  - Account deletion: in the app, and the URL from step 1.
- **Testing first:** Google requires new personal developer accounts to run a closed test with at least 12 testers
  for 14 days before production. Check the current rule in the Console.

### Download size

A learner's first download is 5.6 MB (it was 37.8 MB; measured with bundletool on 2026-12-27). It has the first level's recordings. Google Play
then fetches the other released levels' recordings by itself (asset pack `voices`, fast-follow, about 14 MB); until they arrive the phone's
voice reads those lines. Recordings of unreleased levels are left out. `tools/voice/split.py` divides them during the build.

- Only a bundle contains the pack. An APK of the store app (`assembleRelease` without `-PqaApp`) has the first level's recordings only.
- Local testing with bundletool simulates the delivery and skips the unpacking: 1.1.0 passed there, yet on a phone the recordings were
  downloaded and never unpacked. After each upload, install from Play and start the app twice: the second start must not log
  `startDownload([voices])` (`adb logcat | grep PlayCore`).
- The library adds the permission `FOREGROUND_SERVICE_DATA_SYNC`. Play Console may ask about it (App content, foreground services): it is
  Google's own Play Asset Delivery library, which unpacks the downloaded recordings.

### Data safety answers (matches the privacy policy)
| Question | Answer |
|---|---|
| Collects data | Yes, only for users who create the optional account (from 1.1.3), use the tutor (not in the store version yet) or agree to usage statistics |
| Personal info | Email address, name (display name), user IDs (Google account number, with Google sign-in): account management |
| App activity | In-app progress (synced): app functionality |
| Messages | Tutor chats: sent to an AI service to answer; not stored by us |
| App activity, app info and performance (**crash logs and diagnostics from 1.1.2**), device or other IDs, approximate location | Usage statistics and crash reports (Google Analytics for Firebase, Crashlytics), optional, only after the learner says yes: analytics. No advertising ID. Applies to every build made with `google-services.json`, also the offline beta |
| Audio | No. Speech recognition runs on the device; self-recordings stay on the phone |
| Shared with third parties | Tutor text goes to the AI services that process it (Groq, Google, OpenRouter); not shared for ads or marketing |
| Where accounts live | Google Firebase (login; progress in Europe), acting for us: that is processing, not "sharing" in the form |
| Encrypted in transit | Yes (HTTPS) |
| Users can ask for deletion | Yes: in the app, on the website and by email. Account deletion URL: `https://speakoapp.web.app/privacy` |

### Usage statistics (Firebase, free Spark plan)
1. Owner: create a Firebase project with Google Analytics, add the Android app `com.dgs.learn.languages` (and `com.multilingo.app.qa` to
   test), download `google-services.json` into `app/` (git-ignored: the repository is public). Without it the app builds, never asks and sends nothing.
2. Google Analytics → Admin → Custom definitions: add the event parameters `activity`, `content_id`, `level`, `question` and `answer` as dimensions, and
   `score`, `seconds`, `answered` and `times` as metrics (all made in the console by 2026-12-29). They appear in reports only from then on.
3. Events: `session_done`, `lesson_completed`, `session_quit`, `level_test_passed`, `level_test_failed`, `missed_again`
   (an item missed twice or more since it was last mastered), built in `ui/Usage.kt`; `survey_answer` (`level`, `question` = like, difficulty or
   recommend, `answer` 1 to 5), asked after a level's first unit, for three levels at most (`domain/Survey.kt`). The same event rates each kind of exercise once, from 1.1.4: `question` = `kind_match_pairs`, `kind_crossword`…, `answer` 1 (very bad) to 5 (very good).
4. Crash reports (Crashlytics, free) follow the same consent. A yes given before 1.1.2 doesn't cover them: the setting must be switched off and on.

### Forced updates
Every release on Google Play is a forced one: when Play has a newer `versionCode`, the app shows "Update Speako to continue" and
nothing else until it is installed (`data/Updates.kt`). It asks at the start and after 30 minutes away. Offline, or when the app was
not installed from Play, it opens as usual. Versions released before this was added can't be forced. Checked with a real update from Play on 2026-12-27 (1.1.0 to 1.1.1). Test the real update with two
versions on the internal testing track; in a debug build an empty file `files/qa_update` pretends there is one.

### Web version and other stores
`server/.venv/Scripts/python tools/web/build.py --firebase` writes `web/build/site`; `--api https://<server>` uses our own server instead (list the site in
its `CORS_ORIGINS`); `--youtube` writes `web/build/youtube`. Without any of them there is no account and progress stays in the browser.

**Accounts on Firebase** (free Spark plan, since 2026-12-29), for the website and, from 1.1.3, the Android app (`net/CloudTransport.kt`; a release build uses them by
itself, a test build with `-PapiBaseUrl=firebase`; no tutor and no leaderboard then). `node web/test/together.mjs` proves on the real Firebase that both share an account. Live site:
`https://speakoapp.web.app`. Setup: email login and a Firestore database in Europe (`eur3`, can't be changed), closed by
`deploy/firestore.rules`. Settings for the build: `firebase apps:sdkconfig WEB` into `web/firebase-config.json` (git-ignored; `apiKey`, `projectId`, and `googleClientId`, the web client below). Each sync adds
one entry with the changed records in our server's own format, so moving later means sending every log to `/v1/profiles/{id}/sync` in order of `at`; the logins can stay
on Firebase or be exported with `firebase auth:export`. Free limits: 50,000 reads and 20,000 writes a day, 1 GB; the site itself 360 MB of traffic a day. Changed rules take
up to 10 minutes to reach every Google server; until then some requests are still judged by the old ones.
Tests: `node --test web/test/engine.test.js` (after a site build); `SPEAKO_API=<throwaway server> node --test web/test/sync.test.js` makes accounts, so never
point it at the real server. `SPEAKO_FIREBASE=1 node --test web/test/cloud.test.js` checks login, sync and the access rules on Firebase and deletes its test accounts. The lesson rules in `web/js/engine.js` are a port of the Kotlin ones: change both.

Not in the web version: conversations, Kami News, speaking, crosswords, the Sparks shop, the tutor, statistics, Google sign-in, explanations in other languages.

| Where | How | Limits (checked 2026-12-29) |
|---|---|---|
| Windows, Mac, iPhone, any browser | the website, "Install" or "Add to Home Screen" | needs hosting; shared progress needs the server |
| Microsoft Store | the website as a PWA | free individual registration; needs the public address first |
| YouTube Playables | `web/build/youtube` | early access by request form; no other servers allowed, so its progress can't join the account; educational apps not confirmed |
| Samsung Galaxy Store | the Android app | seller account; possibly a business registration |
| Amazon Appstore | the Android app without Google services | Fire tablets and TV only since 2025-08-20; needs its own build |
| Apple App Store | the iPhone app in `ios/` (below) | US$99 a year; built on GitHub's Macs, no own Mac needed |

### iPhone app
`ios/` compiles the Android app's own sources (`app/src/main/java`) for iOS with Compose Multiplatform: a change to a lesson or screen reaches both apps. iOS has its own
version only of what talks to the phone (`ios/src/iosMain/kotlin/app`); `jvm` and `android` hold small stand-ins for the Java and Android classes the shared code names.
- Check on Windows (types only, no Mac): `python tools/ios/bundle.py --code`, then `./gradlew -p ios compileKotlinIosArm64 compileTestKotlinIosSimulatorArm64`.
- `.github/workflows/ios.yml` runs the Android app's tests on an iPhone simulator, builds the app and walks through it like a new learner (`ios/UITests`), with a picture of every screen (artifact `screenshots`). Free while the repository is public.
- A new Android-only call in shared code breaks that build: put it into a file of its own, exclude it in `ios/build.gradle.kts` and write the iOS version.
- Different from Android: no usage statistics or crash reports yet (needs an iOS app in the Firebase project), no Google sign-in (hidden in the Play version too),
  reminders and offers are planned when the app is left (iOS lets no app wake up by itself), speaking only in languages the iPhone recognizes offline.
- Accounts need `web/firebase-config.json` when `tools/ios/bundle.py` runs; without it there is no account section.

### Google sign-in
Off until a client ID exists. It needs the server: the store build without one has no accounts.
Made on 2026-12-27, in test mode (only listed test users): web client `111109870707-8r5hpkfd1jm6c8jr3rv17trvoq34ceub.apps.googleusercontent.com`
and an Android client for the QA app with the debug key. Missing: the Android client for the store app, and publishing the consent screen.
1. Google Cloud (the Firebase project): set up the OAuth consent screen, then make a **web** client and one **Android** client per
   package and signing key (SHA-1). The store app needs the SHA-1 of Google Play's own signing key (Play Console → App integrity).
2. Put the web client's ID in `GOOGLE_CLIENT_ID` (server `.env`) and build the app with `-PgoogleClientId=<same ID>`.
3. Run `alembic upgrade head` on the server (new column `account.google_sub`).

### Children
Child profiles exist. If the store listing targets children under 13, the app falls under Google Play's Families
policy, which brings stricter rules (for example, an AI chat may need extra safeguards). The simplest start is
**13+**, with child profiles managed by a parent. **Owner decision.**

## Store listing text (draft, English)
**For the offline beta** (built without `-PapiBaseUrl`: no tutor, accounts or Kami News) use the listing, pictures, video and form
answers in `D:\MultiLingo-Social\store` (`LISTING.md`). The text below is for a release with the server online and the news in it.

- **Name:** Speako: Learn Languages (package `com.dgs.learn.languages`)
- **Short description (80 characters max):** French from your first word to B1, with stories, conversations and an AI tutor.
- **Full description:**
  > Learn French step by step, from your very first words to confident everyday conversations.
  >
  > • 20 levels from complete beginner to B1, with short lessons you can finish in a few minutes
  > • Real conversations: order food, rent a flat, talk about a film, answer back and see where the story goes
  > • Kami News: a short news story at every level, told by the characters you meet in the course
  > • Every word and sentence spoken by a cast of characters, each with their own voice
  > • Crosswords, listening and speaking practice, and a review of your own mistakes
  > • An optional AI tutor to chat or call in French, with explanations in English
  > • Works offline. No account needed; create one only to sync between phones.
  >
  > Explanations in English.

The text is a draft: check the claims against the release build before publishing. Add Urdu to the listing only once
the Urdu content is reviewed.
