package com.np.gallery.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.spy
import org.mockito.Mockito.doReturn
import com.np.gallery.model.MediaItem
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import java.io.File
import java.nio.file.Files

class HiddenMediaScanTest {
    private lateinit var root: File
    private lateinit var resolver: ContentResolver
    private lateinit var repository: MediaRepository

    @Before
    fun setUp() {
        root = Files.createTempDirectory("np_gallery_hidden").toFile()
        val context = mock(Context::class.java)
        resolver = mock(ContentResolver::class.java)
        `when`(context.applicationContext).thenReturn(context)
        `when`(context.contentResolver).thenReturn(resolver)
        `when`(context.getSharedPreferences(any(), any())).thenReturn(MediaRepositoryTest.FakeSharedPreferences())
        repository = MediaRepository(context)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun classificationRemainsCachedUntilInvalidated() {
        assertFalse(repository.isFolderHidden(root.absolutePath))
        val marker = File(root, ".nomedia").apply { writeText("") }
        assertFalse(repository.isFolderHidden(root.absolutePath))
        repository.clearFolderHiddenCache()
        assertTrue(repository.isFolderHidden(root.absolutePath))
        assertTrue(marker.delete())
        assertTrue(repository.isFolderHidden(root.absolutePath))
        repository.clearFolderHiddenCache()
        assertFalse(repository.isFolderHidden(root.absolutePath))
    }

    @Test
    fun hideAndUnhideInvalidateCanonicalAliases() {
        val alias = File(root, "../${root.name}").path
        assertFalse(repository.isFolderHidden(alias))
        assertTrue(repository.hideFolder(root.absolutePath))
        assertTrue(repository.isFolderHidden(root.absolutePath))
        assertTrue(repository.isFolderHidden(alias))
        assertTrue(repository.unhideFolder(root.absolutePath))
        assertFalse(repository.isFolderHidden(root.absolutePath))
        assertFalse(repository.isFolderHidden(alias))
    }

    @Test
    fun overlappingRootsKeepNestedDiscoveryDepthAndEmitFilesOnce() = runBlocking {
        val nested = File(root, "nested").apply { mkdirs() }
        val shallow = File(root, "shallow.jpg").apply { writeText("image") }
        val shared = File(nested, "shared.jpg").apply { writeText("image") }
        val boundary = File(nested, "a/b/c/d/boundary.mp4").apply { parentFile!!.mkdirs(); writeText("video") }
        File(nested, "a/b/c/d/e/too-deep.jpg").apply { parentFile!!.mkdirs(); writeText("image") }
        File(nested, "notes.txt").writeText("text")
        var uriCalls = 0
        mockStatic(Uri::class.java).use { uris ->
            uris.`when`<Uri> { Uri.fromFile(any()) }.thenAnswer { uriCalls++; mock(Uri::class.java) }
            val items = repository.scanHiddenFolders(linkedSetOf(root.path, nested.path, File(nested, ".").path))
            assertEquals(setOf(shallow.canonicalPath, shared.canonicalPath, boundary.canonicalPath), items.map { it.fullPath }.toSet())
            assertEquals(3, items.size)
            assertEquals(3, uriCalls)
            assertTrue(items.all { it.isHidden })
        }
    }

    @Test
    fun cancelledScanStopsBeforeProcessingMoreFiles() = runBlocking {
        repeat(20) { File(root, "$it.jpg").writeText("image") }
        var uriCalls = 0
        mockStatic(Uri::class.java).use { uris ->
            try {
                withContext(Job()) {
                    val context = currentCoroutineContext()
                    uris.`when`<Uri> { Uri.fromFile(any()) }.thenAnswer {
                        uriCalls++
                        context.cancel()
                        mock(Uri::class.java)
                    }
                    repository.scanHiddenFolders(setOf(root.path))
                    throw AssertionError("Scan should observe cancellation")
                }
            } catch (_: CancellationException) {
                assertEquals(1, uriCalls)
            }
        }
    }

    @Test
    fun symlinkToHiddenDirectoryKeepsPrivacyAndIsScannedOnce() = runBlocking {
        val hidden = File(root, ".hidden").apply { mkdirs() }
        val file = File(hidden, "photo.jpg").apply { writeText("image") }
        val alias = File(root, "public-alias")
        try {
            Files.createSymbolicLink(alias.toPath(), hidden.toPath())
        } catch (e: Exception) {
            assumeNoException("Host does not permit symbolic links", e)
        }
        assertTrue(repository.isFolderHidden(alias.path))
        mockStatic(Uri::class.java).use { uris ->
            uris.`when`<Uri> { Uri.fromFile(any()) }.thenReturn(mock(Uri::class.java))
            val items = repository.scanHiddenFolders(linkedSetOf(alias.path, hidden.path))
            assertEquals(listOf(file.canonicalPath), items.map { it.fullPath })
            assertTrue(items.single().isHidden)
        }
    }

    @Test
    fun freshQueriesReflectExternalMarkersAndUseConsistentHiddenFlags() = runBlocking {
        val ordinary = File(root, "ordinary.jpg").apply { writeText("image") }
        val dotFile = File(root, ".private.jpg").apply { writeText("image") }
        val queryRepository = spy(repository)
        val raw = listOf(ordinary, dotFile).mapIndexed { index, file ->
            MediaItem(index.toLong() + 1, mock(Uri::class.java), file.name, index.toLong(),
                0, 0, file.length(), root.name, "image/jpeg", false, fullPath = file.absolutePath)
        }
        // Exercise classification and invalidation using real files, without an Android MediaProvider.
        doReturn(raw).`when`(queryRepository).queryAllMediaItems()
        assertTrue(queryRepository.queryMedia(showHidden = false).all { it.displayName == ordinary.name && !it.isHidden })
        val visibleAndHidden = queryRepository.queryMedia(showHidden = true)
        assertTrue(visibleAndHidden.any { it.displayName == ordinary.name && !it.isHidden })
        assertTrue(visibleAndHidden.filter { it.displayName == dotFile.name }.all { it.isHidden })
        val album = queryRepository.albumsOf(visibleAndHidden).single()
        val visible = visibleAndHidden.filter { !it.isHidden }
        assertFalse(album.isHidden)
        assertEquals(visible.size, album.count)
        assertEquals(visible.maxByOrNull { it.dateTaken }!!.uri, album.coverUri)
        File(root, ".nomedia").writeText("")
        assertTrue(queryRepository.queryMedia(showHidden = false).isEmpty())
        assertTrue(queryRepository.queryMedia(showHidden = true).all { it.isHidden })
        assertTrue(File(root, ".nomedia").delete())
        assertTrue(queryRepository.queryMedia(showHidden = false).any { it.displayName == ordinary.name && !it.isHidden })
    }
}
