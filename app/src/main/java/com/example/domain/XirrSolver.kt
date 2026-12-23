package com.example.domain

import com.example.core.DateHelper
import kotlin.math.abs
import kotlin.math.pow

enum class XirrStatus {
    COMPUTED,
    INSUFFICIENT_CASHFLOWS,
    NO_SOLUTION
}

enum class XirrScope(val label: String) {
    ALL("All Assets"),
    ASSET_CLASS("Asset Class"),
    HOLDING("Holding")
}

data class XirrCashflowPoint(
    val isoDate: String,
    val amountPaise: Long
)

data class XirrResult(
    val status: XirrStatus,
    val xirrPct: Double?,
    val methodUsed: String,
    val totalInvestedPaise: Long,
    val totalInflowsPaise: Long,
    val currentValuePaise: Long,
    val absoluteReturnPct: Double
)

/**
 * ACT/365 XIRR solver matching My Wealth Phase 3 specification:
 * - Outflows negative; inflows + synthetic terminal value (+currentValuePaise on asOfDate) positive.
 * - Newton-Raphson (max 100 iterations, tolerance 1e-7).
 * - Brent's method fallback bounded to [-0.9999, 10.0].
 * - Returns null / INSUFFICIENT_CASHFLOWS if all same sign or span < 1 day.
 */
object XirrSolver {
    private const val MIN_RATE = -0.9999
    private const val MAX_RATE = 10.0
    private const val TOLERANCE = 1e-7
    private const val MAX_ITERATIONS = 100

    fun compute(
        cashflows: List<XirrCashflowPoint>,
        currentValuePaise: Long,
        asOfDateIso: String = DateHelper.todayIso()
    ): XirrResult {
        val totalInvested = cashflows.filter { it.amountPaise < 0 }.sumOf { -it.amountPaise }
        val totalInflows = cashflows.filter { it.amountPaise > 0 }.sumOf { it.amountPaise }
        val totalGain = (totalInflows + currentValuePaise) - totalInvested
        val absReturnPct = if (totalInvested > 0L) {
            (totalGain.toDouble() / totalInvested.toDouble()) * 100.0
        } else {
            0.0
        }

        val allFlows = buildList {
            addAll(cashflows.filter { it.amountPaise != 0L && DateHelper.isValidIsoDate(it.isoDate) })
            if (currentValuePaise > 0L) {
                add(XirrCashflowPoint(asOfDateIso, currentValuePaise))
            }
        }.sortedBy { it.isoDate }

        if (allFlows.size < 2) {
            return XirrResult(
                status = XirrStatus.INSUFFICIENT_CASHFLOWS,
                xirrPct = null,
                methodUsed = "NONE",
                totalInvestedPaise = totalInvested,
                totalInflowsPaise = totalInflows,
                currentValuePaise = currentValuePaise,
                absoluteReturnPct = absReturnPct
            )
        }

        val hasNegative = allFlows.any { it.amountPaise < 0 }
        val hasPositive = allFlows.any { it.amountPaise > 0 }
        if (!hasNegative || !hasPositive) {
            return XirrResult(
                status = XirrStatus.INSUFFICIENT_CASHFLOWS,
                xirrPct = null,
                methodUsed = "NONE",
                totalInvestedPaise = totalInvested,
                totalInflowsPaise = totalInflows,
                currentValuePaise = currentValuePaise,
                absoluteReturnPct = absReturnPct
            )
        }

        val t0 = allFlows.first().isoDate
        val daySpan = DateHelper.daysBetweenIso(t0, allFlows.last().isoDate) ?: 0L
        if (daySpan < 1L) {
            return XirrResult(
                status = XirrStatus.INSUFFICIENT_CASHFLOWS,
                xirrPct = null,
                methodUsed = "NONE",
                totalInvestedPaise = totalInvested,
                totalInflowsPaise = totalInflows,
                currentValuePaise = currentValuePaise,
                absoluteReturnPct = absReturnPct
            )
        }

        val amounts = DoubleArray(allFlows.size) { allFlows[it].amountPaise / 100.0 }
        val years = DoubleArray(allFlows.size) { idx ->
            val days = DateHelper.daysBetweenIso(t0, allFlows[idx].isoDate) ?: 0L
            days / 365.0
        }

        fun npv(rate: Double): Double {
            if (rate <= -1.0) return Double.NaN
            val base = 1.0 + rate
            var sum = 0.0
            for (i in amounts.indices) {
                sum += amounts[i] / base.pow(years[i])
            }
            return sum
        }

        fun dNpv(rate: Double): Double {
            if (rate <= -1.0) return Double.NaN
            val base = 1.0 + rate
            var sum = 0.0
            for (i in amounts.indices) {
                if (years[i] != 0.0) {
                    sum -= (years[i] * amounts[i]) / base.pow(years[i] + 1.0)
                }
            }
            return sum
        }

        // 1. Try Newton-Raphson from a couple of sensible starting points
        val initialGuesses = doubleArrayOf(0.12, 0.05, 0.25, -0.15)
        for (guess in initialGuesses) {
            val solved = newtonRaphson(guess, ::npv, ::dNpv)
            if (solved != null) {
                return XirrResult(
                    status = XirrStatus.COMPUTED,
                    xirrPct = solved * 100.0,
                    methodUsed = "Newton-Raphson",
                    totalInvestedPaise = totalInvested,
                    totalInflowsPaise = totalInflows,
                    currentValuePaise = currentValuePaise,
                    absoluteReturnPct = absReturnPct
                )
            }
        }

        // 2. Fallback: bracket + Brent's method bounded to [-0.9999, 10.0]
        val brentRate = brentSolve(::npv)
        if (brentRate != null) {
            return XirrResult(
                status = XirrStatus.COMPUTED,
                xirrPct = brentRate * 100.0,
                methodUsed = "Brent's Method",
                totalInvestedPaise = totalInvested,
                totalInflowsPaise = totalInflows,
                currentValuePaise = currentValuePaise,
                absoluteReturnPct = absReturnPct
            )
        }

        return XirrResult(
            status = XirrStatus.NO_SOLUTION,
            xirrPct = null,
            methodUsed = "UNCONVERGED",
            totalInvestedPaise = totalInvested,
            totalInflowsPaise = totalInflows,
            currentValuePaise = currentValuePaise,
            absoluteReturnPct = absReturnPct
        )
    }

    private fun newtonRaphson(
        initialGuess: Double,
        f: (Double) -> Double,
        df: (Double) -> Double
    ): Double? {
        var r = initialGuess
        for (iter in 0 until MAX_ITERATIONS) {
            if (r < MIN_RATE || r > MAX_RATE || r.isNaN() || r.isInfinite()) return null
            val y = f(r)
            if (y.isNaN() || y.isInfinite()) return null
            if (abs(y) < TOLERANCE) return r
            val dy = df(r)
            if (dy.isNaN() || dy.isInfinite() || abs(dy) < 1e-12) return null
            val next = r - y / dy
            if (next < MIN_RATE || next > MAX_RATE || next.isNaN() || next.isInfinite()) return null
            if (abs(next - r) < TOLERANCE) {
                val finalY = f(next)
                return if (!finalY.isNaN() && abs(finalY) < 1e-4) next else null
            }
            r = next
        }
        return null
    }

    private fun brentSolve(f: (Double) -> Double): Double? {
        // Scan sub-intervals to find a valid sign change inside [-0.9999, 10.0]
        val samples = listOf(
            -0.9999, -0.99, -0.95, -0.9, -0.8, -0.7, -0.6, -0.5, -0.4, -0.3, -0.2, -0.1,
            -0.05, 0.0, 0.05, 0.1, 0.15, 0.2, 0.3, 0.5, 0.75, 1.0, 1.5, 2.0, 3.0, 5.0, 7.5, 10.0
        )
        var a = MIN_RATE
        var b = MAX_RATE
        var foundBracket = false
        for (i in 0 until samples.lastIndex) {
            val x1 = samples[i]
            val x2 = samples[i + 1]
            val y1 = f(x1)
            val y2 = f(x2)
            if (y1.isNaN() || y2.isNaN() || y1.isInfinite() || y2.isInfinite()) continue
            if (abs(y1) < TOLERANCE) return x1
            if (abs(y2) < TOLERANCE) return x2
            if ((y1 < 0 && y2 > 0) || (y1 > 0 && y2 < 0)) {
                a = x1
                b = x2
                foundBracket = true
                break
            }
        }
        if (!foundBracket) return null

        var fa = f(a)
        var fb = f(b)
        var c = a
        var fc = fa
        var d = b - a
        var e = d

        for (iter in 0 until MAX_ITERATIONS) {
            if ((fb > 0 && fc > 0) || (fb < 0 && fc < 0)) {
                c = a
                fc = fa
                d = b - a
                e = d
            }
            if (abs(fc) < abs(fb)) {
                a = b; b = c; c = a
                fa = fb; fb = fc; fc = fa
            }
            val tol = 2.0 * 2.220446049250313e-16 * abs(b) + 0.5 * TOLERANCE
            val m = 0.5 * (c - b)
            if (abs(m) <= tol || abs(fb) < TOLERANCE) {
                return b
            }
            if (abs(e) >= tol && abs(fa) > abs(fb)) {
                val s = fb / fa
                val p: Double
                val q: Double
                if (a == c) {
                    p = 2.0 * m * s
                    q = 1.0 - s
                } else {
                    val q1 = fa / fc
                    val r1 = fb / fc
                    p = s * (2.0 * m * q1 * (q1 - r1) - (b - a) * (r1 - 1.0))
                    q = (q1 - 1.0) * (r1 - 1.0) * (s - 1.0)
                }
                val adjP = if (p > 0) -q else q
                val num = abs(p)
                if (2.0 * num < minOf(3.0 * m * adjP - abs(tol * adjP), abs(e * adjP))) {
                    e = d
                    d = if (p > 0) -num / adjP else num / adjP
                } else {
                    d = m
                    e = m
                }
            } else {
                d = m
                e = m
            }
            a = b
            fa = fb
            b += if (abs(d) > tol) d else if (m > 0) tol else -tol
            fb = f(b)
            if (fb.isNaN() || fb.isInfinite()) return null
        }
        return if (abs(fb) < 1e-4) b else null
    }
}
