package com.ivy.smsparser.reader

import android.content.Context
import android.provider.Telephony
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

data class RawSms(
    val sender: String,
    val body: String,
    val receivedAt: LocalDateTime,
)

/**
 * Reads SMS messages from the device inbox via the [Telephony.Sms.Inbox] ContentProvider.
 *
 * Requires [android.Manifest.permission.READ_SMS] to be granted before calling [read].
 */
class SmsReader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        // Maximum number of recent SMS messages to scan
        private const val MAX_SMS = 500
    }

    /**
     * Returns the [MAX_SMS] most-recent SMS messages from the inbox, newest first.
     * Returns an empty list if the permission is not granted or no messages exist.
     */
    fun read(): List<RawSms> {
        val results = mutableListOf<RawSms>()

        val uri = Telephony.Sms.Inbox.CONTENT_URI
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
        )

        context.contentResolver.query(
            uri,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC LIMIT $MAX_SMS"
        )?.use { cursor ->
            val addressIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)

            while (cursor.moveToNext()) {
                val sender = cursor.getString(addressIdx) ?: continue
                val body = cursor.getString(bodyIdx) ?: continue
                val dateMillis = cursor.getLong(dateIdx)
                val receivedAt = LocalDateTime.ofInstant(
                    Instant.ofEpochMilli(dateMillis),
                    ZoneId.systemDefault()
                )
                results += RawSms(sender = sender, body = body, receivedAt = receivedAt)
            }
        }

        return results
    }
}
