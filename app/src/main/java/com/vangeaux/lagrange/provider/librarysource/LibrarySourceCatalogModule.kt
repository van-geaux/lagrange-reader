package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.BookBrowseFilter
import com.vangeaux.lagrange.BookDetailInfo
import com.vangeaux.lagrange.BookFileOption
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.CatalogNavigationEntry
import com.vangeaux.lagrange.HomeSection
import com.vangeaux.lagrange.LibraryBooksPage
import com.vangeaux.lagrange.LibrarySummary
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.normalizedAvailableFormats
import com.vangeaux.lagrange.core.BookCatalogModule
import com.vangeaux.lagrange.core.BookDetailModule
import com.vangeaux.lagrange.core.LibraryModule

internal const val LIBRARY_SOURCES_ROOT_TARGET = "file-library-sources-root"

internal data class LibraryStorageEntry(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val locator: String,
    val sizeBytes: Long? = null,
    val modifiedAtMillis: Long? = null,
    val contentType: String? = null
)

internal fun interface LibrarySourceDirectoryAccess {
    suspend fun list(source: LibrarySource, relativePath: String): List<LibraryStorageEntry>
}

internal data class EmbeddedLibraryMetadata(
    val seriesName: String? = null,
    val seriesIndex: Double? = null
)

internal class LibrarySourceCatalogModule(
    private val sources: () -> List<LibrarySource>,
    private val storage: LibrarySourceDirectoryAccess,
    private val projectDownloadedState: suspend (List<BookSummary>) -> List<BookSummary> = { it },
    private val embeddedMetadata: suspend (LibrarySource, LibraryStorageEntry) -> EmbeddedLibraryMetadata? = { _, _ -> null },
    private val rootTitle: () -> String
) : LibraryModule, BookCatalogModule, BookDetailModule {
    private val embeddedMetadataCache = mutableMapOf<String, EmbeddedLibraryMetadata?>()
    private val coverImageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    private val coverImageExtensionOrder = listOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    private val genericCoverNames = setOf("cover", "folder", "front")

    override val catalogRootTargetId: String = LIBRARY_SOURCES_ROOT_TARGET

    override suspend fun loadLibraries(): List<LibrarySummary> =
        sources().map { LibrarySummary(it.id, it.name) }

    override suspend fun loadBooks(libraryId: String): List<BookSummary> =
        loadBooksPage(libraryId, 0).items

    override suspend fun loadBooksPage(
        libraryId: String,
        page: Int,
        filter: BookBrowseFilter
    ): LibraryBooksPage {
        require(page >= 0) { "Library source page must not be negative." }
        if (page > 0) return LibraryBooksPage(page = page, isComplete = true)
        val allSources = sources()
        if (libraryId == LIBRARY_SOURCES_ROOT_TARGET) {
            return LibraryBooksPage(
                page = 0,
                isComplete = true,
                title = rootTitle(),
                navigationEntries = allSources.map { CatalogNavigationEntry(it.id, it.name, it.id) }
            )
        }
        val (source, path) = resolveTarget(allSources, libraryId)
        val entries = storage.list(source, path)
        val libraryDepth = pathWithinLibrary(source, path).split('/').count { it.isNotBlank() }
        val atLibraryRoot = libraryDepth == 0
        val atSeriesFolder = libraryDepth == 1
        val books = mutableListOf<BookSummary>()
        val navigation = mutableListOf<CatalogNavigationEntry>()

        if (atLibraryRoot) {
            if (source.organization == LibraryOrganization.FILE_AS_BOOK) {
                entries.filter(LibraryStorageEntry::isDirectory).forEach { navigation += it.toNavigation(source) }
            } else {
                entries.filter(LibraryStorageEntry::isDirectory)
                    .sortedWith(fileNameComparator())
                    .forEach { seriesFolder ->
                        val seriesEntries = storage.list(source, seriesFolder.relativePath)
                        books += booksInSeriesFolder(source, seriesFolder.relativePath, seriesFolder.name, seriesEntries)
                    }
            }
            val standaloneFiles = entries.filter(::isSupportedBookFile).sortedWith(fileNameComparator())
            standaloneFiles.forEach { entry ->
                val standaloneName = entry.name.substringBeforeLast('.', entry.name).ifBlank { entry.name }
                entry.toBook(source, entries, standaloneName, 1.0)
                    ?.let { applyEmbeddedMetadata(source, entry, it) }
                    ?.let(books::add)
            }
        } else if (atSeriesFolder) {
            val seriesName = path.substringAfterLast('/').takeIf(String::isNotBlank)
            if (seriesName != null) {
                books += booksInSeriesFolder(source, path, seriesName, entries)
            }
        } else {
            entries.filter(LibraryStorageEntry::isDirectory).forEach { navigation += it.toNavigation(source) }
            val directFiles = entries.filter(::isSupportedBookFile).sortedWith(fileNameComparator())
            directFiles.forEach { entry ->
                entry.toBook(source, entries, path.substringAfterLast('/'), null)
                    ?.let { applyEmbeddedMetadata(source, entry, it) }
                    ?.let(books::add)
            }
        }

        val projectedBooks = projectDownloadedState(books)
        return LibraryBooksPage(
            items = projectedBooks,
            total = projectedBooks.size,
            page = 0,
            size = projectedBooks.size,
            isComplete = true,
            title = path.substringAfterLast('/').ifBlank { source.name },
            navigationEntries = navigation
        )
    }

    private fun isSupportedBookFile(entry: LibraryStorageEntry): Boolean =
        !entry.isDirectory && mediaKindFor(entry.name.substringAfterLast('.', "").lowercase()) != null

    private fun fileNameComparator(): Comparator<LibraryStorageEntry> =
        compareBy<LibraryStorageEntry> { it.name.lowercase() }.thenBy { it.name }

    private suspend fun booksInSeriesFolder(
        source: LibrarySource,
        seriesFolderPath: String,
        seriesName: String,
        entries: List<LibraryStorageEntry>
    ): List<BookSummary> {
        val candidates = entries.filter { entry ->
            isSupportedBookFile(entry) ||
                (source.organization == LibraryOrganization.FOLDER_AS_BOOK && entry.isDirectory &&
                    storage.list(source, entry.relativePath).any(::isSupportedBookFile))
        }.sortedWith(fileNameComparator())
        val books = mutableListOf<BookSummary>()
        candidates.forEachIndexed { index, entry ->
            val seriesIndex = (index + 1).toDouble()
            if (entry.isDirectory) {
                val children = storage.list(source, entry.relativePath)
                createBookFolder(source, entry, children, seriesFolderPath, seriesIndex)?.let(books::add)
            } else {
                entry.toBook(source, entries, seriesName, seriesIndex)
                    ?.let { applyEmbeddedMetadata(source, entry, it) }
                    ?.let(books::add)
            }
        }
        return books
    }

    private fun bookFormatComparator(): Comparator<LibraryStorageEntry> =
        compareBy<LibraryStorageEntry> { formatRank(it.name.substringAfterLast('.', "").lowercase()) }
            .thenBy { it.name.lowercase() }
            .thenBy { it.name }

    private fun formatRank(extension: String): Int = when (mediaKindFor(extension)) {
        MediaKind.EPUB -> 0
        MediaKind.AUDIO -> 1
        MediaKind.COMIC -> 2
        MediaKind.PDF -> 3
        else -> 4
    }

    private suspend fun createBookFolder(
        source: LibrarySource,
        folder: LibraryStorageEntry,
        childEntries: List<LibraryStorageEntry>,
        seriesFolder: String,
        fallbackIndex: Double
    ): BookSummary? {
        val fileEntries = childEntries.filter(::isSupportedBookFile).sortedWith(bookFormatComparator())
        if (fileEntries.isEmpty()) return null
        val rawFiles = fileEntries.mapNotNull { it.toBook(source, childEntries, null, null) }
        if (rawFiles.isEmpty()) return null
        val projectedFiles = projectDownloadedState(rawFiles)
        val best = projectedFiles.firstOrNull() ?: return null
        val seriesName = seriesFolder.substringAfterLast('/').takeIf(String::isNotBlank)
        val seriesPath = listOf(source.relativePath, seriesFolder.removePrefix(source.relativePath).trim('/'))
            .filter(String::isNotBlank).joinToString("/")
        val base = best.copy(
            id = bookFolderId(source, folder.relativePath),
            title = folder.name,
            filename = folder.name,
            seriesId = seriesName?.let { "${source.id}:series:$seriesPath" },
            seriesName = seriesName,
            seriesIndex = fallbackIndex,
            availableFormats = projectedFiles.flatMap { file ->
                normalizedAvailableFormats(listOf(file.format to file.mediaKind))
            }.distinct(),
            downloadedFormats = projectedFiles.flatMap(BookSummary::downloadedFormats).distinct(),
            offlineSizeBytes = projectedFiles.mapNotNull(BookSummary::offlineSizeBytes)
                .sumOf(Long::toLong)
                .takeIf { it > 0L }
        )
        return applyEmbeddedMetadata(source, fileEntries.first(), base)
    }

    private suspend fun applyEmbeddedMetadata(
        source: LibrarySource,
        entry: LibraryStorageEntry,
        book: BookSummary
    ): BookSummary {
        if (source.kind != LibrarySourceKind.LOCAL_FOLDER) return book
        val key = "${source.id}\\u0000${entry.locator}\\u0000${entry.sizeBytes ?: 0L}\\u0000${entry.modifiedAtMillis ?: 0L}"
        val metadata = if (embeddedMetadataCache.containsKey(key)) {
            embeddedMetadataCache[key]
        } else {
            embeddedMetadata(source, entry).also { embeddedMetadataCache[key] = it }
        } ?: return book
        return book.copy(
            seriesId = metadata.seriesName?.takeIf(String::isNotBlank)?.let { seriesName ->
                "${source.id}:series:metadata:${seriesName.trim().lowercase(java.util.Locale.ROOT)}"
            } ?: book.seriesId,
            seriesName = metadata.seriesName?.takeIf(String::isNotBlank) ?: book.seriesName,
            seriesIndex = metadata.seriesIndex?.takeIf { it.isFinite() && it > 0.0 } ?: book.seriesIndex
        )
    }

    override suspend fun loadRecentBooksPage(libraryId: String, section: HomeSection, page: Int) =
        LibraryBooksPage(page = page, isComplete = true)

    override suspend fun loadCachedLibraryCatalog(libraryId: String): LibraryBooksPage? = null

    override suspend fun refreshLibraryCatalog(libraryId: String, firstPage: LibraryBooksPage?) =
        loadBooksPage(libraryId, 0)

    override suspend fun searchBooks(query: String): List<BookSummary> =
        throw UnsupportedOperationException("Search is not available for local libraries.")

    override suspend fun isSearchAvailable(): Boolean = false

    override suspend fun loadBookDetail(book: BookSummary): BookDetailInfo? {
        val source = sources().firstOrNull { book.libraryId == it.id } ?: return null
        val folderPath = bookFolderPath(source, book.id)
        val entries = folderPath?.let { storage.list(source, it) }
            ?: findEntries(source, book)
        val bookEntries = if (source.organization == LibraryOrganization.FILE_AS_BOOK) {
            entries.filter { entry ->
                !entry.isDirectory && "${source.id}:file:${entry.relativePath}" == book.fileId
            }
        } else {
            entries
        }
        val rawFiles = bookEntries.sortedWith(bookFormatComparator()).mapNotNull { entry ->
            if (entry.isDirectory) null else entry.toBook(
                source = source,
                siblings = entries,
                fallbackSeriesName = book.seriesName,
                fallbackSeriesIndex = book.seriesIndex
            )?.let { fileBook ->
                BookFileOption(
                    book = fileBook.copy(
                        id = book.id,
                        title = book.title,
                        seriesId = book.seriesId,
                        seriesName = book.seriesName
                    ),
                    filename = entry.name,
                    sizeBytes = entry.sizeBytes,
                    updatedAtMillis = entry.modifiedAtMillis
                )
            }
        }
        val projectedBooks = projectDownloadedState(rawFiles.map(BookFileOption::book))
        val files = rawFiles.mapIndexed { index, option ->
            projectedBooks.getOrNull(index)?.let { option.copy(book = it) } ?: option
        }
        val selected = files.firstOrNull { it.fileId == book.fileId }?.book
            ?: projectDownloadedState(listOf(book)).firstOrNull()
            ?: book
        return BookDetailInfo(
            book = selected,
            fileCount = files.size,
            availableFiles = files,
            totalSizeBytes = files.takeIf { all -> all.all { it.sizeBytes != null } }
                ?.sumOf { it.sizeBytes ?: 0L }
        )
    }

    override suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo? = null

    override suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo =
        throw UnsupportedOperationException("Ratings are not available for local libraries.")

    private suspend fun findEntries(source: LibrarySource, book: BookSummary): List<LibraryStorageEntry> {
        val path = book.fileId?.removePrefix("${source.id}:file:") ?: return emptyList()
        val parent = path.substringBeforeLast('/', "")
        return storage.list(source, parent).takeIf { entries -> entries.any { it.relativePath == path } }.orEmpty()
    }

    private fun resolveTarget(known: List<LibrarySource>, targetId: String): Pair<LibrarySource, String> {
        val source = known.firstOrNull { targetId == it.id || targetId.startsWith("${it.id}::") }
            ?: throw IllegalArgumentException("The library no longer exists.")
        val pathWithinLibrary = targetId.removePrefix(source.id).removePrefix("::").trim('/')
        val path = listOf(source.relativePath, pathWithinLibrary).filter(String::isNotBlank).joinToString("/")
        return source to path
    }

    private fun LibraryStorageEntry.toNavigation(source: LibrarySource): CatalogNavigationEntry {
        val pathWithinLibrary = pathWithinLibrary(source, relativePath)
        val target = targetId(source, pathWithinLibrary)
        return CatalogNavigationEntry(target, name, target)
    }

    private fun LibraryStorageEntry.toBook(
        source: LibrarySource,
        siblings: List<LibraryStorageEntry>,
        fallbackSeriesName: String?,
        fallbackSeriesIndex: Double?
    ): BookSummary? {
        val extension = name.substringAfterLast('.', "").lowercase()
        val mediaKind = mediaKindFor(extension) ?: return null
        val fileId = "${source.id}:file:$relativePath"
        val remoteUrl = locator.takeIf { source.kind == LibrarySourceKind.WEBDAV }
        val coverUrl = siblingCoverFor(this, siblings)?.locator
        val standaloneSeriesName = fallbackSeriesName
            ?: name.substringBeforeLast('.', name).ifBlank { name }
        val parentPath = relativePath.substringBeforeLast('/', "")
        val parentWithinLibrary = pathWithinLibrary(source, parentPath)
        val seriesId = if (fallbackSeriesName != null && parentWithinLibrary.isNotBlank() &&
            parentWithinLibrary.substringAfterLast('/') == fallbackSeriesName
        ) {
            "${source.id}:series:$parentPath"
        } else {
            "${source.id}:series:standalone:$fileId"
        }
        return BookSummary(
            libraryId = source.id,
            id = fileId,
            fileId = fileId,
            title = name.substringBeforeLast('.', name).ifBlank { name },
            filename = name,
            format = extension,
            mediaKind = mediaKind,
            streamUrl = remoteUrl.takeIf { mediaKind == MediaKind.AUDIO },
            downloadUrl = remoteUrl,
            coverUrl = coverUrl,
            localPath = locator.takeIf { source.kind == LibrarySourceKind.LOCAL_FOLDER },
            updatedAtMillis = modifiedAtMillis,
            seriesId = seriesId,
            seriesName = standaloneSeriesName.takeIf(String::isNotBlank),
            seriesIndex = fallbackSeriesIndex,
            availableFormats = normalizedAvailableFormats(listOf(extension to mediaKind))
        )
    }

    private fun siblingCoverFor(
        book: LibraryStorageEntry,
        siblings: List<LibraryStorageEntry>
    ): LibraryStorageEntry? {
        val imageEntries = siblings.filter { entry ->
            !entry.isDirectory && entry.name.substringAfterLast('.', "").lowercase() in coverImageExtensions
        }
        val bookBaseName = book.name.substringBeforeLast('.', book.name)
        imageEntries.filter { entry ->
            entry.name.substringBeforeLast('.', entry.name).equals(bookBaseName, ignoreCase = true)
        }.preferredCoverCandidate()?.let { return it }

        return imageEntries.filter { entry ->
            entry.name.substringBeforeLast('.', entry.name).lowercase() in genericCoverNames
        }.preferredCoverCandidate()
    }

    private fun List<LibraryStorageEntry>.preferredCoverCandidate(): LibraryStorageEntry? =
        minWithOrNull(
            compareBy<LibraryStorageEntry> {
                coverImageExtensionOrder.indexOf(it.name.substringAfterLast('.', "").lowercase())
                    .takeIf { index -> index >= 0 } ?: coverImageExtensionOrder.size
            }.thenBy { it.name.lowercase() }
        )

    private fun bookFolderId(source: LibrarySource, path: String): String = "${source.id}:book:$path"

    private fun bookFolderPath(source: LibrarySource, bookId: String): String? =
        bookId.removePrefix("${source.id}:book:").takeIf { it != bookId }

    private fun pathWithinLibrary(source: LibrarySource, path: String): String {
        val normalizedPath = path.trim('/')
        val normalizedRoot = source.relativePath.trim('/')
        if (normalizedRoot.isBlank()) return normalizedPath
        require(normalizedPath == normalizedRoot || normalizedPath.startsWith("$normalizedRoot/")) {
            "Library source path escaped its configured library root."
        }
        return normalizedPath.removePrefix(normalizedRoot).trim('/')
    }

    private fun targetId(source: LibrarySource, path: String): String =
        if (path.isBlank()) source.id else "${source.id}::${path.trim('/')}"

    private fun mediaKindFor(extension: String): MediaKind? = when (extension) {
        "epub", "kepub" -> MediaKind.EPUB
        "pdf" -> MediaKind.PDF
        "cbz", "cbr", "cb7" -> MediaKind.COMIC
        "mp3", "m4a", "m4b", "aac", "flac", "wav", "ogg", "opus", "oga" -> MediaKind.AUDIO
        else -> null
    }
}
