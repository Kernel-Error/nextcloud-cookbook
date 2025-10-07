package de.lukasneugebauer.nextcloudcookbook.auth.presentation.login

import androidx.compose.material3.BasicAlertDialog
import de.lukasneugebauer.nextcloudcookbook.auth.domain.state.CertificateAction
import de.lukasneugebauer.nextcloudcookbook.auth.domain.state.CertificateDialogState
import de.lukasneugebauer.nextcloudcookbook.core.presentation.ui.theme.NextcloudCookbookTheme
import de.lukasneugebauer.nextcloudcookbook.core.security.CertificateInfo
import de.lukasneugebauer.nextcloudcookbook.testing.ScreenshotCapture
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], packageName = "de.lukasneugebauer.nextcloudcookbook")
class CertificateTrustDialogScreenshotTest {
    private val certificateInfo =
        CertificateInfo(
            host = "example.com",
            subject = "CN=example.com",
            issuer = "CN=Example CA",
            validFrom = Instant.parse("2024-01-01T00:00:00Z"),
            validTo = Instant.parse("2025-01-01T00:00:00Z"),
            sha256Pin = "sha256/test-pin",
        )

    @Test
    fun certificateTrustDialog_newCertificate() {
        val state =
            CertificateDialogState(
                info = certificateInfo,
                previousPin = null,
                action = CertificateAction.GetLoginEndpoint(baseUrl = "https://example.com"),
                fallbackMessage = null,
            )

        val copyLabel = RuntimeEnvironment.getApplication().resources.getString(de.lukasneugebauer.nextcloudcookbook.R.string.certificate_copy)
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())

        ScreenshotCapture.capture(
            name = "certificate_trust_dialog_new",
        ) {
            NextcloudCookbookTheme {
                BasicAlertDialog(onDismissRequest = {}) {
                    CertificateTrustDialogContent(
                        state = state,
                        messageRes = de.lukasneugebauer.nextcloudcookbook.R.string.certificate_trust_message,
                        validFromText = formatter.format(state.info.validFrom),
                        validToText = formatter.format(state.info.validTo),
                        copyLabel = copyLabel,
                        onCopy = {},
                    )
                }
            }
        }
    }

    @Test
    fun certificateTrustDialog_certificateRotation() {
        val state =
            CertificateDialogState(
                info = certificateInfo,
                previousPin = "sha256/previous-pin",
                action = CertificateAction.TryLogin(url = "https://example.com/login", token = "token"),
                fallbackMessage = null,
            )

        val copyLabel = RuntimeEnvironment.getApplication().resources.getString(de.lukasneugebauer.nextcloudcookbook.R.string.certificate_copy)
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())

        ScreenshotCapture.capture(
            name = "certificate_trust_dialog_rotation",
        ) {
            NextcloudCookbookTheme {
                BasicAlertDialog(onDismissRequest = {}) {
                    CertificateTrustDialogContent(
                        state = state,
                        messageRes = de.lukasneugebauer.nextcloudcookbook.R.string.certificate_rotation_message,
                        validFromText = formatter.format(state.info.validFrom),
                        validToText = formatter.format(state.info.validTo),
                        copyLabel = copyLabel,
                        onCopy = {},
                    )
                }
            }
        }
    }
}
