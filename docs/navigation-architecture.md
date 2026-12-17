# Navigation architecture

This document records the navigation model being introduced in stages. Stage 1 defines
the pure Kotlin model, destination metadata, modal relations, and breadcrumb policy.
Stage 2 connects the existing browser UI to that model while preserving the page-like
modal presentation.

## Core concepts

### Destination

A destination describes **which object** is shown and never stores the entry path,
titles, breadcrumbs, or return destination. Examples are `BookDetailDestination`,
`SeriesDetailDestination`, and `OptionsDestination`.

### Navigation entry

A `NavEntry` is one real visit in a primary destination's stack. It has a globally
unique `NavEntryId` plus an `AppDestination`. The same destination can therefore be
pushed more than once with independent state.

### Presentation kind

| Kind | Meaning |
|---|---|
| `PRIMARY` | Home, Libraries, Search, and Me. Each has an independent saved stack. |
| `PAGE` | A stable workflow or list page, such as Downloads, Collections, Options, or a Home section. |
| `MODAL` | An object-driven view such as Book Detail, Series Detail, Author Detail, or a specific Collection. |
| `FLOW` | A separate long-lived flow such as a reader or sign-in task. Readers remain outside the main browser stack. |

`MODAL` controls composition and lifecycle semantics only: the modal is presented over
the current page, and the page underneath stays composed while pointer input and
accessibility semantics are blocked at the modal boundary. It does not imply dialog
chrome, a close icon, scale-out closing, or a different visual appearance. In this app a
modal is perceived and navigated as an ordinary page.

The Collections catalog is a `PAGE`. A specific collection opened from that catalog is
a `MODAL`.

## Navigation history

- Each primary destination owns a separate `NavigationState` stack. Switching primary
  destinations preserves every stack, including both pages and modals. Reselecting the
  already-active primary returns that tab to its root.
- Navigation pushes a new `NavEntry`; repeated destinations are never deduplicated.
  `Book A -> Author -> Book A -> Author` creates four independent entries and Back
  unwinds them in exact reverse order.
- Back pops the current entry. At a primary root, Back is not intercepted and falls
  through to normal Android task behavior.
- Same-work file/version switches and series previous/next navigation are explicit
  content-replacement actions: `replaceTop` swaps the current book entry while keeping
  its origin underneath. Their same-page content-swap animation is a later work item.
- The rail on tablet layouts stays outside the content surface and remains visible
  while a modal is open.
- Changing the active server/profile/session removes every modal entry, including a
  modal followed by a page, while retaining primary/page entries in order. A stale
  account-scoped modal therefore cannot become reachable again through Back.

## Destination sitemap

`MainDestinationCatalog` is the single registry for app destinations. Each spec declares:

- a stable key;
- a `PresentationKind`;
- a title-key resolver;
- for modals, a `ModalKind` and a localized breadcrumb tag key.

Consumers read this metadata rather than checking individual page names in each UI
surface. Unknown destinations resolve to a safe page-like spec and can report a missing
registration for debug logging; they do not crash.

Validation checks that:

- every primary destination has kind `PRIMARY`;
- every modal has semantic metadata;
- every `ModalKind` has a destination;
- destination keys and types are unique;
- modal relation edges are registered and acyclic.

## Modal nesting and breadcrumbs

Breadcrumbs combine the current real page path with the current modal chain. They answer:

> At which primary page context are we viewing this modal, and which legal modal chain
> led to it?

Real primary/page entries up to the current page contribute their page titles. Modal
detours that occurred before a later page are not treated as page parents. A primary
root by itself has no breadcrumb; nested pages such as `Me -> Options -> General` keep
their normal page path.

The remaining items come from the consecutive modal suffix at the top of the active
stack.

Every pair in that suffix is checked against `ModalRelationTable`. The longest valid
suffix is rendered:

1. the first modal normally emits its semantic tag and its content label;
2. the first tag is omitted when the current page already carries the same semantic
   attribute, so `Me -> Series catalog -> Series` becomes `Me > Series > series name`
   instead of `Me > Series > Series > series name`;
3. each subsequent legally nested modal emits only its content label;
4. an invalid edge, or a repeated `ModalKind`, starts a new chain at the current modal.

The initial relation table is:

```text
AuthorDetail     -> SeriesDetail, BookDetail
SeriesDetail     -> BookDetail
CollectionDetail -> SeriesDetail, BookDetail
```

These edges govern breadcrumbs only. They do not limit navigation. For example, Book
Detail may still open a Series, but that reverse edge is not a legal breadcrumb
nesting, so the Series starts a new semantic chain instead of treating the book as its
parent.

Book details always use the book title as their content label. Series names and series
indexes are not substituted for book titles.

Examples:

```text
Home -> Book "Harry Potter"
Home > Book details > Harry Potter

Home -> Author "J. K. Rowling" -> Series "Harry Potter" -> Book "Philosopher's Stone"
Home > Author > J. K. Rowling > Harry Potter > Philosopher's Stone

Home -> Book "Harry Potter" -> Series "Harry Potter"
Home > Series > Harry Potter

Me -> Series catalog -> Series "Harry Potter"
Me > Series > Harry Potter
```

The `Home -> Book -> Series` example still keeps all three visits in history. Back
restores the Book entry and its own breadcrumb.

The remote feed path inside a Libraries page remains page state owned by
`AppCoordinator`. It is still displayed in the breadcrumb and handled by the same Back
entry point, but it does not create a second navigation model alongside
`NavigationState`.

## Current implementation

Stage 1 added:

- destination and presentation types;
- `NavEntry` / per-primary `NavigationState` operations;
- the destination sitemap and validation;
- the modal relation table;
- the pure breadcrumb path builder;
- unit tests for all of the above.

Stage 2 adds:

- entry-scoped page state, cached seed data, and guarded content-label updates;
- a persistent page host with a modal overlay host; the underlying page remains
  composed while a modal is open;
- page-like modal transitions with no dialog-style close affordance;
- `NavigationState` persistence and entry-state cleanup;
- migration of all main browser pages off `BrowserDestination`, legacy return flags,
  and duplicate back handlers.
- a single navigation installation path that reconciles removed history entries,
  cached seeds, breadcrumb labels, and per-entry saveable state for Back, primary
  reselection, capability changes, and account-scope changes.

The [#517](https://github.com/van-geaux/lagrange-reader/issues/517) breadcrumb regression
is covered by `seriesDetailBreadcrumbUsesCatalogParentAndBothBackPathsReturnToSeriesList`,
including the expected `Me > Series > series name` path and both return paths. The
series content-swap animation remains separate follow-up work and is intentionally not
part of this navigation architecture change.
