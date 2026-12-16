package com.gokhan.goflows.ui.screen

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Edit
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
import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.i18n.txt
import kotlin.math.abs

/** Aylık toplam bütçe kartı için hesap: harcanan, kalan ve kalan günlere düşen pay. */
internal data class MonthlyLimitStatus(
    val spent: Double,
    val limit: Double,
    val remaining: Double,
    val ratio: Float,
    /** Yalnızca içinde bulunulan dönemde: kalan tutarın kalan günlere bölünmüşü. */
    val dailyAllowance: Double?
)

internal fun monthlyLimitStatus(
    periodTransactions: List<TransactionItem>,
    limit: Double,
    remainingDays: Int,
    isCurrentPeriod: Boolean
): MonthlyLimitStatus {
    val spent = periodTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    val remaining = limit - spent
    val ratio = if (limit > 0.0) (spent / limit).toFloat() else 0f
    val daily = if (isCurrentPeriod && limit > 0.0 && remaining > 0.0) remaining / remainingDays.coerceAtLeast(1) else null
    return MonthlyLimitStatus(spent, limit, remaining, ratio, daily)
}

@Composable
internal fun MonthlyLimitCard(
    status: MonthlyLimitStatus,
    onEdit: () -> Unit
) {
    val hasLimit = status.limit > 0.0
    val fill by animateFloatAsState(status.ratio.coerceIn(0f, 1f), tween(320), label = "monthly_limit_fill")
    val statusColor = when {
        !hasLimit -> GoFlowsColors.textSecondary
        status.ratio >= 1f -> GoFlowsColors.red
        status.ratio >= 0.8f -> GoFlowsColors.orange
        else -> GoFlowsColors.green
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(16.dp),
        color = GoFlowsColors.card,
        border = BorderStroke(1.dp, if (hasLimit && status.ratio >= 1f) GoFlowsColors.red.copy(alpha = 0.55f) else GoFlowsColors.divider)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(txt(R.string.aylik_toplam_butce), color = GoFlowsColors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (hasLimit) "${formatCurrency(status.spent)} / ${formatCurrency(status.limit)}"
                        else txt(R.string.aylik_toplam_butce_yok),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp
                    )
                }
                if (hasLimit) {
                    Text(
                        text = if (status.remaining >= 0.0) txt(R.string.kalan, formatCurrency(status.remaining))
                        else txt(R.string.asim, formatCurrency(abs(status.remaining))),
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Icon(Icons.Default.Edit, contentDescription = txt(R.string.duzenle), tint = GoFlowsColors.textSecondary, modifier = Modifier.size(16.dp))
                }
            }
            if (hasLimit) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(GoFlowsColors.surface)
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fill)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                }
                status.dailyAllowance?.let { daily ->
                    Text(txt(R.string.aylik_toplam_butce_gunluk, formatCurrency(daily)), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
internal fun MonthlyLimitDialog(
    currentLimit: Double,
    onSave: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(currentLimit) { mutableStateOf(if (currentLimit > 0.0) formatAmountForInput(currentLimit) else "") }
    val parsed = if (draft.isBlank()) 0.0 else parseMoneyInput(draft, allowZero = true)
    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = { Text(txt(R.string.aylik_toplam_butce), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(txt(R.string.aylik_toplam_butce_aciklama), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(16) },
                    singleLine = true,
                    label = { Text(txt(R.string.toplam_sinir, CurrencyPreference.symbol)) },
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
            TextButton(enabled = parsed != null, onClick = { parsed?.let(onSave) }) {
                Text(txt(R.string.kaydet), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary) }
        }
    )
}
