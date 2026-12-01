package com.carled.app.domain.model

import com.carled.app.data.ble.BleProtocolHelper
import com.carled.app.data.ble.LiveFrameSender
import com.carled.app.presentation.screens.upload.PixelDocument
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LiveFrameSenderTest {
    private fun sequence(chunk: ByteArray) = ((chunk[2].toInt() and 255) shl 8) or (chunk[3].toInt() and 255)
    private fun offset(chunk: ByteArray) = ((chunk[4].toInt() and 255) shl 8) or (chunk[5].toInt() and 255)
    private fun frame() = ByteArray(BleProtocolHelper.LIVE_FRAME_BYTES) { (it * 7 + 3).toByte() }

    private fun reassemble(chunks: List<ByteArray>): ByteArray {
        val out = ByteArray(BleProtocolHelper.LIVE_FRAME_BYTES)
        var expected = 0
        chunks.forEach { chunk ->
            assertEquals(0xAA, chunk[0].toInt() and 255)
            assertEquals(0x1B, chunk[1].toInt())
            assertEquals(0x55, chunk.last().toInt() and 255)
            val length = chunk[6].toInt() and 255
            assertEquals(9 + length, chunk.size)
            assertEquals(expected, offset(chunk))
            var checksum = 0
            for (i in 1 until chunk.size - 2) checksum = checksum xor (chunk[i].toInt() and 255)
            assertEquals(checksum, chunk[chunk.size - 2].toInt() and 255)
            chunk.copyInto(out, offset(chunk), 7, 7 + length)
            expected += length
        }
        assertEquals(BleProtocolHelper.LIVE_FRAME_BYTES, expected)
        return out
    }

    @Test fun chunksRoundTripForLargeAndSmallChunkSizes() {
        val data = frame()
        val large = BleProtocolHelper.buildLiveFrameChunks(data, 513, 240)
        assertEquals(18, large.size)
        assertTrue(large.all { sequence(it) == 513 && it.size <= 249 })
        assertArrayEquals(data, reassemble(large))
        assertArrayEquals(data, reassemble(BleProtocolHelper.buildLiveFrameChunks(data, 0, 20)))
    }

    @Test fun chunkSizeFollowsMtuAndStaysEven() {
        assertEquals(240, BleProtocolHelper.liveFrameChunkSize(256))
        assertEquals(240, BleProtocolHelper.liveFrameChunkSize(517))
        assertEquals(172, BleProtocolHelper.liveFrameChunkSize(185))
        assertEquals(10, BleProtocolHelper.liveFrameChunkSize(23))
        assertTrue(BleProtocolHelper.liveFrameChunkSize(39) < BleProtocolHelper.LIVE_FRAME_MIN_CHUNK)
        assertTrue(BleProtocolHelper.liveFrameChunkSize(40) >= BleProtocolHelper.LIVE_FRAME_MIN_CHUNK)
    }

    @Test fun encoderMatchesPixelDocumentRgb565() {
        val doc = PixelDocument(64, 32).let { d ->
            d.copy(pixels = d.pixels.mapIndexed { i, _ ->
                if (i % 5 == 0) 0 else 0xff000000.toInt() or ((i * 2654435761L).toInt() and 0xffffff)
            })
        }
        val live = doc.composite().map { if (it == 0) 0 else it and 0x00ffffff }.toIntArray()
        assertArrayEquals(doc.rgb565(), BleProtocolHelper.encodeRgb565Le(live))
    }

    @Test fun sendsWholeFrameAndReturnsOnAcknowledgement() = runBlocking {
        val events = MutableSharedFlow<TelemetryEvent>(extraBufferCapacity = 32)
        val sent = mutableListOf<ByteArray>()
        val sender = LiveFrameSender(events, { chunk ->
            sent += chunk
            if (offset(chunk) + (chunk[6].toInt() and 255) == BleProtocolHelper.LIVE_FRAME_BYTES)
                events.tryEmit(TelemetryEvent.CanvasFrameApplied(sequence(chunk)))
        }, { 240 }, ackTimeoutMs = 200, chunkGapMs = 0)
        val data = frame()
        sender.send(data)
        assertEquals(18, sent.size)
        assertArrayEquals(data, reassemble(sent))
    }

    @Test fun firmwareRejectionResendsWholeFrameWithNewSequence() = runBlocking {
        val events = MutableSharedFlow<TelemetryEvent>(extraBufferCapacity = 64)
        val sent = mutableListOf<ByteArray>()
        var frames = 0
        val sender = LiveFrameSender(events, { chunk ->
            sent += chunk
            if (offset(chunk) + (chunk[6].toInt() and 255) == BleProtocolHelper.LIVE_FRAME_BYTES) {
                frames++
                events.tryEmit(
                    if (frames == 1) TelemetryEvent.CanvasFrameError(sequence(chunk), "out_of_order")
                    else TelemetryEvent.CanvasFrameApplied(sequence(chunk))
                )
            }
        }, { 240 }, ackTimeoutMs = 200, chunkGapMs = 0)
        sender.send(frame())
        assertEquals(36, sent.size)
        assertEquals((sequence(sent[0]) + 1) and 65535, sequence(sent[18]))
    }

    @Test fun busyWriteIsRetriedWithoutSkippingTheChunk() = runBlocking {
        val events = MutableSharedFlow<TelemetryEvent>(extraBufferCapacity = 32)
        val sent = mutableListOf<ByteArray>()
        var calls = 0
        val sender = LiveFrameSender(events, { chunk ->
            if (++calls == 3) error("GATT busy")
            sent += chunk
            if (offset(chunk) + (chunk[6].toInt() and 255) == BleProtocolHelper.LIVE_FRAME_BYTES)
                events.tryEmit(TelemetryEvent.CanvasFrameApplied(sequence(chunk)))
        }, { 240 }, ackTimeoutMs = 200, chunkGapMs = 0, busyRetryMs = 1)
        val data = frame()
        sender.send(data)
        assertArrayEquals(data, reassemble(sent))
    }

    @Test fun neverClaimsSuccessWithoutAcknowledgement() = runBlocking {
        val events = MutableSharedFlow<TelemetryEvent>()
        var writes = 0
        val sender = LiveFrameSender(events, { writes++ }, { 240 }, ackTimeoutMs = 20, chunkGapMs = 0)
        try {
            sender.send(frame()); fail("A frame the LED never confirmed must not count as sent")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("LIVE"))
        }
        assertEquals(3 * 18, writes)
    }
}
