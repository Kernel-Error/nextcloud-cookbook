package de.lukasneugebauer.nextcloudcookbook.auth.domain.util

internal fun buildLoginEndpointUrl(baseUrl: String): String {
    return buildString {
        append(baseUrl.removeSuffix("/"))
        if (!baseUrl.contains("index.php")) {
            append("/index.php")
        }
        append("/login/v2")
    }
}
