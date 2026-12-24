package com.carled.app.data.local

import android.content.Context
import android.util.Log
import com.carled.app.core.common.TechnicalText

/** Saves the [TechnicalText] switch. Kept apart from UserPreferences, which is wiped on logout. */
object TechnicalTextStore {
    private const val FILE = "display_options"
    private const val KEY = "technical_text"

    fun load(context: Context) {
        TechnicalText.enabled = prefs(context).getBoolean(KEY, false)
        TechnicalText.log = { Log.w("TechnicalText", it) }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY, enabled).apply()
        TechnicalText.enabled = enabled
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
