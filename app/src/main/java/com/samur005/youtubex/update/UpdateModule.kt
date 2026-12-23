package com.samur005.youtubex.update

import android.content.Context
import com.samur005.youtubex.core.innertube.network.YouTubeHttpClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object UpdateModule {
    @Provides
    @Singleton
    fun provideUpdateManager(
        @ApplicationContext context: Context,
        httpClient: YouTubeHttpClient
    ): UpdateManager = UpdateManager(context, GitHubReleaseClient({ httpClient.client() }), UpdateStore(context))
}
