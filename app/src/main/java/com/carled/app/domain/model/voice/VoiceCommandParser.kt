package com.carled.app.domain.model.voice

import com.carled.app.data.local.ImageReel
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.TextProfile
import com.carled.app.presentation.screens.main.PixelDraft
import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

sealed interface VoiceCommand {
    val rawTranscript: String

    // --- Open UI screens (navigate only, do NOT push to LED) ---

    data class OpenGalleryScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenTextProfilesScreen(
        val selectedIndex: Int? = null,
        val selectedQuery: String? = null,
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenCharacterScreen(
        val query: String,
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenHomeScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenControlScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenPhotoUploadScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenStudioScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenEffectScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenVehicleSlotsScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenImageReelsScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenCommissionScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    data class OpenAccountScreen(
        override val rawTranscript: String
    ) : VoiceCommand

    // --- Project / Push directly to LED hardware ---

    data class ProjectTextProfileByIndex(
        val index: Int,
        val durationSeconds: Int? = null,
        override val rawTranscript: String
    ) : VoiceCommand

    data class ProjectTextProfileByQuery(
        val query: String,
        val durationSeconds: Int? = null,
        override val rawTranscript: String
    ) : VoiceCommand

    data class ProjectGalleryCharacter(
        val query: String,
        override val rawTranscript: String
    ) : VoiceCommand

    data class ProjectImageReelByIndex(
        val index: Int,
        override val rawTranscript: String
    ) : VoiceCommand

    data class ProjectImageReelByQuery(
        val query: String,
        override val rawTranscript: String
    ) : VoiceCommand

    // --- Direct LED Hardware Control (no firmware change needed) ---

    data class SetLedPower(
        val on: Boolean,
        override val rawTranscript: String
    ) : VoiceCommand

    data class SetLedBrightnessPercent(
        val percent: Int,
        override val rawTranscript: String
    ) : VoiceCommand

    data class AdjustLedBrightness(
        val deltaPercent: Int,
        override val rawTranscript: String
    ) : VoiceCommand

    data class ClearLedScreen(
        override val rawTranscript: String
    ) : VoiceCommand
}

data class FuzzyMatchResult<T>(
    val item: T,
    val score: Double
)

object VoiceCommandParser {

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val WAKE_PREFIX_REGEX = Regex(
        "^(?:(?:ok|okay|hey|oi|chao)\\s+google\\s+|(?:ok|hey)\\s+lumintra\\s+)?(?:hay\\s+|vui\\s+long\\s+|giup\\s+toi\\s+|cho\\s+toi\\s+)?"
    )

    private val PROJECT_VERB_REGEX = Regex(
        "^(?:chieu|hien\\s+thi|hien|phat|day|bat|doi|chuyen|load|chay|gui)(?:\\s+(?:sang|qua|len|ra|nhanh|ngay|giup|ho))?\\s+"
    )

    private val OPEN_VERB_REGEX = Regex(
        "^(?:mo|vao|xem|ve|di\\s+toi|toi|den)(?:\\s+(?:trang(?!\\s+chu\\b)|man\\s+hinh(?!\\s+chinh\\b)|muc|tab))?\\s+"
    )

    private val EXPLICIT_LED_TARGET_REGEX = Regex(
        "(?:^|\\s)(?:len\\s+(?:bang\\s+|tam\\s+|den\\s+)?(?:led|man\\s+hinh|thiet\\s+bi)|len\\s+led|len\\s+den|len\\s+bang|chieu\\s+len|len$)(?:\\s+(?:di|nhe|nha|giup|voi))?(?:$|\\s+(?:trong|khoang|tam|khong\\s+gioi\\s+han|vinh\\s+vien|\\d+\\s*(?:giay|s|phut)))"
    )

    private val TRAILING_LED_NOISE_REGEX = Regex(
        "\\s+(?:len|tren|vao|ra|cho)?\\s*(?:(?:bang\\s+|tam\\s+|den\\s+)?(?:led|man\\s+hinh|thiet\\s+bi)|len)(?:\\s+(?:di|nhe|nha|giup|voi))?$"
    )

    private val PROFILE_PREFIX_REGEX = Regex(
        "^(?:(?:danh\\s+sach\\s+)?(?:ho\\s+so|profile|pro\\s*file|mau|van\\s+ban|chu|text)\\s*)+"
    )

    private val REEL_PREFIX_REGEX = Regex(
        "^(?:(?:danh\\s+sach\\s+)?(?:cuon\\s+anh|cuon\\s+hinh|cuon|slide\\s+anh|slideshow|trinh\\s+chieu)\\s*)+"
    )

    private val GALLERY_PREFIX_REGEX = Regex(
        "^(?:(?:hinh\\s+anh|hinh\\s+nen|hinh|anh|nhan\\s+vat|character|kho\\s+anh|kho\\s+hinh|thu\\s+vien|gallery|bo\\s+suu\\s+tap|san\\s+pham|thiet\\s+ke|ban\\s+ve|diy)\\s*)+"
    )

    private val INDEX_NUMBER_REGEX = Regex("(?:^|\\s)(?:so|thu|no|#)?\\s*(\\d+)(?:\\s|$)")
    private val ANY_NUMBER_REGEX = Regex("(\\d+)")
    private val PURE_DIGIT_INDEX_REGEX = Regex("^(?:so|thu|no|#)?\\s*(\\d+)$")
    private val UNLIMITED_DURATION_REGEX = Regex(
        "(?:\\s+(?:trong|voi|che\\s+do))?\\s+(?:khong\\s+gioi\\s+han(?:\\s+thoi\\s+gian)?|vinh\\s+vien|mai\\s+mai|lien\\s+tuc)$"
    )
    private val DIGIT_MIN_SEC_DURATION_REGEX = Regex(
        "(?:^|\\s)(?:trong\\s+(?:vong\\s+)?|khoang\\s+|tam\\s+)?(\\d+)\\s*phut(?:\\s+(\\d+)\\s*(?:giay|s))?\\s*$"
    )
    private val DIGIT_SEC_DURATION_REGEX = Regex(
        "(?:^|\\s)(?:trong\\s+(?:vong\\s+)?|khoang\\s+|tam\\s+)?(\\d+)\\s*(?:giay|s)\\s*$"
    )
    private val HALF_MINUTE_DURATION_REGEX = Regex(
        "(?:^|\\s)(?:trong\\s+(?:vong\\s+)?|khoang\\s+|tam\\s+)?nua\\s+phut\\s*$"
    )
    private val ONE_AND_HALF_MINUTE_REGEX = Regex(
        "(?:^|\\s)(?:trong\\s+(?:vong\\s+)?|khoang\\s+|tam\\s+)?(?:1|mot)\\s+phut\\s+ruoi\\s*$"
    )

    private val POWER_ON_REGEX = Regex(
        "^(?:bat|mo)\\s+(?:nguon\\s+)?(?:bang\\s+|tam\\s+)?(?:den\\s+led|led|den)(?:\\s+(?:len|di|nhe|nha))?$"
    )
    private val POWER_OFF_REGEX = Regex(
        "^(?:tat|ngat|dong)\\s+(?:nguon\\s+)?(?:bang\\s+|tam\\s+)?(?:den\\s+led|led|den)(?:\\s+(?:di|nhe|nha))?$"
    )
    private val CLEAR_SCREEN_REGEX = Regex(
        "^(?:xoa|don|lam\\s+sach)\\s+(?:man\\s+hinh|bang\\s+led|led|canvas|hinh\\s+dang\\s+chieu)(?:\\s+(?:led|di|nhe|nha))?$"
    )
    private val BRIGHTNESS_UP_REGEX = Regex(
        "^(?:tang|nang|mo\\s+rong)\\s+(?:do\\s+sang|anh\\s+sang|sang)(?:\\s+(?:led|den|len|them))?$"
    )
    private val BRIGHTNESS_DOWN_REGEX = Regex(
        "^(?:giam|ha)\\s+(?:do\\s+sang|anh\\s+sang|sang)(?:\\s+(?:led|den|xuong|bot))?$"
    )
    private val BRIGHTNESS_SET_PREFIX_REGEX = Regex(
        "^(?:(?:dat|chinh|set|doi|bat|chuyen|de)\\s+)?(?:do\\s+sang|anh\\s+sang)(?:\\s+(?:led|den|bang\\s+led))?\\s+(.+)$"
    )

    private val GALLERY_SCREEN_KEYWORDS = listOf(
        "kho anh", "kho hinh", "thu vien", "gallery", "bo suu tap", "kho nhan vat"
    )
    private val PROFILE_KEYWORDS = listOf(
        "mau chu", "profile", "pro file", "text", "van ban", "chu chay", "chu so"
    )
    private val REEL_KEYWORDS = listOf(
        "cuon anh", "cuon hinh", "cuon", "slide anh", "slideshow", "trinh chieu"
    )
    private val IMAGE_KEYWORDS = listOf(
        "hinh anh", "hinh", "anh", "nhan vat", "character", "thiet ke", "ban ve", "diy"
    )
    private val HOME_KEYWORDS = listOf("trang chu", "home", "man hinh chinh")
    private val CONTROL_KEYWORDS = listOf("thiet bi", "thiet bi cua toi", "quan ly thiet bi", "dieu khien", "ket noi led", "ket noi")
    private val PHOTO_UPLOAD_KEYWORDS = listOf("chieu anh", "tai anh", "up anh", "upload anh", "anh ca nhan")
    private val STUDIO_KEYWORDS = listOf("thiet ke", "tu thiet ke", "ve", "studio", "ve pixel", "tao anh", "diy")
    private val EFFECT_KEYWORDS = listOf("don sac", "mau don sac", "hieu ung", "mau nen")
    private val VEHICLE_SLOTS_KEYWORDS = listOf("tin hieu xe", "anh tin hieu xe", "xi nhan", "den xe", "can")
    private val COMMISSION_KEYWORDS = listOf("dat ve", "commission", "dich vu", "thue ve")
    private val ACCOUNT_KEYWORDS = listOf("ho so", "ho so ca nhan", "tai khoan", "ca nhan")

    private val VIETNAMESE_NUMBER_WORDS: List<Pair<String, Int>> = listOf(
        "mot tram" to 100,
        "chin muoi" to 90,
        "tam muoi" to 80,
        "bay muoi" to 70,
        "sau muoi" to 60,
        "nam muoi" to 50,
        "bon muoi" to 40,
        "ba muoi" to 30,
        "hai muoi" to 20,
        "muoi chin" to 19,
        "muoi tam" to 18,
        "muoi bay" to 17,
        "muoi sau" to 16,
        "muoi lam" to 15,
        "muoi nam" to 15,
        "muoi bon" to 14,
        "muoi tu" to 14,
        "muoi ba" to 13,
        "muoi hai" to 12,
        "muoi mot" to 11,
        "muoi" to 10,
        "chin" to 9,
        "tam" to 8,
        "bay" to 7,
        "sau" to 6,
        "nam" to 5,
        "lam" to 5,
        "bon" to 4,
        "tu" to 4,
        "ba" to 3,
        "hai" to 2,
        "mot" to 1
    )

    fun normalizeVietnamese(input: String): String {
        val replacedD = input
            .replace('đ', 'd')
            .replace('Đ', 'D')
        val decomposed = Normalizer.normalize(replacedD, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "")
            .lowercase(Locale.ROOT)
            .let { NON_ALNUM_REGEX.replace(it, " ") }
            .let { MULTI_SPACE_REGEX.replace(it, " ") }
            .trim()
    }

    private fun containsWholePhrase(text: String, phrase: String): Boolean =
        text == phrase || text.startsWith("$phrase ") || text.contains(" $phrase ") || text.endsWith(" $phrase")

    private fun startsWithWholePhrase(text: String, phrase: String): Boolean =
        text == phrase || text.startsWith("$phrase ")

    /**
     * Strict keyword-driven parser:
     * - Commands MUST start with a recognized action keyword ("mở", "vào", "xem", "chiếu", "hiển thị",
     *   "đổi", "bật", "tắt", "độ sáng", "tăng/giảm độ sáng", "xóa màn hình").
     * - Anything unrecognized returns null so the app reports "Lệnh không hợp lệ" instead of guessing.
     */
    fun parse(rawTranscript: String): VoiceCommand? {
        val normalized = normalizeVietnamese(rawTranscript)
        if (normalized.isEmpty()) return null

        val afterWake = normalized.replace(WAKE_PREFIX_REGEX, "").trim().ifEmpty { normalized }

        // --- 0. Direct LED Hardware Controls (Power / Brightness / Clear) ---
        if (POWER_OFF_REGEX.matches(afterWake)) {
            return VoiceCommand.SetLedPower(on = false, rawTranscript = rawTranscript)
        }
        if (POWER_ON_REGEX.matches(afterWake)) {
            return VoiceCommand.SetLedPower(on = true, rawTranscript = rawTranscript)
        }
        if (CLEAR_SCREEN_REGEX.matches(afterWake)) {
            return VoiceCommand.ClearLedScreen(rawTranscript = rawTranscript)
        }
        if (BRIGHTNESS_UP_REGEX.matches(afterWake)) {
            return VoiceCommand.AdjustLedBrightness(deltaPercent = +20, rawTranscript = rawTranscript)
        }
        if (BRIGHTNESS_DOWN_REGEX.matches(afterWake)) {
            return VoiceCommand.AdjustLedBrightness(deltaPercent = -20, rawTranscript = rawTranscript)
        }
        BRIGHTNESS_SET_PREFIX_REGEX.matchEntire(afterWake)?.let { match ->
            val valuePart = match.groupValues[1].trim()
            val percent = parseBrightnessPercent(valuePart)
            if (percent != null) {
                return VoiceCommand.SetLedBrightnessPercent(percent = percent, rawTranscript = rawTranscript)
            }
            return null
        }

        val startsWithProjectVerb = PROJECT_VERB_REGEX.containsMatchIn(afterWake)
        val hasExplicitLedTarget = EXPLICIT_LED_TARGET_REGEX.containsMatchIn(afterWake)
        val startsWithOpenVerb = !startsWithProjectVerb && OPEN_VERB_REGEX.containsMatchIn(afterWake)

        // Require an explicit action keyword; do not guess on arbitrary speech.
        if (!startsWithProjectVerb && !startsWithOpenVerb) {
            return null
        }

        val isProjectIntent = startsWithProjectVerb || hasExplicitLedTarget

        val body = when {
            startsWithProjectVerb -> afterWake.replace(PROJECT_VERB_REGEX, "")
            else -> afterWake.replace(OPEN_VERB_REGEX, "")
        }.replace(TRAILING_LED_NOISE_REGEX, "").trim()

        if (body.isEmpty()) return null

        // --- 1. Screen navigation commands (Mở / Vào / Xem ...) ---
        if (!isProjectIntent) {
            if (GALLERY_SCREEN_KEYWORDS.any { body == it }) {
                return VoiceCommand.OpenGalleryScreen(rawTranscript)
            }
            if (HOME_KEYWORDS.any { body == it }) {
                return VoiceCommand.OpenHomeScreen(rawTranscript)
            }
            if (PHOTO_UPLOAD_KEYWORDS.any { body == it }) {
                return VoiceCommand.OpenPhotoUploadScreen(rawTranscript)
            }
            if (STUDIO_KEYWORDS.any { body == it }) {
                return VoiceCommand.OpenStudioScreen(rawTranscript)
            }
            if (CONTROL_KEYWORDS.any { body == it }) {
                return VoiceCommand.OpenControlScreen(rawTranscript)
            }
            if (EFFECT_KEYWORDS.any { body == it }) {
                return VoiceCommand.OpenEffectScreen(rawTranscript)
            }
            if (VEHICLE_SLOTS_KEYWORDS.any { body == it }) {
                return VoiceCommand.OpenVehicleSlotsScreen(rawTranscript)
            }
            if (REEL_KEYWORDS.any { startsWithWholePhrase(body, it) } || startsWithWholePhrase(body, "danh sach cuon")) {
                return VoiceCommand.OpenImageReelsScreen(rawTranscript)
            }
            if (COMMISSION_KEYWORDS.any { body == it }) {
                return VoiceCommand.OpenCommissionScreen(rawTranscript)
            }
            if (ACCOUNT_KEYWORDS.any { body == it }) {
                return VoiceCommand.OpenAccountScreen(rawTranscript)
            }

            if (PROFILE_KEYWORDS.any { startsWithWholePhrase(body, it) }) {
                val number = extractSpokenOrDigitNumber(body)
                if (number != null && number > 0) {
                    return VoiceCommand.OpenTextProfilesScreen(
                        selectedIndex = number,
                        rawTranscript = rawTranscript
                    )
                }
                val profileQuery = body
                    .replace(PROFILE_PREFIX_REGEX, "")
                    .replace(Regex("^(?:ten\\s+|la\\s+|cua\\s+)+"), "")
                    .trim()
                return VoiceCommand.OpenTextProfilesScreen(
                    selectedQuery = profileQuery.takeIf { it.isNotEmpty() },
                    rawTranscript = rawTranscript
                )
            }

            if (IMAGE_KEYWORDS.any { startsWithWholePhrase(body, it) }) {
                val imageQuery = body
                    .replace(GALLERY_PREFIX_REGEX, "")
                    .replace(Regex("^(?:trong\\s+gallery\\s+|o\\s+gallery\\s+|co\\s+ten\\s+la\\s+|ten\\s+la\\s+|ten\\s+)+"), "")
                    .trim()
                return if (imageQuery.isEmpty()) {
                    VoiceCommand.OpenGalleryScreen(rawTranscript)
                } else {
                    VoiceCommand.OpenCharacterScreen(imageQuery, rawTranscript)
                }
            }

            return null
        }

        // --- 2. Projection commands (Chiếu / Hiển thị / Đổi / Bật / Mở ... lên LED) ---
        val mentionsReel = REEL_KEYWORDS.any { containsWholePhrase(body, it) }
        val mentionsProfile = PROFILE_KEYWORDS.any { containsWholePhrase(body, it) }
        val mentionsImage = IMAGE_KEYWORDS.any { containsWholePhrase(body, it) }

        if (mentionsReel) {
            val afterPrefix = body
                .replace(REEL_PREFIX_REGEX, "")
                .replace(Regex("^(?:ten\\s+|la\\s+|cua\\s+)+"), "")
                .trim()
            val pureIndex = extractPureIndex(afterPrefix)
            if (pureIndex != null && pureIndex > 0) {
                return VoiceCommand.ProjectImageReelByIndex(pureIndex, rawTranscript)
            }
            return if (afterPrefix.isNotEmpty()) {
                VoiceCommand.ProjectImageReelByQuery(afterPrefix, rawTranscript)
            } else {
                null
            }
        }

        if (mentionsProfile && !mentionsImage) {
            val (bodyWithoutDuration, durationSeconds) = extractDurationClause(body)
            val cleanedBody = bodyWithoutDuration.replace(TRAILING_LED_NOISE_REGEX, "").trim()
            val afterPrefix = cleanedBody
                .replace(PROFILE_PREFIX_REGEX, "")
                .replace(Regex("^(?:ten\\s+|la\\s+|cua\\s+)+"), "")
                .trim()
            val pureIndex = extractPureIndex(afterPrefix)
            if (pureIndex != null && pureIndex > 0) {
                return VoiceCommand.ProjectTextProfileByIndex(
                    index = pureIndex,
                    durationSeconds = durationSeconds,
                    rawTranscript = rawTranscript
                )
            }
            return if (afterPrefix.isNotEmpty()) {
                VoiceCommand.ProjectTextProfileByQuery(
                    query = afterPrefix,
                    durationSeconds = durationSeconds,
                    rawTranscript = rawTranscript
                )
            } else {
                null
            }
        }

        if (mentionsImage) {
            val cleanedQuery = body
                .replace(GALLERY_PREFIX_REGEX, "")
                .replace(Regex("^(?:trong\\s+gallery\\s+|o\\s+gallery\\s+|co\\s+ten\\s+la\\s+|ten\\s+la\\s+|ten\\s+)+"), "")
                .trim()
            return if (cleanedQuery.isNotEmpty()) {
                VoiceCommand.ProjectGalleryCharacter(cleanedQuery, rawTranscript)
            } else {
                null
            }
        }

        return null
    }

    private fun parseBrightnessPercent(valuePart: String): Int? {
        if (valuePart.contains("toi da") || valuePart.contains("cao nhat") || valuePart.contains("het co") || valuePart == "max") {
            return 100
        }
        if (valuePart.contains("toi thieu") || valuePart.contains("thap nhat") || valuePart == "min") {
            return 10
        }
        if (valuePart.contains("trung binh") || valuePart.contains("mot nua")) {
            return 50
        }
        ANY_NUMBER_REGEX.find(valuePart)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it.coerceIn(0, 100)
        }
        val cleaned = valuePart
            .replace(Regex("\\b(?:phan\\s+tram|muc|la|thanh|ve|xuong|len)\\b"), " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        for ((word, value) in VIETNAMESE_NUMBER_WORDS) {
            if (cleaned == word) {
                return value.coerceIn(0, 100)
            }
        }
        return null
    }

    fun extractSpokenOrDigitNumber(normalizedText: String): Int? {
        INDEX_NUMBER_REGEX.find(normalizedText)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it
        }
        val padded = " $normalizedText "
        for ((word, value) in VIETNAMESE_NUMBER_WORDS) {
            if (padded.contains(" so $word ") || padded.contains(" thu $word ") || normalizedText.endsWith(" $word") || normalizedText == word) {
                return value
            }
        }
        return null
    }

    private fun extractPureIndex(normalizedRemainder: String): Int? {
        val trimmed = normalizedRemainder.trim()
        if (trimmed.isEmpty()) return null
        PURE_DIGIT_INDEX_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it
        }
        val withoutMarker = trimmed.replace(Regex("^(?:so|thu|no|#)\\s+"), "").trim()
        return parseSpokenVietnameseNumber(withoutMarker)
    }

    internal fun extractDurationClause(normalizedText: String): Pair<String, Int?> {
        var working = normalizedText.replace(TRAILING_LED_NOISE_REGEX, "").trim()

        // Explicit unlimited / forever suffix (e.g. "không giới hạn", "vĩnh viễn")
        if (UNLIMITED_DURATION_REGEX.containsMatchIn(working)) {
            working = working.replace(UNLIMITED_DURATION_REGEX, "").replace(TRAILING_LED_NOISE_REGEX, "").trim()
            return working to null
        }

        // "1 phút rưỡi" / "một phút rưỡi" -> 90s
        ONE_AND_HALF_MINUTE_REGEX.find(working)?.let { match ->
            val stripped = working.removeRange(match.range).replace(TRAILING_LED_NOISE_REGEX, "").trim()
            return stripped to 90
        }

        // "nửa phút" -> 30s
        HALF_MINUTE_DURATION_REGEX.find(working)?.let { match ->
            val stripped = working.removeRange(match.range).replace(TRAILING_LED_NOISE_REGEX, "").trim()
            return stripped to 30
        }

        // Digit minutes + optional seconds: "trong 1 phút 30 giây", "2 phút"
        DIGIT_MIN_SEC_DURATION_REGEX.find(working)?.let { match ->
            val mins = match.groupValues[1].toIntOrNull()
            val secs = match.groupValues[2].toIntOrNull() ?: 0
            if (mins != null && (mins > 0 || secs > 0)) {
                val total = (mins * 60 + secs).coerceIn(1, MAX_DURATION_SECONDS)
                val stripped = working.removeRange(match.range).replace(TRAILING_LED_NOISE_REGEX, "").trim()
                return stripped to total
            }
        }

        // Digit seconds: "trong 15 giây", "10 giây", "30s"
        DIGIT_SEC_DURATION_REGEX.find(working)?.let { match ->
            val secs = match.groupValues[1].toIntOrNull()
            if (secs != null && secs > 0) {
                val stripped = working.removeRange(match.range).replace(TRAILING_LED_NOISE_REGEX, "").trim()
                return stripped to secs.coerceIn(1, MAX_DURATION_SECONDS)
            }
        }

        // Spoken Vietnamese number + unit at the end: "trong mười lăm giây", "năm giây", "hai phút"
        val unitMatch = Regex("\\s+(giay|phut)$").find(working)
        if (unitMatch != null) {
            val unit = unitMatch.groupValues[1]
            val beforeUnit = working.substring(0, unitMatch.range.first).trim()
            val tokens = beforeUnit.split(' ').filter { it.isNotBlank() }
            // Try longest trailing spoken number phrase (up to 3 words, e.g. "hai muoi lam")
            for (len in min(3, tokens.size) downTo 1) {
                val candidatePhrase = tokens.takeLast(len).joinToString(" ")
                val value = parseSpokenVietnameseNumber(candidatePhrase)
                if (value != null && value > 0) {
                    val prefixTokens = tokens.dropLast(len).toMutableList()
                    if (prefixTokens.lastOrNull() == "vong" && prefixTokens.getOrNull(prefixTokens.size - 2) == "trong") {
                        prefixTokens.removeAt(prefixTokens.lastIndex)
                        prefixTokens.removeAt(prefixTokens.lastIndex)
                    } else if (prefixTokens.lastOrNull() in setOf("trong", "khoang", "tam")) {
                        prefixTokens.removeAt(prefixTokens.lastIndex)
                    }
                    val total = (if (unit == "phut") value * 60 else value).coerceIn(1, MAX_DURATION_SECONDS)
                    val stripped = prefixTokens.joinToString(" ").replace(TRAILING_LED_NOISE_REGEX, "").trim()
                    return stripped to total
                }
            }
        }

        return working to null
    }

    private fun parseSpokenVietnameseNumber(phrase: String): Int? {
        val clean = phrase.trim()
        if (clean.isEmpty()) return null
        clean.toIntOrNull()?.let { return it }
        VIETNAMESE_NUMBER_WORDS.firstOrNull { it.first == clean }?.let { return it.second }

        // Handle compound 21..99 such as "hai muoi lam", "ba muoi nam", "bon muoi hai"
        val tensPairs = listOf(
            "hai muoi" to 20, "ba muoi" to 30, "bon muoi" to 40, "nam muoi" to 50,
            "sau muoi" to 60, "bay muoi" to 70, "tam muoi" to 80, "chin muoi" to 90
        )
        val unitPairs = mapOf(
            "mot" to 1, "hai" to 2, "ba" to 3, "bon" to 4, "tu" to 4,
            "nam" to 5, "lam" to 5, "sau" to 6, "bay" to 7, "tam" to 8, "chin" to 9
        )
        for ((tensWord, tensVal) in tensPairs) {
            if (clean.startsWith("$tensWord ")) {
                val unitPart = clean.removePrefix("$tensWord ").trim()
                unitPairs[unitPart]?.let { return tensVal + it }
            }
        }
        return null
    }

    private const val MAX_DURATION_SECONDS = 300

    fun findBestCharacter(
        query: String,
        characters: List<CustomerOwnedCharacterResponse>,
        minScore: Double = 0.42
    ): FuzzyMatchResult<CustomerOwnedCharacterResponse>? {
        val normQuery = normalizeVietnamese(query)
        if (normQuery.isEmpty() || characters.isEmpty()) return null

        return characters.map { character ->
            val nameScore = similarityScore(normQuery, normalizeVietnamese(character.characterName))
            val productScore = character.productName
                ?.takeIf { it.isNotBlank() }
                ?.let { similarityScore(normQuery, normalizeVietnamese(it)) }
                ?: 0.0
            FuzzyMatchResult(character, max(nameScore, productScore))
        }.maxByOrNull { it.score }
            ?.takeIf { it.score >= minScore }
    }

    fun findBestTextProfile(
        query: String,
        profiles: List<TextProfile>,
        minScore: Double = 0.42
    ): FuzzyMatchResult<TextProfile>? {
        val normQuery = normalizeVietnamese(query)
        if (normQuery.isEmpty() || profiles.isEmpty()) return null

        return profiles.map { profile ->
            val nameScore = similarityScore(normQuery, normalizeVietnamese(profile.name))
            val textScore = similarityScore(normQuery, normalizeVietnamese(profile.text)) * 0.9
            FuzzyMatchResult(profile, max(nameScore, textScore))
        }.maxByOrNull { it.score }
            ?.takeIf { it.score >= minScore }
    }

    fun findBestImageReel(
        query: String,
        reels: List<ImageReel>,
        minScore: Double = 0.42
    ): FuzzyMatchResult<ImageReel>? {
        val normQuery = normalizeVietnamese(query)
        if (normQuery.isEmpty() || reels.isEmpty()) return null

        return reels.map { reel ->
            FuzzyMatchResult(reel, similarityScore(normQuery, normalizeVietnamese(reel.name)))
        }.maxByOrNull { it.score }
            ?.takeIf { it.score >= minScore }
    }

    fun findBestDraft(
        query: String,
        drafts: List<PixelDraft>,
        minScore: Double = 0.42
    ): FuzzyMatchResult<PixelDraft>? {
        val normQuery = normalizeVietnamese(query)
        if (normQuery.isEmpty() || drafts.isEmpty()) return null

        return drafts.map { draft ->
            FuzzyMatchResult(draft, similarityScore(normQuery, normalizeVietnamese(draft.name)))
        }.maxByOrNull { it.score }
            ?.takeIf { it.score >= minScore }
    }

    fun similarityScore(normQuery: String, normTarget: String): Double {
        if (normQuery.isEmpty() || normTarget.isEmpty()) return 0.0
        if (normQuery == normTarget) return 1.0
        if (normTarget.startsWith(normQuery) || normQuery.startsWith(normTarget)) {
            val ratio = min(normQuery.length, normTarget.length).toDouble() / max(normQuery.length, normTarget.length)
            return 0.85 + 0.14 * ratio
        }
        if (normTarget.contains(normQuery)) {
            val ratio = normQuery.length.toDouble() / normTarget.length
            return 0.78 + 0.17 * ratio
        }
        if (normQuery.contains(normTarget) && normTarget.length >= 3) {
            val ratio = normTarget.length.toDouble() / normQuery.length
            return 0.72 + 0.18 * ratio
        }

        val queryTokens = normQuery.split(' ').filter { it.isNotBlank() }
        val targetTokens = normTarget.split(' ').filter { it.isNotBlank() }
        if (queryTokens.isEmpty() || targetTokens.isEmpty()) return 0.0

        val avgQueryToTarget = queryTokens.map { qt ->
            targetTokens.maxOf { tt -> tokenSimilarity(qt, tt) }
        }.average()

        val avgTargetToQuery = targetTokens.map { tt ->
            queryTokens.maxOf { qt -> tokenSimilarity(tt, qt) }
        }.average()

        val fullLevenshtein = tokenSimilarity(normQuery, normTarget)
        val combinedTokenScore = avgQueryToTarget * 0.65 + avgTargetToQuery * 0.35

        return max(combinedTokenScore, fullLevenshtein)
    }

    private fun tokenSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshtein(a, b)
        return (1.0 - dist.toDouble() / maxLen).coerceIn(0.0, 1.0)
    }

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m

        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
