@file:Suppress("DEPRECATION")

package com.anisync.android.data.account

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth for signed-in accounts and which one is active.
 *
 * Storage split:
 *  - Tokens live in EncryptedSharedPreferences (`auth_prefs`), one key per account
 *    (`auth_token_<id>`). Secrets stay encrypted and are decrypted asynchronously on IO so cold
 *    start never blocks the main thread on Keystore binder calls.
 *  - Metadata (id, name, avatar, expiry) and the active id live in a plain prefs file
 *    (`anisync_accounts`) as JSON, loaded synchronously in `init` so the UI and account-scoped
 *    Room queries know the active owner on frame 0 without waiting on Keystore.
 *
 * Pure persistence with no network, Apollo, or Room dependencies so [AuthRepository] stays free
 * of DI cycles. Network and cache orchestration lives in [AccountManager].
 */
@Singleton
class AccountStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val metaPrefs: SharedPreferences =
        context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val stateLock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Holds decrypted OAuth tokens in memory, hydrated off the main thread by [secureFuture].
    private val tokens = ConcurrentHashMap<Int, String>()
    private val secureFuture = CompletableFuture<SharedPreferences>()

    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    private val _activeAccount = MutableStateFlow<Account?>(null)
    val activeAccount: StateFlow<Account?> = _activeAccount.asStateFlow()

    @Volatile
    private var activeId: Int? = null

    init {
        loadMetadataSync()
        ioScope.launch {
            val prefs = createSecurePrefs()
            hydrateTokens(prefs)
            secureFuture.complete(prefs)
        }
    }

    /** Blocking token read for background network/worker callers (awaits Keystore load if still in flight). */
    fun tokenFor(id: Int): String? {
        tokens[id]?.let { if (it.isNotEmpty()) return it }
        secureFuture.join()
        return tokens[id]?.takeIf { it.isNotEmpty() }
    }

    /** Synchronous active-token read for [AuthorizationInterceptor] (always runs off main thread). */
    fun activeToken(): String? = activeId?.let(::tokenFor)

    /** The active account's id, or -1 with none signed in, which owns nothing. */
    fun activeOwnerId(): Int = _activeAccount.value?.id ?: -1

    /**
     * Inserts a new account or replaces an existing one with the same id (re-auth). Does not change
     * which account is active, callers switch explicitly via [switchTo].
     */
    fun addOrReplace(account: Account) {
        val prefs = secureFuture.join()
        synchronized(stateLock) {
            tokens[account.id] = account.token
            prefs.edit().putString(tokenKey(account.id), account.token).apply()
            val stored = account.copy(token = "")
            val list = _accounts.value.toMutableList()
            val idx = list.indexOfFirst { it.id == stored.id }
            if (idx >= 0) list[idx] = stored else list.add(stored)
            _accounts.value = list
            persistMeta()
            recompute()
        }
    }

    /** Sets the active account. `null` means "no active account" (drops to login/picker). */
    fun switchTo(id: Int?) {
        synchronized(stateLock) {
            if (id != null && _accounts.value.none { it.id == id }) return
            activeId = id
            metaPrefs.edit().putInt(KEY_ACTIVE_ID, id ?: NO_ACTIVE).apply()
            recompute()
        }
    }

    /**
     * Removes an account and its token. Refuses to remove the active account, the caller must
     * [switchTo] another (or `null`) first so the app never ends up active on a deleted account.
     */
    fun remove(id: Int) {
        val prefs = secureFuture.join()
        synchronized(stateLock) {
            if (id == activeId) return
            tokens.remove(id)
            prefs.edit().remove(tokenKey(id)).apply()
            _accounts.value = _accounts.value.filterNot { it.id == id }
            persistMeta()
        }
    }

    /** Marks the active account's token expired and clears the active slot (used on HTTP 401). */
    fun markActiveExpired() {
        val active = _activeAccount.value ?: return
        markExpired(active.id)
    }

    /**
     * Marks a specific account's token expired. If it is the active account, also clears the active
     * slot (drops to login/picker) unless [keepActive], for a caller that switches to another
     * account next. A non-active account is just flagged while the active session stays untouched.
     */
    fun markExpired(id: Int, keepActive: Boolean = false) {
        synchronized(stateLock) {
            val account = _accounts.value.firstOrNull { it.id == id } ?: return
            replaceByIdLocked(account.copy(expiresAt = Account.REFUSED_AT))
            if (id == activeId && !keepActive) {
                activeId = null
                metaPrefs.edit().putInt(KEY_ACTIVE_ID, NO_ACTIVE).apply()
                recompute()
            }
        }
    }

    /** Updates the cached name/avatar of the active account (e.g. after an Edit Profile save). */
    fun updateActiveDetails(name: String, avatarUrl: String?) {
        synchronized(stateLock) {
            val active = _activeAccount.value ?: return
            if (active.name == name && active.avatarUrl == avatarUrl) return
            replaceByIdLocked(active.copy(name = name, avatarUrl = avatarUrl))
        }
    }

    /**
     * Promotes the migrated provisional account (id [Account.PROVISIONAL_ID]) to its real identity,
     * re-keying the stored token from the placeholder id to the real one.
     */
    fun reconcileProvisional(real: Account) {
        val prefs = secureFuture.join()
        synchronized(stateLock) {
            val active = _activeAccount.value ?: return
            if (!active.isProvisional) return
            tokens.remove(Account.PROVISIONAL_ID)
            tokens[real.id] = real.token
            prefs.edit()
                .remove(tokenKey(Account.PROVISIONAL_ID))
                .putString(tokenKey(real.id), real.token)
                .apply()
            val stored = real.copy(token = "")
            val list = _accounts.value
                .filterNot { it.id == Account.PROVISIONAL_ID || it.id == stored.id }
                .toMutableList()
            list.add(stored)
            _accounts.value = list
            activeId = stored.id
            metaPrefs.edit().putInt(KEY_ACTIVE_ID, stored.id).apply()
            persistMeta()
            recompute()
        }
    }

    private fun replaceByIdLocked(updated: Account) {
        val stored = updated.copy(token = "")
        _accounts.value = _accounts.value.map { if (it.id == stored.id) stored else it }
        persistMeta()
        recompute()
    }

    private fun recompute() {
        _activeAccount.value = _accounts.value.firstOrNull { it.id == activeId }
    }

    private fun persistMeta() {
        val metas = _accounts.value.map { AccountMeta(it.id, it.name, it.avatarUrl, it.expiresAt) }
        metaPrefs.edit().putString(KEY_ACCOUNTS, json.encodeToString(metas)).apply()
    }

    private fun loadMetadataSync() {
        val metasJson = metaPrefs.getString(KEY_ACCOUNTS, null)
        val metas = if (metasJson != null) {
            runCatching { json.decodeFromString<List<AccountMeta>>(metasJson) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val loaded = metas.map { m -> Account(m.id, m.name, m.avatarUrl, m.expiresAt, token = "") }
        _accounts.value = loaded

        val storedActive = metaPrefs.getInt(KEY_ACTIVE_ID, NO_ACTIVE)
            .takeIf { it != NO_ACTIVE && loaded.any { a -> a.id == it } }
        activeId = storedActive?.takeUnless { id -> loaded.first { it.id == id }.isExpired }
        recompute()
    }

    private fun hydrateTokens(prefs: SharedPreferences) {
        migrateLegacyTokenIfNeeded(prefs)
        synchronized(stateLock) {
            val current = _accounts.value
            val valid = mutableListOf<Account>()
            for (account in current) {
                val existing = tokens[account.id]
                val token = existing ?: prefs.getString(tokenKey(account.id), null)
                if (token != null) {
                    tokens[account.id] = token
                    valid.add(account)
                }
            }
            if (valid.size != current.size) {
                _accounts.value = valid
                if (activeId != null && valid.none { it.id == activeId }) {
                    activeId = null
                    metaPrefs.edit().putInt(KEY_ACTIVE_ID, NO_ACTIVE).apply()
                }
                recompute()
                persistMeta()
            }
        }
    }

    /**
     * Migrates the pre-multi-account single token (`auth_prefs/access_token`) into a provisional
     * account so existing users are not logged out. The real identity is resolved later.
     */
    private fun migrateLegacyTokenIfNeeded(prefs: SharedPreferences) {
        val legacy = prefs.getString(LEGACY_TOKEN_KEY, null) ?: return
        synchronized(stateLock) {
            if (metaPrefs.contains(KEY_ACCOUNTS)) {
                prefs.edit().remove(LEGACY_TOKEN_KEY).apply()
                return
            }
            tokens[Account.PROVISIONAL_ID] = legacy
            prefs.edit()
                .putString(tokenKey(Account.PROVISIONAL_ID), legacy)
                .remove(LEGACY_TOKEN_KEY)
                .apply()
            val provisional = Account(Account.PROVISIONAL_ID, "", null, 0L, token = "")
            _accounts.value = listOf(provisional)
            activeId = Account.PROVISIONAL_ID
            metaPrefs.edit()
                .putString(KEY_ACCOUNTS, json.encodeToString(listOf(AccountMeta(Account.PROVISIONAL_ID, "", null, 0L))))
                .putInt(KEY_ACTIVE_ID, Account.PROVISIONAL_ID)
                .apply()
            recompute()
        }
    }

    // ── Encrypted store creation (with keystore-invalidation recovery) ──────────────────────────

    private fun buildMasterKey(): MasterKey =
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

    private fun createSecurePrefs(): SharedPreferences {
        return try {
            EncryptedSharedPreferences.create(
                context,
                SECURE_PREFS,
                buildMasterKey(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            ).also { it.contains(LEGACY_TOKEN_KEY) } // force decrypt to surface AEADBadTagException now
        } catch (t: Throwable) {
            // Keystore key invalidated (OS upgrade, backup/restore, lockscreen change, etc.).
            // Wipe corrupt prefs + master key alias, then recreate. Tokens are lost; user re-logs in.
            Log.w(TAG, "EncryptedSharedPreferences unreadable, resetting", t)
            resetEncryptedStore()
            EncryptedSharedPreferences.create(
                context,
                SECURE_PREFS,
                buildMasterKey(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
    }

    private fun resetEncryptedStore() {
        runCatching { context.deleteSharedPreferences(SECURE_PREFS) }
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore")
            ks.load(null)
            if (ks.containsAlias(MASTER_KEY_ALIAS)) ks.deleteEntry(MASTER_KEY_ALIAS)
        }
    }

    @Serializable
    private data class AccountMeta(
        val id: Int,
        val name: String,
        val avatarUrl: String?,
        val expiresAt: Long,
    )

    companion object {
        private const val TAG = "AccountStore"
        private const val SECURE_PREFS = "auth_prefs"
        private const val META_PREFS = "anisync_accounts"
        private const val MASTER_KEY_ALIAS = MasterKey.DEFAULT_MASTER_KEY_ALIAS
        private const val LEGACY_TOKEN_KEY = "access_token"
        private const val KEY_ACCOUNTS = "accounts"
        private const val KEY_ACTIVE_ID = "active_id"
        private const val NO_ACTIVE = Int.MIN_VALUE

        private fun tokenKey(id: Int) = "auth_token_$id"
    }
}
