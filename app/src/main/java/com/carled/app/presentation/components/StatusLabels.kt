package com.carled.app.presentation.components

import com.carled.app.core.common.userText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Plain names for status values the server sends as constants. */
private const val UNKNOWN = "Chưa xác định"

internal fun warrantyStatusLabel(status: String): String = userText(
    when (status) {
        "NOT_ACTIVATED" -> "Chưa kích hoạt"
        "ACTIVE" -> "Còn bảo hành"
        "EXPIRED" -> "Đã hết hạn"
        else -> UNKNOWN
    },
    status
)

internal fun releaseStatusLabel(status: String): String = userText(
    when (status) {
        "ACTIVE" -> "Mới nhất"
        "SUPERSEDED" -> "Đã có bản mới hơn"
        "DEPRECATED" -> "Ngừng hỗ trợ"
        else -> UNKNOWN
    },
    status
)

/** Server timestamp as dd/MM/yyyy on the phone's clock. */
internal fun dateLabel(raw: String): String {
    val date = runCatching { Instant.parse(raw).atZone(ZoneId.systemDefault()).toLocalDate() }
        .recoverCatching { LocalDate.parse(raw.take(10)) }
        .getOrNull() ?: return raw
    return userText(date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), raw)
}
