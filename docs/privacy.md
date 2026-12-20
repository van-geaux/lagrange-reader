# Privacy Notes

`Lagrange Reader` stores a limited amount of user and configured source data locally so the app can reconnect, reopen content, and recover progress. It supports native integrations for BookOrbit, Komga, Kavita, and Grimmory, plus generic OPDS 1 catalog feeds. Grimmory device behavior and successful live token refresh remain unverified. The selected source determines which requests, authentication data, catalog fields, and synchronization operations are available; the Android app applies the same local storage and offline-reader policies across supported sources.

## Local data currently stored

- configured source URL (server or OPDS feed) and provider selection
- selected library id
- provider authentication state, including WebView cookies or HTTP session data where the selected server requires it
- Grimmory access/refresh tokens, encrypted with an Android Keystore-backed AES-GCM key; the stable `/api/v1/users/me` identifier is converted to a derived local account scope, and the raw identifier is not stored by that scope record
- cached library and book browser snapshots for offline fallback
- downloaded book files
- authenticated reader-cache copies for EPUB, PDF, and CBZ open flows before full download
- active reader state used to reopen the last book after restart
- queued and last-synced reading/listening progress markers
- a one-bit acknowledgement of the Android text-to-speech privacy notice

## Storage location

- app-private files and cache directories
- encrypted app-private preferences for Grimmory token material, using Android Keystore-backed AES-GCM encryption
- Android `DataStore` preferences for small app settings
- `WorkManager` state for queued sync work

## Current behavior

- local data is scoped to the current Android app sandbox and is not shared with other apps
- HTTP URLs for configured server and catalog-feed sources are supported, but cleartext transport can expose credentials, session tokens, metadata, progress, and content to other parties on the network; HTTPS is strongly recommended
- the app sends functional requests to the configured source, including authentication, catalog metadata, cover and media requests, downloads, reading/listening progress, statuses, and other provider-supported synchronization; the exact endpoints and fields depend on the selected provider
- the app trusts both Android's system CA store and user-installed CAs for all HTTPS connections; this is app-wide because the configured source URL is chosen by the user at runtime, so it lets self-hosted servers using a private/internal CA work over HTTPS without extra configuration, but it also means the app will trust any CA the user (or someone with access to the device) has installed, which is a broader trust surface than the system-only default
- changing or clearing the configured source resets session state, but source-scoped cached browser and progress data may remain on disk
- sign-out clears account-owned progress, reading-session events, annotations, catalog/detail/browser/reader state, and queued account-owned progress; downloaded media is preserved on-device as device-shared Local books and remains available to any account on the same device
- downloaded files remain on disk until the user removes them from the browser UI
- queued progress may remain on disk until it is successfully synced or superseded
- EPUB text to speech uses the Android speech engine selected on the device; some installed voices require a network service and may send spoken book text to that engine's provider, so the app displays a one-time disclosure before first use
- PDF read aloud takes the text from the PDF on the device and hands it to the same speech engine, behind the same one-time disclosure; the acknowledgement is shared with EPUB

## Current gaps

- there is no in-app privacy policy screen yet
- there is no one-tap “wipe all local data” action yet
- retention periods for cached browser snapshots and queued progress are not yet configurable
