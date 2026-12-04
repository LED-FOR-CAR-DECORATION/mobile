package com.carled.app.data.local

import android.content.Context
import android.graphics.Bitmap
import com.carled.app.domain.model.SavedVehicleSlotConfig
import com.carled.app.domain.model.VehicleSignalSlot
import com.carled.app.domain.model.VehicleSlotSourceType
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Persists per-LED-device metadata & crisp pixel preview PNGs for the 4 CAN slots
 * so the Mobile setup screen immediately shows which image is assigned to Left/Right/Hazard/Reverse
 * without needing to read RGB565 pixels back from ESP32 flash.
 */
class VehicleSlotPreferencesStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val previewDir = File(appContext.filesDir, "can_slot_previews").apply { mkdirs() }

    private fun normalizedDeviceKey(macAddress: String?): String {
        val cleaned = macAddress?.trim()?.uppercase()?.replace(Regex("[^A-Z0-9]"), "").orEmpty()
        return cleaned.ifEmpty { "DEFAULT" }
    }

    private fun prefKey(deviceKey: String, slot: VehicleSignalSlot): String =
        "slot_${deviceKey}_${slot.wireName}"

    private fun previewFile(deviceKey: String, slot: VehicleSignalSlot): File =
        File(previewDir, "${deviceKey}_${slot.wireName}.png")

    fun loadAll(macAddress: String?): Map<VehicleSignalSlot, SavedVehicleSlotConfig> {
        val deviceKey = normalizedDeviceKey(macAddress)
        val result = LinkedHashMap<VehicleSignalSlot, SavedVehicleSlotConfig>()
        VehicleSignalSlot.entries.forEach { slot ->
            val raw = prefs.getString(prefKey(deviceKey, slot), null) ?: return@forEach
            val parsed = runCatching {
                val obj = JSONObject(raw)
                val source = runCatching {
                    VehicleSlotSourceType.valueOf(obj.optString("sourceType", VehicleSlotSourceType.PHONE.name))
                }.getOrDefault(VehicleSlotSourceType.PHONE)
                val previewPath = obj.optString("previewFilePath").takeIf {
                    it.isNotBlank() && File(it).exists()
                }
                SavedVehicleSlotConfig(
                    slot = slot,
                    sourceType = source,
                    displayName = obj.optString("displayName").ifBlank { "Ảnh tùy chỉnh" },
                    frameCount = obj.optInt("frameCount", 1).coerceIn(1, VehicleSignalSlot.MAX_FRAMES),
                    frameDelayMs = obj.optInt("frameDelayMs", 200).coerceIn(40, 2000),
                    previewFilePath = previewPath,
                    updatedAtMs = obj.optLong("updatedAtMs", 0L)
                )
            }.getOrNull()
            if (parsed != null) {
                result[slot] = parsed
            }
        }
        return result
    }

    fun save(
        macAddress: String?,
        slot: VehicleSignalSlot,
        sourceType: VehicleSlotSourceType,
        displayName: String,
        frameCount: Int,
        frameDelayMs: Int,
        previewBitmap: Bitmap?
    ): SavedVehicleSlotConfig {
        val deviceKey = normalizedDeviceKey(macAddress)
        val file = previewFile(deviceKey, slot)
        val savedPath = if (previewBitmap != null) {
            runCatching {
                previewDir.mkdirs()
                FileOutputStream(file).use { out ->
                    previewBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                file.absolutePath
            }.getOrNull()
        } else {
            file.takeIf { it.exists() }?.absolutePath
        }

        val now = System.currentTimeMillis()
        val config = SavedVehicleSlotConfig(
            slot = slot,
            sourceType = sourceType,
            displayName = displayName.trim().ifEmpty { "Ảnh tùy chỉnh" },
            frameCount = frameCount.coerceIn(1, VehicleSignalSlot.MAX_FRAMES),
            frameDelayMs = frameDelayMs.coerceIn(40, 2000),
            previewFilePath = savedPath,
            updatedAtMs = now
        )

        val json = JSONObject().apply {
            put("sourceType", config.sourceType.name)
            put("displayName", config.displayName)
            put("frameCount", config.frameCount)
            put("frameDelayMs", config.frameDelayMs)
            put("previewFilePath", config.previewFilePath.orEmpty())
            put("updatedAtMs", config.updatedAtMs)
        }.toString()

        prefs.edit().putString(prefKey(deviceKey, slot), json).apply()
        return config
    }

    fun clear(macAddress: String?, slot: VehicleSignalSlot) {
        val deviceKey = normalizedDeviceKey(macAddress)
        prefs.edit().remove(prefKey(deviceKey, slot)).apply()
        runCatching { previewFile(deviceKey, slot).delete() }
    }

    fun clearAll(macAddress: String?) {
        VehicleSignalSlot.entries.forEach { clear(macAddress, it) }
    }

    companion object {
        private const val PREFS_NAME = "mirage_vehicle_can_slots"
    }
}
