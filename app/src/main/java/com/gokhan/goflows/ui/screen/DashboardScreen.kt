package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import com.gokhan.goflows.data.reminders.UpcomingPayments
import com.gokhan.goflows.data.family.FamilyModels
import com.gokhan.goflows.data.model.TransactionType
import kotlin.math.roundToInt
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.txtPlural

internal fun rowRangeOf(cards: List<DashboardCardItem>, index: Int): IntRange {
    var start = 0
    while (start < cards.size) {
        val isPair = !cards[start].isExpanded && cards.getOrNull(start + 1)?.isExpanded == false
        val end = if (isPair) start + 1 else start
        if (index <= end) return start..end
        start = end + 1
    }
    return index..index
}

internal fun moveCard(cards: List<DashboardCardItem>, fromId: String, toId: String): List<DashboardCardItem> {
    val from = cards.indexOfFirst { it.type.id == fromId }
    val to = cards.indexOfFirst { it.type.id == toId }
    if (from < 0 || to < 0 || from == to) return cards

    val moving = cards[from]
    val target = cards[to]
    val result = cards.toMutableList()

    if (moving.isExpanded == target.isExpanded) {
        result[from] = target
        result[to] = moving
    } else if (!moving.isExpanded && from < to) {
        result.removeAt(to)
        result.add(rowRangeOf(cards, from).first, target)
    } else {
        val insertAt = when {
            !moving.isExpanded -> to
            from < to -> rowRangeOf(cards, to).last
            else -> rowRangeOf(cards, to).first
        }
        result.removeAt(from)
        result.add(insertAt, moving)
    }
    return result
}

internal fun fillGaps(cards: List<DashboardCardItem>): List<DashboardCardItem> {
    val remaining = cards.toMutableList()
    val result = mutableListOf<DashboardCardItem>()
    var halfRowOpen = false

    while (remaining.isNotEmpty()) {
        val partner = if (halfRowOpen) remaining.indexOfFirst { !it.isExpanded } else -1
        val next = remaining.removeAt(if (partner >= 0) partner else 0)
        result.add(next)
        halfRowOpen = !next.isExpanded && !halfRowOpen
    }
    return result
}

internal val DashboardCardsSaver = listSaver<List<DashboardCardItem>, String>(
    save = { cards -> cards.map { "${it.type.name},${it.isExpanded},${it.isVisible}" } },
    restore = { saved ->
        saved.map {
            val (name, expanded, visible) = it.split(",")
            DashboardCardItem(DashboardCardType.valueOf(name), expanded.toBoolean(), visible.toBoolean())
        }
    }
)

// -----------------------------------------------------------------------------
// ANA EKRAN
// -----------------------------------------------------------------------------

@Composable
fun GenelBakisContent(
    cards: List<DashboardCardItem>,
    transactions: List<TransactionItem>,
    unconvertedCount: Int,
    categoryLimits: Map<TransactionCategory, Double>,
    savingsCurrent: Double,
    savingsTarget: Double,
    savingsContributions: List<SavingsContribution>,
    upcomingHorizonDays: Int,
    onToggleExpand: (String) -> Unit,
    onHideCard: (String) -> Unit,
    onReorderVisibleCards: (List<DashboardCardItem>) -> Unit,
    onSeeAllTransactionsClick: () -> Unit,
    onBudgetCardClick: () -> Unit,
    // Son işlemler kartında bir satıra dokununca o işlemin düzenleyicisi açılır (transferse transfer düzenleyici).
    onTransactionClick: (TransactionItem) -> Unit = {},
    accountsTotal: Double = 0.0,
    accountsTotalApproximate: Boolean = false,
    accountCount: Int = 0,
    onAccountsCardClick: () -> Unit = {},
    portfolio: PortfolioSummary? = null,
    onInvestmentsCardClick: () -> Unit = {},
    family: FamilyCardSummary? = null,
    onFamilyCardClick: () -> Unit = {},
    // Özet kartlarına dokununca ilgili sekme/bölüm açılır.
    onSavingsCardClick: () -> Unit = {},
    onPaymentsCardClick: () -> Unit = {},
    onLimitsCardClick: () -> Unit = {},
    onCardsCardClick: () -> Unit = {},
    // "Ürünler" kartı (MARKET_PRICES): henüz etkin değil, soluk ve "Yakında" görünür; dokunma bir şey açmaz.
    market: MarketCardSummary? = null,
    onMarketCardClick: () -> Unit = {}
) {
    val visibleCards = cards.filter { it.isVisible }
    val visibleIds = visibleCards.map { it.type.id }
    val latestCards by rememberUpdatedState(visibleCards)

    val currentYm = yearMonthOf(System.currentTimeMillis())
    // currentYm de anahtardır: uygulama ay dönümünde açık kalırsa kartlar yeni aya geçer.
    val currentMonthTransactions = remember(transactions.toList(), currentYm) {
        transactions.filter { yearMonthOf(it.timestampMillis) == currentYm }
    }
    // Kartlar ve harcama önerisi Bütçe ekranıyla aynı hesaptan beslenir.
    val snapshot = remember(transactions.toList(), savingsContributions.toList(), currentYm) {
        computeMonthBudgetSnapshot(transactions, savingsContributions, currentYm.first, currentYm.second)
    }
    // Ayarlar → Üst Ödeme Halkaları: kaç gün içindeki ödemelerin "yaklaşan" sayılacağı.
    val upcoming = remember(transactions.toList(), upcomingHorizonDays) {
        UpcomingPayments.compute(transactions.toRecurringRecords(), upcomingHorizonDays, budgetStartDay = BudgetPeriod.startDay)
    }
    val figures = remember(currentMonthTransactions, snapshot, upcoming, categoryLimits, savingsCurrent, savingsTarget, accountsTotal, accountsTotalApproximate, accountCount, portfolio, family, market) {
        val monthExpenses = currentMonthTransactions.filter { it.type == TransactionType.EXPENSE }
        val trackedSpent = monthExpenses.filter { !it.isCustomCategory && it.category in categoryLimits }.sumOf { it.amount }
        DashboardFigures(
            monthlyIncome = snapshot.income,
            monthlyExpense = snapshot.fixedExpense + snapshot.variableExpense,
            availableToSpend = snapshot.safeToSpend,
            hasCategoryLimits = categoryLimits.isNotEmpty(),
            remainingCategoryBudget = (categoryLimits.values.sum() - trackedSpent).coerceAtLeast(0.0),
            savingsCurrent = savingsCurrent,
            savingsTarget = savingsTarget,
            upcomingPaymentsTotal = upcoming.sumOf { it.amount },
            upcomingPaymentsCount = upcoming.size,
            upcomingHorizonDays = upcomingHorizonDays,
            creditCardSpending = monthExpenses
                .filter { it.paymentMethod == PaymentMethod.CREDIT_CARD }
                .sumOf { it.amount },
            accountsTotal = accountsTotal,
            accountsTotalApproximate = accountsTotalApproximate,
            accountCount = accountCount,
            portfolio = portfolio,
            family = family,
            market = market
        )
    }

    val gridState = rememberLazyGridState()
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    var containerOrigin by remember { mutableStateOf(Offset.Zero) }

    var selectedId by remember { mutableStateOf<String?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dropTargetId by remember { mutableStateOf<String?>(null) }

    var startSlot by remember { mutableStateOf(Rect.Zero) }
    var grabPoint by remember { mutableStateOf(Offset.Zero) }
    var dragDelta by remember { mutableStateOf(Offset.Zero) }

    var dragInitialCards by remember { mutableStateOf<List<DashboardCardItem>?>(null) }
    var lastSwapTimeMs by remember { mutableLongStateOf(0L) }

    fun slotOf(cardId: String): Rect? =
        gridState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == cardId }
            ?.let { Rect(it.offset.toOffset(), it.size.toSize()) }

    fun resetDrag() {
        draggingId = null
        dropTargetId = null
        dragDelta = Offset.Zero
        dragInitialCards = null
    }

    LaunchedEffect(visibleIds) {
        if (selectedId !in visibleIds) selectedId = null
    }

    BackHandler(enabled = selectedId != null) {
        selectedId = null
        resetDrag()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { containerOrigin = it.positionInRoot() }
    ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        selectedId = null
                        resetDrag()
                    })
                },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 90.dp)
        ) {
            if (unconvertedCount > 0) {
                item(key = "rates_warning", span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(GoFlowsColors.orange.copy(alpha = 0.14f))
                            .border(1.dp, GoFlowsColors.orange.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = GoFlowsColors.orange, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            txtPlural(R.plurals.doviz_kuru_alinamadi_farkli, unconvertedCount),
                            color = GoFlowsColors.textPrimary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            item(key = "spending_suggestion", span = { GridItemSpan(maxLineSpan) }) {
                SpendingSuggestionPagerCard(snapshot, transactions, savingsTarget, savingsCurrent)
            }

            items(
                items = visibleCards,
                key = { card: DashboardCardItem -> card.type.id },
                span = { card: DashboardCardItem ->
                    GridItemSpan(if (card.isExpanded) maxLineSpan else 1)
                }
            ) { card: DashboardCardItem ->
                val id = card.type.id
                val isDragging = draggingId == id

                DisposableEffect(id) {
                    onDispose {
                        cardBounds.remove(id)
                        if (draggingId == id) resetDrag()
                    }
                }

                Box(
                    modifier = (if (isDragging) Modifier else Modifier.animateItem(
                        fadeInSpec = null,
                        fadeOutSpec = null,
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ))
                        .zIndex(if (isDragging) 12f else 0f)
                        .onGloballyPositioned {
                            cardBounds[id] = Rect(it.positionInRoot(), it.size.toSize())
                        }
                ) {
                    InteractiveDashboardCard(
                        card = card,
                        figures = figures,
                        isSelected = selectedId == id,
                        isDragging = isDragging,
                        isDropTarget = dropTargetId == id,
                        dragOffset = {
                            slotOf(id)?.let { startSlot.topLeft + dragDelta - it.topLeft } ?: Offset.Zero
                        },
                        onDragStarted = { touch ->
                            slotOf(id)?.let { slot ->
                                selectedId = id
                                draggingId = id
                                dropTargetId = null
                                startSlot = slot
                                grabPoint = slot.topLeft + touch
                                dragDelta = Offset.Zero
                                dragInitialCards = latestCards
                            }
                        },
                        onDragDelta = { delta ->
                            if (draggingId == id) {
                                dragDelta += if (card.isExpanded) Offset(0f, delta.y) else delta

                                val finger = grabPoint + dragDelta
                                val current = latestCards
                                val hitId = current
                                    .map { it.type.id }
                                    .firstOrNull { it != id && slotOf(it)?.contains(finger) == true }

                                dropTargetId = hitId

                                val updated = when {
                                    startSlot.contains(finger) -> dragInitialCards ?: current
                                    hitId != null -> fillGaps(moveCard(current, id, hitId))
                                    else -> current
                                }

                                val now = System.currentTimeMillis()
                                if (updated != current && now - lastSwapTimeMs > 160L) {
                                    gridState.requestScrollToItem(
                                        gridState.firstVisibleItemIndex,
                                        gridState.firstVisibleItemScrollOffset
                                    )
                                    onReorderVisibleCards(updated)
                                    lastSwapTimeMs = now
                                    dropTargetId = null
                                }
                            }
                        },
                        onDragEnd = { resetDrag() },
                        onDragCancel = {
                            dragInitialCards?.let { onReorderVisibleCards(it) }
                            resetDrag()
                        },
                        onRemoveClick = {
                            if (selectedId == id) selectedId = null
                            resetDrag()
                            onHideCard(id)
                        },
                        onTap = {
                            if (selectedId != null) {
                                // Düzenleme modunda karta dokunmak (seçili kart dahil) modu kapatır;
                                // kartın açtığı ekrana gidilmez. Kaldırma rozeti ve Büyüt/Küçült ayrı
                                // dokunma alanlarıdır, onlar etkilenmez.
                                selectedId = null
                                resetDrag()
                            } else when (card.type) {
                                DashboardCardType.BUDGET -> onBudgetCardClick()
                                DashboardCardType.ACCOUNTS -> onAccountsCardClick()
                                DashboardCardType.INVESTMENTS -> onInvestmentsCardClick()
                                DashboardCardType.FAMILY -> onFamilyCardClick()
                                DashboardCardType.SAVINGS, DashboardCardType.GOALS -> onSavingsCardClick()
                                DashboardCardType.PAYMENTS -> onPaymentsCardClick()
                                DashboardCardType.LIMITS -> onLimitsCardClick()
                                DashboardCardType.CARDS -> onCardsCardClick()
                                // Ürünler kartı henüz etkin değil ("Yakında"): dokununca bir şey açılmaz.
                                DashboardCardType.MARKET_PRICES -> Unit
                            }
                        }
                    )
                }
            }

            item(key = "bottom_transactions", span = { GridItemSpan(maxLineSpan) }) {
                RecentTransactionsCard(
                    recentItems = transactions.sortedByDescending { it.timestampMillis }.take(3),
                    onSeeAllClick = onSeeAllTransactionsClick,
                    onItemClick = { item ->
                        // Kart düzenleme modundayken dokunmak yalnızca modu kapatır (kartlardaki gibi).
                        if (selectedId != null) {
                            selectedId = null
                            resetDrag()
                        } else {
                            onTransactionClick(item)
                        }
                    }
                )
            }
        }

        val selectedCard = visibleCards.firstOrNull { it.type.id == selectedId }
        if (selectedCard != null && draggingId == null) {
            val id = selectedCard.type.id
            EditSizePopup(
                isExpanded = selectedCard.isExpanded,
                anchor = { cardBounds[id]?.translate(-containerOrigin) },
                onToggleSize = {
                    selectedId = null
                    resetDrag()
                    onToggleExpand(id)
                }
            )
        }
    }
}

// -----------------------------------------------------------------------------
// ETKİLEŞİMLİ KART - UZUN BAS, KALDIRMA ROZETİ VE 120HZ SÜRÜKLE
// -----------------------------------------------------------------------------

@Composable
fun InteractiveDashboardCard(
    card: DashboardCardItem,
    figures: DashboardFigures,
    isSelected: Boolean,
    isDragging: Boolean,
    isDropTarget: Boolean,
    dragOffset: () -> Offset,
    onDragStarted: (Offset) -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onRemoveClick: () -> Unit,
    onTap: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val currentOnDragStarted by rememberUpdatedState(onDragStarted)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    val currentOnRemoveClick by rememberUpdatedState(onRemoveClick)
    val currentOnTap by rememberUpdatedState(onTap)

    val scale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.03f
            isSelected -> 0.90f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "dashboard_card_scale_120hz"
    )
    val cardHeight by animateDpAsState(
        // Bütçe kartı net akış ve kullanılabilir tutar için daha uzundur (186 dp'de son satır kesiliyordu).
        targetValue = when {
            card.isExpanded && card.type == DashboardCardType.BUDGET -> 172.dp
            card.type == DashboardCardType.BUDGET -> 136.dp
            card.isExpanded -> 142.dp
            else -> 120.dp
        },
        animationSpec = tween(durationMillis = 280),
        label = "dashboard_card_height_120hz"
    )
    val cardShape = RoundedCornerShape(20.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val offset = if (isDragging) dragOffset() else Offset.Zero
                translationX = offset.x
                translationY = offset.y
                scaleX = scale
                scaleY = scale
                shadowElevation = when {
                    isDragging -> 28.dp.toPx()
                    isSelected -> 12.dp.toPx()
                    else -> 0f
                }
                shape = cardShape
                clip = false
            }
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .pointerInput(card.type.id) {
                    detectTapGestures(onTap = { currentOnTap() })
                }
                .pointerInput(card.type.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { touch ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnDragStarted(touch)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            currentOnDragDelta(dragAmount)
                        },
                        onDragEnd = { currentOnDragEnd() },
                        onDragCancel = { currentOnDragCancel() }
                    )
                },
            shape = cardShape,
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = if (isDropTarget) BorderStroke(2.dp, GoFlowsColors.accent) else null,
            colors = CardDefaults.cardColors(
                containerColor = when {
                    isDragging -> GoFlowsColors.cardActive
                    isSelected -> GoFlowsColors.cardActive
                    else -> GoFlowsColors.card
                }
            )
        ) {
            DashboardCardBody(card = card, figures = figures)
        }

        if (isSelected || isDragging) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = (-6).dp)
                    .size(26.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(GoFlowsColors.card)
                    .border(1.dp, GoFlowsColors.divider, CircleShape)
                    .clickable { currentOnRemoveClick() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(GoFlowsColors.red)
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// BOYUT POPUP'I - YALNIZCA BÜYÜT / KÜÇÜLT
// -----------------------------------------------------------------------------

@Composable
internal fun EditSizePopup(
    isExpanded: Boolean,
    anchor: () -> Rect?,
    onToggleSize: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .layout { measurable, constraints ->
                val toolbar = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val gap = 8.dp.roundToPx()
                layout(constraints.maxWidth, constraints.maxHeight) {
                    anchor()?.let { card ->
                        val maxX = (constraints.maxWidth - toolbar.width - gap).coerceAtLeast(gap)
                        val maxY = (constraints.maxHeight - toolbar.height).coerceAtLeast(0)
                        val x = (card.center.x - toolbar.width / 2f).roundToInt().coerceIn(gap, maxX)
                        val above = card.top.roundToInt() - toolbar.height - gap
                        val y = if (above >= 0) above else card.bottom.roundToInt() + gap
                        toolbar.place(x, y.coerceIn(0, maxY))
                    }
                }
            }
            .shadow(8.dp, shape)
            .clip(shape)
            .background(GoFlowsColors.accent)
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .pointerInput(Unit) { detectTapGestures { } }
            .clickable(onClick = onToggleSize)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isExpanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
            contentDescription = if (isExpanded) txt(R.string.kucult) else txt(R.string.buyut),
            tint = GoFlowsColors.onAccent,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (isExpanded) txt(R.string.kucult) else txt(R.string.buyut),
            color = GoFlowsColors.onAccent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// -----------------------------------------------------------------------------
// KART İÇERİKLERİ
// -----------------------------------------------------------------------------

/** Genel Bakış kartlarında gösterilen, kullanıcının gerçek verisinden hesaplanan değerler. */
data class DashboardFigures(
    val monthlyIncome: Double,
    val monthlyExpense: Double,
    /** Gelir − giderler − ödenmemiş tekrarlayan ödemeler − bu ayki birikim (Bütçe ekranındaki harcanabilir tutar). */
    val availableToSpend: Double = 0.0,
    val hasCategoryLimits: Boolean,
    val remainingCategoryBudget: Double,
    val savingsCurrent: Double,
    val savingsTarget: Double,
    val upcomingPaymentsTotal: Double,
    val upcomingPaymentsCount: Int,
    val upcomingHorizonDays: Int = 7,
    val creditCardSpending: Double,
    val accountsTotal: Double = 0.0,
    val accountsTotalApproximate: Boolean = false,
    val accountCount: Int = 0,
    val portfolio: PortfolioSummary? = null,
    val family: FamilyCardSummary? = null,
    val market: MarketCardSummary? = null
) {
    val savingsPercent: Int?
        get() = if (savingsTarget > 0.0) ((savingsCurrent / savingsTarget) * 100).roundToInt() else null
}

@Composable
internal fun DashboardCardBody(card: DashboardCardItem, figures: DashboardFigures) {
    val savingsPercent = figures.savingsPercent
    when (card.type) {
        DashboardCardType.BUDGET -> BudgetCardContent(card.isExpanded, figures.monthlyIncome, figures.monthlyExpense, figures.availableToSpend)
        DashboardCardType.SAVINGS -> CompactCardContent(
            txt(R.string.birikim),
            formatCurrency(figures.savingsCurrent),
            if (savingsPercent != null) txt(R.string.hedef, savingsPercent) else txt(R.string.hedef_belirlenmedi_2),
            GoFlowsColors.green
        )
        DashboardCardType.PAYMENTS -> CompactCardContent(
            txt(R.string.odemeler),
            formatCurrency(figures.upcomingPaymentsTotal),
            if (figures.upcomingPaymentsCount > 0) {
                txt(R.string.odeme_gun_icinde, txtPlural(R.plurals.payment_count, figures.upcomingPaymentsCount), txtPlural(R.plurals.within_days, figures.upcomingHorizonDays))
            } else {
                txtPlural(R.plurals.gun_icinde_odeme_yok, figures.upcomingHorizonDays)
            },
            GoFlowsColors.orange
        )
        DashboardCardType.ACCOUNTS -> CompactCardContent(
            txt(R.string.acc_title),
            (if (figures.accountsTotalApproximate) "≈ " else "") +
                formatSignedBalance(figures.accountsTotal, CurrencyPreference.main),
            accountCountLabel(figures.accountCount),
            GoFlowsColors.blue
        )
        DashboardCardType.INVESTMENTS -> {
            val portfolio = figures.portfolio
            CompactCardContent(
                txt(R.string.inv_title),
                (if (portfolio?.approximate == true) "≈ " else "") + formatCurrency(portfolio?.total ?: 0.0),
                portfolio?.takeIf { it.count > 0 }?.let { txtPlural(R.plurals.inv_count, it.count) } ?: txt(R.string.inv_card_empty),
                GoldAccent
            )
        }
        DashboardCardType.FAMILY -> {
            val family = figures.family
            CompactCardContent(
                txt(R.string.fam_title),
                if (family != null) formatCurrency(family.expense, currency = family.currency) else "—",
                if (family != null) {
                    "${family.name} · ${txt(R.string.fam_members_count, family.memberCount, FamilyModels.MAX_MEMBERS)}"
                } else {
                    txt(R.string.fam_card_empty)
                },
                themed(dark = Color(0xFFE29AAE), light = Color(0xFFB04A68))
            )
        }
        DashboardCardType.CARDS -> CompactCardContent(
            txt(R.string.kartlarim),
            formatCurrency(figures.creditCardSpending),
            txt(R.string.bu_ay_kredi_kartiyla_2),
            GoFlowsColors.green
        )
        DashboardCardType.LIMITS -> CompactCardContent(
            txt(R.string.kategori_limitleri),
            if (figures.hasCategoryLimits) formatCurrency(figures.remainingCategoryBudget) else "—",
            if (figures.hasCategoryLimits) txt(R.string.kalan_kategori_butcesi) else txt(R.string.limit_tanimlanmadi),
            GoFlowsColors.orange
        )
        DashboardCardType.GOALS -> CompactCardContent(
            txt(R.string.finansal_hedefler),
            if (savingsPercent != null) formatPercent(savingsPercent) else "—",
            if (savingsPercent != null) txt(R.string.birikim_hedefi, formatCurrency(figures.savingsTarget, showDecimals = false)) else txt(R.string.hedef_belirlenmedi_2),
            GoFlowsColors.green
        )
        DashboardCardType.MARKET_PRICES -> MarketPricesCardContent(card.isExpanded, figures.market)
    }
}

@Composable
internal fun BudgetCardContent(
    isExpanded: Boolean,
    monthlyIncome: Double,
    monthlyExpense: Double,
    availableToSpend: Double
) {
    // Net akış: bu ayın geliri eksi gideri.
    val net = monthlyIncome - monthlyExpense
    val netColor = if (net < 0.0) GoFlowsColors.red else GoFlowsColors.green
    val availableColor = if (availableToSpend < 0.0) GoFlowsColors.red else GoFlowsColors.textPrimary
    Column(
        Modifier.fillMaxSize().padding(if (isExpanded) 16.dp else 14.dp),
        // Geniş kartta başlık, net akış ve tutarlar birlikte ortalanır.
        verticalArrangement = if (isExpanded) {
            Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        } else {
            Arrangement.SpaceBetween
        }
    ) {
        Text(
            txt(R.string.butce),
            color = GoFlowsColors.textPrimary,
            fontSize = if (isExpanded) 17.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(if (isExpanded) Alignment.CenterHorizontally else Alignment.Start)
        )
        if (isExpanded) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(txt(R.string.net_akis), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                Text(
                    formatSignedBalance(net, CurrencyPreference.main),
                    color = netColor,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column {
                    Text(txt(R.string.gelir), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                    Text(formatCurrency(monthlyIncome), color = GoFlowsColors.green, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(txt(R.string.gider), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                    Text(formatCurrency(monthlyExpense), color = GoFlowsColors.red, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            TransactionMiniRow(txt(R.string.net_akis), formatSignedBalance(net, CurrencyPreference.main), netColor)
            TransactionMiniRow(txt(R.string.gelir), formatCurrency(monthlyIncome), GoFlowsColors.green)
            TransactionMiniRow(txt(R.string.gider), formatCurrency(monthlyExpense), GoFlowsColors.red)
            TransactionMiniRow(txt(R.string.kullanilabilir), formatSignedBalance(availableToSpend, CurrencyPreference.main), availableColor)
        }
    }
}

@Composable
internal fun CompactCardContent(title: String, value: String, subtitle: String, valueColor: Color) {
    Column(
        Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = valueColor, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1)
        // Uzun dillerde (Almanca, Japonca) alt yazı iki satıra sığsın diye satır aralığı sıkı tutulur.
        Text(subtitle, color = GoFlowsColors.textSecondary, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// -----------------------------------------------------------------------------
// SON İŞLEMLER
// -----------------------------------------------------------------------------

@Composable
fun RecentTransactionsCard(
    recentItems: List<TransactionItem>,
    onSeeAllClick: () -> Unit,
    onItemClick: (TransactionItem) -> Unit = {}
) {
    // Kart tam genişlikte ve içeriği kadar yüksektir; işlemler başlığın hemen altında listelenir.
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(txt(R.string.son_islemler), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    text = txt(R.string.tumu_2),
                    color = GoFlowsColors.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onSeeAllClick)
                )
            }

            if (recentItems.isEmpty()) {
                Text(txt(R.string.henuz_islem_kaydi_bulunmuyor), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
            } else {
                val accountsById = LocalAccounts.current
                recentItems.forEach { item ->
                    TransactionMiniRow(
                        title = if (item.type == TransactionType.TRANSFER) transferRouteLabel(item, accountsById) else item.displayTitle(),
                        amount = signedAmountText(item),
                        color = amountColorOf(item.type),
                        onClick = { onItemClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun TransactionMiniRow(title: String, amount: String, color: Color, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            // Yalnızca dokunulabilir satırlar (Son işlemler) tıklanır; Bütçe kartı satırları aynen kalır.
            .then(
                if (onClick != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 2.dp)
                else Modifier
            ),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            color = GoFlowsColors.textPrimary.copy(alpha = 0.82f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(amount, color = color, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    }
}

// -----------------------------------------------------------------------------
// KART YÖNETİM PANELİ
// -----------------------------------------------------------------------------

/**
 * Kart yönetim sayfasında sürükleyerek sıralama: [from] konumundaki kartı [to] konumuna taşır.
 * Yalnızca görünen kartlar (listenin başındaki görünür blok) kendi aralarında yer değiştirir;
 * gizli kartlar ve sınır dışı konumlar için liste aynen döner.
 */
internal fun moveVisibleCardAt(cards: List<DashboardCardItem>, from: Int, to: Int): List<DashboardCardItem> {
    val visibleCount = cards.indexOfFirst { !it.isVisible }.let { if (it < 0) cards.size else it }
    if (from == to || from !in 0 until visibleCount || to !in 0 until visibleCount) return cards
    val result = cards.toMutableList()
    result.add(to, result.removeAt(from))
    return result
}

@Composable
fun CardManagerSheetContent(
    cards: List<DashboardCardItem>,
    onToggleVisibility: (String) -> Unit,
    // Sürükleme bırakılınca yeni sıra (görünenler önce, gizliler sonra) bildirilir.
    onReorder: (List<DashboardCardItem>) -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    val latestCards by rememberUpdatedState(cards)
    val currentOnReorder by rememberUpdatedState(onReorder)

    // Sürükleme sürerken yerel sıra tutulur; bırakılınca bir kez kaydedilir (kayıt fillGaps uygular).
    var dragOrder by remember { mutableStateOf<List<DashboardCardItem>?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val rowHeights = remember { mutableStateMapOf<String, Int>() }

    fun finishDrag() {
        dragOrder?.let { order -> if (order != latestCards) currentOnReorder(order) }
        dragOrder = null
        draggingId = null
        dragOffset = 0f
    }

    // Sırayı Genel Bakış'taki sırayla göster: önce görünen kartlar (sürüklenebilir), sonra gizliler.
    val shown = dragOrder ?: (cards.filter { it.isVisible } + cards.filterNot { it.isVisible })

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(txt(R.string.ana_ekran_kartlarini_yonet), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = GoFlowsColors.textPrimary)
        Spacer(Modifier.height(5.dp))
        Text(
            txt(R.string.gorunmesini_istedigin_kartlari),
            fontSize = 13.sp,
            color = GoFlowsColors.textSecondary
        )
        Spacer(Modifier.height(16.dp))

        shown.forEach { item ->
            val id = item.type.id
            val isDragging = draggingId == id
            key(id) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged { rowHeights[id] = it.height }
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragging) dragOffset else 0f }
                        .background(
                            if (isDragging) GoFlowsColors.cardActive else Color.Transparent,
                            RoundedCornerShape(12.dp)
                        )
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Sürükleme tutamacı yalnızca görünen kartlarda; gizli kartın Genel Bakış'ta yeri yoktur.
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 40.dp)
                                .then(
                                    if (item.isVisible) Modifier.pointerInput(id) {
                                        detectDragGestures(
                                            onDragStart = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val current = latestCards
                                                dragOrder = current.filter { it.isVisible } + current.filterNot { it.isVisible }
                                                draggingId = id
                                                dragOffset = 0f
                                            },
                                            onDrag = drag@{ change, amount ->
                                                change.consume()
                                                val order = dragOrder ?: return@drag
                                                dragOffset += amount.y
                                                val index = order.indexOfFirst { it.type.id == id }
                                                if (index < 0) return@drag
                                                if (dragOffset > 0f) {
                                                    val next = order.getOrNull(index + 1)
                                                    val height = next?.let { rowHeights[it.type.id] } ?: 0
                                                    if (next != null && next.isVisible && height > 0 && dragOffset > height / 2f) {
                                                        dragOrder = moveVisibleCardAt(order, index, index + 1)
                                                        dragOffset -= height
                                                    }
                                                } else if (dragOffset < 0f) {
                                                    val previous = order.getOrNull(index - 1)
                                                    val height = previous?.let { rowHeights[it.type.id] } ?: 0
                                                    if (previous != null && height > 0 && -dragOffset > height / 2f) {
                                                        dragOrder = moveVisibleCardAt(order, index, index - 1)
                                                        dragOffset += height
                                                    }
                                                }
                                            },
                                            onDragEnd = { finishDrag() },
                                            onDragCancel = { finishDrag() }
                                        )
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (item.isVisible) {
                                Icon(
                                    imageVector = Icons.Default.DragHandle,
                                    contentDescription = null,
                                    tint = GoFlowsColors.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(item.type.title, color = GoFlowsColors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Spacer(Modifier.height(3.dp))
                            Text(item.type.description, color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = item.isVisible,
                            onCheckedChange = { if (draggingId == null) onToggleVisibility(id) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = GoFlowsColors.onAccent,
                                checkedTrackColor = GoFlowsColors.accent,
                                uncheckedThumbColor = GoFlowsColors.textSecondary,
                                uncheckedTrackColor = GoFlowsColors.cardActive
                            )
                        )
                    }
                    HorizontalDivider(color = GoFlowsColors.divider, thickness = 0.6.dp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// -----------------------------------------------------------------------------
// AI HIZLI İŞLEM SEÇİM HUB OVERLAY
// -----------------------------------------------------------------------------
