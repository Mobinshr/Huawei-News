package com.mobinshr.huaweinews

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkIntegrityTest {
    @Test
    fun parsesGitHubSha256Digest() {
        val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals(digest, ApkIntegrity.normalizeSha256("sha256:$digest"))
        assertEquals(null, ApkIntegrity.normalizeSha256("sha1:$digest"))
        assertEquals(null, ApkIntegrity.normalizeSha256("not-a-digest"))
    }

    @Test
    fun verifiesFileBytesAgainstExpectedDigest() {
        val file = File.createTempFile("huawei-news-checksum", ".tmp")
        try {
            file.writeText("abc")
            val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            assertTrue(ApkIntegrity.matches(file, digest))
            assertTrue(ApkIntegrity.matches(file, "sha256:$digest"))
            assertFalse(ApkIntegrity.matches(file, "0".repeat(64)))
        } finally {
            file.delete()
        }
    }
}
