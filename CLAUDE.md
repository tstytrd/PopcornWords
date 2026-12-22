# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Public repository — read before every commit

This repo is public on GitHub (`tstytrd/PopcornWords`). Before staging anything, check the diff for anything private:

- Never commit signing material: `*.jks`, `*.keystore`, `*.p12`, keystore passwords, or a `signingConfig` with real values in `build.gradle.kts`. Release signing is done through Android Studio's "Generate Signed Bundle/APK" wizard, so no credentials belong in the repo.
- Never commit `local.properties` (machine-specific SDK path; already gitignored) or the Play Store upload bundle in `app/release/` (`app-release.aab`).
- Don't add local machine paths, device serials, logcat dumps, or screenshots that show personal data.
- The app is for young children: don't add real student names, school records, or recordings to test data, word lists, or docs. Use placeholders.
- The contact email in `PRIVACY_POLICY.md` / `privacy_policy.html` / `index.html` is intentionally public. Don't add other personal contact details.
- `.idea/` files are partly tracked. Stage them only when the change is intentional (e.g. a toolchain upgrade), not as incidental IDE churn.

Stage files by name (`git add <path>`), not `git add -A`, and review `git diff --cached` before committing.

## Commands (Windows, from repo root)

```powershell
.\gradlew.bat assembleDebug          # build debug APK -> app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat installDebug           # build + install on the connected device
.\gradlew.bat test                   # JVM unit tests (app/src/test)
.\gradlew.bat testDebugUnitTest --tests "com.example.popcornwords.ExampleUnitTest"   # single test class
.\gradlew.bat connectedAndroidTest   # instrumented tests on device (app/src/androidTest)
.\gradlew.bat lint                   # Android lint
```

Gradle daemon runs on JetBrains JDK 21 via the foojay toolchain (`gradle/gradle-daemon-jvm.properties`).

The developer usually tests on a physical phone over USB debugging. `adb` is not on PATH; use the SDK copy:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell am start -n com.tstytrd.popcornwords/com.example.popcornwords.MainActivity
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" logcat -v brief AndroidRuntime:E SpeechRecognizer:* *:S
```

Speech recognition needs a real device with Google speech services; the emulator is unreliable for the Practice screen.

## Architecture

Single-activity Jetpack Compose app (Kotlin, Material 3, Room, Navigation Compose). No ViewModels or DI: screens receive `WordDao` directly and collect its `Flow`s, launching writes with `coroutineScope.launch(Dispatchers.IO)`.

- **IDs:** `namespace` (Kotlin package) is `com.example.popcornwords`, but `applicationId` is `com.tstytrd.popcornwords` (the Play Store ID). Don't change `applicationId`: it would become a different app and existing installs wouldn't upgrade.
- **`MainActivity.kt`** owns the platform services and passes them down: it creates the single `SpeechRecognizer` and `TextToSpeech` instances, handles the `RECORD_AUDIO` permission, and hosts `AppNavigation` (the `NavHost` with string routes `main_menu`, `practice`, `learn`, `games`, `sentence_game`, `sound_match`, `word_search`, `parent_dashboard`). Most screens (Main Menu, Practice, Session Complete, Parent Dashboard + math gate) still live in this one large file; newer screens go in their own files (`ui/LearnScreen.kt`, `GamesScreens.kt` for the Games menu and Sentence Game, `SoundMatchScreen.kt`, `WordSearchScreen.kt`). Games reuse `SessionCompleteScreen` for their end screen.
- **Rotation:** `MainActivity` declares `android:configChanges` (orientation, screen size, etc.) in the manifest, so turning the phone does not recreate the activity and every screen's `remember` state (game rounds, Practice queue) survives. Keep it that way; removing it brings back the "rotating resets the game" bug. Game layouts must still fit sideways (the Sentence Game scrolls).
- **Game audio:** each game screen creates and shuts down its own `TextToSpeech` plus a `ui/SuccessChime` (a synthesized `AudioTrack` chime, so there are no audio assets). On a correct answer, play the chime first and speak only after `chime.durationMs`, so the two don't overlap.
- **Word Search:** puzzle logic lives in `data/WordSearchGenerator.kt` with no Android dependencies, so `WordSearchGeneratorTest` covers it directly. `WordSearchLevel` sets each level's word count, grid size, allowed directions (never backwards) and preferred grades. Words must be 2+ letters a–z (so "a", "I" and "don't" are skipped), and a drag counts if any straight line spells an unfound word, forwards or backwards.
- **Sound-alike words:** `SOUND_ALIKE_GROUPS` in `SoundMatchScreen.kt` lists Dolch homophones (to/two/too, for/four, …). Any game that asks kids to tell words apart by sound must not put two words from one group together; `SoundMatchWordsTest` covers this.
- **Practice / mastery loop** (`PracticeScreen`): active words are shuffled into a `masteryQueue`; a word missed (or passed) is marked `isTricky` and re-queued at the back. The session ends only when the queue is empty. Matching is lenient: lowercase, and correct if any recognizer alternative equals or contains the target word. Hold-to-talk calls `startListening` / `stopListening`; `ERROR_CLIENT` is ignored on purpose (it fires on cancel).
- **Data:** one Room table `words` (`WordEntity`: `word`, `listName` = grade level, `isEnabled`, `isTricky`, `timesPracticed`, `timesCorrect`). Grade names are plain strings (`"Pre-Primer"`, `"Primer"`, `"First Grade"`, `"Second Grade"`, `"Third Grade"`) used as both category keys and UI tab labels, so keep them identical across `DolchWordsData`, queries and UI.
- **Seeding:** `PopcornWordsApplication.onCreate` inserts the 220 Dolch words from `DolchWordsData` if the `Pre-Primer` list is empty. The parent dashboard's "Reset" restores the same data.
- **Schema changes:** `AppDatabase` is version 2 with `fallbackToDestructiveMigration()` and `exportSchema = false`. Bumping the version wipes users' custom words and stats. If a schema change has to keep user data, write a real `Migration` instead.

## Release routine (every release)

Past releases (`v1.0.0`, `v2.1.0`) followed these steps; repeat them for each new version:

1. **Version bump** in `app/build.gradle.kts`: increment `versionCode` by 1 and set `versionName` (semver, e.g. `2.2.0`).
2. **README.md:**
   - Update the "Download APK (vX.Y.Z)" badge text near the top. The "Latest Release" badge updates by itself.
   - Add or adjust the ✨ Features section for new functionality (emoji-prefixed `###` subsections with bold-label bullets, matching the existing style).
   - Keep the Tech Stack table (SDK levels etc.) and Project Structure accurate.
3. **APK:** build and copy the APK to `releases/popcorn-words-vX.Y.Z.apk` (committed to the repo).
4. **Commit** with a Conventional Commits message. Release commits use the version as scope: `feat(vX.Y.Z): <summary>`. Others use `feat:`, `fix:`, `docs:` or `chore:`.
5. **Tag** `vX.Y.Z` on the release commit and push the commit and the tag.
6. **GitHub release** with the GitHub CLI (`gh`, signed in as `tstytrd`; it isn't the git credential helper, so git pushes keep using the saved Windows git login). If `gh` isn't on PATH in an older shell, it's at `$env:LOCALAPPDATA\Microsoft\WinGet\Packages\GitHub.cli_*\bin\gh.exe`. Write the notes to a temp file outside the repo, then:

   ```powershell
   gh release create vX.Y.Z releases/popcorn-words-vX.Y.Z.apk -R tstytrd/PopcornWords --verify-tag --title "Popcorn Words vX.Y.Z" --notes-file <notes.md> --latest
   ```

   Body format:

   ```markdown
   ## 🍿 Popcorn Words vX.Y.Z

   ### What's New:
   - **🎯 Feature name** — one-line description
   - **🐛 Bug fix name** — one-line description

   ### 📲 Downloads:
   - `popcorn-words-vX.Y.Z.apk` — Direct debug APK installable on Android 8.0+
   ```

7. If the change affects data collection or permissions, update `PRIVACY_POLICY.md`, `privacy_policy.html` and `index.html` together, and check that `PLAY_STORE_SUBMISSION_GUIDE.md` (Data Safety answers) still holds.
