package com.gokhan.goflows.ui.screen

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.gokhan.goflows.R
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.family.FamilyModels
import com.gokhan.goflows.data.family.FamilyModels.FamilyTransaction
import com.gokhan.goflows.data.family.FamilyModels.Household
import com.gokhan.goflows.data.family.FamilyRepository
import com.gokhan.goflows.data.local.CategoryNameResolver
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.i18n.txt
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

// -----------------------------------------------------------------------------
// AİLE BÜTÇESİ
// Kişisel bütçeden ayrı, üyelerin birlikte gördüğü ortak alan. Veri modeli:
// Flows_Web docs/veri-modeli.md → "Aile bütçesi"; Firestore katmanı FamilyRepository.
// -----------------------------------------------------------------------------

/** Genel Bakış'taki Aile kartının değerleri; aile yoksa null. */
data class FamilyCardSummary(
    val name: String,
    val memberCount: Int,
    val expense: Double,
    val currency: AppCurrency
)

/** Ailenin para birimi; uygulamanın tanımadığı bir koddaysa ana para birimi gösterilir. */
internal fun familyCurrencyOf(household: Household): AppCurrency =
    AppCurrency.fromCode(household.mainCurrency) ?: CurrencyPreference.main

/**
 * Ailenin dönem başlangıç günü: ailenin ortak günü (`periodStartDay`), eski ailelerde üyenin kendi
 * bütçe başlangıç günü.
 */
internal fun familyStartDayOf(household: Household): Int = household.periodStartDayOr(BudgetPeriod.startDay)

/** Bir anın ait olduğu aile dönemi (yıl, ay), ailenin dönem başlangıç gününe göre. */
internal fun familyPeriodOf(household: Household, millis: Long): Pair<Int, Int> =
    periodYearMonthOf(millis, familyStartDayOf(household))

/** Kart ve özet için bu dönemin aile toplamları. */
internal fun familySummaryOf(state: FamilyRepository.State, rates: ExchangeRates?): FamilyModels.Summary? {
    val household = state.household ?: return null
    val startDay = familyStartDayOf(household)
    return FamilyModels.summarize(
        transactions = state.transactions,
        household = household,
        limits = state.limits,
        rates = rates,
        period = periodYearMonthOf(System.currentTimeMillis(), startDay),
        periodOf = { millis -> periodYearMonthOf(millis, startDay) }
    )
}

private fun familyErrorText(error: Throwable): String = when (error) {
    is FamilyRepository.OfflineException -> txt(R.string.fam_err_offline)
    is FamilyRepository.AlreadyInFamilyException -> txt(R.string.fam_err_already)
    else -> if (isPermissionDenied(error)) txt(R.string.fam_err_denied) else txt(R.string.fam_err_generic)
}

/** Sunucu kuralları işlemi reddetti mi (ör. kurallar güncel değil)? Sarılmış hataları da açar. */
private fun isPermissionDenied(error: Throwable): Boolean =
    generateSequence(error) { it.cause }.take(5).any {
        it is FirebaseFirestoreException && it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
    }

/** Üye adlarının çevirileri (bkz. [Household.displayNameOf]). */
private fun familyNameLabels(): FamilyModels.NameLabels = FamilyModels.NameLabels(
    unnamedMember = txt(R.string.fam_unnamed_member),
    formerMember = txt(R.string.fam_former_member),
    formerNamed = { name -> txt(R.string.fam_former_named, name) }
)

/** Üyenin ya da kaydı ekleyenin görünen adı; ayrılmış üyede saklanan eski adı ("Cem (eski üye)"). */
private fun memberDisplayName(household: Household, uid: String): String =
    household.displayNameOf(uid, familyNameLabels())

/**
 * Aile kayıtlarını CSV olarak (UTF-8 BOM, web ile aynı biçim) sistem paylaşım sayfasıyla gönderir.
 * Aile kayıtları yedeğe girmediği için her üye kendi kopyasını alabilir.
 */
private fun exportFamilyCsv(context: Context, household: Household, transactions: List<FamilyTransaction>) {
    val labels = FamilyModels.CsvLabels(
        header = listOf(
            txt(R.string.tarih),
            txt(R.string.tur),
            txt(R.string.baslik),
            txt(R.string.kategori),
            txt(R.string.alt_kategori_adi),
            txt(R.string.tutar),
            txt(R.string.acc_currency),
            txt(R.string.fam_tx_note),
            txt(R.string.fam_csv_added_by)
        ),
        income = txt(R.string.gelir),
        expense = txt(R.string.gider),
        names = familyNameLabels(),
        categoryName = { id -> TransactionCategory.fromId(id)?.label ?: CategoryNameResolver.resolve(Strings.requireContext(), id) },
        subCategoryName = { id -> CategoryNameResolver.resolve(Strings.requireContext(), id) }
    )
    val csv = "\uFEFF" + FamilyModels.familyCsv(household, transactions, labels)
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
    val ok = shareTextFile(context = context, fileName = "flows-aile-$date.csv", mime = "text/csv", content = csv)
    if (!ok) Toast.makeText(context, txt(R.string.csv_olusturulamadi), Toast.LENGTH_SHORT).show()
}

private enum class FamilyTab(@StringRes val labelRes: Int) {
    SUMMARY(R.string.fam_tab_summary),
    TRANSACTIONS(R.string.fam_tab_transactions),
    LIMITS(R.string.fam_tab_limits),
    MEMBERS(R.string.fam_tab_members)
}

@Composable
internal fun FamilyScreen(
    repository: FamilyRepository,
    myUid: String,
    myName: String,
    defaultCurrency: AppCurrency,
    rates: ExchangeRates?,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val state by repository.state.collectAsState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var infoText by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<FamilyTransaction?>(null) }
    var creating by remember { mutableStateOf(false) }

    /** Sunucu onayı bekleyen üyelik adımları: meşgul göstergesi ve hata metni burada yönetilir. */
    fun runAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        errorText = null
        infoText = null
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorText = familyErrorText(e)
            } finally {
                busy = false
            }
        }
    }

    val household = state.household

    Column(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1001f)
            .background(GoFlowsColors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = txt(R.string.geri), tint = GoFlowsColors.textPrimary)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    household?.name ?: txt(R.string.fam_title),
                    color = GoFlowsColors.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (household != null) {
                    Text(txt(R.string.fam_title), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                }
            }
            if (household != null && FamilyTab.entries[tab] == FamilyTab.TRANSACTIONS) {
                IconButton(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = txt(R.string.fam_tx_add), tint = GoFlowsColors.accent)
                }
            }
        }

        if (state.syncError) {
            StatusBanner(txt(R.string.fam_sync_error), GoFlowsColors.orange) { repository.clearSyncError() }
        }
        errorText?.let { StatusBanner(it, GoFlowsColors.red) { errorText = null } }
        infoText?.let { StatusBanner(it, GoFlowsColors.green) { infoText = null } }

        when {
            household != null -> {
                FamilyTabs(selected = tab, onSelect = { tab = it })
                val familyCurrency = familyCurrencyOf(household)
                when (FamilyTab.entries[tab]) {
                    FamilyTab.SUMMARY -> FamilySummaryTab(state, household, familyCurrency, rates)
                    FamilyTab.TRANSACTIONS -> FamilyTransactionsTab(
                        transactions = state.transactions,
                        household = household,
                        onEdit = { editing = it }
                    )
                    FamilyTab.LIMITS -> FamilyLimitsTab(
                        state = state,
                        household = household,
                        familyCurrency = familyCurrency,
                        rates = rates,
                        canEdit = household.canEditLimits(myUid),
                        onSaveLimits = { repository.saveLimits(it) }
                    )
                    FamilyTab.MEMBERS -> FamilyMembersTab(
                        household = household,
                        transactions = state.transactions,
                        myUid = myUid,
                        familyCurrency = familyCurrency,
                        busy = busy,
                        onRename = { name -> runAction { repository.rename(name) } },
                        onSetPeriodStartDay = { day -> runAction { repository.setPeriodStartDay(day) } },
                        onCreateInvite = { onCreated -> runAction { onCreated(repository.createInvite()) } },
                        onMakeAdmin = { uid -> runAction { repository.transferAdmin(uid) } },
                        onRemove = { uid -> runAction { repository.removeMember(uid) } },
                        onLeave = { runAction { repository.leave() } },
                        onDelete = { runAction { repository.deleteHousehold() } }
                    )
                }
            }
            state.loading -> {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = GoFlowsColors.accent)
                    Spacer(Modifier.height(12.dp))
                    Text(txt(R.string.fam_loading), color = GoFlowsColors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
            else -> NoFamilyContent(
                defaultCurrency = defaultCurrency,
                busy = busy,
                onCreate = { name, currency ->
                    runAction { repository.createHousehold(name, myName, currency.code, BudgetPeriod.startDay) }
                },
                onJoin = { code ->
                    runAction {
                        when (repository.join(code, myName)) {
                            FamilyRepository.JoinResult.JOINED -> infoText = txt(R.string.fam_joined)
                            FamilyRepository.JoinResult.INVALID_CODE -> errorText = txt(R.string.fam_err_code_invalid)
                            FamilyRepository.JoinResult.NOT_FOUND -> errorText = txt(R.string.fam_err_code_not_found)
                            FamilyRepository.JoinResult.EXPIRED -> errorText = txt(R.string.fam_err_code_expired)
                            FamilyRepository.JoinResult.ALREADY_IN_FAMILY -> errorText = txt(R.string.fam_err_already)
                            FamilyRepository.JoinResult.FULL_OR_DENIED -> errorText = txt(R.string.fam_err_full)
                        }
                    }
                }
            )
        }
    }

    if (household != null && (creating || editing != null)) {
        val existing = editing
        // Kaydı yalnızca ekleyen ya da yönetici değiştirir; diğerleri salt-okunur görür.
        val canEdit = existing == null || household.canEdit(existing, myUid)
        FamilyTransactionDialog(
            existing = existing,
            familyCurrency = familyCurrencyOf(household),
            addedBy = existing?.let { memberDisplayName(household, it.createdBy) },
            readOnly = !canEdit,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { entity ->
                if (canEdit) repository.saveTransaction(FamilyTransaction(entity, existing?.createdBy ?: myUid))
                creating = false
                editing = null
            },
            onDelete = existing?.takeIf { canEdit }?.let { tx ->
                {
                    repository.deleteTransaction(tx.id)
                    editing = null
                }
            }
        )
    }
}

@Composable
private fun StatusBanner(text: String, color: Color, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onDismiss),
        shape = RoundedCornerShape(12.dp),
        color = GoFlowsColors.card,
        border = BorderStroke(1.dp, color)
    ) {
        Text(text, color = color, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun FamilyTabs(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FamilyTab.entries.forEachIndexed { index, item ->
            val isSelected = index == selected
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(index) },
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) GoFlowsColors.accent else GoFlowsColors.surface,
                border = BorderStroke(1.dp, if (isSelected) GoFlowsColors.accent else GoFlowsColors.divider)
            ) {
                Text(
                    txt(item.labelRes),
                    color = if (isSelected) GoFlowsColors.onAccent else GoFlowsColors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun FamilyCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content()
        }
    }
}

@Composable
private fun FamilySectionTitle(text: String) {
    Text(text, color = GoFlowsColors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
}

/** İnce ilerleme çubuğu; [fraction] 0–1 arası, renk duruma göre verilir. */
@Composable
private fun FamilyProgressBar(fraction: Float, color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(GoFlowsColors.surface)
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
    }
}

private fun limitColor(ratio: Double?): Color = when {
    ratio == null -> GoFlowsColors.blue
    ratio >= 1.0 -> GoFlowsColors.red
    ratio >= 0.8 -> GoFlowsColors.orange
    else -> GoFlowsColors.green
}

// -----------------------------------------------------------------------------
// AİLE YOK: KURMA VE KATILMA
// -----------------------------------------------------------------------------

@Composable
private fun NoFamilyContent(
    defaultCurrency: AppCurrency,
    busy: Boolean,
    onCreate: (name: String, currency: AppCurrency) -> Unit,
    onJoin: (code: String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var currency by remember { mutableStateOf(defaultCurrency) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "intro") {
            FamilyCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FamilyRestroom, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    FamilySectionTitle(txt(R.string.fam_intro_title))
                }
                Text(txt(R.string.fam_intro_text), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
            }
        }
        item(key = "create") {
            FamilyCard {
                FamilySectionTitle(txt(R.string.fam_create_title))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= FamilyModels.MAX_NAME_LENGTH) name = it },
                    singleLine = true,
                    enabled = !busy,
                    label = { Text(txt(R.string.fam_name_label)) },
                    placeholder = { Text(txt(R.string.fam_name_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(txt(R.string.fam_currency_label), color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                CurrencyDropdown(currency = currency, enabled = !busy, onSelect = { currency = it })
                Button(
                    onClick = { onCreate(name.trim(), currency) },
                    enabled = !busy && name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent, contentColor = GoFlowsColors.onAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (busy) {
                        CircularProgressIndicator(color = GoFlowsColors.onAccent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text(txt(R.string.fam_create_title), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item(key = "join") {
            FamilyCard {
                FamilySectionTitle(txt(R.string.fam_join_title))
                Text(txt(R.string.fam_join_hint), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = FamilyModels.normalizeInviteCode(it) },
                    singleLine = true,
                    enabled = !busy,
                    label = { Text(txt(R.string.fam_code_label)) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 18.sp, letterSpacing = 3.sp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii),
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onJoin(code) },
                    enabled = !busy && code.length == FamilyModels.INVITE_LENGTH,
                    border = BorderStroke(1.dp, GoFlowsColors.accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(txt(R.string.fam_join_button), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CurrencyDropdown(currency: AppCurrency, enabled: Boolean, onSelect: (AppCurrency) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled) { open = true },
            shape = RoundedCornerShape(12.dp),
            color = GoFlowsColors.surface,
            border = BorderStroke(1.dp, GoFlowsColors.divider)
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${currency.symbol}  ${currency.displayName(Strings.locale)} (${currency.code})",
                    color = GoFlowsColors.textPrimary,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GoFlowsColors.textSecondary)
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = GoFlowsColors.card,
            modifier = Modifier.heightIn(max = 360.dp)
        ) {
            AppCurrency.byUsage.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            "${option.symbol}  ${option.displayName(Strings.locale)} (${option.code})",
                            color = if (option == currency) GoFlowsColors.accent else GoFlowsColors.textPrimary,
                            fontSize = 14.sp
                        )
                    },
                    onClick = {
                        onSelect(option)
                        open = false
                    }
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// ÖZET
// -----------------------------------------------------------------------------

@Composable
private fun FamilySummaryTab(
    state: FamilyRepository.State,
    household: Household,
    familyCurrency: AppCurrency,
    rates: ExchangeRates?
) {
    val period = familyPeriodOf(household, System.currentTimeMillis())
    val summary = remember(state.transactions, household, state.limits, rates, period) {
        familySummaryOf(state, rates)
    } ?: return
    val maxMemberExpense = summary.members.maxOfOrNull { it.expense }?.takeIf { it > 0.0 } ?: 1.0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "total") {
            FamilyCard {
                Text(formatMonthYearTitle(period.first, period.second), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                Text(txt(R.string.fam_period_expense), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                Text(
                    formatCurrency(summary.expense, currency = familyCurrency),
                    color = GoFlowsColors.red,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (summary.income > 0.0) {
                    Text(
                        txt(R.string.fam_period_income, formatCurrency(summary.income, currency = familyCurrency)),
                        color = GoFlowsColors.green,
                        fontSize = 13.sp
                    )
                }
                if (summary.totalLimit > 0.0) {
                    Text(
                        txt(R.string.fam_limit_of, formatCurrency(summary.expense, currency = familyCurrency), formatCurrency(summary.totalLimit, currency = familyCurrency)),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp
                    )
                    FamilyProgressBar((summary.expense / summary.totalLimit).toFloat(), limitColor(summary.expense / summary.totalLimit))
                }
                if (summary.unconvertedCount > 0) {
                    Text(txt(R.string.fam_unconverted, summary.unconvertedCount), color = GoFlowsColors.orange, fontSize = 12.sp)
                }
            }
        }
        item(key = "members") {
            FamilyCard {
                FamilySectionTitle(txt(R.string.fam_by_member))
                summary.members.forEach { member ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                memberDisplayName(household, member.uid),
                                color = if (member.isCurrentMember) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(formatCurrency(member.expense, currency = familyCurrency), color = GoFlowsColors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        FamilyProgressBar((member.expense / maxMemberExpense).toFloat(), GoFlowsColors.accent)
                    }
                }
            }
        }
        item(key = "categories") {
            FamilyCard {
                FamilySectionTitle(txt(R.string.fam_by_category))
                if (summary.categories.isEmpty()) {
                    Text(txt(R.string.fam_no_spending), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                }
                summary.categories.forEach { item ->
                    val category = TransactionCategory.fromId(item.categoryId) ?: TransactionCategory.GENERAL
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(category.icon, contentDescription = null, tint = category.accentColor, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(category.label, color = GoFlowsColors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (item.limit != null) {
                                    txt(R.string.fam_limit_of, formatCurrency(item.spent, currency = familyCurrency), formatCurrency(item.limit, showDecimals = false, currency = familyCurrency))
                                } else {
                                    formatCurrency(item.spent, currency = familyCurrency)
                                },
                                color = GoFlowsColors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (item.limit != null) {
                            FamilyProgressBar((item.ratio ?: 0.0).toFloat(), limitColor(item.ratio))
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// İŞLEMLER
// -----------------------------------------------------------------------------

@Composable
private fun FamilyTransactionsTab(
    transactions: List<FamilyTransaction>,
    household: Household,
    onEdit: (FamilyTransaction) -> Unit
) {
    if (transactions.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(txt(R.string.fam_no_transactions), color = GoFlowsColors.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(transactions, key = { it.id }) { tx ->
            val e = tx.entity
            val category = TransactionCategory.fromId(e.categoryId)?.takeIf { it.defaultType == e.type } ?: fallbackCategory(e.type)
            val currency = AppCurrency.fromCode(e.currencyCode) ?: CurrencyPreference.main
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onEdit(tx) },
                shape = RoundedCornerShape(14.dp),
                color = GoFlowsColors.card
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(category.accentColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(category.icon, contentDescription = null, tint = category.accentColor, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            e.title.ifBlank { category.label },
                            color = GoFlowsColors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${formatLocalized("dMMM", e.timestamp)} · ${txt(R.string.fam_added_by, memberDisplayName(household, tx.createdBy))}",
                            color = GoFlowsColors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        (if (e.type == TransactionType.INCOME) "+" else "-") + formatCurrency(e.amount, currency = currency),
                        color = amountColorOf(e.type),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun FamilyTransactionDialog(
    existing: FamilyTransaction?,
    familyCurrency: AppCurrency,
    addedBy: String?,
    readOnly: Boolean,
    onDismiss: () -> Unit,
    onSave: (TransactionEntity) -> Unit,
    onDelete: (() -> Unit)?
) {
    val context = LocalContext.current
    val old = existing?.entity
    var type by remember { mutableStateOf(old?.type ?: TransactionType.EXPENSE) }
    var title by remember { mutableStateOf(old?.title ?: "") }
    var currency by remember { mutableStateOf(old?.currencyCode?.let { AppCurrency.fromCode(it) } ?: familyCurrency) }
    var amountText by remember { mutableStateOf(old?.amount?.let { formatMoneyInput(it, currency) } ?: "") }
    var categoryId by remember { mutableStateOf(old?.categoryId ?: FamilyModels.EXPENSE_CATEGORY_IDS.first()) }
    var timestamp by remember { mutableLongStateOf(old?.timestamp ?: System.currentTimeMillis()) }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }

    val amount = parseMoneyInput(amountText)
    val categories = TransactionCategory.entries.filter { it.defaultType == type }

    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                txt(if (existing == null) R.string.fam_tx_add else R.string.fam_tx_edit),
                color = GoFlowsColors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (addedBy != null) {
                    Text(txt(R.string.fam_added_by, addedBy), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                }
                if (readOnly) {
                    Text(txt(R.string.fam_only_owner_edits), color = GoFlowsColors.orange, fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TransactionType.EXPENSE to txt(R.string.gider), TransactionType.INCOME to txt(R.string.gelir)).forEach { (option, label) ->
                        val selected = option == type
                        val color = amountColorOf(option)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !readOnly) {
                                    type = option
                                    // Tür değişince o türün yerleşik kategorisine geçilir.
                                    val ids = if (option == TransactionType.INCOME) FamilyModels.INCOME_CATEGORY_IDS else FamilyModels.EXPENSE_CATEGORY_IDS
                                    if (categoryId !in ids) categoryId = ids.first()
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) color else GoFlowsColors.surface,
                            border = BorderStroke(1.dp, if (selected) color else GoFlowsColors.divider)
                        ) {
                            Text(
                                label,
                                color = if (selected) Color.White else GoFlowsColors.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 200) title = it },
                    singleLine = true,
                    readOnly = readOnly,
                    label = { Text(txt(R.string.fam_tx_title)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { if (it.length <= 16) amountText = it },
                    singleLine = true,
                    readOnly = readOnly,
                    label = { Text(txt(R.string.fam_tx_amount)) },
                    suffix = { Text(currency.symbol, color = GoFlowsColors.textSecondary) },
                    isError = amountText.isNotBlank() && amount == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = dialogFieldColors(),
                    // Alandan çıkınca binlik ayraçlı yazılır ("60000" → "60.000,00").
                    modifier = Modifier.fillMaxWidth().onFocusChanged { state ->
                        val parsed = amount
                        if (!state.isFocused && !readOnly && parsed != null) amountText = formatMoneyInput(parsed, currency)
                    }
                )
                CurrencyDropdown(currency = currency, enabled = !readOnly, onSelect = { currency = it })

                Text(txt(R.string.fam_tx_category), color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                categories.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { option ->
                            val selected = option.id == categoryId
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !readOnly) { categoryId = option.id },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) GoFlowsColors.cardActive else GoFlowsColors.surface,
                                border = BorderStroke(1.dp, if (selected) option.accentColor else GoFlowsColors.divider)
                            ) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(option.icon, contentDescription = null, tint = option.accentColor, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        option.label,
                                        color = if (selected) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                Text(txt(R.string.fam_tx_date), color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !readOnly) {
                            val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    // Saat korunur; yalnızca gün değişir.
                                    timestamp = Calendar.getInstance().apply {
                                        timeInMillis = timestamp
                                        set(year, month, day)
                                    }.timeInMillis
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = GoFlowsColors.surface,
                    border = BorderStroke(1.dp, GoFlowsColors.divider)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(formatLocalized("dMMMMyEEEE", timestamp), color = GoFlowsColors.textPrimary, fontSize = 14.sp)
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 2000) note = it },
                    readOnly = readOnly,
                    label = { Text(txt(R.string.fam_tx_note)) },
                    maxLines = 4,
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                if (onDelete != null && !readOnly) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(txt(R.string.fam_tx_delete), color = GoFlowsColors.red)
                    }
                }
            }
        },
        confirmButton = {
            if (readOnly) {
                // Salt-okunur görünüm: yalnızca kapatılır.
                TextButton(onClick = onDismiss) {
                    Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = {
                        val value = amount?.let { roundToCurrency(it, currency) } ?: return@Button
                        val label = categories.firstOrNull { it.id == categoryId }?.label.orEmpty()
                        val entity = (old ?: TransactionEntity(
                            id = UUID.randomUUID().toString(),
                            title = "",
                            amount = 0.0,
                            currencyCode = currency.code,
                            type = type,
                            categoryId = categoryId,
                            subCategoryId = null,
                            accountId = FamilyModels.FAMILY_ACCOUNT_ID,
                            timestamp = timestamp,
                            note = "",
                            isRecurring = false,
                            recurringPeriod = null,
                            receiptUri = null,
                            paymentMethod = PaymentMethod.CASH.name,
                            isAiScanned = false,
                            recurringDayOfWeek = 1,
                            recurringDayOfMonth = 1,
                            recurringId = null
                        )).copy(
                            title = title.trim().ifEmpty { label },
                            amount = value,
                            currencyCode = currency.code,
                            type = type,
                            categoryId = categoryId,
                            timestamp = timestamp,
                            note = note.trim()
                        )
                        onSave(entity)
                    },
                    enabled = amount != null,
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent, contentColor = GoFlowsColors.onAccent)
                ) {
                    Text(txt(R.string.kaydet), fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (!readOnly) {
                TextButton(onClick = onDismiss) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        }
    )

    if (confirmDelete && onDelete != null) {
        FamilyConfirmDialog(
            title = txt(R.string.fam_tx_delete),
            text = txt(R.string.fam_tx_delete_confirm),
            confirmLabel = txt(R.string.sil),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

// -----------------------------------------------------------------------------
// LİMİTLER
// -----------------------------------------------------------------------------

@Composable
private fun FamilyLimitsTab(
    state: FamilyRepository.State,
    household: Household,
    familyCurrency: AppCurrency,
    rates: ExchangeRates?,
    /** Limitleri yalnızca yönetici değiştirir; diğer üyeler salt-okunur görür. */
    canEdit: Boolean,
    onSaveLimits: (Map<String, Double>) -> Unit
) {
    val period = familyPeriodOf(household, System.currentTimeMillis())
    val summary = remember(state.transactions, household, state.limits, rates, period) { familySummaryOf(state, rates) }
    val spentById = summary?.categories?.associate { it.categoryId to it.spent }.orEmpty()
    var editingCategory by remember { mutableStateOf<TransactionCategory?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "hint") {
            Text(
                txt(R.string.fam_limits_hint, familyCurrency.code),
                color = GoFlowsColors.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        if (!canEdit) {
            item(key = "owner_only") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = GoFlowsColors.textSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(txt(R.string.fam_limits_owner_only), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                }
            }
        }
        val expenseCategories = TransactionCategory.entries.filter { it.id in FamilyModels.EXPENSE_CATEGORY_IDS }
        items(expenseCategories, key = { it.id }) { category ->
            val limit = state.limits[category.id]
            val spent = spentById[category.id] ?: 0.0
            val ratio = limit?.takeIf { it > 0.0 }?.let { spent / it }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = canEdit) { editingCategory = category },
                shape = RoundedCornerShape(14.dp),
                color = GoFlowsColors.card
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(category.icon, contentDescription = null, tint = category.accentColor, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(category.label, color = GoFlowsColors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            if (limit != null) {
                                txt(R.string.fam_limit_of, formatCurrency(spent, currency = familyCurrency), formatCurrency(limit, showDecimals = false, currency = familyCurrency))
                            } else {
                                txt(R.string.fam_limit_none)
                            },
                            color = if (limit != null) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                    if (ratio != null) FamilyProgressBar(ratio.toFloat(), limitColor(ratio))
                }
            }
        }
    }

    editingCategory?.takeIf { canEdit }?.let { category ->
        var text by remember(category) {
            mutableStateOf(state.limits[category.id]?.let { formatAmountForInput(it) } ?: "")
        }
        val value = if (text.isBlank()) null else parseMoneyInput(text)
        KeyboardAwareDialog(
            onDismissRequest = { editingCategory = null },
            title = { Text(txt(R.string.fam_limit_set_title, category.label), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= 16) text = it },
                        singleLine = true,
                        label = { Text(txt(R.string.fam_limit_amount)) },
                        suffix = { Text(familyCurrency.symbol, color = GoFlowsColors.textSecondary) },
                        isError = text.isNotBlank() && value == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = dialogFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(txt(R.string.fam_limits_hint, familyCurrency.code), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = state.limits.toMutableMap()
                        if (value == null) updated.remove(category.id) else updated[category.id] = value
                        onSaveLimits(updated)
                        editingCategory = null
                    },
                    enabled = text.isBlank() || value != null,
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent, contentColor = GoFlowsColors.onAccent)
                ) {
                    Text(txt(R.string.kaydet), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCategory = null }) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }
}

// -----------------------------------------------------------------------------
// ÜYELER
// -----------------------------------------------------------------------------

/** Üyeler sekmesindeki onay pencereleri. */
private sealed interface MemberConfirm {
    data class Remove(val uid: String, val name: String) : MemberConfirm
    data class MakeAdmin(val uid: String, val name: String) : MemberConfirm
    data object Leave : MemberConfirm
    data object Delete : MemberConfirm
}

@Composable
private fun FamilyMembersTab(
    household: Household,
    transactions: List<FamilyTransaction>,
    myUid: String,
    familyCurrency: AppCurrency,
    busy: Boolean,
    onRename: (String) -> Unit,
    onSetPeriodStartDay: (Int) -> Unit,
    onCreateInvite: (onCreated: (FamilyModels.Invite) -> Unit) -> Unit,
    onMakeAdmin: (String) -> Unit,
    onRemove: (String) -> Unit,
    onLeave: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val iAmOwner = household.isOwner(myUid)
    var invite by remember(household.id) { mutableStateOf<FamilyModels.Invite?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var pickingPeriodDay by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<MemberConfirm?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "info") {
            FamilyCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(household.name, color = GoFlowsColors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${txt(R.string.fam_members_count, household.memberUids.size, FamilyModels.MAX_MEMBERS)} · ${familyCurrency.symbol} ${familyCurrency.code}",
                            color = GoFlowsColors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = { renaming = true }, enabled = !busy) {
                        Icon(Icons.Default.Edit, contentDescription = txt(R.string.fam_rename), tint = GoFlowsColors.accent)
                    }
                }
                HorizontalDivider(color = GoFlowsColors.divider, thickness = 0.6.dp)
                household.memberUids.forEach { uid ->
                    val name = memberDisplayName(household, uid)
                    var menuOpen by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(GoFlowsColors.cardActive),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                name.take(1).uppercase(Strings.locale),
                                color = GoFlowsColors.accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (uid == myUid) txt(R.string.fam_you_suffix, name) else name,
                            color = GoFlowsColors.textPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (household.isOwner(uid)) {
                            Surface(shape = RoundedCornerShape(8.dp), color = GoFlowsColors.accent) {
                                Text(
                                    txt(R.string.fam_admin_badge),
                                    color = GoFlowsColors.onAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (iAmOwner && uid != myUid) {
                            Box {
                                IconButton(onClick = { menuOpen = true }, enabled = !busy) {
                                    Icon(Icons.Default.MoreVert, contentDescription = null, tint = GoFlowsColors.textSecondary)
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false },
                                    containerColor = GoFlowsColors.card
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(txt(R.string.fam_make_admin), color = GoFlowsColors.textPrimary) },
                                        onClick = {
                                            menuOpen = false
                                            confirm = MemberConfirm.MakeAdmin(uid, name)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(txt(R.string.fam_remove_member), color = GoFlowsColors.red) },
                                        onClick = {
                                            menuOpen = false
                                            confirm = MemberConfirm.Remove(uid, name)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "period") {
            // Ailenin ortak dönem başlangıcı: yalnızca yönetici değiştirir, diğerleri salt-okunur görür.
            val startDay = familyStartDayOf(household)
            FamilyCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = iAmOwner && !busy) { pickingPeriodDay = true },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        txt(R.string.fam_period_start),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        txt(R.string.ayin_gunu, startDay),
                        color = if (iAmOwner) GoFlowsColors.accent else GoFlowsColors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (iAmOwner) {
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GoFlowsColors.textSecondary)
                    }
                }
                Text(txt(R.string.fam_period_start_hint), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
            }
        }
        item(key = "invite") {
            FamilyCard {
                FamilySectionTitle(txt(R.string.fam_invite_title))
                Text(txt(R.string.fam_invite_text), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                val current = invite
                if (household.isFull) {
                    Text(txt(R.string.fam_invite_full), color = GoFlowsColors.orange, fontSize = 13.sp)
                } else if (current != null) {
                    Text(
                        current.code,
                        color = GoFlowsColors.textPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 6.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        txt(R.string.fam_invite_valid_until, formatLocalized("dMMMMy", current.expiresAt)),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val message = txt(R.string.fam_invite_share_message, household.name, current.code)
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, message)
                            }
                            context.startActivity(Intent.createChooser(send, txt(R.string.fam_invite_share)))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent, contentColor = GoFlowsColors.onAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(txt(R.string.fam_invite_share), fontWeight = FontWeight.Bold)
                    }
                }
                if (!household.isFull) {
                    OutlinedButton(
                        onClick = { onCreateInvite { invite = it } },
                        enabled = !busy,
                        border = BorderStroke(1.dp, GoFlowsColors.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (busy) {
                            CircularProgressIndicator(color = GoFlowsColors.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Text(txt(R.string.fam_invite_create), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item(key = "export") {
            FamilyCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        txt(R.string.fam_export),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    // Kayıt yoksa dışa aktarılacak bir şey yok: düğme kapalı.
                    val canExport = transactions.isNotEmpty()
                    val exportColor = if (canExport) GoFlowsColors.accent else GoFlowsColors.textSecondary
                    OutlinedButton(
                        onClick = { exportFamilyCsv(context, household, transactions) },
                        enabled = canExport,
                        border = BorderStroke(1.dp, if (canExport) GoFlowsColors.accent else GoFlowsColors.divider)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = exportColor, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("CSV", color = exportColor, fontWeight = FontWeight.Bold)
                    }
                }
                Text(txt(R.string.fam_export_hint), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
            }
        }
        item(key = "danger") {
            FamilyCard {
                TextButton(onClick = { confirm = MemberConfirm.Leave }, enabled = !busy) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = GoFlowsColors.orange, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(txt(R.string.fam_leave), color = GoFlowsColors.orange, fontWeight = FontWeight.SemiBold)
                }
                if (iAmOwner) {
                    TextButton(onClick = { confirm = MemberConfirm.Delete }, enabled = !busy) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = GoFlowsColors.red, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(txt(R.string.fam_delete), color = GoFlowsColors.red, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(household.name) }
        KeyboardAwareDialog(
            onDismissRequest = { renaming = false },
            title = { Text(txt(R.string.fam_rename), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= FamilyModels.MAX_NAME_LENGTH) name = it },
                    singleLine = true,
                    label = { Text(txt(R.string.fam_name_label)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRename(name.trim())
                        renaming = false
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent, contentColor = GoFlowsColors.onAccent)
                ) {
                    Text(txt(R.string.kaydet), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renaming = false }) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    if (pickingPeriodDay && iAmOwner) {
        FamilyPeriodDayDialog(
            selected = familyStartDayOf(household),
            onSelect = { day ->
                pickingPeriodDay = false
                onSetPeriodStartDay(day)
            },
            onDismiss = { pickingPeriodDay = false }
        )
    }

    // Ayrılma ve silme onayında önce dışa aktarma önerilir (aile kayıtları yedeğe girmez).
    val exportFirst: (() -> Unit)? =
        if (transactions.isNotEmpty()) ({ exportFamilyCsv(context, household, transactions) }) else null

    when (val c = confirm) {
        is MemberConfirm.Remove -> FamilyConfirmDialog(
            title = txt(R.string.fam_remove_member),
            text = txt(R.string.fam_remove_confirm, c.name),
            confirmLabel = txt(R.string.fam_remove_member),
            onConfirm = { confirm = null; onRemove(c.uid) },
            onDismiss = { confirm = null }
        )
        is MemberConfirm.MakeAdmin -> FamilyConfirmDialog(
            title = txt(R.string.fam_make_admin),
            text = txt(R.string.fam_make_admin_confirm, c.name),
            confirmLabel = txt(R.string.fam_make_admin),
            danger = false,
            onConfirm = { confirm = null; onMakeAdmin(c.uid) },
            onDismiss = { confirm = null }
        )
        MemberConfirm.Leave -> {
            val successor = household.successorFor(myUid)
            FamilyConfirmDialog(
                title = txt(R.string.fam_leave),
                text = when {
                    successor == null -> txt(R.string.fam_leave_confirm_last)
                    iAmOwner -> txt(R.string.fam_leave_confirm_admin, memberDisplayName(household, successor))
                    else -> txt(R.string.fam_leave_confirm)
                },
                confirmLabel = txt(R.string.fam_leave),
                onExportFirst = exportFirst,
                onConfirm = { confirm = null; onLeave() },
                onDismiss = { confirm = null }
            )
        }
        MemberConfirm.Delete -> FamilyConfirmDialog(
            title = txt(R.string.fam_delete),
            text = txt(R.string.fam_delete_confirm),
            confirmLabel = txt(R.string.fam_delete),
            onExportFirst = exportFirst,
            onConfirm = { confirm = null; onDelete() },
            onDismiss = { confirm = null }
        )
        null -> Unit
    }
}

/** Ailenin dönem başlangıç günü seçici (1–28). */
@Composable
private fun FamilyPeriodDayDialog(selected: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        title = { Text(txt(R.string.fam_period_start), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (FamilyModels.MIN_PERIOD_START_DAY..FamilyModels.MAX_PERIOD_START_DAY).chunked(7).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { day ->
                            val isSelected = day == selected
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelect(day) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) GoFlowsColors.accent else GoFlowsColors.surface,
                                border = BorderStroke(1.dp, if (isSelected) GoFlowsColors.accent else GoFlowsColors.divider)
                            ) {
                                Text(
                                    day.toString(),
                                    color = if (isSelected) GoFlowsColors.onAccent else GoFlowsColors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
                Text(txt(R.string.fam_period_start_hint), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
            }
        }
    )
}

@Composable
private fun FamilyConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    danger: Boolean = true,
    /** Verilirse "Önce dışa aktar" düğmesi gösterilir; pencere açık kalır, sonra onaylanabilir. */
    onExportFirst: (() -> Unit)? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = { Text(title, color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text, color = GoFlowsColors.textSecondary)
                if (onExportFirst != null) {
                    Text(txt(R.string.fam_export_hint), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                    OutlinedButton(
                        onClick = onExportFirst,
                        border = BorderStroke(1.dp, GoFlowsColors.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(txt(R.string.fam_export_first), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = if (danger) GoFlowsColors.red else GoFlowsColors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
            }
        }
    )
}
