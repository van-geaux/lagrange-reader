# Documentation

This folder contains focused public engineering documentation for Lagrange Reader. Active documents describe current behavior, contracts, procedures, and decisions; local operator handovers and historical implementation logs are intentionally excluded from the public documentation set.

## Current documents

- [Architecture](./architecture.md) — current components, data flow, storage, synchronization, and guardrails.
- [Provider Module Separation](./modules.md) — provider-neutral feature contracts, composition rules, and migration boundaries.
- [Provider documentation](./providers/README.md) — provider-specific API, module, authentication, integration, and capability notes.
- [EPUB Text-to-Speech Module](./epub-tts-module.md) — TTS boundaries, lifecycle isolation, persistence, and implementation pieces.
- [Reader Appearance](./reader-appearance.md) — independent reader chrome/background themes, custom RGB colors, text-color resolution, storage migration, and UI behavior.
- [Local Setup](./setup.md) — machine prerequisites and local build setup.
- [Privacy Notes](./privacy.md) — local storage, network behavior, and current privacy gaps.
- [Release Policy](./release.md) — versioning, signing, naming, and publishing rules.
- Provider-specific API and integration contracts are indexed in [Provider documentation](./providers/README.md).
- [Testing](./testing.md) — current automated gate and manual validation procedures.
- [Provider Module/Function Matrix](./provider-checklists/module-function-matrix.md) — compare supported, unsupported, partial, and unverified functions across target servers.
- [Grimmory provider checklist](./provider-checklists/grimmory.md) — native API capabilities, current automated evidence, and remaining device checks.
- [Audiobookshelf provider checklist](./provider-checklists/audiobookshelf.md) — native API capabilities, automated evidence, and remaining live-server/device checks.
- [Generic OPDS provider checklist](./provider-checklists/opds.md) — recorded directory-navigation confirmation and remaining live-feed/device checks.
- [Provider Manual Validation Checklist](./provider-checklists/provider-checklist-template.md) — copyable maintainer/user checklist for validating each target server/provider.
- [UI/UX Workstream](./ui-ux.md) — current interaction contracts, design rules, and unresolved UX decisions.
- [Roadmap](./roadmap.md) — current priorities and deferred work.
- [Translation Guide](../TRANSLATIONS.md) — Crowdin workflow and translator contribution rules.
- [Achievement Text Localization](./achievement-localization.md) — server-owned achievement copy, `Accept-Language`, and the current BookOrbit limitation.
- BookOrbit OIDC / SSO authentication is documented in [Provider documentation](./providers/bookorbit/oidc-authentication.md).
- [Security Policy](../SECURITY.md) — responsible-disclosure guidance for security reports.

## Local operator documents

The session handover and historical operator archives (`docs/checklist-archive.md`, `docs/roadmap-archive.md`, and `docs/testing-archive.md`) are intentionally kept local and ignored by Git. They preserve historical evidence for maintainers but are not part of the public documentation set. The superseded native-app expansion plan remains public as historical product context.

## Current status

For current user-facing capabilities, supported sources, and setup, see the [top-level README](../README.md). Active implementation and validation status is tracked in [`CHECKLIST.md`](../CHECKLIST.md) and the [roadmap](roadmap.md).
