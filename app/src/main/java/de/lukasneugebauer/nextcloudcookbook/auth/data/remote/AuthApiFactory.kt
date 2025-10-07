package de.lukasneugebauer.nextcloudcookbook.auth.data.remote

import com.google.gson.GsonBuilder
import com.haroldadmin.cnradapter.NetworkResponseAdapterFactory
import de.lukasneugebauer.nextcloudcookbook.core.data.remote.NetworkInterceptor
import de.lukasneugebauer.nextcloudcookbook.core.security.normalizeHostForPinning
import de.lukasneugebauer.nextcloudcookbook.core.security.withHostPin
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Inject
import javax.inject.Singleton

private const val DEFAULT_BASE_URL = "http://localhost/"

@Singleton
class AuthApiFactory
    @Inject
    constructor(
        private val httpLoggingInterceptor: HttpLoggingInterceptor,
        private val userAgentInterceptor: UserAgentInterceptor,
    ) {
        private val gson = GsonBuilder().create()

        fun create(
            host: String,
            certificatePin: String?,
        ): AuthApi {
            val baseClient =
                OkHttpClient.Builder()
                    .addInterceptor(httpLoggingInterceptor)
                    .addInterceptor(userAgentInterceptor)
                    .addNetworkInterceptor(NetworkInterceptor())
                    .build()

            val normalizedHost = normalizeHostForPinning(host)
            val client = baseClient.withHostPin(normalizedHost, certificatePin)

            return Retrofit.Builder()
                .baseUrl(DEFAULT_BASE_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .addCallAdapterFactory(NetworkResponseAdapterFactory())
                .build()
                .create(AuthApi::class.java)
        }
    }
