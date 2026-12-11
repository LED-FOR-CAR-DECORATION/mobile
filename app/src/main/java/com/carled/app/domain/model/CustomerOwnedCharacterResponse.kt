package com.carled.app.domain.model

data class CustomerOwnedCharacterResponse(
    val characterId: Long,
    val characterName: String,
    val previewGifUrl: String,
    val frameCount: Int,
    val frameDelayMs: Int,
    val orderId: Long? = null,
    val storeProductId: Long? = null,
    val productName: String? = null,
    val purchasedPrice: Double? = null,
    val purchasedAt: String? = null,
    /** ORDER, GRANT, SUBSCRIPTION hoặc COMMISSION (tranh đặt vẽ đã nghiệm thu). */
    val sourceType: String? = null,
    val commissionId: Long? = null,
    val submissionId: Long? = null
) {
    val isCommission: Boolean get() = sourceType == SOURCE_COMMISSION

    /**
     * Tranh commission không có characterId/frameCount/frameDelayMs (Gson để 0). Gán id âm riêng
     * (không trùng character thật) và thông số 1 khung · 200 ms để các màn dùng chung như ảnh thường.
     */
    fun normalized(): CustomerOwnedCharacterResponse =
        if (!isCommission) this else copy(
            characterId = characterId.takeIf { it > 0 } ?: -(submissionId ?: commissionId ?: 0L),
            frameCount = frameCount.takeIf { it > 0 } ?: 1,
            frameDelayMs = frameDelayMs.takeIf { it > 0 } ?: 200
        )

    companion object {
        const val SOURCE_COMMISSION = "COMMISSION"
    }
}