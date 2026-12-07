package com.anisync.android.data

import com.anisync.android.data.account.Account
import com.anisync.android.data.account.AccountManager
import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.account.RefusalCheck
import com.anisync.android.data.account.SessionExpiry
import com.anisync.android.data.account.expireSession
import com.anisync.android.data.account.fallbackFor
import dagger.Lazy
import com.anisync.android.data.network.SessionTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Auth facade over [AccountStore]. Kept as the single dependency for the auth/session surface
 * ([com.anisync.android.di.AuthorizationInterceptor], the notification worker, [com.anisync.android.MainActivity])
 * so those call sites are unaffected by multi-account support.
 *
 * Depends on [AccountStore] alone at construction, to stay out of the ApolloClient →
 * AuthorizationInterceptor → AuthRepository cycle. Account mutations that need the network or cache
 * clearing live in [AccountManager], which an expired session reaches through [Lazy] for that reason.
 */
@Singleton
class AuthRepository @Inject constructor(
    private val accountStore: AccountStore,
    private val accountManager: Lazy<AccountManager>,
    private val refusalCheck: RefusalCheck,
) : SessionTokens {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Accounts whose refusal is being checked, so the requests failing alongside start no second check. */
    private val checking = ConcurrentHashMap.newKeySet<Int>()

    /** True whenever there is an active account. Drives the Login ↔ Main swap in MainActivity. */
    val isLoggedIn: Flow<Boolean> = accountStore.activeAccount.map { it != null }

    /**
     * Emitted when the API refuses the active account's token (expired or revoked). The UI shows a
     * "session expired" dialog naming the account, and the account it moved to when there was one.
     */
    private val _sessionExpired = MutableSharedFlow<SessionExpiry>(extraBufferCapacity = 1)
    val sessionExpired: SharedFlow<SessionExpiry> = _sessionExpired.asSharedFlow()

    /** Active account's bearer token, or null when logged out. Read per-request by the interceptor. */
    override fun getToken(): String? = accountStore.activeToken()

    /**
     * Called by the interceptor when the active token is refused. Once [refusedForGood] agrees, marks
     * **only that** account expired and moves to another signed-in account, or to sign in when there
     * is none, then emits the session-expired event.
     */
    override fun onSessionExpired() {
        val refused = accountStore.activeAccount.value ?: return
        if (refused.expiresAt == Account.REFUSED_AT || !checking.add(refused.id)) return
        scope.launch {
            try {
                if (!refusedForGood(refused)) return@launch
                val active = accountStore.activeAccount.value
                if (active?.id != refused.id) {
                    // Switched away while the check ran, so only the flag is left to set.
                    accountStore.markExpired(refused.id)
                    return@launch
                }
                val expiry = expireSession(
                    active = active,
                    accounts = accountStore.accounts.value,
                    markExpired = accountStore::markExpired,
                    switchTo = { accountManager.get().switch(it) },
                ) ?: return@launch
                _sessionExpired.tryEmit(expiry)
            } finally {
                checking.remove(refused.id)
            }
        }
    }

    /**
     * Whether AniList refuses [account]'s token for good: it keeps refusing it for a minute, and
     * another signed-in account is not refused at that moment too, which would make it AniList's
     * trouble rather than the token's.
     */
    suspend fun refusedForGood(account: Account): Boolean {
        val token = accountStore.tokenFor(account.id) ?: return false
        if (!refusalCheck.confirms(token)) return false
        val other = fallbackFor(account, accountStore.accounts.value)?.let { accountStore.tokenFor(it.id) }
        return other == null || !refusalCheck.confirms(other, RefusalCheck.NOW)
    }
}
