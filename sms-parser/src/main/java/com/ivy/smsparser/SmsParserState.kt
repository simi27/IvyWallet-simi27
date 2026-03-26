package com.ivy.smsparser

import com.ivy.smsparser.data.ParsedSmsTransaction

data class SmsParserState(
    /** True while SMS are being read and parsed. */
    val loading: Boolean = false,
    /** Parsed transactions awaiting user review. */
    val transactions: List<ParsedSmsTransaction> = emptyList(),
    /** True after the user taps "Import Selected" and saving is in progress. */
    val importing: Boolean = false,
    /** Number of transactions successfully saved in the last import run. */
    val importedCount: Int = 0,
    /** Human-readable error message, or null when there is no error. */
    val error: String? = null,
)
