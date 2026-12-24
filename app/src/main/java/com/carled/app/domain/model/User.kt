package com.carled.app.domain.model

data class User(
    val id: String,
    val email: String,
    val fullName: String?,
    val role: String, // Customer, Staff, etc.
    val token: String? = null,
    val phone: String? = null,
    val avatarUrl: String? = null,
    val coverUrl: String? = null
) {
    val isStaffFulfillmentRole: Boolean
        get() = role.removePrefix("ROLE_").uppercase() in STAFF_FULFILLMENT_ROLES

    companion object {
        private val STAFF_FULFILLMENT_ROLES = setOf("STAFF", "MANAGER", "ADMIN")
    }
}