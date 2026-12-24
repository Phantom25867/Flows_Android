package com.gokhan.goflows.ui.screen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.gokhan.goflows.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gokhan.goflows.data.accounts.AccountBalances
import com.gokhan.goflows.data.local.CategoryWithSubCategories
import com.gokhan.goflows.data.local.CategoryNameResolver
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.data.viewmodel.TransactionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.UUID
import kotlin.math.abs
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.Strings

/**
 * Tarama akışında çekilen fiş fotoğrafı. Bellek dostu çözünürlükle arka planda
 * çözümlenir ve gider sayfasının üst bölümünde gösterilir.
 */
@Composable
internal fun ScannedReceiptPhoto(path: String) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sampleSize = 1
                while (bounds.outWidth / (sampleSize * 2) >= 1080) sampleSize *= 2
                BitmapFactory.decodeFile(
                    path,
                    BitmapFactory.Options().apply { inSampleSize = sampleSize }
                )
            }.getOrNull()
        }
    }

    var showFullScreen by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .clickable { showFullScreen = true },
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = txt(R.string.cekilen_fis_fotografi),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = GoFlowsColors.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Text(
            text = txt(R.string.fis_fotografi_tam_ekran),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }

    if (showFullScreen && bitmap != null) {
        Dialog(onDismissRequest = { showFullScreen = false }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { showFullScreen = false },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = txt(R.string.fis_fotografi_tam_ekran_2),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

/** Düzenleyicinin ilk hâli ile karşılaştırmak için kullanılan form özeti. */
internal data class TransactionEditorSnapshot(
    val type: TransactionType,
    val amount: Double?,
    val title: String,
    val note: String,
    val category: TransactionCategory,
    val paymentMethod: PaymentMethod,
    val isRecurring: Boolean,
    val recurringFrequency: RecurringFrequency,
    val recurringDayOfWeek: Int,
    val recurringDayOfMonth: Int,
    val isAiScanned: Boolean,
    val categoryId: String,
    val subCategoryId: String?,
    val currencyCode: String,
    val accountId: String,
    val timestampMillis: Long
)

/**
 * Düzenleyicideki seçim çipleri. "Sabit / Tekrarlayan" ve "AI Fişli" aynı
 * bileşenden üretilir; böylece yükseklikleri ve görünümleri birebir aynıdır.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EditorToggleChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    iconOnly: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = { if (enabled) onLongClick?.invoke() }
            ),
        shape = RoundedCornerShape(8.dp),
        color = if (selected && enabled) accentColor.copy(alpha = 0.22f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected && enabled) accentColor else GoFlowsColors.divider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected && enabled) accentColor else GoFlowsColors.textSecondary.copy(alpha = if (enabled) 1f else 0.45f),
                modifier = Modifier.size(16.dp)
            )
            if (!iconOnly) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    color = if (selected && enabled) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary.copy(alpha = if (enabled) 1f else 0.45f),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TransactionEditorSheet(
    categoryViewModel: TransactionViewModel,
    initialType: TransactionType,
    existingItem: TransactionItem?,
    presetCategory: TransactionCategory? = null,
    categoryUsage: Map<TransactionCategory, Int>,
    currencyCode: String,
    accounts: List<AccountUi> = emptyList(),
    categoryUsageById: Map<String, Int>,
    expenseCategoryGroups: List<CategoryWithSubCategories>,
    incomeCategoryGroups: List<CategoryWithSubCategories>,
    frequentExpenseSubCategories: List<com.gokhan.goflows.data.local.entity.SubCategoryEntity>,
    frequentIncomeSubCategories: List<com.gokhan.goflows.data.local.entity.SubCategoryEntity>,
    scannedPhotoPath: String? = null,
    scannedTotalText: String? = null,
    initialTitle: String? = null,
    presetSubCategoryId: String? = null,
    presetCurrencyCode: String? = null,
    presetPaymentMethod: PaymentMethod? = null,
    /** Yeni kaydın tarihi (fişteki alışveriş günü); null ise şimdiki zaman. */
    presetTimestampMillis: Long? = null,
    showTypeSelector: Boolean = true,
    pendingExitRequest: Boolean = false,
    onCancelPendingExit: () -> Unit = {},
    onAmountImeDone: () -> Unit,
    onSave: (TransactionItem) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    onCustomCategoryDeleted: (String) -> Unit = {},
    /**
     * Kullanıcı bir aileye üyeyse dolu: "Aileye de ekle" açıkken kaydedilen yeni gelir/giderin
     * aileye eklenecek kopyası için çağrılır (kişisel kayıt [onSave] ile her zamanki gibi kaydedilir).
     */
    onAlsoAddToFamily: ((TransactionItem) -> Unit)? = null
) {
    val editorContext = LocalContext.current
    var showUnsavedDialog by remember { mutableStateOf(false) }

    var type by remember { mutableStateOf(existingItem?.type ?: initialType) }
    var isAiScanned by remember {
        mutableStateOf(existingItem?.isAiScanned ?: (scannedPhotoPath != null || !scannedTotalText.isNullOrBlank()))
    }
    var amountText by remember {
        mutableStateOf(
            existingItem?.amount?.takeIf { it > 0.0 }?.let {
                formatMoneyInput(it, AppCurrency.fromCode(existingItem?.currencyCode) ?: CurrencyPreference.main)
            }
                ?: scannedTotalText?.let { raw -> parseMoneyInput(raw)?.let { formatAmount(it, stripZeros = false, groupDigits = true) } ?: raw }
                ?: ""
        )
    }
    var title by remember { mutableStateOf(existingItem?.let { editableTitle(it.title) } ?: initialTitle.orEmpty()) }
    // İşlemin para birimi: mevcut kayıtta kendi birimi, yeni kayıtta ana para birimi.
    var selectedCurrency by remember {
        mutableStateOf(
            AppCurrency.fromCode(existingItem?.currencyCode)
                ?: AppCurrency.fromCode(presetCurrencyCode)
                ?: AppCurrency.fromCode(currencyCode)
                ?: CurrencyPreference.main
        )
    }
    var showCurrencyMenu by remember { mutableStateOf(false) }
    // Kaydın hesabı: mevcut kayıtta kendi hesabı, yeni kayıtta ana hesap (arşivliyse ilk açık hesap).
    var accountId by remember {
        mutableStateOf(
            existingItem?.accountId
                ?: accounts.firstOrNull { it.isDefault }?.id
                ?: accounts.firstOrNull()?.id
                ?: AccountBalances.DEFAULT_ACCOUNT_ID
        )
    }

    var note by remember { mutableStateOf(existingItem?.note ?: "") }
    var category by remember {
        mutableStateOf(
            existingItem?.category
                ?: presetCategory
                ?: TransactionCategory.entries
                    .filter { it.defaultType == initialType }
                    .maxByOrNull { categoryUsage[it] ?: 0 }
                ?: TransactionCategory.DINING
        )
    }
    var selectedCategoryId by remember(existingItem?.id, initialType, presetCategory, scannedPhotoPath) {
        mutableStateOf(
            if (scannedPhotoPath != null) "" else (existingItem?.categoryId ?: presetCategory?.id ?: category.id)
        )
    }
    var selectedSubCategoryId by remember(existingItem?.id, presetSubCategoryId) {
        mutableStateOf(existingItem?.subCategoryId ?: presetSubCategoryId)
    }

    LaunchedEffect(scannedPhotoPath, scannedTotalText, initialTitle, presetCategory, presetSubCategoryId, presetCurrencyCode) {
        val parsedScannedTotal = scannedTotalText?.let(::parseMoneyInput)
        if (parsedScannedTotal != null && parsedScannedTotal > 0.0) {
            amountText = formatMoneyInput(parsedScannedTotal, selectedCurrency)
            isAiScanned = true
        }
        if (scannedPhotoPath != null || !scannedTotalText.isNullOrBlank()) {
            isAiScanned = true
        }
        if (!initialTitle.isNullOrBlank()) {
            title = initialTitle
        }
        if (presetCategory != null) {
            category = presetCategory
            selectedCategoryId = presetCategory.id
        }
        if (presetSubCategoryId != null) {
            selectedSubCategoryId = presetSubCategoryId
        }
        if (existingItem == null) {
            AppCurrency.fromCode(presetCurrencyCode)?.let { selectedCurrency = it }
        }
    }
    var subCategoryDialogCategoryId by remember { mutableStateOf<String?>(null) }
    var categoryCreationStep by remember { mutableIntStateOf(0) }
    // Uzun basılan özel kategori / alt kategori: düzenleme ve silme penceresi için.
    var manageCategory by remember { mutableStateOf<com.gokhan.goflows.data.local.entity.CategoryEntity?>(null) }
    var manageSubCategory by remember { mutableStateOf<com.gokhan.goflows.data.local.entity.SubCategoryEntity?>(null) }
    var manageName by remember { mutableStateOf("") }
    var newCategoryName by remember { mutableStateOf("") }
    var newCategoryIconName by remember { mutableStateOf("category") }
    var newSubCategoryName by remember { mutableStateOf("") }
    var newSubCategoryIconName by remember { mutableStateOf("category") }
    var iconSearchQuery by remember { mutableStateOf("") }
    val categoryCreationScope = rememberCoroutineScope()
    val activeCategoryGroups = if (type == TransactionType.INCOME) incomeCategoryGroups else expenseCategoryGroups
    val orderedCategoryGroups = activeCategoryGroups.sortedWith(
        compareBy<CategoryWithSubCategories> {
            val isOther = it.category.id == "exp_general" || it.category.id == "inc_other"
            if (isOther) 1 else 0
        }.thenByDescending { categoryUsageById[it.category.id] ?: 0 }
         .thenBy { it.category.sortOrder }
    )
    val activeFrequentSubCategories = if (type == TransactionType.INCOME) {
        frequentIncomeSubCategories
    } else {
        frequentExpenseSubCategories
    }
    val frequentSubCategoryRanks = activeFrequentSubCategories.mapIndexed { index, subCategory ->
        subCategory.id to index
    }.toMap()
    val subCategoryDialogGroup = activeCategoryGroups.firstOrNull {
        it.category.id == subCategoryDialogCategoryId
    }
    val dialogSubCategories = remember(subCategoryDialogGroup, frequentSubCategoryRanks) {
        // "Diğer" alt kategorisi kullanım sıklığından bağımsız olarak her zaman en sonda durur.
        subCategoryDialogGroup?.subCategories.orEmpty().sortedWith(
            compareBy<com.gokhan.goflows.data.local.entity.SubCategoryEntity> {
                if (it.id.endsWith("_other")) 1 else 0
            }.thenBy { frequentSubCategoryRanks[it.id] ?: Int.MAX_VALUE }
                .thenBy { it.sortOrder }
        )
    }
    LaunchedEffect(type, activeCategoryGroups, categoryUsageById, scannedPhotoPath) {
        if (scannedPhotoPath == null && activeCategoryGroups.isNotEmpty() && activeCategoryGroups.none { it.category.id == selectedCategoryId }) {
            val bestCategory = activeCategoryGroups.maxWithOrNull(
                compareBy<CategoryWithSubCategories> { categoryUsageById[it.category.id] ?: 0 }
                    .thenByDescending { -it.category.sortOrder }
            )?.category ?: activeCategoryGroups.first().category
            selectedCategoryId = bestCategory.id
            category = TransactionCategory.fromId(bestCategory.id)
                ?: if (type == TransactionType.INCOME) TransactionCategory.SALARY else TransactionCategory.DINING
            if (presetSubCategoryId == null) {
                selectedSubCategoryId = null
            }
        }
    }
    var paymentMethod by remember { mutableStateOf<PaymentMethod?>(existingItem?.paymentMethod ?: presetPaymentMethod) }
    var isRecurring by remember { mutableStateOf(existingItem?.isRecurring ?: false) }
    var recurringFrequency by remember { mutableStateOf(existingItem?.recurringFrequency ?: RecurringFrequency.MONTHLY) }
    var recurringDayOfWeek by remember { mutableIntStateOf(existingItem?.recurringDayOfWeek ?: 1) }
    var recurringDayOfMonth by remember {
        mutableIntStateOf(existingItem?.recurringDayOfMonth ?: Calendar.getInstance().get(Calendar.DAY_OF_MONTH))
    }
    var showRecurringSettings by remember { mutableStateOf(false) }
    // Tekrar günü tekrar ayarlarından elle seçildiyse tarih değişikliği onu ezmez.
    var recurringDayEdited by remember { mutableStateOf(existingItem?.isRecurring == true) }
    // İşlemin tarihi: mevcut kayıtta kendi tarihi, yeni kayıtta şu an. Kullanıcı geçmiş bir günü seçebilir.
    var pickedTimestamp by remember { mutableLongStateOf(existingItem?.timestampMillis ?: presetTimestampMillis ?: System.currentTimeMillis()) }
    // "Aileye de ekle": yalnızca aile üyesi yeni gelir/gider eklerken görünür, varsayılan kapalı.
    var alsoAddToFamily by remember { mutableStateOf(false) }
    val familyOptionVisible = onAlsoAddToFamily != null && existingItem == null &&
        (type == TransactionType.EXPENSE || type == TransactionType.INCOME)
    var draftRecurringAmount by remember { mutableStateOf("") }
    var draftRecurringFrequency by remember { mutableStateOf(RecurringFrequency.MONTHLY) }
    var draftRecurringDayOfWeek by remember { mutableIntStateOf(1) }
    var draftRecurringDayOfMonth by remember { mutableIntStateOf(1) }
    var draftRecurringCategory by remember { mutableStateOf(TransactionCategory.DINING) }
    var draftRecurringPaymentMethod by remember { mutableStateOf(PaymentMethod.CREDIT_CARD) }
    var showRecurringCategoryMenu by remember { mutableStateOf(false) }

    // "İlk halinden sonra düzenleme yapıldı mı?" kontrolü: çıkış uyarısı buna göre gösterilir.
    fun currentSnapshot() = TransactionEditorSnapshot(
        type = type,
        amount = parseMoneyInput(amountText),
        title = title.trim(),
        note = note.trim(),
        category = category,
        paymentMethod = paymentMethod ?: PaymentMethod.CREDIT_CARD,
        isRecurring = isRecurring,
        recurringFrequency = recurringFrequency,
        recurringDayOfWeek = recurringDayOfWeek,
        recurringDayOfMonth = recurringDayOfMonth,
        isAiScanned = isAiScanned,
        categoryId = selectedCategoryId,
        subCategoryId = selectedSubCategoryId,
        currencyCode = selectedCurrency.code,
        accountId = accountId,
        timestampMillis = pickedTimestamp
    )
    val initialSnapshot = remember { currentSnapshot() }
    // Fişten gelen tutar ve fotoğraf ilk snapshot'a dahil olsa da kullanıcı
    // henüz kaydetmediği için bu taslak her çıkış türünde onay istemelidir.
    val isDirty = currentSnapshot() != initialSnapshot || scannedPhotoPath != null

    val keyboardController = LocalSoftwareKeyboardController.current

    // Başlık boşsa kategori adı kullanılır; özel kategoride bu, kullanıcının verdiği addır (yerleşik "Genel" değil).
    val customCategoryEntities = LocalCategoryEntities.current
    // Yerleşik kategorilerde başlık boş kalır; gösterilirken güncel dildeki kategori adı kullanılır.
    // Özel kategori adı kullanıcının kendi metni olduğu için kaydedilir.
    fun defaultTitle(): String =
        customCategoryEntities[selectedCategoryId]?.takeIf { it.type == type }?.nameKey.orEmpty()

    fun formatCurrentAmount() {
        val parsed = parseMoneyInput(amountText)
        if (parsed != null && parsed > 0.0) {
            amountText = formatMoneyInput(parsed, selectedCurrency)
        }
    }

    // Para birimi değişince alan yeni birimin ondalık basamağıyla yeniden yazılır (TRY "60.000,00" → JPY "60.000").
    LaunchedEffect(selectedCurrency) { formatCurrentAmount() }

    // Kaydedilen tutar para biriminin basamağına yuvarlanır: JPY/KRW'de kuruş saklanmaz.
    val parsedAmount = parseMoneyInput(amountText)?.let { roundToCurrency(it, selectedCurrency) } ?: 0.0
    val isValid = parsedAmount.isFinite() && parsedAmount > 0.0

    val handleBackOrClose = {
        if (isDirty) {
            showUnsavedDialog = true
        } else {
            onDismiss()
        }
    }

    BackHandler(enabled = true) {
        handleBackOrClose()
    }

    // Alt bardan başka bir menüye geçilmek istendiğinde de aynı uyarı akışı çalışır.
    LaunchedEffect(pendingExitRequest) {
        if (pendingExitRequest) {
            if (isDirty) {
                showUnsavedDialog = true
            } else {
                onDismiss()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GoFlowsColors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            // Kenardan kenara çizimde adjustResize pencereyi küçültmez; klavye açılınca alt
            // alanlar ve Kaydet düğmesi klavyenin üstüne itilir.
            .imePadding()
    ) {
        // Üst Başlık ve Kapat/Sil Butonları
        // Üstteki uygulama çubuğunun altında kalmasın diye 60dp + nefes payı bırakılır.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 66.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = handleBackOrClose) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = txt(R.string.kapat),
                    tint = GoFlowsColors.textPrimary
                )
            }

            Text(
                text = when {
                    existingItem != null -> txt(R.string.islemi_duzenle)
                    // Tür seçici yoksa başlık türü söyler.
                    !showTypeSelector -> txt(if (type == TransactionType.INCOME) R.string.gelir_ekle else R.string.gider_ekle)
                    else -> txt(R.string.yeni_islem_ekle)
                },
                color = GoFlowsColors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = txt(R.string.islemi_sil), tint = GoFlowsColors.red)
                }
            } else {
                Spacer(modifier = Modifier.width(48.dp))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showTypeSelector) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(GoFlowsColors.surface)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val incomeSelected = type == TransactionType.INCOME
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (incomeSelected) GoFlowsColors.green else Color.Transparent)
                            .clickable {
                                type = TransactionType.INCOME
                                selectedCategoryId = ""
                                selectedSubCategoryId = null
                                subCategoryDialogCategoryId = null
                                if (category.defaultType != TransactionType.INCOME) {
                                    category = TransactionCategory.SALARY
                                }
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            txt(R.string.gelir_3),
                            color = if (incomeSelected) Color.White else GoFlowsColors.textSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (!incomeSelected) GoFlowsColors.red else Color.Transparent)
                            .clickable {
                                type = TransactionType.EXPENSE
                                selectedCategoryId = ""
                                selectedSubCategoryId = null
                                subCategoryDialogCategoryId = null
                                if (category.defaultType != TransactionType.EXPENSE) {
                                    category = TransactionCategory.DINING
                                }
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            txt(R.string.gider_2),
                            color = if (!incomeSelected) Color.White else GoFlowsColors.textSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

        // Tarama akışında çekilen fiş fotoğrafı (üst bölüm) ve hemen altında tutar alanı.
        // Kayıtlı bir işlem yeniden açıldığında, cihazda duruyorsa kaydedilen fiş fotoğrafı da gösterilir.
        val savedReceiptPath = remember(existingItem?.receiptUri) {
            existingItem?.receiptUri?.takeIf { runCatching { java.io.File(it).isFile }.getOrDefault(false) }
        }
        val receiptPhotoPath = scannedPhotoPath ?: savedReceiptPath
        if (receiptPhotoPath != null) {
            ScannedReceiptPhoto(path = receiptPhotoPath)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top
        ) {
            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    if (input.length <= 16) amountText = input
                },
                modifier = Modifier
                    .weight(1f)
                    .height(68.dp)
                    .offset(y = (-4).dp)
                    .onFocusChanged { focusState ->
                        if (!focusState.isFocused) {
                            formatCurrentAmount()
                        }
                    },
                singleLine = true,
                label = { Text(txt(R.string.tutar)) },
                placeholder = { Text(formatMoneyInput(0.0, selectedCurrency), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = GoFlowsColors.textSecondary.copy(alpha = 0.5f)) },
                suffix = {
                    // Para birimi seçici: farklı birimde (ör. yurt dışı) harcama girilebilir.
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showCurrencyMenu = true }
                                .padding(start = 6.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(selectedCurrency.symbol, color = GoFlowsColors.textPrimary.copy(alpha = 0.9f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = txt(R.string.para_birimini_degistir),
                                tint = GoFlowsColors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showCurrencyMenu,
                            onDismissRequest = { showCurrencyMenu = false },
                            containerColor = GoFlowsColors.card
                        ) {
                            AppCurrency.byUsage.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${option.symbol}  ${option.displayName(Strings.locale)} (${option.code})",
                                            color = if (option == selectedCurrency) GoFlowsColors.accent else GoFlowsColors.textPrimary,
                                            fontSize = 14.sp
                                        )
                                    },
                                    onClick = {
                                        selectedCurrency = option
                                        showCurrencyMenu = false
                                    }
                                )
                            }
                        }
                    }
                },
                textStyle = LocalTextStyle.current.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Start
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        formatCurrentAmount()
                        keyboardController?.hide()
                        onAmountImeDone()
                    }
                ),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = GoFlowsColors.surface,
                    unfocusedContainerColor = GoFlowsColors.surface,
                    focusedBorderColor = if (type == TransactionType.INCOME) GoFlowsColors.green else GoFlowsColors.red,
                    unfocusedBorderColor = GoFlowsColors.divider,
                    focusedLabelColor = if (type == TransactionType.INCOME) GoFlowsColors.green else GoFlowsColors.red,
                    unfocusedLabelColor = GoFlowsColors.textSecondary,
                    focusedTextColor = GoFlowsColors.textPrimary,
                    unfocusedTextColor = GoFlowsColors.textPrimary
                )
            )
            Row(
                // Tutar alanıyla aynı yükseklik ve aynı dikey konum olsun. Tutar alanının
                // çerçevesi, etiketin yarısı kadar (yaklaşık 8 dp) aşağıdan başlar; bu yüzden
                // kutucuklar 8 dp içeriden başlatılır ve alt kenar değişmez.
                modifier = Modifier
                    .height(68.dp)
                    .offset(y = (-4).dp)
                    .padding(top = 8.dp)
                    .wrapContentWidth(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorToggleChip(
                    label = txt(R.string.ai_fisli),
                    icon = Icons.Default.AutoAwesome,
                    selected = isAiScanned,
                    accentColor = GoFlowsColors.accent,
                    onClick = { isAiScanned = !isAiScanned },
                    enabled = scannedPhotoPath != null || !scannedTotalText.isNullOrBlank() || existingItem?.isAiScanned == true,
                    modifier = Modifier.width(80.dp)
                )
                EditorToggleChip(
                    label = txt(R.string.sabit_tekrarlayan),
                    icon = Icons.Default.Repeat,
                    selected = isRecurring,
                    accentColor = GoFlowsColors.blue,
                    onClick = { isRecurring = !isRecurring },
                    onLongClick = {
                        draftRecurringAmount = parseMoneyInput(amountText)
                            ?.let { formatAmountForInput(it) }
                            .orEmpty()
                        draftRecurringFrequency = recurringFrequency
                        draftRecurringDayOfWeek = recurringDayOfWeek
                        draftRecurringDayOfMonth = recurringDayOfMonth
                        draftRecurringCategory = category
                        draftRecurringPaymentMethod = paymentMethod ?: PaymentMethod.CREDIT_CARD
                        showRecurringSettings = true
                    },
                    iconOnly = true,
                    modifier = Modifier.width(80.dp)
                )
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(txt(R.string.aciklama_istege_bagli)) },
            placeholder = { Text(txt(R.string.orn_migros_market_akaryakit)) },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = GoFlowsColors.surface,
                unfocusedContainerColor = GoFlowsColors.surface,
                focusedBorderColor = GoFlowsColors.accent,
                unfocusedBorderColor = GoFlowsColors.divider,
                focusedLabelColor = GoFlowsColors.accent,
                unfocusedLabelColor = GoFlowsColors.textSecondary,
                focusedTextColor = GoFlowsColors.textPrimary,
                unfocusedTextColor = GoFlowsColors.textPrimary
            )
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(txt(R.string.kategori), color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val categoryCardWidth = (maxWidth - 16.dp) / 3
                LazyHorizontalGrid(
                    rows = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(orderedCategoryGroups, key = { it.category.id }) { group ->
                        val categoryModel = TransactionCategory.fromId(group.category.id)
                        val accent = categoryModel?.accentColor ?: runCatching {
                            Color(android.graphics.Color.parseColor(group.category.colorHex))
                        }.getOrDefault(GoFlowsColors.accent)
                        val selected = selectedCategoryId == group.category.id
                        Surface(
                            modifier = Modifier
                                .width(categoryCardWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onLongClick = if (group.category.isCustom) {
                                        {
                                            manageName = group.category.nameKey
                                            manageCategory = group.category
                                        }
                                    } else null,
                                    onClick = {
                                    val newCatId = group.category.id
                                    val isSameCategory = selectedCategoryId == newCatId
                                    selectedCategoryId = newCatId
                                    // Özel kategoride yerleşik model yoktur; önceki yerleşik kategori (ör. Yemek) kalırsa
                                    // kayıt o kategorinin limitine sayılırdı.
                                    category = categoryModel ?: fallbackCategory(type)
                                    if (!isSameCategory) {
                                        selectedSubCategoryId = null
                                    }
                                    if (group.subCategories.isNotEmpty()) {
                                        subCategoryDialogCategoryId = newCatId
                                    }
                                    }
                                ),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) accent.copy(alpha = 0.22f) else GoFlowsColors.surface,
                            border = BorderStroke(1.dp, if (selected) accent else GoFlowsColors.divider)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    subCategoryIcon(group.category.iconName),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    CategoryNameResolver.resolve(LocalContext.current, group.category.nameKey),
                                    color = GoFlowsColors.textPrimary,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 2,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                    item(key = "create_custom_category") {
                        Surface(
                            modifier = Modifier
                                .width(categoryCardWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    newCategoryName = ""
                                    newCategoryIconName = "category"
                                    newSubCategoryName = ""
                                    newSubCategoryIconName = "category"
                                    iconSearchQuery = ""
                                    categoryCreationStep = 1
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = GoFlowsColors.surface,
                            border = BorderStroke(1.dp, GoFlowsColors.divider)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(GoFlowsColors.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = txt(R.string.kategori_ekle),
                                        tint = GoFlowsColors.onAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(txt(R.string.ekle), color = GoFlowsColors.onAccent, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
            // Özel kategorilerin uzun basınca düzenlenebildiği başka türlü fark edilmiyor.
            if (orderedCategoryGroups.any { it.category.isCustom }) {
                Text(
                    txt(R.string.ozel_kategori_basili_tut),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        if (subCategoryDialogGroup != null) {
            val dialogCategoryName = CategoryNameResolver.resolve(
                LocalContext.current,
                subCategoryDialogGroup.category.nameKey
            )
            val categoryModel = TransactionCategory.fromId(subCategoryDialogGroup.category.id)
            val accent = categoryModel?.accentColor ?: runCatching {
                Color(android.graphics.Color.parseColor(subCategoryDialogGroup.category.colorHex))
            }.getOrDefault(GoFlowsColors.accent)

            Dialog(
                onDismissRequest = { subCategoryDialogCategoryId = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.52f))
                        .clickable { subCategoryDialogCategoryId = null }
                ) {
                    val sheetMaxHeight = maxHeight
                    val bottomBarClearance = 96.dp
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = bottomBarClearance)
                            .heightIn(max = maxHeight * 0.78f)
                            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            .background(GoFlowsColors.card)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {},
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(top = 10.dp)
                                .width(38.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(GoFlowsColors.textSecondary.copy(alpha = 0.65f))
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    subCategoryIcon(subCategoryDialogGroup.category.iconName),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    dialogCategoryName,
                                    color = GoFlowsColors.textPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    txt(R.string.alt_kategori_sec),
                                    color = GoFlowsColors.textSecondary,
                                    fontSize = 13.sp
                                )
                                if (dialogSubCategories.any { it.isCustom }) {
                                    Text(
                                        txt(R.string.ozel_kategori_basili_tut),
                                        color = GoFlowsColors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IconButton(onClick = { subCategoryDialogCategoryId = null }) {
                                Icon(Icons.Default.Close, contentDescription = txt(R.string.kapat), tint = GoFlowsColors.textSecondary)
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            color = GoFlowsColors.divider
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = sheetMaxHeight * 0.58f)
                                .padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(dialogSubCategories, key = { it.id }) { subCategory ->
                                val isSelected = selectedSubCategoryId == subCategory.id
                                val subCategoryAccent = subCategoryAccentColor(subCategory.sortOrder)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onLongClick = if (subCategory.isCustom) {
                                                {
                                                    manageName = subCategory.nameKey
                                                    manageSubCategory = subCategory
                                                }
                                            } else null,
                                            onClick = {
                                                selectedSubCategoryId = subCategory.id
                                                subCategoryDialogCategoryId = null
                                            }
                                        ),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) accent.copy(alpha = 0.22f) else GoFlowsColors.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) accent else GoFlowsColors.divider
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = txt(R.string.secili),
                                                tint = accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                        } else {
                                            Icon(
                                                subCategoryIcon(subCategory.iconName),
                                                contentDescription = null,
                                                tint = subCategoryAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                        }
                                        Text(
                                            text = if (!subCategory.isCustom && subCategory.nameKey == "Diğer") txt(R.string.diger) else CategoryNameResolver.resolve(LocalContext.current, subCategory.nameKey),
                                            color = GoFlowsColors.textPrimary,
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            maxLines = 2,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Özel kategoriyi yeniden adlandır ya da sil (uzun basınca açılır).
        manageCategory?.let { target ->
            KeyboardAwareDialog(
                onDismissRequest = { manageCategory = null },
                title = { Text(txt(R.string.duzenle), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = manageName,
                            onValueChange = { manageName = it },
                            label = { Text(txt(R.string.kategori_adi)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = GoFlowsColors.textPrimary,
                                unfocusedTextColor = GoFlowsColors.textPrimary,
                                focusedBorderColor = GoFlowsColors.accent,
                                unfocusedBorderColor = GoFlowsColors.divider,
                                focusedLabelColor = GoFlowsColors.accent,
                                unfocusedLabelColor = GoFlowsColors.textSecondary
                            )
                        )
                        Text(txt(R.string.ozel_kategori_silme_notu), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = manageName.isNotBlank(),
                        onClick = {
                            val name = manageName
                            categoryCreationScope.launch {
                                categoryViewModel.updateCustomCategory(target.id, name, target.iconName)
                            }
                            manageCategory = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
                    ) { Text(txt(R.string.kaydet), fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                onCustomCategoryDeleted(target.id)
                                categoryCreationScope.launch {
                                    categoryViewModel.deleteCustomCategory(target.id, target.type)
                                }
                                if (selectedCategoryId == target.id) {
                                    selectedCategoryId = ""
                                    selectedSubCategoryId = null
                                }
                                manageCategory = null
                            }
                        ) { Text(txt(R.string.sil), color = GoFlowsColors.red, fontWeight = FontWeight.Bold) }
                        TextButton(onClick = { manageCategory = null }) {
                            Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                        }
                    }
                },
                containerColor = GoFlowsColors.card
            )
        }

        manageSubCategory?.let { target ->
            KeyboardAwareDialog(
                onDismissRequest = { manageSubCategory = null },
                title = { Text(txt(R.string.duzenle), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = manageName,
                            onValueChange = { manageName = it },
                            label = { Text(txt(R.string.alt_kategori_adi)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = GoFlowsColors.textPrimary,
                                unfocusedTextColor = GoFlowsColors.textPrimary,
                                focusedBorderColor = GoFlowsColors.accent,
                                unfocusedBorderColor = GoFlowsColors.divider,
                                focusedLabelColor = GoFlowsColors.accent,
                                unfocusedLabelColor = GoFlowsColors.textSecondary
                            )
                        )
                        Text(txt(R.string.ozel_alt_kategori_silme_notu), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = manageName.isNotBlank(),
                        onClick = {
                            val name = manageName
                            categoryCreationScope.launch {
                                categoryViewModel.updateCustomSubCategory(target.id, name, target.iconName)
                            }
                            manageSubCategory = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
                    ) { Text(txt(R.string.kaydet), fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                categoryCreationScope.launch {
                                    categoryViewModel.deleteCustomSubCategory(target.id)
                                }
                                if (selectedSubCategoryId == target.id) selectedSubCategoryId = null
                                manageSubCategory = null
                            }
                        ) { Text(txt(R.string.sil), color = GoFlowsColors.red, fontWeight = FontWeight.Bold) }
                        TextButton(onClick = { manageSubCategory = null }) {
                            Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                        }
                    }
                },
                containerColor = GoFlowsColors.card
            )
        }

        if (categoryCreationStep == 1) {
            KeyboardAwareDialog(
                onDismissRequest = { categoryCreationStep = 0 },
                title = { Text(txt(R.string.n_1_4_kategori_adini), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = newCategoryName,
                            onValueChange = { newCategoryName = it },
                            label = { Text(txt(R.string.kategori_adi)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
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
                    Button(
                        enabled = newCategoryName.isNotBlank(),
                        onClick = { categoryCreationStep = 2 },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
                    ) {
                        Text(txt(R.string.ileri_simge_sec), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { categoryCreationStep = 0 }) {
                        Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                    }
                },
                containerColor = GoFlowsColors.card
            )
        }

        if (categoryCreationStep == 2) {
            val filteredIcons = remember(iconSearchQuery) {
                if (iconSearchQuery.isBlank()) categoryIconOptions
                else categoryIconOptions.filter { it.name.contains(iconSearchQuery, ignoreCase = true) }
            }
            KeyboardAwareDialog(
                onDismissRequest = { categoryCreationStep = 0 },
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(txt(R.string.n_2_4_kategori_simgesini), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        OutlinedTextField(
                            value = iconSearchQuery,
                            onValueChange = { iconSearchQuery = it },
                            placeholder = { Text(txt(R.string.simge_ara), color = GoFlowsColors.textSecondary) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = GoFlowsColors.textPrimary,
                                unfocusedTextColor = GoFlowsColors.textPrimary,
                                focusedBorderColor = GoFlowsColors.accent,
                                unfocusedBorderColor = GoFlowsColors.divider
                            )
                        )
                    }
                },
                text = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(350.dp)
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredIcons, key = { it.name }) { iconOption ->
                                val isSelected = newCategoryIconName == iconOption.name
                                Surface(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            newCategoryIconName = iconOption.name
                                            iconSearchQuery = ""
                                            categoryCreationStep = 3
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) GoFlowsColors.accent.copy(alpha = 0.25f) else GoFlowsColors.surface,
                                    border = BorderStroke(1.dp, if (isSelected) GoFlowsColors.accent else GoFlowsColors.divider)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            iconOption.icon,
                                            contentDescription = iconOption.name,
                                            tint = if (isSelected) GoFlowsColors.accent else GoFlowsColors.textPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            iconSearchQuery = ""
                            categoryCreationStep = 3
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
                    ) {
                        Text(txt(R.string.ileri_alt_kategoriye_gec), color = GoFlowsColors.onAccent, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { categoryCreationStep = 1 }) {
                        Text(txt(R.string.geri), color = GoFlowsColors.textSecondary)
                    }
                },
                containerColor = GoFlowsColors.card
            )
        }

        if (categoryCreationStep == 3) {
            KeyboardAwareDialog(
                onDismissRequest = { categoryCreationStep = 0 },
                title = { Text(txt(R.string.n_3_4_alt_kategori), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = newSubCategoryName,
                            onValueChange = { newSubCategoryName = it },
                            label = { Text(txt(R.string.alt_kategori_adi)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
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
                    Button(
                        enabled = newSubCategoryName.isNotBlank(),
                        onClick = { categoryCreationStep = 4 },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
                    ) {
                        Text(txt(R.string.ileri_alt_kategori_simgesi), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                categoryCreationScope.launch {
                                    val catId = categoryViewModel.createCustomCategory(
                                        type = type,
                                        name = newCategoryName,
                                        iconName = newCategoryIconName,
                                        colorHex = ""
                                    )
                                    selectedCategoryId = catId
                                    category = fallbackCategory(type)
                                    selectedSubCategoryId = null
                                    categoryCreationStep = 0
                                }
                            }
                        ) {
                            Text(txt(R.string.atla_sadece_kategori), color = GoFlowsColors.orange)
                        }
                        TextButton(onClick = { categoryCreationStep = 2 }) {
                            Text(txt(R.string.geri), color = GoFlowsColors.textSecondary)
                        }
                    }
                },
                containerColor = GoFlowsColors.card
            )
        }

        if (categoryCreationStep == 4) {
            val filteredIcons = remember(iconSearchQuery) {
                if (iconSearchQuery.isBlank()) categoryIconOptions
                else categoryIconOptions.filter { it.name.contains(iconSearchQuery, ignoreCase = true) }
            }
            KeyboardAwareDialog(
                onDismissRequest = { categoryCreationStep = 0 },
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(txt(R.string.n_4_4_alt_kategori), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        OutlinedTextField(
                            value = iconSearchQuery,
                            onValueChange = { iconSearchQuery = it },
                            placeholder = { Text(txt(R.string.simge_ara), color = GoFlowsColors.textSecondary) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = GoFlowsColors.textPrimary,
                                unfocusedTextColor = GoFlowsColors.textPrimary,
                                focusedBorderColor = GoFlowsColors.accent,
                                unfocusedBorderColor = GoFlowsColors.divider
                            )
                        )
                    }
                },
                text = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(350.dp)
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredIcons, key = { it.name }) { iconOption ->
                                val isSelected = newSubCategoryIconName == iconOption.name
                                Surface(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            newSubCategoryIconName = iconOption.name
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) GoFlowsColors.accent.copy(alpha = 0.25f) else GoFlowsColors.surface,
                                    border = BorderStroke(1.dp, if (isSelected) GoFlowsColors.accent else GoFlowsColors.divider)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            iconOption.icon,
                                            contentDescription = iconOption.name,
                                            tint = if (isSelected) GoFlowsColors.accent else GoFlowsColors.textPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            categoryCreationScope.launch {
                                val catId = categoryViewModel.createCustomCategory(
                                    type = type,
                                    name = newCategoryName,
                                    iconName = newCategoryIconName,
                                    colorHex = ""
                                )
                                val subId = categoryViewModel.createCustomSubCategory(
                                    parentCategoryId = catId,
                                    name = newSubCategoryName,
                                    iconName = newSubCategoryIconName
                                )
                                selectedCategoryId = catId
                                category = fallbackCategory(type)
                                selectedSubCategoryId = subId
                                categoryCreationStep = 0
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent)
                    ) {
                        Text(txt(R.string.tamamla_kaydet), color = GoFlowsColors.onAccent, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { categoryCreationStep = 3 }) {
                        Text(txt(R.string.geri), color = GoFlowsColors.textSecondary)
                    }
                },
                containerColor = GoFlowsColors.card
            )
        }

        TransactionDateField(
            timestampMillis = pickedTimestamp,
            onPick = { picked ->
                pickedTimestamp = picked
                // Tekrar günü, kullanıcı ayrıca seçmediyse işlemin tarihinden gelir (bugünden değil).
                if (!recurringDayEdited) {
                    val cal = Calendar.getInstance().apply { timeInMillis = picked }
                    recurringDayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
                    recurringDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
                }
            }
        )

        // Hesap seçici yalnızca birden fazla hesap varsa (ya da kayıt başka bir hesaptaysa) görünür.
        val pickerAccounts = accounts + listOfNotNull(
            LocalAccounts.current[accountId]?.takeIf { current -> accounts.none { it.id == current.id } }
        )
        if (pickerAccounts.size > 1) {
            AccountPickerField(
                label = txt(R.string.acc_field),
                accounts = pickerAccounts,
                selectedId = accountId,
                onSelect = { account ->
                    // Tutar hesabın biriminde girilmişse yeni hesabın birimine geçilir; elle
                    // seçilmiş farklı bir birim (ör. yurt dışı harcaması) korunur.
                    val previous = pickerAccounts.firstOrNull { it.id == accountId }
                    if (previous == null || previous.currency == selectedCurrency) {
                        selectedCurrency = account.currency
                    }
                    accountId = account.id
                }
            )
        }

        // Not alanı: iOS ve web'de vardı, Android'de kaydediliyordu ama yazılamıyordu.
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(2000) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 1,
            maxLines = 4,
            label = { Text(txt(R.string.transfer_note)) },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = GoFlowsColors.surface,
                unfocusedContainerColor = GoFlowsColors.surface,
                focusedBorderColor = GoFlowsColors.accent,
                unfocusedBorderColor = GoFlowsColors.divider,
                focusedLabelColor = GoFlowsColors.accent,
                unfocusedLabelColor = GoFlowsColors.textSecondary,
                focusedTextColor = GoFlowsColors.textPrimary,
                unfocusedTextColor = GoFlowsColors.textPrimary
            )
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(txt(R.string.odeme_yontemi),  color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentMethod.entries.forEach { method ->
                    val selected = paymentMethod == method
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { paymentMethod = method },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) GoFlowsColors.cardActive else GoFlowsColors.surface,
                        border = BorderStroke(1.dp, if (selected) GoFlowsColors.accent else GoFlowsColors.divider)
                    ) {
                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                method.icon,
                                contentDescription = null,
                                tint = if (selected) GoFlowsColors.accent else GoFlowsColors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                method.label,
                                color = if (selected) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (familyOptionVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GoFlowsColors.surface)
                    .clickable { alsoAddToFamily = !alsoAddToFamily }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.FamilyRestroom,
                    contentDescription = null,
                    tint = if (alsoAddToFamily) GoFlowsColors.accent else GoFlowsColors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(txt(R.string.fam_also_add), color = GoFlowsColors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(txt(R.string.fam_also_add_hint), color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = alsoAddToFamily,
                    onCheckedChange = { alsoAddToFamily = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = GoFlowsColors.onAccent,
                        checkedTrackColor = GoFlowsColors.accent,
                        uncheckedThumbColor = GoFlowsColors.textSecondary,
                        uncheckedTrackColor = GoFlowsColors.cardActive
                    )
                )
            }
        }

        if (showRecurringSettings) {
            val weekDays = (1..7).map { weekdayName(it) }
            KeyboardAwareDialog(
                onDismissRequest = { showRecurringSettings = false },
                title = {
                    Text(
                        txt(R.string.tekrarlama_ayarlari),
                        color = GoFlowsColors.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = draftRecurringAmount,
                            // Ana tutar alanıyla aynı: binlik ayraçlı değer (ör. 1.250,50) olduğu gibi bırakılır,
                            // parseMoneyInput çözer. Noktayı virgüle çevirmek 1.250,5'i 1,25'e düşürüyordu.
                            onValueChange = { input ->
                                if (input.length <= 16) draftRecurringAmount = input
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(txt(R.string.tutar)) },
                            prefix = { Text(selectedCurrency.symbol, color = GoFlowsColors.textSecondary, fontSize = 20.sp) },
                            textStyle = LocalTextStyle.current.copy(
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            ),
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = GoFlowsColors.surface,
                                unfocusedContainerColor = GoFlowsColors.surface,
                                focusedTextColor = GoFlowsColors.textPrimary,
                                unfocusedTextColor = GoFlowsColors.textPrimary,
                                focusedBorderColor = if (type == TransactionType.INCOME) GoFlowsColors.green else GoFlowsColors.red,
                                unfocusedBorderColor = GoFlowsColors.divider,
                                focusedLabelColor = if (type == TransactionType.INCOME) GoFlowsColors.green else GoFlowsColors.red,
                                unfocusedLabelColor = GoFlowsColors.textSecondary
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RecurringFrequency.entries.forEach { frequency ->
                                FilterChip(
                                    modifier = Modifier.weight(1f),
                                    selected = draftRecurringFrequency == frequency,
                                    onClick = { draftRecurringFrequency = frequency },
                                    label = {
                                        Text(
                                            when (frequency) {
                                                RecurringFrequency.DAILY -> txt(R.string.gunluk)
                                                RecurringFrequency.WEEKLY -> txt(R.string.haftalik)
                                                RecurringFrequency.MONTHLY -> txt(R.string.aylik)
                                            },
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (type == TransactionType.INCOME) GoFlowsColors.green.copy(alpha = 0.22f) else GoFlowsColors.red.copy(alpha = 0.22f),
                                        selectedLabelColor = GoFlowsColors.textPrimary,
                                        labelColor = GoFlowsColors.textSecondary
                                    )
                                )
                            }
                        }
                        val isWeekly = draftRecurringFrequency == RecurringFrequency.WEEKLY
                        val hasDaySelection = draftRecurringFrequency != RecurringFrequency.DAILY
                        val selectedDayIndex = if (isWeekly) {
                            (draftRecurringDayOfWeek - 1).coerceIn(0, 6)
                        } else {
                            (draftRecurringDayOfMonth - 1).coerceIn(0, 30)
                        }
                        val dayCount = if (isWeekly) 7 else 31
                        if (hasDaySelection) key(isWeekly) {
                            val wheelState = rememberLazyListState(initialFirstVisibleItemIndex = selectedDayIndex)
                            val wheelFlingBehavior = rememberSnapFlingBehavior(
                                lazyListState = wheelState,
                                snapPosition = SnapPosition.Center
                            )
                            val centeredDayIndex by remember(wheelState) {
                                derivedStateOf {
                                    val layoutInfo = wheelState.layoutInfo
                                    val viewportCenter =
                                        (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                                    layoutInfo.visibleItemsInfo
                                        .minByOrNull { item ->
                                            abs(item.offset + item.size / 2 - viewportCenter)
                                        }
                                        ?.index ?: selectedDayIndex
                                }
                            }
                            LaunchedEffect(centeredDayIndex, isWeekly) {
                                if (isWeekly) draftRecurringDayOfWeek = centeredDayIndex + 1
                                else draftRecurringDayOfMonth = centeredDayIndex + 1
                            }
                            val wheelScope = rememberCoroutineScope()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(144.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(GoFlowsColors.surface)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .background(GoFlowsColors.accent.copy(alpha = 0.10f))
                                )
                                LazyColumn(
                                    state = wheelState,
                                    flingBehavior = wheelFlingBehavior,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    items(dayCount) { itemIndex ->
                                        val isSelected = itemIndex == centeredDayIndex
                                        val dayLabel = if (isWeekly) {
                                            weekDays[itemIndex]
                                        } else {
                                            (itemIndex + 1).toString()
                                        }
                                        val emphasis by animateFloatAsState(
                                            targetValue = if (isSelected) 1f else 0f,
                                            animationSpec = tween(durationMillis = 220),
                                            label = "recurring_wheel_emphasis"
                                        )
                                        val dayTextColor by animateColorAsState(
                                            targetValue = if (isSelected) {
                                                GoFlowsColors.accent
                                            } else {
                                                GoFlowsColors.textSecondary.copy(alpha = 0.55f)
                                            },
                                            animationSpec = tween(durationMillis = 220),
                                            label = "recurring_wheel_color"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .clickable {
                                                    wheelScope.launch {
                                                        wheelState.animateScrollToItem(itemIndex)
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = dayLabel,
                                                color = dayTextColor,
                                                fontSize = (20f + 20f * emphasis).sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Box {
                            OutlinedButton(
                                onClick = { showRecurringCategoryMenu = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, draftRecurringCategory.accentColor),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = draftRecurringCategory.accentColor.copy(alpha = 0.14f),
                                    contentColor = GoFlowsColors.textPrimary
                                )
                            ) {
                                Icon(draftRecurringCategory.icon, contentDescription = null, tint = draftRecurringCategory.accentColor)
                                Spacer(Modifier.width(8.dp))
                                Text(draftRecurringCategory.label)
                            }
                            DropdownMenu(
                                expanded = showRecurringCategoryMenu,
                                onDismissRequest = { showRecurringCategoryMenu = false },
                                containerColor = GoFlowsColors.card
                            ) {
                                TransactionCategory.entries
                                    .filter { it.defaultType == type }
                                    .sortedWith(
                                        compareByDescending<TransactionCategory> { categoryUsage[it] ?: 0 }
                                            .thenBy { it.ordinal }
                                    )
                                    .forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text(item.label, color = GoFlowsColors.textPrimary) },
                                        onClick = {
                                            draftRecurringCategory = item
                                            showRecurringCategoryMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                txt(R.string.odeme_yontemi),
                                color = GoFlowsColors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PaymentMethod.entries.forEach { method ->
                                    val selected = draftRecurringPaymentMethod == method
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { draftRecurringPaymentMethod = method },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) GoFlowsColors.cardActive else GoFlowsColors.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) GoFlowsColors.accent else GoFlowsColors.divider
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                method.icon,
                                                contentDescription = null,
                                                tint = if (selected) GoFlowsColors.accent else GoFlowsColors.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                method.label,
                                                color = if (selected) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                                                fontSize = 10.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = parseMoneyInput(draftRecurringAmount) != null,
                        onClick = {
                            amountText = formatMoneyInput(parseMoneyInput(draftRecurringAmount) ?: 0.0, selectedCurrency)
                            recurringFrequency = draftRecurringFrequency
                            recurringDayOfWeek = draftRecurringDayOfWeek
                            recurringDayOfMonth = draftRecurringDayOfMonth
                            recurringDayEdited = true
                            // Kategori yalnızca bu pencerede değiştirildiyse güncellenir; aksi halde
                            // seçili özel kategori ve alt kategori korunur.
                            if (draftRecurringCategory != category) {
                                category = draftRecurringCategory
                                selectedCategoryId = draftRecurringCategory.id
                                selectedSubCategoryId = null
                            }
                            paymentMethod = draftRecurringPaymentMethod
                            isRecurring = true
                            showRecurringSettings = false
                        }
                    ) {
                        Text(
                            txt(R.string.uygula),
                            color = if (type == TransactionType.INCOME) GoFlowsColors.green else GoFlowsColors.red,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRecurringSettings = false }) {
                        Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary, fontWeight = FontWeight.SemiBold)
                    }
                },
                containerColor = GoFlowsColors.card,
                tonalElevation = 8.dp
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Alt bar (68dp) + merkezdeki AI butonunun taşan kısmı için boşluk.
                .padding(top = 4.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    if (scannedPhotoPath != null) {
                        showUnsavedDialog = true
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GoFlowsColors.divider)
            ) {
                Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary, fontWeight = FontWeight.SemiBold)
            }

            Button(
                onClick = {
                    formatCurrentAmount()
                    val resolvedTitle = title.trim().ifEmpty { defaultTitle() }
                    val result = TransactionItem(
                        id = existingItem?.id ?: UUID.randomUUID().toString(),
                        title = resolvedTitle,
                        amount = parsedAmount,
                        type = type,
                        category = category,
                        categoryId = selectedCategoryId,
                        subCategoryId = selectedSubCategoryId,
                        currencyCode = selectedCurrency.code,
                        accountId = accountId,
                        receiptUri = scannedPhotoPath?.let { persistReceiptPhoto(editorContext, it) } ?: existingItem?.receiptUri,
                        paymentMethod = paymentMethod ?: PaymentMethod.CREDIT_CARD,
                        timestampMillis = pickedTimestamp,
                        isAiScanned = isAiScanned,
                        isRecurring = isRecurring,
                        recurringFrequency = recurringFrequency,
                        recurringDayOfWeek = recurringDayOfWeek,
                        recurringDayOfMonth = recurringDayOfMonth,
                        note = note.trim(),
                        recurringId = if (isRecurring) {
                            existingItem?.recurringId?.takeIf { it.isNotBlank() }
                                ?: if (existingItem?.isRecurring == true) existingItem.id else UUID.randomUUID().toString()
                        } else existingItem?.recurringId
                    )
                    onSave(result)
                    if (alsoAddToFamily && familyOptionVisible) onAlsoAddToFamily?.invoke(result)
                },
                enabled = isValid,
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (type == TransactionType.INCOME) GoFlowsColors.green else GoFlowsColors.red,
                    disabledContainerColor = GoFlowsColors.cardActive
                )
            ) {
                Text(txt(R.string.kaydet), color = if (isValid) Color.White else GoFlowsColors.textSecondary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = {
                showUnsavedDialog = false
                onCancelPendingExit()
            },
            title = {
                Text(
                    text = txt(R.string.islem_kaydedilmedi),
                    color = GoFlowsColors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = txt(R.string.islemi_kaydetmeden_cikiyorsunuz),
                    color = GoFlowsColors.textPrimary.copy(alpha = 0.85f),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsavedDialog = false
                        formatCurrentAmount()
                        val resolvedTitle = title.trim().ifEmpty { defaultTitle() }
                        val result = TransactionItem(
                            id = existingItem?.id ?: UUID.randomUUID().toString(),
                            title = resolvedTitle,
                            amount = parsedAmount,
                            type = type,
                            category = category,
                            categoryId = selectedCategoryId,
                            subCategoryId = selectedSubCategoryId,
                            currencyCode = selectedCurrency.code,
                            accountId = accountId,
                            receiptUri = scannedPhotoPath?.let { persistReceiptPhoto(editorContext, it) } ?: existingItem?.receiptUri,
                            paymentMethod = paymentMethod ?: PaymentMethod.CREDIT_CARD,
                            timestampMillis = pickedTimestamp,
                            isAiScanned = isAiScanned,
                            isRecurring = isRecurring,
                            recurringFrequency = recurringFrequency,
                            recurringDayOfWeek = recurringDayOfWeek,
                            recurringDayOfMonth = recurringDayOfMonth,
                            note = note.trim(),
                            recurringId = if (isRecurring) {
                                existingItem?.recurringId?.takeIf { it.isNotBlank() }
                                    ?: if (existingItem?.isRecurring == true) existingItem.id else UUID.randomUUID().toString()
                            } else existingItem?.recurringId
                        )
                        onSave(result)
                        if (alsoAddToFamily && familyOptionVisible) onAlsoAddToFamily?.invoke(result)
                    },
                    enabled = isValid,
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.accent),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(txt(R.string.kaydet), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        showUnsavedDialog = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.red),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(txt(R.string.kaydi_sil), fontWeight = FontWeight.Bold, color = GoFlowsColors.textPrimary)
                }
            },
            containerColor = GoFlowsColors.card,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

// =============================================================================
// SEKME 0: GENEL BAKIŞ VE 120HZ SÜRÜKLE-BIRAK KART DÜZENİ
// =============================================================================

/**
 * İşlemin gününü seçtiren alan. Saat korunur, yalnızca gün değişir; böylece
 * aynı gün içindeki sıralama bozulmaz. Gelecek günler seçilemez (planlı
 * ödemeler için tekrarlayan işlem kullanılır), ama zaten ileri tarihli bir
 * kayıt düzenleniyorsa o gün seçilebilir kalır.
 */
@Composable
internal fun TransactionDateField(
    timestampMillis: Long,
    onPick: (Long) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(txt(R.string.tarih), color = GoFlowsColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
                    android.app.DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            onPick(pickDay(timestampMillis, year, month, day))
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    ).apply {
                        datePicker.maxDate = maxOf(System.currentTimeMillis(), timestampMillis)
                    }.show()
                },
            shape = RoundedCornerShape(12.dp),
            color = GoFlowsColors.surface,
            border = BorderStroke(1.dp, GoFlowsColors.divider)
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                val label = if (isSameDay(timestampMillis, System.currentTimeMillis())) {
                    txt(R.string.bugun) + ", " + formatLocalized("dMMMMy", timestampMillis)
                } else {
                    formatLocalized("dMMMMyEEEE", timestampMillis)
                }
                Text(label, color = GoFlowsColors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Icon(Icons.Default.Edit, contentDescription = null, tint = GoFlowsColors.textSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** Saati koruyarak yalnızca günü değiştirir. */
internal fun pickDay(timestampMillis: Long, year: Int, month: Int, day: Int): Long =
    Calendar.getInstance().apply {
        timeInMillis = timestampMillis
        set(year, month, day)
    }.timeInMillis

internal fun isSameDay(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
        ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}
