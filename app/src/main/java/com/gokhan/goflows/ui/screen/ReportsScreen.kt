package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.R
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.data.model.TransactionType
import kotlin.math.abs
import kotlin.math.roundToInt
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.Strings

@Composable
fun RaporlarContent(
    transactions: List<TransactionItem>
) {
    // Bugünün ait olduğu bütçe dönemi (başlangıç günü ayarına göre).
    val currentPeriod = remember(BudgetPeriod.startDay) { yearMonthOf(System.currentTimeMillis()) }
    var selectedYear by rememberSaveable { mutableIntStateOf(currentPeriod.first) }
    var selectedMonth by rememberSaveable { mutableIntStateOf(currentPeriod.second) }
    var reportScope by rememberSaveable { mutableStateOf(ReportScope.MONTHLY) }
    var breakdownType by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
    var highlightedCategory by remember { mutableStateOf<CategoryDisplay?>(null) }
    val customCategories = LocalCategoryEntities.current

    val isCurrentMonth = selectedYear == currentPeriod.first && selectedMonth == currentPeriod.second

    val monthTransactions = remember(transactions.toList(), selectedYear, selectedMonth) {
        transactions.filter { yearMonthOf(it.timestampMillis) == (selectedYear to selectedMonth) }
    }

    val prevYm = remember(selectedYear, selectedMonth) {
        shiftYearMonth(selectedYear, selectedMonth, -1)
    }
    val comparisonDay = if (isCurrentMonth) {
        dayIndexInPeriod(System.currentTimeMillis()).coerceAtMost(periodLengthDays(prevYm.first, prevYm.second))
    } else {
        periodLengthDays(prevYm.first, prevYm.second)
    }
    val prevMonthExpense = remember(transactions.toList(), prevYm, comparisonDay) {
        transactions
            .filter { item ->
                yearMonthOf(item.timestampMillis) == prevYm &&
                        item.type == TransactionType.EXPENSE &&
                        dayIndexInPeriod(item.timestampMillis) <= comparisonDay
            }
            .sumOf { it.amount }
    }

    val monthIncome = remember(monthTransactions) {
        monthTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    }
    val monthExpense = remember(monthTransactions) {
        monthTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    }
    val monthNet = monthIncome - monthExpense

    val sixMonthTrend = remember(transactions.toList(), selectedYear, selectedMonth) {
        (-5..0).map { offset ->
            val (y, m) = shiftYearMonth(selectedYear, selectedMonth, offset)
            val items = transactions.filter { yearMonthOf(it.timestampMillis) == (y to m) }
            MonthlyTrendPoint(
                year = y,
                month = m,
                shortLabel = formatShortMonth(m),
                fullLabel = formatMonthYearTitle(y, m),
                income = items.filter { it.type == TransactionType.INCOME }.sumOf { it.amount },
                expense = items.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
            )
        }
    }

    val categoryBreakdown = remember(monthTransactions, breakdownType, customCategories) {
        monthTransactions
            .filter { it.type == breakdownType }
            .groupBy { categoryDisplayOf(it, customCategories) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    LaunchedEffect(categoryBreakdown, highlightedCategory) {
        if (highlightedCategory != null && categoryBreakdown.none { it.first == highlightedCategory }) {
            highlightedCategory = null
        }
    }

    val paymentBreakdown = remember(monthTransactions) {
        val expenseItems = monthTransactions.filter { it.type == TransactionType.EXPENSE }
        val total = expenseItems.sumOf { it.amount }
        PaymentMethod.entries.map { method ->
            val sum = expenseItems.filter { it.paymentMethod == method }.sumOf { it.amount }
            val ratio = if (total > 0.0) (sum / total).toFloat().coerceIn(0f, 1f) else 0f
            Triple(method, sum, ratio)
        }
    }

    fun stepMonth(delta: Int) {
        highlightedCategory = null
        val (y, m) = shiftYearMonth(selectedYear, selectedMonth, delta)
        selectedYear = y
        selectedMonth = m
    }

    fun jumpToCurrentMonth() {
        highlightedCategory = null
        // Takvim ayı değil bütçe dönemi: başlangıç günü 15 iken 3'ünde bir önceki döneme gidilir.
        val (year, month) = yearMonthOf(System.currentTimeMillis())
        selectedYear = year
        selectedMonth = month
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "report_month_nav") {
            MonthNavigatorBar(
                title = formatMonthYearTitle(selectedYear, selectedMonth), subtitle = formatPeriodRange(selectedYear, selectedMonth),
                isCurrentMonth = isCurrentMonth,
                onPreviousMonth = { stepMonth(-1) },
                onNextMonth = { stepMonth(1) },
                onResetToday = { jumpToCurrentMonth() }
            )
        }

        item(key = "report_scope_switcher") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(GoFlowsColors.surface)
                    .border(1.dp, GoFlowsColors.divider, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportScope.entries.forEach { scope ->
                    val selected = reportScope == scope
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (selected) GoFlowsColors.cardActive else Color.Transparent)
                            .clickable { reportScope = scope }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = scope.label,
                            color = if (selected) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        item(key = "report_kpi_row") {
            val savingsRate: Int? = if (monthIncome > 0.0) ((monthNet / monthIncome) * 100).roundToInt() else null
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportKpiTile(
                    title = txt(R.string.net_akis),
                    value = formatNetCurrency(monthNet),
                    accent = if (monthNet >= 0.0) GoFlowsColors.green else GoFlowsColors.red,
                    modifier = Modifier.weight(1f)
                )
                ReportKpiTile(
                    title = txt(R.string.tasarruf_orani),
                    value = savingsRate?.let { formatPercent(it) } ?: "—",
                    accent = when {
                        savingsRate == null -> GoFlowsColors.textSecondary
                        savingsRate >= 20 -> GoFlowsColors.green
                        savingsRate >= 0 -> GoFlowsColors.blue
                        else -> GoFlowsColors.red
                    },
                    modifier = Modifier.weight(1f)
                )
                ReportKpiTile(
                    title = txt(R.string.islem_adedi),
                    value = "${monthTransactions.size}",
                    accent = GoFlowsColors.orange,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (reportScope == ReportScope.SIX_MONTHS) {
            item(key = "six_month_bar_chart") {
                SixMonthCashflowChartCard(points = sixMonthTrend)
            }
        }

        item(key = "category_donut_card") {
            CategoryDonutBreakdownCard(
                breakdownType = breakdownType,
                onBreakdownTypeChange = {
                    breakdownType = it
                    highlightedCategory = null
                },
                entries = categoryBreakdown,
                highlightedCategory = highlightedCategory,
                onHighlightCategory = { cat ->
                    highlightedCategory = if (highlightedCategory == cat) null else cat
                }
            )
        }

        item(key = "payment_method_breakdown") {
            PaymentMethodBreakdownCard(
                totalExpense = monthExpense,
                items = paymentBreakdown
            )
        }

        item(key = "smart_insights_card") {
            ReportSmartInsightsCard(
                monthIncome = monthIncome,
                monthExpense = monthExpense,
                prevMonthExpense = prevMonthExpense,
                comparisonLabel = if (isCurrentMonth) txt(R.string.onceki_ayin_ayni_gunune) else txt(R.string.onceki_aya_gore),
                topExpenseCategory = categoryBreakdown.firstOrNull { breakdownType == TransactionType.EXPENSE }?.first
                    ?: monthTransactions
                        .filter { it.type == TransactionType.EXPENSE }
                        .groupBy { categoryDisplayOf(it, customCategories) }
                        .maxByOrNull { (_, list) -> list.sumOf { it.amount } }
                        ?.key
            )
        }
    }
}

@Composable
internal fun ReportKpiTile(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = GoFlowsColors.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SixMonthCashflowChartCard(
    points: List<MonthlyTrendPoint>
) {
    val maxValue = remember(points) {
        points.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1.0) ?: 1.0
    }
    val totalIncome6M = remember(points) { points.sumOf { it.income } }
    val totalExpense6M = remember(points) { points.sumOf { it.expense } }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = txt(R.string.n_6_aylik_gelir_gider),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = txt(R.string.net, formatNetCurrency(totalIncome6M - totalExpense6M)),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 11.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BudgetLegendDot(txt(R.string.gelir), GoFlowsColors.green)
                    BudgetLegendDot(txt(R.string.gider), GoFlowsColors.red)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                points.forEach { point ->
                    val incRatio by animateFloatAsState(
                        targetValue = (point.income / maxValue).toFloat().coerceIn(0f, 1f),
                        animationSpec = tween(360),
                        label = "bar_inc_${point.year}_${point.month}"
                    )
                    val expRatio by animateFloatAsState(
                        targetValue = (point.expense / maxValue).toFloat().coerceIn(0f, 1f),
                        animationSpec = tween(360),
                        label = "bar_exp_${point.year}_${point.month}"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(9.dp)
                                        .fillMaxHeight(incRatio.coerceAtLeast(if (point.income > 0.0) 0.04f else 0f))
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(GoFlowsColors.green)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(9.dp)
                                        .fillMaxHeight(expRatio.coerceAtLeast(if (point.expense > 0.0) 0.04f else 0f))
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(GoFlowsColors.red)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = point.shortLabel,
                            color = GoFlowsColors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CategoryDonutBreakdownCard(
    breakdownType: TransactionType,
    onBreakdownTypeChange: (TransactionType) -> Unit,
    entries: List<Pair<CategoryDisplay, Double>>,
    highlightedCategory: CategoryDisplay?,
    onHighlightCategory: (CategoryDisplay) -> Unit
) {
    val totalAmount = remember(entries) { entries.sumOf { it.second } }
    val activePair = entries.firstOrNull { it.first == highlightedCategory }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = txt(R.string.kategori_dagilimi),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(GoFlowsColors.surface)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val isExp = breakdownType == TransactionType.EXPENSE
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isExp) GoFlowsColors.red.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable { onBreakdownTypeChange(TransactionType.EXPENSE) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            txt(R.string.gider),
                            color = if (isExp) GoFlowsColors.red else GoFlowsColors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (!isExp) GoFlowsColors.green.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable { onBreakdownTypeChange(TransactionType.INCOME) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            txt(R.string.gelir),
                            color = if (!isExp) GoFlowsColors.green else GoFlowsColors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (entries.isEmpty() || totalAmount <= 0.0) {
                Text(
                    text = if (breakdownType == TransactionType.EXPENSE) {
                        txt(R.string.secili_donemde_gider_kaydi)
                    } else {
                        txt(R.string.secili_donemde_gelir_kaydi)
                    },
                    color = GoFlowsColors.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(156.dp)) {
                        val strokeWidth = 22.dp.toPx()
                        val inset = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        val gapSweep = if (entries.size > 1) 3f else 0f
                        var currentAngle = -90f

                        entries.forEach { (cat, value) ->
                            val rawSweep = ((value / totalAmount) * 360.0).toFloat()
                            val sweep = (rawSweep - gapSweep).coerceAtLeast(1f)
                            val isDimmed = highlightedCategory != null && highlightedCategory != cat

                            drawArc(
                                color = if (isDimmed) cat.accentColor.copy(alpha = 0.25f) else cat.accentColor,
                                startAngle = currentAngle + gapSweep / 2f,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            currentAngle += rawSweep
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = activePair?.first?.label ?: if (breakdownType == TransactionType.EXPENSE) txt(R.string.toplam_gider) else txt(R.string.toplam_gelir),
                            color = GoFlowsColors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = formatCurrency(activePair?.second ?: totalAmount),
                            color = activePair?.first?.accentColor ?: GoFlowsColors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        val pct = (((activePair?.second ?: totalAmount) / totalAmount) * 100).roundToInt()
                        Text(
                            text = formatPercent(pct),
                            color = GoFlowsColors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    entries.forEach { (cat, value) ->
                        val ratio = (value / totalAmount).toFloat().coerceIn(0f, 1f)
                        val percent = (ratio * 100).roundToInt()
                        val isHighlighted = highlightedCategory == cat

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isHighlighted) GoFlowsColors.cardActive else GoFlowsColors.surface)
                                .border(
                                    1.dp,
                                    if (isHighlighted) cat.accentColor else GoFlowsColors.divider,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onHighlightCategory(cat) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(cat.accentColor)
                            )
                            Spacer(Modifier.width(10.dp))
                            Icon(
                                imageVector = cat.icon,
                                contentDescription = null,
                                tint = cat.accentColor,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = cat.label,
                                color = GoFlowsColors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatPercent(percent),
                                color = GoFlowsColors.textSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                            Text(
                                text = formatCurrency(value),
                                color = GoFlowsColors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PaymentMethodBreakdownCard(
    totalExpense: Double,
    items: List<Triple<PaymentMethod, Double, Float>>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = txt(R.string.odeme_yontemi_kirilimi),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = txt(R.string.gider_bazli),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 11.sp
                )
            }

            items.forEach { (method, amount, ratio) ->
                val animatedWidth by animateFloatAsState(
                    targetValue = ratio,
                    animationSpec = tween(320),
                    label = "pay_method_${method.name}"
                )
                val barColor = when (method) {
                    PaymentMethod.CREDIT_CARD -> GoFlowsColors.orange
                    PaymentMethod.DEBIT_CARD -> GoFlowsColors.blue
                    PaymentMethod.CASH -> GoFlowsColors.green
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = method.icon,
                                contentDescription = null,
                                tint = barColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = method.label,
                                color = GoFlowsColors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val pct = if (totalExpense > 0.0) (ratio * 100).roundToInt() else 0
                        Text(
                            text = "${formatCurrency(amount)} (${formatPercent(pct)})",
                            color = GoFlowsColors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(GoFlowsColors.surface)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedWidth)
                                .clip(CircleShape)
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReportSmartInsightsCard(
    monthIncome: Double,
    monthExpense: Double,
    prevMonthExpense: Double,
    comparisonLabel: String,
    topExpenseCategory: CategoryDisplay?
) {
    val hasPrevData = prevMonthExpense > 0.0
    val diffVsPrev = monthExpense - prevMonthExpense
    val diffText = when {
        !hasPrevData -> txt(R.string.onceki_aya_ait_gider)
        diffVsPrev > 0.0 -> txt(R.string.daha_fazla_gider_olustu, comparisonLabel.replaceFirstChar { it.titlecase(Strings.locale) }, formatCurrency(diffVsPrev))
        diffVsPrev < 0.0 -> txt(R.string.daha_az_gider_olustu, comparisonLabel.replaceFirstChar { it.titlecase(Strings.locale) }, formatCurrency(abs(diffVsPrev)))
        else -> txt(R.string.giderlerin_ayni_seviyede, comparisonLabel)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = GoFlowsColors.accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = txt(R.string.ozet_icgoruler),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (topExpenseCategory != null) {
                InsightBulletRow(
                    icon = topExpenseCategory.icon,
                    tint = topExpenseCategory.accentColor,
                    text = txt(R.string.bu_ay_en_yuksek, topExpenseCategory.label)
                )
            }

            InsightBulletRow(
                icon = when {
                    !hasPrevData -> Icons.Default.Info
                    diffVsPrev <= 0.0 -> Icons.AutoMirrored.Filled.TrendingDown
                    else -> Icons.AutoMirrored.Filled.TrendingUp
                },
                tint = when {
                    !hasPrevData -> GoFlowsColors.textSecondary
                    diffVsPrev <= 0.0 -> GoFlowsColors.green
                    else -> GoFlowsColors.orange
                },
                text = diffText
            )

            InsightBulletRow(
                icon = Icons.Default.AccountBalanceWallet,
                tint = if (monthIncome >= monthExpense) GoFlowsColors.green else GoFlowsColors.red,
                text = if (monthIncome >= monthExpense) {
                    txt(R.string.gelirler_giderleri_tutarinda, formatCurrency(monthIncome - monthExpense))
                } else {
                    txt(R.string.giderler_gelirleri_tutarinda, formatCurrency(monthExpense - monthIncome))
                }
            )
        }
    }
}

@Composable
internal fun InsightBulletRow(
    icon: ImageVector,
    tint: Color,
    text: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GoFlowsColors.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            color = GoFlowsColors.textPrimary.copy(alpha = 0.9f),
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

// =============================================================================
// SEKME 2: BÜTÇE PLANLAMA EKRANI
// =============================================================================
