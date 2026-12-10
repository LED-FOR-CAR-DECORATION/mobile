package com.carled.app.domain.model

import com.carled.app.core.common.Resource
import com.carled.app.data.remote.dto.CustomerActiveSubscriptionResponse
import com.carled.app.domain.repository.SubscriptionRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DiyDesignPlanTest {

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

    @Test
    fun defaultsToThreeDiyDesignsBeforeRefresh() {
        val repo = FakeSubscriptionRepository(Resource.Success(emptyList()))
        val provider = ServerDiyDesignPlanProvider(repo)

        assertEquals(3, provider.currentPlan().limit)
        assertEquals(DiyDesignPlan.BASIC, provider.currentPlan())
    }

    @Test
    fun upgradesFromThreeToFiveWhenStandardSubscriptionIsActive() = runBlocking {
        val repo = FakeSubscriptionRepository(
            Resource.Success(
                listOf(
                    CustomerActiveSubscriptionResponse(
                        subscriptionId = 1L,
                        planCode = "VIP_STANDARD_30D",
                        planName = "Gói Tiêu Chuẩn",
                        isLifetime = false,
                        durationDays = 30,
                        maxMobileProfiles = 5,
                        maxDiyDesigns = 5
                    )
                )
            )
        )
        val provider = ServerDiyDesignPlanProvider(repo)

        provider.refresh()

        assertEquals(5, provider.currentPlan().limit)
        assertEquals("Gói Tiêu Chuẩn", provider.currentPlan().title)
    }

    @Test
    fun picksHighestLimitAcrossMultipleSubscriptionsAndRetainsOnError() = runBlocking {
        val repo = FakeSubscriptionRepository(
            Resource.Success(
                listOf(
                    CustomerActiveSubscriptionResponse(
                        subscriptionId = 1L,
                        planCode = "VIP_STANDARD_30D",
                        planName = "Gói Tiêu Chuẩn",
                        isLifetime = false,
                        maxDiyDesigns = 5
                    ),
                    CustomerActiveSubscriptionResponse(
                        subscriptionId = 2L,
                        planCode = "VIP_PRO_30D",
                        planName = "Gói Mở Rộng",
                        isLifetime = false,
                        maxDiyDesigns = 10
                    )
                )
            )
        )
        val provider = ServerDiyDesignPlanProvider(repo)

        provider.refresh()
        assertEquals(10, provider.currentPlan().limit)

        repo.response = Resource.Error("Network unavailable")
        provider.refresh()
        assertEquals(10, provider.currentPlan().limit)

        provider.reset()
        assertEquals(3, provider.currentPlan().limit)
        assertEquals(DiyDesignPlan.BASIC, provider.currentPlan())
    }
}
