package com.np.gallery.util

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.np.gallery.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import java.io.File

class ExternalMediaHelperTest {

    private lateinit var context: Context
    private lateinit var contentResolver: ContentResolver

    @Before
    fun setUp() {
        context = mock(Context::class.java)
        contentResolver = mock(ContentResolver::class.java)
        `when`(context.contentResolver).thenReturn(contentResolver)
    }

    @Test
    fun testIsViewIntent_withViewActionAndData_returnsTrue() {
        val intent = mock(Intent::class.java)
        val uri = mock(Uri::class.java)
        `when`(intent.action).thenReturn(Intent.ACTION_VIEW)
        `when`(intent.data).thenReturn(uri)

        assertTrue(ExternalMediaHelper.isViewIntent(intent))
    }

    @Test
    fun testIsViewIntent_withoutData_returnsFalse() {
        val intent = mock(Intent::class.java)
        `when`(intent.action).thenReturn(Intent.ACTION_VIEW)
        `when`(intent.data).thenReturn(null)

        assertFalse(ExternalMediaHelper.isViewIntent(intent))
    }

    @Test
    fun testIsViewIntent_withMainAction_returnsFalse() {
        val intent = mock(Intent::class.java)
        val uri = mock(Uri::class.java)
        `when`(intent.action).thenReturn(Intent.ACTION_MAIN)
        `when`(intent.data).thenReturn(uri)

        assertFalse(ExternalMediaHelper.isViewIntent(intent))
    }

    @Test
    fun testIsViewIntent_null_returnsFalse() {
        assertFalse(ExternalMediaHelper.isViewIntent(null))
    }

    @Test
    fun testIsPickerIntent_getContent_returnsTrue() {
        val intent = mock(Intent::class.java)
        `when`(intent.action).thenReturn(Intent.ACTION_GET_CONTENT)

        assertTrue(ExternalMediaHelper.isPickerIntent(intent))
    }

    @Test
    fun testIsPickerIntent_pick_returnsTrue() {
        val intent = mock(Intent::class.java)
        `when`(intent.action).thenReturn(Intent.ACTION_PICK)

        assertTrue(ExternalMediaHelper.isPickerIntent(intent))
    }

    @Test
    fun testIsPickerIntent_view_returnsFalse() {
        val intent = mock(Intent::class.java)
        `when`(intent.action).thenReturn(Intent.ACTION_VIEW)

        assertFalse(ExternalMediaHelper.isPickerIntent(intent))
    }

    @Test
    fun testIsPickerIntent_null_returnsFalse() {
        assertFalse(ExternalMediaHelper.isPickerIntent(null))
    }

    @Test
    fun testCreatePickResultIntent_singleItem_setsDataAndPermissionFlag() {
        val uri = mock(Uri::class.java)
        val item = MediaItem(
            id = 101L,
            uri = uri,
            displayName = "test.jpg",
            dateTaken = 1000L,
            width = 100,
            height = 100,
            size = 500L,
            bucketName = "Camera",
            mimeType = "image/jpeg",
            isVideo = false
        )

        val mockIntent = mock(Intent::class.java)
        val result = ExternalMediaHelper.createPickResultIntent(context, listOf(item), mockIntent)
        assertEquals(mockIntent, result)
        verify(mockIntent).data = uri
        verify(mockIntent).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    @Test
    fun testCreatePickResultIntent_emptyList_returnsEmptyIntent() {
        val mockIntent = mock(Intent::class.java)
        val result = ExternalMediaHelper.createPickResultIntent(context, emptyList(), mockIntent)
        assertEquals(mockIntent, result)
    }

    @Test
    fun testCreatePickResultIntent_multipleItems_setsDataAndPermissionFlag() {
        val uri1 = mock(Uri::class.java)
        val uri2 = mock(Uri::class.java)
        val item1 = MediaItem(
            id = 101L,
            uri = uri1,
            displayName = "test1.jpg",
            dateTaken = 1000L,
            width = 100,
            height = 100,
            size = 500L,
            bucketName = "Camera",
            mimeType = "image/jpeg",
            isVideo = false
        )
        val item2 = MediaItem(
            id = 102L,
            uri = uri2,
            displayName = "test2.jpg",
            dateTaken = 2000L,
            width = 200,
            height = 200,
            size = 600L,
            bucketName = "Camera",
            mimeType = "image/jpeg",
            isVideo = false
        )

        val mockIntent = mock(Intent::class.java)
        val result = ExternalMediaHelper.createPickResultIntent(context, listOf(item1, item2), mockIntent)
        assertEquals(mockIntent, result)
        verify(mockIntent).data = uri1
        verify(mockIntent).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    @Test
    fun testCreateMediaItemFromUri_fileSchemeImage() {
        val tempFile = File.createTempFile("photo_", ".jpg").apply {
            writeText("sample photo bytes")
            deleteOnExit()
        }
        val uri = mock(Uri::class.java)
        `when`(uri.scheme).thenReturn("file")
        `when`(uri.path).thenReturn(tempFile.absolutePath)

        val item = ExternalMediaHelper.createMediaItemFromUri(context, uri)
        assertEquals(tempFile.name, item.displayName)
        assertEquals(tempFile.length(), item.size)
        assertEquals("image/jpeg", item.mimeType)
        assertFalse(item.isVideo)
        assertEquals(tempFile.absolutePath, item.fullPath)
    }

    @Test
    fun testCreateMediaItemFromUri_fileSchemeVideo() {
        val tempVideo = File.createTempFile("video_", ".mp4").apply {
            writeText("sample video bytes")
            deleteOnExit()
        }
        val uri = mock(Uri::class.java)
        `when`(uri.scheme).thenReturn("file")
        `when`(uri.path).thenReturn(tempVideo.absolutePath)

        val item = ExternalMediaHelper.createMediaItemFromUri(context, uri)
        assertEquals(tempVideo.name, item.displayName)
        assertEquals(tempVideo.length(), item.size)
        assertEquals("video/mp4", item.mimeType)
        assertTrue(item.isVideo)
        assertEquals(tempVideo.absolutePath, item.fullPath)
    }
}
