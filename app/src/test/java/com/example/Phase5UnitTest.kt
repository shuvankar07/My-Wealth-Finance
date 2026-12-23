package com.example

import com.example.data.model.CommitmentAlertType
import com.example.data.model.CommitmentPaymentKind
import com.example.data.model.IncomeFrequency
import com.example.data.model.IncomeSource
import com.example.data.model.LoanItem
import com.example.data.model.Phase5Calculator
import com.example.data.model.SubscriptionFrequency
import com.example.data.model.SubscriptionItem
import com.example.data.model.SubscriptionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5UnitTest {

    @Test
    fun loanBalances_andThreeDayEmiAlert() {
        val today = "2026-12-23"
        val loan = LoanItem(
            id = "l1",
            loanName = "Home Loan",
            lender = "HDFC Bank",
            principalPaise = 350000000L,
            interestRateBps = 860L,
            emiAmountPaise = 3060000L,
            tenureMonths = 240L,
            paidPaise = 30600000L,
            paidInstallments = 10L,
            nextDueDate = "2026-12-26", // exactly 3 days out
            autoRemind3Days = true
        )
        assertEquals(319400000L, loan.remainingPaise)
        assertEquals(230L, loan.installmentsLeft)
        assertEquals("2027-01-26", Phase5Calculator.advanceDateByMonths(loan.nextDueDate, 1))

        val alerts = Phase5Calculator.evaluateAlerts(listOf(loan), emptyList(), today)
        assertEquals(1, alerts.size)
        assertEquals(CommitmentPaymentKind.LOAN_EMI, alerts.first().kind)
        assertEquals(CommitmentAlertType.DUE_IN_3_DAYS, alerts.first().type)
        assertEquals("Due in 3 days", alerts.first().triggerLabel)
    }

    @Test
    fun subscriptionRenewalAlerts_andDateAdvancement() {
        val today = "2026-12-23"
        val jio = SubscriptionItem(
            id = "s1",
            serviceName = "Jio 84d",
            category = "Mobile Recharge",
            amountPaise = 85900L,
            billingDate = "2026-10-03",
            renewalDate = "2026-12-26", // 3 days out
            frequency = SubscriptionFrequency.DAYS_84.name,
            status = SubscriptionStatus.ACTIVE.name,
            autoRemind3Days = true
        )
        val pausedSub = jio.copy(id = "s2", status = SubscriptionStatus.PAUSED.name)

        assertEquals("2027-03-20", Phase5Calculator.advanceSubscriptionDate("2026-12-26", SubscriptionFrequency.DAYS_84))
        assertEquals("Due in 3d", jio.displayStatusLabel(today))
        assertEquals("Paused", pausedSub.displayStatusLabel(today))

        val alerts = Phase5Calculator.evaluateAlerts(emptyList(), listOf(jio, pausedSub), today)
        assertEquals(1, alerts.size)
        assertEquals(CommitmentPaymentKind.SUBSCRIPTION, alerts.first().kind)
        assertEquals("Renews in 3 days", alerts.first().triggerLabel)
    }

    @Test
    fun incomeSource_monthlyEquivalent_andDateAdvance() {
        val salary = IncomeSource(
            id = "i1",
            sourceName = "Salary",
            sourceType = "Salary",
            amountPaise = 10000000L,
            frequency = IncomeFrequency.MONTHLY.name
        )
        val annualBonus = IncomeSource(
            id = "i2",
            sourceName = "Annual Interest",
            sourceType = "Interest",
            amountPaise = 1200000L,
            frequency = IncomeFrequency.YEARLY.name
        )
        val summary = Phase5Calculator.summarize(emptyList(), listOf(salary, annualBonus), emptyList(), "2026-12-23")
        assertEquals(10100000L, summary.totalMonthlyIncomeRunRatePaise)
        assertEquals("2027-01-01", Phase5Calculator.advanceIncomeDate("2026-12-01", IncomeFrequency.MONTHLY))
        assertNull(Phase5Calculator.advanceIncomeDate("2026-12-01", IncomeFrequency.ONE_TIME))
        assertTrue(Phase5Calculator.advanceIncomeDate("2026-12-01", IncomeFrequency.WEEKLY) == "2026-12-08")
    }
}
