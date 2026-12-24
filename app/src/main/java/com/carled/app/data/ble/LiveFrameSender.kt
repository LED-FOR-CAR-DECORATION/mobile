package com.carled.app.data.ble

import com.carled.app.core.common.userError
import com.carled.app.domain.model.TelemetryEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/**
 * Sends one whole 64×32 LIVE frame as 0x1B chunks and waits for the LED to confirm it.
 * The firmware shows the frame in one step, so big changes (fill, clear, undo) appear at once.
 * A lost chunk makes the firmware drop the frame; the whole frame is then resent.
 */
class LiveFrameSender(
    private val events: SharedFlow<TelemetryEvent>,
    private val write: (ByteArray) -> Unit,
    private val chunkSize: () -> Int,
    private val mutex: Mutex = Mutex(),
    private val ackTimeoutMs: Long = 2000,
    private val chunkGapMs: Long = 10,
    private val busyRetryMs: Long = 15,
    private val attempts: Int = 3
) {
    private val sequences = AtomicInteger(kotlin.random.Random.nextInt(65536))

    suspend fun send(rgb565: ByteArray) = mutex.withLock {
        var lastError: String? = null
        repeat(attempts) {
            val sequence = sequences.getAndIncrement() and 65535
            val chunks = BleProtocolHelper.buildLiveFrameChunks(rgb565, sequence, chunkSize())
            val reply = coroutineScope {
                val ack = async(start = CoroutineStart.UNDISPATCHED) {
                    withTimeoutOrNull(ackTimeoutMs) {
                        events.first {
                            (it is TelemetryEvent.CanvasFrameApplied && it.sequence == sequence) ||
                                (it is TelemetryEvent.CanvasFrameError && it.sequence == sequence)
                        }
                    }
                }
                try {
                    chunks.forEachIndexed { index, chunk ->
                        writeWithRetry(chunk)
                        if (index < chunks.lastIndex && chunkGapMs > 0) delay(chunkGapMs)
                    }
                    ack.await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e.message; null
                } finally {
                    ack.cancel()
                }
            }
            when (reply) {
                is TelemetryEvent.CanvasFrameApplied -> return@withLock
                is TelemetryEvent.CanvasFrameError -> lastError = "LED bỏ khung hình (${reply.error})"
                null -> if (lastError == null) lastError = "hết thời gian chờ xác nhận"
                else -> Unit
            }
        }
        error(
            userError(
                "LED chưa nhận được hình vẽ LIVE. Kiểm tra kết nối rồi thử lại.",
                "LED chưa xác nhận khung hình LIVE: ${lastError ?: "không rõ lỗi"}"
            )
        )
    }

    /** Android rejects a write while its queue is full; give it a moment and retry the same chunk. */
    private suspend fun writeWithRetry(chunk: ByteArray) {
        var tries = 0
        while (true) {
            try {
                write(chunk); return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (++tries >= 5) throw e
                delay(busyRetryMs)
            }
        }
    }
}
