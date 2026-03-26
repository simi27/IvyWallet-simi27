package com.ivy.smsparser.parser

import com.ivy.data.transaction.TransactionType
import com.ivy.smsparser.data.ParsedSmsTransaction
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * Parses raw bank SMS messages into [ParsedSmsTransaction] objects using regex patterns.
 *
 * Supports common bank SMS formats from multiple regions:
 * - Debit/expense keywords: debited, charged, payment, spent, withdrawn, deducted, purchase
 * - Credit/income keywords: credited, received, refund, deposited, added
 * - Amount formats: 1234, 1,234.56, 1234.56 (with optional currency symbol/code prefix or suffix)
 * - Currency: INR, USD, EUR, GBP, AED, SGD, AUD, CAD, ₹, $, €, £ etc.
 */
class SmsTransactionParser @Inject constructor() {

    companion object {
        // Debit-indicating keywords (expense)
        private val DEBIT_KEYWORDS = listOf(
            "debited", "deducted", "charged", "spent", "withdrawn",
            "withdrawal", "purchase", "payment of", "paid", "debit"
        )

        // Credit-indicating keywords (income)
        private val CREDIT_KEYWORDS = listOf(
            "credited", "received", "credit", "refund", "deposited",
            "deposit", "added", "cashback", "reversal"
        )

        // Supported currency codes and symbols
        private val CURRENCIES = listOf(
            "INR", "USD", "EUR", "GBP", "AED", "SGD", "AUD", "CAD",
            "JPY", "CNY", "CHF", "NZD", "HKD", "MXN", "BRL", "ZAR",
            "₹", "\\$", "€", "£", "¥"
        )

        // Amount: optional currency prefix, then digits with optional commas and decimals
        private val CURRENCY_GROUP = CURRENCIES.joinToString("|") { it }
        private val AMOUNT_REGEX = Regex(
            """(?:($CURRENCY_GROUP)[\s.]*)?([\d,]+(?:\.\d{1,2})?)(?:\s*($CURRENCY_GROUP))?""",
            RegexOption.IGNORE_CASE
        )

        // Patterns to strip from SMS to derive a merchant title
        private val NOISE_PATTERNS = listOf(
            Regex("""(your\s+)?(a/c|account|acct|card)\s*(\*+\d+|\d+\*+|[xX]+\d+|\d+[xX]+)""", RegexOption.IGNORE_CASE),
            Regex("""(on\s+\d{1,2}[-/]\d{1,2}[-/]\d{2,4})""", RegexOption.IGNORE_CASE),
            Regex("""(at\s+\d{2}:\d{2})""", RegexOption.IGNORE_CASE),
            Regex("""(balance|bal|avl|available)\s*:?\s*[\d,]+(\.\d{1,2})?""", RegexOption.IGNORE_CASE),
            Regex("""upi\s*ref\.?\s*no\.?\s*\d+""", RegexOption.IGNORE_CASE),
            Regex("""(txn|transaction|ref)\.?\s*(id|no|#)\.?\s*[\w]+""", RegexOption.IGNORE_CASE),
        )
    }

    /**
     * Attempts to parse a single SMS body into a [ParsedSmsTransaction].
     * Returns null if the message does not appear to be a financial transaction.
     *
     * @param body The raw SMS text.
     * @param receivedAt The time the SMS was received; used as the transaction timestamp.
     */
    fun parse(body: String, receivedAt: LocalDateTime): ParsedSmsTransaction? {
        val lower = body.lowercase()

        val type = when {
            DEBIT_KEYWORDS.any { lower.contains(it) } -> TransactionType.Expense
            CREDIT_KEYWORDS.any { lower.contains(it) } -> TransactionType.Income
            else -> return null // Not a financial SMS
        }

        val amountMatch = AMOUNT_REGEX.find(body) ?: return null
        val amountStr = amountMatch.groupValues[2].replace(",", "")
        val amount = amountStr.toDoubleOrNull() ?: return null
        if (amount <= 0.0) return null

        val currency = (amountMatch.groupValues[1].takeIf { it.isNotBlank() }
            ?: amountMatch.groupValues[3].takeIf { it.isNotBlank() }
            ?: "").uppercase().trim().let { code ->
            // Normalise symbols to ISO codes
            when (code) {
                "₹" -> "INR"
                "$" -> "USD"
                "€" -> "EUR"
                "£" -> "GBP"
                "¥" -> "JPY"
                else -> code.ifBlank { "USD" }
            }
        }

        val title = extractTitle(body, amountMatch.value)

        return ParsedSmsTransaction(
            type = type,
            amount = amount,
            currency = currency,
            title = title,
            description = body.trim(),
            time = receivedAt,
        )
    }

    private fun extractTitle(body: String, amountText: String): String {
        var cleaned = body
            .replace(amountText, " ")
            .replace(Regex("""[*|/\\]"""), " ")

        // Strip common noise
        NOISE_PATTERNS.forEach { cleaned = it.replace(cleaned, " ") }

        // Try to extract merchant name after "at" or "to"
        val merchantMatch = Regex(
            """(?:at|to|from|with|merchant[:\s])\s+([A-Za-z0-9 &'._-]{3,40})""",
            RegexOption.IGNORE_CASE
        ).find(cleaned)

        if (merchantMatch != null) {
            val merchant = merchantMatch.groupValues[1].trim()
            if (merchant.isNotBlank()) return merchant.capitalizeWords()
        }

        // Fall back: take the first meaningful word sequence (skip short words like "is", "a")
        val words = cleaned.split(Regex("""\s+"""))
            .map { it.trim().replace(Regex("""[^A-Za-z0-9&'._-]"""), "") }
            .filter { it.length > 2 && !it.all { c -> c.isDigit() } }

        return if (words.isNotEmpty()) {
            words.take(4).joinToString(" ").capitalizeWords()
        } else {
            "Bank Transaction"
        }
    }

    private fun String.capitalizeWords(): String =
        split(" ").joinToString(" ") { word ->
            word.lowercase().replaceFirstChar { it.uppercaseChar() }
        }
}
