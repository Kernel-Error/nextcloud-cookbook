package de.lukasneugebauer.nextcloudcookbook.auth.presentation.login

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.datastore.preferences.core.edit
import de.lukasneugebauer.nextcloudcookbook.R
import de.lukasneugebauer.nextcloudcookbook.auth.domain.model.LoginEndpointResult
import de.lukasneugebauer.nextcloudcookbook.auth.domain.model.LoginResult
import de.lukasneugebauer.nextcloudcookbook.auth.domain.repository.AuthRepository
import de.lukasneugebauer.nextcloudcookbook.auth.domain.state.CertificateAction
import de.lukasneugebauer.nextcloudcookbook.core.data.PreferencesManager
import de.lukasneugebauer.nextcloudcookbook.core.data.dataStore54
import de.lukasneugebauer.nextcloudcookbook.core.domain.model.NcAccount
import de.lukasneugebauer.nextcloudcookbook.core.domain.repository.AccountRepository
import de.lukasneugebauer.nextcloudcookbook.core.domain.usecase.ClearPreferencesUseCase
import de.lukasneugebauer.nextcloudcookbook.core.security.CertificateInfo
import de.lukasneugebauer.nextcloudcookbook.core.security.PinStore
import de.lukasneugebauer.nextcloudcookbook.core.security.normalizeHostForPinning
import de.lukasneugebauer.nextcloudcookbook.core.util.Resource
import de.lukasneugebauer.nextcloudcookbook.core.util.UiText
import de.lukasneugebauer.nextcloudcookbook.di.ApiProvider
import de.lukasneugebauer.nextcloudcookbook.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LoginViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var context: Context
    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var preferencesManager: PreferencesManager
    private lateinit var accountRepository: FakeAccountRepository
    private lateinit var authRepository: FakeAuthRepository
    private lateinit var pinStore: FakePinStore
    private lateinit var apiProvider: ApiProvider
    private lateinit var clearPreferencesUseCase: ClearPreferencesUseCase
    private lateinit var applicationScope: TestScope
    private lateinit var viewModel: LoginViewModel

    @Before
    fun setUp() = runTest(mainDispatcherRule.dispatcher.scheduler) {
        context = ApplicationProvider.getApplicationContext()
        sharedPreferences = context.getSharedPreferences("test-${UUID.randomUUID()}", Context.MODE_PRIVATE)
        sharedPreferences.edit().clear().commit()
        context.dataStore54.edit { it.clear() }

        preferencesManager = PreferencesManager(context, sharedPreferences)
        accountRepository = FakeAccountRepository()
        authRepository = FakeAuthRepository()
        pinStore = FakePinStore()
        applicationScope = TestScope(mainDispatcherRule.dispatcher)
        apiProvider = ApiProvider(applicationScope, HttpLoggingInterceptor(), pinStore, preferencesManager)
        clearPreferencesUseCase = ClearPreferencesUseCase(preferencesManager)
        viewModel =
            LoginViewModel(
                accountRepository = accountRepository,
                authRepository = authRepository,
                apiProvider = apiProvider,
                pinStore = pinStore,
                clearPreferencesUseCase = clearPreferencesUseCase,
                preferencesManager = preferencesManager,
            )

        runCurrent()
    }

    @After
    fun tearDown() {
        applicationScope.cancel()
    }

    @Test
    fun certificateDialogShownOnSslHandshakeError() = runTest(mainDispatcherRule.dispatcher.scheduler) {
        preferencesManager.setAllowSelfSignedCertificates(true)
        val certificate = testCertificate()
        authRepository.certificateInfo = certificate
        authRepository.getLoginEndpointHandler = { baseUrl, certificatePin ->
            assertNull(certificatePin)
            Resource.Error(UiText.StringResource(R.string.error_ssl_handshake))
        }

        viewModel.getLoginEndpoint("https://example.com")
        runCurrent()

        val state = viewModel.uiState.value
        assertNotNull(state.certificateDialog)
        val dialog = state.certificateDialog!!
        assertEquals(certificate, dialog.info)
        assertNull(dialog.previousPin)
        assertTrue(dialog.action is CertificateAction.GetLoginEndpoint)
        assertEquals(listOf("https://example.com"), authRepository.getLoginEndpointCalls.map { it.baseUrl })
        assertEquals(listOf("https://example.com/index.php/login/v2"), authRepository.fetchServerCertificateCalls)
    }

    @Test
    fun dismissingCertificateDialogRestoresFallbackMessage() = runTest(mainDispatcherRule.dispatcher.scheduler) {
        preferencesManager.setAllowSelfSignedCertificates(true)
        val certificate = testCertificate()
        authRepository.certificateInfo = certificate
        val handshakeError = UiText.StringResource(R.string.error_ssl_handshake)
        authRepository.getLoginEndpointHandler = { _, _ -> Resource.Error(handshakeError) }

        viewModel.getLoginEndpoint("https://example.com")
        runCurrent()

        viewModel.onCertificateDialogDismiss()
        runCurrent()

        val state = viewModel.uiState.value
        assertNull(state.certificateDialog)
        assertEquals(handshakeError, state.urlError)
    }

    @Test
    fun trustingCertificateRetriesLoginEndpointWithStoredPin() = runTest(mainDispatcherRule.dispatcher.scheduler) {
        preferencesManager.setAllowSelfSignedCertificates(true)
        val certificate = testCertificate()
        val expectedPin = certificate.sha256Pin
        authRepository.certificateInfo = certificate
        val loginEndpointResult =
            LoginEndpointResult(
                token = "token",
                pollUrl = "https://example.com/poll",
                loginUrl = Uri.parse("https://example.com/login"),
            )
        authRepository.getLoginEndpointHandler = { _, certificatePin ->
            if (certificatePin == null) {
                Resource.Error(UiText.StringResource(R.string.error_ssl_handshake))
            } else {
                Resource.Success(loginEndpointResult)
            }
        }
        authRepository.tryLoginHandler = { _, _, _ -> Resource.Success(LoginResult(testAccount())) }

        viewModel.getLoginEndpoint("https://example.com")
        runCurrent()

        viewModel.onCertificateTrustConfirmed()
        runCurrent()

        val state = viewModel.uiState.value
        assertNull(state.certificateDialog)
        assertEquals(loginEndpointResult.loginUrl, state.webViewUrl)
        assertEquals(listOf(null, expectedPin), authRepository.getLoginEndpointCalls.map { it.certificatePin })
        assertEquals(expectedPin, pinStore.getPin(certificate.host))
    }

    @Test
    fun retryLogicUsesStoredPinForTryLogin() = runTest(mainDispatcherRule.dispatcher.scheduler) {
        preferencesManager.setAllowSelfSignedCertificates(true)
        val certificate = testCertificate()
        val expectedPin = certificate.sha256Pin
        authRepository.certificateInfo = certificate
        val loginEndpointResult =
            LoginEndpointResult(
                token = "token",
                pollUrl = "https://example.com/poll",
                loginUrl = Uri.parse("https://example.com/login"),
            )
        authRepository.getLoginEndpointHandler = { _, _ -> Resource.Success(loginEndpointResult) }
        authRepository.tryLoginHandler = { _, _, certificatePin ->
            if (certificatePin == null) {
                Resource.Error(UiText.StringResource(R.string.error_ssl_handshake))
            } else {
                Resource.Success(LoginResult(testAccount()))
            }
        }

        viewModel.getLoginEndpoint("https://example.com")
        runCurrent()

        val initialDialog = viewModel.uiState.value.certificateDialog
        assertNotNull(initialDialog)
        assertTrue(initialDialog!!.action is CertificateAction.TryLogin)

        viewModel.onCertificateTrustConfirmed()
        runCurrent()

        assertEquals(listOf(null, expectedPin), authRepository.tryLoginCalls.map { it.certificatePin })
        assertEquals(expectedPin, pinStore.getPin(certificate.host))
    }

    private fun testCertificate() =
        CertificateInfo(
            host = "example.com",
            subject = "CN=example.com",
            issuer = "CN=Example CA",
            validFrom = java.time.Instant.EPOCH,
            validTo = java.time.Instant.EPOCH.plusSeconds(60),
            sha256Pin = "sha256/test-pin",
        )

    private fun testAccount() = NcAccount(name = "", username = "user", token = "token", url = "https://example.com")

    private class FakeAccountRepository : AccountRepository {
        private val flow = MutableStateFlow<Resource<NcAccount>>(Resource.Error(UiText.DynamicString("no account")))

        override suspend fun getCapabilities() = throw NotImplementedError("Not used")

        override suspend fun getUserMetadata() = throw NotImplementedError("Not used")

        override fun getAccount(): Flow<Resource<NcAccount>> = flow

        override suspend fun getCookbookVersion() = throw NotImplementedError("Not used")
    }

    private class FakeAuthRepository : AuthRepository {
        data class GetLoginEndpointCall(val baseUrl: String, val certificatePin: String?)
        data class TryLoginCall(val url: String, val token: String, val certificatePin: String?)

        val getLoginEndpointCalls = mutableListOf<GetLoginEndpointCall>()
        val tryLoginCalls = mutableListOf<TryLoginCall>()
        val fetchServerCertificateCalls = mutableListOf<String>()

        var getLoginEndpointHandler: suspend (String, String?) -> Resource<LoginEndpointResult> = { _, _ ->
            Resource.Error(UiText.DynamicString("not implemented"))
        }
        var tryLoginHandler: suspend (String, String, String?) -> Resource<LoginResult> = { _, _, _ ->
            Resource.Error(UiText.DynamicString("not implemented"))
        }
        var certificateInfo: CertificateInfo? = null

        override suspend fun getLoginEndpoint(
            baseUrl: String,
            certificatePin: String?,
        ): Resource<LoginEndpointResult> {
            getLoginEndpointCalls += GetLoginEndpointCall(baseUrl, certificatePin)
            return getLoginEndpointHandler(baseUrl, certificatePin)
        }

        override suspend fun tryLogin(
            url: String,
            token: String,
            certificatePin: String?,
        ): Resource<LoginResult> {
            tryLoginCalls += TryLoginCall(url, token, certificatePin)
            return tryLoginHandler(url, token, certificatePin)
        }

        override suspend fun fetchServerCertificate(url: String): CertificateInfo? {
            fetchServerCertificateCalls += url
            return certificateInfo
        }
    }

    private class FakePinStore : PinStore {
        private val pins = mutableMapOf<String, String>()

        override suspend fun getPin(host: String): String? = pins[normalizeHostForPinning(host)]

        override suspend fun setPin(
            host: String,
            pin: String,
        ) {
            pins[normalizeHostForPinning(host)] = pin
        }

        override suspend fun removePin(host: String) {
            pins.remove(normalizeHostForPinning(host))
        }
    }
}
