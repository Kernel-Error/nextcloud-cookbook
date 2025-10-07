package de.lukasneugebauer.nextcloudcookbook.auth.data.repository

import de.lukasneugebauer.nextcloudcookbook.auth.data.remote.AuthApi
import de.lukasneugebauer.nextcloudcookbook.auth.data.remote.AuthApiFactory
import de.lukasneugebauer.nextcloudcookbook.auth.data.remote.UserAgentInterceptor
import de.lukasneugebauer.nextcloudcookbook.core.security.CertificateFetcher
import de.lukasneugebauer.nextcloudcookbook.core.security.sha256Pin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuthRepositoryImplTest {
    private val defaultApi = RecordingAuthApi()
    private val loggingInterceptor = HttpLoggingInterceptor()
    private val userAgentInterceptor = UserAgentInterceptor()
    private val authApiFactory = AuthApiFactory(loggingInterceptor, userAgentInterceptor)

    @Test
    fun resolveAuthApiReturnsDefaultWhenPinMissing() {
        val dispatcher = StandardTestDispatcher()
        val repository = createRepository(dispatcher)
        val method = repository.javaClass.getDeclaredMethod("resolveAuthApi", String::class.java, String::class.java)
        method.isAccessible = true

        val url = "https://example.com/index.php/login/v2"

        val resultNull = method.invoke(repository, url, null) as AuthApi
        val resultBlank = method.invoke(repository, url, "") as AuthApi
        val resultInvalidUrl = method.invoke(repository, "not a url", "sha256/pin") as AuthApi

        assertSame(defaultApi, resultNull)
        assertSame(defaultApi, resultBlank)
        assertSame(defaultApi, resultInvalidUrl)
    }

    @Test
    fun resolveAuthApiReturnsPinnedInstanceWhenPinProvided() {
        val dispatcher = StandardTestDispatcher()
        val repository = createRepository(dispatcher)
        val method = repository.javaClass.getDeclaredMethod("resolveAuthApi", String::class.java, String::class.java)
        method.isAccessible = true

        val url = "https://EXAMPLE.com/index.php/login/v2"
        val expectedPin = "sha256/dGVzdFBpbg=="

        val result = method.invoke(repository, url, expectedPin) as AuthApi

        assertNotSame(defaultApi, result)
        assertPinnedClient(result, host = "example.com", expectedPin = expectedPin)
    }

    @Test
    fun fetchServerCertificateDelegatesToFetcher() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fetcher = CertificateFetcher(dispatcher)
        val repository = createRepository(dispatcher, fetcher)

        val heldCertificate = HeldCertificate.Builder().commonName("localhost").build()
        val serverCertificates =
            HandshakeCertificates.Builder()
                .heldCertificate(heldCertificate)
                .build()

        val server = MockWebServer()
        server.useHttps(serverCertificates.sslSocketFactory(), false)
        server.enqueue(MockResponse().setResponseCode(200))
        server.start()

        try {
            val url = server.url("/").toString()

            val repositoryResult = repository.fetchServerCertificate(url)

            assertNotNull(repositoryResult)
            val result = repositoryResult!!
            assertEquals("localhost", result.host)
            val certificate = heldCertificate.certificate
            assertEquals(certificate.subjectX500Principal.name, result.subject)
            assertEquals(certificate.issuerX500Principal.name, result.issuer)
            assertEquals(certificate.notBefore.toInstant(), result.validFrom)
            assertEquals(certificate.notAfter.toInstant(), result.validTo)
            assertEquals(certificate.sha256Pin(), result.sha256Pin)
        } finally {
            server.shutdown()
        }
    }

    private fun createRepository(
        dispatcher: TestDispatcher,
        fetcher: CertificateFetcher = CertificateFetcher(dispatcher),
    ): AuthRepositoryImpl =
        AuthRepositoryImpl(
            api = defaultApi,
            authApiFactory = authApiFactory,
            certificateFetcher = fetcher,
            ioDispatcher = dispatcher,
        )

    private fun assertPinnedClient(
        api: AuthApi,
        host: String,
        expectedPin: String,
    ) {
        val handler = Proxy.getInvocationHandler(api)
        val retrofitField =
            handler.javaClass.declaredFields
                .firstOrNull { Retrofit::class.java.isAssignableFrom(it.type) }
                ?: throw NoSuchFieldException("Retrofit reference not found on ${handler.javaClass}")
        retrofitField.isAccessible = true
        val retrofit = retrofitField.get(handler) as Retrofit
        val client = retrofit.callFactory() as OkHttpClient
        val pins = client.certificatePinner.pins

        assertTrue(
            pins.any { pin ->
                pin.pattern == host &&
                    "${pin.hashAlgorithm}/${pin.hash.base64()}" == expectedPin
            },
        )
    }

    private class RecordingAuthApi : AuthApi {
        override suspend fun getLoginEndpoint(url: String) = throw NotImplementedError("Not used in tests")

        override suspend fun tryLogin(
            url: String,
            token: String,
        ) = throw NotImplementedError("Not used in tests")
    }
}
