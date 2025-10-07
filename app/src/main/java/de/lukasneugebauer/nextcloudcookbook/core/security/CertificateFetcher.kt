package de.lukasneugebauer.nextcloudcookbook.core.security

import de.lukasneugebauer.nextcloudcookbook.core.util.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

private const val HTTPS_SCHEME = "https"

@Singleton
class CertificateFetcher
    @Inject
    constructor(
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        suspend fun fetch(url: String): CertificateInfo? =
            withContext(ioDispatcher) {
                val httpUrl = url.toHttpUrlOrNullSafe() ?: return@withContext null
                if (httpUrl.scheme != HTTPS_SCHEME) return@withContext null

                val trustManager = RecordingTrustManager()
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())

                val client =
                    OkHttpClient.Builder()
                        .sslSocketFactory(sslContext.socketFactory, trustManager)
                        .hostnameVerifier { hostname, _ ->
                            Timber.d("Capturing certificate for %s", hostname)
                            true
                        }
                        .connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(15, TimeUnit.SECONDS)
                        .followRedirects(false)
                        .followSslRedirects(false)
                        .build()

                val request =
                    Request.Builder()
                        .url(httpUrl)
                        .head()
                        .build()

                val certificate =
                    runCatching {
                        client.newCall(request).execute().use { response ->
                            (response.handshake?.peerCertificates?.firstOrNull() as? X509Certificate)
                                ?: trustManager.lastServerCertificate()
                        }
                    }
                        .recoverCatching { throwable ->
                            Timber.w(throwable, "HEAD failed for %s, retry with GET", url)
                            client
                                .newCall(
                                    Request.Builder()
                                        .url(httpUrl)
                                        .get()
                                        .build(),
                                ).execute()
                                .use { response ->
                                    (response.handshake?.peerCertificates?.firstOrNull() as? X509Certificate)
                                        ?: trustManager.lastServerCertificate()
                                }
                        }
                        .onFailure { throwable ->
                            Timber.e(throwable, "Unable to capture certificate for %s", url)
                        }
                        .getOrNull()
                        ?: return@withContext null

                return@withContext CertificateInfo(
                    host = httpUrl.host,
                    subject = certificate.subjectX500Principal.name,
                    issuer = certificate.issuerX500Principal.name,
                    validFrom = certificate.notBefore.toInstant(),
                    validTo = certificate.notAfter.toInstant(),
                    sha256Pin = certificate.sha256Pin(),
                )
            }
    }

private class RecordingTrustManager : X509TrustManager {
    private var certificates: Array<X509Certificate>? = null

    override fun checkClientTrusted(
        chain: Array<out X509Certificate>?,
        authType: String?,
    ) = Unit

    override fun checkServerTrusted(
        chain: Array<X509Certificate>,
        authType: String?,
    ) {
        certificates = chain
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    fun lastServerCertificate(): X509Certificate? = certificates?.firstOrNull()
}

private fun String.toHttpUrlOrNullSafe() = toHttpUrlOrNull()
