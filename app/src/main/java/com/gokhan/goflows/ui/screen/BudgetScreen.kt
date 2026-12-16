package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.R
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.model.TransactionType
import kotlin.math.abs
import kotlin.math.roundToInt
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.txtPlural

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ButceContent(
    transactions: List<TransactionItem>,
    monthlyLimit: Double,
    onUpdateMonthlyLimit: (Double) -> Unit,
    categoryLimits: Map<TransactionCategory, Double>,
    savingsCurrent: Double,
    savingsTarget: Double,
    savingsContributions: List<SavingsContribution>,
    onUpdateSavingsTarget: (Double) -> Unit,
    onUpdateSavingsCurrent: (Double) -> Unit,
    onUpdateCategoryLimit: (TransactionCategory, Double) -> Unit,
    onAddToSavings: (Double) -> Unit,
    onMarkRecurringPaid: (TransactionItem) -> Unit,
    onQuickAddExpenseForCategory: (TransactionCategory) -> Unit
) {
    // Bugünün ait olduğu bütçe dönemi (başlangıç günü ayarına göre).
    val currentPeriod = remember(BudgetPeriod.startDay) { yearMonthOf(System.currentTimeMillis()) }
    var selectedYear by rememberSaveable { mutableIntStateOf(currentPeriod.first) }
    var selectedMonth by rememberSaveable { mutableIntStateOf(currentPeriod.second) }

    var editingCategory by remember { mutableStateOf<TransactionCategory?>(null) }
    var showSavingsTargetDialog by remember { mutableStateOf(false) }
    var showMonthlyLimitDialog by remember { mutableStateOf(false) }
    var savingsTargetDraft by remember(savingsTarget) { mutableStateOf(formatAmountForInput(savingsTarget)) }
    var savingsCurrentDraft by remember(savingsCurrent) { mutableStateOf(formatAmountForInput(savingsCurrent)) }

    val isCurrentMonth = selectedYear == currentPeriod.first && selectedMonth == currentPeriod.second
    val monthTransactions = remember(transactions.toList(), selectedYear, selectedMonth) {
        transactions.filter { yearMonthOf(it.timestampMillis) == (selectedYear to selectedMonth) }
    }

    val recurringExpenseTemplates = remember(transactions.toList()) {
        transactions
            .filter { it.type == TransactionType.EXPENSE && it.isRecurring }
            .sortedByDescending { it.timestampMillis }
            .distinctBy { recurringKey(it) }
    }
    val paidRecurringCounts = remember(monthTransactions) {
        monthTransactions
            .filter { it.type == TransactionType.EXPENSE && it.isRecurring }
            .groupingBy { recurringKey(it) }
            .eachCount()
    }

    val snapshot = remember(transactions.toList(), savingsContributions.toList(), selectedYear, selectedMonth) {
        computeMonthBudgetSnapshot(transactions, savingsContributions, selectedYear, selectedMonth)
    }
    val monthIncome = snapshot.income
    val monthFixedExpense = snapshot.fixedExpense
    val monthVariableExpense = snapshot.variableExpense
    val unpaidRecurringReserve = snapshot.unpaidRecurringReserve
    val monthlySavingsAllocated = snapshot.savingsAllocated
    val safeToSpend = snapshot.safeToSpend
    val daysInMonth = snapshot.daysInMonth
    val elapsedDays = snapshot.elapsedDays
    val remainingDays = snapshot.remainingDays
    val dailySafeLimit = snapshot.dailySafeLimit

    val expenseCategories = remember {
        TransactionCategory.entries.filter { it.canHaveLimit }
    }

    val customCategories = LocalCategoryEntities.current
    val customSpent = remember(monthTransactions, customCategories) {
        monthTransactions
            .filter { it.type == TransactionType.EXPENSE && customCategories[it.categoryId] != null }
            .groupBy { categoryLabelOf(it, customCategories) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    val spentByCategory = remember(monthTransactions) {
        monthTransactions
            .filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
    }

    fun stepMonth(delta: Int) {
        val (y, m) = shiftYearMonth(selectedYear, selectedMonth, delta)
        selectedYear = y
        selectedMonth = m
    }

    fun jumpToCurrentMonth() {
        // Takvim ayı değil bütçe dönemi: başlangıç günü 15 iken 3'ünde bir önceki döneme gidilir.
        val (year, month) = yearMonthOf(System.currentTimeMillis())
        selectedYear = year
        selectedMonth = month
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "budget_month_nav") {
                MonthNavigatorBar(
                    title = formatMonthYearTitle(selectedYear, selectedMonth), subtitle = formatPeriodRange(selectedYear, selectedMonth),
                    isCurrentMonth = isCurrentMonth,
                    onPreviousMonth = { stepMonth(-1) },
                    onNextMonth = { stepMonth(1) },
                    onResetToday = { jumpToCurrentMonth() }
                )
            }

            item(key = "budget_cockpit") {
                BudgetCockpitCard(
                    income = monthIncome,
                    fixedExpense = monthFixedExpense + unpaidRecurringReserve,
                    variableExpense = monthVariableExpense,
                    savingsAllocation = monthlySavingsAllocated,
                    safeToSpend = safeToSpend,
                    dailySafeLimit = dailySafeLimit,
                    remainingDays = remainingDays,
                    elapsedDays = elapsedDays,
                    daysInMonth = daysInMonth,
                    isCurrentMonth = isCurrentMonth
                )
            }

            item(key = "monthly_limit") {
                MonthlyLimitCard(
                    status = monthlyLimitStatus(monthTransactions, monthlyLimit, remainingDays, isCurrentMonth),
                    onEdit = { showMonthlyLimitDialog = true }
                )
            }

            item(key = "category_limits_header") {
                val totalPlanned = categoryLimits.values.sum()
                val totalTrackedSpent = categoryLimits.keys.sumOf { spentByCategory[it] ?: 0.0 }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = txt(R.string.kategori_limitleri),
                            color = GoFlowsColors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (totalPlanned > 0.0) {
                                txt(R.string.limit_tanimli_harcama, formatCurrency(totalTrackedSpent), formatCurrency(totalPlanned))
                            } else {
                                txt(R.string.kategoriye_dokunarak_aylik_limit)
                            },
                            color = GoFlowsColors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    // "Düzenle": limiti düzenlenecek kategoriyi seçtiren menü.
                    var showLimitCategoryMenu by remember { mutableStateOf(false) }
                    Box {
                        Surface(
                            onClick = { showLimitCategoryMenu = true },
                            shape = RoundedCornerShape(10.dp),
                            color = GoFlowsColors.surface,
                            border = BorderStroke(1.dp, GoFlowsColors.divider)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = GoFlowsColors.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = txt(R.string.duzenle),
                                    color = GoFlowsColors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showLimitCategoryMenu,
                            onDismissRequest = { showLimitCategoryMenu = false },
                            containerColor = GoFlowsColors.card
                        ) {
                            expenseCategories.forEach { category ->
                                val limit = categoryLimits[category]
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(category.icon, contentDescription = null, tint = category.accentColor, modifier = Modifier.size(18.dp))
                                    },
                                    text = {
                                        Text(
                                            if (limit != null) "${category.label} · ${formatCurrency(limit, showDecimals = false)}" else txt(R.string.limit_yok, category.label),
                                            color = GoFlowsColors.textPrimary,
                                            fontSize = 14.sp
                                        )
                                    },
                                    onClick = {
                                        showLimitCategoryMenu = false
                                        editingCategory = category
                                    }
                                )
                            }
                        }
                    }
                }
            }

            items(
                items = expenseCategories,
                key = { it.name }
            ) { category ->
                val spent = spentByCategory[category] ?: 0.0
                val limit = categoryLimits[category]
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CategoryBudgetCard(
                        category = category,
                        spent = spent,
                        limit = limit,
                        onClick = { editingCategory = category },
                        onQuickAddClick = { onQuickAddExpenseForCategory(category) }
                    )
                    // Özel kategorilerin harcaması "Diğer" limitine sayılır; hangi
                    // kategoriden ne kadar geldiği burada adıyla gösterilir.
                    if (category == TransactionCategory.GENERAL && customSpent.isNotEmpty()) {
                        Text(
                            text = txt(
                                R.string.ozel_kategoriler_diger_icinde,
                                customSpent.joinToString(" · ") { (name, sum) -> "$name ${formatCurrency(sum, showDecimals = false)}" }
                            ),
                            color = GoFlowsColors.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }

            item(key = "recurring_obligations") {
                RecurringObligationsCard(
                    templates = recurringExpenseTemplates,
                    paidCounts = paidRecurringCounts,
                    selectedYear = selectedYear,
                    selectedMonth = selectedMonth,
                    isCurrentMonth = isCurrentMonth,
                    onMarkPaid = onMarkRecurringPaid
                )
            }

            item(key = "savings_goal_bridge") {
                SavingsGoalBudgetCard(
                    current = savingsCurrent,
                    target = savingsTarget,
                    suggestedBoost = if (isCurrentMonth && safeToSpend > 0.0) {
                        minOf(
                            if (safeToSpend >= 1000.0) 500.0 else 250.0,
                            safeToSpend,
                            (savingsTarget - savingsCurrent).coerceAtLeast(0.0)
                        )
                    } else 0.0,
                    onBoostClick = { amount -> onAddToSavings(amount) },
                    onEditTarget = { showSavingsTargetDialog = true }
                )
            }
        }

        val targetCat = editingCategory
        if (targetCat != null) {
            ModalBottomSheet(
                onDismissRequest = { editingCategory = null },
                containerColor = GoFlowsColors.card,
                contentColor = GoFlowsColors.textPrimary
            ) {
                CategoryLimitEditorSheet(
                    category = targetCat,
                    currentSpent = spentByCategory[targetCat] ?: 0.0,
                    currentLimit = categoryLimits[targetCat],
                    onSaveLimit = { newLimit ->
                        onUpdateCategoryLimit(targetCat, newLimit)
                        editingCategory = null
                    },
                    onDismiss = { editingCategory = null }
                )
            }
        }

        if (showMonthlyLimitDialog) {
            MonthlyLimitDialog(
                currentLimit = monthlyLimit,
                onSave = { newLimit ->
                    onUpdateMonthlyLimit(newLimit)
                    showMonthlyLimitDialog = false
                },
                onDismiss = { showMonthlyLimitDialog = false }
            )
        }

        if (showSavingsTargetDialog) {
            val parsedTarget = parseMoneyInput(savingsTargetDraft, allowZero = true)
            val parsedCurrent = parseMoneyInput(savingsCurrentDraft, allowZero = true)
            KeyboardAwareDialog(
                onDismissRequest = { showSavingsTargetDialog = false },
                containerColor = GoFlowsColors.card,
                title = { Text(txt(R.string.birikim_bilgileri), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = savingsCurrentDraft,
                            onValueChange = { savingsCurrentDraft = it.take(16) },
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
                            value = savingsTargetDraft,
                            onValueChange = { savingsTargetDraft = it.take(16) },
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
                        onClick = {
                            parsedTarget?.let(onUpdateSavingsTarget)
                            parsedCurrent?.let(onUpdateSavingsCurrent)
                            showSavingsTargetDialog = false
                        }
                    ) { Text(txt(R.string.kaydet), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { showSavingsTargetDialog = false }) {
                        Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                    }
                }
            )
        }
    }
}

@Composable
internal fun BudgetCockpitCard(
    income: Double,
    fixedExpense: Double,
    variableExpense: Double,
    savingsAllocation: Double,
    safeToSpend: Double,
    dailySafeLimit: Double,
    remainingDays: Int,
    elapsedDays: Int,
    daysInMonth: Int,
    isCurrentMonth: Boolean
) {
    val totalAllocated = fixedExpense + variableExpense + savingsAllocation
    val base = income.coerceAtLeast(totalAllocated).coerceAtLeast(1.0)
    val fixedRatio by animateFloatAsState(
        targetValue = (fixedExpense / base).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(350),
        label = "fixed_expense_ratio"
    )
    val variableRatio by animateFloatAsState(
        targetValue = (variableExpense / base).toFloat().coerceIn(0f, (1f - fixedRatio).coerceAtLeast(0f)),
        animationSpec = tween(350),
        label = "variable_expense_ratio"
    )
    val savingsRatio by animateFloatAsState(
        targetValue = (savingsAllocation / base).toFloat().coerceIn(0f, (1f - fixedRatio - variableRatio).coerceAtLeast(0f)),
        animationSpec = tween(350),
        label = "savings_allocation_ratio"
    )

    val monthTimeProgress = (elapsedDays.toFloat() / daysInMonth.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val budgetUsageProgress = if (income > 0.0) (totalAllocated / income).toFloat().coerceIn(0f, 1.5f) else 0f
    val isSpendingFast = isCurrentMonth && income > 0.0 && budgetUsageProgress > monthTimeProgress + 0.12f

    val heroColor = when {
        safeToSpend < 0.0 -> GoFlowsColors.red
        isSpendingFast -> GoFlowsColors.orange
        else -> GoFlowsColors.green
    }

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
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (safeToSpend >= 0.0) txt(R.string.harcanabilir_net_butce) else txt(R.string.butce_asimi),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formatNetCurrency(safeToSpend),
                        color = heroColor,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isCurrentMonth) {
                            if (safeToSpend > 0.0) {
                                txtPlural(R.plurals.gun_kaldi_gunluk_guvenli, remainingDays, remainingDays, formatCurrency(dailySafeLimit))
                            } else if (income <= 0.0 && totalAllocated <= 0.0) {
                                // Hiç kayıt yokken "aşıyor" uyarısı yanıltıcı olur.
                                txt(R.string.bu_ay_icin_henuz)
                            } else {
                                txt(R.string.mevcut_giderler_ve_planli)
                            }
                        } else {
                            txt(R.string.donem_sonu_net_butce)
                        },
                        color = GoFlowsColors.textPrimary.copy(alpha = 0.82f),
                        fontSize = 12.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = heroColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, heroColor.copy(alpha = 0.4f))
                ) {
                    val usagePercent: Int? = if (income > 0.0) {
                        (totalAllocated / income * 100.0).roundToInt()
                    } else {
                        null
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalAlignment = androidx.compose.ui.Alignment.End
                    ) {
                        Text(
                            text = txt(R.string.kullanim),
                            color = GoFlowsColors.textSecondary,
                            fontSize = 10.sp
                        )
                        Text(
                            text = usagePercent?.let { formatPercent(it) } ?: "—",
                            color = heroColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(GoFlowsColors.green.copy(alpha = 0.22f))
                ) {
                    if (fixedRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fixedRatio)
                                .background(GoFlowsColors.blue)
                        )
                    }
                    if (variableRatio > 0f) {
                        val remainingFraction = (1f - fixedRatio).coerceAtLeast(0.001f)
                        val normalizedVar = (variableRatio / remainingFraction).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(normalizedVar)
                                .background(GoFlowsColors.red)
                        )
                    }
                    if (savingsRatio > 0f) {
                        val remainingFraction = (1f - fixedRatio - variableRatio).coerceAtLeast(0.001f)
                        val normalizedSavings = (savingsRatio / remainingFraction).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(normalizedSavings)
                                .background(GoFlowsColors.orange)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    BudgetLegendDot(txt(R.string.gelir_2, formatCurrency(income)), GoFlowsColors.green)
                    BudgetLegendDot(txt(R.string.sabit, formatCurrency(fixedExpense)), GoFlowsColors.blue)
                    BudgetLegendDot(txt(R.string.degisken, formatCurrency(variableExpense)), GoFlowsColors.red)
                    BudgetLegendDot(txt(R.string.birikim_2, formatCurrency(savingsAllocation)), GoFlowsColors.orange)
                }
            }

            if (isSpendingFast) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GoFlowsColors.orange.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, GoFlowsColors.orange.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Speed,
                            contentDescription = null,
                            tint = GoFlowsColors.orange,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = txt(R.string.ay_tamamlandi_gider_ve, (monthTimeProgress * 100).roundToInt(), (budgetUsageProgress * 100).roundToInt()),
                            color = GoFlowsColors.textPrimary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BudgetLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = GoFlowsColors.textSecondary,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
internal fun CategoryBudgetCard(
    category: TransactionCategory,
    spent: Double,
    limit: Double?,
    onClick: () -> Unit,
    onQuickAddClick: () -> Unit
) {
    val hasLimit = limit != null && limit > 0.0
    val ratio = if (hasLimit) (spent / limit!!).toFloat() else 0f
    val animatedFill by animateFloatAsState(
        targetValue = ratio.coerceIn(0f, 1f),
        animationSpec = tween(320),
        label = "cat_budget_fill_${category.name}"
    )

    val statusColor = when {
        !hasLimit -> GoFlowsColors.textSecondary
        ratio >= 1.0f -> GoFlowsColors.red
        ratio >= 0.78f -> GoFlowsColors.orange
        else -> GoFlowsColors.green
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = GoFlowsColors.card,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasLimit && ratio >= 1.0f) GoFlowsColors.red.copy(alpha = 0.55f) else GoFlowsColors.divider
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(category.accentColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = category.label,
                        tint = category.accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = category.label,
                            color = GoFlowsColors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (hasLimit) {
                            Spacer(Modifier.width(8.dp))
                            val remaining = limit!! - spent
                            Text(
                                text = if (remaining >= 0.0) {
                                    txt(R.string.kalan, formatCurrency(remaining))
                                } else {
                                    txt(R.string.asim, formatCurrency(abs(remaining)))
                                },
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (hasLimit) {
                            "${formatCurrency(spent)} / ${formatCurrency(limit!!)}"
                        } else {
                            txt(R.string.harcanan_limit_tanimlanmadi, formatCurrency(spent))
                        },
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp
                    )
                }

                IconButton(
                    onClick = onQuickAddClick,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(GoFlowsColors.surface)
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = txt(R.string.harcamasi_ekle, category.label),
                        tint = GoFlowsColors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (hasLimit) {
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
                            .fillMaxWidth(animatedFill)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                }
            }
        }
    }
}

/** Limit düzenleyicinin ana para birimine göre kaydırıcı adımı, üst sınırı ve hazır tutarları. */
internal data class LimitScale(val step: Float, val max: Float, val presets: List<Double>)

internal fun limitScaleFor(currency: AppCurrency): LimitScale = when (currency) {
    AppCurrency.TRY -> LimitScale(250f, 300_000f, listOf(1_500.0, 3_000.0, 5_000.0, 10_000.0))
    AppCurrency.JPY -> LimitScale(1_000f, 1_500_000f, listOf(10_000.0, 30_000.0, 50_000.0, 100_000.0))
    else -> LimitScale(10f, 20_000f, listOf(100.0, 250.0, 500.0, 1_000.0))
}

@Composable
internal fun CategoryLimitEditorSheet(
    category: TransactionCategory,
    currentSpent: Double,
    currentLimit: Double?,
    onSaveLimit: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    // Ölçek ana para birimine göre: TL'de 250'lik adımlar, €/$'da 10'luk adımlar vb.
    val scale = limitScaleFor(CurrencyPreference.main)
    val initialLimit = currentLimit ?: (currentSpent * 1.25).takeIf { it > 0.0 } ?: scale.presets[1]
    var sliderLimit by remember { mutableFloatStateOf(initialLimit.toFloat().coerceIn(scale.step, scale.max)) }
    var textLimit by remember { mutableStateOf(initialLimit.roundToInt().toString()) }

    val parsed = textLimit.toDoubleOrNull()
    val isValidLimit = parsed != null && parsed.isFinite() && parsed > 0.0 && parsed <= scale.max
    val presets = scale.presets

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(category.accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(category.icon, contentDescription = null, tint = category.accentColor, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = txt(R.string.aylik_limiti, category.label),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = txt(R.string.bu_ayki_mevcut_harcama, formatCurrency(currentSpent)),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        OutlinedTextField(
            value = textLimit,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(9)
                textLimit = digits
                digits.toFloatOrNull()?.let { value ->
                    sliderLimit = value.coerceIn(scale.step, scale.max)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(txt(R.string.aylik_tavan_tutar, CurrencyPreference.symbol)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = GoFlowsColors.surface,
                unfocusedContainerColor = GoFlowsColors.surface,
                focusedBorderColor = category.accentColor,
                unfocusedBorderColor = GoFlowsColors.divider,
                focusedLabelColor = category.accentColor,
                unfocusedLabelColor = GoFlowsColors.textSecondary,
                focusedTextColor = GoFlowsColors.textPrimary,
                unfocusedTextColor = GoFlowsColors.textPrimary
            )
        )

        Slider(
            value = sliderLimit,
            onValueChange = {
                val stepped = (it / scale.step).roundToInt() * scale.step
                sliderLimit = stepped
                textLimit = stepped.roundToInt().toString()
            },
            valueRange = scale.step..scale.max,
            colors = SliderDefaults.colors(
                thumbColor = category.accentColor,
                activeTrackColor = category.accentColor,
                inactiveTrackColor = GoFlowsColors.surface
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            sliderLimit = preset.toFloat()
                            textLimit = preset.roundToInt().toString()
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = GoFlowsColors.surface,
                    border = BorderStroke(1.dp, GoFlowsColors.divider)
                ) {
                    Text(
                        text = formatCurrency(preset),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (currentLimit != null) {
                OutlinedButton(
                    onClick = { onSaveLimit(0.0) },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GoFlowsColors.red.copy(alpha = 0.6f))
                ) {
                    Text(txt(R.string.limiti_kaldir), color = GoFlowsColors.red, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            } else {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GoFlowsColors.divider)
                ) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary, fontWeight = FontWeight.SemiBold)
                }
            }

            Button(
                onClick = { parsed?.let(onSaveLimit) },
                enabled = isValidLimit,
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
            ) {
                Text(txt(R.string.limiti_kaydet), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
internal fun RecurringObligationsCard(
    templates: List<TransactionItem>,
    paidCounts: Map<String, Int>,
    selectedYear: Int,
    selectedMonth: Int,
    isCurrentMonth: Boolean,
    onMarkPaid: (TransactionItem) -> Unit
) {
    val totalPlanned = templates.sumOf { template ->
        template.amount * expectedOccurrencesInMonth(template, selectedYear, selectedMonth)
    }
    val weekDays = (1..7).map { weekdayName(it) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Repeat, contentDescription = null, tint = GoFlowsColors.blue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(txt(R.string.sabit_planli_odemeler), color = GoFlowsColors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Text(formatCurrency(totalPlanned), color = GoFlowsColors.blue, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            }

            if (templates.isEmpty()) {
                Text(
                    txt(R.string.ilk_tekrarlayan_islemi_ekledigin),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 12.sp
                )
            } else {
                templates.forEach { item ->
                    val key = recurringKey(item)
                    val expected = expectedOccurrencesInMonth(item, selectedYear, selectedMonth)
                    val paid = (paidCounts[key] ?: 0).coerceAtMost(expected)
                    val isComplete = expected > 0 && paid >= expected
                    val frequencyLabel = when (item.recurringFrequency) {
                        RecurringFrequency.DAILY -> txt(R.string.her_gun)
                        RecurringFrequency.WEEKLY -> txt(R.string.her, weekDays[item.recurringDayOfWeek.coerceIn(1, 7) - 1])
                        RecurringFrequency.MONTHLY -> txt(R.string.ayin_gunu, item.recurringDayOfMonth.coerceIn(1, 31))
                    }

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
                            Text(item.title, color = GoFlowsColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${item.category.label} • ${formatCurrency(item.amount)} • $frequencyLabel",
                                color = GoFlowsColors.textSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                txt(R.string.odeme, paid, expected),
                                color = if (isComplete) GoFlowsColors.green else GoFlowsColors.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        when {
                            isComplete -> Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = GoFlowsColors.green.copy(alpha = 0.16f)
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GoFlowsColors.green, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(txt(R.string.tamamlandi), color = GoFlowsColors.green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            isCurrentMonth && expected > paid -> TextButton(
                                onClick = { onMarkPaid(item) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(txt(R.string.odeme_ekle), color = GoFlowsColors.orange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SavingsGoalBudgetCard(
    current: Double,
    target: Double,
    suggestedBoost: Double,
    onBoostClick: (Double) -> Unit,
    onEditTarget: () -> Unit
) {
    val progress = if (target > 0.0) (current / target).toFloat().coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(350),
        label = "savings_goal_progress"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = txt(R.string.kumbara_birikim_hedefi),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (target > 0.0) {
                            "${formatCurrency(current)} / ${formatCurrency(target)} (${formatPercent((progress * 100).roundToInt())})"
                        } else {
                            txt(R.string.hedef_belirlenmedi, formatCurrency(current))
                        },
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp
                    )
                }

                IconButton(onClick = onEditTarget) {
                    Icon(Icons.Default.Edit, contentDescription = txt(R.string.birikim_hedefini_duzenle), tint = GoFlowsColors.textSecondary)
                }

                FilledTonalButton(
                    enabled = suggestedBoost > 0.0,
                    onClick = { onBoostClick(suggestedBoost) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = GoFlowsColors.accent.copy(alpha = 0.2f),
                        contentColor = GoFlowsColors.accent
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (suggestedBoost > 0.0) "+${formatCurrency(suggestedBoost)}" else txt(R.string.hedef_tamam),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape)
                    .background(GoFlowsColors.surface)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .clip(CircleShape)
                        .background(GoFlowsColors.green)
                )
            }
        }
    }
}

// =============================================================================
// SEKME 1: İŞLEMLER EKRANI
// =============================================================================

@Composable
internal fun BudgetMonthlyChartDialog(
    transactions: List<TransactionItem>,
    onDismiss: () -> Unit
) {
    val monthlyPoints = remember(transactions.toList(), BudgetPeriod.startDay) {
        // Raporlar ekranıyla aynı kural: aylar bütçe dönemine göre gruplanır.
        val (currentYear, currentMonth) = yearMonthOf(System.currentTimeMillis())
        (5 downTo 0).map { monthsAgo ->
            val (year, month) = shiftYearMonth(currentYear, currentMonth, -monthsAgo)
            val label = formatShortMonth(month)

            val monthTxs = transactions.filter { tx -> yearMonthOf(tx.timestampMillis) == (year to month) }
            val inc = monthTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
            val exp = monthTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
            Triple(label, inc, exp)
        }
    }

    val maxAmount = remember(monthlyPoints) {
        val maxInc = monthlyPoints.maxOfOrNull { it.second } ?: 1.0
        val maxExp = monthlyPoints.maxOfOrNull { it.third } ?: 1.0
        maxOf(maxInc, maxExp, 100.0).toFloat()
    }

    val totalIncome = monthlyPoints.sumOf { it.second }
    val totalExpense = monthlyPoints.sumOf { it.third }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
            border = BorderStroke(1.dp, GoFlowsColors.divider)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = txt(R.string.aylik_butce_grafigi),
                            color = GoFlowsColors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = txt(R.string.son_6_aylik_gelir),
                            color = GoFlowsColors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(GoFlowsColors.surface)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = txt(R.string.kapat), tint = GoFlowsColors.textPrimary, modifier = Modifier.size(16.dp))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.surface),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(txt(R.string.toplam_gelir), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(formatCurrency(totalIncome), color = GoFlowsColors.green, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.surface),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(txt(R.string.toplam_gider), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(formatCurrency(totalExpense), color = GoFlowsColors.red, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(GoFlowsColors.surface, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val width = size.width
                        val height = size.height
                        val stepX = if (monthlyPoints.size > 1) width / (monthlyPoints.size - 1) else width

                        val linesCount = 4
                        for (i in 0..linesCount) {
                            val y = height * (i.toFloat() / linesCount)
                            drawLine(
                                color = GoFlowsColors.divider,
                                start = Offset(0f, y),
                                end = Offset(width, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        val incomePoints = monthlyPoints.mapIndexed { index, point ->
                            val x = index * stepX
                            val y = height - (point.second.toFloat() / maxAmount * height * 0.85f) - 10f
                            Offset(x, y.coerceIn(10f, height - 10f))
                        }

                        val expensePoints = monthlyPoints.mapIndexed { index, point ->
                            val x = index * stepX
                            val y = height - (point.third.toFloat() / maxAmount * height * 0.85f) - 10f
                            Offset(x, y.coerceIn(10f, height - 10f))
                        }

                        for (i in 0 until incomePoints.size - 1) {
                            drawLine(
                                color = GoFlowsColors.green,
                                start = incomePoints[i],
                                end = incomePoints[i + 1],
                                strokeWidth = 2.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        incomePoints.forEach { pt ->
                            drawCircle(color = GoFlowsColors.green, radius = 4.dp.toPx(), center = pt)
                            drawCircle(color = Color.White, radius = 2.dp.toPx(), center = pt)
                        }

                        for (i in 0 until expensePoints.size - 1) {
                            drawLine(
                                color = GoFlowsColors.red,
                                start = expensePoints[i],
                                end = expensePoints[i + 1],
                                strokeWidth = 2.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        expensePoints.forEach { pt ->
                            drawCircle(color = GoFlowsColors.red, radius = 4.dp.toPx(), center = pt)
                            drawCircle(color = Color.White, radius = 2.dp.toPx(), center = pt)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    monthlyPoints.forEach { pt ->
                        Text(
                            text = pt.first,
                            color = GoFlowsColors.textSecondary,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(GoFlowsColors.green))
                    Spacer(Modifier.width(6.dp))
                    Text(txt(R.string.gelir), color = GoFlowsColors.textPrimary, fontSize = 12.sp)
                    Spacer(Modifier.width(20.dp))
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(GoFlowsColors.red))
                    Spacer(Modifier.width(6.dp))
                    Text(txt(R.string.gider), color = GoFlowsColors.textPrimary, fontSize = 12.sp)
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(txt(R.string.tamam), color = GoFlowsColors.onAccent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
