# Provider documentation

Provider-specific contracts and implementation notes live under this directory. Shared architecture, reader/player behavior, and provider-neutral module contracts remain at the `docs/` root.

## BookOrbit

- [API contract](./bookorbit/api.md) — endpoints, payloads, authentication, progress, downloads, and synchronization contracts.
- [Modules](./bookorbit/modules.md) — BookOrbit composition root and compatibility seam.
- [OIDC / SSO authentication](./bookorbit/oidc-authentication.md) — BookOrbit WebView flow, native redirect gap, and AppAuth status.

## Komga

- [Integration](./komga/integration.md) — verified authentication, library, catalog, download, and reader boundaries.
- [Modules](./komga/modules.md) — Komga provider modules, endpoints, and unsupported capabilities.

## Kavita

- [Integration](./kavita/integration.md) — Auth Key/JWT authentication, hierarchy projection, reader, progress, and download boundaries.
- [Modules](./kavita/modules.md) — Kavita provider modules, endpoints, capability state, and unsupported operations.

## OPDS

- [Generic OPDS 1 integration](./opds/integration.md) — HTTP Basic authentication, Atom navigation, acquisitions, pagination, and legacy CWA compatibility boundaries.

## Local folders and WebDAV

- [Folder libraries](./folder-libraries.md) — multiple independent local/WebDAV sources, per-source folder organization, Library navigation, credential scope, and unsupported sync features.

## Grimmory

- [Integration](./grimmory/integration.md) — native `/api/v1` authentication, account identity, catalog/content/download routes, capability limits, and current verification state.

## Audiobookshelf

- [Integration](./audiobookshelf/integration.md) — username/password and optional OIDC/SSO authentication, library/catalog, media/progress routes, capability limits, and verification state.

Cross-provider manual validation remains in [`../provider-checklists/`](../provider-checklists/), including the provider function matrix and copyable checklist template.
