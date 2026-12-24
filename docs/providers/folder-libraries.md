# Local folder and WebDAV libraries

A registered local-folder or WebDAV **root** is a reusable connection boundary, not itself a library. In **Change Server**, add a local root with Android's system folder picker or register a WebDAV root URL. Root registration does not create a library. In the library screen, use **Create library** and explicitly choose either **Use entire registered root** or **Choose a subfolder**. WebDAV creation is bound to the current WebDAV profile's root. Local creation is bound to the most recently registered local root, so no root chooser is needed even when multiple local roots exist. Name the library and choose its organization. One root can parent multiple libraries, each with its own path and organization. WebDAV roots retain separate server profiles and credentials; local roots remain local and share the local-library profile. Use **Remove library** from the selected library menu to remove only that library definition; the root, credentials, files, and download records remain.

## Local roots

Choose a root through Android's system folder picker. Lagrange requests a persistent read grant and stores the selected tree URI. Keep the root available to Android; revoking its grant or moving/removing the underlying storage makes it unavailable until selected again. Library paths are browsed relative to that registered root, and multiple libraries can share its grant.

## WebDAV roots

Enter the WebDAV collection/root URL exactly as the server exposes it. The app tests the URL before saving the root. Username/password are optional, but Basic authorization is accepted only for HTTPS roots; plain HTTP can be used only without credentials. File `GET` requests follow at most five redirects. Redirect destinations must be HTTP(S), and destinations outside the configured source root must use HTTPS. Authorization is recalculated for each hop and sent only to HTTPS URLs inside that root's origin and configured path; external HTTPS destinations receive no root authorization. Redirects may use signed query parameters, but query strings or user information in the configured root URL are rejected. Directory `PROPFIND` requests do not follow redirects. Credentials are stored separately from root metadata and encrypted with Android Keystore-backed profile-session storage.

WebDAV directory browsing uses depth-one `PROPFIND` requests. Library setup browses folders below the registered root. Catalog navigation and Back use a library-scoped relative path, so a library cannot browse above its configured folder or expose another root's credentials.

## Library organization

Choose one organization for each library, independently of other libraries using the same root:

- **File as book:** folders are series/navigation entries; each supported file is a separate book. For example, files directly inside a series folder become individual books.
- **Folder as book:** each folder containing supported book files appears as one book; Book Detail offers the readable files in that folder. Nested series folders remain navigable, and a book folder may contain multiple formats/files.

The app uses folder names and file metadata from the selected root. It does not infer a BookOrbit server path or query a BookOrbit server for series grouping.

Existing root-only configurations are migrated once to a library definition that uses the previous root itself, with Folder as book behavior. This preserves existing library, download, and reader identities. Newly registered roots are not automatically added as libraries. Removing a library definition keeps its registered root and credentials and does not delete downloaded files or records. Removing a WebDAV root removes its child library definitions and credentials, but does not delete downloaded files.

## Reading and limits

Folder sources recognize EPUB/KEPUB, PDF, CBZ, CBR, CB7, and the supported audiobook extensions. Local files open from the selected tree; embedded cover extraction uses the local file access cache, and sibling cover images remain eligible. WebDAV EPUBs and audio use their source URLs and per-root authorization; other WebDAV reader paths may materialize a local cache copy before opening.

Folder libraries do not provide server-side reading-status, reading-progress, rating, annotation, author, or series-catalog synchronization, and do not expose the provider offline-cache update feature. WebDAV cache materializations are app-cache files and may be cleared by Android. Local folder access depends on the persisted system grant and the selected storage remaining available.

For BookOrbit, Komga, Kavita, Grimmory, Audiobookshelf, and generic OPDS behavior, see the relevant provider integration guides linked from [Provider documentation](./README.md).
