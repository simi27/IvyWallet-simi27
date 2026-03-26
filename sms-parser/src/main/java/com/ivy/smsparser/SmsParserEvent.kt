package com.ivy.smsparser

import java.util.UUID

sealed interface SmsParserEvent {
    /** Called once when the screen opens to trigger SMS reading. */
    object LoadSms : SmsParserEvent

    /** User toggled the selection checkbox for a parsed transaction item. */
    data class ToggleSelection(val id: UUID) : SmsParserEvent

    /** User tapped "Import Selected" to persist all selected transactions. */
    object ImportSelected : SmsParserEvent

    /** User dismissed (removed) a single parsed transaction from the list. */
    data class Dismiss(val id: UUID) : SmsParserEvent

    /** Back / close the screen. */
    object Close : SmsParserEvent
}
