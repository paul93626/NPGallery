package com.np.gallery.data

import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * [safeTransferFile] 한 건의 결과. 각 실패 단계에서 원본과 대상이 어떤 상태로 남는지가 곧 계약이다.
 */
internal sealed class SafeTransferOutcome {
    /** 임시(.partial) 파일 쓰기 중 예외. 임시 파일은 지워지고 원본은 그대로. */
    data class WriteFailed(val message: String?) : SafeTransferOutcome()

    /** 바이트 수 또는 SHA-256 검증 실패. 임시 파일은 지워지고 원본은 그대로. */
    object VerificationFailed : SafeTransferOutcome()

    /** 임시 파일을 최종 이름으로 바꾸지 못함. 임시 파일은 지워지고 원본은 그대로. */
    object RenameFailed : SafeTransferOutcome()

    /** 대상 파일은 자리 잡았으나 MediaStore 등록 실패. 대상은 남기고(재시도용) 원본은 건드리지 않음. */
    data class RegistrationFailed(val destination: File) : SafeTransferOutcome()

    /** 대상 검증·등록까지 끝났으나 원본 삭제 실패. 대상과 원본 모두 남음. */
    data class SourceNotDeleted(val destination: File, val uri: Uri?) : SafeTransferOutcome()

    /** 완료. [uri]는 등록 단계를 거친 경우의 새 MediaStore Uri(등록 단계가 없으면 null). */
    data class Success(val destination: File, val uri: Uri?) : SafeTransferOutcome()
}

/**
 * 안전 이동/복사 공통 절차:
 * 임시 `.partial` 파일로 복사 → 검증(바이트 수, 선택적으로 SHA-256) → 최종 이름으로 rename
 * → (선택) MediaStore 등록 → (선택) 원본 삭제.
 *
 * 원본 삭제는 대상이 검증되고 등록된 뒤에만 호출된다. 그래서 [deleteSource]는 [register] 없이 줄 수 없다.
 * 실패한 단계 이후의 단계는 실행되지 않는다.
 *
 * @param openSource 원본 스트림을 연다. 여는 중 예외도 [SafeTransferOutcome.WriteFailed]로 처리된다.
 * @param destination 임시 파일 이름의 기준이 되는 대상 파일(같은 폴더에 `.이름.UUID.partial`로 쓴다).
 * @param expectedLength 복사가 끝난 뒤 호출되며, 복사된 바이트 수와 같아야 하는 길이. null이면 이 비교를 건너뛴다.
 *   (복사된 바이트 수와 임시 파일 길이의 일치는 항상 검사한다.)
 * @param verifyContent true면 복사 중 계산한 원본 SHA-256과 임시 파일의 SHA-256을 비교한다.
 * @param resolveFinalDestination 검증 후 rename 직전에 최종 대상 파일을 정한다(그 사이 생긴 이름 충돌 회피용).
 * @param register 최종 대상을 MediaStore에 등록하고 Uri를 돌려준다. null이면 등록 단계를 건너뛴다.
 * @param deleteSource 등록된 Uri를 받아 원본을 지우고 성공 여부를 돌려준다. null이면 원본을 지우지 않는다.
 * @param sourceLastModified 대상 파일에 옮겨 적을 원본 수정 시각(ms). null이면 복사 시각이 된다.
 */
internal suspend fun safeTransferFile(
    openSource: () -> InputStream,
    destination: File,
    expectedLength: (bytesCopied: Long) -> Long?,
    verifyContent: Boolean = true,
    resolveFinalDestination: (File) -> File = { it },
    register: (suspend (File) -> Uri?)? = null,
    deleteSource: (suspend (registeredUri: Uri?) -> Boolean)? = null,
    sourceLastModified: Long? = null
): SafeTransferOutcome {
    require(deleteSource == null || register != null) { "원본 삭제는 MediaStore 등록 확인 뒤에만 허용됩니다." }

    val partialFile = File(destination.parentFile, ".${destination.name}.${UUID.randomUUID()}.partial")
    val srcDigest = if (verifyContent) MessageDigest.getInstance("SHA-256") else null
    var bytesCopied = 0L

    try {
        openSource().buffered().use { input ->
            FileOutputStream(partialFile).buffered().use { output ->
                val buffer = ByteArray(64 * 1024)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    srcDigest?.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                    bytesCopied += read
                }
                output.flush()
            }
        }
    } catch (e: Exception) {
        partialFile.delete()
        return SafeTransferOutcome.WriteFailed(e.message)
    }

    val expected = expectedLength(bytesCopied)
    val lengthOk = bytesCopied == partialFile.length() && (expected == null || bytesCopied == expected)
    val contentOk = srcDigest == null || run {
        val srcHash = srcDigest.digest().toLowerHex()
        val destHash = try { sha256Hex(partialFile) } catch (_: Exception) { null }
        destHash != null && srcHash == destHash
    }
    if (!lengthOk || !contentOk) {
        partialFile.delete()
        return SafeTransferOutcome.VerificationFailed
    }

    val finalDestination = resolveFinalDestination(destination)
    // 원본 수정 시각을 유지해야 촬영일이 없는 사진이 이동·복사 뒤 "최신"으로 바뀌지 않는다
    sourceLastModified?.takeIf { it > 0 }?.let { partialFile.setLastModified(it) }
    if (!partialFile.renameTo(finalDestination)) {
        partialFile.delete()
        return SafeTransferOutcome.RenameFailed
    }

    if (register == null) return SafeTransferOutcome.Success(finalDestination, null)
    val uri = register(finalDestination) ?: return SafeTransferOutcome.RegistrationFailed(finalDestination)

    if (deleteSource == null) return SafeTransferOutcome.Success(finalDestination, uri)
    return if (deleteSource(uri)) {
        SafeTransferOutcome.Success(finalDestination, uri)
    } else {
        SafeTransferOutcome.SourceNotDeleted(finalDestination, uri)
    }
}

internal fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        var bytesRead: Int
        while (input.read(buffer).also { bytesRead = it } != -1) {
            digest.update(buffer, 0, bytesRead)
        }
    }
    return digest.digest().toLowerHex()
}

private fun ByteArray.toLowerHex(): String = joinToString("") { "%02x".format(it) }
