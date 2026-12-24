package com.carled.app.presentation.screens.reel

import com.carled.app.core.common.ledError
import com.carled.app.data.local.ImageReel
import com.carled.app.data.local.ImageReelStore
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.usecase.ble.BleUseCases
import com.carled.app.presentation.screens.upload.PanelSize
import com.carled.app.presentation.screens.upload.PhotoFit
import com.carled.app.presentation.screens.upload.PhotoRasterizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout

/**
 * Encodes all slides in an [ImageReel] into a sequential RGB565 looping projection
 * and sends it over BLE (0x10 Start -> 0x11 Chunk -> 0x12 Finish) to ESP32.
 * ESP32 continuously loops the frames in order without stopping.
 */
object ImageReelProjector {

    suspend fun project(reel: ImageReel, bleUseCases: BleUseCases): Result<String> {
        if (bleUseCases.getConnectionState().value !is ConnectionState.Connected) {
            return Result.failure(IllegalStateException("Vui lòng kết nối LED trước khi chiếu cuộn ảnh."))
        }

        val slidesToProject = reel.slides.take(ImageReelStore.MAX_SLIDES_PER_REEL)
        if (slidesToProject.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cuộn ảnh chưa có ảnh nào."))
        }

        val telemetry = bleUseCases.getTelemetryStatus().value
        val panelSize = PanelSize.entries.firstOrNull {
            it.width == telemetry.panelWidth && it.height == telemetry.panelHeight
        } ?: PanelSize.S64x32
        val targetW = panelSize.width
        val targetH = panelSize.height
        val frameBytes = targetW * targetH * 2
        val frameDelayMs = (reel.intervalSeconds.coerceIn(
            ImageReelStore.MIN_INTERVAL_SECONDS,
            ImageReelStore.MAX_INTERVAL_SECONDS
        ) * 1000).coerceIn(1, 65535)

        val payload = ByteArray(slidesToProject.size * frameBytes)
        slidesToProject.forEachIndexed { index, slide ->
            val doc = slide.document
            val prepared = if (doc.width == targetW && doc.height == targetH) {
                doc
            } else {
                PhotoRasterizer.process(
                    source = doc.composite().toIntArray(),
                    sourceWidth = doc.width,
                    sourceHeight = doc.height,
                    fit = PhotoFit.CONTAIN,
                    targetWidth = targetW,
                    targetHeight = targetH
                )
            }
            prepared.rgb565().copyInto(payload, index * frameBytes)
        }

        return try {
            coroutineScope {
                val ack = async(start = CoroutineStart.UNDISPATCHED) {
                    withTimeout(30_000L + slidesToProject.size * 2_000L) {
                        bleUseCases.getTelemetryEvent().first {
                            it is TelemetryEvent.UploadComplete || it is TelemetryEvent.UploadError
                        }
                    }
                }
                bleUseCases.uploadProjection(
                    rgb565Data = payload,
                    width = targetW,
                    height = targetH,
                    frameCount = slidesToProject.size,
                    frameDelayMs = frameDelayMs
                )
                when (val result = ack.await()) {
                    is TelemetryEvent.UploadComplete -> Result.success(
                        "Đang chiếu cuộn \"${reel.name}\" (${slidesToProject.size} ảnh · ${reel.intervalSeconds}s/ảnh)."
                    )
                    is TelemetryEvent.UploadError -> Result.failure(
                        IllegalStateException(ledError(result.error))
                    )
                    else -> Result.failure(IllegalStateException("Không xác nhận được từ LED."))
                }
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Chưa nhận xác nhận từ LED. Kiểm tra kết nối rồi thử lại."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
