package io.github.ilievi187.recurra.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus

enum class ReminderKind { RENEWAL, TRIAL_END }

/** Identifies an event across recalculations, even if its reminder lead time changes. */
data class ReminderKey(val subscriptionId: String, val kind: ReminderKind, val dueDate: LocalDate)

data class PlannedReminder(val key: ReminderKey, val remindOn: LocalDate)

object ReminderPlanner {
    /**
     * Plans the next recorded event per active subscription, in local calendar dates.
     * Trials use their explicit end even if auto-renew is off. Regular renewals require auto-renew.
     * No later cycle is inferred from stale dates. A missed lead date is clamped to today only
     * if the event has not passed. Delivery time and already-delivered keys belong to the adapter.
     */
    fun plan(subscriptions: List<Subscription>, today: LocalDate): List<PlannedReminder> =
        subscriptions.mapNotNull { subscription ->
            if (subscription.status != SubscriptionStatus.ACTIVE || subscription.id.isBlank()) {
                return@mapNotNull null
            }
            val kind: ReminderKind
            val date: String?
            if (subscription.isFreeTrial) {
                kind = ReminderKind.TRIAL_END
                date = subscription.trialEndDate
            } else {
                if (!subscription.autoRenew) return@mapNotNull null
                kind = ReminderKind.RENEWAL
                date = subscription.nextRenewalDate
            }
            val due = FinanceCalculator.parseDateOrNull(date) ?: return@mapNotNull null
            if (due < today) return@mapNotNull null
            val lead = subscription.reminderDaysBefore.coerceAtLeast(0)
            val remindOn = if (lead >= today.daysUntil(due)) today else due.minus(DatePeriod(days = lead))
            PlannedReminder(ReminderKey(subscription.id, kind, due), remindOn)
        }.sortedWith(compareBy({ it.remindOn }, { it.key.dueDate }, { it.key.subscriptionId }, { it.key.kind }))
            .distinctBy { it.key }
}
