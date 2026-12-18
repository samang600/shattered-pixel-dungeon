# Publishing an update of the mod

The Android build of this mod updates itself from the GitHub releases of this repository.

1. Put the signing key at `android/mod-signing.jks`. It is not kept in the repository;
   it is stored in the owner's Google Drive as `shattered-pd-mod-signing.jks`.
   An update only installs over the existing app if it is signed with this same key.
2. Increase `modBuild` in the root `build.gradle` by one.
3. Build with `./gradlew :android:assembleDebug`
   (output: `android/build/outputs/apk/debug/android-debug.apk`).
4. Create a GitHub release tagged `mod-<modBuild>` and attach the .apk to it.
   The release title and description are shown to players in the update prompt.

The game checks `https://api.github.com/repos/samang600/shattered-pixel-dungeon/releases`
and offers the release with the highest `mod-<number>` tag above its own build number.
