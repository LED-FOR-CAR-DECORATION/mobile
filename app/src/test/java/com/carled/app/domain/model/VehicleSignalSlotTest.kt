package com.carled.app.domain.model

import com.carled.app.data.ble.BleProtocolHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VehicleSignalSlotTest {

    @Test
    fun slotIdsAndWireNamesMatchFirmwareProtocol() {
        assertEquals(1, VehicleSignalSlot.LEFT.slotId)
        assertEquals("left", VehicleSignalSlot.LEFT.wireName)
        assertEquals(2, VehicleSignalSlot.RIGHT.slotId)
        assertEquals("right", VehicleSignalSlot.RIGHT.wireName)
        assertEquals(3, VehicleSignalSlot.HAZARD.slotId)
        assertEquals("hazard", VehicleSignalSlot.HAZARD.wireName)
        assertEquals(4, VehicleSignalSlot.REVERSE.slotId)
        assertEquals("reverse", VehicleSignalSlot.REVERSE.wireName)

        assertEquals(VehicleSignalSlot.HAZARD, VehicleSignalSlot.fromWireName("HAZARD"))
        assertNull(VehicleSignalSlot.fromWireName("brake"))
    }

    @Test
    fun priorityOrderMatchesHazardReverseLeftRight() {
        assertEquals(
            listOf(
                VehicleSignalSlot.HAZARD,
                VehicleSignalSlot.REVERSE,
                VehicleSignalSlot.LEFT,
                VehicleSignalSlot.RIGHT
            ),
            VehicleSignalSlot.entries.sortedBy { it.priorityRank }
        )
    }

    @Test
    fun samplerKeepsFramesWhenWithinMax4() {
        val frames = listOf("f0", "f1", "f2")
        val (sampled, delayMs) = VehicleSlotMediaSampler.downsampleFrames(frames, 150)
        assertEquals(listOf("f0", "f1", "f2"), sampled)
        assertEquals(150, delayMs)
    }

    @Test
    fun samplerDownsamples8FramesEvenlyTo4AndScalesDelay() {
        val frames = (0 until 8).map { "f$it" }
        val (sampled, delayMs) = VehicleSlotMediaSampler.downsampleFrames(frames, 100)
        assertEquals(4, sampled.size)
        assertEquals(listOf("f0", "f2", "f4", "f6"), sampled)
        assertEquals(200, delayMs)
    }

    @Test
    fun projectionFinishFrameEncodesTargetSlotAndChecksum() {
        val frame = BleProtocolHelper.buildProjectionFinishFrame(activateNow = false, targetSlot = VehicleSignalSlot.REVERSE.slotId)
        assertEquals(7, frame.size)
        assertEquals(0xAA.toByte(), frame[0])
        assertEquals(BleProtocolHelper.CMD_PROJ_FINISH, frame[1])
        assertEquals(0x00.toByte(), frame[2]) // activateNow = false
        assertEquals(0x04.toByte(), frame[3]) // reverse = slot 4
        assertEquals(0x00.toByte(), frame[4])
        val expectedChecksum = (BleProtocolHelper.CMD_PROJ_FINISH.toInt() xor 0 xor 4 xor 0).toByte()
        assertEquals(expectedChecksum, frame[5])
        assertEquals(0x55.toByte(), frame[6])
    }
}
