package com.mobinshr.huaweinews

import java.io.File
import java.security.MessageDigest
import java.util.Locale

internal object ApkIntegrity {
    fun normalizeSha256(value: String?): String? {
        val raw = value?.trim()?.removePrefix("sha256:") ?: return null
        if (!raw.matches(Regex("(?i)^[0-9a-f]{64}$"))) return null
        return raw.lowercase(Locale.ROOT)
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
    }

    fun matches(file: File, expectedDigest: String): Boolean {
        val expected = normalizeSha256(expectedDigest) ?: return false
        return sha256(file).equals(expected, ignoreCase = true)
    }
}
