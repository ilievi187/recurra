package io.github.ilievi187.recurra

import io.github.ilievi187.recurra.domain.ReminderKind
import io.github.ilievi187.recurra.domain.ReminderPlanner
import io.github.ilievi187.recurra.domain.Subscription
import io.github.ilievi187.recurra.domain.SubscriptionStatus
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderPlannerTest {
    private val today = LocalDate(2028, 2, 27)
    private val renewal = Subscription("demo", "Synthetic subscription", 0.0, nextRenewalDate = "2028-03-03")

    @Test
    fun usesCalendarDaysAcrossLeapDay() {
        val reminder = ReminderPlanner.plan(listOf(renewal), today).single()
        assertEquals(ReminderKind.RENEWAL, reminder.key.kind)
        assertEquals(LocalDate(2028, 2, 29), reminder.remindOn)
        assertEquals(LocalDate(2028, 3, 3), reminder.key.dueDate)
    }

    @Test
    fun remindsTodayForMissedLeadButNotExpiredEvent() {
        val result = ReminderPlanner.plan(listOf(
            renewal.copy(nextRenewalDate = "2028-02-26"),
            renewal.copy(id = "soon", nextRenewalDate = "2028-02-28", reminderDaysBefore = Int.MAX_VALUE),
        ), today)
        assertEquals("soon", result.single().key.subscriptionId)
        assertEquals(today, result.single().remindOn)
    }

    @Test
    fun trialUsesExplicitEndEvenWhenAutoRenewIsOff() {
        val reminder = ReminderPlanner.plan(listOf(
            renewal.copy(isFreeTrial = true, trialEndDate = "2028-03-02", autoRenew = false),
        ), today).single()
        assertEquals(ReminderKind.TRIAL_END, reminder.key.kind)
        assertEquals(LocalDate(2028, 2, 28), reminder.remindOn)
        assertEquals(LocalDate(2028, 3, 2), reminder.key.dueDate)
    }

    @Test
    fun ignoresInvalidInactiveAndIneligibleEvents() {
        val candidates = listOf(
            renewal.copy(id = ""), renewal.copy(autoRenew = false),
            renewal.copy(status = SubscriptionStatus.PAUSED),
            renewal.copy(status = SubscriptionStatus.ARCHIVED),
            renewal.copy(nextRenewalDate = "2028-02-30"),
            renewal.copy(isFreeTrial = true, trialEndDate = null),
            renewal.copy(isFreeTrial = true, trialEndDate = "invalid"),
        )
        assertEquals(emptyList(), ReminderPlanner.plan(candidates, today))
    }

    @Test
    fun zeroAndNegativeLeadDaysRemindOnDueDateAndKeysSurviveLeadChanges() {
        val zero = ReminderPlanner.plan(listOf(renewal.copy(reminderDaysBefore = 0)), today).single()
        val negative = ReminderPlanner.plan(listOf(renewal.copy(reminderDaysBefore = -1)), today).single()
        val normal = ReminderPlanner.plan(listOf(renewal), today).single()
        assertEquals(zero, negative)
        assertEquals(zero.key.dueDate, zero.remindOn)
        assertEquals(normal.key, zero.key)
    }

    @Test
    fun breaksTiesDeterministicallyAndDeduplicatesEventKeys() {
        val result = ReminderPlanner.plan(listOf(
            renewal, renewal.copy(id = "b"), renewal.copy(id = "a"), renewal,
        ), today)
        assertEquals(listOf("a", "b", "demo"), result.map { it.key.subscriptionId })
    }
}
