package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.data.model.TransactionType
import kotlin.math.roundToInt
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.txtPlural

@Composable
fun IslemlerContent(
    transactions: List<TransactionItem>,
    onEditTransaction: (TransactionItem) -> Unit,
    onDeleteTransaction: (TransactionItem) -> Unit,
    onDeleteMultiple: (Set<String>) -> Unit,
    onRepeatTransaction: (TransactionItem) -> Unit
) {
    // Bugünün ait olduğu bütçe dönemi (başlangıç günü ayarına göre).
    val currentPeriod = remember(BudgetPeriod.startDay) { yearMonthOf(System.currentTimeMillis()) }
    var selectedYear by rememberSaveable { mutableIntStateOf(currentPeriod.first) }
    var selectedMonth by rememberSaveable { mutableIntStateOf(currentPeriod.second) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(QuickFilter.ALL) }
    var selectedCategory by rememberSaveable { mutableStateOf<TransactionCategory?>(null) }
    // Özel kategori filtresi (kimlik). Özel kategorilerin kaydı arayüzde "Diğer"e düştüğü için ayrı tutulur.
    var selectedCustomId by rememberSaveable { mutableStateOf<String?>(null) }
    val customCategories = LocalCategoryEntities.current
    val selectedCustom = selectedCustomId?.let { customCategories[it] }
    val chipLabel = selectedCustom?.nameKey ?: selectedCategory?.label
    val chipAccent = selectedCustom?.let {
        runCatching { Color(android.graphics.Color.parseColor(it.colorHex)) }.getOrNull()
    } ?: selectedCategory?.accentColor ?: GoFlowsColors.accent
    var showCategoryDialog by remember { mutableStateOf(false) }

    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val inSelectionMode = selectedIds.isNotEmpty()

    // Arama veya filtre açıkken geri tuşu önce bunları temizler; sonraki basışta ana ekran Genel Bakış'a döner.
    val hasActiveFilter = searchQuery.isNotBlank() || activeFilter != QuickFilter.ALL || selectedCategory != null || selectedCustomId != null
    BackHandler(enabled = hasActiveFilter && !inSelectionMode) {
        searchQuery = ""
        activeFilter = QuickFilter.ALL
        selectedCategory = null
        selectedCustomId = null
    }

    BackHandler(enabled = inSelectionMode) {
        selectedIds = emptySet()
    }

    LaunchedEffect(searchQuery, activeFilter, selectedCategory, selectedCustomId) {
        selectedIds = emptySet()
    }

    val monthTransactions = remember(transactions.toList(), selectedYear, selectedMonth) {
        transactions
            .filter { yearMonthOf(it.timestampMillis) == (selectedYear to selectedMonth) }
            .sortedByDescending { it.timestampMillis }
    }

    val monthIncome = remember(monthTransactions) {
        monthTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    }
    val monthExpense = remember(monthTransactions) {
        monthTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    }
    val monthNet = monthIncome - monthExpense

    val filteredTransactions = remember(monthTransactions, searchQuery, activeFilter, selectedCategory, selectedCustomId, customCategories) {
        val q = searchQuery.searchKey()
        monthTransactions.filter { item ->
            val matchesQuery = q.isEmpty() ||
                    item.displayTitle().searchKey().contains(q) ||
                    categoryLabelOf(item, customCategories).searchKey().contains(q) ||
                    item.note.searchKey().contains(q) ||
                    formatAmount(item.amount, stripZeros = true).searchKey().contains(q) ||
                    formatAmountForInput(item.amount).searchKey().contains(q) ||
                    item.amount.roundToInt().toString().contains(q)

            val matchesFilter = when (activeFilter) {
                QuickFilter.ALL -> true
                QuickFilter.INCOME -> item.type == TransactionType.INCOME
                QuickFilter.EXPENSE -> item.type == TransactionType.EXPENSE
                QuickFilter.AI_SCANNED -> item.isAiScanned
                QuickFilter.RECURRING -> item.isRecurring
            }

            val isCustom = customCategories[item.categoryId]?.type == item.type
            val matchesCategory = when {
                selectedCustomId != null -> item.categoryId == selectedCustomId
                selectedCategory != null -> !isCustom && item.category == selectedCategory
                else -> true
            }

            matchesQuery && matchesFilter && matchesCategory
        }
    }

    val groupedByDay = remember(filteredTransactions) {
        filteredTransactions.groupBy { startOfDayMillis(it.timestampMillis) }
    }

    fun stepMonth(delta: Int) {
        selectedIds = emptySet()
        val (y, m) = shiftYearMonth(selectedYear, selectedMonth, delta)
        selectedYear = y
        selectedMonth = m
    }

    fun jumpToCurrentMonth() {
        selectedIds = emptySet()
        // Takvim ayı değil bütçe dönemi: başlangıç günü 15 iken 3'ünde bir önceki döneme gidilir.
        val (year, month) = yearMonthOf(System.currentTimeMillis())
        selectedYear = year
        selectedMonth = month
    }

    val isCurrentMonth = selectedYear == currentPeriod.first && selectedMonth == currentPeriod.second

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header_controls") {
                if (inSelectionMode) {
                    MultiSelectActionBar(
                        selectedCount = selectedIds.size,
                        onClearSelection = { selectedIds = emptySet() },
                        onDeleteSelected = {
                            onDeleteMultiple(selectedIds)
                            selectedIds = emptySet()
                        }
                    )
                } else {
                    MonthNavigatorBar(
                        title = formatMonthYearTitle(selectedYear, selectedMonth), subtitle = formatPeriodRange(selectedYear, selectedMonth),
                        isCurrentMonth = isCurrentMonth,
                        onPreviousMonth = { stepMonth(-1) },
                        onNextMonth = { stepMonth(1) },
                        onResetToday = { jumpToCurrentMonth() }
                    )
                }
            }

            item(key = "month_summary") {
                MonthlyFlowSummaryCard(
                    income = monthIncome,
                    expense = monthExpense,
                    net = monthNet
                )
            }

            item(key = "search_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TransactionSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        hasActiveCategory = chipLabel != null,
                        onCategoryFilterClick = { showCategoryDialog = true }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickFilter.entries.forEach { filter ->
                            val selected = activeFilter == filter
                            val chipBg = when {
                                !selected -> GoFlowsColors.card
                                filter == QuickFilter.INCOME -> GoFlowsColors.green
                                filter == QuickFilter.EXPENSE -> GoFlowsColors.red
                                else -> GoFlowsColors.cardActive
                            }
                            val borderColor = when {
                                !selected -> GoFlowsColors.divider
                                filter == QuickFilter.INCOME -> GoFlowsColors.green
                                filter == QuickFilter.EXPENSE -> GoFlowsColors.red
                                else -> GoFlowsColors.accent.copy(alpha = 0.55f)
                            }
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { activeFilter = filter },
                                shape = RoundedCornerShape(12.dp),
                                color = chipBg,
                                border = BorderStroke(1.dp, borderColor)
                            ) {
                                Text(
                                    text = filter.label,
                                    color = when {
                                        !selected -> GoFlowsColors.textSecondary
                                        // Gelir/gider seçiliyken zemin yeşil/kırmızıdır; "Tümü" seçiliyken kart rengindedir.
                                        filter == QuickFilter.INCOME || filter == QuickFilter.EXPENSE -> Color.White
                                        else -> GoFlowsColors.textPrimary
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }

                        if (chipLabel != null) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedCategory = null
                                        selectedCustomId = null
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = chipAccent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, chipAccent.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = chipLabel,
                                        color = GoFlowsColors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = txt(R.string.kategoriyi_kaldir),
                                        tint = GoFlowsColors.textPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (groupedByDay.isEmpty()) {
                item(key = "empty_transactions") {
                    EmptyTransactionsCard(
                        hasFilter = searchQuery.isNotBlank() || activeFilter != QuickFilter.ALL || chipLabel != null,
                        onClearFilters = {
                            searchQuery = ""
                            activeFilter = QuickFilter.ALL
                            selectedCategory = null
                            selectedCustomId = null
                        }
                    )
                }
            } else {
                groupedByDay.forEach { (dayStart, dayItems) ->
                    val dayIncome = dayItems.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
                    val dayExpense = dayItems.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                    val dayNet = dayIncome - dayExpense
                    val (dayPrimary, daySecondary) = formatDayGroupHeader(dayStart)

                    item(key = "day_header_$dayStart") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = dayPrimary,
                                    color = GoFlowsColors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "• $daySecondary",
                                    color = GoFlowsColors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                text = formatNetCurrency(dayNet),
                                color = when {
                                    dayNet > 0 -> GoFlowsColors.green.copy(alpha = 0.85f)
                                    dayNet < 0 -> GoFlowsColors.red.copy(alpha = 0.85f)
                                    else -> GoFlowsColors.textSecondary
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    items(
                        items = dayItems,
                        key = { it.id }
                    ) { tx ->
                        val isRowSelected = tx.id in selectedIds
                        SwipeableTransactionRow(
                            item = tx,
                            isSelected = isRowSelected,
                            inSelectionMode = inSelectionMode,
                            onTap = {
                                if (inSelectionMode) {
                                    selectedIds = if (isRowSelected) selectedIds - tx.id else selectedIds + tx.id
                                } else {
                                    onEditTransaction(tx)
                                }
                            },
                            onLongPress = {
                                selectedIds = if (isRowSelected) selectedIds - tx.id else selectedIds + tx.id
                            },
                            onSwipeDelete = { onDeleteTransaction(tx) },
                            onSwipeRepeat = { onRepeatTransaction(tx) }
                        )
                    }
                }
            }
        }

        if (showCategoryDialog) {
            CategoryPickerDialog(
                selectedCategory = selectedCategory.takeIf { selectedCustomId == null },
                onSelect = { cat ->
                    selectedCategory = cat
                    selectedCustomId = null
                    showCategoryDialog = false
                },
                customCategories = customCategories.values.sortedBy { it.sortOrder },
                selectedCustomId = selectedCustomId,
                onSelectCustom = { id ->
                    selectedCustomId = id
                    selectedCategory = null
                    showCategoryDialog = false
                },
                onDismiss = { showCategoryDialog = false }
            )
        }
    }
}

@Composable
internal fun MonthNavigatorBar(
    title: String,
    subtitle: String? = null,
    isCurrentMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetToday: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = GoFlowsColors.surface,
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPreviousMonth) {
                Icon(Icons.Default.ChevronLeft, contentDescription = txt(R.string.onceki_ay), tint = GoFlowsColors.textPrimary)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = GoFlowsColors.accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = title,
                        color = GoFlowsColors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    // Bütçe dönemi ayın 1'inde başlamıyorsa gerçek tarih aralığı gösterilir.
                    if (subtitle != null) {
                        Text(text = subtitle, color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isCurrentMonth) {
                    TextButton(
                        onClick = onResetToday,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(txt(R.string.bugun), color = GoFlowsColors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.Default.ChevronRight, contentDescription = txt(R.string.sonraki_ay), tint = GoFlowsColors.textPrimary)
                }
            }
        }
    }
}

@Composable
internal fun MultiSelectActionBar(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = GoFlowsColors.cardActive,
        border = BorderStroke(1.dp, GoFlowsColors.accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClearSelection) {
                    Icon(Icons.Default.Close, contentDescription = txt(R.string.secimi_iptal_et), tint = GoFlowsColors.textPrimary)
                }
                Text(
                    text = txtPlural(R.plurals.islem_secildi, selectedCount),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            FilledTonalButton(
                onClick = onDeleteSelected,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = GoFlowsColors.red.copy(alpha = 0.2f),
                    contentColor = GoFlowsColors.red
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(txt(R.string.toplu_sil), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
internal fun MonthlyFlowSummaryCard(
    income: Double,
    expense: Double,
    net: Double
) {
    val total = (income + expense).coerceAtLeast(1.0)
    val incomeRatio = (income / total).toFloat().coerceIn(0f, 1f)
    val animatedRatio by animateFloatAsState(
        targetValue = if (income + expense == 0.0) 0.5f else incomeRatio,
        animationSpec = tween(durationMillis = 320),
        label = "income_expense_bar_ratio"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.ArrowDownward,
                            contentDescription = null,
                            tint = GoFlowsColors.green,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(txt(R.string.gelir), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "+${formatCurrency(income)}",
                        color = GoFlowsColors.green,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.ArrowUpward,
                            contentDescription = null,
                            tint = GoFlowsColors.red,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(txt(R.string.gider), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "-${formatCurrency(expense)}",
                        color = GoFlowsColors.red,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val netColor = if (net >= 0.0) GoFlowsColors.green else GoFlowsColors.red
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = netColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, netColor.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(txt(R.string.net_akis), color = GoFlowsColors.textSecondary, fontSize = 10.sp)
                        Text(
                            text = formatNetCurrency(net),
                            color = netColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(GoFlowsColors.red.copy(alpha = 0.85f))
            ) {
                if (animatedRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedRatio)
                            .background(GoFlowsColors.green)
                    )
                }
            }
        }
    }
}

@Composable
internal fun TransactionSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    hasActiveCategory: Boolean,
    onCategoryFilterClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            placeholder = {
                Text(
                    txt(R.string.aciklama_kategori_veya_not),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = GoFlowsColors.textSecondary)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = txt(R.string.temizle), tint = GoFlowsColors.textSecondary)
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = GoFlowsColors.surface,
                unfocusedContainerColor = GoFlowsColors.surface,
                focusedBorderColor = GoFlowsColors.accent,
                unfocusedBorderColor = GoFlowsColors.divider,
                focusedTextColor = GoFlowsColors.textPrimary,
                unfocusedTextColor = GoFlowsColors.textPrimary,
                cursorColor = GoFlowsColors.accent
            )
        )

        Box {
            Surface(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onCategoryFilterClick),
                shape = RoundedCornerShape(14.dp),
                color = if (hasActiveCategory) GoFlowsColors.cardActive else GoFlowsColors.surface,
                border = BorderStroke(
                    1.dp,
                    if (hasActiveCategory) GoFlowsColors.accent else GoFlowsColors.divider
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = txt(R.string.kategori_filtresi),
                        tint = if (hasActiveCategory) GoFlowsColors.accent else GoFlowsColors.textPrimary
                    )
                }
            }
            if (hasActiveCategory) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-4).dp, y = 4.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(GoFlowsColors.accent)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SwipeableTransactionRow(
    item: TransactionItem,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onSwipeDelete: () -> Unit,
    onSwipeRepeat: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState()

    LaunchedEffect(dismissState.currentValue) {
        when (dismissState.currentValue) {
            SwipeToDismissBoxValue.EndToStart -> {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onSwipeDelete()
            }
            SwipeToDismissBoxValue.StartToEnd -> {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSwipeRepeat()
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !inSelectionMode,
        enableDismissFromEndToStart = !inSelectionMode,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                targetValue = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> GoFlowsColors.accent.copy(alpha = 0.25f)
                    SwipeToDismissBoxValue.EndToStart -> GoFlowsColors.red.copy(alpha = 0.28f)
                    else -> Color.Transparent
                },
                label = "swipe_bg_color"
            )
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = GoFlowsColors.accent)
                        Spacer(Modifier.width(8.dp))
                        Text(txt(R.string.tekrarla), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(txt(R.string.sil), color = GoFlowsColors.red, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = GoFlowsColors.red)
                    }
                }
            }
        }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClick = onTap,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPress()
                    }
                ),
            shape = RoundedCornerShape(16.dp),
            color = if (isSelected) GoFlowsColors.cardActive else GoFlowsColors.card,
            border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) GoFlowsColors.accent else GoFlowsColors.divider
            )
        ) {
            // Özel kategorilerin kaydı arayüzde "Diğer"e düşer; satırda gerçek ad, simge ve renk gösterilir.
            val customCategory = LocalCategoryEntities.current[item.categoryId]
            val rowLabel = customCategory?.nameKey ?: item.category.label
            val rowIcon = customCategory?.let { subCategoryIcon(it.iconName) } ?: item.category.icon
            val rowAccent = customCategory?.let {
                runCatching { Color(android.graphics.Color.parseColor(it.colorHex)) }.getOrNull()
            } ?: item.category.accentColor
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            if (isSelected) GoFlowsColors.accent
                            else rowAccent.copy(alpha = 0.14f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.Check else rowIcon,
                        contentDescription = rowLabel,
                        tint = if (isSelected) GoFlowsColors.onAccent else rowAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                val accountsById = LocalAccounts.current
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (item.type == TransactionType.TRANSFER) transferRouteLabel(item, accountsById) else item.displayTitle(),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$rowLabel • ${formatTimeHHmm(item.timestampMillis)}",
                            color = GoFlowsColors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                        if (item.isAiScanned) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = txt(R.string.ai_fatura_ile_eklendi),
                                tint = GoFlowsColors.accent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        if (item.isRecurring) {
                            Spacer(Modifier.width(5.dp))
                            Icon(
                                Icons.Default.Repeat,
                                contentDescription = txt(R.string.sabit_islem),
                                tint = GoFlowsColors.blue,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        if (item.note.isNotBlank()) {
                            Spacer(Modifier.width(5.dp))
                            Icon(
                                Icons.AutoMirrored.Filled.Notes,
                                contentDescription = txt(R.string.not_mevcut),
                                tint = GoFlowsColors.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    // Kayıt hangi para birimiyle girildiyse o tutar öne çıkar; ana birim karşılığı altta.
                    Text(
                        text = signedAmountText(item),
                        color = amountColorOf(item.type),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    val detail = if (item.type == TransactionType.TRANSFER) {
                        transferReceivedLabel(item, accountsById)
                    } else {
                        // Birden fazla hesap varsa kaydın hesabı da gösterilir.
                        val accountLabel = accountsById[item.accountId]
                            ?.takeIf { accountsById.values.count { !it.isArchived } > 1 }
                            ?.displayName
                        val method = listOfNotNull(accountLabel, item.paymentMethod.label).joinToString(" · ")
                        if (item.originalAmount != null) "≈ ${formatCurrency(item.amount)} · $method" else method
                    }
                    if (detail.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = detail,
                            color = GoFlowsColors.textSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmptyTransactionsCard(
    hasFilter: Boolean,
    onClearFilters: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        border = BorderStroke(1.dp, GoFlowsColors.divider)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(GoFlowsColors.cardActive),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = GoFlowsColors.accent,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (hasFilter) txt(R.string.filtreye_uygun_islem_bulunamadi) else txt(R.string.bu_donemde_henuz_islem),
                color = GoFlowsColors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (hasFilter) {
                    txt(R.string.arama_kelimesini_veya_secili)
                } else {
                    txt(R.string.genel_bakis_ekranindaki_gelir)
                },
                color = GoFlowsColors.textSecondary,
                fontSize = 12.sp
            )
            if (hasFilter) {
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onClearFilters,
                    border = BorderStroke(1.dp, GoFlowsColors.accent),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(txt(R.string.filtreleri_temizle), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun CategoryPickerDialog(
    selectedCategory: TransactionCategory?,
    onSelect: (TransactionCategory?) -> Unit,
    onDismiss: () -> Unit,
    customCategories: List<com.gokhan.goflows.data.local.entity.CategoryEntity> = emptyList(),
    selectedCustomId: String? = null,
    onSelectCustom: (String) -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        titleContentColor = GoFlowsColors.textPrimary,
        title = { Text(txt(R.string.kategoriye_gore_filtrele), fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(null) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedCategory == null && selectedCustomId == null) GoFlowsColors.cardActive else GoFlowsColors.card
                ) {
                    Text(
                        txt(R.string.tum_kategoriler),
                        color = GoFlowsColors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                TransactionCategory.entries.filter { it != TransactionCategory.TRANSFER }.forEach { cat ->
                    val active = selectedCategory == cat
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(cat) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) cat.accentColor.copy(alpha = 0.22f) else GoFlowsColors.card
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(cat.icon, contentDescription = null, tint = cat.accentColor, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(cat.label, color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                // Kullanıcının eklediği kategoriler: kendi adı, simgesi ve rengiyle.
                customCategories.forEach { custom ->
                    val accent = runCatching { Color(android.graphics.Color.parseColor(custom.colorHex)) }
                        .getOrNull() ?: GoFlowsColors.accent
                    val active = selectedCustomId == custom.id
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectCustom(custom.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) accent.copy(alpha = 0.22f) else GoFlowsColors.card
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(subCategoryIcon(custom.iconName), contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(custom.nameKey, color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.kapat), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
            }
        }
    )
}

// -----------------------------------------------------------------------------
// İŞLEM EKLEME / DÜZENLEME BOTTOM SHEET
// -----------------------------------------------------------------------------
