# Local folder and WebDAV libraries

Lagrange can expose each selected local folder or WebDAV root as an independent library. In **Change Server**, choose **Folder libraries** to add a local folder or **WebDAV** to add a WebDAV root; the source editor also remains available from the library-source switcher. Choose a source name and one folder organization mode for every source. Local folders remain grouped under the folder-library profile, while each WebDAV root has its own profile and retains its own root, credentials, downloads, and reader state.

## Local folders

Choose a folder through Android's system folder picker. Lagrange requests a persistent read grant and stores the selected tree URI. Keep the folder available to Android; revoking its grant or moving/removing the underlying storage makes it unavailable until selected again.

## WebDAV

Enter the WebDAV collection/root URL exactly as the server exposes it. The app tests the URL before saving the source. Username/password are optional, but Basic authorization is accepted only for HTTPS roots; plain HTTP can be used only without credentials. File `GET` requests follow at most five redirects. Redirect destinations must be HTTP(S), and destinations outside the configured source root must use HTTPS. Authorization is recalculated for each hop and sent only to HTTPS URLs inside that source's origin and configured path; external HTTPS destinations receive no source authorization. Redirects may use signed query parameters, but query strings or user information in the configured root URL are rejected. Directory `PROPFIND` requests do not follow redirects. Credentials are stored separately from the source metadata and encrypted with Android Keystore-backed profile-session storage.

WebDAV directory browsing uses depth-one `PROPFIND` requests. Folder navigation and Back follow the same path-oriented Library model used by OPDS; the root lists configured sources, and nested folders retain a source-scoped path.

## Folder organization

Choose one mode per source:

- **Series are folders:** directories are navigation entries. Continue into the desired folder; supported book files in that folder appear as books.
- **Each book is a folder:** a folder containing supported book files appears as one book, and Book Detail offers the readable files in that folder. Folders with nested folders remain navigable, so a series folder can contain book folders.

The app uses only folder names and file metadata from the selected source. It does not infer a BookOrbit server path or query a BookOrbit server for series grouping.

## Reading and limits

Folder sources recognize EPUB/KEPUB, PDF, CBZ, CBR, CB7, and the supported audiobook extensions. Local files open from the selected tree. WebDAV EPUBs and audio use their source URLs and per-source authorization; other WebDAV reader paths may materialize a local cache copy before opening.

Folder libraries do not provide server-side reading-status, reading-progress, rating, annotation, author, or series-catalog synchronization, and do not expose the provider offline-cache update feature. WebDAV cache materializations are app-cache files and may be cleared by Android. Local folder access depends on the persisted system grant and the selected storage remaining available.

For BookOrbit, Komga, Kavita, Grimmory, Audiobookshelf, and generic OPDS behavior, see the relevant provider integration guides linked from [Provider documentation](./README.md).
