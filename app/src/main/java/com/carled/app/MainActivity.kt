package com.carled.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowInsetsControllerCompat
import com.carled.app.domain.voice.VoiceNavigationTarget
import com.carled.app.presentation.navigation.AppNavigation
import com.carled.app.presentation.theme.CarLedTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingVoiceTarget = MutableStateFlow<VoiceNavigationTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(253, 253, 253)
        window.navigationBarColor = if (android.os.Build.VERSION.SDK_INT >= 27) android.graphics.Color.rgb(253, 253, 253) else android.graphics.Color.BLACK
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        parseVoiceNavigationTarget(intent)?.let { pendingVoiceTarget.value = it }

        // Bluetooth permissions are requested after the scan screen explains them.
        setContent {
            CarLedTheme {
                val target by pendingVoiceTarget.collectAsState()
                AppNavigation(
                    pendingVoiceTarget = target,
                    onVoiceTargetConsumed = { pendingVoiceTarget.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseVoiceNavigationTarget(intent)?.let { pendingVoiceTarget.value = it }
    }

    companion object {
        private const val EXTRA_VOICE_NAV_ACTION = "extra_voice_nav_action"
        private const val EXTRA_VOICE_PROFILE_ID = "extra_voice_profile_id"
        private const val EXTRA_VOICE_CHARACTER_ID = "extra_voice_character_id"

        private const val ACTION_HOME = "HOME"
        private const val ACTION_GALLERY = "GALLERY"
        private const val ACTION_TEXT_PROFILES = "TEXT_PROFILES"
        private const val ACTION_CHARACTER_DETAIL = "CHARACTER_DETAIL"
        private const val ACTION_CONTROL = "CONTROL"
        private const val ACTION_PHOTO_UPLOAD = "PHOTO_UPLOAD"
        private const val ACTION_STUDIO = "STUDIO"
        private const val ACTION_EFFECT = "EFFECT"
        private const val ACTION_VEHICLE_SLOTS = "VEHICLE_SLOTS"
        private const val ACTION_IMAGE_REELS = "IMAGE_REELS"
        private const val ACTION_COMMISSION = "COMMISSION"
        private const val ACTION_ACCOUNT = "ACCOUNT"

        fun createVoiceNavigationIntent(context: Context, target: VoiceNavigationTarget): Intent =
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                when (target) {
                    VoiceNavigationTarget.Home -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_HOME)
                    VoiceNavigationTarget.Gallery -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_GALLERY)
                    is VoiceNavigationTarget.TextProfiles -> {
                        putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_TEXT_PROFILES)
                        target.selectProfileId?.let { putExtra(EXTRA_VOICE_PROFILE_ID, it) }
                    }
                    is VoiceNavigationTarget.CharacterDetail -> {
                        putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_CHARACTER_DETAIL)
                        putExtra(EXTRA_VOICE_CHARACTER_ID, target.characterId)
                    }
                    VoiceNavigationTarget.Control -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_CONTROL)
                    VoiceNavigationTarget.PhotoUpload -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_PHOTO_UPLOAD)
                    VoiceNavigationTarget.Studio -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_STUDIO)
                    VoiceNavigationTarget.Effect -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_EFFECT)
                    VoiceNavigationTarget.VehicleSlots -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_VEHICLE_SLOTS)
                    VoiceNavigationTarget.ImageReels -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_IMAGE_REELS)
                    VoiceNavigationTarget.Commission -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_COMMISSION)
                    VoiceNavigationTarget.Account -> putExtra(EXTRA_VOICE_NAV_ACTION, ACTION_ACCOUNT)
                }
            }

        private fun parseVoiceNavigationTarget(intent: Intent?): VoiceNavigationTarget? {
            val action = intent?.getStringExtra(EXTRA_VOICE_NAV_ACTION) ?: return null
            return when (action) {
                ACTION_HOME -> VoiceNavigationTarget.Home
                ACTION_GALLERY -> VoiceNavigationTarget.Gallery
                ACTION_TEXT_PROFILES -> VoiceNavigationTarget.TextProfiles(
                    selectProfileId = intent.getStringExtra(EXTRA_VOICE_PROFILE_ID)?.takeIf { it.isNotBlank() }
                )
                ACTION_CHARACTER_DETAIL -> {
                    val id = intent.getLongExtra(EXTRA_VOICE_CHARACTER_ID, -1L)
                    if (id > 0L) VoiceNavigationTarget.CharacterDetail(id) else VoiceNavigationTarget.Gallery
                }
                ACTION_CONTROL -> VoiceNavigationTarget.Control
                ACTION_PHOTO_UPLOAD -> VoiceNavigationTarget.PhotoUpload
                ACTION_STUDIO -> VoiceNavigationTarget.Studio
                ACTION_EFFECT -> VoiceNavigationTarget.Effect
                ACTION_VEHICLE_SLOTS -> VoiceNavigationTarget.VehicleSlots
                ACTION_IMAGE_REELS -> VoiceNavigationTarget.ImageReels
                ACTION_COMMISSION -> VoiceNavigationTarget.Commission
                ACTION_ACCOUNT -> VoiceNavigationTarget.Account
                else -> null
            }
        }
    }
}
