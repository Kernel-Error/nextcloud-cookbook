package de.lukasneugebauer.nextcloudcookbook.auth.data.repository

import com.haroldadmin.cnradapter.NetworkResponse
import de.lukasneugebauer.nextcloudcookbook.auth.data.remote.AuthApi
import de.lukasneugebauer.nextcloudcookbook.auth.data.remote.AuthApiFactory
import de.lukasneugebauer.nextcloudcookbook.auth.domain.model.LoginEndpointResult
import de.lukasneugebauer.nextcloudcookbook.auth.domain.model.LoginResult
import de.lukasneugebauer.nextcloudcookbook.auth.domain.repository.AuthRepository
import de.lukasneugebauer.nextcloudcookbook.auth.domain.util.buildLoginEndpointUrl
import de.lukasneugebauer.nextcloudcookbook.core.security.CertificateFetcher
import de.lukasneugebauer.nextcloudcookbook.core.domain.repository.BaseRepository
import de.lukasneugebauer.nextcloudcookbook.core.util.IoDispatcher
import de.lukasneugebauer.nextcloudcookbook.core.util.Resource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class AuthRepositoryImpl(
    private val api: AuthApi,
    private val authApiFactory: AuthApiFactory,
    private val certificateFetcher: CertificateFetcher,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AuthRepository, BaseRepository() {
    override suspend fun getLoginEndpoint(
        baseUrl: String,
        certificatePin: String?,
    ): Resource<LoginEndpointResult> {
        return withContext(ioDispatcher) {
            val url = buildLoginEndpointUrl(baseUrl)

            val authApi = resolveAuthApi(url, certificatePin)

            when (val response = authApi.getLoginEndpoint(url)) {
                is NetworkResponse.Success -> {
                    val result = response.body.toLoginEndpointResult()
                    Resource.Success(result)
                }

                is NetworkResponse.Error -> {
                    handleResponseError(response.error)
                }
            }
        }
    }

    override suspend fun tryLogin(
        url: String,
        token: String,
        certificatePin: String?,
    ): Resource<LoginResult> {
        return withContext(ioDispatcher) {
            val authApi = resolveAuthApi(url, certificatePin)

            return@withContext when (val response = authApi.tryLogin(url = url, token = token)) {
                is NetworkResponse.Success -> {
                    val result = response.body.toLoginResult()
                    Resource.Success(data = result)
                }

                is NetworkResponse.Error -> handleResponseError(response.error)
            }
        }
    }

    override suspend fun fetchServerCertificate(url: String) = certificateFetcher.fetch(url)

    private fun resolveAuthApi(
        url: String,
        certificatePin: String?,
    ): AuthApi {
        if (certificatePin.isNullOrBlank()) return api

        val host = url.toHttpUrlOrNull()?.host ?: return api
        return authApiFactory.create(host, certificatePin)
    }
}
