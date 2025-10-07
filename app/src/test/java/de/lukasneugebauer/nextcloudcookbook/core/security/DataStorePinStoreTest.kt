package de.lukasneugebauer.nextcloudcookbook.core.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataStorePinStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun setPinReturnsStoredValueForNormalizedHosts() = runTest {
        val pinStore: PinStore = DataStorePinStore(context)
        val host = "https://Example.com:443"
        val normalizedHost = "example.com"
        val pin = "sha256/${UUID.randomUUID()}"

        pinStore.setPin(host, pin)

        assertEquals(pin, pinStore.getPin(host))
        assertEquals(pin, pinStore.getPin(normalizedHost))
        assertEquals(pin, pinStore.getPin("HTTPS://$normalizedHost"))
    }

    @Test
    fun removePinClearsOnlyRequestedHost() = runTest {
        val pinStore: PinStore = DataStorePinStore(context)
        val pinA = "sha256/${UUID.randomUUID()}"
        val pinB = "sha256/${UUID.randomUUID()}"
        val hostA = "alpha.example.test"
        val hostB = "beta.example.test"

        pinStore.setPin(hostA, pinA)
        pinStore.setPin(hostB, pinB)

        pinStore.removePin(hostA)

        assertNull(pinStore.getPin(hostA))
        assertEquals(pinB, pinStore.getPin(hostB))
    }

    @Test
    fun pinsPersistAcrossStoreInstances() = runTest {
        val host = "persist.example.test"
        val pin = "sha256/${UUID.randomUUID()}"

        DataStorePinStore(context).setPin(host, pin)

        val newInstance = DataStorePinStore(context)

        assertEquals(pin, newInstance.getPin(host))
    }
}
