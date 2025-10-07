package de.lukasneugebauer.nextcloudcookbook.auth.presentation.login

import android.util.Patterns.WEB_URL
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lukasneugebauer.nextcloudcookbook.R
import de.lukasneugebauer.nextcloudcookbook.auth.domain.repository.AuthRepository
import de.lukasneugebauer.nextcloudcookbook.auth.domain.state.LoginScreenState
import de.lukasneugebauer.nextcloudcookbook.core.data.PreferencesManager
import de.lukasneugebauer.nextcloudcookbook.core.domain.model.NcAccount
import de.lukasneugebauer.nextcloudcookbook.core.domain.repository.AccountRepository
import de.lukasneugebauer.nextcloudcookbook.core.domain.usecase.ClearPreferencesUseCase
import de.lukasneugebauer.nextcloudcookbook.core.util.Resource
import de.lukasneugebauer.nextcloudcookbook.core.util.UiText
import de.lukasneugebauer.nextcloudcookbook.di.ApiProvider
import de.lukasneugebauer.nextcloudcookbook.auth.domain.state.CertificateAction
import de.lukasneugebauer.nextcloudcookbook.auth.domain.state.CertificateDialogState
import de.lukasneugebauer.nextcloudcookbook.auth.domain.util.buildLoginEndpointUrl
import de.lukasneugebauer.nextcloudcookbook.core.security.PinStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class LoginViewModel
    @Inject
    constructor(
        private val accountRepository: AccountRepository,
        private val authRepository: AuthRepository,
        private val apiProvider: ApiProvider,
        private val pinStore: PinStore,
        private val clearPreferencesUseCase: ClearPreferencesUseCase,
        private val preferencesManager: PreferencesManager,
    ) : ViewModel() {
        private var pollLoginServerIsActive = false

        private val _uiState = MutableStateFlow(LoginScreenState())
        val uiState: StateFlow<LoginScreenState> = _uiState

        init {
            viewModelScope.launch {
                combine(
                    accountRepository.getAccount(),
                    apiProvider.ncCookbookApiFlow,
                ) { account, api -> Pair(account, api) }
                    .distinctUntilChanged()
                    .collect { (account, api) ->
                        when {
                            api == null -> Unit

                            account is Resource.Error -> _uiState.update { it.copy(authorized = false) }

                            account is Resource.Success -> {
                                val userMetadata = accountRepository.getUserMetadata()
                                if (userMetadata is Resource.Error) {
                                    clearPreferencesUseCase()
                                    onHideWebView()
                                    _uiState.update {
                                        it.copy(authorized = false, urlError = userMetadata.message)
                                    }
                                } else {
                                    _uiState.update { it.copy(authorized = true) }
                                }
                            }
                        }
                    }
            }
        }

        fun getLoginEndpoint(url: String) {
            if (!isValidUrl(url)) return

            requestLoginEndpoint(url, certificatePin = null)
        }

        private fun requestLoginEndpoint(
            baseUrl: String,
            certificatePin: String?,
        ) {
            viewModelScope.launch {
                val effectivePin =
                    if (preferencesManager.allowSelfSignedCertificates()) {
                        certificatePin ?: pinStore.getPin(baseUrl)
                    } else {
                        null
                    }

                when (val result = authRepository.getLoginEndpoint(baseUrl, effectivePin)) {
                    is Resource.Success -> {
                        result.data?.loginUrl?.let { webViewUrl ->
                            Timber.v("Open web view with url $webViewUrl")
                            _uiState.value = _uiState.value.copy(webViewUrl = webViewUrl)
                            pollLoginServerIsActive = true
                            pollLoginServer(result.data.pollUrl, result.data.token, effectivePin)
                        } ?: run {
                            _uiState.update { it.copy(urlError = UiText.StringResource(R.string.error_no_login_url)) }
                        }
                    }

                    is Resource.Error -> {
                        if (result.message is UiText.StringResource &&
                            result.message.resId == R.string.error_ssl_handshake
                        ) {
                            val finalUrl = buildLoginEndpointUrl(baseUrl)
                            handleCertificateError(
                                url = finalUrl,
                                fallbackMessage = result.message,
                                action = CertificateAction.GetLoginEndpoint(baseUrl),
                            )
                        } else {
                            _uiState.update { it.copy(urlError = result.message) }
                        }
                    }
                }
            }
        }

        fun tryManualLogin(
            username: String,
            password: String,
            url: String,
        ) {
            if (!isValidUsername(username)) return
            if (!isValidPassword(password)) return
            if (!isValidUrl(url)) return

            val ncAccount =
                NcAccount(
                    name = "",
                    username = username,
                    token = password,
                    url = url.removeSuffix("/"),
                )
            viewModelScope.launch {
                preferencesManager.updateNextcloudAccount(ncAccount)
                apiProvider.initApi()
            }
        }

        fun onHideWebView() {
            pollLoginServerIsActive = false
            _uiState.update { it.copy(webViewUrl = null) }
        }

        fun clearErrors() {
            _uiState.value =
                _uiState.value.copy(
                    usernameError = null,
                    passwordError = null,
                    urlError = null,
                )
        }

        fun onCertificateDialogDismiss() {
            val fallback = _uiState.value.certificateDialog?.fallbackMessage
            _uiState.update {
                it.copy(
                    certificateDialog = null,
                    urlError = fallback ?: it.urlError,
                )
            }
        }

        fun onCertificateTrustConfirmed() {
            val dialogState = _uiState.value.certificateDialog ?: return

            viewModelScope.launch {
                pinStore.setPin(dialogState.info.host, dialogState.info.sha256Pin)

                _uiState.update { it.copy(certificateDialog = null, urlError = null) }

                when (val action = dialogState.action) {
                    is CertificateAction.GetLoginEndpoint -> requestLoginEndpoint(action.baseUrl, dialogState.info.sha256Pin)
                    is CertificateAction.TryLogin -> {
                        pollLoginServerIsActive = true
                        pollLoginServer(action.url, action.token, dialogState.info.sha256Pin)
                    }
                }
            }
        }

        private suspend fun pollLoginServer(
            url: String,
            token: String,
            certificatePin: String?,
        ) {
            val effectivePin =
                if (preferencesManager.allowSelfSignedCertificates()) {
                    certificatePin ?: pinStore.getPin(url)
                } else {
                    null
                }

            when (val result = authRepository.tryLogin(url, token, effectivePin)) {
                is Resource.Success -> {
                    preferencesManager.updateNextcloudAccount(result.data?.ncAccount!!)
                    apiProvider.initApi()
                }

                is Resource.Error -> {
                    if (result.message is UiText.StringResource &&
                        result.message.resId == R.string.error_ssl_handshake
                    ) {
                        pollLoginServerIsActive = false
                        handleCertificateError(
                            url = url,
                            fallbackMessage = result.message,
                            action = CertificateAction.TryLogin(url, token),
                        )
                    } else {
                        delay(POLL_DELAY)
                        if (pollLoginServerIsActive) {
                            pollLoginServer(url, token, effectivePin)
                        }
                    }
                }
            }
        }

        private fun handleCertificateError(
            url: String,
            fallbackMessage: UiText?,
            action: CertificateAction,
        ) {
            if (!preferencesManager.allowSelfSignedCertificates()) {
                _uiState.update { it.copy(urlError = fallbackMessage) }
                return
            }

            if (_uiState.value.certificateDialog != null) return

            viewModelScope.launch {
                val certificate = authRepository.fetchServerCertificate(url)
                if (certificate == null) {
                    _uiState.update { it.copy(urlError = fallbackMessage) }
                    return@launch
                }

                val existingPin = pinStore.getPin(certificate.host)

                _uiState.update {
                    it.copy(
                        certificateDialog =
                            CertificateDialogState(
                                info = certificate,
                                previousPin = existingPin,
                                action = action,
                                fallbackMessage = fallbackMessage,
                            ),
                    )
                }
            }
        }

        private fun isValidUsername(username: String): Boolean {
            if (username.isBlank()) {
                _uiState.value =
                    _uiState.value.copy(usernameError = UiText.StringResource(R.string.error_empty_username))
                return false
            }

            return true
        }

        private fun isValidPassword(password: String): Boolean {
            if (password.isBlank()) {
                _uiState.value =
                    _uiState.value.copy(passwordError = UiText.StringResource(R.string.error_empty_password))
                return false
            }

            return true
        }

        private fun isValidUrl(url: String): Boolean {
            if (url.isBlank()) {
                _uiState.value =
                    _uiState.value.copy(urlError = UiText.StringResource(R.string.error_empty_url))
                return false
            }

            if (!url.lowercase().startsWith("http://") && !url.lowercase().startsWith("https://")) {
                _uiState.value =
                    _uiState.value.copy(urlError = UiText.StringResource(R.string.error_invalid_protocol))
                return false
            }

            if (!WEB_URL.matcher(url).matches()) {
                _uiState.value =
                    _uiState.value.copy(urlError = UiText.StringResource(R.string.error_invalid_url))
                return false
            }

            return true
        }

        companion object {
            const val POLL_DELAY = 5_000L
        }
    }
