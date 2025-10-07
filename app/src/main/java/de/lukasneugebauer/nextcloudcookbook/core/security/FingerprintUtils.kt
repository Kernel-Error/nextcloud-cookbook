package de.lukasneugebauer.nextcloudcookbook.core.security

import okio.ByteString.Companion.toByteString
import java.security.MessageDigest
import java.security.cert.X509Certificate

private const val SHA_256 = "SHA-256"
private const val PIN_PREFIX = "sha256/"

fun X509Certificate.sha256Pin(): String {
    val digest = MessageDigest.getInstance(SHA_256).digest(encoded)
    val base64 = digest.toByteString().base64()
    return PIN_PREFIX + base64
}
