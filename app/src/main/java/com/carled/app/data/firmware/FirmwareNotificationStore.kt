package com.carled.app.data.firmware

import android.content.Context
import android.content.SharedPreferences

/**
 * Tracks, per account+device, the last firmware version we already posted a
 * background notification for. Separate from FirmwareDismissalStore (which
 * tracks the user dismissing the in-app modal with "Để sau"): dismissing the
 * modal shouldn't be required to stop a *new* background notification from
 * firing again for a version the device already saw.
 */
interface FirmwareNotificationStore {
    fun getNotifiedVersion(accountId: String, deviceId: Long): String?
    fun setNotifiedVersion(accountId: String, deviceId: Long, version: String)
}

class SharedPrefsFirmwareNotificationStore(
    private val prefs: SharedPreferences
) : FirmwareNotificationStore {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private fun key(accountId: String, deviceId: Long) = "notified_version:$accountId:$deviceId"

    override fun getNotifiedVersion(accountId: String, deviceId: Long): String? =
        prefs.getString(key(accountId, deviceId), null)?.takeIf { it.isNotBlank() }

    override fun setNotifiedVersion(accountId: String, deviceId: Long, version: String) {
        prefs.edit().putString(key(accountId, deviceId), version).apply()
    }

    companion object {
        // Intentionally the same prefs file SharedPrefsFirmwareDismissalStore uses
        // (com.carled.app.presentation.screens.control.FirmwareAutoCheckViewModel.kt);
        // the "notified_version:" vs "dismissed_version:" prefixes keep the keys distinct.
        private const val PREFS_NAME = "firmware_update_notices"
    }
}