package com.anisync.android.util

import android.content.Context
import android.net.ConnectivityManager

/**
 * True on a metered connection, and when the phone cannot say, so downloads nobody asked for wait
 * for Wi-Fi rather than spend mobile data.
 */
fun Context.onMeteredNetwork(): Boolean =
    getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered != false
