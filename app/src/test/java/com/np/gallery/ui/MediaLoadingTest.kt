package com.np.gallery.ui

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.np.gallery.data.MediaRepository
import com.np.gallery.model.MediaItem
import com.np.gallery.model.SortOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.*
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class MediaLoadingTest {
    private val dispatcher = StandardTestDispatcher()
    private val app = mock(Application::class.java)
    private val repository = mock(MediaRepository::class.java)
    private val prefs = GalleryViewModelTest.FakeSharedPreferences()
    private val tempDir = Files.createTempDirectory("media_loading_test").toFile()
    private lateinit var vm: GalleryViewModel
    private val publicItem = item(1, false)
    private val privateItem = item(2, true)

    private fun item(id: Long, hidden: Boolean) = MediaItem(
        id, mock(Uri::class.java), "$id.jpg", id, 0, 0, 1, "Camera", "image/jpeg", false,
        fullPath = "/storage/emulated/0/${if (hidden) ".private" else "Camera"}/$id.jpg", isHidden = hidden
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        `when`(app.applicationContext).thenReturn(app)
        `when`(app.contentResolver).thenReturn(mock(ContentResolver::class.java))
        `when`(app.getSharedPreferences(any(), any())).thenReturn(prefs)
        `when`(app.filesDir).thenReturn(tempDir)
        `when`(app.getExternalFilesDir(anyOrNull())).thenReturn(tempDir)
        `when`(repository.getDirectoryPath(any())).thenAnswer { java.io.File(it.getArgument<MediaItem>(0).fullPath).parent ?: "" }
        vm = GalleryViewModel(app, repository, dispatcher)
    }

    @After
    fun tearDown() {
        val job = vm.viewModelScope.coroutineContext[kotlinx.coroutines.Job]
        vm.viewModelScope.cancel()
        val deadline = System.currentTimeMillis() + 3_000
        while (job?.children?.any { !it.isCompleted } == true && System.currentTimeMillis() < deadline) {
            dispatcher.scheduler.advanceUntilIdle()
            Thread.sleep(10)
        }
        dispatcher.scheduler.advanceUntilIdle()
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
    }

    private suspend fun prepare() {
        `when`(repository.queryImages(SortOrder.NEWEST, false)).thenReturn(listOf(publicItem))
        `when`(repository.queryImages(SortOrder.NEWEST, true)).thenReturn(listOf(publicItem, privateItem))
        vm.load()
    }

    @Test
    fun androidViewModelFactoryCanFindApplicationConstructor() {
        assertNotNull(GalleryViewModel::class.java.getConstructor(Application::class.java))
    }

    @Test
    fun repeatedVisibilitySwitchesReuseSnapshotsAndExplicitRefreshInvalidatesThem() = runTest(dispatcher) {
        prepare()
        advanceUntilIdle()
        vm.setShowHidden(true)
        advanceUntilIdle()
        assertEquals(listOf(publicItem, privateItem), vm.items.value)
        repeat(3) {
            vm.setShowHidden(false)
            assertEquals(listOf(publicItem), vm.items.value)
            assertFalse(vm.isLoading.value)
            vm.setShowHidden(true)
            assertEquals(listOf(publicItem, privateItem), vm.items.value)
            assertFalse(vm.isLoading.value)
        }
        verify(repository, times(1)).queryImages(SortOrder.NEWEST, false)
        verify(repository, times(1)).queryImages(SortOrder.NEWEST, true)
        vm.load()
        advanceUntilIdle()
        verify(repository, times(2)).queryImages(SortOrder.NEWEST, true)
    }

    @Test
    fun pinLockRestoresPublicSnapshotAndUnlockMustReadHiddenMediaAgain() = runTest(dispatcher) {
        prepare()
        advanceUntilIdle()
        vm.setHiddenPassword("pin-hash")
        vm.setShowHidden(true)
        // Do not advance virtual time through the three-minute PIN expiry.
        runCurrent()
        assertEquals(2, vm.items.value.size)
        vm.lockHidden()
        runCurrent()
        assertEquals(listOf(publicItem), vm.items.value)
        assertFalse(vm.isLoading.value)
        vm.setShowHidden(true)
        runCurrent()
        verify(repository, times(1)).queryImages(SortOrder.NEWEST, false)
        verify(repository, times(2)).queryImages(SortOrder.NEWEST, true)
        vm.lockHidden()
    }

    @Test
    fun pinLockRechecksCachedPublicFoldersAfterExternalNomediaChange() = runTest(dispatcher) {
        prepare()
        advanceUntilIdle()
        vm.setHiddenPassword("pin-hash")
        vm.setShowHidden(true)
        runCurrent()
        assertEquals(2, vm.items.value.size)
        // An external marker can change folder privacy without a MediaStore notification.
        `when`(repository.isFolderHidden(any())).thenReturn(true)
        vm.lockHidden()
        assertTrue(vm.items.value.isEmpty())
        assertTrue(vm.albums.value.isEmpty())
        assertTrue(vm.folderTree.value.isEmpty())
        runCurrent()
        assertTrue(vm.items.value.isEmpty())
        assertFalse(vm.isLoading.value)
        verify(repository, times(1)).queryImages(SortOrder.NEWEST, false)
    }

    @Test
    fun cancelledHiddenReadCannotOverwriteImmediatePublicRestore() = runTest(dispatcher) {
        prepare()
        advanceUntilIdle()
        val delayed = CompletableDeferred<List<MediaItem>>()
        doAnswer { invocation ->
            @Suppress("UNCHECKED_CAST")
            val continuation = invocation.rawArguments.last() as kotlin.coroutines.Continuation<List<MediaItem>>
            val reader: suspend () -> List<MediaItem> = { withContext(NonCancellable) { delayed.await() } }
            reader.startCoroutineUninterceptedOrReturn(continuation)
        }.`when`(repository).queryImages(SortOrder.NEWEST, true)
        vm.setShowHidden(true)
        runCurrent()
        vm.setShowHidden(false)
        assertEquals(listOf(publicItem), vm.items.value)
        assertFalse(vm.isLoading.value)
        delayed.complete(listOf(publicItem, privateItem))
        advanceUntilIdle()
        assertEquals(listOf(publicItem), vm.items.value)
        verify(repository, times(1)).queryImages(SortOrder.NEWEST, false)
    }
}
