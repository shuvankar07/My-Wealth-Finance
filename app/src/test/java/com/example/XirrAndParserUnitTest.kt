package com.example

import com.example.core.InrFormatter
import com.example.data.model.Category
import com.example.data.model.CategoryKind
import com.example.domain.DuplicateFlag
import com.example.domain.StatementParser
import com.example.domain.XirrCashflowPoint
import com.example.domain.XirrSolver
import com.example.domain.XirrStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XirrAndParserUnitTest {

    @Test
    fun inrFormatter_usesIndianGrouping() {
        assertEquals("₹12,45,678", InrFormatter.formatPaise(124567800L))
        assertEquals("-₹5,000.50", InrFormatter.formatPaise(-500050L, showDecimals = true))
        assertEquals("₹ ••••••", InrFormatter.formatPaise(124567800L, hidden = true))
        assertEquals("₹1.25Cr", InrFormatter.formatCompactPaise(1250000000L))
        assertEquals("₹12.50L", InrFormatter.formatCompactPaise(125000000L))
    }

    @Test
    fun xirrSolver_computesOneYearTenPercentReturn() {
        val result = XirrSolver.compute(
            cashflows = listOf(XirrCashflowPoint("2025-01-01", -10000000L)),
            currentValuePaise = 11000000L,
            asOfDateIso = "2026-01-01"
        )
        assertEquals(XirrStatus.COMPUTED, result.status)
        assertNotNull(result.xirrPct)
        assertEquals(10.0, result.xirrPct!!, 0.05)
        assertEquals(10.0, result.absoluteReturnPct, 0.01)
    }

    @Test
    fun xirrSolver_returnsInsufficientForSameSignOrSameDay() {
        val sameSign = XirrSolver.compute(
            cashflows = listOf(XirrCashflowPoint("2025-01-01", -5000000L)),
            currentValuePaise = 0L,
            asOfDateIso = "2026-01-01"
        )
        assertEquals(XirrStatus.INSUFFICIENT_CASHFLOWS, sameSign.status)
        assertNull(sameSign.xirrPct)

        val sameDay = XirrSolver.compute(
            cashflows = listOf(XirrCashflowPoint("2026-01-01", -5000000L)),
            currentValuePaise = 5200000L,
            asOfDateIso = "2026-01-01"
        )
        assertEquals(XirrStatus.INSUFFICIENT_CASHFLOWS, sameDay.status)
        assertNull(sameDay.xirrPct)
    }

    @Test
    fun statementParser_parsesSampleHdfcCsvAndFlagsDuplicates() {
        val categories = listOf(
            Category(id = "cat_salary", name = "Salary", kind = CategoryKind.INCOME.name),
            Category(id = "cat_dining", name = "Dining", kind = CategoryKind.EXPENSE.name),
            Category(id = "cat_groceries", name = "Groceries", kind = CategoryKind.EXPENSE.name),
            Category(id = "cat_investments", name = "Investments", kind = CategoryKind.EXPENSE.name),
            Category(id = "cat_utilities", name = "Utilities", kind = CategoryKind.EXPENSE.name),
            Category(id = "cat_misc", name = "Miscellaneous", kind = CategoryKind.EXPENSE.name)
        )
        val parsed = StatementParser.parseCsv(
            rawBytes = StatementParser.sampleHdfcCsvBytes(),
            accountId = "acc_hdfc",
            categories = categories,
            rules = emptyList(),
            existingTransactions = emptyList()
        )
        assertEquals("CSV", parsed.fileFormat)
        assertEquals("UTF-8", parsed.detectedEncoding)
        assertTrue(parsed.rows.size >= 8)
        val salaryRow = parsed.rows.first()
        assertEquals("2026-12-01", salaryRow.txDate)
        assertEquals(18500000L, salaryRow.amountPaise)
        assertEquals("Salary", salaryRow.categoryName)

        // Append duplicate line and ensure EXACT_MATCH detected
        val dupCsv = String(StatementParser.sampleHdfcCsvBytes(), Charsets.UTF_8) +
            "\n05/12/2026,UPI-SWIGGY-swiggy@icici-434011223344,434011223344,1245.50,,"
        val parsedDup = StatementParser.parseCsv(
            rawBytes = dupCsv.toByteArray(Charsets.UTF_8),
            accountId = "acc_hdfc",
            categories = categories,
            rules = emptyList(),
            existingTransactions = emptyList()
        )
        assertTrue(parsedDup.rows.any { it.duplicateFlag == DuplicateFlag.EXACT_MATCH })
    }
}
