# Local Setup

## Prerequisites

- Windows, macOS, or Linux machine
- JDK 17
- Android SDK command-line tools
- Android SDK Platform 35
- Android SDK Build-Tools 35.0.0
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

`assembleDebug` also copies that same binary to a timestamped testing handoff file using the actual build datetime:

```text
app/build/outputs/apk/debug/Lagrange-debug-yyyymmddhhmm.apk
```

This is one build and one binary with two filenames. Use the timestamped filename reported by the build when installing for testing.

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
- `compileSdk` is set to `35`.
- The build currently suppresses the unsupported compile SDK warning in `gradle.properties`.
- Non-local BookOrbit servers are expected to use `https://`. Plain `http://` is reserved for local development targets such as `localhost` and emulator loopback addresses.