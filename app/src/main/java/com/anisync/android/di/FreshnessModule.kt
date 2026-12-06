package com.anisync.android.di

import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.SharedPreferencesFreshnessPersistence
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FreshnessModule {

    /** Keyed by the active account, and 0 before any account exists. */
    @Provides
    @Singleton
    fun provideFreshnessStore(
        persistence: SharedPreferencesFreshnessPersistence,
        accountStore: AccountStore,
    ): FreshnessStore = FreshnessStore(
        persistence = persistence,
        ownerId = { accountStore.activeAccount.value?.id ?: 0 },
    )
}
