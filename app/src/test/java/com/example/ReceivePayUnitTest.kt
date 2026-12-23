package com.example

import com.example.data.model.CounterpartyEntry
import com.example.data.model.EntryDirection
import com.example.data.model.EntryStatus
import com.example.data.model.ReceivePayAlertType
import com.example.data.model.ReceivePayCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceivePayUnitTest {

    @Test
    fun naranElectricityBill_partialAndFullSettlement() {
        val today = "2026-12-23"
        val due = "2026-12-30"

        val pending = CounterpartyEntry(
            id = "naran_1",
            direction = EntryDirection.RECEIVABLE.name,
            personName = "Naran",
            txnDate = today,
            amountPaise = 200000L, // ₹2,000
            settledPaise = 0L,
            purpose = "Electricity Bill",
            expectedDueDate = due
        )
        assertEquals(200000L, pending.remainingPaise)
        assertEquals(EntryStatus.PENDING, pending.effectiveStatus(today))

        // Naran returns ₹500 → remaining should be ₹1,500
        val partial = pending.copy(settledPaise = 50000L)
        assertEquals(150000L, partial.remainingPaise)
        assertEquals(EntryStatus.PARTIALLY_SETTLED, partial.effectiveStatus(today))

        // Naran returns remaining ₹1,500 → Settled
        val settled = partial.copy(settledPaise = 200000L)
        assertEquals(0L, settled.remainingPaise)
        assertEquals(EntryStatus.SETTLED, settled.effectiveStatus(today))
    }

    @Test
    fun overdueStatus_detectedWhenPastDueWithBalance() {
        val today = "2026-12-23"
        val overdueEntry = CounterpartyEntry(
            id = "pay_1",
            direction = EntryDirection.PAYABLE.name,
            personName = "Arjun",
            txnDate = "2026-12-10",
            amountPaise = 450000L,
            settledPaise = 150000L,
            purpose = "Trip split",
            expectedDueDate = "2026-12-20"
        )
        assertEquals(EntryStatus.OVERDUE, overdueEntry.effectiveStatus(today))
        val alerts = ReceivePayCalculator.evaluateAlerts(listOf(overdueEntry), today)
        assertEquals(1, alerts.size)
        assertEquals(ReceivePayAlertType.OVERDUE, alerts.first().type)
        assertEquals("Overdue 3d", alerts.first().triggerLabel)
    }

    @Test
    fun reminderTriggers_threeDaysBefore_dueToday_andCustomDate() {
        val today = "2026-12-23"
        val dueIn3 = CounterpartyEntry(
            id = "e1",
            direction = EntryDirection.RECEIVABLE.name,
            personName = "Naran",
            txnDate = today,
            amountPaise = 200000L,
            settledPaise = 0L,
            expectedDueDate = "2026-12-26",
            autoRemind3Days = true,
            autoRemindOnDue = true
        )
        val dueToday = dueIn3.copy(id = "e2", expectedDueDate = today)
        val customToday = dueIn3.copy(
            id = "e3",
            expectedDueDate = "2026-12-31",
            customReminderDate = today
        )
        val settled = dueToday.copy(id = "e4", settledPaise = 200000L)

        val summary = ReceivePayCalculator.summarize(
            listOf(dueIn3, dueToday, customToday, settled),
            today
        )
        assertEquals(600000L, summary.totalReceivablePaise)
        assertEquals(0L, summary.totalPayablePaise)
        assertEquals(600000L, summary.netOutstandingPaise)
        assertEquals(1, summary.settledCount)
        assertEquals(2, summary.upcomingCount) // e1 (3d) and e2 (0d) within 0..7 days

        val types = summary.alerts.map { it.type }.toSet()
        assertTrue(ReceivePayAlertType.DUE_IN_3_DAYS in types)
        assertTrue(ReceivePayAlertType.DUE_TODAY in types)
        assertTrue(ReceivePayAlertType.CUSTOM_REMINDER in types)
        assertEquals(3, summary.alerts.size) // settled entry emits no alert
    }
}
