package com.vangeaux.lagrange.provider.librarysource

import java.security.MessageDigest

internal fun librarySourceCacheFileName(identity: String, format: String): String {
    require(identity.isNotBlank())
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(identity.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> (byte.toInt() and 0xff).toString(16).padStart(2, '0') }
    val extension = format.lowercase().takeIf { it.matches(SAFE_EXTENSION) } ?: "bin"
    return "$digest.$extension"
}

private val SAFE_EXTENSION = Regex("[a-z0-9]{1,12}")
