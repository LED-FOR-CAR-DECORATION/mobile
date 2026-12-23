package com.carled.app.presentation.navigation

import android.net.Uri

sealed class NavRoute(val route: String) {
    object Login : NavRoute("login")
    object Main : NavRoute("main")
    object Library : NavRoute("library")
    object Scan : NavRoute("scan")
    object Control : NavRoute("control")
    object Effect : NavRoute("effect")
    object Photo : NavRoute("image")
    object VehicleSlots : NavRoute("vehicle-slots")
    object Commission : NavRoute("commission")

    object Marquee : NavRoute("marquee?profileId={profileId}&openModal={openModal}") {
        fun create(profileId: String? = null, openModal: Boolean = false) =
            "marquee?profileId=${Uri.encode(profileId.orEmpty())}&openModal=$openModal"
    }

    object Studio : NavRoute("studio?draft={draft}") {
        fun create(draftId: String? = null) = "studio?draft=${Uri.encode(draftId.orEmpty())}"
    }

    object ImageReelEditor : NavRoute("image-reel?reelId={reelId}") {
        fun create(reelId: String? = null) = "image-reel?reelId=${Uri.encode(reelId.orEmpty())}"
    }

    object Character : NavRoute("character/{id}") {
        fun create(characterId: String) = "character/${Uri.encode(characterId)}"
    }
    object PanelControl : NavRoute("panel-control/{id}") {
        fun create(panelId: String) = "panel-control/${Uri.encode(panelId)}"
    }
    object ClaimDevice : NavRoute("claim-device")
    object DeviceInfo : NavRoute("device-info/{id}") {
        fun create(panelId: String) = "device-info/${Uri.encode(panelId)}"
    }

    object StaffOrders : NavRoute("staff-orders")
    object StaffOrderFulfillment : NavRoute("staff-orders/{orderId}") {
        fun create(orderId: Long) = "staff-orders/$orderId"
    }

    @Deprecated("No such destination in AppNavigation. Use Studio.")
    object Canvas : NavRoute("canvas")

    @Deprecated("No such destination in AppNavigation. Use Photo.")
    object Upload : NavRoute("upload")

    @Deprecated("No such destination in AppNavigation.")
    object Store : NavRoute("store")

    @Deprecated("No such destination in AppNavigation. Use Library.")
    object Gallery : NavRoute("gallery")

    @Deprecated("No such destination in AppNavigation.")
    object Community : NavRoute("community")

    @Deprecated("No such destination in AppNavigation.")
    object Messages : NavRoute("messages")

    @Deprecated("No such destination in AppNavigation.")
    object Profile : NavRoute("profile")
}