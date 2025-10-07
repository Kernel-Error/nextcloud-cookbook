package de.lukasneugebauer.nextcloudcookbook.core.security

import okhttp3.CertificatePinner
import okhttp3.OkHttpClient

fun OkHttpClient.withHostPin(
    host: String,
    pin: String?,
): OkHttpClient {
    val normalizedHost = normalizeHostForPinning(host)
    if (pin.isNullOrBlank() || normalizedHost.isBlank()) return this

    val builder = CertificatePinner.Builder()

    if (certificatePinner != CertificatePinner.DEFAULT) {
        certificatePinner.pins.forEach { existingPin ->
            val recreatedPin = "${existingPin.hashAlgorithm}/${existingPin.hash.base64()}"
            builder.add(existingPin.pattern, recreatedPin)
        }
    }

    builder.add(normalizedHost, pin)

    return newBuilder()
        .certificatePinner(builder.build())
        .build()
}
