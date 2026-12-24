package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.ServerProfile

internal data class LibraryDefinitionRootBinding(
    val roots: List<LibrarySource>
)

/** Resolves library creation to its registered source root without asking for a second root choice. */
internal fun libraryDefinitionRootBinding(
    activeProfile: ServerProfile?,
    registeredRoots: List<LibrarySource>
): LibraryDefinitionRootBinding {
    if (activeProfile == null) return LibraryDefinitionRootBinding(emptyList())

    if (activeProfile.providerId == PROVIDER_WEBDAV) {
        val root = registeredRoots.singleOrNull {
            it.id == activeProfile.librarySourceId && it.kind == LibrarySourceKind.WEBDAV
        }
        return LibraryDefinitionRootBinding(listOfNotNull(root))
    }

    if (activeProfile.providerId != PROVIDER_LIBRARY_SOURCE) {
        return LibraryDefinitionRootBinding(emptyList())
    }

    // Source registration order is persisted by LibrarySourceStore. The last local root
    // registered is the active Local source root for new libraries.
    val activeLocalRoot = registeredRoots.lastOrNull { it.kind == LibrarySourceKind.LOCAL_FOLDER }
    return LibraryDefinitionRootBinding(listOfNotNull(activeLocalRoot))
}
