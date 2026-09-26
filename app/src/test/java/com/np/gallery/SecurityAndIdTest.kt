package com.np.gallery

import com.np.gallery.model.syntheticMediaId
import com.np.gallery.ui.components.SecurityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class SecurityAndIdTest {

    @Test
    fun hashPassword_isSaltedAndVerifies() {
        val a = SecurityUtils.hashPassword("1234")
        val b = SecurityUtils.hashPassword("1234")
        assertNotEquals("salt가 달라 같은 PIN도 해시가 달라야 함", a, b)
        assertTrue(SecurityUtils.verifyPassword("1234", a))
        assertFalse(SecurityUtils.verifyPassword("1235", a))
        assertFalse(SecurityUtils.isLegacyHash(a))
    }

    @Test
    fun verifyPassword_acceptsLegacyUnsaltedSha256() {
        val legacy = MessageDigest.getInstance("SHA-256").digest("0000".toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertTrue(SecurityUtils.isLegacyHash(legacy))
        assertTrue(SecurityUtils.verifyPassword("0000", legacy))
        assertFalse(SecurityUtils.verifyPassword("0001", legacy))
        assertFalse(SecurityUtils.verifyPassword("0000", null))
        assertFalse(SecurityUtils.verifyPassword("0000", "pbkdf2\$broken"))
    }

    @Test
    fun syntheticMediaId_isStablePositiveAndAboveMediaStoreRange() {
        val p = "/storage/emulated/0/.hidden/a.jpg"
        val id = syntheticMediaId(p)
        assertEquals(id, syntheticMediaId(p))
        assertTrue(id >= (1L shl 62))
        assertNotEquals(id, syntheticMediaId("/storage/emulated/0/.hidden/b.jpg"))
    }
}
