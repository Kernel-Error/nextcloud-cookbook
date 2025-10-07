package de.lukasneugebauer.nextcloudcookbook.core.security

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CertificateFetcherTest {
    @Test
    fun fetchReturnsCertificateInfoForHttpsHost() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fetcher = CertificateFetcher(dispatcher)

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

            val info = fetcher.fetch(url)

            assertNotNull(info)
            info!!
            assertEquals("localhost", info.host)
            assertEquals(heldCertificate.certificate.subjectX500Principal.name, info.subject)
            assertEquals(heldCertificate.certificate.issuerX500Principal.name, info.issuer)
            assertEquals(heldCertificate.certificate.notBefore.toInstant(), info.validFrom)
            assertEquals(heldCertificate.certificate.notAfter.toInstant(), info.validTo)
            assertEquals(heldCertificate.certificate.sha256Pin(), info.sha256Pin)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun fetchReturnsNullForNonHttpsUrls() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fetcher = CertificateFetcher(dispatcher)

        assertNull(fetcher.fetch("http://example.com"))
    }
}
