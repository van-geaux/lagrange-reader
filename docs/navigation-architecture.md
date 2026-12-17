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

`MODAL` controls semantic classification only. For the user, a modal destination is the
same kind of screen as any other page: it uses the same header, Back behavior, and
visual transition. The previous page is not kept continuously composed behind it;
entry-scoped saved state restores that page when Back returns to it. `MODAL` does not
imply dialog chrome, a close icon, scale-out closing, or a different animation.

The Collections catalog is a `PAGE`. A specific collection opened from that catalog is
a `MODAL`.

## Navigation history

- Primary navigation always starts a fresh root `NavEntry` with a new ID. Returning to
  Home, Libraries, Search, or Me does not restore a previous nested path, scroll
  position, or transient root state. Selecting the already-active root is a no-op;
  selecting it while nested returns to a fresh root.
- Navigation pushes a new `NavEntry`; repeated destinations are never deduplicated.
  `Book A -> Author -> Book A -> Author` creates four independent entries and Back
  unwinds them in exact reverse order.
- Back pops the current entry. At a primary root, Back is not intercepted and falls
  through to normal Android task behavior.
- Same-work file/version switches and series previous/next navigation are explicit
  content-replacement actions: `replaceTop` swaps the current book entry while keeping
  its origin underneath. Their visual motion uses the same normal forward/reverse
  subpage contract as every other navigation, not a Modal-specific animation.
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

The remaining items come from the modal suffix at the top of the active stack.

For each new modal, the builder first checks whether the previous modal can parent it.
If not, it walks backward through the existing legal chain to the nearest ancestor that
can parent the new kind without repeating a modal kind. This keeps an earlier valid
ancestor (for example, `Author`) while dropping an intervening modal (`Book`) when
`Book -> Series` is not a valid semantic edge. The resulting chain is rendered as:

1. the first modal normally emits its semantic tag and its content label;
2. the first tag is omitted when the current page already carries the same semantic
   attribute, so `Me -> Series catalog -> Series` becomes `Me > Series > series name`
   instead of `Me > Series > Series > series name`;
3. each subsequent legally nested modal emits only its content label;
4. if no earlier ancestor can legally parent the new modal, or the extension would
   repeat a `ModalKind`, a new chain starts at the current modal.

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

Home -> Author "J. K. Rowling" -> Book "Harry Potter" -> Series "Harry Potter"
Home > Author > J. K. Rowling > Harry Potter Series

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
- one browser transition driver keyed by `NavEntryId`; at rest only the active entry is
  composed, and during a transition one progress value drives the outgoing and incoming
  layers. The transition choice depends only on whether this is a primary-navigation
  movement, forward subpage movement, return movement, or the series previous-book
  reverse movement;
- return transitions explicitly place the exiting layer above the entering parent
  (`zIndex = 1f`) and animate it through the full viewport while the parent moves from
  the left quarter position underneath;
- the original primary/subpage motion tokens and paired transitions, with no separate
  Modal animation, no depth-based branching, and no permanently composed page beneath
  a modal;
- page-like presentation for every entity destination, with no dialog-style close
  affordance;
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
