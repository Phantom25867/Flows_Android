package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.R
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.data.budget.SavingsGoalNote
import com.gokhan.goflows.data.budget.SpendingBar
import com.gokhan.goflows.data.budget.SpendingSuggestion
import com.gokhan.goflows.data.budget.SpendingSuggestions
import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.txtPlural
import kotlinx.coroutines.delay

// -----------------------------------------------------------------------------
// HARCAMA ÖNERİSİ (kayan çubuk grafikler)
// -----------------------------------------------------------------------------

/** Kart kendiliğinden bu aralıkla bir sonraki sayfaya (sağdan sola) kayar. */
private const val SUGGESTION_AUTO_SCROLL_MS = 5_000L
private const val SUGGESTION_PAGES = 3

/** Sonsuz kaydırma için sanal sayfa sayısı; her zaman sağdan sola akar, başa dönerken geri sarmaz. */
private const val SUGGESTION_VIRTUAL_PAGES = SUGGESTION_PAGES * 2_000

private class SuggestionPage(
    val title: String,
    val amount: String,
    val description: String,
    val bars: List<SpendingBar>,
    val reference: Double,
    val label: (SpendingBar) -> String
)

/**
 * Günlük / haftalık / aylık harcama önerisi. Her sayfada son dönemlerin değişken harcamaları çubuk
 * grafik olarak, birikim hedefine göre ayarlanmış öneri kesikli çizgi olarak gösterilir.
 */
@Composable
internal fun SpendingSuggestionPagerCard(
    snapshot: MonthBudgetSnapshot,
    transactions: List<TransactionItem>,
    savingsTarget: Double,
    savingsCurrent: Double
) {
    val suggestion = remember(transactions.toList(), snapshot, savingsTarget, savingsCurrent, BudgetPeriod.startDay) {
        SpendingSuggestions.compute(
            variableExpenses = transactions
                .filter { it.type == TransactionType.EXPENSE && !it.isRecurring }
                .map { it.timestampMillis to it.amount },
            income = snapshot.income,
            safeToSpend = snapshot.safeToSpend,
            variableExpense = snapshot.variableExpense,
            savingsAllocated = snapshot.savingsAllocated,
            remainingDays = snapshot.remainingDays,
            savingsTarget = savingsTarget,
            savingsCurrent = savingsCurrent,
            nowMillis = System.currentTimeMillis(),
            periodStartOf = { millis -> yearMonthOf(millis).let { (y, m) -> periodStartMillis(y, m) } }
        )
    }
    val pages = suggestionPages(snapshot, suggestion)
    val goalNote = goalNoteText(snapshot, suggestion)

    val pagerState = rememberPagerState(initialPage = SUGGESTION_VIRTUAL_PAGES / 2) { SUGGESTION_VIRTUAL_PAGES }
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val reducedMotion = rememberReducedMotion()
    // Akan yazı gibi: kullanıcı kaydırmıyorken kart birkaç saniyede bir sola kayar.
    LaunchedEffect(isDragged, reducedMotion) {
        if (isDragged || reducedMotion) return@LaunchedEffect
        while (true) {
            delay(SUGGESTION_AUTO_SCROLL_MS)
            pagerState.animateScrollToPage(
                page = pagerState.currentPage + 1,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card)
    ) {
        Column(Modifier.padding(14.dp)) {
            HorizontalPager(state = pagerState) { virtualPage ->
                val page = pages[virtualPage % SUGGESTION_PAGES]
                Column(Modifier.fillMaxWidth()) {
                    // Sayfaların yüksekliği eşit kalmalı: pager yüksekliği görünen sayfaya göre ölçülür,
                    // aylık açıklama iki satıra sarınca kart büyüyüp alttaki kartları itiyordu.
                    // Bu yüzden başlık/tutar tek satır, açıklama her sayfada tam iki satırlık yer kaplar.
                    Text(
                        page.title,
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        page.amount,
                        color = GoFlowsColors.textPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        page.description,
                        color = GoFlowsColors.textPrimary.copy(alpha = 0.82f),
                        fontSize = 12.sp,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(12.dp))
                    SpendingBarChart(page.bars, page.reference, page.label)
                }
            }
            if (goalNote != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    goalNote.first,
                    color = if (goalNote.second) GoFlowsColors.accent else GoFlowsColors.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                repeat(SUGGESTION_PAGES) { index ->
                    val active = pagerState.currentPage % SUGGESTION_PAGES == index
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (active) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (active) GoFlowsColors.accent else GoFlowsColors.textSecondary.copy(alpha = 0.45f))
                    )
                }
            }
        }
    }
}

private fun suggestionPages(snapshot: MonthBudgetSnapshot, s: SpendingSuggestion): List<SuggestionPage> {
    val dayLabel: (SpendingBar) -> String = { if (it.isCurrent) txt(R.string.bugun) else formatLocalized("EEE", it.startMillis) }
    val weekLabel: (SpendingBar) -> String = { formatLocalized("dMMM", it.startMillis) }
    val monthLabel: (SpendingBar) -> String = { formatLocalized("LLL", it.startMillis) }
    val weekDays = minOf(7, snapshot.remainingDays)

    val (daily, weekly, monthly) = when {
        snapshot.income <= 0.0 -> Triple(
            "—" to txt(R.string.oneri_icin_bu_aya),
            "—" to txt(R.string.oneri_icin_bu_aya),
            "—" to txt(R.string.oneri_icin_bu_aya)
        )
        s.spendable <= 0.0 -> {
            val zero = formatCurrency(0.0, showDecimals = false)
            Triple(
                txt(R.string.gun_3, zero) to txt(R.string.bu_ayki_harcanabilir_butcen),
                txt(R.string.hafta, zero) to txt(R.string.bu_ayki_harcanabilir_butcen),
                txt(R.string.ay, zero) to txt(R.string.giderler_ve_planli_odemeler)
            )
        }
        else -> Triple(
            txt(R.string.gun_3, formatCurrency(s.dailyLimit, showDecimals = false)) to
                txtPlural(R.plurals.ay_sonuna_kadar_kalan, snapshot.remainingDays),
            txt(R.string.hafta, formatCurrency(s.weeklyLimit, showDecimals = false)) to
                txtPlural(R.plurals.onumuzdeki_gun_icin_harcanabilir, weekDays),
            txt(R.string.ay, formatCurrency(s.spendable, showDecimals = false)) to
                txt(R.string.giderler_planli_odemeler_ve)
        )
    }
    return listOf(
        SuggestionPage(txt(R.string.gunluk_harcama_onerisi), daily.first, daily.second, s.days, s.dailyLimit, dayLabel),
        SuggestionPage(txt(R.string.haftalik_harcama_onerisi), weekly.first, weekly.second, s.weeks, s.weekReference, weekLabel),
        SuggestionPage(txt(R.string.aylik_harcama_onerisi), monthly.first, monthly.second, s.months, s.periodBudget, monthLabel)
    )
}

/** Birikim hedefi satırı ve vurgulanıp vurgulanmayacağı; harcanabilir tutar yoksa gösterilmez. */
private fun goalNoteText(snapshot: MonthBudgetSnapshot, s: SpendingSuggestion): Pair<String, Boolean>? {
    if (snapshot.income <= 0.0 || snapshot.safeToSpend <= 0.0) return null
    return when (s.goalNote) {
        SavingsGoalNote.NO_GOAL -> txt(R.string.oneri_hedef_yok) to false
        SavingsGoalNote.GOAL_REACHED -> txt(R.string.oneri_hedef_tamam) to false
        SavingsGoalNote.ALREADY_SAVED -> txt(R.string.oneri_birikim_ayrildi) to true
        SavingsGoalNote.RESERVED -> txt(R.string.oneri_birikim_payi, formatCurrency(s.savingsReserve, showDecimals = false)) to true
    }
}

/**
 * Çubuklar harcananı, kesikli çizgi birikim hedefine göre önerilen limiti gösterir. Öneriyi aşan
 * çubuk kırmızıdır; içinde bulunulan gün/hafta/dönem tam renkte, öncekiler soluk çizilir.
 */
@Composable
private fun SpendingBarChart(bars: List<SpendingBar>, reference: Double, label: (SpendingBar) -> String) {
    val maxValue = maxOf(bars.maxOfOrNull { it.spent } ?: 0.0, reference).let { if (it <= 0.0) 1.0 else it * 1.1 }
    val current = bars.lastOrNull()
    val description = if (current != null) {
        txt(
            R.string.oneri_grafik_aciklama,
            label(current),
            formatCurrency(current.spent, showDecimals = false),
            formatCurrency(reference, showDecimals = false)
        )
    } else ""
    val accent = GoFlowsColors.accent
    val red = GoFlowsColors.red
    val neutral = GoFlowsColors.textSecondary
    val lineColor = GoFlowsColors.textPrimary.copy(alpha = 0.7f)
    val trackColor = GoFlowsColors.textSecondary.copy(alpha = 0.12f)

    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        Box(Modifier.fillMaxWidth().height(64.dp)) {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                bars.forEach { bar ->
                    val fraction = (bar.spent / maxValue).toFloat().coerceIn(0f, 1f)
                    val color = when {
                        reference <= 0.0 -> neutral
                        bar.spent > reference -> red
                        else -> accent
                    }
                    Box(
                        Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(6.dp))
                                .background(trackColor)
                        )
                        if (fraction > 0f) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(fraction.coerceAtLeast(0.04f))
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(color.copy(alpha = if (bar.isCurrent) 1f else 0.55f))
                            )
                        }
                    }
                }
            }
            if (reference > 0.0) {
                val refFraction = (reference / maxValue).toFloat().coerceIn(0f, 1f)
                Canvas(Modifier.matchParentSize()) {
                    val y = size.height * (1f - refFraction)
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            bars.forEach { bar ->
                Text(
                    label(bar),
                    modifier = Modifier.weight(1f),
                    color = if (bar.isCurrent) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (bar.isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(if (reference > 0.0) accent else neutral))
            Spacer(Modifier.width(4.dp))
            Text(txt(R.string.oneri_harcanan), color = GoFlowsColors.textSecondary, fontSize = 10.sp)
            if (reference > 0.0) {
                Spacer(Modifier.width(12.dp))
                Canvas(Modifier.width(14.dp).height(2.dp)) {
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, size.height / 2),
                        end = Offset(size.width, size.height / 2),
                        strokeWidth = size.height,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    "${txt(R.string.oneri_cizgisi)} ${formatCurrency(reference, showDecimals = false)}",
                    color = GoFlowsColors.textSecondary,
                    fontSize = 10.sp
                )
            }
        }
    }
}
