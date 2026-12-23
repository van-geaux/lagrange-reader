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

internal class LibrarySourceCatalogModule(
    private val sources: () -> List<LibrarySource>,
    private val storage: LibrarySourceDirectoryAccess,
    private val projectDownloadedState: suspend (List<BookSummary>) -> List<BookSummary> = { it },
    private val rootTitle: () -> String
) : LibraryModule, BookCatalogModule, BookDetailModule {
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
        val books = mutableListOf<BookSummary>()
        val directBookIndexes = mutableListOf<Int>()
        val navigation = mutableListOf<CatalogNavigationEntry>()
        for (entry in entries) {
            if (!entry.isDirectory) {
                entry.toBook(source, entries)?.let { book ->
                    directBookIndexes += books.size
                    books += book
                }
                continue
            }
            if (source.organization == LibraryOrganization.FILE_AS_BOOK) {
                navigation += entry.toNavigation(source)
                continue
            }
            val children = storage.list(source, entry.relativePath)
            val rawFiles = children.mapNotNull { child ->
                if (child.isDirectory) null else child.toBook(source, children)
            }
            val files = projectDownloadedState(rawFiles)
            if (files.isNotEmpty()) {
                val seriesPath = entry.relativePath.substringBeforeLast('/', "")
                val seriesName = seriesPath.substringAfterLast('/').takeIf(String::isNotBlank)
                books += files.first().copy(
                    id = bookFolderId(source, entry.relativePath),
                    title = entry.name,
                    filename = entry.name,
                    seriesId = seriesName?.let { "${source.id}:series:$seriesPath" },
                    seriesName = seriesName,
                    availableFormats = files.flatMap { book ->
                        normalizedAvailableFormats(listOf(book.format to book.mediaKind))
                    }.distinct(),
                    downloadedFormats = files.flatMap(BookSummary::downloadedFormats).distinct(),
                    offlineSizeBytes = files.mapNotNull(BookSummary::offlineSizeBytes)
                        .sumOf(Long::toLong)
                        .takeIf { it > 0L }
                )
            } else if (children.any { it.isDirectory }) {
                navigation += entry.toNavigation(source)
            }
        }
        if (directBookIndexes.isNotEmpty()) {
            val projectedDirectBooks = projectDownloadedState(directBookIndexes.map(books::get))
            directBookIndexes.zip(projectedDirectBooks).forEach { (index, projectedBook) ->
                books[index] = projectedBook
            }
        }
        return LibraryBooksPage(
            items = books,
            total = books.size,
            page = 0,
            size = books.size,
            isComplete = true,
            title = path.substringAfterLast('/').ifBlank { source.name },
            navigationEntries = navigation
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
        val rawFiles = bookEntries.mapNotNull { entry ->
            if (entry.isDirectory) null else entry.toBook(source, entries)?.let { fileBook ->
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

    override suspend fun setBookUserRating(book: BookSummary, rating: Int?): BookDetailInfo =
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
        val pathWithinLibrary = relativePath.removePrefix(source.relativePath).trim('/')
        val target = targetId(source, pathWithinLibrary)
        return CatalogNavigationEntry(target, name, target)
    }

    private fun LibraryStorageEntry.toBook(
        source: LibrarySource,
        siblings: List<LibraryStorageEntry>
    ): BookSummary? {
        val extension = name.substringAfterLast('.', "").lowercase()
        val mediaKind = mediaKindFor(extension) ?: return null
        val fileId = "${source.id}:file:$relativePath"
        val containingFolder = relativePath.substringBeforeLast('/', "")
        val relativeContainingFolder = containingFolder.removePrefix(source.relativePath).trim('/')
        val isBookFolderContent =
            source.organization == LibraryOrganization.FOLDER_AS_BOOK && relativeContainingFolder.isNotBlank()
        val bookId = if (isBookFolderContent) bookFolderId(source, containingFolder) else fileId
        val seriesPathWithinLibrary = if (isBookFolderContent) {
            relativeContainingFolder.substringBeforeLast('/', "")
        } else {
            relativeContainingFolder
        }
        val seriesPath = listOf(source.relativePath, seriesPathWithinLibrary)
            .filter(String::isNotBlank).joinToString("/")
        val seriesName = seriesPathWithinLibrary.substringAfterLast('/').takeIf(String::isNotBlank)
        val remoteUrl = locator.takeIf { source.kind == LibrarySourceKind.WEBDAV }
        val coverUrl = siblingCoverFor(this, siblings)?.locator
        return BookSummary(
            libraryId = source.id,
            id = bookId,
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
            seriesId = seriesName?.let { "${source.id}:series:$seriesPath" },
            seriesName = seriesName,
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
