package com.np.gallery.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.np.gallery.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any

// 폴더 장수의 사진/동영상 내역(photoCount/videoCount)이 기존 총합(count/mediaCount)과 같은 기준으로 계산되는지
class FolderMediaCountsTest {

    private lateinit var repository: MediaRepository

    @Before
    fun setUp() {
        val context = mock(Context::class.java)
        `when`(context.applicationContext).thenReturn(context)
        `when`(context.contentResolver).thenReturn(mock(ContentResolver::class.java))
        `when`(context.getSharedPreferences(any(), any())).thenReturn(MediaRepositoryTest.FakeSharedPreferences())
        repository = MediaRepository(context)
    }

    private fun item(id: Long, path: String, isVideo: Boolean, isHidden: Boolean = false): MediaItem {
        val uri = mock(Uri::class.java)
        `when`(uri.toString()).thenReturn("content://external/media/$id")
        val dir = path.substringBeforeLast('/')
        return MediaItem(
            id = id,
            uri = uri,
            displayName = path.substringAfterLast('/'),
            dateTaken = id,
            width = 1, height = 1, size = 1L,
            bucketName = dir.substringAfterLast('/'),
            mimeType = if (isVideo) "video/mp4" else "image/jpeg",
            isVideo = isVideo,
            fullPath = path,
            relativePath = dir.removePrefix("/storage/emulated/0/") + "/",
            isHidden = isHidden
        )
    }

    @Test
    fun albumsOf_splitsPhotosAndVideos() {
        val items = listOf(
            item(1, "/storage/emulated/0/DCIM/Camera/a.jpg", isVideo = false),
            item(2, "/storage/emulated/0/DCIM/Camera/b.jpg", isVideo = false),
            item(3, "/storage/emulated/0/DCIM/Camera/c.mp4", isVideo = true),
            item(4, "/storage/emulated/0/Movies/Rec/d.mp4", isVideo = true)
        )
        val albums = repository.albumsOf(items).associateBy { it.name }

        val camera = albums.getValue("Camera")
        assertEquals(3, camera.count)
        assertEquals(2, camera.photoCount)
        assertEquals(1, camera.videoCount)

        val rec = albums.getValue("Rec")
        assertEquals(1, rec.count)
        assertEquals(0, rec.photoCount)
        assertEquals(1, rec.videoCount)
    }

    @Test
    fun albumsOf_hiddenItemsExcludedFromSplitLikeTotal() {
        val items = listOf(
            item(1, "/storage/emulated/0/Pictures/Mix/a.jpg", isVideo = false),
            item(2, "/storage/emulated/0/Pictures/Mix/.b.mp4", isVideo = true, isHidden = true),
            item(3, "/storage/emulated/0/Pictures/Mix/c.mp4", isVideo = true)
        )
        val mix = repository.albumsOf(items).single()
        assertEquals(2, mix.count)
        assertEquals(1, mix.photoCount)
        assertEquals(1, mix.videoCount)
    }

    @Test
    fun buildFolderTree_splitsPhotosAndVideosPerNode() {
        val items = listOf(
            item(1, "/storage/emulated/0/Pictures/Sub1/a.jpg", isVideo = false),
            item(2, "/storage/emulated/0/Pictures/Sub1/b.mp4", isVideo = true),
            item(3, "/storage/emulated/0/Pictures/Sub1/c.mp4", isVideo = true),
            item(4, "/storage/emulated/0/Pictures/Sub2/d.jpg", isVideo = false)
        )
        val root = repository.buildFolderTree(items).single()
        val sub1 = root.subFolders.single { it.name == "Sub1" }
        assertEquals(3, sub1.mediaCount)
        assertEquals(1, sub1.photoCount)
        assertEquals(2, sub1.videoCount)

        val sub2 = root.subFolders.single { it.name == "Sub2" }
        assertEquals(1, sub2.photoCount)
        assertEquals(0, sub2.videoCount)
    }
}
