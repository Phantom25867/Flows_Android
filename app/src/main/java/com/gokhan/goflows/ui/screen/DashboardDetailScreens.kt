package com.gokhan.goflows.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.R
import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.i18n.txt

/**
 * Genel Bakış kartından açılan tek amaçlı ekranların ortak çerçevesi:
 * yalnızca o kartın içeriğini gösterir, geri tuşu ile Genel Bakış'a döner.
 */
@Composable
internal fun DashboardDetailFrame(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    // Sistem geri tuşu da ekranı kapatır; ana ekranın geri işleyicisi bu ekran açıkken kapalıdır ve
    // eskiden geri tuşu uygulamadan çıkıyordu.
    BackHandler(onBack = onBack)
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
                text = title,
                color = GoFlowsColors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Box(modifier = Modifier.fillMaxSize()) { content() }
    }
}

/**
 * "Kredi Kartı Harcaması" kartının ekranı: bu dönemde kredi kartıyla yapılan giderler ve toplamı.
 * Gelir, gider özeti veya başka kategori içeriği göstermez.
 */
@Composable
internal fun CreditCardSpendingScreen(
    transactions: List<TransactionItem>,
    onBack: () -> Unit
) {
    val period = yearMonthOf(System.currentTimeMillis())
    val cardExpenses = remember(transactions.toList()) {
        transactions
            .filter {
                it.type == TransactionType.EXPENSE &&
                    it.paymentMethod == PaymentMethod.CREDIT_CARD &&
                    yearMonthOf(it.timestampMillis) == period
            }
            .sortedByDescending { it.timestampMillis }
    }
    val total = cardExpenses.sumOf { it.amount }

    DashboardDetailFrame(title = txt(R.string.kartlarim), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "card_total") {
                Column {
                    Text(
                        text = formatCurrency(total),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = txt(R.string.bu_ay_kredi_kartiyla_2),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
            if (cardExpenses.isEmpty()) {
                item(key = "card_empty") {
                    Text(txt(R.string.kart_harcama_yok), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                }
            } else {
                items(items = cardExpenses, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(GoFlowsColors.surface)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title.ifBlank { item.category.label },
                                color = GoFlowsColors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${item.category.label} · ${formatLocalized("yMMMd", item.timestampMillis)}",
                                color = GoFlowsColors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = formatCurrency(item.amount),
                            color = GoFlowsColors.red,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
