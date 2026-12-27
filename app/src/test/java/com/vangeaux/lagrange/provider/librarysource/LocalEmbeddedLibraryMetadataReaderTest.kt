package com.vangeaux.lagrange.provider.librarysource

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LocalEmbeddedLibraryMetadataReaderTest {
    @Test
    fun `reads EPUB collection and group position metadata`() = runBlocking {
        val epub = archive(
            "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="OEBPS/book.opf"/></rootfiles></container>""",
            "OEBPS/book.opf" to """<package xmlns:dc="http://purl.org/dc/elements/1.1/"><metadata><meta id="series" property="belongs-to-collection">Embedded Saga</meta><meta refines="#series" property="collection-type">series</meta><meta refines="#series" property="group-position">3.5</meta></metadata></package>"""
        )
        try {
            val metadata = reader().read(localSource(), entry(epub, "Book.epub"))
            assertEquals(EmbeddedLibraryMetadata("Embedded Saga", 3.5), metadata)
        } finally {
            epub.delete()
        }
    }

    @Test
    fun `reads ComicInfo series and number from CBZ`() = runBlocking {
        val cbz = archive("ComicInfo.xml" to """<ComicInfo><Series>Comic Saga</Series><Number>4</Number></ComicInfo>""")
        try {
            val metadata = reader().read(localSource(), entry(cbz, "Comic.cbz"))
            assertEquals(EmbeddedLibraryMetadata("Comic Saga", 4.0), metadata)
        } finally {
            cbz.delete()
        }
    }

    @Test
    fun `does not inspect WebDAV entries`() = runBlocking {
        val epub = archive("anything" to "not relevant")
        try {
            val remote = localSource().copy(kind = LibrarySourceKind.WEBDAV, root = "https://dav.example/library/")
            assertNull(reader().read(remote, entry(epub, "Book.epub")))
        } finally {
            epub.delete()
        }
    }

    private fun reader() = LocalEmbeddedLibraryMetadataReader(
        openInput = { locator -> File(locator).inputStream() },
        readAudioMetadata = { null }
    )

    private fun localSource() = LibrarySource(
        id = "local",
        name = "Local",
        kind = LibrarySourceKind.LOCAL_FOLDER,
        root = "content://tree/local"
    )

    private fun entry(file: File, name: String) = LibraryStorageEntry(
        name = name,
        relativePath = name,
        isDirectory = false,
        locator = file.absolutePath
    )

    private fun archive(vararg entries: Pair<String, String>): File {
        val file = File.createTempFile("local-library-metadata", ".zip")
        ZipOutputStream(file.outputStream()).use { output ->
            entries.forEach { (name, content) ->
                output.putNextEntry(ZipEntry(name))
                output.write(content.toByteArray(Charsets.UTF_8))
                output.closeEntry()
            }
        }
        return file
    }
}
