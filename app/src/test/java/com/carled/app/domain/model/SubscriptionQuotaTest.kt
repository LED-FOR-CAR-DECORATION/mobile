package com.carled.app.domain.model

import com.carled.app.core.common.Resource
import com.carled.app.data.remote.dto.CustomerActiveSubscriptionResponse
import com.carled.app.domain.repository.SubscriptionRepository
import com.carled.app.presentation.screens.main.DiyDraftRepository
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.upload.PixelDocument
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionQuotaTest {

    private class FakeSubscriptionRepository(
        var response: Resource<List<CustomerActiveSubscriptionResponse>>
    ) : SubscriptionRepository {
        override suspend fun getActiveSubscriptions(): Resource<List<CustomerActiveSubscriptionResponse>> = response
        override suspend fun getActiveSubscription(): Resource<CustomerActiveSubscriptionResponse?> =
            when (val r = response) {
                is Resource.Success -> Resource.Success(r.data.firstOrNull())
                is Resource.Error -> Resource.Error(r.message)
                Resource.Loading -> Resource.Loading
            }
    }

    private class FakeTextProfileRepository(
        private val planProvider: TextProfilePlanProvider,
        initial: List<TextProfile>
    ) : TextProfileRepository {
        private val items = initial.toMutableList()
        override fun plan(): TextProfilePlan = planProvider.currentPlan()
        override fun list(): List<TextProfile> = items.toList()
        override fun save(profile: TextProfile) {
            items.removeAll { it.id == profile.id }
            items.add(0, profile)
        }
        override fun delete(id: String) {
            items.removeAll { it.id == id }
        }
    }

    private class FakeDiyDraftRepository(
        private val planProvider: DiyDesignPlanProvider,
        initial: List<PixelDraft>
    ) : DiyDraftRepository {
        private val items = initial.toMutableList()
        override fun plan(): DiyDesignPlan = planProvider.currentPlan()
        override fun drafts(): List<PixelDraft> = items.toList()
        override fun delete(id: String) {
            items.removeAll { it.id == id }
        }
    }

    private fun sampleProfile(id: String) = TextProfile(
        id = id,
        name = "Profile $id",
        text = "HELLO $id",
        size = 1,
        speed = 50,
        mode = "scroll_left",
        r = 0,
        g = 255,
        b = 0
    )

    private fun sampleDraft(id: String) = PixelDraft(
        id = id,
        name = "Draft $id",
        document = PixelDocument(width = 32, height = 32)
    )

    private fun subscription(
        id: Long,
        planName: String,
        maxProfiles: Int,
        maxDiy: Int
    ) = CustomerActiveSubscriptionResponse(
        subscriptionId = id,
        planCode = "VIP_$id",
        planName = planName,
        isLifetime = false,
        durationDays = 30,
        maxMobileProfiles = maxProfiles,
        maxDiyDesigns = maxDiy
    )

    private fun coordinatorWith(
        repo: FakeSubscriptionRepository,
        profiles: List<TextProfile>,
        drafts: List<PixelDraft>
    ): SubscriptionQuotaCoordinator {
        val textPlanProvider = ServerTextProfilePlanProvider(repo)
        val diyPlanProvider = ServerDiyDesignPlanProvider(repo)
        return SubscriptionQuotaCoordinator(
            subscriptionRepository = repo,
            textProfilePlanProvider = textPlanProvider,
            diyDesignPlanProvider = diyPlanProvider,
            textProfileRepository = FakeTextProfileRepository(textPlanProvider, profiles),
            diyDraftRepository = FakeDiyDraftRepository(diyPlanProvider, drafts)
        )
    }

    @Test
    fun expiredSubscriptionWithFiveSavedEachRequiresDeletingTwoEach() = runBlocking {
        val repo = FakeSubscriptionRepository(Resource.Success(emptyList()))
        val coordinator = coordinatorWith(
            repo = repo,
            profiles = (1..5).map { sampleProfile("p$it") },
            drafts = (1..5).map { sampleDraft("d$it") }
        )

        val state = coordinator.checkQuota(SubscriptionQuotaUiState())

        assertTrue(state.verifiedFromServer)
        assertTrue(state.requiresTrim)
        assertEquals(3, state.textProfilePlan.limit)
        assertEquals(3, state.diyDesignPlan.limit)
        assertEquals(2, state.requiredTextProfileDeletions)
        assertEquals(2, state.requiredDiyDraftDeletions)
        assertFalse(state.canConfirmTrim)
    }

    @Test
    fun selectionValidationRequiresMinimumCountForEachOverflowCategory() = runBlocking {
        val repo = FakeSubscriptionRepository(Resource.Success(emptyList()))
        val coordinator = coordinatorWith(
            repo = repo,
            profiles = (1..5).map { sampleProfile("p$it") },
            drafts = (1..5).map { sampleDraft("d$it") }
        )

        var state = coordinator.checkQuota(SubscriptionQuotaUiState())
        state = coordinator.toggleTextProfileSelection(state, "p1")
        state = coordinator.toggleDiyDraftSelection(state, "d1")
        assertFalse(state.canConfirmTrim)

        // Exact minimum (2 profiles, 2 drafts) enables confirmation
        state = coordinator.toggleTextProfileSelection(state, "p2")
        state = coordinator.toggleDiyDraftSelection(state, "d2")
        assertTrue(state.canConfirmTrim)

        // Selecting more than minimum (3 profiles, 2 drafts) is also allowed
        state = coordinator.toggleTextProfileSelection(state, "p3")
        assertTrue(state.canConfirmTrim)
        assertEquals(2, state.remainingTextProfilesAfterDelete)
    }

    @Test
    fun confirmDeleteSelectedRemovesOnlyChosenItemsAndClearsTrimRequirement() = runBlocking {
        val repo = FakeSubscriptionRepository(Resource.Success(emptyList()))
        val coordinator = coordinatorWith(
            repo = repo,
            profiles = (1..5).map { sampleProfile("p$it") },
            drafts = (1..5).map { sampleDraft("d$it") }
        )

        var state = coordinator.checkQuota(SubscriptionQuotaUiState())
        state = coordinator.toggleTextProfileSelection(state, "p2")
        state = coordinator.toggleTextProfileSelection(state, "p4")
        state = coordinator.toggleDiyDraftSelection(state, "d1")
        state = coordinator.toggleDiyDraftSelection(state, "d5")

        val after = coordinator.confirmDeleteSelected(state)

        assertFalse(after.requiresTrim)
        assertEquals(listOf("p1", "p3", "p5"), after.textProfiles.map { it.id })
        assertEquals(listOf("d2", "d3", "d4"), after.diyDrafts.map { it.id })
        assertTrue(after.selectedTextProfileIds.isEmpty())
        assertTrue(after.selectedDiyDraftIds.isEmpty())
    }

    @Test
    fun partialOverflowRequiresDeletingOnlyOverflowingCategory() = runBlocking {
        val repo = FakeSubscriptionRepository(Resource.Success(emptyList()))
        val onlyProfilesOver = coordinatorWith(
            repo = repo,
            profiles = (1..5).map { sampleProfile("p$it") },
            drafts = (1..2).map { sampleDraft("d$it") }
        )

        val profileState = onlyProfilesOver.checkQuota(SubscriptionQuotaUiState())
        assertTrue(profileState.requiresTrim)
        assertEquals(2, profileState.requiredTextProfileDeletions)
        assertEquals(0, profileState.requiredDiyDraftDeletions)
        assertTrue(profileState.isDiyDraftSelectionSufficient)
        assertFalse(profileState.canConfirmTrim)

        val onlyDraftsOver = coordinatorWith(
            repo = repo,
            profiles = (1..2).map { sampleProfile("p$it") },
            drafts = (1..5).map { sampleDraft("d$it") }
        )
        val draftState = onlyDraftsOver.checkQuota(SubscriptionQuotaUiState())
        assertTrue(draftState.requiresTrim)
        assertEquals(0, draftState.requiredTextProfileDeletions)
        assertEquals(2, draftState.requiredDiyDraftDeletions)
        assertTrue(draftState.isTextProfileSelectionSufficient)
        assertFalse(draftState.canConfirmTrim)
    }

    @Test
    fun midTierDowngradeFromTenToFiveEnforcesExactDelta() = runBlocking {
        val repo = FakeSubscriptionRepository(
            Resource.Success(listOf(subscription(1L, "Gói Tiêu Chuẩn", 5, 5)))
        )
        val coordinator = coordinatorWith(
            repo = repo,
            profiles = (1..7).map { sampleProfile("p$it") },
            drafts = (1..6).map { sampleDraft("d$it") }
        )

        var state = coordinator.checkQuota(SubscriptionQuotaUiState())
        assertTrue(state.requiresTrim)
        assertEquals(2, state.requiredTextProfileDeletions)
        assertEquals(1, state.requiredDiyDraftDeletions)

        state = coordinator.toggleTextProfileSelection(state, "p6")
        state = coordinator.toggleTextProfileSelection(state, "p7")
        state = coordinator.toggleDiyDraftSelection(state, "d6")
        val after = coordinator.confirmDeleteSelected(state)

        assertFalse(after.requiresTrim)
        assertEquals(5, after.textProfiles.size)
        assertEquals(5, after.diyDrafts.size)
    }

    @Test
    fun activePlanMatchingSavedCountDoesNotRequireTrim() = runBlocking {
        val repo = FakeSubscriptionRepository(
            Resource.Success(listOf(subscription(1L, "Gói Tiêu Chuẩn", 5, 5)))
        )
        val coordinator = coordinatorWith(
            repo = repo,
            profiles = (1..5).map { sampleProfile("p$it") },
            drafts = (1..5).map { sampleDraft("d$it") }
        )

        val state = coordinator.checkQuota(SubscriptionQuotaUiState())

        assertTrue(state.verifiedFromServer)
        assertFalse(state.requiresTrim)
        assertEquals(0, state.requiredTextProfileDeletions)
        assertEquals(0, state.requiredDiyDraftDeletions)
    }

    @Test
    fun networkErrorOnInitialCheckDoesNotTrapOfflineUsersInTrim() = runBlocking {
        val repo = FakeSubscriptionRepository(Resource.Error("Không kết nối được tới máy chủ."))
        val coordinator = coordinatorWith(
            repo = repo,
            profiles = (1..5).map { sampleProfile("p$it") },
            drafts = (1..5).map { sampleDraft("d$it") }
        )

        val state = coordinator.checkQuota(SubscriptionQuotaUiState())

        assertFalse(state.verifiedFromServer)
        assertFalse(state.requiresTrim)
        assertNull(state.error)
    }

    @Test
    fun recheckAfterUpgradingSubscriptionClearsTrimRequirement() = runBlocking {
        val repo = FakeSubscriptionRepository(Resource.Success(emptyList()))
        val coordinator = coordinatorWith(
            repo = repo,
            profiles = (1..5).map { sampleProfile("p$it") },
            drafts = (1..5).map { sampleDraft("d$it") }
        )

        val blocked = coordinator.checkQuota(SubscriptionQuotaUiState())
        assertTrue(blocked.requiresTrim)
        assertEquals(2, blocked.requiredTextProfileDeletions)
        assertEquals(2, blocked.requiredDiyDraftDeletions)

        // Customer buys a higher subscription on Web, then taps "Tải lại" (or resumes app)
        repo.response = Resource.Success(listOf(subscription(2L, "Gói Pro", 10, 10)))
        val refreshed = coordinator.checkQuota(blocked)

        assertTrue(refreshed.verifiedFromServer)
        assertFalse(refreshed.requiresTrim)
        assertEquals(0, refreshed.requiredTextProfileDeletions)
        assertEquals(0, refreshed.requiredDiyDraftDeletions)
        assertEquals(5, refreshed.textProfiles.size)
        assertEquals(5, refreshed.diyDrafts.size)
    }
}

