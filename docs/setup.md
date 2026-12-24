# Local Setup

## Prerequisites

- Windows, macOS, or Linux machine
- JDK 17
- Android SDK command-line tools
- Android SDK Platform 35
- Android SDK Build-Tools 35.0.0
- Android NDK `27.0.12077973` and CMake `3.22.1`, for the small native library that reads PDF text for read aloud. The Android Gradle Plugin installs both on first build when the SDK licences are accepted; otherwise install them with the SDK manager (`ndk;27.0.12077973`, `cmake;3.22.1`).
- Git

## Current local build command

From the project root:

```text
# macOS/Linux
./gradlew assembleDebug

# Windows PowerShell
.\gradlew.bat assembleDebug
```

The standard Gradle debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

`assembleDebug` remains unminified for IDE development. For device testing, build the R8-enabled `perfR8` variant:

```text
# macOS/Linux
./gradlew assemblePerfR8

# Windows PowerShell
.\gradlew.bat assemblePerfR8
```

The Gradle task runs R8 and copies the minified `app-perfR8.apk` to a timestamped device-test handoff file:

```text
app/build/outputs/apk/debug/Lagrange-debug-yyyymmddhhmm.apk
```

Use the timestamped filename reported by `assemblePerfR8` when installing for device testing. The `perfR8` variant is debug-signed but non-debuggable; use the unminified `app-debug.apk` for IDE breakpoints.

## Local SDK configuration

This repo ignores `local.properties`, so each machine should set its own SDK path there.

Example:

```properties
sdk.dir=C\:\\Users\\<user>\\AppData\\Local\\Android\\Sdk
```

## First run flow

1. Launch the app and choose the source type.
2. Enter the server URL or, for OPDS, the exact catalog feed URL. Prefer HTTPS, especially outside your home network.
3. Complete the selected source's sign-in flow if authentication is required.
4. Browse the available libraries or OPDS catalog and open a book.

## Known environment notes

- The current project compiles with Android Gradle Plugin `8.5.2`.
- `compileSdk` is set to `37`.
- The build currently suppresses the unsupported compile SDK warning in `gradle.properties`.
- Non-local BookOrbit servers are expected to use `https://`. Plain `http://` is reserved for local development targets such as `localhost` and emulator loopback addresses.