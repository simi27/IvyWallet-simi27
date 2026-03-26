package com.ivy.smsparser

import com.ivy.common.time.provider.TimeProvider
import com.ivy.core.domain.SimpleFlowViewModel
import com.ivy.core.domain.action.account.AccountsAct
import com.ivy.core.domain.action.settings.basecurrency.BaseCurrencyFlow
import com.ivy.core.domain.action.transaction.WriteTrnsAct
import com.ivy.data.Sync
import com.ivy.data.SyncState
import com.ivy.data.Value
import com.ivy.data.transaction.Transaction
import com.ivy.data.transaction.TrnMetadata
import com.ivy.data.transaction.TrnState
import com.ivy.data.transaction.TrnTime
import com.ivy.navigation.Navigator
import com.ivy.smsparser.data.ParsedSmsTransaction
import com.ivy.smsparser.parser.SmsTransactionParser
import com.ivy.smsparser.reader.SmsReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class SmsParserViewModel @Inject constructor(
    private val smsReader: SmsReader,
    private val smsTransactionParser: SmsTransactionParser,
    private val writeTrnsAct: WriteTrnsAct,
    private val accountsAct: AccountsAct,
    private val baseCurrencyFlow: BaseCurrencyFlow,
    private val timeProvider: TimeProvider,
    private val navigator: Navigator,
) : SimpleFlowViewModel<SmsParserState, SmsParserEvent>() {

    override val initialUi = SmsParserState()

    private val loading = MutableStateFlow(false)
    private val transactions = MutableStateFlow<List<ParsedSmsTransaction>>(emptyList())
    private val importing = MutableStateFlow(false)
    private val importedCount = MutableStateFlow(0)
    private val error = MutableStateFlow<String?>(null)

    override val uiFlow: Flow<SmsParserState> = combine(
        loading, transactions, importing, importedCount, error
    ) { loading, trns, importing, imported, err ->
        SmsParserState(
            loading = loading,
            transactions = trns,
            importing = importing,
            importedCount = imported,
            error = err,
        )
    }

    override suspend fun handleEvent(event: SmsParserEvent) = when (event) {
        is SmsParserEvent.LoadSms -> handleLoad()
        is SmsParserEvent.ToggleSelection -> handleToggle(event.id)
        is SmsParserEvent.Dismiss -> handleDismiss(event.id)
        is SmsParserEvent.ImportSelected -> handleImport()
        is SmsParserEvent.Close -> navigator.back()
    }

    private suspend fun handleLoad() {
        loading.value = true
        error.value = null
        importedCount.value = 0

        val parsed = withContext(Dispatchers.IO) {
            try {
                smsReader.read().mapNotNull { sms ->
                    smsTransactionParser.parse(sms.body, sms.receivedAt)
                }
            } catch (e: SecurityException) {
                null // Permission not granted
            } catch (e: Exception) {
                null
            }
        }

        if (parsed == null) {
            error.value = "SMS permission not granted. Please allow SMS access and try again."
        } else if (parsed.isEmpty()) {
            error.value = "No bank transaction messages found in your inbox."
        } else {
            transactions.value = parsed
        }

        loading.value = false
    }

    private fun handleToggle(id: UUID) {
        transactions.value = transactions.value.map { trn ->
            if (trn.id == id) trn.copy(selected = !trn.selected) else trn
        }
    }

    private fun handleDismiss(id: UUID) {
        transactions.value = transactions.value.filter { it.id != id }
    }

    private suspend fun handleImport() {
        importing.value = true
        error.value = null

        val selected = transactions.value.filter { it.selected }
        if (selected.isEmpty()) {
            importing.value = false
            return
        }

        val accounts = withContext(Dispatchers.IO) { accountsAct(Unit) }
        val defaultAccount = accounts.firstOrNull()
        if (defaultAccount == null) {
            error.value = "No account found. Please create an account first."
            importing.value = false
            return
        }

        val baseCurrency = baseCurrencyFlow().first()

        val operations = selected.map { parsed ->
            val currency = parsed.currency.ifBlank { baseCurrency }
            WriteTrnsAct.Input.CreateNew(
                trn = Transaction(
                    id = parsed.id,
                    account = defaultAccount,
                    type = parsed.type,
                    value = Value(amount = parsed.amount, currency = currency),
                    category = null,
                    time = TrnTime.Actual(parsed.time),
                    title = parsed.title,
                    description = parsed.description,
                    state = TrnState.Default,
                    purpose = null,
                    tags = emptyList(),
                    attachments = emptyList(),
                    metadata = TrnMetadata(
                        recurringRuleId = null,
                        loanId = null,
                        loanRecordId = null,
                    ),
                    sync = Sync(
                        state = SyncState.Syncing,
                        lastUpdated = timeProvider.timeNow(),
                    ),
                )
            )
        }

        writeTrnsAct(
            WriteTrnsAct.Input.ManyInefficient(operations = operations)
        )

        importedCount.value = selected.size
        // Remove imported transactions from the list
        val importedIds = selected.map { it.id }.toSet()
        transactions.value = transactions.value.filter { it.id !in importedIds }
        importing.value = false
    }
}
