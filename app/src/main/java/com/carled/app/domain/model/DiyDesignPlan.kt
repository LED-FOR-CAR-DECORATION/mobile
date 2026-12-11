package com.carled.app.domain.model

import com.carled.app.core.common.Resource
import com.carled.app.data.remote.dto.CustomerActiveSubscriptionResponse
import com.carled.app.domain.repository.SubscriptionRepository
import java.util.concurrent.atomic.AtomicReference

/**
 * Defines how many DIY pixel-art drafts a customer can keep saved on their phone.
 * Mirrors [TextProfilePlan]: default is [BASIC] (3 drafts) and active subscriptions
 * raise the limit via `maxDiyDesigns` (e.g. 5, 10, 20).
 */
data class DiyDesignPlan(val limit: Int, val title: String, val code: String? = null) {
    companion object {
        val BASIC = DiyDesignPlan(3, "Mặc định", "BASIC")

        fun fromServerLimit(limit: Int, planName: String? = null): DiyDesignPlan =
            if (limit <= BASIC.limit) {
                BASIC
            } else {
                DiyDesignPlan(
                    limit = limit,
                    title = planName?.takeIf { it.isNotBlank() } ?: "Gói $limit bản DIY"
                )
            }
    }
}

fun interface DiyDesignPlanProvider {
    fun currentPlan(): DiyDesignPlan
}

/** Default until a real entitlement has been fetched at least once (logged-out or before first refresh). */
object PendingDiyDesignPlans : DiyDesignPlanProvider {
    override fun currentPlan(): DiyDesignPlan = DiyDesignPlan.BASIC
}

/**
 * Resolves the DIY design slot limit from the customer's active subscription
 * entitlements (`maxDiyDesigns` from GET /api/customer/subscriptions/active/all),
 * falling back to [DiyDesignPlan.BASIC] (3) until the first successful [refresh]
 * and retaining the last known-good value on transient network errors.
 */
class ServerDiyDesignPlanProvider(
    private val subscriptionRepository: SubscriptionRepository
) : DiyDesignPlanProvider {

    private val cached = AtomicReference(DiyDesignPlan.BASIC)

    override fun currentPlan(): DiyDesignPlan = cached.get()

    /** Drops back to BASIC — call on logout so the next signed-in user doesn't inherit a stale cached entitlement. */
    fun reset() {
        cached.set(DiyDesignPlan.BASIC)
    }

    fun applySubscriptions(subscriptions: List<CustomerActiveSubscriptionResponse>): DiyDesignPlan {
        val best = subscriptions.maxByOrNull { it.maxDiyDesigns }
        val effectiveLimit = maxOf(
            DiyDesignPlan.BASIC.limit,
            best?.maxDiyDesigns ?: DiyDesignPlan.BASIC.limit
        )
        val resolved = if (effectiveLimit <= DiyDesignPlan.BASIC.limit) {
            DiyDesignPlan.BASIC
        } else {
            DiyDesignPlan.fromServerLimit(effectiveLimit, best?.planName)
        }
        cached.set(resolved)
        return resolved
    }

    suspend fun refresh() {
        when (val result = subscriptionRepository.getActiveSubscriptions()) {
            is Resource.Success -> applySubscriptions(result.data)
            is Resource.Error -> Unit // keep last known-good plan
            else -> Unit
        }
    }
}
