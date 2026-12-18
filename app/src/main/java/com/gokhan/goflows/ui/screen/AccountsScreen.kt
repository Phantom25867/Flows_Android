package com.gokhan.goflows.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.gokhan.goflows.R
import com.gokhan.goflows.data.accounts.AccountBalance
import com.gokhan.goflows.data.accounts.AccountBalances
import com.gokhan.goflows.data.accounts.AccountType
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.local.entity.AccountEntity
import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.settings.BalancePrivacy
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.txtPlural
import java.util.UUID

// -----------------------------------------------------------------------------
// HESAPLAR: model yardımcıları
// -----------------------------------------------------------------------------

/** Arayüzde kullanılan hesap görünümü; kayıt [entity] üzerinden tutulur. */
data class AccountUi(val entity: AccountEntity) {
    val id: String get() = entity.id
    val type: AccountType get() = AccountType.fromStorage(entity.type)
    val currency: AppCurrency get() = AppCurrency.fromCode(entity.currencyCode) ?: CurrencyPreference.main
    val isArchived: Boolean get() = entity.isArchived
    val isDefault: Boolean get() = entity.id == AccountBalances.DEFAULT_ACCOUNT_ID

    /** Varsayılan hesabın adı boş saklanır ve arayüz dilinde "Ana hesap" gösterilir. */
    val displayName: String get() = entity.name.ifBlank { txt(R.string.acc_default_name) }

    val color: Color get() = accountTypeColor(type)
}

internal val AccountType.label: String
    get() = txt(
        when (this) {
            AccountType.CASH -> R.string.acc_type_cash
            AccountType.BANK -> R.string.acc_type_bank
            AccountType.CREDIT_CARD -> R.string.acc_type_credit
            AccountType.SAVINGS -> R.string.acc_type_savings
        }
    )

internal val AccountType.icon: ImageVector
    get() = when (this) {
        AccountType.CASH -> Icons.Default.Payments
        AccountType.BANK -> Icons.Default.AccountBalance
        AccountType.CREDIT_CARD -> Icons.Default.CreditCard
        AccountType.SAVINGS -> Icons.Default.Savings
    }

private fun accountTypeColor(type: AccountType): Color = when (type) {
    AccountType.CASH -> themed(dark = Color(0xFF10B981), light = Color(0xFF059669))
    AccountType.BANK -> themed(dark = Color(0xFF38BDF8), light = Color(0xFF0284C7))
    AccountType.CREDIT_CARD -> themed(dark = Color(0xFFF59E0B), light = Color(0xFFD97706))
    AccountType.SAVINGS -> themed(dark = Color(0xFFA78BFA), light = Color(0xFF7C3AED))
}

private fun colorHexOf(type: AccountType): String = when (type) {
    AccountType.CASH -> "#10B981"
    AccountType.BANK -> "#38BDF8"
    AccountType.CREDIT_CARD -> "#F59E0B"
    AccountType.SAVINGS -> "#A78BFA"
}

/** İşlem listesindeki satırların hesap adlarını gösterebilmesi için (id → hesap). */
internal val LocalAccounts = compositionLocalOf<Map<String, AccountUi>> { emptyMap() }

/** İşaretli bakiye: eksi bakiye (ör. kredi kartı borcu) "-" ile yazılır; gizli modda işaret eklenmez. */
internal fun formatSignedBalance(amount: Double, currency: AppCurrency): String {
    val text = formatCurrency(amount, currency = currency)
    return if (amount < -0.004 && !BalancePrivacy.hidden) "-$text" else text
}

/** Hesap verisinin yedek (JSON) biçimi. */
internal fun encodeAccounts(accounts: List<AccountEntity>): String = org.json.JSONArray().apply {
    accounts.forEach { account ->
        put(org.json.JSONObject().apply {
            put("id", account.id)
            put("name", account.name)
            put("type", account.type)
            put("currencyCode", account.currencyCode)
            put("openingBalance", account.openingBalance)
            put("colorHex", account.colorHex)
            put("sortOrder", account.sortOrder)
            put("isArchived", account.isArchived)
            put("createdAt", account.createdAt)
        })
    }
}.toString()

internal fun decodeAccounts(raw: String): List<AccountEntity> = runCatching {
    val json = org.json.JSONArray(raw)
    (0 until json.length()).mapNotNull { index ->
        val obj = json.optJSONObject(index) ?: return@mapNotNull null
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val currency = AppCurrency.fromCode(obj.optString("currencyCode")) ?: return@mapNotNull null
        val type = AccountType.fromStorage(obj.optString("type"))
        AccountEntity(
            id = id,
            name = obj.optString("name"),
            type = type.name,
            currencyCode = currency.code,
            openingBalance = obj.optDouble("openingBalance", 0.0).takeIf { it.isFinite() } ?: 0.0,
            colorHex = obj.optString("colorHex").ifBlank { colorHexOf(type) },
            sortOrder = obj.optInt("sortOrder", index),
            isArchived = obj.optBoolean("isArchived", false),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
        )
    }.distinctBy { it.id }
}.getOrDefault(emptyList())

// -----------------------------------------------------------------------------
// HESAPLAR EKRANI
// -----------------------------------------------------------------------------

@Composable
internal fun AccountsScreen(
    accounts: List<AccountUi>,
    balances: Map<String, AccountBalance>,
    total: Double,
    totalApproximate: Boolean,
    accountsWithRecords: Set<String>,
    onBack: () -> Unit,
    onSaveAccount: (AccountEntity) -> Unit,
    onDeleteAccount: (AccountUi) -> Unit,
    onNewTransfer: () -> Unit,
    nextSortOrder: Int
) {
    BackHandler(onBack = onBack)
    var editing by remember { mutableStateOf<AccountUi?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showArchived by rememberSaveable { mutableStateOf(false) }

    val active = accounts.filterNot { it.isArchived }
    val archived = accounts.filter { it.isArchived }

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
            Text(
                txt(R.string.acc_title),
                color = GoFlowsColors.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { creating = true }) {
                Icon(Icons.Default.Add, contentDescription = txt(R.string.acc_add), tint = GoFlowsColors.accent)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "total") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card)
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(txt(R.string.acc_total), color = GoFlowsColors.textSecondary, fontSize = 13.sp)
                        Text(
                            (if (totalApproximate) "≈ " else "") + formatSignedBalance(total, CurrencyPreference.main),
                            color = if (total < 0) GoFlowsColors.red else GoFlowsColors.textPrimary,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            if (totalApproximate) txt(R.string.acc_approx)
                            else txt(R.string.acc_total_hint, CurrencyPreference.main.code),
                            color = GoFlowsColors.textSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.size(4.dp))
                        Button(
                            onClick = onNewTransfer,
                            enabled = active.size >= 2,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoFlowsColors.cardActive,
                                disabledContainerColor = GoFlowsColors.surface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = GoFlowsColors.blue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(txt(R.string.transfer_new), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.SemiBold)
                        }
                        if (active.size < 2) {
                            Text(txt(R.string.transfer_need_two), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            items(active, key = { it.id }) { account ->
                AccountRow(account, balances[account.id]) { editing = account }
            }

            item(key = "add") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { creating = true },
                    shape = RoundedCornerShape(16.dp),
                    color = GoFlowsColors.surface,
                    border = BorderStroke(1.dp, GoFlowsColors.divider)
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = GoFlowsColors.accent)
                        Spacer(Modifier.width(8.dp))
                        Text(txt(R.string.acc_add), color = GoFlowsColors.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (archived.isNotEmpty()) {
                item(key = "archived_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showArchived = !showArchived }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${txt(R.string.acc_archived_section)} (${archived.size})",
                            color = GoFlowsColors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            if (showArchived) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = GoFlowsColors.textSecondary
                        )
                    }
                }
                if (showArchived) {
                    items(archived, key = { it.id }) { account ->
                        AccountRow(account, balances[account.id], dimmed = true) { editing = account }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        val target = editing
        AccountEditorDialog(
            existing = target,
            hasRecords = target != null && target.id in accountsWithRecords,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { name, type, currency, opening ->
                val entity = target?.entity?.copy(
                    name = if (target.isDefault && name == target.displayName) target.entity.name else name,
                    type = type.name,
                    currencyCode = currency.code,
                    openingBalance = opening,
                    colorHex = colorHexOf(type)
                ) ?: AccountEntity(
                    id = "acc_" + UUID.randomUUID().toString().replace("-", ""),
                    name = name,
                    type = type.name,
                    currencyCode = currency.code,
                    openingBalance = opening,
                    colorHex = colorHexOf(type),
                    sortOrder = nextSortOrder,
                    isArchived = false,
                    createdAt = System.currentTimeMillis()
                )
                onSaveAccount(entity)
                creating = false
                editing = null
            },
            onToggleArchive = target?.takeIf { !it.isDefault }?.let { account ->
                {
                    onSaveAccount(account.entity.copy(isArchived = !account.isArchived))
                    editing = null
                }
            },
            onDelete = target?.takeIf { !it.isDefault && it.id !in accountsWithRecords }?.let { account ->
                {
                    onDeleteAccount(account)
                    editing = null
                }
            }
        )
    }
}

@Composable
private fun AccountRow(
    account: AccountUi,
    balance: AccountBalance?,
    dimmed: Boolean = false,
    onClick: () -> Unit
) {
    val value = balance?.balance ?: account.entity.openingBalance
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card)
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(account.color.copy(alpha = if (dimmed) 0.08f else 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(account.type.icon, contentDescription = null, tint = account.color.copy(alpha = if (dimmed) 0.5f else 1f))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    account.displayName,
                    color = if (dimmed) GoFlowsColors.textSecondary else GoFlowsColors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${account.type.label} · ${account.currency.code}",
                    color = GoFlowsColors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                (if (balance?.approximate == true) "≈ " else "") + formatSignedBalance(value, account.currency),
                color = when {
                    dimmed -> GoFlowsColors.textSecondary
                    value < -0.004 -> GoFlowsColors.red
                    else -> GoFlowsColors.textPrimary
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

// -----------------------------------------------------------------------------
// HESAP DÜZENLEYİCİ
// -----------------------------------------------------------------------------

@Composable
private fun AccountEditorDialog(
    existing: AccountUi?,
    hasRecords: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, type: AccountType, currency: AppCurrency, openingBalance: Double) -> Unit,
    onToggleArchive: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(existing?.displayName ?: "") }
    var type by remember { mutableStateOf(existing?.type ?: AccountType.BANK) }
    var currency by remember { mutableStateOf(existing?.currency ?: CurrencyPreference.main) }
    // Kredi kartında açılış bakiyesi "borç" olarak pozitif girilir ve eksi saklanır.
    var openingText by remember {
        mutableStateOf(
            existing?.entity?.openingBalance?.takeIf { it != 0.0 }
                ?.let { formatAmountForInput(kotlin.math.abs(it)) } ?: ""
        )
    }
    var showCurrencyMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val openingValue = if (openingText.isBlank()) 0.0 else parseMoneyInput(openingText, allowZero = true)
    val canSave = name.isNotBlank() && openingValue != null
    val currencyLocked = hasRecords

    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = {
            Text(
                txt(if (existing == null) R.string.acc_add else R.string.acc_edit),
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
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    singleLine = true,
                    label = { Text(txt(R.string.acc_name)) },
                    placeholder = { Text(txt(R.string.acc_name_hint)) },
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(txt(R.string.acc_type), color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                AccountType.entries.chunked(2).forEach { rowTypes ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowTypes.forEach { option ->
                            val selected = option == type
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { type = option },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) GoFlowsColors.cardActive else GoFlowsColors.surface,
                                border = BorderStroke(1.dp, if (selected) accountTypeColor(option) else GoFlowsColors.divider)
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(option.icon, contentDescription = null, tint = accountTypeColor(option), modifier = Modifier.size(16.dp))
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
                    }
                }

                Text(txt(R.string.acc_currency), color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Box {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !currencyLocked) { showCurrencyMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        color = GoFlowsColors.surface,
                        border = BorderStroke(1.dp, GoFlowsColors.divider)
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${currency.symbol}  ${currency.displayName(Strings.locale)} (${currency.code})",
                                color = if (currencyLocked) GoFlowsColors.textSecondary else GoFlowsColors.textPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (!currencyLocked) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GoFlowsColors.textSecondary)
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = showCurrencyMenu,
                        onDismissRequest = { showCurrencyMenu = false },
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
                                    currency = option
                                    showCurrencyMenu = false
                                }
                            )
                        }
                    }
                }
                if (currencyLocked) {
                    Text(txt(R.string.acc_currency_locked), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                }

                OutlinedTextField(
                    value = openingText,
                    onValueChange = { if (it.length <= 16) openingText = it },
                    singleLine = true,
                    label = {
                        Text(txt(if (type == AccountType.CREDIT_CARD) R.string.acc_opening_debt else R.string.acc_opening))
                    },
                    suffix = { Text(currency.symbol, color = GoFlowsColors.textSecondary) },
                    isError = openingValue == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(txt(R.string.acc_opening_hint), color = GoFlowsColors.textSecondary, fontSize = 11.sp)

                if (existing != null && !existing.isDefault) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onToggleArchive != null) {
                            TextButton(onClick = onToggleArchive) {
                                Text(
                                    txt(if (existing.isArchived) R.string.acc_unarchive else R.string.acc_archive),
                                    color = GoFlowsColors.orange
                                )
                            }
                        }
                        if (onDelete != null) {
                            TextButton(onClick = { confirmDelete = true }) {
                                Text(txt(R.string.acc_delete), color = GoFlowsColors.red)
                            }
                        }
                    }
                    if (onDelete == null) {
                        Text(txt(R.string.acc_has_records), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                    }
                } else if (existing?.isDefault == true) {
                    Text(txt(R.string.acc_default_locked), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val raw = openingValue?.let { roundToCurrency(it, currency) } ?: return@Button
                    val signed = if (type == AccountType.CREDIT_CARD) -raw else raw
                    onSave(name.trim(), type, currency, signed)
                },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
            ) {
                Text(txt(R.string.kaydet), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
            }
        }
    )

    if (confirmDelete && onDelete != null && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.acc_delete), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(existing.displayName, color = GoFlowsColors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(txt(R.string.sil), color = GoFlowsColors.red, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }
}

@Composable
internal fun dialogFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = GoFlowsColors.textPrimary,
    unfocusedTextColor = GoFlowsColors.textPrimary,
    focusedBorderColor = GoFlowsColors.accent,
    unfocusedBorderColor = GoFlowsColors.divider,
    focusedLabelColor = GoFlowsColors.accent,
    unfocusedLabelColor = GoFlowsColors.textSecondary,
    cursorColor = GoFlowsColors.accent,
    focusedPlaceholderColor = GoFlowsColors.textSecondary.copy(alpha = 0.6f),
    unfocusedPlaceholderColor = GoFlowsColors.textSecondary.copy(alpha = 0.6f)
)

// -----------------------------------------------------------------------------
// HESAP SEÇİCİ (işlem ve transfer düzenleyicileri)
// -----------------------------------------------------------------------------

@Composable
internal fun AccountPickerField(
    label: String,
    accounts: List<AccountUi>,
    selectedId: String?,
    onSelect: (AccountUi) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = accounts.firstOrNull { it.id == selectedId }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Box {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = true },
                shape = RoundedCornerShape(12.dp),
                color = GoFlowsColors.surface,
                border = BorderStroke(1.dp, if (selected != null) selected.color.copy(alpha = 0.6f) else GoFlowsColors.divider)
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selected != null) {
                        Icon(selected.type.icon, contentDescription = null, tint = selected.color, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        selected?.let { "${it.displayName} · ${it.currency.code}" } ?: "—",
                        color = GoFlowsColors.textPrimary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GoFlowsColors.textSecondary)
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = GoFlowsColors.card
            ) {
                accounts.forEach { account ->
                    DropdownMenuItem(
                        leadingIcon = { Icon(account.type.icon, contentDescription = null, tint = account.color) },
                        text = {
                            Text(
                                "${account.displayName} · ${account.currency.code}",
                                color = if (account.id == selectedId) GoFlowsColors.accent else GoFlowsColors.textPrimary,
                                fontSize = 14.sp
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(account)
                        }
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// TRANSFER DÜZENLEYİCİ
// -----------------------------------------------------------------------------

/**
 * İki hesap arasında para aktarımı (ör. TL hesabından € hesabına döviz alımı).
 * Transfer gelir veya gider sayılmaz; yalnızca hesap bakiyelerini değiştirir.
 */
@Composable
internal fun TransferEditorDialog(
    accounts: List<AccountUi>,
    existing: TransactionItem?,
    rates: ExchangeRates?,
    onSave: (TransactionItem) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val active = accounts.filter { !it.isArchived || it.id == existing?.accountId || it.id == existing?.transferToAccountId }
    var fromId by remember {
        mutableStateOf(existing?.accountId ?: active.firstOrNull()?.id)
    }
    var toId by remember {
        mutableStateOf(existing?.transferToAccountId ?: active.firstOrNull { it.id != fromId }?.id)
    }
    var amountText by remember {
        mutableStateOf(
            existing?.amount?.let { value ->
                AppCurrency.fromCode(existing?.currencyCode)?.let { formatMoneyInput(value, it) } ?: formatAmountForInput(value)
            } ?: ""
        )
    }
    var receivedText by remember {
        mutableStateOf(
            existing?.transferToAmount?.let { value ->
                active.firstOrNull { it.id == existing?.transferToAccountId }?.currency
                    ?.let { formatMoneyInput(value, it) } ?: formatAmountForInput(value)
            } ?: ""
        )
    }
    // Kullanıcı alınan tutarı elle değiştirdiyse kur önerisi artık üzerine yazmaz.
    var receivedEdited by remember { mutableStateOf(existing?.transferToAmount != null) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    // Geçmiş tarihli transfer girilebilsin (işlem formundaki tarih seçicinin aynısı).
    var timestamp by remember { mutableStateOf(existing?.timestampMillis ?: System.currentTimeMillis()) }

    val from = active.firstOrNull { it.id == fromId }
    val to = active.firstOrNull { it.id == toId }
    val sameCurrency = from != null && to != null && from.currency == to.currency
    val amount = parseMoneyInput(amountText)

    fun refreshSuggestion() {
        if (receivedEdited || from == null || to == null || sameCurrency) return
        val value = amount ?: run { receivedText = ""; return }
        AccountBalances.suggestTransferAmount(value, from.currency.code, to.currency.code, rates, to.currency.fractionDigits)
            ?.let { receivedText = formatMoneyInput(it, to.currency) }
    }

    val received = if (sameCurrency) amount else parseMoneyInput(receivedText)
    val sameAccount = fromId != null && fromId == toId
    val canSave = from != null && to != null && !sameAccount && amount != null && received != null

    KeyboardAwareDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = {
            Text(
                txt(if (existing == null) R.string.transfer_new else R.string.transfer_edit),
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
                AccountPickerField(
                    label = txt(R.string.transfer_from),
                    accounts = active,
                    selectedId = fromId,
                    onSelect = {
                        fromId = it.id
                        if (toId == it.id) toId = active.firstOrNull { other -> other.id != it.id }?.id
                        receivedEdited = false
                    }
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        if (input.length <= 16) {
                            amountText = input
                        }
                    },
                    singleLine = true,
                    label = { Text(txt(R.string.transfer_amount)) },
                    suffix = { Text(from?.currency?.symbol ?: "", color = GoFlowsColors.textSecondary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = dialogFieldColors(),
                    // Alandan çıkınca binlik ayraçlı yazılır ("60000" → "60.000,00").
                    modifier = Modifier.fillMaxWidth().onFocusChanged { state ->
                        val value = amount
                        if (!state.isFocused && value != null && from != null) amountText = formatMoneyInput(value, from.currency)
                    }
                )
                AccountPickerField(
                    label = txt(R.string.transfer_to),
                    accounts = active.filter { it.id != fromId },
                    selectedId = toId,
                    onSelect = {
                        toId = it.id
                        receivedEdited = false
                    }
                )
                if (!sameCurrency && from != null && to != null) {
                    OutlinedTextField(
                        value = receivedText,
                        onValueChange = { input ->
                            if (input.length <= 16) {
                                receivedText = input
                                receivedEdited = true
                            }
                        },
                        singleLine = true,
                        label = { Text(txt(R.string.transfer_received)) },
                        suffix = { Text(to.currency.symbol, color = GoFlowsColors.textSecondary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = dialogFieldColors(),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { state ->
                            val value = received
                            if (!state.isFocused && value != null && receivedEdited) receivedText = formatMoneyInput(value, to.currency)
                        }
                    )
                    // Girilen iki tutardan gerçekleşen kur; yoksa günlük kur gösterilir.
                    val effectiveRate = if (amount != null && received != null && amount > 0) received / amount
                    else rates?.convert(1.0, from.currency.code, to.currency.code)
                    if (effectiveRate != null && effectiveRate > 0) {
                        val (base, quote, rate) = if (effectiveRate >= 1) {
                            Triple(from.currency, to.currency, effectiveRate)
                        } else {
                            Triple(to.currency, from.currency, 1 / effectiveRate)
                        }
                        Text(
                            txt(R.string.transfer_rate, base.code, formatRateValue(rate), quote.code),
                            color = GoFlowsColors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                TransactionDateField(
                    timestampMillis = timestamp,
                    onPick = { timestamp = it }
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 120) note = it },
                    singleLine = true,
                    label = { Text(txt(R.string.transfer_note)) },
                    colors = dialogFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (sameAccount) {
                    Text(txt(R.string.transfer_same_account), color = GoFlowsColors.red, fontSize = 12.sp)
                }
                Text(txt(R.string.transfer_info), color = GoFlowsColors.textSecondary, fontSize = 11.sp)
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(txt(R.string.sil), color = GoFlowsColors.red)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val source = from ?: return@Button
                    val target = to ?: return@Button
                    // Tutarlar hesabın para biriminin basamağına yuvarlanır (JPY/KRW tam sayı).
                    val sent = amount?.let { roundToCurrency(it, source.currency) } ?: return@Button
                    val got = received?.let { roundToCurrency(it, target.currency) } ?: return@Button
                    onSave(
                        TransactionItem(
                            id = existing?.id ?: UUID.randomUUID().toString(),
                            title = txt(R.string.transfer),
                            amount = sent,
                            type = TransactionType.TRANSFER,
                            category = TransactionCategory.TRANSFER,
                            categoryId = TransactionCategory.TRANSFER.id,
                            currencyCode = source.currency.code,
                            accountId = source.id,
                            transferToAccountId = target.id,
                            transferToAmount = got,
                            paymentMethod = existing?.paymentMethod ?: PaymentMethod.DEBIT_CARD,
                            timestampMillis = timestamp,
                            note = note.trim()
                        )
                    )
                },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
            ) {
                Text(txt(R.string.kaydet), color = GoFlowsColors.onAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
            }
        }
    )

    // Tutar veya hesaplar değişince (elle düzenlenmemişse) karşı tutar güncel kurla önerilir.
    androidx.compose.runtime.LaunchedEffect(amountText, fromId, toId, receivedEdited, rates) {
        refreshSuggestion()
    }
}

private fun formatRateValue(value: Double): String =
    java.text.NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 4
        roundingMode = java.math.RoundingMode.HALF_UP
    }.format(value)

/** Hesap sayısı etiketi ("3 hesap"). */
internal fun accountCountLabel(count: Int): String = txtPlural(R.plurals.acc_count, count)
