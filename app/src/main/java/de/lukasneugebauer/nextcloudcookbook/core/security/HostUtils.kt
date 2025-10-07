package de.lukasneugebauer.nextcloudcookbook.core.security

import java.net.URI

internal fun normalizeHostForPinning(rawHost: String): String {
    var candidate = rawHost.trim()
    if (candidate.isBlank()) return ""

    candidate = candidate.lowercase()

    val parsedHost =
        runCatching {
            val value =
                if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
                    URI(candidate)
                } else {
                    URI("https://$candidate")
                }
            value.host
        }
            .getOrNull()

    val normalized = (parsedHost ?: candidate)
        .removePrefix("//")
        .trimEnd('.')

    return normalized.substringBefore(':') // TODO: Handle per-port pins when required.
}
