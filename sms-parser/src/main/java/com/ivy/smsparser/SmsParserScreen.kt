package com.ivy.smsparser

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.ivy.data.transaction.TransactionType
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.color.Green
import com.ivy.design.l0_system.color.Red
import com.ivy.design.l1_buildingBlocks.*
import com.ivy.design.l3_ivyComponents.BackButton
import com.ivy.design.l3_ivyComponents.Feeling
import com.ivy.design.l3_ivyComponents.Visibility
import com.ivy.design.l3_ivyComponents.button.ButtonSize
import com.ivy.design.l3_ivyComponents.button.IvyButton
import com.ivy.smsparser.data.ParsedSmsTransaction
import java.time.format.DateTimeFormatter

@Composable
fun SmsParserScreen() {
    val viewModel: SmsParserViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsState()

    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onEvent(SmsParserEvent.LoadSms)
        } else {
            viewModel.onEvent(SmsParserEvent.LoadSms) // will surface permission error
        }
    }

    LaunchedEffect(Unit) {
        when (PackageManager.PERMISSION_GRANTED) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) -> {
                viewModel.onEvent(SmsParserEvent.LoadSms)
            }
            else -> permissionLauncher.launch(Manifest.permission.READ_SMS)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        UI(state = state, onEvent = viewModel::onEvent)
    }
}

@Composable
private fun BoxScope.UI(
    state: SmsParserState,
    onEvent: (SmsParserEvent) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item(key = "header") {
            Header(state = state, onEvent = onEvent)
        }

        when {
            state.loading -> item(key = "loading") {
                SpacerVer(height = 48.dp)
                B1(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    text = "Reading SMS messages…",
                    color = UI.colors.neutral,
                )
            }

            state.error != null -> item(key = "error") {
                SpacerVer(height = 16.dp)
                B1(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    text = state.error,
                    color = UI.colors.red,
                )
            }

            state.transactions.isEmpty() && state.importedCount > 0 -> item(key = "done") {
                SpacerVer(height = 48.dp)
                B1(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    text = "Done! ${state.importedCount} transaction(s) imported.",
                    color = Green,
                )
            }

            state.transactions.isEmpty() -> item(key = "empty") {
                SpacerVer(height = 48.dp)
                B1(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    text = "No transactions found.",
                    color = UI.colors.neutral,
                )
            }
        }

        items(items = state.transactions, key = { it.id }) { trn ->
            SmsTransactionItem(trn = trn, onEvent = onEvent)
        }
    }

    if (state.transactions.isNotEmpty()) {
        ImportButton(state = state, onEvent = onEvent)
    }
}

@Composable
private fun Header(
    state: SmsParserState,
    onEvent: (SmsParserEvent) -> Unit,
) {
    BackButton(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        onClick = { onEvent(SmsParserEvent.Close) }
    )

    H1(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        text = "Import from SMS",
    )

    if (state.transactions.isNotEmpty()) {
        val selectedCount = state.transactions.count { it.selected }
        B2(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            text = "$selectedCount of ${state.transactions.size} selected",
            color = UI.colors.neutral,
        )
    }

    SpacerVer(height = 8.dp)
}

@Composable
private fun SmsTransactionItem(
    trn: ParsedSmsTransaction,
    onEvent: (SmsParserEvent) -> Unit,
) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd MMM, HH:mm") }
    val amountColor = if (trn.type == TransactionType.Expense) Red else Green
    val amountPrefix = if (trn.type == TransactionType.Expense) "-" else "+"
    val borderColor = if (trn.selected) UI.colors.primary else UI.colors.medium

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(12.dp))
            .background(UI.colors.pure)
            .clickable { onEvent(SmsParserEvent.ToggleSelection(trn.id)) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Selection indicator
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (trn.selected) UI.colors.primary else UI.colors.medium),
        )

        SpacerHor(width = 12.dp)

        Column(modifier = Modifier.weight(1f)) {
            B1(
                text = trn.title,
                fontWeight = FontWeight.SemiBold,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )
            Caption(
                text = trn.time.format(dateFormatter),
                color = UI.colors.neutral,
            )
        }

        SpacerHor(width = 8.dp)

        B1(
            text = "$amountPrefix${trn.currency} ${"%.2f".format(trn.amount)}",
            color = amountColor,
            fontWeight = FontWeight.Bold,
        )

        SpacerHor(width = 8.dp)

        // Dismiss button
        Caption(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onEvent(SmsParserEvent.Dismiss(trn.id)) }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            text = "✕",
            color = UI.colors.neutral,
        )
    }
}

@Composable
private fun BoxScope.ImportButton(
    state: SmsParserState,
    onEvent: (SmsParserEvent) -> Unit,
) {
    val selectedCount = state.transactions.count { it.selected }
    val buttonText = when {
        state.importing -> "Importing…"
        selectedCount == 0 -> "Select transactions"
        else -> "Import $selectedCount transaction(s)"
    }

    IvyButton(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .navigationBarsPadding(),
        size = ButtonSize.Big,
        visibility = Visibility.Focused,
        feeling = if (selectedCount > 0) Feeling.Positive else Feeling.Neutral,
        text = buttonText,
        icon = null,
    ) {
        if (!state.importing && selectedCount > 0) {
            onEvent(SmsParserEvent.ImportSelected)
        }
    }
}
