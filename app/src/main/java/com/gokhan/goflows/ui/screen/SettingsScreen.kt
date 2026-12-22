package com.gokhan.goflows.ui.screen



import android.Manifest

import android.content.Context

import android.content.Intent

import android.content.pm.PackageManager

import android.graphics.Bitmap

import android.graphics.BitmapFactory

import android.net.Uri

import android.widget.Toast

import androidx.activity.compose.BackHandler

import androidx.activity.compose.rememberLauncherForActivityResult

import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.content.ClipData
import android.content.SharedPreferences
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableLongStateOf
import com.gokhan.goflows.data.backup.BackupValidation
import com.gokhan.goflows.data.backup.DriveApi
import com.gokhan.goflows.data.backup.DriveApiException
import com.gokhan.goflows.data.backup.DriveBackup
import com.gokhan.goflows.data.backup.DriveBackupFile
import com.gokhan.goflows.data.local.CategoryNameResolver
import com.gokhan.goflows.data.backup.DriveBackupWorker

import androidx.compose.foundation.BorderStroke

import androidx.compose.foundation.Image

import androidx.compose.foundation.background

import androidx.compose.foundation.border

import androidx.compose.foundation.clickable

import androidx.compose.foundation.layout.Arrangement

import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Source
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.ui.semantics.Role
import androidx.fragment.app.FragmentActivity
import com.gokhan.goflows.security.AppLock
import com.gokhan.goflows.ui.theme.AppTheme
import com.gokhan.goflows.ui.theme.ThemeMode
import com.gokhan.goflows.ui.theme.ThemeState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.ManageAccounts

import androidx.compose.foundation.layout.PaddingValues

import androidx.compose.foundation.layout.Row

import androidx.compose.foundation.layout.Spacer

import androidx.compose.foundation.layout.fillMaxSize

import androidx.compose.foundation.layout.fillMaxWidth

import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.layout.size

import androidx.compose.foundation.layout.statusBarsPadding

import androidx.compose.foundation.layout.width

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.foundation.text.KeyboardOptions

import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout

import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.CurrencyBitcoin

import androidx.compose.material.icons.filled.Backup

import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FamilyRestroom

import androidx.compose.material.icons.filled.CameraAlt

import androidx.compose.material.icons.filled.Check

import androidx.compose.material.icons.filled.ChevronRight

import androidx.compose.material.icons.filled.CloudDownload

import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PersonRemove

import androidx.compose.material.icons.filled.Edit

import androidx.compose.material.icons.filled.Email

import androidx.compose.material.icons.filled.Info

import androidx.compose.material.icons.filled.Language

import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Logout

import androidx.compose.material.icons.filled.Palette

import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.runtime.DisposableEffect
import com.gokhan.goflows.notifications.GoFlowsNotifications
import com.gokhan.goflows.data.reminders.DailyReminderSchedule
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Schedule
import com.gokhan.goflows.notifications.ReminderWorker
import androidx.compose.material.icons.filled.Public

import androidx.compose.material.icons.filled.Repeat

import androidx.compose.material.icons.filled.Save

import androidx.compose.material.icons.filled.Share

import androidx.compose.material.icons.filled.SwapHoriz

import androidx.compose.material.icons.filled.Tune

import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.LocationOn

import androidx.compose.material3.AlertDialog

import androidx.compose.material3.Button

import androidx.compose.material3.ButtonDefaults

import androidx.compose.material3.Card

import androidx.compose.material3.CardDefaults

import androidx.compose.material3.FilterChip

import androidx.compose.material3.FilterChipDefaults

import androidx.compose.material3.HorizontalDivider

import androidx.compose.material3.Icon

import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton

import androidx.compose.material3.IconButtonDefaults

import androidx.compose.material3.OutlinedTextField

import androidx.compose.material3.OutlinedTextFieldDefaults

import androidx.compose.material3.Slider

import androidx.compose.material3.SliderDefaults

import androidx.compose.material3.Switch

import androidx.compose.material3.SwitchDefaults

import androidx.compose.material3.Text

import androidx.compose.material3.TextButton

import androidx.compose.runtime.Composable

import androidx.compose.runtime.collectAsState

import androidx.compose.runtime.getValue

import androidx.compose.runtime.mutableIntStateOf

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.produceState

import androidx.compose.runtime.remember

import androidx.compose.runtime.rememberCoroutineScope

import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.asImageBitmap

import androidx.compose.ui.layout.ContentScale

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.text.input.KeyboardType

import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.ui.unit.Dp

import androidx.compose.ui.unit.TextUnit

import androidx.compose.ui.unit.dp

import androidx.compose.ui.unit.sp

import androidx.core.content.ContextCompat

import androidx.core.content.FileProvider

import com.gokhan.goflows.data.model.TransactionType
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.currency.pinnedFirst


import com.gokhan.goflows.settings.SettingsPreferences

import com.gokhan.goflows.settings.SettingsUiState

import kotlinx.coroutines.Dispatchers

import kotlinx.coroutines.launch

import kotlinx.coroutines.withContext

import java.io.File

import java.text.SimpleDateFormat

import java.util.Date

import java.util.Locale
import com.gokhan.goflows.R
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.txtPlural
import com.gokhan.goflows.i18n.AppLanguage
import com.gokhan.goflows.i18n.Strings
import android.app.Activity
import android.content.ContextWrapper



// =============================================================================

// SADELEŞTİRİLMİŞ AYARLAR EKRANI

// =============================================================================



/**

 * Profil ikonu ile açılan, tek sütunlu ve başparmak dostu Ayarlar ekranı.

 * Bazı tercihler mevcut ana ekran durumuyla köprülenir (para birimi, dil,

 * tek el modu, profil fotoğrafı) ki değişiklik anında tüm uygulamaya yansısın;

 * kalan tercihler Preferences DataStore'da saklanır.

 */

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    profileName: String,
    onUpdateProfileName: (String) -> Unit,
    profileEmail: String,
    onUpdateProfileEmail: (String) -> Unit,
    profilePhotoPath: String?,
    onUpdateProfilePhoto: (String?) -> Unit,
    currency: String,
    onUpdateCurrency: (String) -> Unit,
    country: String,
    onUpdateCountry: (String) -> Unit,
    ratesStatus: String = "",
    onRefreshRates: () -> Unit = {},
    transactions: List<TransactionItem>,
    onCreateBackup: suspend () -> String,
    onRestoreBackup: (String) -> Boolean,
    onClearAllData: () -> Unit,
    onNavigateToTab: (Int) -> Unit,
    onLogout: () -> Unit = {},
    /** Misafir modu: Ayarlar'da yalnızca CSV dışa aktarma ve çıkış etkin kalır. */
    guestMode: Boolean = false,
    /** Hesap şifreyle mi açıldı (silme onayında şifre istenir) yoksa yalnızca Google ile mi. */
    accountUsesPassword: Boolean = true,
    /** Hesabı ve buluttaki bütün veriyi siler; sonuç hata mesajıyla (başarıda null) döner. */
    onDeleteAccount: ((password: String, onResult: (String?) -> Unit) -> Unit)? = null,
    /** Firebase kullanıcısının kendi tercihleri (Drive bağlantısı burada tutulur). */
    userPrefs: SharedPreferences? = null,
    /** Aile bütçesi ekranını açar (Bütçe bölümündeki satır). */
    onOpenFamily: (() -> Unit)? = null,
    onOpenAccounts: (() -> Unit)? = null,
    onOpenInvestments: (() -> Unit)? = null,
    /** Fişten fiyat paylaşımı onayı (null = sorulmadı, kapalı sayılır); verilmezse satır gösterilmez. */
    sharePrices: Boolean? = null,
    onSharePricesChange: ((Boolean) -> Unit)? = null,
    /** Ürün aramasında ve paylaşılan fiyatlarda kullanılan şehir (null = tüm şehirler); verilmezse satır gösterilmez. */
    priceCity: String? = null,
    onPriceCityChange: ((String?) -> Unit)? = null
) {

    BackHandler(onBack = onBack)
    // Ürün araması şehri penceresi (Gizlilik bölümündeki "Şehir" satırı).
    var showPriceCityDialog by remember { mutableStateOf(false) }
    if (showPriceCityDialog && onPriceCityChange != null) {
        CityEditDialog(
            initial = priceCity,
            onDismiss = { showPriceCityDialog = false },
            onSave = { value ->
                showPriceCityDialog = false
                onPriceCityChange(value)
            }
        )
    }



    val context = LocalContext.current
    val customCategories = LocalCategoryEntities.current
    val subCategoriesById = LocalSubCategories.current
    val accountsById = LocalAccounts.current
    val uiLocale = Strings.locale
    val currentCurrency = AppCurrency.fromSetting(currency)
    val currentCountry = AppCountry.fromName(country)
    val currentLanguage = remember { AppLanguage.selected(context) }

    val settingsPrefs = remember(context) { SettingsPreferences(context) }

    val state by settingsPrefs.settings.collectAsState(initial = SettingsUiState())

    val scope = rememberCoroutineScope()

    // Bildirim izni durumu; sistem ayarlarından dönünce (ON_RESUME) yeniden okunur.
    var canPostNotifications by remember { mutableStateOf(GoFlowsNotifications.canPost(context)) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                canPostNotifications = GoFlowsNotifications.canPost(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        canPostNotifications = GoFlowsNotifications.canPost(context)
        if (granted) ReminderWorker.runNow(context)
    }
    /** İzni ister; kalıcı olarak reddedildiyse ya da uygulama bildirimleri kapalıysa sistem ayarını açar. */
    fun requestNotificationAccess() {
        val activity = context as? android.app.Activity
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        val needsRuntimePermission = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        val devicePrefs = context.getSharedPreferences("goflows_device", android.content.Context.MODE_PRIVATE)
        val askedBefore = devicePrefs.getBoolean("notification_permission_requested", false)
        val canShowDialog = activity != null &&
            (!askedBefore || androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, permission))
        if (needsRuntimePermission && canShowDialog) {
            devicePrefs.edit().putBoolean("notification_permission_requested", true).apply()
            notificationPermissionLauncher.launch(permission)
        } else {
            GoFlowsNotifications.openSystemSettings(context)
        }
    }



    var showProfileEdit by remember { mutableStateOf(false) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var showHorizonDialog by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showReminderTimeDialog by remember { mutableStateOf(false) }
    var isRegionalSettingsExpanded by remember { mutableStateOf(false) }
    var isBudgetSettingsExpanded by remember { mutableStateOf(false) }
    var isPrivacyExpanded by remember { mutableStateOf(false) }
    var isBackupExpanded by remember { mutableStateOf(false) }
    var isAccountExpanded by remember { mutableStateOf(false) }
    var isGeneralExpanded by remember { mutableStateOf(true) }
    var isBudgetExpanded by remember { mutableStateOf(true) }
    var isPrivacySectionExpanded by remember { mutableStateOf(true) }
    var isDataExpanded by remember { mutableStateOf(true) }
    var isAppearanceExpanded by remember { mutableStateOf(true) }
    var isThemeExpanded by remember { mutableStateOf(false) }
    var isAboutExpanded by remember { mutableStateOf(true) }
    var isSourcesExpanded by remember { mutableStateOf(false) }
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showCountryDialog by remember { mutableStateOf(false) }
    var isNotificationsExpanded by remember { mutableStateOf(false) }
    var resetStep by remember { mutableIntStateOf(0) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showDeleteAccount by remember { mutableStateOf(false) }



    // Kamera çekimi için geçici dosya

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }



    // 1. Galeriden Seçme Başlatıcısı

    val galleryLauncher = rememberLauncherForActivityResult(

        ActivityResultContracts.GetContent()

    ) { uri: Uri? ->

        if (uri != null) {
            scope.launch {
                val savedPath = saveOrientedAvatar(context, uri, guestMode)
                if (savedPath != null) {
                    onUpdateProfilePhoto(savedPath)
                    Toast.makeText(context, txt(R.string.profil_resmi_guncellendi), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, txt(R.string.gorsel_kaydedilemedi), Toast.LENGTH_SHORT).show()
                }
            }
        }

    }



    // 2. Kamerayla Çekme Başlatıcısı

    val cameraLauncher = rememberLauncherForActivityResult(

        ActivityResultContracts.TakePicture()

    ) { success: Boolean ->

        val file = pendingCameraFile
        if (success && file != null && file.exists() && file.length() > 0L) {
            scope.launch {
                val savedPath = saveOrientedAvatar(context, Uri.fromFile(file), guestMode)
                file.delete()
                if (savedPath != null) {
                    onUpdateProfilePhoto(savedPath)
                    Toast.makeText(context, txt(R.string.profil_resmi_guncellendi), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, txt(R.string.gorsel_kaydedilemedi), Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            file?.delete()
        }

        pendingCameraFile = null

    }



    val startCameraCapture: () -> Unit = {

        runCatching {

            val tempFile = File(File(context.cacheDir, "camera").apply { mkdirs() }, "temp_avatar_${System.currentTimeMillis()}.jpg")

            val uri = FileProvider.getUriForFile(

                context,

                "${context.packageName}.fileprovider",

                tempFile

            )

            pendingCameraFile = tempFile

            cameraLauncher.launch(uri)

        }.onFailure {

            Toast.makeText(context, txt(R.string.kamera_baslatilamadi), Toast.LENGTH_SHORT).show()

        }

    }



    // 3. Kamera İzni Başlatıcısı

    val cameraPermissionLauncher = rememberLauncherForActivityResult(

        ActivityResultContracts.RequestPermission()

    ) { granted: Boolean ->

        if (granted) {

            startCameraCapture()

        } else {

            Toast.makeText(context, txt(R.string.fotograf_cekmek_icin_kamera), Toast.LENGTH_SHORT).show()

        }

    }



    val lastVerifiedBackupMillis = userPrefs?.let { DriveBackup.lastBackupAt(it) } ?: 0L
    val backupTimeText = if (lastVerifiedBackupMillis > 0L) {

        // Arayüz dilinin tarih/saat biçimi (en-US: "Dec 16, 2026, 2:30 PM"; pt-BR: "16 de dez. de 2026 14:30").
        txt(R.string.son) + formatLocalized("yMMMdjmm", lastVerifiedBackupMillis)

    } else {

        txt(R.string.henuz_yedek_alinmadi)

    }



    // -------------------------------------------------------------------------
    // GOOGLE DRIVE
    // -------------------------------------------------------------------------
    var driveEmail by remember { mutableStateOf(userPrefs?.let { DriveBackup.connectedEmail(it) }) }
    var driveLastBackup by remember { mutableLongStateOf(userPrefs?.let { DriveBackup.lastBackupAt(it) } ?: 0L) }
    var driveBusy by remember { mutableStateOf(false) }
    var driveToken by remember { mutableStateOf<String?>(null) }
    var driveBackups by remember { mutableStateOf<List<DriveBackupFile>?>(null) }
    var driveRestoreTarget by remember { mutableStateOf<DriveBackupFile?>(null) }
    var showDriveDisconnect by remember { mutableStateOf(false) }
    // Google izin ekranı açıkken aktivite yeniden kurulursa (ör. karanlık mod) beklenen işlem kaybolmasın.
    var pendingDriveAction by rememberSaveable { mutableStateOf<DriveAction?>(null) }
    var driveAuto by remember { mutableStateOf(userPrefs?.let { DriveBackup.isAutoEnabled(it) } ?: false) }
    var driveAutoNeedsConsent by remember { mutableStateOf(userPrefs?.let { DriveBackup.autoNeedsConsent(it) } ?: false) }
    // Dosyadan geri yüklemede veri silinmeden önce onay istenir; seçilen dosya burada bekler.
    var pendingFileRestoreJson by remember { mutableStateOf<String?>(null) }

    fun driveError(e: Throwable) {
        android.util.Log.w("DriveBackup", "Drive işlemi başarısız", e)
        val message = if (e is DriveApiException || e is java.io.IOException) R.string.drive_ag_hatasi else R.string.drive_baglanti_hatasi
        Toast.makeText(context, txt(message), Toast.LENGTH_LONG).show()
    }

    fun runDrive(action: DriveAction, token: String) {
        val prefs = userPrefs ?: return
        driveBusy = true
        scope.launch {
            try {
                when (action) {
                    DriveAction.CONNECT -> {
                        driveEmail = DriveBackup.connect(prefs, token)
                        driveAutoNeedsConsent = false
                        Toast.makeText(context, txt(R.string.drive_baglandi), Toast.LENGTH_SHORT).show()
                    }
                    DriveAction.BACKUP -> {
                        if (driveEmail == null) driveEmail = DriveBackup.connect(prefs, token)
                        DriveBackup.backup(prefs, token, onCreateBackup())
                        driveLastBackup = DriveBackup.lastBackupAt(prefs)
                        driveAutoNeedsConsent = false
                        Toast.makeText(context, txt(R.string.drive_yedeklendi), Toast.LENGTH_SHORT).show()
                    }
                    DriveAction.LIST -> {
                        driveToken = token
                        driveBackups = DriveBackup.listBackups(token)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                driveError(e)
            } finally {
                driveBusy = false
            }
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val action = pendingDriveAction
        pendingDriveAction = null
        driveBusy = false
        val token = if (result.resultCode == android.app.Activity.RESULT_OK) {
            DriveBackup.tokenFromConsent(context, result.data)
        } else {
            null
        }
        // Kullanıcı hesap seçiminden vazgeçtiyse sessizce dönülür.
        if (action != null && token != null) runDrive(action, token)
    }

    /** Önce yetki alır (gerekirse Google hesap/izin ekranını açar), sonra işlemi yapar. */
    fun startDrive(action: DriveAction) {
        val activity = context as? android.app.Activity ?: return
        if (driveBusy || userPrefs == null) return
        driveBusy = true
        scope.launch {
            try {
                // Bağlıyken istek o hesaba sabitlenir (birden çok Google hesabında seçici çıkmaz).
                when (val auth = DriveBackup.authorize(activity, driveEmail)) {
                    is DriveBackup.Auth.Granted -> runDrive(action, auth.token)
                    is DriveBackup.Auth.NeedsConsent -> {
                        pendingDriveAction = action
                        driveConsentLauncher.launch(IntentSenderRequest.Builder(auth.intent).build())
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                driveBusy = false
                driveError(e)
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            // Büyük dosyalar ana iş parçacığında okunmasın, doğrulama da arka planda yapılsın.
            scope.launch {
                val json = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }.orEmpty()
                    } catch (e: Exception) {
                        e.printStackTrace()
                        ""
                    }
                }
                val problem = if (json.isBlank()) null else withContext(Dispatchers.IO) { BackupValidation.problemOf(json) }
                when {
                    json.isBlank() -> Toast.makeText(context, txt(R.string.dosya_okunamadi), Toast.LENGTH_SHORT).show()
                    problem != null -> Toast.makeText(context, txt(R.string.gecersiz_yedek_dosyasi), Toast.LENGTH_LONG).show()
                    else -> pendingFileRestoreJson = json
                }
            }
        }
    }



    Column(

        modifier = Modifier

            .fillMaxSize()

            .background(GoFlowsColors.background)

            .statusBarsPadding()

    ) {

        // Üst Geri Dönüş Çubuğu

        Row(

            modifier = Modifier

                .fillMaxWidth()

                .padding(horizontal = 8.dp, vertical = 8.dp),

            verticalAlignment = Alignment.CenterVertically

        ) {

            IconButton(onClick = onBack) {

                Icon(

                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,

                    contentDescription = txt(R.string.geri),

                    tint = GoFlowsColors.textPrimary

                )

            }

            Text(

                text = txt(R.string.ayarlar),

                color = GoFlowsColors.textPrimary,

                fontSize = 19.sp,

                fontWeight = FontWeight.Bold

            )

        }



        CompositionLocalProvider(LocalGuestLocked provides guestMode) {
        LazyColumn(

            modifier = Modifier.fillMaxSize(),

            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),

            verticalArrangement = Arrangement.spacedBy(10.dp)

        ) {

            // -----------------------------------------------------------------

            // ÜST PROFİL KARTI

            // -----------------------------------------------------------------

            item {

                Card(

                    modifier = Modifier.fillMaxWidth(),

                    shape = RoundedCornerShape(18.dp),

                    colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),

                    border = BorderStroke(1.dp, GoFlowsColors.divider)

                ) {

                    Row(

                        modifier = Modifier

                            .fillMaxWidth()

                            .padding(16.dp),

                        verticalAlignment = Alignment.CenterVertically,

                        horizontalArrangement = Arrangement.spacedBy(12.dp)

                    ) {

                        // Tıklanabilir Profil Simgesi -> Galeri / Kamera Seçeneği Açar

                        Box(

                            modifier = Modifier

                                .size(54.dp)

                                .then(if (LocalGuestLocked.current) Modifier else Modifier.clickable { showPhotoSourceDialog = true }),

                            contentAlignment = Alignment.Center

                        ) {

                            ProfileAvatarImage(

                                photoPath = profilePhotoPath,

                                profileName = profileName,

                                size = 52.dp,

                                backgroundColor = GoFlowsColors.accent,

                                fontSize = 16.sp

                            )

                            Box(

                                modifier = Modifier

                                    .align(Alignment.BottomEnd)

                                    .size(20.dp)

                                    .clip(CircleShape)

                                    .background(GoFlowsColors.surface)

                                    .border(1.dp, GoFlowsColors.divider, CircleShape),

                                contentAlignment = Alignment.Center

                            ) {

                                Icon(

                                    imageVector = Icons.Default.CameraAlt,

                                    contentDescription = txt(R.string.profil_resmini_degistir),

                                    tint = GoFlowsColors.accent,

                                    modifier = Modifier.size(11.dp)

                                )

                            }

                        }



                        Column(

                            modifier = Modifier

                                .weight(1f)

                                .then(if (LocalGuestLocked.current) Modifier else Modifier.clickable { showProfileEdit = true })
                        ) {

                            Text(

                                text = profileName,

                                color = GoFlowsColors.textPrimary,

                                fontSize = 16.sp,

                                fontWeight = FontWeight.Bold,

                                maxLines = 1,

                                overflow = TextOverflow.Ellipsis

                            )

                            Spacer(Modifier.height(2.dp))

                            if (LocalGuestLocked.current) GuestLockHint() else Text(
                                text = profileEmail,
                                color = GoFlowsColors.textSecondary,

                                fontSize = 12.sp,

                                maxLines = 1,

                                overflow = TextOverflow.Ellipsis

                            )

                        }



                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        FilledTonalIconButton(

                            onClick = { showProfileEdit = true },
                            enabled = !LocalGuestLocked.current,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(

                                containerColor = GoFlowsColors.surface

                            )

                        ) {

                            Icon(

                                imageVector = if (LocalGuestLocked.current) Icons.Default.Lock else Icons.Default.Edit,
                                contentDescription = txt(R.string.profili_duzenle),

                                tint = GoFlowsColors.accent,

                                modifier = Modifier.size(18.dp)

                            )

                        }

                        FilledTonalIconButton(
                            onClick = { showLogoutConfirm = true },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = GoFlowsColors.surface
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = txt(R.string.cikis_yap),
                                tint = GoFlowsColors.red,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // GÖRÜNÜM: tema modu + renk teması
            // -----------------------------------------------------------------
            item {
                SettingsSectionHeader(
                    title = txt(R.string.gorunum),
                    expanded = isAppearanceExpanded,
                    onClick = { isAppearanceExpanded = !isAppearanceExpanded }
                )
            }
            if (isAppearanceExpanded) {
                item {
                    SettingsCard {
                        // Diğer kartlar gibi: kapalıyken özet, dokununca altına açılan panel.
                        SettingsExpandableRow(
                            icon = Icons.Default.Palette,
                            title = txt(R.string.tema),
                            subtitle = txt(R.string.tema_aciklama),
                            summary = "${txt(ThemeState.mode.labelRes)} • ${txt(ThemeState.theme.labelRes)}",
                            expanded = isThemeExpanded,
                            onToggle = { isThemeExpanded = !isThemeExpanded }
                        ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            SettingsFieldLabel(txt(R.string.tema_modu))
                            ThemeModeSelector(
                                selected = ThemeState.mode,
                                onSelect = { ThemeState.setMode(context, it) }
                            )
                            if (LocalGuestLocked.current) GuestLockHint(modifier = Modifier.padding(top = 6.dp))
                            Spacer(Modifier.height(18.dp))
                            SettingsFieldLabel(txt(R.string.renk_temasi))
                            ThemePickerGrid(
                                selected = ThemeState.theme,
                                dark = ThemeState.isDark,
                                onSelect = {
                                    // Zaten seçili temaya tekrar dokunmak başlığı daraltır.
                                    if (it == ThemeState.theme) isThemeExpanded = false
                                    else ThemeState.setTheme(context, it)
                                }
                            )
                        }
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // GENEL TERCİHLER
            // -----------------------------------------------------------------
            item {
                SettingsSectionHeader(
                    title = txt(R.string.genel_tercihler),
                    expanded = isGeneralExpanded,
                    onClick = { isGeneralExpanded = !isGeneralExpanded }
                )
            }
            if (isGeneralExpanded) {
                item {
                    SettingsCard {
                        // Alt ayarlar girintili ayrı bir panelde gösterilir; böylece altındaki
                        // ana satırlar alt seçenek gibi görünmez.
                        SettingsExpandableRow(
                            icon = Icons.Default.Language,
                            title = txt(R.string.bolgesel_ayarlar),
                            subtitle = txt(R.string.para_birimi_dil_ve),
                            summary = "${currentCountry.displayName(uiLocale)} • ${currentCurrency.symbol}",
                            expanded = isRegionalSettingsExpanded,
                            onToggle = { isRegionalSettingsExpanded = !isRegionalSettingsExpanded }
                        ) {
                            SettingsSubRow(
                                icon = Icons.Default.AccountBalanceWallet,
                                title = txt(R.string.ana_para_birimi),
                                subtitle = "${currentCurrency.symbol}  ${currentCurrency.displayName(uiLocale)} (${currentCurrency.code})",
                                onClick = { showCurrencyDialog = true }
                            )
                            SettingsSubDivider()
                            SettingsSubRow(
                                icon = Icons.Default.CurrencyExchange,
                                title = txt(R.string.doviz_kurlari),
                                subtitle = ratesStatus.ifBlank { txt(R.string.farkli_para_birimindeki_islemler) },
                                value = txt(R.string.yenile),
                                onClick = onRefreshRates
                            )
                            SettingsSubDivider()
                            SettingsSubRow(
                                icon = Icons.Default.Translate,
                                title = txt(R.string.uygulama_dili),
                                subtitle = languageLabel(currentLanguage, context),
                                onClick = { showLanguageDialog = true }
                            )
                            SettingsSubDivider()
                            SettingsSubRow(
                                icon = Icons.Default.Public,
                                title = txt(R.string.ulke),
                                subtitle = currentCountry.displayName(uiLocale),
                                onClick = { showCountryDialog = true }
                            )
                        }
                    }
                }
                item {
                    SettingsCard {
                        val enabledCount = listOf(
                            state.budgetAlertsEnabled,
                            state.paymentRemindersEnabled,
                            state.dailyReminderEnabled
                        ).count { it }
                        SettingsExpandableRow(
                            icon = Icons.Default.NotificationsActive,
                            title = txt(R.string.bildirimler),
                            subtitle = txt(R.string.butce_ve_odeme_hatirlatici),
                            summary = when (enabledCount) {
                                0 -> txt(R.string.kapali)
                                3 -> txt(R.string.acik)
                                else -> txt(R.string.n_3_acik, enabledCount)
                            },
                            expanded = isNotificationsExpanded,
                            onToggle = { isNotificationsExpanded = !isNotificationsExpanded }
                        ) {
                            if (!canPostNotifications && enabledCount > 0) {
                                SettingsSubRow(
                                    icon = Icons.Default.NotificationsOff,
                                    title = txt(R.string.bildirim_izni_kapali),
                                    subtitle = txt(R.string.uyarilarin_telefonuna_gelmesi),
                                    value = txt(R.string.izin_ver),
                                    titleColor = GoFlowsColors.orange,
                                    onClick = { requestNotificationAccess() }
                                )
                                SettingsSubDivider()
                            }
                            SettingsSubSwitchRow(
                                icon = Icons.Default.NotificationsActive,
                                title = txt(R.string.butce_siniri_uyarilari),
                                subtitle = txt(R.string.kategori_limitinin_80_ine),
                                checked = state.budgetAlertsEnabled,
                                onCheckedChange = { checked ->
                                    scope.launch { settingsPrefs.setBudgetAlertsEnabled(checked) }
                                    if (checked && !canPostNotifications) requestNotificationAccess()
                                }
                            )
                            SettingsSubDivider()
                            SettingsSubSwitchRow(
                                icon = Icons.Default.Repeat,
                                title = txt(R.string.odeme_hatirlaticilari),
                                subtitle = txtPlural(R.plurals.sabit_odemeler_vadesinden_gun, state.storyHorizonDays),
                                checked = state.paymentRemindersEnabled,
                                onCheckedChange = { checked ->
                                    scope.launch { settingsPrefs.setPaymentRemindersEnabled(checked) }
                                    if (checked && !canPostNotifications) requestNotificationAccess()
                                }
                            )
                            SettingsSubDivider()
                            SettingsSubSwitchRow(
                                icon = Icons.Default.Schedule,
                                title = txt(R.string.gunluk_hatirlatici),
                                subtitle = txt(R.string.gunluk_hatirlatici_aciklama),
                                checked = state.dailyReminderEnabled,
                                onCheckedChange = { checked ->
                                    scope.launch { settingsPrefs.setDailyReminderEnabled(checked) }
                                    if (checked && !canPostNotifications) requestNotificationAccess()
                                }
                            )
                            if (state.dailyReminderEnabled) {
                                SettingsSubDivider()
                                SettingsSubRow(
                                    icon = Icons.Default.AccessTime,
                                    title = txt(R.string.gonderim_saati),
                                    value = DailyReminderSchedule.format(state.dailyReminderMinutes),
                                    onClick = { showReminderTimeDialog = true }
                                )
                            }
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // BÜTÇE
            // -----------------------------------------------------------------
            item {
                SettingsSectionHeader(
                    title = txt(R.string.butce),
                    expanded = isBudgetExpanded,
                    onClick = { isBudgetExpanded = !isBudgetExpanded }
                )
            }
            if (isBudgetExpanded) {
                // Hesaplar ve Yatırımlar Genel Bakış kartı gizlense de buradan açılabilir.
                if (onOpenAccounts != null || onOpenInvestments != null) {
                    item {
                        SettingsCard {
                            if (onOpenAccounts != null) {
                                SettingsNavRow(
                                    icon = Icons.Default.AccountBalanceWallet,
                                    title = txt(R.string.acc_title),
                                    subtitle = txt(R.string.acc_card_desc),
                                    onClick = onOpenAccounts
                                )
                            }
                            if (onOpenInvestments != null) {
                                SettingsNavRow(
                                    icon = Icons.Default.Insights,
                                    title = txt(R.string.inv_title),
                                    subtitle = txt(R.string.inv_card_desc),
                                    onClick = onOpenInvestments
                                )
                            }
                        }
                    }
                }
                if (onOpenFamily != null) {
                    item {
                        SettingsCard {
                            SettingsNavRow(
                                icon = Icons.Default.FamilyRestroom,
                                title = txt(R.string.fam_title),
                                subtitle = txt(R.string.fam_settings_subtitle),
                                onClick = onOpenFamily
                            )
                        }
                    }
                }
                item {
                    SettingsCard {
                        SettingsExpandableRow(
                            icon = Icons.Default.CalendarMonth,
                            title = txt(R.string.butce_ayarlari),
                            subtitle = txt(R.string.butce_donemi_ve_yaklasan),
                            summary = txt(R.string.gun, state.budgetStartDay),
                            expanded = isBudgetSettingsExpanded,
                            onToggle = { isBudgetSettingsExpanded = !isBudgetSettingsExpanded }
                        ) {
                            SettingsSubRow(
                                icon = Icons.Default.CalendarMonth,
                                title = txt(R.string.butce_donem_baslangici),
                                subtitle = txt(R.string.aylik_butce_dongusunun_basladigi),
                                value = txt(R.string.gun, state.budgetStartDay),
                                onClick = { showBudgetDialog = true }
                            )
                            SettingsSubDivider()
                            SettingsSubRow(
                                icon = Icons.Default.Repeat,
                                title = txt(R.string.yaklasan_odemeler),
                                subtitle = txt(R.string.odemeler_karti_ve_hatirlaticilar),
                                value = horizonLabel(state.storyHorizonDays),
                                onClick = { showHorizonDialog = true }
                            )
                            SettingsSubDivider()
                            SettingsSubSwitchRow(
                                icon = Icons.Default.Repeat,
                                title = txt(R.string.tekrarlayanlari_otomatik_isle),
                                subtitle = txt(R.string.tekrarlayanlari_otomatik_isle_aciklama),
                                checked = state.autoRecordRecurring,
                                onCheckedChange = { checked ->
                                    scope.launch { settingsPrefs.setAutoRecordRecurring(checked) }
                                }
                            )
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // GİZLİLİK
            // -----------------------------------------------------------------
            item {
                SettingsSectionHeader(
                    title = txt(R.string.gizlilik),
                    expanded = isPrivacySectionExpanded,
                    onClick = { isPrivacySectionExpanded = !isPrivacySectionExpanded }
                )
            }
            if (isPrivacySectionExpanded) {
                item {
                    SettingsCard {
                        SettingsExpandableRow(
                            icon = Icons.Default.VisibilityOff,
                            title = txt(R.string.gizlilik),
                            subtitle = txt(R.string.gizlilik_aciklama),
                            summary = when {
                                AppLock.enabled -> txt(R.string.kilit_etkin)
                                state.hideBalances -> txt(R.string.gizli)
                                else -> txt(R.string.gorunur)
                            },
                            expanded = isPrivacyExpanded,
                            onToggle = { isPrivacyExpanded = !isPrivacyExpanded }
                        ) {
                            SettingsSubSwitchRow(
                                icon = Icons.Default.VisibilityOff,
                                title = txt(R.string.bakiyeleri_gizle),
                                subtitle = txt(R.string.ana_ekranda_tutarlari_olarak),
                                checked = state.hideBalances,
                                onCheckedChange = { checked ->
                                    scope.launch { settingsPrefs.setHideBalances(checked) }
                                }
                            )
                            SettingsSubDivider()
                            SettingsSubSwitchRow(
                                icon = Icons.Default.Warning,
                                title = txt(R.string.cokme_raporlari),
                                subtitle = txt(R.string.cokme_raporlari_aciklama),
                                checked = state.crashReportsEnabled,
                                onCheckedChange = { checked ->
                                    scope.launch { settingsPrefs.setCrashReportsEnabled(checked) }
                                }
                            )
                            if (onSharePricesChange != null) {
                                SettingsSubDivider()
                                SettingsSubSwitchRow(
                                    icon = Icons.Default.Storefront,
                                    title = txt(R.string.share_prices_setting),
                                    subtitle = txt(R.string.share_prices_setting_desc),
                                    checked = sharePrices == true,
                                    onCheckedChange = onSharePricesChange
                                )
                            }
                            if (onPriceCityChange != null) {
                                SettingsSubDivider()
                                SettingsSubRow(
                                    icon = Icons.Default.LocationOn,
                                    title = txt(R.string.products_city),
                                    subtitle = txt(R.string.products_city_hint),
                                    value = priceCity ?: txt(R.string.products_all_cities),
                                    onClick = { showPriceCityDialog = true }
                                )
                            }
                            SettingsSubDivider()
                            SettingsSubSwitchRow(
                                icon = Icons.Default.Fingerprint,
                                title = txt(R.string.uygulama_kilidi),
                                subtitle = txt(R.string.uygulama_kilidi_aciklama),
                                checked = AppLock.enabled,
                                onCheckedChange = { checked ->
                                    val activity = context as? FragmentActivity
                                    when {
                                        // Ekran kilidi kaldırılmışsa kilit doğrulamasız kapatılabilir.
                                        !AppLock.isAvailable(context) -> if (checked) {
                                            Toast.makeText(context, txt(R.string.uygulama_kilidi_kullanilamaz), Toast.LENGTH_LONG).show()
                                        } else {
                                            AppLock.setEnabled(context, false)
                                        }
                                        activity != null -> AppLock.authenticate(
                                            activity = activity,
                                            title = txt(R.string.kimligini_dogrula),
                                            subtitle = txt(R.string.uygulama_kilidi)
                                        ) { ok -> if (ok) AppLock.setEnabled(context, checked) }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // HESAP: yedekleme, Google Drive, oturum
            // -----------------------------------------------------------------
            item {
                SettingsSectionHeader(
                    title = txt(R.string.hesap),
                    expanded = isDataExpanded,
                    onClick = { isDataExpanded = !isDataExpanded }
                )
            }
            if (isDataExpanded) {
                item {
                    SettingsCard(lockable = true) {
                        SettingsExpandableRow(
                            icon = Icons.Default.Backup,
                            title = txt(R.string.yedekleme_ve_disa_aktarma),
                            subtitle = backupTimeText,
                            guestAllowed = true,
                            expanded = isBackupExpanded,
                            onToggle = { isBackupExpanded = !isBackupExpanded }
                        ) {
                            SettingsSubRow(
                                icon = Icons.Default.Save,
                                title = txt(R.string.yedek_olustur),
                                subtitle = txt(R.string.tum_verilerini_json_dosyasi),
                                onClick = {
                                    scope.launch {
                                        val json = onCreateBackup()
                                        val ok = shareTextFile(
                                            context = context,
                                            fileName = "flows_yedek.json",
                                            mime = "application/json",
                                            content = json
                                        )
                                        // Paylaşım penceresi iptal edilebilir; "son yedek" yalnızca doğrulanan Drive yedeğinde yazılır.
                                        if (!ok) {
                                            Toast.makeText(context, txt(R.string.yedek_olusturulamadi), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                            SettingsSubDivider()
                            SettingsSubRow(
                                icon = Icons.Default.Email,
                                title = txt(R.string.yedegi_eposta_ile_gonder),
                                subtitle = profileEmail.ifBlank { txt(R.string.yedek_eposta_aciklama) },
                                onClick = {
                                    scope.launch {
                                        val json = onCreateBackup()
                                        val result = emailTextFile(
                                            context = context,
                                            to = profileEmail,
                                            subject = txt(R.string.yedek_eposta_konu),
                                            body = txt(R.string.yedek_eposta_metin),
                                            fileName = DriveBackup.backupFileName(),
                                            content = json
                                        )
                                        when (result) {
                                            EmailResult.SENT -> Unit
                                            EmailResult.NO_APP -> Toast.makeText(context, txt(R.string.eposta_uygulamasi_yok), Toast.LENGTH_LONG).show()
                                            EmailResult.FAILED -> Toast.makeText(context, txt(R.string.yedek_olusturulamadi), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                            SettingsSubDivider()
                            SettingsSubRow(
                                icon = Icons.Default.CloudDownload,
                                title = txt(R.string.yedekten_geri_yukle),
                                subtitle = txt(R.string.daha_once_disa_aktarilan),
                                onClick = {
                                    restoreLauncher.launch(arrayOf("application/json", "*/*"))
                                }
                            )
                            SettingsSubDivider()
                            SettingsSubRow(
                                icon = Icons.Default.Share,
                                title = txt(R.string.csv_olarak_disa_aktar),
                                    guestAllowed = true,
                                subtitle = txtPlural(R.plurals.kayit_excel_uyumlu_csv, transactions.size),
                                onClick = {
                                    val csv = buildTransactionsCsv(
                                        transactions = transactions,
                                        customCategories = customCategories,
                                        subCategoryName = { id ->
                                            subCategoriesById[id]?.let { sub ->
                                                if (sub.nameKey == "Diğer") txt(R.string.diger) else CategoryNameResolver.resolve(context, sub.nameKey)
                                            }.orEmpty()
                                        },
                                        accountName = { id -> accountsById[id]?.displayName ?: id }
                                    )
                                    val ok = shareTextFile(
                                        context = context,
                                        fileName = "flows_transactions.csv",
                                        mime = "text/csv",
                                        content = csv
                                    )
                                    if (!ok) {
                                        Toast.makeText(context, txt(R.string.csv_olusturulamadi), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            // Google Drive: bağlı değilse tek satır, bağlıysa yedekle / geri yükle / bağlantıyı kes.
                            if (userPrefs != null) {
                                val busyLabel = if (driveBusy) txt(R.string.drive_isleniyor) else null
                                SettingsSubDivider()
                                val email = driveEmail
                                if (email == null) {
                                    SettingsSubRow(
                                        icon = Icons.Default.AddToDrive,
                                        title = txt(R.string.drive_baglan),
                                        subtitle = txt(R.string.drive_baglan_aciklama),
                                        value = busyLabel,
                                        onClick = { startDrive(DriveAction.CONNECT) }
                                    )
                                } else {
                                    SettingsSubRow(
                                        icon = Icons.Default.CloudUpload,
                                        title = txt(R.string.drive_yedekle),
                                        subtitle = if (driveLastBackup > 0L) {
                                            txt(R.string.drive_son_yedek, email, formatLocalized("yMMMdjmm", driveLastBackup))
                                        } else {
                                            txt(R.string.drive_yedek_yok, email)
                                        },
                                        value = busyLabel,
                                        onClick = { startDrive(DriveAction.BACKUP) }
                                    )
                                    SettingsSubDivider()
                                    SettingsSubSwitchRow(
                                        icon = Icons.Default.CloudSync,
                                        title = txt(R.string.drive_otomatik_yedek),
                                        subtitle = if (driveAuto && driveAutoNeedsConsent) {
                                            txt(R.string.drive_otomatik_izin_gerekli)
                                        } else {
                                            txtPlural(R.plurals.drive_otomatik_aciklama, DriveBackup.AUTO_KEEP)
                                        },
                                        checked = driveAuto,
                                        onCheckedChange = { enabled ->
                                            DriveBackup.setAutoEnabled(userPrefs, enabled)
                                            DriveBackupWorker.sync(context, enabled)
                                            driveAuto = enabled
                                            driveAutoNeedsConsent = false
                                        }
                                    )
                                    SettingsSubDivider()
                                    SettingsSubRow(
                                        icon = Icons.Default.CloudDownload,
                                        title = txt(R.string.drive_geri_yukle),
                                        subtitle = txt(R.string.drive_geri_yukle_aciklama),
                                        onClick = { startDrive(DriveAction.LIST) }
                                    )
                                    SettingsSubDivider()
                                    SettingsSubRow(
                                        icon = Icons.Default.LinkOff,
                                        title = txt(R.string.drive_baglantiyi_kes),
                                        subtitle = email,
                                        onClick = { if (!driveBusy) showDriveDisconnect = true }
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    SettingsCard(lockable = true) {
                        SettingsExpandableRow(
                            icon = Icons.Default.ManageAccounts,
                            title = txt(R.string.oturum_ve_veriler),
                            subtitle = txt(R.string.verileri_sifirla_veya_oturumu),
                            expanded = isAccountExpanded,
                            onToggle = { isAccountExpanded = !isAccountExpanded }
                        ) {
                            SettingsSubRow(
                                icon = Icons.Default.DeleteForever,
                                title = txt(R.string.tum_verileri_sifirla),
                                subtitle = txt(R.string.tum_islemleri_limitleri_ve),
                                titleColor = GoFlowsColors.red,
                                // Misafirin verisi yalnızca bu cihazdadır; silebilmesi gerekir.
                                guestAllowed = true,
                                onClick = { resetStep = 1 }
                            )
                            SettingsSubDivider()
                            SettingsSubRow(
                                icon = Icons.AutoMirrored.Filled.Logout,
                                title = txt(R.string.hesaptan_cikis_yap),
                                subtitle = txt(R.string.oturumu_kapat_ve_giris),
                                titleColor = GoFlowsColors.red,
                                guestAllowed = true,
                                    onClick = { showLogoutConfirm = true }
                            )
                            if (onDeleteAccount != null) {
                                SettingsSubDivider()
                                SettingsSubRow(
                                    icon = Icons.Default.PersonRemove,
                                    title = txt(R.string.hesabi_sil),
                                    subtitle = txt(R.string.hesabi_sil_aciklama),
                                    titleColor = GoFlowsColors.red,
                                    onClick = { showDeleteAccount = true }
                                )
                            }
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // HAKKINDA
            // -----------------------------------------------------------------
            item {
                SettingsSectionHeader(
                    title = txt(R.string.hakkinda),
                    expanded = isAboutExpanded,
                    onClick = { isAboutExpanded = !isAboutExpanded }
                )
            }
            if (isAboutExpanded) {
                item {
                    SettingsCard {
                        SettingsInfoRow(
                            icon = Icons.Default.Info,
                            title = txt(R.string.surum),
                            value = remember { appVersionName(context) }
                        )
                        SettingsDivider()
                        SettingsExpandableRow(
                            icon = Icons.Default.Source,
                            title = txt(R.string.veri_kaynaklari),
                            subtitle = txt(R.string.veri_kaynaklari_aciklama),
                            expanded = isSourcesExpanded,
                            onToggle = { isSourcesExpanded = !isSourcesExpanded }
                        ) {
                            DataSources.forEachIndexed { index, source ->
                                if (index > 0) SettingsSubDivider()
                                SettingsSubRow(
                                    icon = source.icon,
                                    title = source.name,
                                    subtitle = txt(source.descriptionRes),
                                    onClick = { openUrl(context, source.url) }
                                )
                            }
                        }
                        SettingsDivider()
                        SettingsNavRow(
                            icon = Icons.Default.StarRate,
                            title = txt(R.string.uygulamayi_degerlendir),
                            subtitle = txt(R.string.uygulamayi_degerlendir_aciklama),
                            onClick = { openPlayStore(context) }
                        )
                        SettingsDivider()
                        SettingsNavRow(
                            icon = Icons.Default.Email,
                            title = txt(R.string.geri_bildirim_gonder),
                            subtitle = txt(R.string.geri_bildirim_aciklama),
                            onClick = { sendFeedbackEmail(context) }
                        )
                        SettingsDivider()
                        SettingsNavRow(
                            icon = Icons.Default.Lock,
                            title = txt(R.string.gizlilik_politikasi),
                            subtitle = txt(R.string.gizlilik_politikasi_aciklama),
                            onClick = { openUrl(context, privacyPolicyUrl()) }
                        )
                    }
                }
            }

        }
        }

    }



    // -------------------------------------------------------------------------

    // GOOGLE DRIVE DİYALOGLARI
    // -------------------------------------------------------------------------
    driveBackups?.let { backups ->
        AlertDialog(
            onDismissRequest = { driveBackups = null },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.drive_yedekler), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                if (backups.isEmpty()) {
                    Text(txt(R.string.drive_yedek_bulunamadi), color = GoFlowsColors.textSecondary, fontSize = 14.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(backups, key = { it.id }) { file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(GoFlowsColors.surface)
                                    .clickable { driveRestoreTarget = file }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Backup, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(20.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        formatLocalized("yMMMdjmm", file.modifiedAtMillis),
                                        color = GoFlowsColors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        android.text.format.Formatter.formatShortFileSize(context, file.sizeBytes) +
                                            if (DriveApi.isAutoBackup(file.name)) " • " + txt(R.string.drive_otomatik_etiket) else "",
                                        color = GoFlowsColors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = GoFlowsColors.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { driveBackups = null }) {
                    Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    pendingFileRestoreJson?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingFileRestoreJson = null },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.yedek_geri_yuklensin_mi), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Text(
                    txt(R.string.yedek_dosyadan_geri_yukle_uyari),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingFileRestoreJson = null
                    Toast.makeText(
                        context,
                        txt(if (onRestoreBackup(json)) R.string.yedek_geri_yuklendi else R.string.gecersiz_yedek_dosyasi),
                        Toast.LENGTH_LONG
                    ).show()
                }) {
                    Text(txt(R.string.geri_yukle), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFileRestoreJson = null }) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    driveRestoreTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { driveRestoreTarget = null },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.yedek_geri_yuklensin_mi), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Text(
                    txt(R.string.yedek_geri_yukle_uyari, formatLocalized("yMMMdjmm", target.modifiedAtMillis)),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val token = driveToken
                    driveRestoreTarget = null
                    driveBackups = null
                    if (token == null) return@TextButton
                    driveBusy = true
                    scope.launch {
                        try {
                            val json = DriveBackup.download(token, target.id)
                            val ok = json.isNotBlank() && onRestoreBackup(json)
                            Toast.makeText(
                                context,
                                txt(if (ok) R.string.yedek_geri_yuklendi else R.string.gecersiz_yedek_dosyasi),
                                Toast.LENGTH_LONG
                            ).show()
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            driveError(e)
                        } finally {
                            driveBusy = false
                        }
                    }
                }) {
                    Text(txt(R.string.geri_yukle), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { driveRestoreTarget = null }) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    if (showDriveDisconnect) {
        AlertDialog(
            onDismissRequest = { showDriveDisconnect = false },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.drive_baglanti_kesilsin_mi), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = { Text(txt(R.string.drive_baglanti_kes_uyari), color = GoFlowsColors.textSecondary, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showDriveDisconnect = false
                    val prefs = userPrefs ?: return@TextButton
                    scope.launch {
                        DriveBackupWorker.sync(context, false)
                        DriveBackup.disconnect(context, prefs)
                        driveAuto = false
                        driveAutoNeedsConsent = false
                        driveEmail = null
                        driveLastBackup = 0L
                        driveToken = null
                    }
                }) {
                    Text(txt(R.string.baglantiyi_kes), color = GoFlowsColors.red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDriveDisconnect = false }) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    // -------------------------------------------------------------------------
    // GALERİ VE KAMERA SEÇİM DİYALOĞU (PROFİL SİMGESİNE TIKLANINCA AÇILIR)

    // -------------------------------------------------------------------------

    if (showPhotoSourceDialog) {

        AlertDialog(

            onDismissRequest = { showPhotoSourceDialog = false },

            containerColor = GoFlowsColors.card,

            title = {

                Text(

                    text = txt(R.string.profil_resmi),

                    color = GoFlowsColors.textPrimary,

                    fontWeight = FontWeight.Bold,

                    fontSize = 17.sp

                )

            },

            text = {

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

                    // Seçenek 1: Galeri

                    Row(

                        modifier = Modifier

                            .fillMaxWidth()

                            .clip(RoundedCornerShape(12.dp))

                            .background(GoFlowsColors.surface)

                            .clickable {

                                showPhotoSourceDialog = false

                                galleryLauncher.launch("image/*")

                            }

                            .padding(horizontal = 14.dp, vertical = 12.dp),

                        verticalAlignment = Alignment.CenterVertically,

                        horizontalArrangement = Arrangement.spacedBy(12.dp)

                    ) {

                        Icon(

                            imageVector = Icons.Default.PhotoLibrary,

                            contentDescription = null,

                            tint = GoFlowsColors.accent,

                            modifier = Modifier.size(22.dp)

                        )

                        Column {

                            Text(

                                text = txt(R.string.galeriden_sec),

                                color = GoFlowsColors.textPrimary,

                                fontSize = 14.sp,

                                fontWeight = FontWeight.SemiBold

                            )

                            Text(

                                text = txt(R.string.cihazindaki_fotograflardan_birin),

                                color = GoFlowsColors.textSecondary,

                                fontSize = 11.5.sp

                            )

                        }

                    }



                    // Seçenek 2: Kamera

                    Row(

                        modifier = Modifier

                            .fillMaxWidth()

                            .clip(RoundedCornerShape(12.dp))

                            .background(GoFlowsColors.surface)

                            .clickable {

                                showPhotoSourceDialog = false

                                val granted = ContextCompat.checkSelfPermission(

                                    context,

                                    Manifest.permission.CAMERA

                                ) == PackageManager.PERMISSION_GRANTED

                                if (granted) {

                                    startCameraCapture()

                                } else {

                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)

                                }

                            }

                            .padding(horizontal = 14.dp, vertical = 12.dp),

                        verticalAlignment = Alignment.CenterVertically,

                        horizontalArrangement = Arrangement.spacedBy(12.dp)

                    ) {

                        Icon(

                            imageVector = Icons.Default.CameraAlt,

                            contentDescription = null,

                            tint = GoFlowsColors.blue,

                            modifier = Modifier.size(22.dp)

                        )

                        Column {

                            Text(

                                text = txt(R.string.kamerayla_cek),

                                color = GoFlowsColors.textPrimary,

                                fontSize = 14.sp,

                                fontWeight = FontWeight.SemiBold

                            )

                            Text(

                                text = txt(R.string.yeni_bir_profil_fotografi),

                                color = GoFlowsColors.textSecondary,

                                fontSize = 11.5.sp

                            )

                        }

                    }

                }

            },

            confirmButton = {},
            dismissButton = {

                TextButton(onClick = { showPhotoSourceDialog = false }) {

                    Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary)

                }

            }

        )

    }



    // -------------------------------------------------------------------------

    // DİĞER DİALOGLAR

    // -------------------------------------------------------------------------

    if (showProfileEdit) {

        ProfileEditDialog(

            initialName = profileName,

            initialEmail = profileEmail,

            onDismiss = { showProfileEdit = false },

            onSave = { name, email ->

                onUpdateProfileName(name)

                onUpdateProfileEmail(email)

                showProfileEdit = false

            }

        )

    }

    if (showCurrencyDialog) {
        AlertDialog(
            onDismissRequest = { showCurrencyDialog = false },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.para_birimi_secin), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // İlk açılışta seçilen para birimi en üstte, kalanı kullanım sırasıyla.
                    AppCurrency.pickerOrder(AppCurrency.fromCode(userPrefs?.getString(REGION_SETUP_CURRENCY_KEY, null))).forEach { cur ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onUpdateCurrency(cur.displayLabel)
                                    showCurrencyDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${cur.symbol}  ${cur.displayName(uiLocale)} (${cur.code})",
                                color = GoFlowsColors.textPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (currentCurrency == cur) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showCurrencyDialog = false }) {
                    Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.uygulama_dili_secin), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                // On dil küçük ekranda ya da yatayda sığmaz; liste kaydırılabilir.
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    showLanguageDialog = false
                                    if (lang != currentLanguage) {
                                        context.findActivity()?.let { AppLanguage.apply(it, lang) }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(languageLabel(lang, context), color = GoFlowsColors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            if (currentLanguage == lang) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    if (showCountryDialog) {
        AlertDialog(
            onDismissRequest = { showCountryDialog = false },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.ulke_secin), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // İlk açılışta seçilen ülke en üstte, kalanı alfabetik.
                    AppCountry.sortedFor(uiLocale)
                        .pinnedFirst(userPrefs?.getString(REGION_SETUP_COUNTRY_KEY, null)?.let { AppCountry.fromStorageOrNull(it) })
                        .forEach { cnt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onUpdateCountry(cnt.storageName)
                                    showCountryDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(cnt.displayName(uiLocale), color = GoFlowsColors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            if (currentCountry == cnt) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showCountryDialog = false }) {
                    Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    if (showHorizonDialog) {

        val options = listOf(

            Triple(3, txt(R.string.n_3_gun), txt(R.string.en_yakin_3_gunu)),

            Triple(7, txt(R.string.n_7_gun), txt(R.string.en_yakin_7_gunu)),

            Triple(30, txt(R.string.tum_ay), txt(R.string.tum_yaklasan_odemeleri_goster))

        )

        SingleChoiceDialog(

            title = txt(R.string.yaklasan_odemeler),

            options = options.map { it.second to it.third },

            selectedIndex = options.indexOfFirst { it.first == state.storyHorizonDays }

                .takeIf { it >= 0 } ?: 1,

            onSelect = { index ->

                scope.launch { settingsPrefs.setStoryHorizonDays(options[index].first) }

                showHorizonDialog = false

            },

            onDismiss = { showHorizonDialog = false }

        )

    }



    if (showBudgetDialog) {

        BudgetCategoryDialog(

            startDay = state.budgetStartDay,

            onStartDayChange = { day ->

                scope.launch { settingsPrefs.setBudgetStartDay(day) }

            },

            onManageCategories = {

                showBudgetDialog = false

                onNavigateToTab(2)

            },

            onDismiss = { showBudgetDialog = false }

        )

    }



    if (showReminderTimeDialog) {
        ReminderTimeDialog(
            selectedMinutes = state.dailyReminderMinutes,
            onSelect = { minutes ->
                scope.launch { settingsPrefs.setDailyReminderMinutes(minutes) }
                showReminderTimeDialog = false
            },
            onDismiss = { showReminderTimeDialog = false }
        )
    }

    if (resetStep == 1) {

        AlertDialog(

            onDismissRequest = { resetStep = 0 },

            containerColor = GoFlowsColors.card,

            title = { Text(txt(R.string.verileri_sifirla), color = GoFlowsColors.red, fontWeight = FontWeight.Bold) },

            text = {

                Text(

                    txt(R.string.tum_islemler_birikimler_ve),

                    color = GoFlowsColors.textSecondary,

                    fontSize = 14.sp

                )

            },

            confirmButton = {

                TextButton(onClick = { resetStep = 2 }) {

                    Text(txt(R.string.devam_et), color = GoFlowsColors.red, fontWeight = FontWeight.Bold)

                }

            },

            dismissButton = {

                TextButton(onClick = { resetStep = 0 }) {

                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)

                }

            }

        )

    }



    if (showDeleteAccount && onDeleteAccount != null) {
        DeleteAccountDialog(
            usesPassword = accountUsesPassword,
            onDismiss = { showDeleteAccount = false },
            onConfirm = onDeleteAccount
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = GoFlowsColors.card,
            title = { Text(txt(R.string.hesaptan_cikis_yap), color = GoFlowsColors.red, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    txt(R.string.cikis_yapmak_istiyor_musunuz),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirm = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoFlowsColors.red,
                        contentColor = Color.White
                    )
                ) {
                    Text(txt(R.string.cikis_yap), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)
                }
            }
        )
    }

    if (resetStep == 2) {

        AlertDialog(

            onDismissRequest = { resetStep = 0 },

            containerColor = GoFlowsColors.card,

            title = { Text(txt(R.string.son_onay), color = GoFlowsColors.red, fontWeight = FontWeight.Bold) },

            text = {

                Text(

                    txt(R.string.silme_islemini_onayliyor_musunuz),

                    color = GoFlowsColors.textSecondary,

                    fontSize = 14.sp

                )

            },

            confirmButton = {

                Button(

                    onClick = {

                        onClearAllData()

                        resetStep = 0

                        Toast.makeText(context, txt(R.string.tum_veriler_sifirlandi), Toast.LENGTH_SHORT).show()

                    },

                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoFlowsColors.red,
                        contentColor = Color.White
                    )

                ) {

                    Text(txt(R.string.evet_sifirla), fontWeight = FontWeight.Bold)

                }

            },

            dismissButton = {

                TextButton(onClick = { resetStep = 0 }) {

                    Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)

                }

            }

        )

    }

}



// =============================================================================

// ORTAK PROFİL AVATAR BİLEŞENİ VE DOSYA YARDIMCILARI

// =============================================================================



@Composable

internal fun ProfileAvatarImage(

    photoPath: String?,

    profileName: String,

    size: Dp,

    backgroundColor: Color,

    fontSize: TextUnit

) {

    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = photoPath) {

        value = if (photoPath.isNullOrBlank()) {

            null

        } else {

            withContext(Dispatchers.IO) {

                runCatching {

                    val file = File(photoPath)

                    if (!file.exists()) return@runCatching null

                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }

                    BitmapFactory.decodeFile(photoPath, bounds)

                    var sampleSize = 1

                    while (bounds.outWidth / (sampleSize * 2) >= 256 &&

                        bounds.outHeight / (sampleSize * 2) >= 256

                    ) {

                        sampleSize *= 2

                    }

                    BitmapFactory.decodeFile(

                        photoPath,

                        BitmapFactory.Options().apply { inSampleSize = sampleSize }

                    )

                }.getOrNull()

            }

        }

    }



    Box(

        modifier = Modifier

            .size(size)

            .clip(CircleShape)

            .background(backgroundColor),

        contentAlignment = Alignment.Center

    ) {

        if (bitmap != null) {

            Image(

                bitmap = bitmap!!.asImageBitmap(),

                contentDescription = txt(R.string.profil_resmi),

                modifier = Modifier.fillMaxSize(),

                contentScale = ContentScale.Crop

            )

        } else {

            Text(

                text = initialsOf(profileName),

                color = GoFlowsColors.textPrimary,

                fontWeight = FontWeight.ExtraBold,

                fontSize = fontSize

            )

        }

    }

}



/**
 * Profil fotoğrafını kaydeder: EXIF yönü uygulanmış, boyutu küçültülmüş JPEG olarak. Kamera ve galeri
 * fotoğrafları yan yatık görünmesin diye ham dosya kopyalanmaz. Başarıda dosya yolunu döndürür.
 */
private suspend fun saveOrientedAvatar(context: Context, source: Uri, guest: Boolean): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeOrientedBitmap(context, source) ?: return@runCatching null
            val target = File(profileAvatarDir(context, guest), "profile_avatar_${System.currentTimeMillis()}.jpg")
            target.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
            }
            bitmap.recycle()
            if (target.exists() && target.length() > 0L) {
                cleanupOldProfileAvatars(context, target)
                target.absolutePath
            } else {
                null
            }
        }.getOrNull()
    }

/**
 * Profil fotoğrafı klasörü. Misafirin fotoğrafı `avatars/guest` altında tutulur ki Android yedeğinden
 * dışlanabilsin ("yalnızca bu cihazda" sözü); diğer hesapların fotoğrafları `avatars` altındadır.
 */
internal fun profileAvatarDir(context: Context, guest: Boolean): File =
    File(context.filesDir, if (guest) PROFILE_AVATAR_GUEST_DIR else PROFILE_AVATAR_DIR).apply { mkdirs() }

internal const val PROFILE_AVATAR_DIR = "avatars"
internal const val PROFILE_AVATAR_GUEST_DIR = "avatars/guest"

private fun cleanupOldProfileAvatars(context: Context, keep: File) {
    // Eski sürümün kök klasördeki fotoğrafları ile yeni klasördeki eski fotoğraflar temizlenir.
    listOf(context.filesDir, keep.parentFile).filterNotNull().distinct().forEach { dir ->
        dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("profile_avatar_") && it.absolutePath != keep.absolutePath }
            ?.forEach { it.delete() }
    }
}



// =============================================================================

// AYARLAR SATIR VE DİYALOG BİLEŞENLERİ

// =============================================================================



@Composable

private fun SettingsSectionTitle(title: String) {

    Text(

        text = title,

        color = GoFlowsColors.accent,

        fontSize = 13.sp,

        fontWeight = FontWeight.Bold,

        modifier = Modifier.padding(start = 4.dp, top = 8.dp)

    )

}



/** Misafir modunda pasif Ayarlar satırları (true = kilitli). Satır yardımcıları bunu okur. */
internal val LocalGuestLocked = staticCompositionLocalOf { false }

/** Pasif satırda saydam kilit simgesi ve yanında kısa açıklama. */
@Composable
private fun GuestLockHint(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            Icons.Default.Lock,
            contentDescription = null,
            tint = GoFlowsColors.textSecondary.copy(alpha = 0.6f),
            modifier = Modifier.size(14.dp)
        )
        Text(
            txt(R.string.misafir_modunda_kapali),
            color = GoFlowsColors.textSecondary,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsCard(lockable: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(

        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(16.dp),

        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card),

        border = BorderStroke(1.dp, GoFlowsColors.divider)

    ) {

        // Yalnızca lockable kartlar misafir kilidini alır (Hesap); diğerleri açık kalır.
        CompositionLocalProvider(LocalGuestLocked provides (LocalGuestLocked.current && lockable)) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}
@Composable

private fun SettingsDivider() {

    HorizontalDivider(color = GoFlowsColors.divider, thickness = 1.dp, modifier = Modifier.padding(horizontal = 16.dp))

}



@Composable

private fun SettingsRowIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color = GoFlowsColors.accent
) {

    Box(

        modifier = Modifier

            .size(36.dp)

            .clip(RoundedCornerShape(10.dp))

            .background(GoFlowsColors.surface),

        contentAlignment = Alignment.Center

    ) {

        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))

    }

}



@Composable

private fun SettingsNavRow(

    icon: androidx.compose.ui.graphics.vector.ImageVector,

    title: String,

    subtitle: String? = null,

    value: String? = null,

    titleColor: Color = GoFlowsColors.textPrimary,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.ChevronRight,
    guestAllowed: Boolean = false,
    onClick: () -> Unit
) {

    val locked = LocalGuestLocked.current && !guestAllowed
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (locked) 0.5f else 1f)
            .then(if (locked) Modifier else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 16.dp, vertical = 14.dp),

        verticalAlignment = Alignment.CenterVertically,

        horizontalArrangement = Arrangement.spacedBy(12.dp)

    ) {

        // Tehlikeli işlemlerde (kırmızı başlık) ikon da aynı renkte olur.
        SettingsRowIcon(icon, tint = if (titleColor == GoFlowsColors.textPrimary) GoFlowsColors.accent else titleColor)

        Column(modifier = Modifier.weight(1f)) {

            Text(

                title,

                color = titleColor,

                fontSize = 14.sp,

                fontWeight = FontWeight.SemiBold,

                maxLines = 1,

                overflow = TextOverflow.Ellipsis

            )

            if (subtitle != null) {

                Text(

                    subtitle,

                    color = GoFlowsColors.textSecondary,

                    fontSize = 11.5.sp,

                    maxLines = 2,

                    overflow = TextOverflow.Ellipsis

                )

            }

        }

        if (value != null) {

            // Değer metni başlığa yer bırakacak şekilde sınırlandırılır (başlık kesilmesin).
            Text(
                value,
                color = GoFlowsColors.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 110.dp)
            )

        }

        if (locked) GuestLockHint() else Icon(trailingIcon, contentDescription = null, tint = GoFlowsColors.textSecondary, modifier = Modifier.size(20.dp))
    }

}

/** Açılır bir ayar satırının alt seçenekleri için girintili, sol kenarı vurgulu panel. */
@Composable
private fun SettingsSubPanel(content: @Composable ColumnScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 32.dp, end = 12.dp, bottom = 12.dp)
            .height(IntrinsicSize.Min)
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(1.dp))
                .background(GoFlowsColors.accent.copy(alpha = 0.5f))
        )
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(GoFlowsColors.background),
            content = content
        )
    }
}

/**
 * Açılır ayar grubu: ana satır + altında girintili alt panel. Ayarlar ekranındaki tüm
 * gruplar (Bölgesel Ayarlar, Bütçe, Görünüm, Yedekleme, Hesap) aynı yapıyı kullanır.
 */
@Composable
private fun SettingsExpandableRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    summary: String? = null,
    expanded: Boolean,
    onToggle: () -> Unit,
    titleColor: Color = GoFlowsColors.textPrimary,
    guestAllowed: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    SettingsNavRow(
        guestAllowed = guestAllowed,
        icon = icon,
        title = title,
        subtitle = subtitle,
        value = if (expanded) null else summary,
        titleColor = titleColor,
        trailingIcon = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
        onClick = onToggle
    )
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        SettingsSubPanel(content = content)
    }
}

/** Alt panel içinde açma/kapama anahtarlı satır. */
@Composable
private fun SettingsSubSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val locked = LocalGuestLocked.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (locked) 0.5f else 1f)
            .then(if (locked) Modifier else Modifier.clickable { onCheckedChange(!checked) })
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = GoFlowsColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = GoFlowsColors.textSecondary, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (locked) GuestLockHint(modifier = Modifier.padding(top = 2.dp))
        }
        Switch(
            checked = checked,
            onCheckedChange = { if (!locked) onCheckedChange(it) },
            enabled = !locked,
            colors = SwitchDefaults.colors(
                checkedTrackColor = GoFlowsColors.accent,
                checkedThumbColor = GoFlowsColors.onAccent,
                uncheckedTrackColor = GoFlowsColors.cardActive,
                uncheckedThumbColor = GoFlowsColors.textSecondary
            )
        )
    }
}

@Composable
private fun SettingsSubDivider() {
    HorizontalDivider(color = GoFlowsColors.divider, thickness = 1.dp, modifier = Modifier.padding(horizontal = 12.dp))
}

/** Alt panel satırı: ana satırlardan daha küçük ve sade, böylece hiyerarşi net görünür. */
/** Günlük hatırlatıcı saatini 15 dakikalık adımlarla (19:00–23:30) seçtiren diyalog. */
@Composable
private fun ReminderTimeDialog(
    selectedMinutes: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = { Text(txt(R.string.gonderim_saati), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                DailyReminderSchedule.options.forEach { minutes ->
                    val selected = minutes == selectedMinutes
                    Text(
                        text = DailyReminderSchedule.format(minutes),
                        color = if (selected) GoFlowsColors.accent else GoFlowsColors.textPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(minutes) }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }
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
private fun SettingsSubRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    titleColor: Color = GoFlowsColors.textPrimary,
    guestAllowed: Boolean = false,
    onClick: () -> Unit
) {
    val locked = LocalGuestLocked.current && !guestAllowed
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (locked) 0.5f else 1f)
            .then(if (locked) Modifier else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (titleColor == GoFlowsColors.textPrimary) GoFlowsColors.accent else titleColor,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, color = GoFlowsColors.textSecondary, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (value != null) {
            Text(
                value,
                color = GoFlowsColors.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 96.dp)
            )
        }
        if (locked) GuestLockHint() else Icon(Icons.Default.ChevronRight, contentDescription = null, tint = GoFlowsColors.textSecondary, modifier = Modifier.size(18.dp))
    }
}



@Composable

private fun ProfileEditDialog(

    initialName: String,

    initialEmail: String,

    onDismiss: () -> Unit,

    onSave: (String, String) -> Unit

) {

    var nameDraft by remember { mutableStateOf(initialName) }

    var emailDraft by remember { mutableStateOf(initialEmail) }



    val fieldColors = OutlinedTextFieldDefaults.colors(

        focusedBorderColor = GoFlowsColors.accent,

        unfocusedBorderColor = GoFlowsColors.divider,

        focusedTextColor = GoFlowsColors.textPrimary,

        unfocusedTextColor = GoFlowsColors.textPrimary,

        cursorColor = GoFlowsColors.accent,

        focusedLabelColor = GoFlowsColors.accent,

        unfocusedLabelColor = GoFlowsColors.textSecondary,

        focusedContainerColor = GoFlowsColors.surface,

        unfocusedContainerColor = GoFlowsColors.surface

    )



    KeyboardAwareDialog(

        onDismissRequest = onDismiss,

        containerColor = GoFlowsColors.card,

        title = { Text(txt(R.string.profili_duzenle), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },

        text = {

            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {

                OutlinedTextField(

                    value = nameDraft,

                    onValueChange = { nameDraft = it },

                    label = { Text(txt(R.string.ad_soyad)) },

                    singleLine = true,

                    colors = fieldColors,

                    modifier = Modifier.fillMaxWidth()

                )

                OutlinedTextField(

                    value = emailDraft,

                    onValueChange = { emailDraft = it },

                    label = { Text(txt(R.string.e_posta)) },

                    singleLine = true,

                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),

                    colors = fieldColors,

                    modifier = Modifier.fillMaxWidth()

                )

            }

        },

        confirmButton = {

            TextButton(

                onClick = {

                    val name = nameDraft.trim()

                    if (name.isNotBlank()) {

                        onSave(name, emailDraft.trim())

                    }

                }

            ) {

                Text(txt(R.string.kaydet), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)

            }

        },

        dismissButton = {

            TextButton(onClick = onDismiss) {

                Text(txt(R.string.vazgec), color = GoFlowsColors.textSecondary)

            }

        }

    )

}



@Composable

private fun SingleChoiceDialog(

    title: String,

    options: List<Pair<String, String>>,

    selectedIndex: Int,

    onSelect: (Int) -> Unit,

    onDismiss: () -> Unit

) {

    AlertDialog(

        onDismissRequest = onDismiss,

        containerColor = GoFlowsColors.card,

        title = { Text(title, color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },

        text = {

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {

                options.forEachIndexed { index, (label, desc) ->

                    val selected = index == selectedIndex

                    Row(

                        modifier = Modifier

                            .fillMaxWidth()

                            .clip(RoundedCornerShape(12.dp))

                            .background(if (selected) GoFlowsColors.cardActive else GoFlowsColors.surface)

                            .clickable { onSelect(index) }

                            .padding(horizontal = 14.dp, vertical = 12.dp),

                        verticalAlignment = Alignment.CenterVertically,

                        horizontalArrangement = Arrangement.SpaceBetween

                    ) {

                        Column(modifier = Modifier.weight(1f)) {

                            Text(label, color = GoFlowsColors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

                            Text(desc, color = GoFlowsColors.textSecondary, fontSize = 11.5.sp)

                        }

                        if (selected) {

                            Icon(Icons.Default.Check, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(18.dp))

                        }

                    }

                }

            }

        },

        confirmButton = {

            TextButton(onClick = onDismiss) {

                Text(txt(R.string.kapat), color = GoFlowsColors.textSecondary)

            }

        }

    )

}



@Composable

private fun BudgetCategoryDialog(

    startDay: Int,

    onStartDayChange: (Int) -> Unit,

    onManageCategories: () -> Unit,

    onDismiss: () -> Unit

) {

    var dayDraft by remember(startDay) { mutableIntStateOf(startDay.coerceIn(1, 28)) }



    AlertDialog(

        onDismissRequest = onDismiss,

        containerColor = GoFlowsColors.card,

        title = { Text(txt(R.string.butce_donem_baslangici), color = GoFlowsColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },

        text = {

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

                Text(

                    text = txt(R.string.her_ayin_gunu_yeni, dayDraft),

                    color = GoFlowsColors.textSecondary,

                    fontSize = 13.sp

                )

                Slider(

                    value = dayDraft.toFloat(),

                    onValueChange = {

                        // Sürüklerken yalnızca gösterilir; kayıt bırakılınca bir kez yazılır (her adımda yeniden çizim olmasın).
                        dayDraft = it.toInt().coerceIn(1, 28)

                    },
                    onValueChangeFinished = { onStartDayChange(dayDraft) },

                    valueRange = 1f..28f,

                    steps = 26,

                    colors = SliderDefaults.colors(

                        thumbColor = GoFlowsColors.accent,

                        activeTrackColor = GoFlowsColors.accent,

                        inactiveTrackColor = GoFlowsColors.surface

                    )

                )

                TextButton(onClick = onManageCategories) {

                    Text(txt(R.string.kategori_limitlerini_duzenle), color = GoFlowsColors.accent, fontWeight = FontWeight.SemiBold)

                }

            }

        },

        confirmButton = {

            TextButton(onClick = onDismiss) {

                Text(txt(R.string.tamam), color = GoFlowsColors.accent, fontWeight = FontWeight.Bold)

            }

        }

    )

}



// =============================================================================

// DIŞA AKTARMA YARDIMCILARI

// =============================================================================



private fun initialsOf(name: String): String =

    name.split(" ")

        .mapNotNull { it.firstOrNull()?.uppercase() }

        .take(2)

        .joinToString("")

        .ifBlank { "GF" }



private fun horizonLabel(days: Int): String = when (days) {

    3 -> txt(R.string.n_3_gun)

    7 -> txt(R.string.n_7_gun)

    30 -> txt(R.string.tum_ay)

    else -> txtPlural(R.plurals.gun_2, days)

}



/** Dil seçim listesinde gösterilen ad; "Cihaz dili" seçeneği o an etkin dili de belirtir. */
private fun languageLabel(language: AppLanguage, context: Context): String =
    if (language == AppLanguage.SYSTEM) {
        txt(R.string.cihaz_dili, AppLanguage.effective(context).nativeName)
    } else {
        language.nativeName
    }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}



/** Ülkenin sayı biçimine uygun ayraçlarla (bkz. [CsvFormat]) Excel uyumlu CSV üretir. */

private fun buildTransactionsCsv(
    transactions: List<TransactionItem>,
    customCategories: Map<String, com.gokhan.goflows.data.local.entity.CategoryEntity> = emptyMap(),
    subCategoryName: (String) -> String = { "" },
    accountName: (String) -> String = { it }
): String {

    val csv = CsvFormat.forLocale(CurrencyPreference.locale)

    fun escape(value: String): String = csv.escape(value)



    // ISO tarih (2026-12-16 14:30) her dildeki Excel'de tarih olarak okunur; "dd.MM.yyyy" ABD'de okunmuyordu.
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)

    return buildString {

        // UTF-8 BOM: masaüstü Excel'i onsuz dosyayı ANSI sanıyor, "Alimentação", "Żabka", "Ulaşım" bozuk görünüyordu.
        append('\uFEFF')

        appendLine(

            // Sütunlar iOS ve web'deki CSV ile aynı sırada.
            listOf(
                txt(R.string.tarih), txt(R.string.baslik), txt(R.string.kategori), txt(R.string.alt_kategori_adi),
                txt(R.string.tur), txt(R.string.tutar), txt(R.string.acc_currency), txt(R.string.acc_field),
                txt(R.string.odeme_yontemi), txt(R.string.tekrarlayan), txt(R.string.fam_tx_note)
            )

                .joinToString(csv.delimiter.toString()) { escape(it) }

        )

        transactions.forEach { item ->

            appendLine(

                listOf(

                    dateFormat.format(Date(item.timestampMillis)),

                    item.title,

                    categoryLabelOf(item, customCategories),

                    item.subCategoryId?.let(subCategoryName).orEmpty(),

                    when (item.type) {
                        TransactionType.INCOME -> txt(R.string.gelir)
                        TransactionType.EXPENSE -> txt(R.string.gider)
                        TransactionType.TRANSFER -> txt(R.string.transfer)
                    },

                    csv.amount(item.amount),

                    item.currencyCode,

                    item.transferToAccountId?.let { "${accountName(item.accountId)} → ${accountName(it)}" }
                        ?: accountName(item.accountId),

                    item.paymentMethod.label,

                    if (item.isRecurring) item.recurringFrequency.name else "-",

                    item.note

                ).joinToString(csv.delimiter.toString()) { escape(it) }

            )

        }

    }

}



/** Metni önbelleğe yazar ve sistem paylaşım sayfası üzerinden gönderir. */

internal fun shareTextFile(context: Context, fileName: String, mime: String, content: String): Boolean =

    try {

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }

        val file = File(exportDir, fileName)

        file.writeText(content, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

        val send = Intent(Intent.ACTION_SEND).apply {

            type = mime

            putExtra(Intent.EXTRA_STREAM, uri)

            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        }

        context.startActivity(Intent.createChooser(send, fileName))

        true

    } catch (e: Exception) {

        e.printStackTrace()

        false

    }

@Composable
private fun SettingsSectionHeader(
    title: String,
    expanded: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = GoFlowsColors.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = if (expanded) txt(R.string.daralt) else txt(R.string.genislet),
            tint = GoFlowsColors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

// =============================================================================
// GÖRÜNÜM SEÇİCİLERİ
// =============================================================================

/** Kart içindeki küçük alan başlığı ("Tema modu", "Renk teması"). */
@Composable
private fun SettingsFieldLabel(text: String) {
    Text(
        text,
        color = GoFlowsColors.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
    )
}

private val ThemeMode.icon: androidx.compose.ui.graphics.vector.ImageVector
    get() = when (this) {
        ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
        ThemeMode.LIGHT -> Icons.Default.LightMode
        ThemeMode.DARK -> Icons.Default.DarkMode
    }

/** Sistem / Açık / Koyu için bölümlü düğme; seçili bölüm vurgu rengiyle dolar. */
@Composable
private fun ThemeModeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val locked = LocalGuestLocked.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (locked) 0.5f else 1f)
            .clip(shape)
            .background(GoFlowsColors.surface)
            .border(1.dp, GoFlowsColors.divider, shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ThemeMode.entries.forEach { mode ->
            val isSelected = mode == selected
            val background by animateColorAsState(
                if (isSelected) GoFlowsColors.accent else Color.Transparent,
                label = "theme_mode_bg"
            )
            val content by animateColorAsState(
                if (isSelected) GoFlowsColors.onAccent else GoFlowsColors.textSecondary,
                label = "theme_mode_fg"
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(background)
                    .selectable(selected = isSelected, enabled = !locked, role = Role.RadioButton) { onSelect(mode) }
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(mode.icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    txt(mode.labelRes),
                    color = content,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** 10 tema, iki sütunlu önizleme kartları; önizleme etkin moda (açık/koyu) göre çizilir. */
@Composable
private fun ThemePickerGrid(selected: AppTheme, dark: Boolean, onSelect: (AppTheme) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppTheme.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { theme ->
                    ThemePreviewCard(
                        theme = theme,
                        dark = dark,
                        selected = theme == selected,
                        onClick = { onSelect(theme) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Temanın küçük bir ekran taslağı: zemin, kart, vurgu düğmesi ve gelir/gider renkleri. */
@Composable
private fun ThemePreviewCard(
    theme: AppTheme,
    dark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = theme.palette(dark)
    val shape = RoundedCornerShape(14.dp)
    val locked = LocalGuestLocked.current
    val borderColor by animateColorAsState(
        if (selected) GoFlowsColors.accent else GoFlowsColors.divider,
        label = "theme_card_border"
    )
    Column(
        modifier = modifier
            .alpha(if (locked) 0.5f else 1f)
            .clip(shape)
            .background(GoFlowsColors.surface)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .selectable(selected = selected, enabled = !locked, role = Role.RadioButton, onClick = onClick)
            .padding(8.dp)
    ) {
        val screenShape = RoundedCornerShape(10.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(screenShape)
                .background(p.background)
                .border(1.dp, p.divider, screenShape)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreviewBar(width = 30.dp, color = p.textPrimary.copy(alpha = 0.85f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(p.card)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(p.accent)
                )
                Spacer(Modifier.width(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    PreviewBar(width = 34.dp, color = p.textPrimary.copy(alpha = 0.75f))
                    PreviewBar(width = 22.dp, color = p.textSecondary.copy(alpha = 0.7f))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PreviewBar(width = 16.dp, color = p.income)
                Spacer(Modifier.width(4.dp))
                PreviewBar(width = 11.dp, color = p.expense)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .width(24.dp)
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(p.accent)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                txt(theme.labelRes),
                color = if (selected) GoFlowsColors.textPrimary else GoFlowsColors.textSecondary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 2.dp)
            )
            AnimatedVisibility(visible = selected, enter = fadeIn(), exit = fadeOut()) {
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(GoFlowsColors.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = GoFlowsColors.onAccent, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

@Composable
private fun PreviewBar(width: androidx.compose.ui.unit.Dp, color: Color) {
    Box(
        Modifier
            .width(width)
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(color)
    )
}

// =============================================================================
// HAKKINDA
// =============================================================================

/** Tıklanmayan bilgi satırı (ör. sürüm). */
@Composable
private fun SettingsInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsRowIcon(icon)
        Text(
            title,
            color = GoFlowsColors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Text(value, color = GoFlowsColors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** Yalnızca lisansı atıf isteyen kaynaklar (ExchangeRate-API, CoinGecko); ana ekranlarda kaynak adı gösterilmez. Adlar lisans metni olduğu için çevrilmez. */
private class DataSource(
    val name: String,
    @androidx.annotation.StringRes val descriptionRes: Int,
    val url: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private val DataSources = listOf(
    DataSource("Rates By Exchange Rate API", R.string.kaynak_doviz, "https://www.exchangerate-api.com", Icons.Default.CurrencyExchange),
    DataSource("Powered by CoinGecko", R.string.kaynak_kripto, "https://www.coingecko.com", Icons.Default.CurrencyBitcoin)
)

private fun appVersionName(context: Context): String = runCatching {
    val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    info.versionName
}.getOrNull() ?: "—"

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private const val PRIVACY_POLICY_URL = "https://flowsbudget.app/privacy/"

/** Gizlilik sayfası 10 dilde tek sayfadır; uygulama dilini ?lang= ile iletir (desteklenmeyen dil İngilizce açılır). */
private fun privacyPolicyUrl(): String {
    val code = Strings.locale.language.lowercase()
    val supported = setOf("tr", "en", "de", "fr", "es", "pt", "it", "pl", "ja", "ko")
    return "$PRIVACY_POLICY_URL?lang=${if (code in supported) code else "en"}"
}
private const val SUPPORT_EMAIL = "support@flowsbudget.app"

/**
 * Destek adresine e-posta taslağı açar. Gövdeye sürüm ve cihaz bilgisi eklenir ki
 * hata bildirimleri yanıtlanırken tekrar sorulmasın; kullanıcı göndermeden önce
 * görür ve silebilir. E-posta uygulaması yoksa adres gösterilir.
 */
private fun sendFeedbackEmail(context: Context) {
    val body = buildString {
        append("\n\n\n---\n")
        append("Flows ").append(appVersionName(context)).append('\n')
        append("Android ").append(android.os.Build.VERSION.RELEASE)
            .append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")\n")
        append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
    }
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, txt(R.string.geri_bildirim_konu))
        putExtra(Intent.EXTRA_TEXT, body)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, txt(R.string.e_posta_uygulamasi_yok, SUPPORT_EMAIL), Toast.LENGTH_LONG).show()
    }
}

/** Play Store uygulaması yoksa mağaza sayfası tarayıcıda açılır. */
private fun openPlayStore(context: Context) {
    val id = context.packageName
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { openUrl(context, "https://play.google.com/store/apps/details?id=$id") }
}

// =============================================================================
// YEDEK: E-POSTA VE DRIVE YARDIMCILARI
// =============================================================================

private enum class DriveAction { CONNECT, BACKUP, LIST }

private enum class EmailResult { SENT, NO_APP, FAILED }

/**
 * Yedeği e-posta ekiyle gönderir. Seçici (selector) yalnızca e-posta uygulamalarını listeler;
 * alıcı kullanıcının kendi adresidir. Ek, FileProvider URI'si ve okuma izniyle verilir.
 */
private fun emailTextFile(
    context: Context,
    to: String,
    subject: String,
    body: String,
    fileName: String,
    content: String
): EmailResult = try {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(exportDir, fileName)
    file.writeText(content, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        if (to.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(fileName, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
    }
    val mailApps = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")), 0)
    if (mailApps.isEmpty()) {
        EmailResult.NO_APP
    } else {
        context.startActivity(Intent.createChooser(send, subject))
        EmailResult.SENT
    }
} catch (e: Exception) {
    e.printStackTrace()
    EmailResult.FAILED
}
