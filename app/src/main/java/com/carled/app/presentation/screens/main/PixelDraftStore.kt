package com.carled.app.presentation.screens.main

import android.content.Context
import com.carled.app.core.di.ServiceLocator
import com.carled.app.domain.model.DiyDesignPlan
import com.carled.app.domain.model.DiyDesignPlanProvider
import com.carled.app.domain.model.PendingDiyDesignPlans
import com.carled.app.presentation.screens.upload.PixelDocument
import com.carled.app.presentation.screens.upload.PixelText
import org.json.JSONArray
import org.json.JSONObject

data class PixelDraft(val id: String, val name: String, val document: PixelDocument)
data class PixelPalette(val id: String, val name: String, val colors: List<Int>)

interface DiyDraftRepository {
    fun plan(): DiyDesignPlan
    fun drafts(): List<PixelDraft>
    fun delete(id: String)
}

class PixelDraftStore(
    context: Context,
    private val plans: DiyDesignPlanProvider = PendingDiyDesignPlans,
    private val accountId: String? = null
) : DiyDraftRepository {
    private val prefs = context.applicationContext.getSharedPreferences("mirage_pixel_studio", Context.MODE_PRIVATE)

    private fun resolvedAccountId(): String? =
        accountId?.takeIf { it.isNotBlank() }
            ?: runCatching { ServiceLocator.userPreferences.getUserId()?.takeIf { it.isNotBlank() } }.getOrNull()

    private fun draftsKey(): String =
        resolvedAccountId()?.let { "drafts:account:$it" } ?: "drafts"

    private fun palettesKey(): String =
        resolvedAccountId()?.let { "palettes:account:$it" } ?: "palettes"

    override fun plan(): DiyDesignPlan = plans.currentPlan()

    override fun drafts(): List<PixelDraft> = synchronized(lock) { readDrafts() }

    private fun readDrafts(): List<PixelDraft> = decodeArray(prefs.getString(draftsKey(), "[]")!!) { item ->
        val w = item.getInt("width"); val h = item.getInt("height")
        val pixels = item.getJSONArray("pixels"); val texts = item.optJSONArray("texts") ?: JSONArray()
        PixelDraft(item.getString("id"), item.getString("name"), PixelDocument(
            w, h,
            List(pixels.length()) { pixels.getInt(it) }, List(texts.length()) {
                val b = texts.getJSONObject(it)
                PixelText(
                    b.getString("id"),
                    b.getString("text"),
                    b.getInt("x"),
                    b.getInt("y"),
                    b.getInt("w"),
                    b.getInt("h"),
                    b.getInt("color")
                )
            })
        )
    }

    fun save(draft: PixelDraft) = synchronized(lock) {
        val existing = readDrafts()
        val currentPlan = plan()
        require(existing.any { it.id == draft.id } || existing.size < currentPlan.limit) {
            "Đã đủ ${currentPlan.limit} bản DIY tự vẽ của gói hiện tại. Xóa bớt bản cũ hoặc nâng cấp gói hội viên."
        }
        // Updates remain available after a downgrade; no saved draft is removed automatically.
        val entries = listOf(draft) + existing.filterNot { it.id == draft.id }
        writeDrafts(entries)
    }

    override fun delete(id: String) = synchronized(lock) {
        writeDrafts(readDrafts().filterNot { it.id == id })
    }
    fun palettes(): List<PixelPalette> {
        val saved = prefs.getString(palettesKey(), null) ?: return listOf(PixelPalette("mirage", "Mirage Retro",
            listOf(0xff89c89b.toInt(), 0xff111111.toInt(), 0xffffffff.toInt(), 0xfff3c7c7.toInt(), 0xffffd966.toInt(), 0xff66bbff.toInt())))
        return decodeArray(saved) { item ->
            val c = item.getJSONArray("colors")
            PixelPalette(item.getString("id"), item.getString("name"), List(c.length()) { c.getInt(it) })
        }
    }
    fun savePalettes(palettes: List<PixelPalette>) {
        val array = JSONArray()
        palettes.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("colors", JSONArray(it.colors))) }
        check(prefs.edit().putString(palettesKey(), array.toString()).commit()) { "Không thể lưu bảng màu" }
    }
    private fun writeDrafts(entries: List<PixelDraft>) {
        val array = JSONArray()
        entries.forEach { d ->
            val texts = JSONArray()
            d.document.texts.forEach { b -> texts.put(JSONObject().put("id", b.id).put("text", b.text).put("x", b.x).put("y", b.y)
                .put("w", b.glyphWidth).put("h", b.glyphHeight).put("color", b.color)) }
            array.put(JSONObject().put("id", d.id).put("name", d.name).put("width", d.document.width).put("height", d.document.height)
                .put("pixels", JSONArray(d.document.pixels)).put("texts", texts))
        }
        check(prefs.edit().putString(draftsKey(), array.toString()).commit()) { "Không thể lưu bản nháp" }
    }
    private fun <T> decodeArray(json: String, parse: (JSONObject) -> T): List<T> {
        val array = JSONArray(json)
        return List(array.length()) { parse(array.getJSONObject(it)) }
    }

    companion object {
        private val lock = Any()
    }
}