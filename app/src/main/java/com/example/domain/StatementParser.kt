package com.example.domain

import com.example.core.DateHelper
import com.example.core.SecurityHelper
import com.example.data.model.CategorizationRule
import com.example.data.model.Category
import com.example.data.model.RuleMatchType
import com.example.data.model.TransactionRecord
import com.example.data.model.TxnType
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class DuplicateFlag(val label: String) {
    NONE("Unique"),
    EXACT_MATCH("Exact Dup"),
    POSSIBLE_MATCH("Possible Dup")
}

enum class CategorizationTier(val label: String) {
    TIER_1_RULE("T1 Rule"),
    TIER_2_REGEX("T2 Regex"),
    TIER_3_AI("T3 AI"),
    UNCLASSIFIED("Unmatched")
}

enum class StagingAction {
    IMPORT,
    SKIP
}

data class StagingRow(
    val rowId: String,
    val txDate: String,
    val rawNarration: String,
    val normalizedNarration: String,
    val merchantName: String,
    val utrRrn: String?,
    val amountPaise: Long, // signed: negative = debit/expense, positive = credit/income
    val categoryId: String,
    val categoryName: String,
    val tier: CategorizationTier,
    val confidence: Double,
    val needsReview: Boolean,
    val duplicateFlag: DuplicateFlag,
    val dedupHash: String,
    val action: StagingAction
)

data class ParsedStatementResult(
    val fileFormat: String,
    val detectedEncoding: String,
    val detectedDelimiter: Char,
    val rows: List<StagingRow>
)

object StatementParser {

    fun decodeBytes(bytes: ByteArray): Pair<String, String> {
        val utf8Decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            val decoded = utf8Decoder.decode(ByteBuffer.wrap(bytes)).toString()
            decoded.removePrefix("\uFEFF") to "UTF-8"
        } catch (_: CharacterCodingException) {
            val win1252 = Charset.forName("windows-1252")
            String(bytes, win1252).removePrefix("\uFEFF") to "Windows-1252"
        }
    }

    fun parseCsv(
        rawBytes: ByteArray,
        accountId: String,
        categories: List<Category>,
        rules: List<CategorizationRule>,
        existingTransactions: List<TransactionRecord>
    ): ParsedStatementResult {
        val (text, encoding) = decodeBytes(rawBytes)
        val lines = text.split(Regex("\\r?\\n")).filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            return ParsedStatementResult("CSV", encoding, ',', emptyList())
        }

        val delimiter = sniffDelimiter(lines.take(15))
        val parsedRows = lines.map { splitDelimitedLine(it, delimiter) }
        val headerIndex = findHeaderRowIndex(parsedRows) ?: 0
        val headers = parsedRows[headerIndex].map { it.trim().lowercase(Locale.US) }

        val dateIdx = findColumnIndex(headers, listOf("txn date", "transaction date", "value date", "date"))
        val narrIdx = findColumnIndex(headers, listOf("narration", "description", "particulars", "remarks", "details"))
        val debitIdx = findColumnIndex(headers, listOf("withdrawal", "debit", "dr amount", "debit amt", "withdrawal amt."))
        val creditIdx = findColumnIndex(headers, listOf("deposit", "credit", "cr amount", "credit amt", "deposit amt."))
        val amountIdx = findColumnIndex(headers, listOf("amount", "txn amount", "transaction amount"))
        val drCrIdx = findColumnIndex(headers, listOf("dr/cr", "type", "cr/dr", "indicator"))
        val refIdx = findColumnIndex(headers, listOf("chq", "ref", "utr", "rrn", "reference"))

        val existingAccountTxns = existingTransactions.filter { it.accountId == accountId }
        val exactHashes = existingAccountTxns.mapNotNull { it.dedupHash }.toSet()
        val existingSignatures = existingAccountTxns.map { tx ->
            val signedAmt = if (tx.txnType == TxnType.INCOME) tx.amountPaise else -tx.amountPaise
            Triple(tx.txnDate, signedAmt, tx.utrRrn.orEmpty() to normalizeNarration(tx.merchant + " " + tx.note))
        }
        val seenBatchHashes = mutableSetOf<String>()

        val stagingRows = mutableListOf<StagingRow>()
        for (i in (headerIndex + 1) until parsedRows.size) {
            val cols = parsedRows[i]
            if (cols.size < 2) continue

            val rawDate = dateIdx?.let { cols.getOrNull(it) }?.trim().orEmpty()
            val isoDate = normalizeDateToIso(rawDate) ?: continue

            val rawNarration = narrIdx?.let { cols.getOrNull(it) }?.trim().orEmpty()
                .ifBlank { cols.drop(1).joinToString(" ").trim() }
            if (rawNarration.isBlank() || rawNarration.lowercase(Locale.US).startsWith("opening balance")) {
                continue
            }

            val signedPaise = extractSignedAmountPaise(cols, debitIdx, creditIdx, amountIdx, drCrIdx)
                ?: continue
            if (signedPaise == 0L) continue

            val explicitRef = refIdx?.let { cols.getOrNull(it) }?.trim()?.takeIf { it.isNotBlank() && it != "-" }
            val (merchantName, extractedUtr) = extractMerchantAndUtr(rawNarration)
            val finalUtr = explicitRef ?: extractedUtr
            val normalizedNarr = normalizeNarration(rawNarration)
            val dedupHash = SecurityHelper.sha256Hex("$accountId|$isoDate|$signedPaise|$normalizedNarr")

            val dupFlag = detectDuplicate(
                isoDate = isoDate,
                signedPaise = signedPaise,
                utr = finalUtr,
                normalizedNarr = normalizedNarr,
                dedupHash = dedupHash,
                exactHashes = exactHashes,
                seenBatchHashes = seenBatchHashes,
                existingSignatures = existingSignatures
            )
            seenBatchHashes.add(dedupHash)

            val catMatch = categorizeTier1And2(
                rawNarration = rawNarration,
                merchantName = merchantName,
                signedPaise = signedPaise,
                rules = rules,
                categories = categories
            )

            val action = if (dupFlag != DuplicateFlag.NONE) StagingAction.SKIP else StagingAction.IMPORT

            stagingRows.add(
                StagingRow(
                    rowId = "row_$i",
                    txDate = isoDate,
                    rawNarration = rawNarration,
                    normalizedNarration = normalizedNarr,
                    merchantName = merchantName,
                    utrRrn = finalUtr,
                    amountPaise = signedPaise,
                    categoryId = catMatch.categoryId,
                    categoryName = catMatch.categoryName,
                    tier = catMatch.tier,
                    confidence = catMatch.confidence,
                    needsReview = catMatch.confidence < 0.70,
                    duplicateFlag = dupFlag,
                    dedupHash = dedupHash,
                    action = action
                )
            )
        }

        val formatLabel = if (delimiter == '\t') "TSV" else "CSV"
        return ParsedStatementResult(formatLabel, encoding, delimiter, stagingRows)
    }

    private fun sniffDelimiter(sampleLines: List<String>): Char {
        val candidates = listOf(',', ';', '\t')
        return candidates.maxByOrNull { delim ->
            sampleLines.sumOf { line -> line.count { it == delim } }
        } ?: ','
    }

    private fun splitDelimitedLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    private fun findHeaderRowIndex(rows: List<List<String>>): Int? {
        val keywords = listOf("date", "narration", "description", "particulars", "debit", "credit", "withdrawal", "deposit", "amount")
        return rows.indices.take(15).maxByOrNull { idx ->
            val joined = rows[idx].joinToString(" ").lowercase(Locale.US)
            keywords.count { joined.contains(it) }
        }?.takeIf { idx ->
            val joined = rows[idx].joinToString(" ").lowercase(Locale.US)
            keywords.count { joined.contains(it) } >= 2
        }
    }

    private fun findColumnIndex(headers: List<String>, candidates: List<String>): Int? {
        for (candidate in candidates) {
            val idx = headers.indexOfFirst { it.contains(candidate) }
            if (idx >= 0) return idx
        }
        return null
    }

    private fun normalizeDateToIso(raw: String): String? {
        val trimmed = raw.trim().replace(".", "/")
        if (trimmed.isEmpty()) return null
        if (DateHelper.isValidIsoDate(trimmed)) return trimmed

        val formats = listOf(
            "dd/MM/yyyy", "dd-MM-yyyy", "dd/MM/yy", "dd-MM-yy",
            "dd MMM yyyy", "dd-MMM-yyyy", "dd MMM yy", "dd-MMM-yy",
            "yyyy/MM/dd", "MM/dd/yyyy"
        )
        val outFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        for (pattern in formats) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = parser.parse(trimmed) ?: continue
                return outFmt.format(parsed)
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun extractSignedAmountPaise(
        cols: List<String>,
        debitIdx: Int?,
        creditIdx: Int?,
        amountIdx: Int?,
        drCrIdx: Int?
    ): Long? {
        if (debitIdx != null || creditIdx != null) {
            val debit = debitIdx?.let { parseCellAmountPaise(cols.getOrNull(it)) } ?: 0L
            val credit = creditIdx?.let { parseCellAmountPaise(cols.getOrNull(it)) } ?: 0L
            if (debit != 0L) return -abs(debit)
            if (credit != 0L) return abs(credit)
        }
        if (amountIdx != null) {
            val rawAmt = cols.getOrNull(amountIdx)?.trim().orEmpty()
            val parsed = parseCellAmountPaise(rawAmt) ?: return null
            val drCr = drCrIdx?.let { cols.getOrNull(it) }?.trim()?.uppercase(Locale.US).orEmpty()
            return when {
                rawAmt.contains("CR", ignoreCase = true) || drCr.startsWith("C") -> abs(parsed)
                rawAmt.contains("DR", ignoreCase = true) || drCr.startsWith("D") -> -abs(parsed)
                rawAmt.startsWith("(") && rawAmt.endsWith(")") -> -abs(parsed)
                rawAmt.startsWith("-") -> -abs(parsed)
                else -> parsed
            }
        }
        return null
    }

    private fun parseCellAmountPaise(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace("₹", "")
            .replace("INR", "", ignoreCase = true)
            .replace("CR", "", ignoreCase = true)
            .replace("DR", "", ignoreCase = true)
            .replace(",", "")
            .replace("(", "")
            .replace(")", "")
            .replace(" ", "")
        if (cleaned.isEmpty() || cleaned == "-") return null
        val value = cleaned.toDoubleOrNull() ?: return null
        return Math.round(value * 100.0)
    }

    fun normalizeNarration(raw: String): String {
        return raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractMerchantAndUtr(raw: String): Pair<String, String?> {
        val utrRegex = Regex("\\b(?:UTR|RRN|IMPS|NEFT|UPI)?[-/\\s]*([0-9]{12}|[A-Z]{4}[0-9A-Z]{10,18})\\b", RegexOption.IGNORE_CASE)
        val utrMatch = utrRegex.find(raw)?.groupValues?.getOrNull(1)
            ?.takeIf { it.length >= 10 && it.any { c -> c.isDigit() } }

        val upiParts = raw.split("-", "/")
        val cleanedMerchant = when {
            raw.startsWith("UPI", ignoreCase = true) && upiParts.size >= 3 -> {
                upiParts.drop(1)
                    .firstOrNull { p ->
                        p.length >= 3 &&
                            !p.all { it.isDigit() } &&
                            !p.equals("DR", true) &&
                            !p.equals("CR", true) &&
                            !p.equals("P2M", true) &&
                            !p.equals("P2A", true) &&
                            !p.contains("hdfc", true) &&
                            !p.contains("icic", true) &&
                            !p.contains("sbin", true)
                    }
                    ?.replace("@.*", "")
                    ?.trim()
                    ?: raw.take(36)
            }
            raw.startsWith("NEFT", ignoreCase = true) ||
                raw.startsWith("IMPS", ignoreCase = true) ||
                raw.startsWith("RTGS", ignoreCase = true) -> {
                upiParts.drop(2)
                    .firstOrNull { it.length >= 3 && !it.all { ch -> ch.isDigit() } }
                    ?.trim()
                    ?: raw.take(36)
            }
            raw.startsWith("ACH", ignoreCase = true) -> {
                raw.replace(Regex("^ACH[\\s/-]+(DR|CR)?[\\s/-]*", RegexOption.IGNORE_CASE), "")
                    .split("-", "/")
                    .firstOrNull { it.isNotBlank() }
                    ?.trim()
                    ?: raw.take(36)
            }
            else -> raw.take(40).trim()
        }

        val prettyMerchant = cleanedMerchant
            .replace(Regex("@[a-zA-Z0-9._-]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(60)
            .ifBlank { raw.take(40) }
        return prettyMerchant to utrMatch
    }

    private fun detectDuplicate(
        isoDate: String,
        signedPaise: Long,
        utr: String?,
        normalizedNarr: String,
        dedupHash: String,
        exactHashes: Set<String>,
        seenBatchHashes: Set<String>,
        existingSignatures: List<Triple<String, Long, Pair<String, String>>>
    ): DuplicateFlag {
        if (dedupHash in exactHashes || dedupHash in seenBatchHashes) {
            return DuplicateFlag.EXACT_MATCH
        }
        for ((txDate, txAmt, refAndNarr) in existingSignatures) {
            if (txAmt != signedPaise) continue
            val dayDiff = DateHelper.daysBetweenIso(isoDate, txDate)?.let { abs(it) } ?: continue
            if (dayDiff > 1L) continue
            val (txUtr, txNorm) = refAndNarr
            if (!utr.isNullOrBlank() && utr.equals(txUtr, ignoreCase = true)) {
                return DuplicateFlag.POSSIBLE_MATCH
            }
            if (tokenSimilarity(normalizedNarr, txNorm) >= 0.80) {
                return DuplicateFlag.POSSIBLE_MATCH
            }
        }
        return DuplicateFlag.NONE
    }

    private fun tokenSimilarity(a: String, b: String): Double {
        val ta = a.split(" ").filter { it.length > 2 }.toSet()
        val tb = b.split(" ").filter { it.length > 2 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        val intersection = ta.intersect(tb).size.toDouble()
        val union = max(ta.union(tb).size, 1).toDouble()
        return intersection / union
    }

    private data class CatMatch(
        val categoryId: String,
        val categoryName: String,
        val tier: CategorizationTier,
        val confidence: Double
    )

    private fun categorizeTier1And2(
        rawNarration: String,
        merchantName: String,
        signedPaise: Long,
        rules: List<CategorizationRule>,
        categories: List<Category>
    ): CatMatch {
        // Tier 1: User-defined rules sorted by priority ascending
        val sortedRules = rules.sortedBy { it.priority }
        val combined = "$merchantName $rawNarration"
        for (rule in sortedRules) {
            val matched = when (rule.parsedMatchType) {
                RuleMatchType.EXACT ->
                    merchantName.equals(rule.pattern, ignoreCase = true) ||
                        rawNarration.equals(rule.pattern, ignoreCase = true)
                RuleMatchType.CONTAINS ->
                    combined.contains(rule.pattern, ignoreCase = true)
                RuleMatchType.REGEX -> try {
                    Regex(rule.pattern, RegexOption.IGNORE_CASE).containsMatchIn(combined)
                } catch (_: Exception) {
                    false
                }
            }
            if (matched) {
                return CatMatch(rule.categoryId, rule.categoryName, CategorizationTier.TIER_1_RULE, 1.0)
            }
        }

        // Tier 2: Deterministic Indian Regex Catalog
        val catalog = listOf(
            Regex("\\b(salary|payroll|neft.*tech|sal\\s*cr|stipend)\\b", RegexOption.IGNORE_CASE) to "Salary",
            Regex("\\b(dividend|div\\s*cr|int\\.?\\s*pd|interest\\s*paid|sbint)\\b", RegexOption.IGNORE_CASE) to "Dividends",
            Regex("\\b(cams|kfintech|zerodha|groww|kuvera|coin|bse\\s*starmf|mutual\\s*fund|sip|ppf|indian\\s*clearing|iccl)\\b", RegexOption.IGNORE_CASE) to "Investments",
            Regex("\\b(swiggy|zomato|eatsure|dominos|starbucks|cafe|restaurant|dining|barbeque)\\b", RegexOption.IGNORE_CASE) to "Dining",
            Regex("\\b(blinkit|zepto|instamart|bigbasket|dmart|reliance\\s*fresh|supermarket|grocery|jiomart)\\b", RegexOption.IGNORE_CASE) to "Groceries",
            Regex("\\b(bescom|tatapower|adani\\s*elec|mseb|airtel|jio|vi\\s*postpaid|act\\s*fibernet|broadband|electricity|gas|indane|bharatgas|piped)\\b", RegexOption.IGNORE_CASE) to "Utilities",
            Regex("\\b(rent|cred\\s*rent|nobroker|landlord|house\\s*rent|maintenance)\\b", RegexOption.IGNORE_CASE) to "Rent",
            Regex("\\b(cred\\s*club|credit\\s*card|hdfc\\s*cc|icici\\s*cc|axis\\s*cc|sbi\\s*card|billdesk.*card)\\b", RegexOption.IGNORE_CASE) to "Credit Card",
            Regex("\\b(atm|cash\\s*wdl|nfs\\s*wdl)\\b", RegexOption.IGNORE_CASE) to "Cash Withdrawal",
            Regex("\\b(uber|ola|rapido|metro|irctc|makemytrip|indigo|fastag|hpcl|bpcl|iocl|shell|petrol|fuel)\\b", RegexOption.IGNORE_CASE) to "Transport",
            Regex("\\b(amazon|flipkart|myntra|ajio|nykaa|croma|apple|decathlon)\\b", RegexOption.IGNORE_CASE) to "Shopping",
            Regex("\\b(apollo|1mg|pharmeasy|practo|hospital|clinic|medical|pharmacy)\\b", RegexOption.IGNORE_CASE) to "Healthcare",
            Regex("\\b(lic|hdfc\\s*life|icici\\s*pru|policybazaar|star\\s*health|insurance)\\b", RegexOption.IGNORE_CASE) to "Insurance"
        )

        for ((regex, targetName) in catalog) {
            if (regex.containsMatchIn(combined)) {
                val found = categories.firstOrNull { it.name.equals(targetName, ignoreCase = true) }
                    ?: categories.firstOrNull { it.name.contains(targetName, ignoreCase = true) }
                if (found != null) {
                    return CatMatch(found.id, found.name, CategorizationTier.TIER_2_REGEX, 0.90)
                }
            }
        }

        // Fallback unmatched -> flagged NEEDS_REVIEW (< 0.70)
        val defaultCat = if (signedPaise > 0) {
            categories.firstOrNull { it.name.equals("Other Income", ignoreCase = true) }
                ?: categories.firstOrNull { it.kind == "INCOME" }
        } else {
            categories.firstOrNull { it.name.equals("Miscellaneous", ignoreCase = true) }
                ?: categories.firstOrNull { it.kind == "EXPENSE" }
        } ?: categories.firstOrNull()

        return CatMatch(
            categoryId = defaultCat?.id ?: "uncategorized",
            categoryName = defaultCat?.name ?: "Uncategorized",
            tier = CategorizationTier.UNCLASSIFIED,
            confidence = 0.35
        )
    }

    /**
     * Re-applies on-device Tier-1 custom rules and Tier-2 Indian regex patterns
     * to existing staged rows without requiring any network or cloud AI call.
     */
    fun recategorizeRows(
        rows: List<StagingRow>,
        categories: List<Category>,
        rules: List<CategorizationRule>
    ): List<StagingRow> = rows.map { row ->
        val match = categorizeTier1And2(
            rawNarration = row.rawNarration,
            merchantName = row.merchantName,
            signedPaise = row.amountPaise,
            rules = rules,
            categories = categories
        )
        row.copy(
            categoryId = match.categoryId,
            categoryName = match.categoryName,
            tier = match.tier,
            confidence = match.confidence,
            needsReview = match.confidence < 0.70
        )
    }

    /**
     * Built-in sample HDFC-style CSV statement for instant preview when the user explicitly clicks "Try Sample".
     */
    fun sampleHdfcCsvBytes(): ByteArray {
        val sample = """
            Date,Narration,Chq/Ref No,Withdrawal Amt,Deposit Amt,Closing Balance
            01/12/2026,NEFT CR-ACME TECH INDIA PVT LTD-SALARY DEC,NEFT26120188421,,185000.00,432500.00
            03/12/2026,ACH DR-INDIAN CLEARING CORP-ZERODHA SIP,ICCL90823112,25000.00,,407500.00
            05/12/2026,UPI-SWIGGY-swiggy@icici-434011223344,434011223344,1245.50,,406254.50
            06/12/2026,UPI-BLINKIT COMMERCE-blinkit@hdfcbank-434088776655,434088776655,2180.00,,404074.50
            08/12/2026,UPI-BESCOM ELECTRICITY-bescom@ybl-434122339988,434122339988,3420.00,,400654.50
            10/12/2026,UPI-CRED CLUB CC PAYMENT-cred@axisb-434299881122,434299881122,28400.00,,372254.50
            12/12/2026,UPI-BLUE TOKAI ROASTERS-bluetokai@okicici-434355667788,434355667788,680.00,,371574.50
            14/12/2026,POS-SRI LAKSHMI TRADERS BENGALURU,POS77612399,1850.00,,369724.50
            16/12/2026,UPI-SHARMA BOOK DEPOT-sharmabooks@ybl-434611229900,434611229900,940.00,,368784.50
            19/12/2026,IMPS-INFOSYS DIVIDEND PAYOUT,IMPS26121944332,,4500.00,373284.50
        """.trimIndent()
        return sample.toByteArray(Charsets.UTF_8)
    }
}
