package com.carled.app.domain.voice

import com.carled.app.core.common.ledError
import com.carled.app.core.common.httpError
import com.carled.app.core.common.userMessage
import com.carled.app.core.common.userError
import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.local.ImageReel
import com.carled.app.data.local.ImageReelSlide
import com.carled.app.data.local.ImageReelStore
import com.carled.app.data.local.TextProfileStore
import com.carled.app.data.local.UserPreferences
import com.carled.app.data.media.GifFrameDecoder
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.LedMode
import com.carled.app.domain.model.MarqueeLayout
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
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.main.PixelDraftStore
import com.carled.app.presentation.screens.marquee.MarqueeViewModel
import com.carled.app.presentation.screens.marquee.QuickProjection
import com.carled.app.presentation.screens.reel.ImageReelProjector
import com.carled.app.presentation.screens.upload.PhotoFit
import com.carled.app.presentation.screens.upload.PhotoRasterizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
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
    data object Effect : VoiceNavigationTarget
    data object VehicleSlots : VoiceNavigationTarget
    data object ImageReels : VoiceNavigationTarget
    data object Commission : VoiceNavigationTarget
    data object Account : VoiceNavigationTarget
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

    @Volatile
    private var cachedOwnedMacsUserId: String? = null
    @Volatile
    private var cachedOwnedMacs: List<String>? = null
    @Volatile
    private var cachedOwnedMacsTimestampMs: Long = 0L

    private val bleConnectMutex = Mutex()
    private val rasterizedCache = object : LruCache<String, RasterizedPayload>(8) {}

    private data class VoiceRestoreTarget(val mode: LedMode, val speed: Int)
    private val timedProjectionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var activeTextTimerJob: Job? = null
    @Volatile
    private var activeRestoreTarget: VoiceRestoreTarget? = null

    private fun cancelActiveTextTimer(clearRestoreTarget: Boolean = true) {
        activeTextTimerJob?.cancel()
        activeTextTimerJob = null
        if (clearRestoreTarget) {
            activeRestoreTarget = null
        }
    }

    /**
     * Silently warms up owned-character cache, owned-device MAC list, and connects to whichever
     * linked LED is currently powered on nearby as soon as the Voice overlay opens.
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
                    val candidates = resolveCandidateMacAddresses(userId, forceRemoteRefresh = true)
                    if (candidates.isEmpty()) return@launch
                    if (bleUseCases.getConnectionState().value is ConnectionState.Connected) return@launch

                    bleConnectMutex.withLock {
                        if (bleUseCases.getConnectionState().value is ConnectionState.Connected) return@withLock

                        val targetMac = if (candidates.size > 1) {
                            // Multiple owned LEDs: scan quickly to pick whichever device is actually nearby/on,
                            // instead of blocking on an offline Device #1.
                            discoverNearbyOwnedMac(candidates)
                        } else {
                            candidates.first()
                        }

                        if (!targetMac.isNullOrBlank()) {
                            connectSingleMac(targetMac, PREWARM_CONNECT_TIMEOUT_MS)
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
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.PhotoUpload, "Đang mở Chiếu ảnh...", command.rawTranscript)

                is VoiceCommand.OpenStudioScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.Studio, "Đang mở Thiết kế...", command.rawTranscript)

                is VoiceCommand.OpenEffectScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.Effect, "Đang mở Đơn sắc...", command.rawTranscript)

                is VoiceCommand.OpenVehicleSlotsScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.VehicleSlots, "Đang mở Ảnh tín hiệu xe...", command.rawTranscript)

                is VoiceCommand.OpenImageReelsScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.ImageReels, "Đang mở Cuộn ảnh...", command.rawTranscript)

                is VoiceCommand.OpenCommissionScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.Commission, "Đang mở Đặt vẽ...", command.rawTranscript)

                is VoiceCommand.OpenAccountScreen ->
                    VoiceExecutionResult.Navigate(VoiceNavigationTarget.Account, "Đang mở Hồ sơ...", command.rawTranscript)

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
                    executeTextProfileByIndex(
                        userId = userId,
                        oneBasedIndex = command.index,
                        durationSeconds = command.durationSeconds,
                        transcript = command.rawTranscript,
                        onProgress = onProgress
                    )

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

                is VoiceCommand.ProjectImageReelByIndex ->
                    executeImageReelByIndex(userId, command.index, command.rawTranscript, onProgress)

                is VoiceCommand.ProjectImageReelByQuery ->
                    executeImageReelByQuery(
                        userId = userId,
                        commands = parsedCandidates.filterIsInstance<VoiceCommand.ProjectImageReelByQuery>(),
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
                e.userMessage("Không thể thực thi lệnh giọng nói. Hãy thử lại."),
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
                title = "Đang mở Mẫu chữ...",
                resolvedTranscript = primary.rawTranscript
            )
        }
        val profiles = loadAllowedProfiles(userId)
        if (profiles.isEmpty()) {
            return VoiceExecutionResult.Failure("Bạn chưa lưu Mẫu chữ nào trên điện thoại.", primary.rawTranscript)
        }
        if (primary.selectedIndex != null) {
            val idx = primary.selectedIndex
            if (idx !in 1..profiles.size) {
                return VoiceExecutionResult.Failure(
                    "Không tìm thấy Mẫu chữ số $idx (hiện có ${profiles.size} Mẫu chữ).",
                    primary.rawTranscript
                )
            }
            val profile = profiles[idx - 1]
            return VoiceExecutionResult.Navigate(
                target = VoiceNavigationTarget.TextProfiles(profile.id),
                title = "Đang mở Mẫu chữ \"${profile.name}\"...",
                resolvedTranscript = primary.rawTranscript
            )
        }

        val best = bestProfileAcrossCandidates(
            commands.mapNotNull { cmd -> cmd.selectedQuery?.let { q -> cmd.rawTranscript to q } },
            profiles
        ) ?: return VoiceExecutionResult.Failure(
            "Không tìm thấy Mẫu chữ khớp với \"${primary.selectedQuery}\".",
            primary.rawTranscript
        )

        return VoiceExecutionResult.Navigate(
            target = VoiceNavigationTarget.TextProfiles(best.match.item.id),
            title = "Đang mở Mẫu chữ \"${best.match.item.name}\"...",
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
        durationSeconds: Int?,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val profiles = loadAllowedProfiles(userId)
        if (profiles.isEmpty()) {
            return VoiceExecutionResult.Failure("Bạn chưa lưu Mẫu chữ nào trên điện thoại.", transcript)
        }
        if (oneBasedIndex < 1 || oneBasedIndex > profiles.size) {
            return VoiceExecutionResult.Failure(
                "Hiện bạn có ${profiles.size} Mẫu chữ, không tìm thấy Mẫu chữ số $oneBasedIndex.",
                transcript
            )
        }
        val profile = profiles[oneBasedIndex - 1]
        return sendTextProfileToLed(
            profile = profile,
            displayLabel = "Mẫu chữ số $oneBasedIndex (${profile.name})",
            durationSeconds = durationSeconds,
            transcript = transcript,
            onProgress = onProgress
        )
    }

    private suspend fun executeTextProfileByQuery(
        userId: String,
        commands: List<VoiceCommand.ProjectTextProfileByQuery>,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val primary = commands.first()
        val profiles = loadAllowedProfiles(userId)
        if (profiles.isEmpty()) {
            return VoiceExecutionResult.Failure("Bạn chưa lưu Mẫu chữ nào trên điện thoại.", primary.rawTranscript)
        }
        val best = commands.mapNotNull { cmd ->
            VoiceCommandParser.findBestTextProfile(cmd.query, profiles)?.let { match ->
                Triple(cmd, match, match.score)
            }
        }.maxByOrNull { it.third } ?: return VoiceExecutionResult.Failure(
            "Không tìm thấy Mẫu chữ nào khớp với \"${primary.query}\".",
            primary.rawTranscript
        )
        val matchedCmd = best.first
        val matchedProfile = best.second.item
        return sendTextProfileToLed(
            profile = matchedProfile,
            displayLabel = "Mẫu chữ \"${matchedProfile.name}\"",
            durationSeconds = matchedCmd.durationSeconds,
            transcript = matchedCmd.rawTranscript,
            onProgress = onProgress
        )
    }

    private suspend fun executeGalleryCharacter(
        userId: String,
        commands: List<VoiceCommand.ProjectGalleryCharacter>,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val primary = commands.first()
        onProgress(VoiceExecutionProgress.LoadingTarget("Đang tìm \"${primary.query}\" trong Kho ảnh & DIY..."))
        val characters = loadOwnedCharacters(userId, allowStale = true).orEmpty()
        val drafts = withContext(Dispatchers.IO) {
            runCatching {
                PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider, userId).drafts()
            }.getOrDefault(emptyList())
        }
        if (characters.isEmpty() && drafts.isEmpty()) {
            return VoiceExecutionResult.Failure("Kho ảnh và Kho DIY của bạn hiện chưa có ảnh nào.", primary.rawTranscript)
        }

        val queryPairs = commands.map { it.rawTranscript to it.query }
        val bestChar = bestCharacterAcrossCandidates(queryPairs, characters)
        val bestDraft = queryPairs.mapNotNull { (transcript, query) ->
            VoiceCommandParser.findBestDraft(query, drafts)?.let { CandidateMatch(transcript, it) }
        }.maxByOrNull { it.match.score }

        return when {
            bestChar != null && (bestDraft == null || bestChar.match.score >= bestDraft.match.score) ->
                sendCharacterToLed(bestChar.match.item, bestChar.transcript, onProgress)
            bestDraft != null ->
                sendDraftToLed(bestDraft.match.item, bestDraft.transcript, onProgress)
            else -> VoiceExecutionResult.Failure(
                "Không tìm thấy ảnh nào khớp với \"${primary.query}\".",
                primary.rawTranscript
            )
        }
    }

    private suspend fun executeImageReelByIndex(
        userId: String,
        oneBasedIndex: Int,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val reels = withContext(Dispatchers.IO) {
            runCatching { ImageReelStore(context, userId).reels() }.getOrDefault(emptyList())
        }
        if (reels.isEmpty()) {
            return VoiceExecutionResult.Failure("Bạn chưa tạo cuộn ảnh nào.", transcript)
        }
        // Prefer exact default name match (e.g. "Cuộn ảnh 1") since store prepends newest reels;
        // otherwise fall back to 1-based list position.
        val targetNames = setOf(
            "cuon anh $oneBasedIndex",
            "cuon hinh $oneBasedIndex",
            "cuon $oneBasedIndex",
            "cuon anh so $oneBasedIndex"
        )
        val matchedByName = reels.firstOrNull {
            VoiceCommandParser.normalizeVietnamese(it.name) in targetNames
        }
        val targetReel = matchedByName ?: reels.getOrNull(oneBasedIndex - 1)
            ?: return VoiceExecutionResult.Failure(
                "Hiện bạn có ${reels.size} cuộn ảnh, không tìm thấy cuộn số $oneBasedIndex.",
                transcript
            )
        return sendImageReelToLed(targetReel, transcript, onProgress)
    }

    private suspend fun executeImageReelByQuery(
        userId: String,
        commands: List<VoiceCommand.ProjectImageReelByQuery>,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        val primary = commands.first()
        val reels = withContext(Dispatchers.IO) {
            runCatching { ImageReelStore(context, userId).reels() }.getOrDefault(emptyList())
        }
        if (reels.isEmpty()) {
            return VoiceExecutionResult.Failure("Bạn chưa tạo cuộn ảnh nào.", primary.rawTranscript)
        }
        val best = commands.mapNotNull { cmd ->
            VoiceCommandParser.findBestImageReel(cmd.query, reels)?.let { CandidateMatch(cmd.rawTranscript, it) }
        }.maxByOrNull { it.match.score } ?: return VoiceExecutionResult.Failure(
            "Không tìm thấy cuộn ảnh nào khớp với \"${primary.query}\".",
            primary.rawTranscript
        )
        return sendImageReelToLed(best.match.item, best.transcript, onProgress)
    }

    private suspend fun sendImageReelToLed(
        reel: ImageReel,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        cancelActiveTextTimer()
        ensureBleConnected(onProgress)?.let { return it.copy(resolvedTranscript = transcript) }
        val slideCount = reel.slides.size.coerceAtMost(ImageReelStore.MAX_SLIDES_PER_REEL)
        onProgress(VoiceExecutionProgress.SendingToLed("Đang chiếu cuộn \"${reel.name}\" ($slideCount ảnh)..."))
        return ImageReelProjector.project(reel, bleUseCases).fold(
            onSuccess = {
                VoiceExecutionResult.Success(
                    title = "Đã chiếu cuộn \"${reel.name}\"",
                    detail = "$slideCount ảnh · ${reel.intervalSeconds}s/ảnh",
                    resolvedTranscript = transcript
                )
            },
            onFailure = {
                VoiceExecutionResult.Failure(it.userMessage("Không thể chiếu cuộn ảnh."), transcript)
            }
        )
    }

    private suspend fun sendDraftToLed(
        draft: PixelDraft,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        cancelActiveTextTimer()
        ensureBleConnected(onProgress)?.let { return it.copy(resolvedTranscript = transcript) }
        onProgress(VoiceExecutionProgress.SendingToLed("Đang chiếu bản vẽ \"${draft.name}\"..."))
        val singleReel = ImageReel(
            id = draft.id,
            name = draft.name,
            intervalSeconds = 3,
            slides = listOf(ImageReelSlide(draft.id, draft.name, draft.document))
        )
        return ImageReelProjector.project(singleReel, bleUseCases).fold(
            onSuccess = {
                VoiceExecutionResult.Success(
                    title = "Đã chiếu \"${draft.name}\"",
                    detail = "Bản vẽ DIY (${draft.document.width}×${draft.document.height})",
                    resolvedTranscript = transcript
                )
            },
            onFailure = {
                VoiceExecutionResult.Failure(it.userMessage("Không thể chiếu bản vẽ DIY."), transcript)
            }
        )
    }

    private suspend fun executeSetPower(
        on: Boolean,
        transcript: String,
        onProgress: (VoiceExecutionProgress) -> Unit
    ): VoiceExecutionResult {
        cancelActiveTextTimer()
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
        cancelActiveTextTimer()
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

        val userId = userPreferences.getUserId()?.takeIf { it.isNotBlank() }
        onProgress(VoiceExecutionProgress.ConnectingLed(null))

        return bleConnectMutex.withLock {
            if (bleUseCases.getConnectionState().value is ConnectionState.Connected) {
                return@withLock null
            }

            val candidates = resolveCandidateMacAddresses(userId, forceRemoteRefresh = false)
            if (candidates.isEmpty()) {
                return@withLock VoiceExecutionResult.Failure(
                    "Chưa có thiết bị LED nào được liên kết. Hãy mở app và kết nối LED 1 lần trước."
                )
            }

            // Build an ordered attempt list:
            // 1. If user owns 2+ devices, run a fast BLE scan (~2.8s) to immediately detect whichever
            //    owned LED is powered on nearby (e.g. Device #2 when Device #1 is off).
            // 2. Fall back to trying remaining linked devices one-by-one if scan didn't catch it or lacks permission.
            val nearbyMac = if (candidates.size > 1) {
                discoverNearbyOwnedMac(candidates)
            } else {
                null
            }

            val orderedMacs = buildList {
                if (!nearbyMac.isNullOrBlank()) add(nearbyMac)
                candidates.forEach { mac ->
                    if (none { it.equals(mac, ignoreCase = true) }) add(mac)
                }
            }

            var lastError: String? = null
            val perAttemptTimeout = if (orderedMacs.size > 1) BLE_MULTI_TRY_TIMEOUT_MS else BLE_CONNECT_TIMEOUT_MS

            for ((index, mac) in orderedMacs.withIndex()) {
                onProgress(VoiceExecutionProgress.ConnectingLed(mac))
                val attemptError = connectSingleMac(mac, perAttemptTimeout)
                if (attemptError == null) {
                    return@withLock null
                }
                lastError = attemptError.message

                // Stop immediately on phone-level blockers (Bluetooth off or missing BLUETOOTH_CONNECT permission).
                if (attemptError.phoneBlocked) {
                    return@withLock VoiceExecutionResult.Failure(attemptError.message)
                }

                // Short pause before next GATT connect attempt to avoid Android GATT 133 collisions.
                if (index < orderedMacs.lastIndex) {
                    delay(150L)
                }
            }

            val message = if (orderedMacs.size == 1) {
                lastError ?: ledUnreachable(orderedMacs.first())
            } else {
                "Không kết nối được với thiết bị LED nào trong ${orderedMacs.size} thiết bị đã liên kết. Kiểm tra nguồn LED và Bluetooth."
            }
            VoiceExecutionResult.Failure(message)
        }
    }

    /**
     * Scans briefly in LOW_LATENCY mode and returns the first nearby owned device MAC.
     * If multiple owned devices are advertising nearby simultaneously, prefers the last connected MAC,
     * otherwise picks the strongest RSSI (already sorted descending by CarLedBleManager).
     */
    private suspend fun discoverNearbyOwnedMac(candidates: List<String>): String? {
        val candidateSet = candidates.map { it.uppercase() }.toSet()
        val preferredMac = candidates.firstOrNull()?.uppercase()

        fun pickBestMatch(devices: List<com.carled.app.domain.model.ble.BleDeviceModel>): String? {
            val matched = devices.filter { it.macAddress.trim().uppercase() in candidateSet }
            if (matched.isEmpty()) return null
            if (preferredMac != null) {
                matched.firstOrNull { it.macAddress.trim().uppercase() == preferredMac }?.let { return it.macAddress }
            }
            return matched.first().macAddress
        }

        // Always perform a fresh scan (CarLedBleManager.startScan clears stale scan results)
        // so powered-off devices from earlier sessions are never mistakenly selected.
        if (bleUseCases.getConnectionState().value !is ConnectionState.Disconnected) {
            bleUseCases.disconnectDevice()
            withTimeoutOrNull(500L) {
                bleUseCases.getConnectionState().first { it is ConnectionState.Disconnected }
            }
        }

        bleUseCases.scanDevices()
        // If startScan failed immediately (e.g. missing BLUETOOTH_SCAN / Location / BT off), skip scan cleanly.
        if (bleUseCases.getConnectionState().value is ConnectionState.Error) {
            return null
        }

        return try {
            withTimeoutOrNull(BLE_SCAN_DISCOVERY_TIMEOUT_MS) {
                var found: String? = null
                bleUseCases.getScannedDevices().first { devices ->
                    found = pickBestMatch(devices)
                    found != null || bleUseCases.getConnectionState().value is ConnectionState.Error
                }
                found
            }
        } finally {
            runCatching { bleUseCases.stopScan() }
        }
    }

    /**
     * Connects to one specific MAC and waits for Connected / Error / timeout.
     * Always cleans up the GATT attempt on timeout so subsequent MAC attempts start cleanly.
     * Returns null on success, or the error on failure.
     */
    private suspend fun connectSingleMac(mac: String, timeoutMs: Long): ConnectionState.Error? {
        if (bleUseCases.getConnectionState().value is ConnectionState.Connected) {
            return null
        }

        // Abort any leftover scan, stale Connecting, or stale Error state before dialing this MAC
        // so the Flow waiter below never immediately reads an Error emitted by a previous MAC.
        runCatching { bleUseCases.stopScan() }
        if (bleUseCases.getConnectionState().value !is ConnectionState.Disconnected) {
            bleUseCases.disconnectDevice()
            withTimeoutOrNull(500L) {
                bleUseCases.getConnectionState().first { it is ConnectionState.Disconnected }
            }
        }

        bleUseCases.connectDevice(mac)

        return try {
            val state = withTimeout(timeoutMs) {
                bleUseCases.getConnectionState().first {
                    it is ConnectionState.Connected || it is ConnectionState.Error
                }
            }
            when (state) {
                is ConnectionState.Connected -> null
                is ConnectionState.Error -> {
                    bleUseCases.disconnectDevice()
                    state
                }
                else -> {
                    bleUseCases.disconnectDevice()
                    ConnectionState.Error(ledUnreachable(mac))
                }
            }
        } catch (_: TimeoutCancellationException) {
            bleUseCases.disconnectDevice()
            ConnectionState.Error(ledUnreachable(mac))
        }
    }

    private fun ledUnreachable(mac: String): String = userError(
        "Không kết nối được với bảng LED. Kiểm tra nguồn LED và Bluetooth.",
        "Không kết nối được với bảng LED ($mac). Kiểm tra nguồn LED và Bluetooth."
    )

    /**
     * Returns ALL linked/owned MAC addresses in priority order:
     * 1. Last successfully connected device MAC (if any)
     * 2. All owned devices from local cache + remote API (refreshed every 60s)
     */
    private suspend fun resolveCandidateMacAddresses(
        userId: String?,
        forceRemoteRefresh: Boolean
    ): List<String> {
        val result = LinkedHashSet<String>()

        userPreferences.getLastDeviceMac()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.uppercase()
            ?.let { result.add(it) }

        val cached = (deviceRepository.getOwnedDevicesFromCache() as? Resource.Success)?.data
        cached?.forEach { device ->
            device.macAddress.trim().takeIf { it.isNotEmpty() }?.uppercase()?.let { result.add(it) }
        }

        val now = System.currentTimeMillis()
        val hasFreshRemote = !forceRemoteRefresh &&
            userId != null &&
            cachedOwnedMacsUserId == userId &&
            cachedOwnedMacs != null &&
            (now - cachedOwnedMacsTimestampMs) < DEVICE_CACHE_TTL_MS

        if (hasFreshRemote) {
            cachedOwnedMacs?.forEach { result.add(it) }
        } else {
            val remote = (deviceRepository.getOwnedDevices() as? Resource.Success)?.data
            if (remote != null) {
                val remoteMacs = remote
                    .mapNotNull { it.macAddress.trim().takeIf { m -> m.isNotEmpty() }?.uppercase() }
                    .distinct()
                if (userId != null) {
                    cachedOwnedMacsUserId = userId
                    cachedOwnedMacs = remoteMacs
                    cachedOwnedMacsTimestampMs = System.currentTimeMillis()
                }
                remoteMacs.forEach { result.add(it) }
            }
        }

        return result.toList()
    }

    private suspend fun sendTextProfileToLed(
        profile: TextProfile,
        displayLabel: String,
        durationSeconds: Int?,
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

        val clampedSeconds = durationSeconds?.coerceIn(1, MAX_VOICE_TEXT_DURATION_SECONDS)
        val previousRestore = activeRestoreTarget
        cancelActiveTextTimer(clearRestoreTarget = clampedSeconds == null)

        val ledBefore = bleUseCases.getLedState().value
        val restoreTarget = if (clampedSeconds != null) {
            previousRestore?.let {
                VoiceRestoreTarget(QuickProjection.restoreModeFor(it.mode, profile.mode), it.speed)
            } ?: VoiceRestoreTarget(QuickProjection.restoreModeFor(ledBefore.currentMode, profile.mode), ledBefore.speed)
        } else {
            null
        }

        val progressSuffix = clampedSeconds?.let { " ($it giây)" }.orEmpty()
        onProgress(VoiceExecutionProgress.SendingToLed("Đang chiếu $displayLabel$progressSuffix lên LED..."))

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
                VoiceExecutionResult.Failure(ledError(event.error), transcript)
            } else {
                if (clampedSeconds != null && restoreTarget != null) {
                    activeRestoreTarget = restoreTarget
                    val modeAtShow = bleUseCases.getLedState().value.currentMode
                    activeTextTimerJob = timedProjectionScope.launch {
                        delay(clampedSeconds * 1_000L)
                        val currentMode = bleUseCases.getLedState().value.currentMode
                        if (QuickProjection.shouldRestore(modeAtShow, currentMode) &&
                            bleUseCases.getConnectionState().value is ConnectionState.Connected
                        ) {
                            runCatching {
                                bleUseCases.sendModeCommand(restoreTarget.mode, restoreTarget.speed)
                            }
                        }
                        activeRestoreTarget = null
                        activeTextTimerJob = null
                    }
                }
                val durationLabel = clampedSeconds?.let { "Trong $it giây" } ?: "Không giới hạn"
                VoiceExecutionResult.Success(
                    title = "Đã chiếu $displayLabel",
                    detail = "\"$cleanText\" · $durationLabel",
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
        cancelActiveTextTimer()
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
                is TelemetryEvent.UploadError -> VoiceExecutionResult.Failure(ledError(event.error), transcript)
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
                    if (!response.isSuccessful) error(httpError("Không tải được ảnh.", response.code))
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
        private const val DEVICE_CACHE_TTL_MS = 60_000L
        private const val BLE_SCAN_DISCOVERY_TIMEOUT_MS = 2_800L
        private const val PREWARM_CONNECT_TIMEOUT_MS = 5_000L
        private const val BLE_MULTI_TRY_TIMEOUT_MS = 5_000L
        private const val BLE_CONNECT_TIMEOUT_MS = 10_000L
        private const val DOWNLOAD_TIMEOUT_MS = 20_000L
        private const val MARQUEE_ACK_TIMEOUT_MS = 10_000L
        private const val UPLOAD_ACK_TIMEOUT_MS = 30_000L
        private const val MAX_VOICE_TEXT_DURATION_SECONDS = 300
    }
}
