package com.samur005.youtubex.core.innertube.auth

import java.security.MessageDigest

object SapisidHashGenerator {
    const val YOUTUBE_ORIGIN = "https://www.youtube.com"

    fun generate(sapisid: String, origin: String = YOUTUBE_ORIGIN): String {
        val timestamp = System.currentTimeMillis() / 1000L
        val input = "$timestamp $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${timestamp}_$hex"
    }

    fun extractSapisid(cookieHeader: String): String? {
        val pairs = cookieHeader.split(";")
            .map { it.trim() }
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx > 0) part.substring(0, idx).trim() to part.substring(idx + 1).trim() else null
            }
            .toMap()
        return pairs["SAPISID"]
            ?: pairs["__Secure-3PAPISID"]
            ?: pairs["__Secure-1PAPISID"]
    }
}
