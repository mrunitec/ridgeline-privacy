# Ridgeline for Google Play: instructions for the assistant or person building it

Goal: turn this folder into a signed app bundle (.aab) and put it in **internal testing** in the owner's Play Console. Do not send it to production.

## What is here
- `app/src/main/assets/game.html`: the complete game, one file. Do not edit it. To update the game, replace this file and raise `versionCode`.
- A small Android app that shows the game full screen. It handles the back button, photo saving and the microphone for voice chat. It has no libraries, ads or trackers.
- `.github/workflows/android.yml`: builds the app on GitHub, for when Android tools are not available.

## State
This project has NOT been compiled or run on a phone yet. The game itself and the two scripts the app adds to it were tested in Chrome. Compile it, fix any build error, and test the debug .apk on a real phone before uploading.

## Ask the owner first
1. Is Ridgeline already in Play Console? If yes, `applicationId` in `app/build.gradle` must equal its package name, `versionCode` must be higher than the last upload, and the same upload key must be used.
2. If it is new, is `com.blackoutstudios.ridgeline` right? It can never change after the first upload.

## Build
Needs JDK 17+, Android SDK 36 and Gradle 8.14.
1. `gradle assembleDebug`, install the .apk on a phone and test: riding, sound, back button, saving a photo, joining a room, voice.
2. If there is no upload key, help the owner create one with `keytool`. The owner keeps the key file and passwords; never put them in a repository or a chat.
3. Set RIDGELINE_KEYSTORE, RIDGELINE_STORE_PASSWORD, RIDGELINE_KEY_ALIAS and RIDGELINE_KEY_PASSWORD, then run `gradle bundleRelease`.
4. Result: `app/build/outputs/bundle/release/app-release.aab`

## Before review in Play Console
- **Privacy policy:** done. https://mrunitec.github.io/ridgeline-privacy/
- **Online rules (terms):** done. https://mrunitec.github.io/ridgeline-privacy/terms.html (riders agree in the game before going online)
- **Report, block, word filter, delete my records:** done, in the game under Online > Riders.
- **Data safety form:** data is optional and encrypted in transit; users can delete it. Collected: the rider name and a random ID (app functionality), other in-app messages (only kept if reported). Voice audio goes directly between riders and is not stored. Nothing is sold and there are no ads. The owner must confirm these answers.
- **Content rating:** players can interact by text and voice; the game has heists and police chases, no blood or weapons.
- **Target age:** 13 and over, to match the online rules.
- **Account:** personal accounts created after 13 November 2023 need a closed test with 12 testers for 14 days in a row.
