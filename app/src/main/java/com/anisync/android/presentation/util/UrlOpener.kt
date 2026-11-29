package com.anisync.android.presentation.util

import android.content.Context
import com.anisync.android.util.AppLinksUtil

/**
 * Opens a link in an external browser, bypassing AniSync's own app-link handler so anilist.co
 * links never loop back into the app.
 */
fun openUrl(context: Context, url: String) {
    AppLinksUtil.openInBrowser(context, url)
}
