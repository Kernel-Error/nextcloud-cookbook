package de.lukasneugebauer.nextcloudcookbook.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.lukasneugebauer.nextcloudcookbook.auth.data.remote.AuthApi
import de.lukasneugebauer.nextcloudcookbook.auth.data.remote.AuthApiFactory
import de.lukasneugebauer.nextcloudcookbook.auth.data.repository.AuthRepositoryImpl
import de.lukasneugebauer.nextcloudcookbook.auth.domain.repository.AuthRepository
import de.lukasneugebauer.nextcloudcookbook.core.security.CertificateFetcher
import de.lukasneugebauer.nextcloudcookbook.core.util.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AuthModule {
    @Provides
    @Singleton
    fun provideAuthApi(
        authApiFactory: AuthApiFactory,
    ): AuthApi = authApiFactory.create(host = "localhost", certificatePin = null)

    @Provides
    @Singleton
    fun provideAuthRepository(
        authApi: AuthApi,
        authApiFactory: AuthApiFactory,
        certificateFetcher: CertificateFetcher,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): AuthRepository = AuthRepositoryImpl(authApi, authApiFactory, certificateFetcher, ioDispatcher)
}
