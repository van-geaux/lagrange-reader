# Issue #379 playback diagnostics

This issue build retains behavior-neutral diagnostics and fixes the Media3 foreground-service lifecycle gaps found during investigation. It is not yet confirmation that the affected phone's pause is resolved.

## Gate and output

Diagnostics are enabled only when `BuildConfig.BUILD_TYPE` is `debug` or `perfR8`; `perfControl` and `release` do not schedule the heartbeat, collect player snapshots, resolve a diagnostic output directory, or emit diagnostic output. Android log lines use tag `Issue379Audio` and are JSON Lines. The durable copy is written under the app external-files directory:

`<app external files>/issue379-diagnostics/diagnostics-0.jsonl`

Rotation retains at most four files, each capped at 2 MiB (approximately 8 MiB total). Values are sanitized to printable identifier-safe text, and title, artist, album, book/file/media IDs, URLs/URIs, headers, credentials/tokens, content, exception messages, and personal content are omitted or redacted. Error class and numeric error code are retained.

## Heartbeat schema

Every 15 seconds while an active service session exists, the service emits `event=heartbeat` with these stable fields:

- `wallMs`, `monoMs`, `sessionGeneration`
- `engineKind`
- `positionMs`, `bufferedPositionMs`
- `playbackState`, `playWhenReady`, `playWhenReadyReason`, `isPlaying`
- `suppressionReason`
- `speed`, `isSessionAdded`, `sessionCount`
- `playerErrorClass`, `playerErrorCode` (nullable)
- `outputDeviceType` (Media3 local/remote playback type)
- `isPlaybackOngoing`, `foreground` (the Media3 service `isPlaybackOngoing` value)

Other events cover service/activity create, pause/resume/destroy/task removal, session open/close, notification entry/publish, binder connect/disconnect callbacks, player state/playWhenReady/error transitions, explicit controller pause, and sleep timer expiry. The heartbeat is owned by `ReadiumAudioPlaybackService.libraryScope`; it does not acquire a wake lock, register audio focus, change routing, or alter playback policy.

## Emulator ABI opt-in

The existing default ABI remains `arm64-v8a`. For the approved x86_64 emulator handoff only, pass:

`-Pissue379EmulatorAbi=x86_64`

This opt-in applies to debug/perfControl (and inherited perfR8) packaging only.

## Runtime extraction

Filter logcat with:

`adb logcat -v threadtime -s Issue379Audio:I '*:S'`

For the durable file, pull the app's external-files diagnostic directory after reproduction. Parse one JSON object per line and correlate `sessionGeneration` and `monoMs`; `positionMs` progression across heartbeat lines is the playback-advancement signal. Verify Media3's `foreground` signal against Android's actual service record and notification flags.

## Lifecycle fix and regression evidence

The audiobook library session is explicitly registered with the service. App-initiated notification refreshes use `triggerNotificationUpdate()` instead of calling the notification callback directly. The Android Auto player wrapper explicitly forwards Java default listener callbacks; Kotlin `by listener` had emitted only the custom timeline and aggregate-event overrides, dropping individual playback changes needed by Media3.

The new `AudiobookForegroundLifecycleInstrumentedTest` executed four cases successfully on an x86_64 Android API 35 emulator with a real authorized M4B: registration without an external controller, individual callback delivery, actual playback entering foreground, and close/reopen plus failed local preparation followed by successful replacement. Browser startup is isolated from persisted-reader restoration, player operations run on the main thread, and asynchronous foreground transitions are awaited. A failed candidate may retain the old valid session, and Media3 may retain foreground status briefly after close; neither is incorrectly treated as a failure.

The separate existing `AudiobookMediaNotificationInstrumentedTest` run passed four of five cases; `externalCommandsReplaceChapterSkipWithTimedSeeking` still fails its previous-command assertion. That test and command policy were not changed here, and the full notification class is not claimed to pass. On 2026-12-27, the maintainer reported the previous fix "seems to work"; device/build identifiers were not supplied. The previous API 35 background streaming run at 1.20x completed three hourly checks with all 722 heartbeats playing and foreground-protected. These observations belong to the earlier snapshot, not the rebased, production-signed prerelease. Broader affected-device confirmation and WhatsApp/call regression testing remain pending.
