package com.np.gallery.data

import android.net.Uri
import com.np.gallery.model.MediaItem
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito.mock
import java.io.File

class PhysicalFolderPrivacyTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun browser(root: File) = PhysicalFolderBrowser(
        storageRoot = { root },
        isFolderHidden = { File(it).canonicalPath.split(File.separatorChar).any { name -> name.startsWith(".") } },
        customFolderCover = { null }
    )
    @Test fun lockedHiddenDirectoryReturnsNoMedia() {
        val root = temporary.newFolder("root")
        val hidden = File(root, ".private").apply { mkdirs() }
        File(hidden, "image.jpg").writeText("fixture")
        assertTrue(browser(root).getMediaInPhysicalDir(hidden, emptyList(), false).isEmpty())
    }
    @Test fun lockedHiddenParentReturnsNoChildren() {
        val root = temporary.newFolder("root")
        val hidden = File(root, ".private").apply { mkdirs() }
        File(hidden, "nested").mkdirs()
        assertTrue(browser(root).getPhysicalSubFolders(hidden, false, emptyList()).isEmpty())
    }
    @Test fun unlockedIndexedMediaGetsHiddenFlag() {
        val root = temporary.newFolder("root")
        val hidden = File(root, ".private").apply { mkdirs() }
        val file = File(hidden, "image.jpg").apply { writeText("fixture") }
        val item = MediaItem(1L, mock(Uri::class.java), "image.jpg", 0L, 0, 0,
            file.length(), "private", "image/jpeg", false, fullPath = file.absolutePath)
        val b = browser(root)
        assertTrue(b.getMediaInPhysicalDir(hidden, listOf(item), true).single().isHidden)
        assertTrue(b.getMediaInPhysicalDir(hidden, listOf(item), false).isEmpty())
    }
}
