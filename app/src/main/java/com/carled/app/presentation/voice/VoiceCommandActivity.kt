package com.carled.app.presentation.voice

import com.carled.app.core.common.userError
import com.carled.app.core.common.userMessage
import com.carled.app.core.common.userText
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.carled.app.MainActivity
import com.carled.app.core.di.ServiceLocator
import com.carled.app.domain.voice.VoiceExecutionProgress
import com.carled.app.domain.voice.VoiceExecutionResult
import com.carled.app.presentation.components.MirageCard
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.MirageSage
import com.carled.app.presentation.guide.GuideOverlayHost
import com.carled.app.presentation.guide.GuidePassthroughId
import com.carled.app.presentation.guide.GuideScreenContext
import com.carled.app.presentation.guide.GuideTargetId
import com.carled.app.presentation.guide.LocalUserGuideController
import com.carled.app.presentation.guide.UserGuideController
import com.carled.app.presentation.guide.UserGuideHostContainer
import com.carled.app.presentation.guide.guidePassthrough
import com.carled.app.presentation.guide.guideTarget
import com.carled.app.presentation.theme.CarLedTheme
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private sealed interface VoiceOverlayPhase {
    data object Idle : VoiceOverlayPhase
    data class Listening(val partialText: String = "") : VoiceOverlayPhase
    data class Executing(val transcript: String, val statusLabel: String) : VoiceOverlayPhase
    data class Success(val transcript: String, val title: String, val detail: String) : VoiceOverlayPhase
    data class Error(val transcript: String?, val message: String) : VoiceOverlayPhase
}

private data class VoiceOverlayUiState(
    val phase: VoiceOverlayPhase = VoiceOverlayPhase.Idle,
    val isHoldingMic: Boolean = false,
    val isMicReady: Boolean = false,
    val isCancelling: Boolean = false,
    val voiceLevel: Float = 0f
)

class VoiceCommandActivity : ComponentActivity() {

    private val uiState = MutableStateFlow(VoiceOverlayUiState())
    private var speechRecognizer: SpeechRecognizer? = null
    private var executionJob: Job? = null
    private var releaseFinalizeJob: Job? = null
    private var lastPartialText: String = ""
    private var pendingFinalCandidates: List<String> = emptyList()
    private var isHoldingMic: Boolean = false
    private var isRecognizerActive: Boolean = false
    private var sessionDispatched: Boolean = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioGranted = results[Manifest.permission.RECORD_AUDIO] == true || hasAudioPermission()
        if (audioGranted) {
            ensureRecognizerInitialized()
            ServiceLocator.voiceLedCommandExecutor.prewarm(lifecycleScope, canConnectBle = hasBlePermission())
            uiState.update {
                it.copy(phase = VoiceOverlayPhase.Idle, isHoldingMic = false, isCancelling = false, voiceLevel = 0f)
            }
        } else {
            vibrateError()
            uiState.update {
                it.copy(
                    phase = VoiceOverlayPhase.Error(
                        transcript = null,
                        message = "Cần cấp quyền Micro để sử dụng giọng nói."
                    ),
                    isHoldingMic = false,
                    isCancelling = false,
                    voiceLevel = 0f
                )
            }
        }
    }

    private val systemSpeechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val candidates = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        if (candidates.isNotEmpty()) {
            dispatchCandidatesOnce(candidates)
        } else {
            uiState.update { it.copy(phase = VoiceOverlayPhase.Idle, isHoldingMic = false, isCancelling = false) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Pre-warm SpeechRecognizer + BLE + owned character catalog immediately on launch.
        if (hasAudioPermission()) {
            ensureRecognizerInitialized()
        }
        ServiceLocator.voiceLedCommandExecutor.prewarm(lifecycleScope, canConnectBle = hasBlePermission())

        val startInGuideMode = intent?.getBooleanExtra(EXTRA_GUIDE_MODE, false) == true

        setContent {
            CarLedTheme {
                val state by uiState.collectAsState()
                val localGuideController = remember { UserGuideController(initialActive = startInGuideMode) }
                CompositionLocalProvider(LocalUserGuideController provides localGuideController) {
                    UserGuideHostContainer(
                        controller = localGuideController,
                        host = GuideOverlayHost.ACTIVITY,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        VoiceOverlaySheet(
                            state = state,
                            onMicPressStart = ::onMicPressStart,
                            onMicCancelHoverChanged = ::onMicCancelHoverChanged,
                            onMicRelease = ::onMicRelease,
                            onMicCancel = ::onMicCancel,
                            onDismiss = {
                                if (state.phase !is VoiceOverlayPhase.Executing) {
                                    finish()
                                }
                            }
                        )
                    }
                }
            }
        }

        handleLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ServiceLocator.voiceLedCommandExecutor.prewarm(lifecycleScope, canConnectBle = hasBlePermission())
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        val presetCommand = intent?.getStringExtra(EXTRA_VOICE_COMMAND)?.takeIf { it.isNotBlank() }
            ?: intent?.data?.getQueryParameter("q")?.takeIf { it.isNotBlank() }

        if (presetCommand != null) {
            executeCandidates(listOf(presetCommand))
        } else {
            cancelActiveListening()
            uiState.update {
                it.copy(
                    phase = VoiceOverlayPhase.Idle,
                    isHoldingMic = false,
                    isMicReady = false,
                    isCancelling = false,
                    voiceLevel = 0f
                )
            }
        }
    }

    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun hasBlePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun hasBleScanPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED

    private fun missingPermissions(): List<String> {
        val needed = mutableListOf<String>()
        if (!hasAudioPermission()) {
            needed += Manifest.permission.RECORD_AUDIO
        }
        if (!hasBlePermission()) {
            needed += Manifest.permission.BLUETOOTH_CONNECT
        }
        if (!hasBleScanPermission()) {
            needed += Manifest.permission.BLUETOOTH_SCAN
        }
        return needed
    }

    private fun ensureRecognizerInitialized(): SpeechRecognizer? {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return null
        speechRecognizer?.let { return it }

        val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer.setRecognitionListener(createRecognitionListener())
        speechRecognizer = recognizer
        return recognizer
    }

    private fun resetRecognizer() {
        isRecognizerActive = false
        speechRecognizer?.run {
            runCatching { cancel() }
            runCatching { destroy() }
        }
        speechRecognizer = null
    }

    private fun firstBundleText(bundle: Bundle, key: String): String {
        bundle.getStringArrayList(key)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        bundle.getStringArray(key)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        bundle.getString(key)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return ""
    }

    private fun extractLivePartialText(bundle: Bundle?): String {
        if (bundle == null) return ""
        val stable = firstBundleText(bundle, SpeechRecognizer.RESULTS_RECOGNITION)
        // Android / Google Speech Services streams live in-progress words under UNSTABLE_TEXT
        // while RESULTS_RECOGNITION often remains empty until a pause or release.
        val unstable = firstBundleText(bundle, EXTRA_UNSTABLE_TEXT)
        return when {
            stable.isEmpty() -> unstable
            unstable.isEmpty() -> stable
            stable.endsWith(unstable, ignoreCase = true) -> stable
            unstable.startsWith(stable, ignoreCase = true) -> unstable
            else -> "$stable $unstable"
        }.trim()
    }

    private fun createRecognitionListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!sessionDispatched && isHoldingMic) {
                vibrateLightTick()
                uiState.update {
                    it.copy(
                        phase = VoiceOverlayPhase.Listening(lastPartialText),
                        isMicReady = true
                    )
                }
            }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            if (!isHoldingMic || sessionDispatched) return
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            uiState.update { it.copy(voiceLevel = normalized) }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (sessionDispatched) return
            val partial = extractLivePartialText(partialResults)
            if (partial.isNotEmpty()) {
                lastPartialText = partial
                if (isHoldingMic || uiState.value.phase is VoiceOverlayPhase.Listening) {
                    uiState.update { it.copy(phase = VoiceOverlayPhase.Listening(partial)) }
                }
            }
        }

        override fun onResults(results: Bundle?) {
            isRecognizerActive = false
            if (sessionDispatched) return
            val rawList = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()

            val mergedCandidates = buildList {
                addAll(rawList)
                val fallback = lastPartialText.trim()
                if (fallback.isNotEmpty() && fallback !in this) {
                    add(fallback)
                }
            }

            if (isHoldingMic) {
                if (mergedCandidates.isNotEmpty()) {
                    pendingFinalCandidates = mergedCandidates
                    lastPartialText = mergedCandidates.first()
                    uiState.update { it.copy(phase = VoiceOverlayPhase.Listening(mergedCandidates.first())) }
                }
                return
            }

            releaseFinalizeJob?.cancel()
            if (mergedCandidates.isNotEmpty()) {
                dispatchCandidatesOnce(mergedCandidates)
            } else {
                uiState.update {
                    it.copy(phase = VoiceOverlayPhase.Idle, isHoldingMic = false, isMicReady = false, voiceLevel = 0f)
                }
            }
        }

        override fun onError(error: Int) {
            isRecognizerActive = false
            if (sessionDispatched) return

            val fallbackCandidates = pendingFinalCandidates.ifEmpty {
                lastPartialText.trim().takeIf { it.isNotEmpty() }?.let { listOf(it) }.orEmpty()
            }

            if (isHoldingMic) {
                if (fallbackCandidates.isNotEmpty()) {
                    pendingFinalCandidates = fallbackCandidates
                } else if (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH) {
                    isRecognizerActive = true
                    runCatching { speechRecognizer?.startListening(buildRecognizerIntent()) }
                } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                    resetRecognizer()
                    isRecognizerActive = true
                    runCatching { ensureRecognizerInitialized()?.startListening(buildRecognizerIntent()) }
                }
                return
            }

            releaseFinalizeJob?.cancel()
            if (fallbackCandidates.isNotEmpty()) {
                dispatchCandidatesOnce(fallbackCandidates)
                return
            }

            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                resetRecognizer()
                if (hasAudioPermission()) ensureRecognizerInitialized()
            }

            if (error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                error == SpeechRecognizer.ERROR_CLIENT
            ) {
                uiState.update {
                    it.copy(phase = VoiceOverlayPhase.Idle, isHoldingMic = false, isMicReady = false, voiceLevel = 0f)
                }
                return
            }

            val msg = when (error) {
                SpeechRecognizer.ERROR_AUDIO ->
                    "Micro đang bận hoặc không thu được âm thanh."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Không có mạng để nhận diện giọng nói."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "Chưa cấp quyền Micro."
                else ->
                    userError("Không nhận diện được giọng nói. Hãy thử lại.", "Không nhận diện được giọng nói (mã $error).")
            }
            vibrateError()
            uiState.update {
                it.copy(
                    phase = VoiceOverlayPhase.Error(transcript = null, message = msg),
                    isHoldingMic = false,
                    isMicReady = false,
                    voiceLevel = 0f
                )
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun onMicPressStart() {
        if (uiState.value.phase is VoiceOverlayPhase.Executing) return

        val needed = missingPermissions()
        if (needed.isNotEmpty()) {
            isHoldingMic = false
            uiState.update { it.copy(isHoldingMic = false, isCancelling = false, voiceLevel = 0f) }
            permissionLauncher.launch(needed.toTypedArray())
            return
        }

        isHoldingMic = true
        uiState.update {
            it.copy(isHoldingMic = true, isMicReady = false, isCancelling = false, voiceLevel = 0f)
        }
        startListening()
    }

    private fun onMicCancelHoverChanged(cancelling: Boolean) {
        if (!isHoldingMic) return
        uiState.update { it.copy(isCancelling = cancelling, voiceLevel = if (cancelling) 0f else it.voiceLevel) }
    }

    private fun onMicCancel() {
        if (!isHoldingMic) return
        isHoldingMic = false
        sessionDispatched = true
        lastPartialText = ""
        pendingFinalCandidates = emptyList()
        cancelActiveListening()
        uiState.update {
            it.copy(
                phase = VoiceOverlayPhase.Idle,
                isHoldingMic = false,
                isMicReady = false,
                isCancelling = false,
                voiceLevel = 0f
            )
        }
    }

    private fun onMicRelease() {
        if (!isHoldingMic) return
        isHoldingMic = false
        uiState.update { it.copy(isHoldingMic = false, isMicReady = false, isCancelling = false, voiceLevel = 0f) }

        if (sessionDispatched) return

        if (pendingFinalCandidates.isNotEmpty()) {
            dispatchCandidatesOnce(pendingFinalCandidates)
            return
        }

        runCatching { speechRecognizer?.stopListening() }

        releaseFinalizeJob?.cancel()
        releaseFinalizeJob = lifecycleScope.launch {
            delay(RELEASE_FINALIZE_GRACE_MS)
            if (sessionDispatched || isHoldingMic) return@launch
            val fallback = pendingFinalCandidates.ifEmpty {
                lastPartialText.trim().takeIf { it.isNotEmpty() }?.let { listOf(it) }.orEmpty()
            }
            if (fallback.isNotEmpty()) {
                dispatchCandidatesOnce(fallback)
            } else {
                cancelActiveListening()
                uiState.update {
                    it.copy(phase = VoiceOverlayPhase.Idle, isHoldingMic = false, isMicReady = false, voiceLevel = 0f)
                }
            }
        }
    }

    private fun buildRecognizerIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "vi-VN")
        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, MAX_HYPOTHESES)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, HOLD_SILENCE_TIMEOUT_MS)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, HOLD_SILENCE_TIMEOUT_MS)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, HOLD_MIN_LENGTH_MS)
    }

    private fun dispatchCandidatesOnce(candidates: List<String>) {
        if (sessionDispatched) return
        sessionDispatched = true
        releaseFinalizeJob?.cancel()
        releaseFinalizeJob = null
        executeCandidates(candidates)
    }

    private fun startListening() {
        executionJob?.cancel()
        releaseFinalizeJob?.cancel()
        releaseFinalizeJob = null
        sessionDispatched = false
        lastPartialText = ""
        pendingFinalCandidates = emptyList()

        val recognizer = ensureRecognizerInitialized()
        if (recognizer == null) {
            isHoldingMic = false
            uiState.update { it.copy(isHoldingMic = false, isCancelling = false, voiceLevel = 0f) }
            try {
                systemSpeechLauncher.launch(buildRecognizerIntent())
            } catch (_: Exception) {
                vibrateError()
                uiState.update {
                    it.copy(
                        phase = VoiceOverlayPhase.Error(
                            transcript = null,
                            message = "Thiết bị chưa bật dịch vụ nhận diện giọng nói Google."
                        )
                    )
                }
            }
            return
        }

        uiState.update { it.copy(phase = VoiceOverlayPhase.Listening("")) }
        if (isRecognizerActive) {
            runCatching { recognizer.cancel() }
        }
        isRecognizerActive = true
        recognizer.startListening(buildRecognizerIntent())
    }

    private fun cancelActiveListening() {
        releaseFinalizeJob?.cancel()
        releaseFinalizeJob = null
        if (isRecognizerActive) {
            isRecognizerActive = false
            runCatching { speechRecognizer?.cancel() }
        }
    }

    private fun executeCandidates(candidates: List<String>) {
        cancelActiveListening()
        executionJob?.cancel()
        val displayTranscript = candidates.firstOrNull().orEmpty()
        executionJob = lifecycleScope.launch {
            uiState.update {
                it.copy(
                    phase = VoiceOverlayPhase.Executing(
                        transcript = displayTranscript,
                        statusLabel = "Đang xử lý..."
                    ),
                    isHoldingMic = false,
                    isMicReady = false,
                    isCancelling = false,
                    voiceLevel = 0f
                )
            }

            try {
                val result = ServiceLocator.voiceLedCommandExecutor.execute(candidates) { progress ->
                    val label = when (progress) {
                        is VoiceExecutionProgress.Parsing -> "Đang phân tích..."
                        is VoiceExecutionProgress.ConnectingLed ->
                            if (progress.macHint.isNullOrBlank()) "Đang tìm & kết nối bảng LED gần nhất..."
                            else userText(
                                "Đang kết nối bảng LED...",
                                "Đang kết nối bảng LED (${progress.macHint.takeLast(5)})..."
                            )
                        is VoiceExecutionProgress.LoadingTarget -> progress.label
                        is VoiceExecutionProgress.SendingToLed -> progress.label
                    }
                    uiState.update {
                        it.copy(phase = VoiceOverlayPhase.Executing(transcript = displayTranscript, statusLabel = label))
                    }
                }

                when (result) {
                    is VoiceExecutionResult.Navigate -> {
                        vibrateSuccess()
                        val navIntent = MainActivity.createVoiceNavigationIntent(
                            context = this@VoiceCommandActivity,
                            target = result.target
                        )
                        startActivity(navIntent)
                        if (!isFinishing) finish()
                    }
                    is VoiceExecutionResult.Success -> {
                        vibrateSuccess()
                        uiState.update {
                            it.copy(
                                phase = VoiceOverlayPhase.Success(
                                    transcript = result.resolvedTranscript ?: displayTranscript,
                                    title = result.title,
                                    detail = result.detail
                                )
                            )
                        }
                        delay(AUTO_CLOSE_DELAY_MS)
                        if (!isFinishing) finish()
                    }
                    is VoiceExecutionResult.Failure -> {
                        vibrateError()
                        uiState.update {
                            it.copy(
                                phase = VoiceOverlayPhase.Error(
                                    transcript = result.resolvedTranscript ?: displayTranscript.takeIf { s -> s.isNotBlank() },
                                    message = result.message
                                )
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                vibrateError()
                uiState.update {
                    it.copy(
                        phase = VoiceOverlayPhase.Error(
                            transcript = displayTranscript.takeIf { s -> s.isNotBlank() },
                            message = e.userMessage("Đã xảy ra lỗi khi xử lý lệnh.")
                        )
                    )
                }
            }
        }
    }

    private fun getVibrator(): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    private fun vibrateLightTick() {
        runCatching {
            getVibrator()?.vibrate(VibrationEffect.createOneShot(18L, 110))
        }
    }

    private fun vibrateSuccess() {
        runCatching {
            getVibrator()?.vibrate(VibrationEffect.createOneShot(60L, 190))
        }
    }

    private fun vibrateError() {
        runCatching {
            getVibrator()?.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 50L, 75L, 50L),
                    intArrayOf(0, 210, 0, 210),
                    -1
                )
            )
        }
    }

    override fun onDestroy() {
        executionJob?.cancel()
        releaseFinalizeJob?.cancel()
        resetRecognizer()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_VOICE_COMMAND = "extra_voice_command"
        const val EXTRA_GUIDE_MODE = "extra_guide_mode"
        private const val EXTRA_UNSTABLE_TEXT = "android.speech.extra.UNSTABLE_TEXT"
        private const val MAX_HYPOTHESES = 5
        private const val HOLD_SILENCE_TIMEOUT_MS = 15_000L
        private const val HOLD_MIN_LENGTH_MS = 10_000L
        private const val RELEASE_FINALIZE_GRACE_MS = 900L
        private const val AUTO_CLOSE_DELAY_MS = 1400L
    }
}

@Composable
private fun VoiceOverlaySheet(
    state: VoiceOverlayUiState,
    onMicPressStart: () -> Unit,
    onMicCancelHoverChanged: (Boolean) -> Unit,
    onMicRelease: () -> Unit,
    onMicCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val phase = state.phase
    val isHolding = state.isHoldingMic
    val isCancelling = state.isCancelling
    val isExecuting = phase is VoiceOverlayPhase.Executing
    val haptic = LocalHapticFeedback.current
    var showHelpDialog by remember { mutableStateOf(false) }
    val guideController = LocalUserGuideController.current

    LaunchedEffect(guideController, showHelpDialog, phase, isHolding) {
        val showGuide = !showHelpDialog && phase is VoiceOverlayPhase.Idle && !isHolding
        guideController?.setActivityScreenContext(
            if (showGuide) GuideScreenContext.VOICE_OVERLAY else GuideScreenContext.NONE
        )
    }

    val currentIsExecuting by rememberUpdatedState(isExecuting)
    val currentOnMicPressStart by rememberUpdatedState(onMicPressStart)
    val currentOnMicCancelHoverChanged by rememberUpdatedState(onMicCancelHoverChanged)
    val currentOnMicRelease by rememberUpdatedState(onMicRelease)
    val currentOnMicCancel by rememberUpdatedState(onMicCancel)

    val animatedVoiceLevel by animateFloatAsState(
        targetValue = if (isHolding && !isCancelling) state.voiceLevel else 0f,
        animationSpec = tween(durationMillis = 80),
        label = "voiceLevel"
    )
    val holdScale by animateFloatAsState(
        targetValue = when {
            isCancelling -> 0.94f
            isHolding -> 1.08f + animatedVoiceLevel * 0.14f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 90),
        label = "holdScale"
    )
    val haloScale by animateFloatAsState(
        targetValue = if (isHolding && !isCancelling) 1.18f + animatedVoiceLevel * 0.42f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "haloScale"
    )

    val hasFloatingText = isCancelling ||
        (phase is VoiceOverlayPhase.Listening && phase.partialText.isNotBlank()) ||
        phase is VoiceOverlayPhase.Executing ||
        phase is VoiceOverlayPhase.Success ||
        phase is VoiceOverlayPhase.Error

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Floating transcript / status bubble positioned HIGH ABOVE the mic card
            // so the user's thumb pressing the mic never obscures what is being recognized.
            AnimatedVisibility(
                visible = hasFloatingText,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(120))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = if (isCancelling) Color(0xFFFFE4E4) else Cream,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .border(
                            width = 2.dp,
                            color = if (isCancelling) ErrorRed else MirageInk,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = {}
                        )
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isCancelling) {
                            Text(
                                text = "Thả tay để hủy",
                                fontWeight = FontWeight.Black,
                                color = ErrorRed,
                                fontSize = 17.sp,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            when (phase) {
                                is VoiceOverlayPhase.Listening -> {
                                    Text(
                                        text = "“${phase.partialText}”",
                                        fontWeight = FontWeight.Black,
                                        color = Ink,
                                        fontSize = 18.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                is VoiceOverlayPhase.Executing -> {
                                    Text(
                                        text = "“${phase.transcript}”",
                                        fontWeight = FontWeight.Black,
                                        color = Ink,
                                        fontSize = 17.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = phase.statusLabel,
                                        fontSize = 13.sp,
                                        color = MirageMuted,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                is VoiceOverlayPhase.Success -> {
                                    Text(
                                        text = phase.title,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF1B7A43),
                                        fontSize = 17.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = phase.detail,
                                        fontSize = 13.sp,
                                        color = MirageMuted,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                is VoiceOverlayPhase.Error -> {
                                    phase.transcript?.let {
                                        Text(
                                            text = "“$it”",
                                            fontWeight = FontWeight.Bold,
                                            color = Ink,
                                            fontSize = 15.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    Text(
                                        text = phase.message,
                                        color = ErrorRed,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                VoiceOverlayPhase.Idle -> Unit
                            }
                        }
                    }
                }
            }

            if (hasFloatingText) {
                // Generous vertical clearance above the mic button so finger/hand never covers text.
                Spacer(Modifier.height(40.dp))
            }

            MirageCard(
                color = Cream,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = {}
                    )
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isExecuting,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(28.dp)
                            .guidePassthrough(GuidePassthroughId.WINDOW_CLOSE_BUTTON)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Ink)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Live RMS audio-reactive halo ring behind the mic circle
                        if (isHolding && !isCancelling) {
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .scale(haloScale)
                                    .background(
                                        color = Color(0xFF6EC088).copy(
                                            alpha = if (state.isMicReady) 0.30f + animatedVoiceLevel * 0.25f else 0.16f
                                        ),
                                        shape = CircleShape
                                    )
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .guideTarget(GuideTargetId.VOICE_MIC_BUTTON)
                                .scale(holdScale)
                                .background(
                                    color = when {
                                        isCancelling -> Color(0xFFFFD6D6)
                                        isHolding && state.isMicReady -> Color(0xFF5BB978)
                                        isHolding -> Color(0xFF7AC994)
                                        phase is VoiceOverlayPhase.Success -> Color(0xFFDFF5E5)
                                        phase is VoiceOverlayPhase.Error -> Color(0xFFFFE4E4)
                                        else -> MirageSage
                                    },
                                    shape = CircleShape
                                )
                                .border(
                                    width = if (isHolding) 3.dp else 2.dp,
                                    color = if (isCancelling) ErrorRed else MirageInk,
                                    shape = CircleShape
                                )
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (currentIsExecuting) return@awaitEachGesture
                                        down.consume()
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentOnMicPressStart()

                                        val center = Offset(size.width / 2f, size.height / 2f)
                                        val cancelRadiusPx = size.width * 0.90f
                                        var cancelling = false

                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                    ?: event.changes.firstOrNull()
                                                    ?: break

                                                if (!change.pressed) {
                                                    change.consume()
                                                    break
                                                }

                                                val dist = (change.position - center).getDistance()
                                                val nowCancelling = dist > cancelRadiusPx
                                                if (nowCancelling != cancelling) {
                                                    cancelling = nowCancelling
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    currentOnMicCancelHoverChanged(cancelling)
                                                }
                                                change.consume()
                                            }
                                        } finally {
                                            if (cancelling) {
                                                currentOnMicCancel()
                                            } else {
                                                currentOnMicRelease()
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isCancelling -> {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Hủy",
                                        tint = ErrorRed,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                                phase is VoiceOverlayPhase.Executing -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(36.dp),
                                        color = MirageInk,
                                        strokeWidth = 3.dp
                                    )
                                }
                                phase is VoiceOverlayPhase.Success -> {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF1B7A43),
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                                phase is VoiceOverlayPhase.Error && !isHolding -> {
                                    Icon(
                                        Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = ErrorRed,
                                        modifier = Modifier.size(42.dp)
                                    )
                                }
                                else -> {
                                    Icon(
                                        Icons.Default.Mic,
                                        contentDescription = "Micro",
                                        tint = MirageInk,
                                        modifier = Modifier.size(42.dp)
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset(x = 92.dp)
                                .size(44.dp)
                                .guideTarget(GuideTargetId.VOICE_HELP_BUTTON)
                                .background(Color.White, CircleShape)
                                .border(1.5.dp, MirageInk, CircleShape)
                                .clickable(enabled = !isExecuting) { showHelpDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "Hướng dẫn sử dụng",
                                tint = MirageInk,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHelpDialog) {
        VoiceHelpDialog(onDismiss = { showHelpDialog = false })
    }
}
