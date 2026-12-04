package com.anisync.android.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import androidx.core.content.ContextCompat
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.RefreshMode
import com.anisync.android.domain.RefreshModes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns the person's refresh setting and what the phone says into the mode every lifetime reads.
 *
 * The setting is Automatic, Data saver or Manual. While Android's Data Saver is on for the app,
 * Automatic acts as Data saver, because the phone was already asked to spend less data. The result
 * is handed to [Lifetimes], which every freshness question reads when it is asked.
 */
@Singleton
class RefreshPolicy @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appSettings: AppSettings,
) {
    private val androidDataSaver = MutableStateFlow(readAndroidDataSaver())

    /** True while Android's Data Saver restricts this app, for the screen that explains the setting. */
    val androidDataSaverOn: StateFlow<Boolean> = androidDataSaver.asStateFlow()

    fun effective(): RefreshMode = RefreshModes.effective(appSettings.refreshMode.value, androidDataSaver.value)

    /** Applies the mode now and keeps it current. Call once, from the application. */
    fun start(scope: CoroutineScope) {
        Lifetimes.use(effective())
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    androidDataSaver.value = readAndroidDataSaver()
                }
            },
            IntentFilter(ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch {
            combine(appSettings.refreshMode, androidDataSaver, RefreshModes::effective)
                .distinctUntilChanged()
                .collect { Lifetimes.use(it) }
        }
    }

    /** Restricted means Data Saver is on and this app is not on its allow list. */
    private fun readAndroidDataSaver(): Boolean =
        context.getSystemService(ConnectivityManager::class.java)?.restrictBackgroundStatus ==
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
}
