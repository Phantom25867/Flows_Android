package com.gokhan.goflows.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.R
import com.gokhan.goflows.i18n.txt

/** Hedefe kalan tutara ve harcanabilir tutara göre önerilen birikim tutarı (Bütçe ve Birikim ekranları ortak). */
internal fun savingsSuggestedBoost(safeToSpend: Double, current: Double, target: Double): Double =
    if (safeToSpend > 0.0) {
        minOf(if (safeToSpend >= 1000.0) 500.0 else 250.0, safeToSpend, (target - current).coerceAtLeast(0.0))
    } else 0.0

/**
 * Birikim ekranı (Genel Bakış'taki Birikim kartına dokunulunca açılır): yalnızca birikim hedefi,
 * birikim ekleme ve birikim geçmişi. Her ekleme "ana bütçeden düşülsün mü?" diye sorar.
 */
@Composable
internal fun SavingsScreen(
    current: Double,
    target: Double,
    contributions: List<SavingsContribution>,
    safeToSpend: Double,
    onBack: () -> Unit,
    onUpdateGoal: (target: Double, current: Double) -> Unit,
    onAddToSavings: (amount: Double, fromBudget: Boolean) -> Unit
) {
    // Sistem geri tuşu da ekranı kapatır; ana ekranın geri işleyicisi bu ekran açıkken kapalıdır ve
    // eskiden geri tuşu uygulamadan çıkıyordu.
    BackHandler(onBack = onBack)
    val suggestedBoost = savingsSuggestedBoost(safeToSpend, current, target)
    var showTargetDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    // Önce tutar sorulur, sonra "bütçeden düşülsün mü" sorusu gelir.
    var pendingAmount by remember { mutableStateOf<Double?>(null) }
    val history = remember(contributions.toList()) { contributions.sortedByDescending { it.timestampMillis } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GoFlowsColors.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = GoFlowsColors.textPrimary)
            }
            Text(
                text = txt(R.string.birikim),
                color = GoFlowsColors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "savings_goal") {
                SavingsGoalBudgetCard(
                    current = current,
                    target = target,
                    suggestedBoost = suggestedBoost,
                    onBoostClick = { pendingAmount = it },
                    onEditTarget = { showTargetDialog = true }
                )
            }

            item(key = "savings_add") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { showAddDialog = true },
                        enabled = target > 0.0,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = GoFlowsColors.accent.copy(alpha = 0.2f),
                            contentColor = GoFlowsColors.accent
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(txt(R.string.birikim_ekle_btn), fontWeight = FontWeight.Bold)
                    }
                    if (target <= 0.0) {
                        Text(txt(R.string.birikim_once_hedef), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                    }
                }
            }

            item(key = "savings_history_header") {
                Text(
                    text = txt(R.string.birikim_gecmisi),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (history.isEmpty()) {
                item(key = "savings_history_empty") {
                    Text(txt(R.string.birikim_gecmisi_bos), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                }
            } else {
                items(items = history, key = { it.id }) { contribution ->
                    SavingsHistoryRow(contribution)
                }
            }
        }
    }

    if (showTargetDialog) {
        SavingsTargetDialog(
            current = current,
            target = target,
            onSave = { newTarget, newCurrent ->
                onUpdateGoal(newTarget, newCurrent)
                showTargetDialog = false
            },
            onDismiss = { showTargetDialog = false }
        )
    }

    if (showAddDialog) {
        SavingsAmountDialog(
            onConfirm = { amount ->
                showAddDialog = false
                pendingAmount = amount
            },
            onDismiss = { showAddDialog = false }
        )
    }

    pendingAmount?.let { amount ->
        SavingsSourceDialog(
            amount = amount,
            onChoose = { fromBudget ->
                pendingAmount = null
                onAddToSavings(amount, fromBudget)
            },
            onDismiss = { pendingAmount = null }
        )
    }
}

@Composable
private fun SavingsHistoryRow(contribution: SavingsContribution) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GoFlowsColors.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = formatCurrency(contribution.amount),
                color = GoFlowsColors.green,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = formatLocalized("yMMMdjmm", contribution.timestampMillis),
                color = GoFlowsColors.textSecondary,
                fontSize = 11.sp
            )
        }
        Text(
            text = if (contribution.fromBudget) txt(R.string.birikim_etiket_butce) else txt(R.string.birikim_etiket_disari),
            color = GoFlowsColors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Ana bütçeden düşülsün mü sorusu. Seçim, birikimin bütçeye etkisini belirler. */
@Composable
internal fun SavingsSourceDialog(
    amount: Double,
    onChoose: (fromBudget: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = {
            Text(txt(R.string.birikim_kaynak_sor), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Text(formatCurrency(amount), color = GoFlowsColors.textSecondary, fontSize = 14.sp)
        },
        confirmButton = {
            TextButton(onClick = { onChoose(true) }) {
                Text(txt(R.string.birikim_kaynak_butce), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = { onChoose(false) }) {
                Text(txt(R.string.birikim_kaynak_disari), color = GoFlowsColors.textSecondary)
            }
        }
    )
}

/** Eklenecek tutarı soran diyalog; tutar hedefin kalanına kadar, [onConfirm] geçerli tutarla çağrılır. */
@Composable
private fun SavingsAmountDialog(
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    val parsed = parseMoneyInput(text)?.let { roundToCurrency(it, CurrencyPreference.main) }
    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = { Text(txt(R.string.birikim_ekle_btn), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 16) text = it },
                singleLine = true,
                label = { Text(txt(R.string.birikim_ekle_tutar, CurrencyPreference.symbol)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = GoFlowsColors.textPrimary,
                    unfocusedTextColor = GoFlowsColors.textPrimary,
                    focusedBorderColor = GoFlowsColors.accent,
                    unfocusedBorderColor = GoFlowsColors.divider,
                    focusedLabelColor = GoFlowsColors.accent,
                    unfocusedLabelColor = GoFlowsColors.textSecondary
                )
            )
        },
        confirmButton = {
            TextButton(enabled = parsed != null, onClick = { parsed?.let(onConfirm) }) {
                Text(txt(R.string.ekle), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary) }
        }
    )
}

/** Birikim hedefi ve mevcut birikim düzenleyicisi (Bütçe ve Birikim ekranları ortak kullanır). */
@Composable
internal fun SavingsTargetDialog(
    current: Double,
    target: Double,
    onSave: (target: Double, current: Double) -> Unit,
    onDismiss: () -> Unit
) {
    var currentDraft by remember(current) { mutableStateOf(formatAmountForInput(current)) }
    var targetDraft by remember(target) { mutableStateOf(formatAmountForInput(target)) }
    val parsedTarget = parseMoneyInput(targetDraft, allowZero = true)
    val parsedCurrent = parseMoneyInput(currentDraft, allowZero = true)
    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = { Text(txt(R.string.birikim_bilgileri), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = currentDraft,
                    onValueChange = { currentDraft = it.take(16) },
                    singleLine = true,
                    label = { Text(txt(R.string.mevcut_birikim, CurrencyPreference.symbol)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = GoFlowsColors.textPrimary,
                        unfocusedTextColor = GoFlowsColors.textPrimary,
                        focusedBorderColor = GoFlowsColors.accent,
                        unfocusedBorderColor = GoFlowsColors.divider,
                        focusedLabelColor = GoFlowsColors.accent,
                        unfocusedLabelColor = GoFlowsColors.textSecondary
                    )
                )
                OutlinedTextField(
                    value = targetDraft,
                    onValueChange = { targetDraft = it.take(16) },
                    singleLine = true,
                    label = { Text(txt(R.string.hedef_tutar, CurrencyPreference.symbol)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = GoFlowsColors.textPrimary,
                        unfocusedTextColor = GoFlowsColors.textPrimary,
                        focusedBorderColor = GoFlowsColors.accent,
                        unfocusedBorderColor = GoFlowsColors.divider,
                        focusedLabelColor = GoFlowsColors.accent,
                        unfocusedLabelColor = GoFlowsColors.textSecondary
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsedTarget != null && parsedCurrent != null,
                onClick = { if (parsedTarget != null && parsedCurrent != null) onSave(parsedTarget, parsedCurrent) }
            ) { Text(txt(R.string.kaydet), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary) }
        }
    )
}
