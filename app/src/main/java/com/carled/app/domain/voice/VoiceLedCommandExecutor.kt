package com.carled.app.domain.voice

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import com.carled.app.core.common.Resource
import com.carled.app.data.local.TextProfileStore
import com.carled.app.data.local.UserPreferences
import com.carled.app.data.media.GifFrameDecoder
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.MarqueeLayout
import com.carled.app.domain.model.PhotoFit
import com.carled.app.domain.model.PhotoRasterizer
import com.carled.app.domain.model.ServerTextProfilePlanProvider
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.model.voice.FuzzyMatchResult
import com.carled.app.domain.model.voice.VoiceCommand
import com.carled.app.domain.model.voice.VoiceCommandParser
import com.carled.app.domain.repository.CharacterRepository
import com.carled.app.domain.repository.DeviceRepository
import com.carled.app.domain.usecase.ble.BleUseCases
import com.carled.app.presentation.screens.marquee.MarqueeViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import kotlin.math.roundToInt

sealed interface VoiceNavigationTarget {
    data object Home : VoiceNavigationTarget
    data object Gallery : VoiceNavigationTarget
    data class TextProfiles(val selectProfileId: String? = null) : VoiceNavigationTarget
    data class CharacterDetail(val characterId: Long) : VoiceNavigationTarget
    data object Control : VoiceNavigationTarget
    data object PhotoUpload : VoiceNavigationTarget
    data object Studio : VoiceNavigationTarget
}

sealed interface VoiceExecutionProgress {
    data class Parsing(val transcript: String) : VoiceExecutionProgress
    data class ConnectingLed(val macHint: String?) : VoiceExecutionProgress
    data class LoadingTarget(val label: String) : VoiceExecutionProgress
    data class SendingToLed(val label: String) : VoiceExecutionProgress
}

sealed interface VoiceExecutionResult {
    data class Success(val title: String, val detail: String, val resolvedTranscript: String? = null) : VoiceExecutionResult
    data class Navigate(val target: VoiceNavigationTarget, val title: String, val resolvedTranscript: String? = null) : VoiceExecutionResult
    data class Failure(val message: String, val resolvedTranscript: String? = null) : VoiceExecutionResult
}

/**
 * Executes spoken Vietnamese LED commands end-to-end on mobile:
 * - Pre-warms BLE connection & owned character catalog while the user prepares to speak.
 * - Evaluates top SpeechRecognizer hypotheses (multi-hypothesis matching) for higher Vietnamese accuracy.
 * - Runs BLE connect in parallel with GIF download/rasterization + caches decoded RGB565 frames in memory.
 * - Supports screen navigation, Text Profile / Gallery projection, and direct LED controls (power, brightness, clear).
 */
class VoiceLedCommandExecutor(
    private val context: Context,
    private val userPreferences: UserPreferences,
    private val planProvider: ServerTextProfilePlanProvider,
    private val characterRepository: CharacterRepository,
    private val deviceRepository: DeviceRepository,
    private val bleUseCases: BleUseCases,
    private val httpClient: OkHttpClient
) {
    @Volatile
    private var cachedCharactersUserId: String? = null
    @Volatile
    private var cachedCharacters: List<CustomerOwnedCharacterResponse>? = null
    @Volatile
    private var cachedCharactersTimestampMs: Long = 0L

    private val rasterizedCache = object : LruCache<String, RasterizedPayload>(8) {}

    /**
     * Silently warms up owned-character cache and reconnects the last known LED over BLE
     * as soon as the Voice overlay opens, cutting perceived latency from ~5s down to ~1s.
     */
    fun prewarm(scope: CoroutineScope, canConnectBle: Boolean) {
        val token = userPreferences.getAuthToken()?.takeIf { it.isNotBlank() } ?: return
        val userId = userPreferences.getUserId()?.takeIf { it.isNotBlank() } ?: return

        scope.launch(Dispatchers.IO) {
            runCatching { loadOwnedCharacters(userId, allowStale = false) }
        }

        if (canConnectBle) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val state = bleUseCases.getConnectionState().value
                    if (state !is ConnectionState.Connected && state !is ConnectionState.Connecting) {
                        val mac = resolveTargetMacAddress()
                        if (!mac.isNullOrBlank()) {
                            bleUseCases.connectDevice(mac)
                        }
                    }
                }
            }
        }
    }

    suspend fun execute(
        rawTranscript: String,
        onProgress: (VoiceExecutionProgress) -> Unit = {}
    ): VoiceExecutionResult = execute(listOf(rawTranscript), onProgress)

    suspend fun execute(
        candidates: List<String>,
        onProgress: (VoiceExecutionProgress) -> Unit = {}
    ): VoiceExecutionResult {
        val cleanCandidates = candidates.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanCandidates.isEmpty()) {
            return VoiceExecutionResult.Failure("Chưa nghe rõ câu lệnh.")
        }
        val primaryTranscript = cleanCandidates.first()

        val token = userPreferences.getAuthToken()?.takeIf { it.isNotBlank() }
        val userId = userPreferences.getUserId()?.takeIf { it.isNotBlank() }
        if (token == null || userId == null) {
            return VoiceExecutionResult.Failure("Bạn cần đăng nhập Lumintra trước khi điều khiển bằng giọng nói.")
        }

        onProgress(VoiceExecutionProgress.Parsing(primaryTranscript))

        // Multi-hypothesis parsing: check all SpeechRecognizer candidates in rank order.
        val parsedCandidates = cleanCandidates.mapNotNull { candidate ->
            VoiceCommandParser.parse(candidate)
        }
        if (parsedCandidates.isEmpty()) {
            return VoiceExecutionResult.Failure("Lệnh không hợp lệ.", resolvedTranscript = primaryTranscript)
        }

        val command = parsedCandidates.first()

        return try {
            when (command) {
                // --- Open screens (no LED projection) ---
                is VoiceCommand.OpenGalleryScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.Gallery, "Đang mở Kho ảnh...", command.rawTranscript)

                is VoiceCommand.OpenHomeScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.Home, "Đang mở Trang chủ...", command.rawTranscript)

                is VoiceCommand.OpenControlScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.Control, "Đang mở Thiết bị LED...", command.rawTranscript)

                is VoiceCommand.OpenPhotoUploadScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.PhotoUpload, "Đang mở Tải ảnh...", command.rawTranscript)

                is VoiceCommand.OpenStudioScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.Studio, "Đang mở Studio vẽ...", command.rawTranscript)

                is VoiceCommand.OpenTextProfilesScreen ->
                    resolveOpenTextProfiles(
                        userId = userId,
                        commands = parsedCandidates.filterIsInstance<VoiceCommand.OpenTextProfilesScreen>()
                    )

                is VoiceCommand.OpenCharacterScreen ->
                    resolveOpenCharacter(
                        userId = userId,
                        commands = parsedCandidates.filterIsInstance<VoiceCommand.OpenCharacterScreen>(),
                        onProgress = onProgress
                    )

                // --- Project onto LED ---
                is VoiceCommand.ProjectTextProfileByIndex ->
                    executeTextProfileByIndex(userId, command.index, command.rawTranscript, onProgress)

                is VoiceCommand.ProjectTextProfileByQuery ->
                    executeTextProfileByQuery(
                        userId = userId,
                        commands = parsedCandidates.filterIsInstance<VoiceCommand.ProjectTextProfileByQuery>(),
                        onProgress = onProgress
                    )

                is VoiceCommand.ProjectGalleryCharacter ->
                    executeGalleryCharacter(
                        userId = userId,
                        commands = parsedCandidates.filterIsInstance<VoiceCommand.ProjectGalleryCharacter>(),
                        onProgress = onProgress
                    )

                // --- Direct LED Hardware Controls ---
                is VoiceCommand.SetLedPower ->
                    executeSetPower(command.on, command.rawTranscript, onProgress)

                is VoiceCommand.SetLedBrightnessPercent ->
                    executeSetBrightnessPercent(command.percent, command.rawTranscript, onProgress)

                is VoiceCommand.AdjustLedBrightness ->
                    executeAdjustBrightness(command.deltaPercent, command.rawTranscript, onProgress)

                is VoiceCommand.ClearLedScreen ->
                    executeClearScreen(command.rawTranscript, onProgress)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            VoiceExecutionResult.Failure(
                "Quá thời gian chờ phản hồi từ bảng LED. Kiểm tra nguồn LED và Bluetooth.",
                resolvedTranscript = command.rawTranscript
            )
        } catch (e: Exception) {
            VoiceExecutionResult.Failure(
                e.message ?: "Không thể thực thi lệnh giọng nói.",
                resolvedTranscript = command.rawTranscript
            )
        }
    }

    private suspend fun resolveOpenTextProfiles(
        userId: String,
        commands: List<VoiceCommand.OpenTextProfilesScreen>
    ): VoiceExecutionResult {
        val primary = commands.first()
        if (primary.selectedIndex == null && primary.selectedQuery == null) {
            return VoiceExecutionResult.Navigate(
                target = VoiceNavigationTarget.TextProfiles(null),
                title = "Đang mở Profile chữ...",
                resolvedTranscript = primary.rawTranscript
            )
        }
        val profiles = loadAllowedProfiles(userId)
        if (profiles.isEmpty()) {
            return VoiceExecutionResult.Failure("Bạn chưa lưu Profile chữ nào trên điện thoại.", primary.rawTranscript)
        }
        if (primary.selectedIndex != null) {
            val idx = primary.selectedIndex
            if (idx !in 1..profiles.size) {
                return VoiceExecutionResult.Failure(
                    "Không tìm thấy Profile số $idx (hiện có ${profiles.size} Profile chữ).",
                    primary.rawTranscript
                )
            }
            val profile = profiles[idx - 1]
            return VoiceExecutionResult.Navigate(
                target = VoiceNavigationTarget.TextProfiles(profile.id),
                title = "Đang mở Profile \"${profile.name}\"...",
                resolvedTranscript = primary.rawTranscript
            )
        }

        val best = bestProfileAcrossCandidates(
            commands.mapNotNull { cmd -> cmd.selectedQuery?.let { q -> cmd.rawTranscript to q } },
            profiles
        ) ?: return VoiceExecutionResult.Failure(
            "Không tìm thấy Profile chữ khớp với \"${primary.selectedQuery}\".",
            primary.rawTranscript
        )

        return VoiceExecutionResult.Navigate(
            target = VoiceNavigationTarget.TextProfiles(best.match.item.id),
            title = "Đang mở Profile \"${best.match.item.name}\"...",
            resolvedTranscript = best.transcript
        )
    }

    private suspend fun resolveOpenCharacter(
        userId: String,
        commands: List<VoiceCommand.OpenCharacterScreen>,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val primary = commands.first()
        onProgress(VoiceExecutionProgress.LoadingTarget("Đang tìm \"${primary.query}\" trong Kho ảnh..."))
        val characters = loadOwnedCharacters(userId, allowStale = true)
            ?: return VoiceExecutionResult.Failure(
                "Không tải được danh sách hình trong Kho ảnh. Kiểm tra kết nối mạng.",
                primary.rawTranscript
            )
        val best = bestCharacterAcrossCandidates(
            commands.map { it.rawTranscript to it.query },
            characters
        ) ?: return VoiceExecutionResult.Failure(
            "Không tìm thấy hình nào trong Kho ảnh khớp với \"${primary.query}\".",
            primary.rawTranscript
        )
        return VoiceExecutionResult.Navigate(
            target = VoiceNavigationTarget.CharacterDetail(best.match.item.characterId),
            title = "Đang mở \"${best.match.item.characterName}\"...",
            resolvedTranscript = best.transcript
        )
    }

    private suspend fun executeTextProfileByIndex(
        userId: String,
        oneBasedIndex: Int,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val profiles = loadAllowedProfiles(userId)
        if (profiles.isEmpty()) {
            return VoiceExecutionResult.Failure("Bạn chưa lưu Profile chữ nào trên điện thoại.", transcript)
        }
        if (oneBasedIndex < 1 || oneBasedIndex > profiles.size) {
            return VoiceExecutionResult.Failure(
                "Hiện bạn có ${profiles.size} Profile chữ, không tìm thấy Profile số $oneBasedIndex.",
                transcript
            )
        }
        val profile = profiles[oneBasedIndex - 1]
        return sendTextProfileToLed(profile, "Profile số $oneBasedIndex (${profile.name})", transcript, onProgress)
    }

    private suspend fun executeTextProfileByQuery(
        userId: String,
        commands: List<VoiceCommand.ProjectTextProfileByQuery>,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val primary = commands.first()
        val profiles = loadAllowedProfiles(userId)
        if (profiles.isEmpty()) {
            return VoiceExecutionResult.Failure("Bạn chưa lưu Profile chữ nào trên điện thoại.", primary.rawTranscript)
        }
        val best = bestProfileAcrossCandidates(
            commands.map { it.rawTranscript to it.query },
            profiles
        ) ?: return VoiceExecutionResult.Failure(
            "Không tìm thấy Profile chữ nào khớp với \"${primary.query}\".",
            primary.rawTranscript
        )
        return sendTextProfileToLed(best.match.item, "Profile \"${best.match.item.name}\"", best.transcript, onProgress)
    }

    private suspend fun executeGalleryCharacter(
        userId: String,
        commands: List<VoiceCommand.ProjectGalleryCharacter>,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val primary = commands.first()
        onProgress(VoiceExecutionProgress.LoadingTarget("Đang tìm \"${primary.query}\" trong Kho ảnh..."))
        val characters = loadOwnedCharacters(userId, allowStale = true)
            ?: return VoiceExecutionResult.Failure(
                "Không tải được danh sách hình trong Kho ảnh. Kiểm tra kết nối mạng.",
                primary.rawTranscript
            )
        if (characters.isEmpty()) {
            return VoiceExecutionResult.Failure("Kho ảnh của bạn chưa có nhân vật nào đã mua.", primary.rawTranscript)
        }

        val best = bestCharacterAcrossCandidates(
            commands.map { it.rawTranscript to it.query },
            characters
        ) ?: return VoiceExecutionResult.Failure(
            "Không tìm thấy hình nào trong Kho ảnh khớp với \"${primary.query}\".",
            primary.rawTranscript
        )
        return sendCharacterToLed(best.match.item, best.transcript, onProgress)
    }

    private suspend fun executeSetPower(
        on: Boolean,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        ensureBleConnected(onProgress)?.let { return it.copy(resolvedTranscript = transcript) }
        onProgress(VoiceExecutionProgress.SendingToLed(if (on) "Đang bật bảng LED..." else "Đang tắt bảng LED..."))
        bleUseCases.sendPowerCommand(on)
        return VoiceExecutionResult.Success(
            title = if (on) "Đã bật LED" else "Đã tắt LED",
            detail = if (on) "Nguồn bảng LED đã bật" else "Nguồn bảng LED đã tắt",
            resolvedTranscript = transcript
        )
    }

    private suspend fun executeSetBrightnessPercent(
        percent: Int,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        ensureBleConnected(onProgress)?.let { return it.copy(resolvedTranscript = transcript) }
        val clamped = percent.coerceIn(0, 100)
        val rawLevel = ((clamped * 255f) / 100f).roundToInt().coerceIn(0, 255)
        onProgress(VoiceExecutionProgress.SendingToLed("Đang chỉnh độ sáng $clamped%..."))
        bleUseCases.sendBrightnessCommand(rawLevel)
        return VoiceExecutionResult.Success(
            title = "Đã đặt độ sáng $clamped%",
            detail = "Cập nhật trực tiếp lên bảng LED",
            resolvedTranscript = transcript
        )
    }

    private suspend fun executeAdjustBrightness(
        deltaPercent: Int,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        ensureBleConnected(onProgress)?.let { return it.copy(resolvedTranscript = transcript) }
        val currentRaw = bleUseCases.getLedState().value.brightness.coerceIn(0, 255)
        val currentPct = ((currentRaw * 100f) / 255f).roundToInt()
        val nextPct = (currentPct + deltaPercent).coerceIn(10, 100)
        val nextRaw = ((nextPct * 255f) / 100f).roundToInt().coerceIn(15, 255)
        onProgress(VoiceExecutionProgress.SendingToLed("Đang chỉnh độ sáng $nextPct%..."))
        bleUseCases.sendBrightnessCommand(nextRaw)
        return VoiceExecutionResult.Success(
            title = if (deltaPercent > 0) "Đã tăng độ sáng ($nextPct%)" else "Đã giảm độ sáng ($nextPct%)",
            detail = "Cập nhật trực tiếp lên bảng LED",
            resolvedTranscript = transcript
        )
    }

    private suspend fun executeClearScreen(
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        ensureBleConnected(onProgress)?.let { return it.copy(resolvedTranscript = transcript) }
        onProgress(VoiceExecutionProgress.SendingToLed("Đang xóa màn hình LED..."))
        bleUseCases.clearCanvas()
        return VoiceExecutionResult.Success(
            title = "Đã xóa màn hình LED",
            detail = "Màn hình đã được làm trống",
            resolvedTranscript = transcript
        )
    }

    private data class CandidateMatch<T>(
        val transcript: String,
        val match: FuzzyMatchResult<T>
    )

    private fun bestCharacterAcrossCandidates(
        queries: List<Pair<String, String>>,
        characters: List<CustomerOwnedCharacterResponse>
    ): CandidateMatch<CustomerOwnedCharacterResponse>? {
        return queries.mapNotNull { (transcript, query) ->
            VoiceCommandParser.findBestCharacter(query, characters)?.let { CandidateMatch(transcript, it) }
        }.maxByOrNull { it.match.score }
    }

    private fun bestProfileAcrossCandidates(
        queries: List<Pair<String, String>>,
        profiles: List<TextProfile>
    ): CandidateMatch<TextProfile>? {
        return queries.mapNotNull { (transcript, query) ->
            VoiceCommandParser.findBestTextProfile(query, profiles)?.let { CandidateMatch(transcript, it) }
        }.maxByOrNull { it.match.score }
    }

    private suspend fun loadAllowedProfiles(userId: String): List<TextProfile> = withContext(Dispatchers.IO) {
        val store = TextProfileStore(context, userId, planProvider)
        val limit = store.plan().limit.coerceAtLeast(1)
        store.list().take(limit)
    }

    private suspend fun loadOwnedCharacters(
        userId: String,
        allowStale: Boolean
    ): List<CustomerOwnedCharacterResponse>? {
        val now = System.currentTimeMillis()
        val cached = cachedCharacters
        if (allowStale && cached != null && cachedCharactersUserId == userId && (now - cachedCharactersTimestampMs) < CHARACTER_CACHE_TTL_MS) {
            return cached
        }
        return when (val res = characterRepository.getOwnedCharacters()) {
            is Resource.Success -> {
                cachedCharactersUserId = userId
                cachedCharacters = res.data
                cachedCharactersTimestampMs = System.currentTimeMillis()
                res.data
            }
            is Resource.Error -> if (allowStale && cachedCharactersUserId == userId) cached else null
            Resource.Loading -> if (allowStale && cachedCharactersUserId == userId) cached else null
        }
    }

    private suspend fun ensureBleConnected(onProgress: (VoiceExecutionProgress) -> Unit): VoiceExecutionResult.Failure? {
        if (bleUseCases.getConnectionState().value is ConnectionState.Connected) {
            return null
        }

        val mac = resolveTargetMacAddress()
            ?: return VoiceExecutionResult.Failure(
                "Chưa có thiết bị LED nào được kết nối trước đó. Hãy mở app và kết nối LED 1 lần trước."
            )

        onProgress(VoiceExecutionProgress.ConnectingLed(mac))
        if (bleUseCases.getConnectionState().value !is ConnectionState.Connecting) {
            bleUseCases.connectDevice(mac)
        }

        return try {
            val state = withTimeout(BLE_CONNECT_TIMEOUT_MS) {
                bleUseCases.getConnectionState().first {
                    it is ConnectionState.Connected || it is ConnectionState.Error
                }
            }
            when (state) {
                is ConnectionState.Connected -> null
                is ConnectionState.Error -> VoiceExecutionResult.Failure(state.message)
                else -> VoiceExecutionResult.Failure("Không thể kết nối Bluetooth tới bảng LED ($mac).")
            }
        } catch (_: TimeoutCancellationException) {
            VoiceExecutionResult.Failure("Không kết nối được với bảng LED ($mac). Kiểm tra nguồn LED và Bluetooth.")
        }
    }

    private suspend fun resolveTargetMacAddress(): String? {
        userPreferences.getLastDeviceMac()?.takeIf { it.isNotBlank() }?.let { return it }

        val cached = (deviceRepository.getOwnedDevicesFromCache() as? Resource.Success)?.data
        cached?.firstOrNull { it.macAddress.isNotBlank() }?.macAddress?.let { return it }

        val remote = (deviceRepository.getOwnedDevices() as? Resource.Success)?.data
        return remote?.firstOrNull { it.macAddress.isNotBlank() }?.macAddress
    }

    private suspend fun sendTextProfileToLed(
        profile: TextProfile,
        displayLabel: String,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        ensureBleConnected(onProgress)?.let { return it.copy(resolvedTranscript = transcript) }

        val cleanText = MarqueeLayout.clean(profile.text)
        val layout = MarqueeLayout.fit(cleanText, profile.size)
        val isStatic = profile.mode != "scroll_left"
        val isBlink = profile.mode == "blink"
        if (isStatic && !layout.fits) {
            return VoiceExecutionResult.Failure("Nội dung của $displayLabel vượt khung 64×32.", transcript)
        }

        onProgress(VoiceExecutionProgress.SendingToLed("Đang chiếu $displayLabel lên LED..."))

        return coroutineScope {
            val ack = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(if (isStatic) UPLOAD_ACK_TIMEOUT_MS else MARQUEE_ACK_TIMEOUT_MS) {
                    bleUseCases.getTelemetryEvent().first {
                        if (isStatic) it is TelemetryEvent.UploadComplete || it is TelemetryEvent.UploadError
                        else it is TelemetryEvent.MarqueeActive && it.text == cleanText
                    }
                }
            }

            if (isStatic) {
                val color = (0xff shl 24) or (profile.r shl 16) or (profile.g shl 8) or profile.b
                if (isBlink) {
                    bleUseCases.uploadProjection(
                        rgb565Data = layout.projection(true, color),
                        width = 64,
                        height = 32,
                        frameCount = 2,
                        frameDelayMs = MarqueeViewModel.blinkDelayMs(profile.blinkSpeed)
                    )
                } else {
                    bleUseCases.uploadProjection(
                        rgb565Data = layout.projection(false, color),
                        width = 64,
                        height = 32
                    )
                }
            } else {
                bleUseCases.sendMarquee(
                    text = cleanText,
                    r = profile.r,
                    g = profile.g,
                    b = profile.b,
                    speed = profile.speed,
                    size = profile.size,
                    rainbow = profile.rainbow,
                    scrollMode = profile.mode
                )
            }

            val event = ack.await()
            if (event is TelemetryEvent.UploadError) {
                VoiceExecutionResult.Failure("LED báo lỗi: ${event.error}", transcript)
            } else {
                VoiceExecutionResult.Success(
                    title = "Đã chiếu $displayLabel",
                    detail = "\"$cleanText\"",
                    resolvedTranscript = transcript
                )
            }
        }
    }

    private suspend fun sendCharacterToLed(
        character: CustomerOwnedCharacterResponse,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val label = character.characterName.ifBlank { character.productName ?: "Nhân vật LED" }
        val delayMs = character.frameDelayMs.coerceIn(1, 65535)
        val cacheKey = "${character.characterId}:${character.previewGifUrl}:$delayMs"

        // Run BLE connection IN PARALLEL with downloading & rasterizing the preview GIF (or reuse RAM cache).
        val (bleFailure, payload) = coroutineScope {
            val bleTask = async { ensureBleConnected(onProgress) }
            val mediaTask = async {
                rasterizedCache.get(cacheKey) ?: run {
                    onProgress(VoiceExecutionProgress.LoadingTarget("Đang tải \"$label\"..."))
                    val bytes = downloadBytes(character.previewGifUrl)
                    rasterizePreviewMedia(bytes, label, delayMs).also {
                        rasterizedCache.put(cacheKey, it)
                    }
                }
            }
            val failure = bleTask.await()
            if (failure != null) {
                mediaTask.cancel()
                failure to null
            } else {
                null to mediaTask.await()
            }
        }

        if (bleFailure != null) {
            return bleFailure.copy(resolvedTranscript = transcript)
        }
        val (rgb565Data, width, height, frameCount) = requireNotNull(payload)

        onProgress(VoiceExecutionProgress.SendingToLed("Đang chiếu \"$label\" lên LED..."))

        return coroutineScope {
            val ack = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(UPLOAD_ACK_TIMEOUT_MS) {
                    bleUseCases.getTelemetryEvent().first {
                        it is TelemetryEvent.UploadComplete || it is TelemetryEvent.UploadError
                    }
                }
            }

            bleUseCases.uploadProjection(
                rgb565Data = rgb565Data,
                width = width,
                height = height,
                frameCount = frameCount,
                frameDelayMs = delayMs
            )

            when (val event = ack.await()) {
                is TelemetryEvent.UploadComplete -> VoiceExecutionResult.Success(
                    title = "Đã chiếu \"$label\"",
                    detail = if (frameCount > 1) "Hoạt ảnh $frameCount khung hình · $width×$height" else "Ảnh tĩnh · $width×$height",
                    resolvedTranscript = transcript
                )
                is TelemetryEvent.UploadError -> VoiceExecutionResult.Failure("LED báo lỗi: ${event.error}", transcript)
                else -> VoiceExecutionResult.Failure("Không nhận được xác nhận từ bảng LED.", transcript)
            }
        }
    }

    private suspend fun rasterizePreviewMedia(
        bytes: ByteArray,
        label: String,
        delayMs: Int
    ): RasterizedPayload = withContext(Dispatchers.Default) {
        val gifFrames = runCatching { GifFrameDecoder.decodeFrames(bytes, delayMs) }.getOrNull()
        val frames = if (!gifFrames.isNullOrEmpty()) {
            gifFrames
        } else {
            val bmp = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) {
                "Không đọc được định dạng ảnh của $label."
            }
            val pixels = IntArray(bmp.width * bmp.height)
            bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            listOf(GifFrameDecoder.DecodedFrame(pixels, bmp.width, bmp.height))
        }

        val docs = frames.map { frame ->
            PhotoRasterizer.process(
                frame.pixels,
                frame.width,
                frame.height,
                PhotoFit.CONTAIN,
                100,
                100,
                dither = false
            )
        }
        val combined = docs.map { it.rgb565() }.reduce { acc, frameBytes -> acc + frameBytes }
        RasterizedPayload(combined, docs.first().width, docs.first().height, docs.size)
    }

    private suspend fun downloadBytes(url: String): ByteArray = withTimeout(DOWNLOAD_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("Không tải được ảnh (HTTP ${response.code}).")
                    response.body?.bytes() ?: error("Phản hồi ảnh trống.")
                }
            } catch (e: IOException) {
                error("Không kết nối được tới máy chủ để tải ảnh. Kiểm tra Internet và thử lại.")
            }
        }
    }

    private data class RasterizedPayload(
        val rgb565: ByteArray,
        val width: Int,
        val height: Int,
        val frameCount: Int
    )

    companion object {
        private const val CHARACTER_CACHE_TTL_MS = 60_000L
        private const val BLE_CONNECT_TIMEOUT_MS = 12_000L
        private const val DOWNLOAD_TIMEOUT_MS = 20_000L
        private const val MARQUEE_ACK_TIMEOUT_MS = 10_000L
        private const val UPLOAD_ACK_TIMEOUT_MS = 30_000L
    }
}
