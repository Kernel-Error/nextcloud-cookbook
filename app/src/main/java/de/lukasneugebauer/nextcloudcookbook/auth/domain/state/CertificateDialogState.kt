package de.lukasneugebauer.nextcloudcookbook.auth.domain.state

import de.lukasneugebauer.nextcloudcookbook.core.security.CertificateInfo
import de.lukasneugebauer.nextcloudcookbook.core.util.UiText

data class CertificateDialogState(
    val info: CertificateInfo,
    val previousPin: String?,
    val action: CertificateAction,
    val fallbackMessage: UiText?,
) {
    val isRotation: Boolean get() = !previousPin.isNullOrBlank()
}

sealed class CertificateAction {
    data class GetLoginEndpoint(val baseUrl: String) : CertificateAction()
    data class TryLogin(
        val url: String,
        val token: String,
    ) : CertificateAction()
}
