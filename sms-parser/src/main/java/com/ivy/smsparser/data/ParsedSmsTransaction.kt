package com.ivy.smsparser.data

import com.ivy.data.transaction.TransactionType
import java.time.LocalDateTime
import java.util.UUID

/**
 * A transaction extracted from a bank SMS message.
 *
 * @param id Unique identifier for deduplication and list keying.
 * @param type Whether this is an [TransactionType.Expense] (debit) or [TransactionType.Income] (credit).
 * @param amount The parsed monetary amount.
 * @param currency The currency code found in the SMS (e.g. "USD", "INR").
 * @param title A short merchant/sender description derived from the SMS body.
 * @param description The full original SMS body, stored as the transaction note.
 * @param time The date/time of the SMS; used as the transaction timestamp.
 * @param selected Whether the user has checked this item for import.
 */
data class ParsedSmsTransaction(
    val id: UUID = UUID.randomUUID(),
    val type: TransactionType,
    val amount: Double,
    val currency: String,
    val title: String,
    val description: String,
    val time: LocalDateTime,
    val selected: Boolean = true,
)
