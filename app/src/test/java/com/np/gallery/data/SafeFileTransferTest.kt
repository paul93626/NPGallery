package com.np.gallery.data

import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import java.io.File
import java.io.IOException
import java.nio.file.Files

class SafeFileTransferTest {

    private lateinit var tempDir: File
    private lateinit var sourceDir: File
    private lateinit var targetDir: File
    private val registeredUri: Uri = mock(Uri::class.java)

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("np_gallery_safe_transfer").toFile()
        sourceDir = File(tempDir, "source").apply { mkdirs() }
        targetDir = File(tempDir, "target").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun sourceFile(name: String = "photo.jpg", bytes: ByteArray = ByteArray(200_000) { (it % 251).toByte() }): File =
        File(sourceDir, name).apply { writeBytes(bytes) }

    private fun partialFiles(): List<File> =
        tempDir.walkTopDown().filter { it.name.endsWith(".partial") }.toList()

    // 성공: 대상은 같은 바이트로 존재, 원본은 대상이 자리 잡고 등록된 뒤에만 삭제
    @Test
    fun success_destinationHasSameBytes_sourceDeletedOnlyAfterRegistration() = runBlocking {
        val src = sourceFile()
        val original = src.readBytes()
        val dest = File(targetDir, src.name)
        val steps = mutableListOf<String>()

        val outcome = safeTransferFile(
            openSource = { src.inputStream() },
            destination = dest,
            expectedLength = { src.length() },
            register = { file ->
                steps += "register"
                assertTrue("등록 시점에 대상이 최종 이름으로 존재해야 함", file.exists())
                assertTrue("등록 시점에 원본은 아직 있어야 함", src.exists())
                registeredUri
            },
            deleteSource = { uri ->
                steps += "delete"
                assertSame(registeredUri, uri)
                assertArrayEquals("삭제 시점에 대상 내용이 검증돼 있어야 함", original, dest.readBytes())
                src.delete()
            }
        )

        assertTrue(outcome is SafeTransferOutcome.Success)
        outcome as SafeTransferOutcome.Success
        assertEquals(dest.absolutePath, outcome.destination.absolutePath)
        assertSame(registeredUri, outcome.uri)
        assertArrayEquals(original, dest.readBytes())
        assertFalse("원본은 성공 후 삭제돼야 함", src.exists())
        assertEquals(listOf("register", "delete"), steps)
        assertTrue("임시 파일이 남으면 안 됨", partialFiles().isEmpty())
    }

    // 검증 실패: 원본 유지, 임시 파일 없음, 대상 없음, 등록/삭제 단계는 호출되지 않음
    @Test
    fun verificationFailure_keepsSource_leavesNoPartial() = runBlocking {
        val src = sourceFile()
        val original = src.readBytes()
        val dest = File(targetDir, src.name)
        var registerCalled = false
        var deleteCalled = false

        val outcome = safeTransferFile(
            openSource = { src.inputStream() },
            destination = dest,
            expectedLength = { src.length() + 1 }, // 길이 불일치로 검증 실패 유도
            register = { registerCalled = true; registeredUri },
            deleteSource = { deleteCalled = true; src.delete() }
        )

        assertSame(SafeTransferOutcome.VerificationFailed, outcome)
        assertTrue("원본은 남아 있어야 함", src.exists())
        assertArrayEquals(original, src.readBytes())
        assertFalse("대상은 만들어지지 않아야 함", dest.exists())
        assertTrue("임시 파일이 남으면 안 됨", partialFiles().isEmpty())
        assertFalse(registerCalled)
        assertFalse(deleteCalled)
    }

    // 쓰기 실패(원본을 열다 예외): 임시 파일 없음, 원본 유지, 예외 메시지 전달
    @Test
    fun writeFailure_keepsSource_leavesNoPartial() = runBlocking {
        val src = sourceFile()
        val dest = File(targetDir, src.name)

        val outcome = safeTransferFile(
            openSource = { throw IOException("boom") },
            destination = dest,
            expectedLength = { null },
            register = { registeredUri },
            deleteSource = { src.delete() }
        )

        assertEquals(SafeTransferOutcome.WriteFailed("boom"), outcome)
        assertTrue(src.exists())
        assertFalse(dest.exists())
        assertTrue(partialFiles().isEmpty())
    }

    // 등록 실패: 대상은 재시도를 위해 남기고 원본은 삭제하지 않음
    @Test
    fun registrationFailure_keepsDestinationAndSource() = runBlocking {
        val src = sourceFile()
        val dest = File(targetDir, src.name)
        var deleteCalled = false

        val outcome = safeTransferFile(
            openSource = { src.inputStream() },
            destination = dest,
            expectedLength = { src.length() },
            register = { null },
            deleteSource = { deleteCalled = true; src.delete() }
        )

        assertTrue(outcome is SafeTransferOutcome.RegistrationFailed)
        assertEquals(dest.absolutePath, (outcome as SafeTransferOutcome.RegistrationFailed).destination.absolutePath)
        assertTrue(dest.exists())
        assertTrue(src.exists())
        assertFalse(deleteCalled)
        assertTrue(partialFiles().isEmpty())
    }

    // 원본 삭제 실패: 대상과 원본 모두 유지
    @Test
    fun sourceDeleteFailure_keepsBoth() = runBlocking {
        val src = sourceFile()
        val dest = File(targetDir, src.name)

        val outcome = safeTransferFile(
            openSource = { src.inputStream() },
            destination = dest,
            expectedLength = { src.length() },
            register = { registeredUri },
            deleteSource = { false }
        )

        assertTrue(outcome is SafeTransferOutcome.SourceNotDeleted)
        assertTrue(dest.exists())
        assertTrue(src.exists())
        assertArrayEquals(src.readBytes(), dest.readBytes())
    }

    // 검증 이후 생긴 이름 충돌은 resolveFinalDestination이 고른 이름으로 피하고 기존 파일은 덮어쓰지 않음
    @Test
    fun finalDestinationResolvedAfterVerification_doesNotOverwrite() = runBlocking {
        val src = sourceFile(bytes = "new".toByteArray())
        val dest = File(targetDir, "photo.jpg")
        val alternate = File(targetDir, "photo_1.jpg")

        val outcome = safeTransferFile(
            openSource = { src.inputStream() },
            destination = dest,
            expectedLength = { src.length() },
            resolveFinalDestination = { tentative ->
                tentative.writeText("existing") // 검증 도중 다른 파일이 생긴 상황
                if (tentative.exists()) alternate else tentative
            }
        )

        assertTrue(outcome is SafeTransferOutcome.Success)
        assertEquals(alternate.absolutePath, (outcome as SafeTransferOutcome.Success).destination.absolutePath)
        assertEquals("existing", dest.readText())
        assertEquals("new", alternate.readText())
        assertTrue("등록/삭제 단계가 없으면 원본은 그대로", src.exists())
    }

    // 폴더 복사 모드(크기만 검증, 등록/삭제 없음)
    @Test
    fun sizeOnlyMode_withoutRegistration_copies() = runBlocking {
        val src = sourceFile(name = "notes.txt", bytes = "hello".toByteArray())
        val dest = File(File(targetDir, "sub").apply { mkdirs() }, "notes.txt")

        val outcome = safeTransferFile(
            openSource = { src.inputStream() },
            destination = dest,
            expectedLength = { 5L },
            verifyContent = false
        )

        assertTrue(outcome is SafeTransferOutcome.Success)
        assertEquals(null, (outcome as SafeTransferOutcome.Success).uri)
        assertEquals("hello", dest.readText())
        assertTrue(src.exists())
        assertTrue(partialFiles().isEmpty())
    }

    // 등록 없이 원본 삭제를 요청하는 조합은 거부(원본 삭제는 등록 확인 뒤에만)
    @Test(expected = IllegalArgumentException::class)
    fun deleteWithoutRegistration_isRejected() {
        val src = sourceFile()
        runBlocking {
            safeTransferFile(
                openSource = { src.inputStream() },
                destination = File(targetDir, src.name),
                expectedLength = { src.length() },
                deleteSource = { src.delete() }
            )
        }
    }

    @Test
    fun sha256Hex_matchesKnownDigest() {
        val f = File(tempDir, "abc.bin").apply { writeText("abc") }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex(f))
    }
}
