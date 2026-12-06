package com.anisync.android.di

import com.anisync.android.data.AuthRepository
import com.anisync.android.data.network.NeighbourSpend
import com.anisync.android.data.network.RateLimitGate
import com.anisync.android.data.network.RateLimitMonitor
import com.anisync.android.data.network.LedgerPersistence
import com.anisync.android.data.network.RateLimitPersistence
import com.anisync.android.data.network.RequestLedger
import com.anisync.android.data.network.RetryPolicy
import com.anisync.android.data.network.SessionTokens
import com.anisync.android.data.network.SharedPreferencesLedgerPersistence
import com.anisync.android.data.network.SharedPreferencesRateLimitPersistence
import com.anisync.android.data.util.Clock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Collaborators for the AniList rate limiter, kept apart from the Apollo client wiring. */
@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {

    @Binds
    abstract fun bindSessionTokens(impl: AuthRepository): SessionTokens

    @Binds
    @Singleton
    abstract fun bindRateLimitPersistence(
        impl: SharedPreferencesRateLimitPersistence,
    ): RateLimitPersistence

    @Binds
    @Singleton
    abstract fun bindLedgerPersistence(
        impl: SharedPreferencesLedgerPersistence,
    ): LedgerPersistence

    companion object {
        /** Monotonic, so the gate is unaffected by the user changing the device clock. */
        @Provides
        @Singleton
        fun provideClock(): Clock = Clock.System

        @Provides
        @Singleton
        fun provideRetryPolicy(): RetryPolicy = RetryPolicy()

        @Provides
        @Singleton
        fun provideRateLimitGate(
            clock: Clock,
            monitor: RateLimitMonitor,
            persistence: RateLimitPersistence,
            ledger: RequestLedger,
        ): RateLimitGate = RateLimitGate(
            clock,
            monitor,
            persistence,
            neighbours = NeighbourSpend(ledger::unexplainedUnits),
        )

        @Provides
        @Singleton
        fun provideRequestLedger(
            clock: Clock,
            persistence: LedgerPersistence,
        ): RequestLedger = RequestLedger(clock, persistence = persistence)
    }
}
