package de.lukasneugebauer.nextcloudcookbook.core.security

import java.time.Instant

data class CertificateInfo(
    val host: String,
    val subject: String,
    val issuer: String,
    val validFrom: Instant,
    val validTo: Instant,
    val sha256Pin: String,
)
