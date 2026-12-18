# ZIM Maker Lite · Android 6 preview

This is Android source, not a compiled APK. The native Java project targets Android 6.0 and newer (minimum API 23). No WebView, network permission, persistent service, Python or native CPU-specific binary. The minimum OS is a build setting. Actual device compatibility and memory use still need testing.

## Build on GitHub without installing an SDK on the PC

1. Extract the ZIP. Put the contents of the extracted project, including the hidden .github directory, at the root of a private GitHub repository you control. Keep the portrait private unless you intend to share it. The workflow runs on pushes to main or master, or manually.
2. In Actions, open **Build Android 6 Lite**. A successful run uploads the debug APK in **ZIM-Maker-Lite-Android-6**. The runner downloads Android SDK components and Gradle. No emulator is started.
3. Download the artifact ZIP and extract the APK. Use this debug build for testing. Hosted runners may generate new signing keys each time. Use a stable private signing key before distributing updates. Never commit a signing key.

## Local alternative without Android Studio

Use a JDK 17, Gradle 8.9, the Android SDK command-line tools, and ANDROID_HOME. Install Android platform 35 and build tools. Review any platform license prompts yourself.

    sdkmanager "platforms;android-35" "build-tools;34.0.0" "build-tools;35.0.0"
    gradle --no-daemon :app:assembleDebug

The APK appears in app/build/outputs/apk/debug/app-debug.apk. The platform used to compile can be newer than the phone. Apktool is unnecessary. No Gradle wrapper or SDK binaries are included.

## Using Lite

Choose local files with unique names and a known size. Include only trusted HTML. Enter a title and select the content language. Save to a new file ending in .zim. Keep the app visible during work. Cancel stops the operation and can leave an incomplete output to discard. Use Verify to check the saved checksum, then open it with Kiwix. Verification detects corruption and does not authenticate the source.

Lite stores original files uncompressed, creates a linked home page and title listing, and checks single-file ZIM checksums. Folder hierarchy, full-text indexing, downloads, transcoding, and network serving are outside this edition. Relative links between selected files work only at one directory level. The picker determines whether removable storage is available. A file must be smaller than 4 GiB minus 8 bytes. Use smaller collections for FAT32 outputs.

## RAM test

A desktop JVM with an 8 MiB Java heap built and verified 256 inputs including a 128 MiB file. A flipped byte failed verification. Python libzim independently read the home page, metadata, Unicode entry and large-file size and checked the archive. The payload buffer is 32 KiB with an 8 KiB output buffer. Entry metadata grows with file count, capped at 256. The portrait loads only in About at reduced resolution. This does not measure the complete Android process, Android OS or device RAM. A 512 MB phone is an experimental test target. No device minimum has been established.

Run the engine test from the repository root on a JDK, with at least 130 MiB of free disk space.

    mkdir test-out
    javac -source 8 -target 8 -encoding UTF-8 -d test-out app/src/main/java/id/zimkit/lite/Zim.java app/src/main/java/id/zimkit/lite/ZimChecksum.java tests/EngineTest.java
    java -Xmx8m -cp test-out EngineTest test-out/sample.zim

Only the Java engine has been compiled and run locally. The Android SDK was unavailable. The Activity, APK build, workflow and installation remain untested. The project uses GPLv3 or later for code. The original family portrait was provided for the About screen and is separate from the software license.
