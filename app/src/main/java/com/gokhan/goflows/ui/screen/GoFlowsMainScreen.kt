package com.gokhan.goflows.ui.screen

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.core.content.edit
import com.gokhan.goflows.R
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import com.gokhan.goflows.settings.BalancePrivacy
import com.gokhan.goflows.settings.OneHandedMode
import com.gokhan.goflows.settings.SettingsPreferences
import com.gokhan.goflows.settings.SettingsUiState
import com.gokhan.goflows.data.accounts.AccountBalances
import com.gokhan.goflows.data.investments.PriceRepository
import com.gokhan.goflows.data.accounts.AccountInfo
import com.gokhan.goflows.data.accounts.AccountMovement
import com.gokhan.goflows.data.local.CategoryWithSubCategories
import com.gokhan.goflows.data.local.CategoryNameResolver
import com.gokhan.goflows.data.local.DefaultCategoriesSeeder
import com.gokhan.goflows.data.local.GoFlowsDatabase
import com.gokhan.goflows.data.local.UserDataStore
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.currency.ExchangeRateRepository
import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.reminders.RecurringRecord
import com.gokhan.goflows.notifications.GoFlowsNotifications
import com.gokhan.goflows.notifications.ReminderWorker
import com.gokhan.goflows.data.reminders.UpcomingPayments
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gokhan.goflows.data.viewmodel.TransactionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.voice.VoiceExpenseParser
import com.gokhan.goflows.i18n.txtPlural
import com.gokhan.goflows.i18n.Strings
import androidx.annotation.StringRes

// -----------------------------------------------------------------------------
// TEMA RENKLERİ
// -----------------------------------------------------------------------------

internal object GoFlowsColors {
    val background = Color(0xFF0E1216)
    val surface = Color(0xFF151B22)
    val card = Color(0xFF182028)
    val cardActive = Color(0xFF253341)
    val green = Color(0xFF10B981)
    val red = Color(0xFFEF4444)
    val orange = Color(0xFFF59E0B)
    val blue = Color(0xFF38BDF8)
    val textSecondary = Color(0xFF94A3B8)
    val divider = Color(0xFF24303C)
}

// -----------------------------------------------------------------------------
// VERİ MODELLERİ - KARTLAR VE İŞLEMLER
// -----------------------------------------------------------------------------

enum class DashboardCardType(
    val id: String,
    @StringRes private val titleRes: Int,
    @StringRes private val descriptionRes: Int,
    val defaultExpanded: Boolean,
    val defaultVisible: Boolean
) {
    BUDGET("budget", R.string.butce, R.string.aylik_gelir_gider_ve, true, true),
    SAVINGS("savings", R.string.birikim, R.string.hedeflenen_birikim_ve_kumbara, false, true),
    PAYMENTS("payments", R.string.odemeler, R.string.yaklasan_faturalar_ve_sabit, false, true),
    ACCOUNTS("accounts", R.string.acc_title, R.string.acc_card_desc, false, true),
    INVESTMENTS("investments", R.string.inv_title, R.string.inv_card_desc, false, true),
    CARDS("cards", R.string.kartlarim, R.string.bu_ay_kredi_kartiyla, false, false),
    LIMITS("limits", R.string.kategori_limitleri, R.string.market_yakit_ve_fatura, true, false),
    GOALS("goals", R.string.finansal_hedefler, R.string.kisa_ve_uzun_vadeli, false, false);

    val title: String get() = txt(titleRes)
    val description: String get() = txt(descriptionRes)
}

data class DashboardCardItem(
    val type: DashboardCardType,
    val isExpanded: Boolean = type.defaultExpanded,
    val isVisible: Boolean = type.defaultVisible
)

enum class RecurringFrequency {
    DAILY, WEEKLY, MONTHLY
}

enum class PaymentMethod(@StringRes private val labelRes: Int, val icon: ImageVector) {
    CREDIT_CARD(R.string.kredi_karti, Icons.Default.CreditCard),
    DEBIT_CARD(R.string.banka_karti, Icons.Default.AccountBalance),
    CASH(R.string.nakit, Icons.Default.Payments);

    val label: String get() = txt(labelRes)
}

enum class TransactionCategory(
    val id: String,
    @StringRes private val labelRes: Int,
    val icon: ImageVector,
    val accentColor: Color,
    val defaultType: TransactionType
) {
    DINING("exp_dining", R.string.exp_dining, Icons.Default.Restaurant, Color(0xFFD97A66), TransactionType.EXPENSE),
    HOUSING("exp_housing", R.string.exp_housing, Icons.Default.Home, Color(0xFF9B87C5), TransactionType.EXPENSE),
    TRANSPORT("exp_transport", R.string.exp_transport, Icons.Default.DirectionsCar, Color(0xFFD99A48), TransactionType.EXPENSE),
    SHOPPING("exp_shopping", R.string.exp_shopping, Icons.Default.ShoppingBag, Color(0xFFC77F54), TransactionType.EXPENSE),
    SUBSCRIPTIONS("exp_subscriptions", R.string.exp_subscriptions, Icons.Default.Subscriptions, Color(0xFF8674B8), TransactionType.EXPENSE),
    HEALTH("exp_health", R.string.exp_health, Icons.Default.HealthAndSafety, Color(0xFFC86F72), TransactionType.EXPENSE),
    LIFESTYLE("exp_lifestyle", R.string.exp_lifestyle, Icons.Default.Celebration, Color(0xFFA17CB7), TransactionType.EXPENSE),
    FINANCE("exp_finance", R.string.exp_finance, Icons.Default.AccountBalance, Color(0xFF71869B), TransactionType.EXPENSE),
    FAMILY("exp_family", R.string.exp_family, Icons.Default.FamilyRestroom, Color(0xFFC27B8B), TransactionType.EXPENSE),
    GENERAL("exp_general", R.string.exp_general, Icons.Default.MoreHoriz, Color(0xFF84918D), TransactionType.EXPENSE),
    SALARY("inc_salary", R.string.inc_salary, Icons.Default.AccountBalanceWallet, Color(0xFF4F9C78), TransactionType.INCOME),
    BUSINESS("inc_business", R.string.inc_business, Icons.Default.Work, Color(0xFF5A9A9A), TransactionType.INCOME),
    INVESTMENTS("inc_investments", R.string.inc_investments, Icons.Default.TrendingUp, Color(0xFF719B68), TransactionType.INCOME),
    RENTAL("inc_rental", R.string.inc_rental, Icons.Default.Key, Color(0xFF9B8B62), TransactionType.INCOME),
    DIGITAL("inc_digital", R.string.inc_digital, Icons.Default.Devices, Color(0xFF6386A1), TransactionType.INCOME),
    BENEFITS("inc_benefits", R.string.inc_benefits, Icons.Default.VolunteerActivism, Color(0xFF9A718F), TransactionType.INCOME),
    OTHER_INCOME("inc_other", R.string.inc_other, Icons.Default.MoreHoriz, Color(0xFF84918D), TransactionType.INCOME),
    // Hesaplar arası transfer: gelir/gider seçicilerinde, limitlerde ve raporlarda yer almaz.
    TRANSFER("transfer", R.string.transfer, Icons.Default.SwapHoriz, Color(0xFF5B8DEF), TransactionType.TRANSFER);

    val label: String get() = txt(labelRes)

    companion object {
        fun fromId(id: String?): TransactionCategory? =
            entries.firstOrNull { it.id == id || it.name == id }

        fun fromLegacyName(name: String): TransactionCategory? {
            fromId(name)?.let { return it }
            return when (name) {
                "GROCERY", "DINING", "FOOD_AND_DINING" -> DINING
                "FUEL", "TRANSPORT_AND_VEHICLE" -> TRANSPORT
                "BILLS", "RENT", "HOME_AND_LIVING" -> HOUSING
                "SHOPPING", "SHOPPING_AND_PERSONAL" -> SHOPPING
                "HEALTH" -> HEALTH
                "SUBSCRIPTIONS" -> SUBSCRIPTIONS
                "ENTERTAINMENT_AND_SOCIAL", "HOLIDAY_AND_TRAVEL" -> LIFESTYLE
                "FINANCIAL_EXPENSES", "SAVINGS_AND_INVESTMENTS" -> FINANCE
                "FAMILY_AND_CHILDREN", "EDUCATION_AND_DEVELOPMENT", "GIFTS_AND_DONATIONS" -> FAMILY
                "OTHER_EXPENSES" -> GENERAL
                "SALARY" -> SALARY
                "EXTRA_INCOME" -> OTHER_INCOME
                else -> null
            }
        }
    }
}

val TransactionCategory.canHaveLimit: Boolean
    get() = defaultType == TransactionType.EXPENSE

private val subCategoryAccentPalette = listOf(
    Color(0xFF10B981),
    Color(0xFF38BDF8),
    Color(0xFFF59E0B),
    Color(0xFFA78BFA),
    Color(0xFFFB7185),
    Color(0xFF2DD4BF),
    Color(0xFFF472B6),
    Color(0xFF818CF8),
    Color(0xFFFB923C),
    Color(0xFFA3E635)
)

private fun subCategoryAccentColor(sortOrder: Int): Color =
    subCategoryAccentPalette[Math.floorMod(sortOrder, subCategoryAccentPalette.size)]

private data class CategoryIconOption(val name: String, val icon: ImageVector)

private val categoryIconOptions = listOf(
    CategoryIconOption("account_balance", Icons.Default.AccountBalance),
    CategoryIconOption("account_balance_wallet", Icons.Default.AccountBalanceWallet),
    CategoryIconOption("account_box", Icons.Default.AccountBox),
    CategoryIconOption("account_circle", Icons.Default.AccountCircle),
    CategoryIconOption("add", Icons.Default.Add),
    CategoryIconOption("add_circle", Icons.Default.AddCircle),
    CategoryIconOption("airplane_ticket", Icons.Default.AirplaneTicket),
    CategoryIconOption("alarm", Icons.Default.Alarm),
    CategoryIconOption("apartment", Icons.Default.Apartment),
    CategoryIconOption("apps", Icons.Default.Apps),
    CategoryIconOption("archive", Icons.Default.Archive),
    CategoryIconOption("arrow_forward", Icons.Default.ArrowForward),
    CategoryIconOption("attach_money", Icons.Default.AttachMoney),
    CategoryIconOption("auto_awesome", Icons.Default.AutoAwesome),
    CategoryIconOption("backpack", Icons.Default.Backpack),
    CategoryIconOption("bakery_dining", Icons.Default.BakeryDining),
    CategoryIconOption("balance", Icons.Default.Balance),
    CategoryIconOption("bar_chart", Icons.Default.BarChart),
    CategoryIconOption("bathtub", Icons.Default.Bathtub),
    CategoryIconOption("beach_access", Icons.Default.BeachAccess),
    CategoryIconOption("bed", Icons.Default.Bed),
    CategoryIconOption("bike_scooter", Icons.Default.BikeScooter),
    CategoryIconOption("bolt", Icons.Default.Bolt),
    CategoryIconOption("book", Icons.Default.Book),
    CategoryIconOption("bookmark", Icons.Default.Bookmark),
    CategoryIconOption("build", Icons.Default.Build),
    CategoryIconOption("business", Icons.Default.Business),
    CategoryIconOption("cake", Icons.Default.Cake),
    CategoryIconOption("calendar_month", Icons.Default.CalendarMonth),
    CategoryIconOption("camera_alt", Icons.Default.CameraAlt),
    CategoryIconOption("campaign", Icons.Default.Campaign),
    CategoryIconOption("card_giftcard", Icons.Default.CardGiftcard),
    CategoryIconOption("card_membership", Icons.Default.CardMembership),
    CategoryIconOption("car_rental", Icons.Default.CarRental),
    CategoryIconOption("checkroom", Icons.Default.Checkroom),
    CategoryIconOption("child_care", Icons.Default.ChildCare),
    CategoryIconOption("church", Icons.Default.Church),
    CategoryIconOption("circle", Icons.Default.Circle),
    CategoryIconOption("cloud", Icons.Default.Cloud),
    CategoryIconOption("coffee", Icons.Default.Coffee),
    CategoryIconOption("computer", Icons.Default.Computer),
    CategoryIconOption("construction", Icons.Default.Construction),
    CategoryIconOption("content_cut", Icons.Default.ContentCut),
    CategoryIconOption("copyright", Icons.Default.Copyright),
    CategoryIconOption("credit_card", Icons.Default.CreditCard),
    CategoryIconOption("currency_exchange", Icons.Default.CurrencyExchange),
    CategoryIconOption("delivery_dining", Icons.Default.DeliveryDining),
    CategoryIconOption("directions_bike", Icons.Default.DirectionsBike),
    CategoryIconOption("directions_boat", Icons.Default.DirectionsBoat),
    CategoryIconOption("directions_bus", Icons.Default.DirectionsBus),
    CategoryIconOption("directions_car", Icons.Default.DirectionsCar),
    CategoryIconOption("directions_railway", Icons.Default.DirectionsRailway),
    CategoryIconOption("directions_walk", Icons.Default.DirectionsWalk),
    CategoryIconOption("diversity_3", Icons.Default.Diversity3),
    CategoryIconOption("electric_bolt", Icons.Default.ElectricBolt),
    CategoryIconOption("electric_car", Icons.Default.ElectricCar),
    CategoryIconOption("email", Icons.Default.Email),
    CategoryIconOption("emoji_events", Icons.Default.EmojiEvents),
    CategoryIconOption("engineering", Icons.Default.Engineering),
    CategoryIconOption("event", Icons.Default.Event),
    CategoryIconOption("explore", Icons.Default.Explore),
    CategoryIconOption("face", Icons.Default.Face),
    CategoryIconOption("fastfood", Icons.Default.Fastfood),
    CategoryIconOption("favorite", Icons.Default.Favorite),
    CategoryIconOption("festival", Icons.Default.Festival),
    CategoryIconOption("fingerprint", Icons.Default.Fingerprint),
    CategoryIconOption("fitness_center", Icons.Default.FitnessCenter),
    CategoryIconOption("flight", Icons.Default.Flight),
    CategoryIconOption("forest", Icons.Default.Forest),
    CategoryIconOption("garage", Icons.Default.Garage),
    CategoryIconOption("gavel", Icons.Default.Gavel),
    CategoryIconOption("headphones", Icons.Default.Headphones),
    CategoryIconOption("health_and_safety", Icons.Default.HealthAndSafety),
    CategoryIconOption("home", Icons.Default.Home),
    CategoryIconOption("hotel", Icons.Default.Hotel),
    CategoryIconOption("house", Icons.Default.House),
    CategoryIconOption("icecream", Icons.Default.Icecream),
    CategoryIconOption("key", Icons.Default.Key),
    CategoryIconOption("laptop", Icons.Default.Laptop),
    CategoryIconOption("local_cafe", Icons.Default.LocalCafe),
    CategoryIconOption("local_fire_department", Icons.Default.LocalFireDepartment),
    CategoryIconOption("local_gas_station", Icons.Default.LocalGasStation),
    CategoryIconOption("local_grocery_store", Icons.Default.LocalGroceryStore),
    CategoryIconOption("local_hospital", Icons.Default.LocalHospital),
    CategoryIconOption("local_laundry_service", Icons.Default.LocalLaundryService),
    CategoryIconOption("local_library", Icons.Default.LocalLibrary),
    CategoryIconOption("local_mall", Icons.Default.LocalMall),
    CategoryIconOption("local_parking", Icons.Default.LocalParking),
    CategoryIconOption("local_pharmacy", Icons.Default.LocalPharmacy),
    CategoryIconOption("local_taxi", Icons.Default.LocalTaxi),
    CategoryIconOption("lock", Icons.Default.Lock),
    CategoryIconOption("manage_accounts", Icons.Default.ManageAccounts),
    CategoryIconOption("medical_services", Icons.Default.MedicalServices),
    CategoryIconOption("menu_book", Icons.Default.MenuBook),
    CategoryIconOption("mic", Icons.Default.Mic),
    CategoryIconOption("movie", Icons.Default.Movie),
    CategoryIconOption("music_note", Icons.Default.MusicNote),
    CategoryIconOption("nightlife", Icons.Default.Nightlife),
    CategoryIconOption("notifications_active", Icons.Default.NotificationsActive),
    CategoryIconOption("paid", Icons.Default.Paid),
    CategoryIconOption("palette", Icons.Default.Palette),
    CategoryIconOption("pets", Icons.Default.Pets),
    CategoryIconOption("phone_android", Icons.Default.PhoneAndroid),
    CategoryIconOption("photo_camera", Icons.Default.PhotoCamera),
    CategoryIconOption("piano", Icons.Default.Piano),
    CategoryIconOption("pool", Icons.Default.Pool),
    CategoryIconOption("print", Icons.Default.Print),
    CategoryIconOption("public", Icons.Default.Public),
    CategoryIconOption("receipt", Icons.Default.Receipt),
    CategoryIconOption("restaurant", Icons.Default.Restaurant),
    CategoryIconOption("savings", Icons.Default.Savings),
    CategoryIconOption("school", Icons.Default.School),
    CategoryIconOption("security", Icons.Default.Security),
    CategoryIconOption("sell", Icons.Default.Sell),
    CategoryIconOption("shopping_bag", Icons.Default.ShoppingBag),
    CategoryIconOption("shopping_cart", Icons.Default.ShoppingCart),
    CategoryIconOption("smartphone", Icons.Default.Smartphone),
    CategoryIconOption("sports_basketball", Icons.Default.SportsBasketball),
    CategoryIconOption("sports_esports", Icons.Default.SportsEsports),
    CategoryIconOption("stadium", Icons.Default.Stadium),
    CategoryIconOption("store", Icons.Default.Store),
    CategoryIconOption("storefront", Icons.Default.Storefront),
    CategoryIconOption("subscriptions", Icons.Default.Subscriptions),
    CategoryIconOption("support_agent", Icons.Default.SupportAgent),
    CategoryIconOption("theater_comedy", Icons.Default.TheaterComedy),
    CategoryIconOption("train", Icons.Default.Train),
    CategoryIconOption("trending_up", Icons.Default.TrendingUp),
    CategoryIconOption("volunteer_activism", Icons.Default.VolunteerActivism),
    CategoryIconOption("water_drop", Icons.Default.WaterDrop),
    CategoryIconOption("weekend", Icons.Default.Weekend),
    CategoryIconOption("work", Icons.Default.Work),
    CategoryIconOption("yard", Icons.Default.Yard),
    CategoryIconOption("star", Icons.Default.Star),
    CategoryIconOption("favorite_border", Icons.Default.FavoriteBorder),
    CategoryIconOption("lightbulb", Icons.Default.Lightbulb),
    CategoryIconOption("flash_on", Icons.Default.FlashOn),
    CategoryIconOption("brush", Icons.Default.Brush),
    CategoryIconOption("code", Icons.Default.Code),
    CategoryIconOption("terminal", Icons.Default.Terminal),
    CategoryIconOption("gamepad", Icons.Default.Gamepad),
    CategoryIconOption("headset", Icons.Default.Headset),
    CategoryIconOption("tv", Icons.Default.Tv),
    CategoryIconOption("watch", Icons.Default.Watch),
    CategoryIconOption("videocam", Icons.Default.Videocam),
    CategoryIconOption("speaker", Icons.Default.Speaker),
    CategoryIconOption("radio", Icons.Default.Radio),
    CategoryIconOption("cast", Icons.Default.Cast),
    CategoryIconOption("router", Icons.Default.Router),
    CategoryIconOption("memory", Icons.Default.Memory),
    CategoryIconOption("storage", Icons.Default.Storage),
    CategoryIconOption("dvr", Icons.Default.Dvr),
    CategoryIconOption("ac_unit", Icons.Default.AcUnit),
    CategoryIconOption("anchor", Icons.Default.Anchor),
    CategoryIconOption("extension", Icons.Default.Extension),
    CategoryIconOption("grade", Icons.Default.Grade),
    CategoryIconOption("grain", Icons.Default.Grain),
    CategoryIconOption("highlight", Icons.Default.Highlight),
    CategoryIconOption("image", Icons.Default.Image),
    CategoryIconOption("lens", Icons.Default.Lens),
    CategoryIconOption("photo", Icons.Default.Photo),
    CategoryIconOption("style", Icons.Default.Style),
    CategoryIconOption("tune", Icons.Default.Tune),
    CategoryIconOption("wb_sunny", Icons.Default.WbSunny),
    CategoryIconOption("nightlight", Icons.Default.Nightlight),
    CategoryIconOption("shield", Icons.Default.Shield),
    CategoryIconOption("local_offer", Icons.Default.LocalOffer),
    CategoryIconOption("local_shipping", Icons.Default.LocalShipping),
    CategoryIconOption("local_bar", Icons.Default.LocalBar),
    CategoryIconOption("local_dining", Icons.Default.LocalDining),
    CategoryIconOption("local_florist", Icons.Default.LocalFlorist),
    CategoryIconOption("local_hotel", Icons.Default.LocalHotel),
    CategoryIconOption("local_laundry_service", Icons.Default.LocalLaundryService),
    CategoryIconOption("local_mall", Icons.Default.LocalMall),
    CategoryIconOption("local_phone", Icons.Default.LocalPhone),
    CategoryIconOption("local_printshop", Icons.Default.LocalPrintshop),
    CategoryIconOption("local_see", Icons.Default.LocalSee),
    CategoryIconOption("local_convenience_store", Icons.Default.LocalConvenienceStore),
    CategoryIconOption("local_atm", Icons.Default.LocalAtm),
    CategoryIconOption("local_activity", Icons.Default.LocalActivity),
    CategoryIconOption("local_airport", Icons.Default.LocalAirport),
    CategoryIconOption("local_car_wash", Icons.Default.LocalCarWash),
    CategoryIconOption("local_pizza", Icons.Default.LocalPizza),
    CategoryIconOption("local_post_office", Icons.Default.LocalPostOffice)
).distinctBy { it.name }

/** Özel kategori kimliği → kategori kaydı; işlem satırlarında ad/simge/renk için. */
private val LocalCategoryEntities = compositionLocalOf<Map<String, com.gokhan.goflows.data.local.entity.CategoryEntity>> { emptyMap() }

private fun subCategoryIcon(iconName: String): ImageVector =
    categoryIconOptions.firstOrNull { it.name == iconName }?.icon ?: when (iconName) {
    "shopping_cart" -> Icons.Default.ShoppingCart
    "restaurant" -> Icons.Default.Restaurant
    "coffee" -> Icons.Default.Coffee
    "delivery_dining" -> Icons.Default.DeliveryDining
    "nightlife" -> Icons.Default.Celebration
    "home", "rent_mortgage" -> Icons.Default.Home
    "apartment", "dues" -> Icons.Default.Apartment
    "bolt", "electricity" -> Icons.Default.Bolt
    "local_fire_department", "gas_heating" -> Icons.Default.LocalFireDepartment
    "water_drop", "water_waste" -> Icons.Default.WaterDrop
    "wifi", "internet_tv" -> Icons.Default.Wifi
    "smartphone", "mobile_phone" -> Icons.Default.Smartphone
    "chair", "renovation_furniture" -> Icons.Default.Chair
    "local_gas_station", "fuel_ev_charging" -> Icons.Default.LocalGasStation
    "directions_bus", "public_transit" -> Icons.Default.DirectionsBus
    "local_taxi", "taxi_rideshare" -> Icons.Default.LocalTaxi
    "local_parking", "parking_tolls" -> Icons.Default.LocalParking
    "build", "maintenance_repair" -> Icons.Default.Build
    "verified_user", "insurance_registration" -> Icons.Default.VerifiedUser
    "car_rental", "loan_leasing" -> Icons.Default.CarRental
    "checkroom", "apparel_footwear" -> Icons.Default.Checkroom
    "devices", "electronics_software", "apps_software" -> Icons.Default.Devices
    "face", "cosmetics_personal_care" -> Icons.Default.Face
    "content_cut", "hair_salon" -> Icons.Default.ContentCut
    "live_tv", "streaming_media" -> Icons.Default.LiveTv
    "cloud", "cloud_productivity" -> Icons.Default.Cloud
    "card_membership", "memberships" -> Icons.Default.CreditCard
    "medication", "pharmacy_medicine" -> Icons.Default.Medication
    "medical_services", "doctor_dentist" -> Icons.Default.LocalHospital
    "fitness_center", "sports_fitness" -> Icons.Default.FitnessCenter
    "visibility", "eyewear_medical_devices" -> Icons.Default.Visibility
    "flight", "flights_lodging" -> Icons.Default.Flight
    "confirmation_number", "cinema_concert_events" -> Icons.Default.ConfirmationNumber
    "sports_esports", "hobbies_games" -> Icons.Default.SportsEsports
    "menu_book", "books_publications" -> Icons.Default.MenuBook
    "request_quote", "taxes_fees" -> Icons.Default.RequestQuote
    "payments", "debt_loan_payments", "primary_salary" -> Icons.Default.Payments
    "account_balance_wallet", "bank_fees_interest" -> Icons.Default.AccountBalanceWallet
    "security", "insurance" -> Icons.Default.Security
    "savings", "investments_savings" -> Icons.Default.Savings
    "school", "education_courses", "scholarships_education" -> Icons.Default.School
    "child_care" -> Icons.Default.ChildCare
    "pets", "pets_vet" -> Icons.Default.Pets
    "card_giftcard", "gifts_donations", "gifts_allowance", "bonus_commission" -> Icons.Default.CardGiftcard
    "more_horiz", "uncategorized" -> Icons.Default.MoreHoriz
    "schedule", "overtime" -> Icons.Default.Schedule
    "laptop", "freelance" -> Icons.Default.Laptop
    "storefront", "sales_trade" -> Icons.Default.Storefront
    "receipt_long", "customer_collections" -> Icons.AutoMirrored.Filled.ReceiptLong
    "paid", "dividends" -> Icons.Default.Paid
    "percent", "interest_returns" -> Icons.Default.Percent
    "candlestick_chart", "trading_profit" -> Icons.AutoMirrored.Filled.ShowChart
    "business", "commercial_other" -> Icons.Default.Business
    "apps" -> Icons.Default.Apps
    "copyright", "content_royalties" -> Icons.Default.Copyright
    "currency_exchange", "refunds_reimbursements" -> Icons.Default.CurrencyExchange
    "attach_money", "miscellaneous" -> Icons.Default.AttachMoney
    "redeem" -> Icons.Default.Redeem
    "cleaning_services" -> Icons.Default.CleaningServices
    "diversity_3" -> Icons.Default.Diversity3
    "government_support" -> Icons.Default.AccountBalance
    "elderly" -> Icons.Default.Elderly
    "inventory_2" -> Icons.Default.Inventory2
    "celebration" -> Icons.Default.Celebration
    "family_restroom" -> Icons.Default.FamilyRestroom
    "swap_horiz" -> Icons.Default.SwapHoriz
    else -> Icons.Default.Category
}

data class TransactionItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val amount: Double,
    val type: TransactionType,
    val category: TransactionCategory,
    val paymentMethod: PaymentMethod = PaymentMethod.CREDIT_CARD,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isAiScanned: Boolean = false,
    val isRecurring: Boolean = false,
    val recurringFrequency: RecurringFrequency = RecurringFrequency.MONTHLY,
    val recurringDayOfWeek: Int = 1,
    val recurringDayOfMonth: Int = 1,
    val note: String = "",
    val recurringId: String? = null,
    val categoryId: String = category.id,
    val subCategoryId: String? = null,
    val currencyCode: String = "TRY",
    val accountId: String = "default",
    val receiptUri: String? = null,
    /** Yalnızca transferde: paranın girdiği hesap ve o hesabın biriminde giren tutar. */
    val transferToAccountId: String? = null,
    val transferToAmount: Double? = null,
    /**
     * Yalnızca gösterim kopyalarında dolu: kaydın kendi para birimindeki özgün tutar.
     * Bu durumda [amount] ana para birimine çevrilmiş tutardır. Saklanmaz.
     */
    val originalAmount: Double? = null
)

/** Kayıt bazlı para birimi geçişi yapıldı mı? (kullanıcı tercihlerinde tutulur) */
private const val KEY_CURRENCY_PER_TRANSACTION = "currency_per_transaction_v1"
private const val KEY_NOTIFICATION_PERMISSION_ASKED = "notification_permission_asked"
private const val KEY_NOTIFIED_BUDGET_ALERTS = "notified_budget_alerts"

/**
 * Kaydın ana para birimindeki görünüm kopyasını üretir. Kur yoksa kayıt olduğu gibi döner
 * (originalAmount boş kalır; ekranlar bunu "çevrilemedi" olarak gösterir).
 */
private fun TransactionItem.inMainCurrency(main: AppCurrency, rates: ExchangeRates?): TransactionItem {
    if (currencyCode.equals(main.code, ignoreCase = true)) return this
    val converted = rates?.convert(amount, currencyCode, main.code) ?: return this
    return copy(amount = converted, originalAmount = amount)
}

/** Tekrarlayan giderleri yaklaşan ödeme / hatırlatıcı hesabının girdisine çevirir. */
private fun List<TransactionItem>.toRecurringRecords(): List<RecurringRecord> =
    filter { it.type == TransactionType.EXPENSE && it.isRecurring }.map {
        RecurringRecord(
            key = recurringKey(it),
            title = it.title,
            amount = it.amount,
            currencyCode = it.currencyCode,
            frequency = it.recurringFrequency.name,
            dayOfWeek = it.recurringDayOfWeek,
            dayOfMonth = it.recurringDayOfMonth,
            timestampMillis = it.timestampMillis
        )
    }

private fun roundMoney(value: Double, fractionDigits: Int = 2): Double =
    BigDecimal.valueOf(value).setScale(fractionDigits, RoundingMode.HALF_UP).toDouble()

private fun TransactionItem.toRoomEntity() = TransactionEntity(
    id = id,
    title = title,
    amount = amount,
    currencyCode = currencyCode,
    type = type,
    categoryId = categoryId,
    subCategoryId = subCategoryId,
    accountId = accountId,
    timestamp = timestampMillis,
    note = note,
    isRecurring = isRecurring,
    recurringPeriod = if (isRecurring) recurringFrequency.name else null,
    receiptUri = receiptUri,
    paymentMethod = paymentMethod.name,
    isAiScanned = isAiScanned,
    recurringDayOfWeek = recurringDayOfWeek,
    recurringDayOfMonth = recurringDayOfMonth,
    recurringId = recurringId,
    transferToAccountId = transferToAccountId.takeIf { type == TransactionType.TRANSFER },
    transferToAmount = transferToAmount.takeIf { type == TransactionType.TRANSFER }
)

/** Tutar rengi: gelir yeşil, gider kırmızı, transfer (gelir/gider değil) mavi. */
private fun amountColorOf(type: TransactionType): Color = when (type) {
    TransactionType.INCOME -> GoFlowsColors.green
    TransactionType.EXPENSE -> GoFlowsColors.red
    TransactionType.TRANSFER -> GoFlowsColors.blue
}

/** Kaydın kendi birimindeki tutarı işaretiyle yazar; transfer işaretsizdir. */
private fun signedAmountText(item: TransactionItem): String {
    val sign = when (item.type) {
        TransactionType.INCOME -> "+"
        TransactionType.EXPENSE -> "-"
        TransactionType.TRANSFER -> ""
    }
    return sign + formatOriginalCurrency(item)
}

/** "Ana hesap → Euro hesabı" */
private fun transferRouteLabel(item: TransactionItem, accounts: Map<String, AccountUi>): String {
    val from = accounts[item.accountId]?.displayName ?: "?"
    val to = item.transferToAccountId?.let { accounts[it]?.displayName } ?: "?"
    return "$from → $to"
}

/** Farklı birimdeki hesaba geçen tutar ("→ 1.000,00 €"); aynı birimde boş. */
private fun transferReceivedLabel(item: TransactionItem, accounts: Map<String, AccountUi>): String {
    val received = item.transferToAmount ?: return ""
    val target = item.transferToAccountId?.let { accounts[it] } ?: return ""
    if (target.currency.code.equals(item.currencyCode, ignoreCase = true)) return ""
    return "→ " + formatCurrency(received, currency = target.currency)
}

/** Transfer düzenleyicisinin açılma isteği; [existing] düzenlenen kayıttır (yeni transferde null). */
private class TransferEditorRequest(val existing: TransactionItem?)

/**
 * Kategorisi çözülemeyen kayıt (ör. kullanıcının eklediği özel kategori) için türüne uygun
 * "Diğer" kategorisi. Böylece bütçe/rapor toplamlarında özel kategoriler yanlışlıkla
 * Yemek ya da Maaş kategorisine karışmaz.
 */
private fun fallbackCategory(type: TransactionType): TransactionCategory = when (type) {
    TransactionType.INCOME -> TransactionCategory.OTHER_INCOME
    TransactionType.EXPENSE -> TransactionCategory.GENERAL
    TransactionType.TRANSFER -> TransactionCategory.TRANSFER
}

/** Kaydın hesap bakiyelerine etkisi (bkz. AccountBalances). */
private fun TransactionItem.toMovement() = AccountMovement(
    accountId = accountId,
    type = type,
    amount = originalAmount ?: amount,
    currencyCode = currencyCode,
    toAccountId = transferToAccountId,
    toAmount = transferToAmount
)

private fun TransactionEntity.toUiItem(): TransactionItem {
    val uiCategory = TransactionCategory.fromId(categoryId)?.takeIf { it.defaultType == type }
        ?: fallbackCategory(type)
    return TransactionItem(
        id = id,
        title = title,
        amount = amount,
        type = type,
        category = uiCategory,
        paymentMethod = runCatching { PaymentMethod.valueOf(paymentMethod) }.getOrDefault(PaymentMethod.CREDIT_CARD),
        timestampMillis = timestamp,
        isAiScanned = isAiScanned,
        isRecurring = isRecurring,
        recurringFrequency = runCatching { RecurringFrequency.valueOf(recurringPeriod ?: "MONTHLY") }
            .getOrDefault(RecurringFrequency.MONTHLY),
        recurringDayOfWeek = recurringDayOfWeek,
        recurringDayOfMonth = recurringDayOfMonth,
        note = note,
        recurringId = recurringId,
        categoryId = categoryId,
        subCategoryId = subCategoryId,
        currencyCode = currencyCode,
        accountId = accountId,
        receiptUri = receiptUri,
        transferToAccountId = transferToAccountId.takeIf { type == TransactionType.TRANSFER },
        transferToAmount = transferToAmount.takeIf { type == TransactionType.TRANSFER }
    )
}

private enum class QuickFilter(@StringRes private val labelRes: Int) {
    ALL(R.string.tumu),
    INCOME(R.string.gelirler),
    EXPENSE(R.string.giderler),
    AI_SCANNED(R.string.ai_fisli),
    RECURRING(R.string.sabit_tekrarlayan);

    val label: String get() = txt(labelRes)
}

private enum class ReportScope(@StringRes private val labelRes: Int) {
    MONTHLY(R.string.aylik_gorunum),
    SIX_MONTHS(R.string.son_6_ay_trend);

    val label: String get() = txt(labelRes)
}

private data class MonthlyTrendPoint(
    val year: Int,
    val month: Int,
    val shortLabel: String,
    val fullLabel: String,
    val income: Double,
    val expense: Double
) {
    val net: Double get() = income - expense
}

// -----------------------------------------------------------------------------
// PARA VE TARİH FORMATLAMA YARDIMCILARI
// -----------------------------------------------------------------------------

/**
 * Ana para birimi ve sayı biçimi tercihi. Compose durumu olduğu için değiştiğinde
 * tutar gösteren tüm ekranlar yeniden çizilir.
 */
internal object CurrencyPreference {
    /** Toplamlar, bütçe, limitler ve raporlar bu birimde gösterilir. */
    var main by mutableStateOf(AppCurrency.TRY)

    /** Ondalık ve binlik ayıracı ülke tercihinden gelir (Türkiye: 1.234,56 · ABD: 1,234.56). */
    var locale by mutableStateOf(AppCountry.TURKEY.locale)

    val symbol: String get() = main.symbol
}

/** Yalnızca arama anahtarı (searchKey) için: Türkçe I/İ harflerini doğru küçültür. Tarihler Strings.locale kullanır. */
private val TurkishLocale: Locale = Locale.forLanguageTag("tr-TR")

/** Yüzdeyi arayüz dilinin kuralıyla yazar: tr "%42", en "42%", fr "42 %". */
private fun formatPercent(value: Int): String =
    java.text.NumberFormat.getPercentInstance(Strings.locale).format(value / 100.0)

/**
 * Tutarı para birimi sembolüyle, seçili ülkenin biçim kurallarına göre yazar
 * (ör. "₺1.234,56", "1.234,56 €", "$1,234.56"). Varsayılan birim ana para birimidir.
 */
internal fun formatCurrency(
    amount: Double,
    showDecimals: Boolean = true,
    currency: AppCurrency = CurrencyPreference.main
): String {
    // "Bakiyeleri gizle" etkinse tüm tutarlar maskelenir (Ayarlar > Gizlilik ve Kilit).
    if (BalancePrivacy.hidden) return "•••••"
    val safeAmount = if (amount.isFinite()) abs(amount) else 0.0
    val digits = if (showDecimals) currency.fractionDigits else 0
    val formatter = (NumberFormat.getCurrencyInstance(CurrencyPreference.locale) as? DecimalFormat)?.apply {
        decimalFormatSymbols = decimalFormatSymbols.apply { currencySymbol = currency.symbol }
        minimumFractionDigits = digits
        maximumFractionDigits = digits
        roundingMode = RoundingMode.HALF_UP
    }
    if (formatter != null) return formatter.format(safeAmount)

    val fallback = NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
        roundingMode = RoundingMode.HALF_UP
    }
    return "${currency.symbol}${fallback.format(safeAmount)}"
}

/** Kaydın kendi para birimindeki tutarını yazar (ör. € ana birimken "₺19.250,00"). */
private fun formatOriginalCurrency(item: TransactionItem, showDecimals: Boolean = true): String =
    formatCurrency(item.originalAmount ?: item.amount, showDecimals, AppCurrency.fromCode(item.currencyCode) ?: CurrencyPreference.main)

/**
 * Tutar metni üretir.
 * - [stripZeros] true  → sondaki sıfırlar atılır ("1.235,50" → "1235,5")
 * - [stripZeros] false → her zaman 2 ondalık basamak ("1.235,50")
 * - [groupDigits] true → binlik ayracı kullanılır (tr-TR formatı)
 *
 * Hem düzenleme alanları hem arama hem de fiş inceleme ekranı bu tek
 * yardımcıdan beslenir; eski iki ayrı implementasyon birleştirildi.
 */
internal fun formatAmount(
    value: Double,
    stripZeros: Boolean,
    groupDigits: Boolean = false
): String {
    val safeValue = if (value.isFinite()) value else 0.0
    val formatter = NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        roundingMode = RoundingMode.HALF_UP
        maximumFractionDigits = 2
        minimumFractionDigits = if (stripZeros) 0 else 2
        isGroupingUsed = groupDigits
    }
    return formatter.format(safeValue)
}

/** Tutar girişinde Türkçe ve uluslararası ondalık ayraçlarını güvenli biçimde çözer. */
internal fun parseMoneyInput(raw: String, allowZero: Boolean = false): Double? {
    val cleaned = raw.trim()
        .replace("₺", "")
        .replace("\u00A0", "")
        .replace(" ", "")
    if (cleaned.isEmpty()) return null

    val normalized = when {
        cleaned.contains(',') && cleaned.contains('.') -> {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(',', '.')
            } else {
                cleaned.replace(",", "")
            }
        }
        cleaned.contains(',') -> cleaned.replace(',', '.')
        else -> cleaned
    }

    val value = normalized.toBigDecimalOrNull() ?: return null
    if (value < BigDecimal.ZERO || (!allowZero && value == BigDecimal.ZERO)) return null
    val rounded = value.setScale(2, RoundingMode.HALF_UP)
    return rounded.toDouble().takeIf { it.isFinite() && (allowZero || it > 0.0) }
}

internal fun normalizeMoney(value: Double): Double? {
    if (!value.isFinite() || value <= 0.0) return null
    return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
        .toDouble().takeIf { it.isFinite() && it > 0.0 }
}

private fun recurringKey(item: TransactionItem): String =
    item.recurringId?.takeIf { it.isNotBlank() } ?: item.id

/** Bütçe ekranı ile Genel Bakış kartlarının ortak kullandığı aylık bütçe özeti. */
private data class MonthBudgetSnapshot(
    val income: Double,
    val fixedExpense: Double,
    val variableExpense: Double,
    val unpaidRecurringReserve: Double,
    val unpaidRecurringCount: Int,
    val savingsAllocated: Double,
    val safeToSpend: Double,
    val daysInMonth: Int,
    val elapsedDays: Int,
    val remainingDays: Int,
    val dailySafeLimit: Double
)

private fun computeMonthBudgetSnapshot(
    transactions: List<TransactionItem>,
    savingsContributions: List<SavingsContribution>,
    year: Int,
    month: Int
): MonthBudgetSnapshot {
    val nowMillis = System.currentTimeMillis()
    val isCurrentMonth = yearMonthOf(nowMillis) == (year to month)
    val monthTransactions = transactions.filter { yearMonthOf(it.timestampMillis) == (year to month) }
    val monthExpenses = monthTransactions.filter { it.type == TransactionType.EXPENSE }

    val income = monthTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val fixedExpense = monthExpenses.filter { it.isRecurring }.sumOf { it.amount }
    val variableExpense = monthExpenses.filter { !it.isRecurring }.sumOf { it.amount }

    // Bu ay henüz ödenmemiş tekrarlayan ödemeler harcanabilir tutardan önceden ayrılır.
    var unpaidCount = 0
    var unpaidReserve = 0.0
    if (isCurrentMonth) {
        val paidCounts = monthExpenses.filter { it.isRecurring }
            .groupingBy { recurringKey(it) }
            .eachCount()
        transactions
            .filter { it.type == TransactionType.EXPENSE && it.isRecurring }
            .sortedByDescending { it.timestampMillis }
            .distinctBy { recurringKey(it) }
            .forEach { template ->
                val expected = expectedOccurrencesInMonth(template, year, month)
                val unpaid = (expected - (paidCounts[recurringKey(template)] ?: 0)).coerceAtLeast(0)
                unpaidCount += unpaid
                unpaidReserve += unpaid * template.amount
            }
    }

    val savingsAllocated = savingsContributions
        .filter { yearMonthOf(it.timestampMillis) == (year to month) }
        .sumOf { it.amount }
    val safeToSpend = income - fixedExpense - variableExpense - unpaidReserve - savingsAllocated

    val daysInMonth = periodLengthDays(year, month)
    val elapsedDays = if (isCurrentMonth) dayIndexInPeriod(nowMillis).coerceIn(1, daysInMonth) else daysInMonth
    val remainingDays = if (isCurrentMonth) (daysInMonth - elapsedDays + 1).coerceAtLeast(1) else 1
    val dailySafeLimit = if (isCurrentMonth && safeToSpend > 0.0) safeToSpend / remainingDays else 0.0

    return MonthBudgetSnapshot(
        income = income,
        fixedExpense = fixedExpense,
        variableExpense = variableExpense,
        unpaidRecurringReserve = unpaidReserve,
        unpaidRecurringCount = unpaidCount,
        savingsAllocated = savingsAllocated,
        safeToSpend = safeToSpend,
        daysInMonth = daysInMonth,
        elapsedDays = elapsedDays,
        remainingDays = remainingDays,
        dailySafeLimit = dailySafeLimit
    )
}

/** Bir şablonun seçilen bütçe döneminde kaç kez planlandığını hesaplar. */
private fun expectedOccurrencesInMonth(item: TransactionItem, year: Int, month: Int): Int {
    if (!item.isRecurring) return 0

    val dayCount = periodLengthDays(year, month)
    val startCalendar = Calendar.getInstance().apply { timeInMillis = item.timestampMillis }
    val (startYear, startMonth) = yearMonthOf(item.timestampMillis)
    val isStartPeriod = year == startYear && month == startMonth

    // Bir tekrar planı oluşturulmadan önceki dönemlere ödeme öngörüsü yazma.
    if (year < startYear || (year == startYear && month < startMonth)) return 0

    val firstEligibleDay = if (isStartPeriod) dayIndexInPeriod(item.timestampMillis).coerceIn(1, dayCount) else 1
    val periodStart = periodStartMillis(year, month)
    return when (item.recurringFrequency) {
        RecurringFrequency.DAILY -> (dayCount - firstEligibleDay + 1).coerceAtLeast(1)
        RecurringFrequency.WEEKLY -> {
            val scheduledDay = item.recurringDayOfWeek.coerceIn(1, 7)
            val scheduledOccurrences = (firstEligibleDay..dayCount).count { dayIndex ->
                Calendar.getInstance().apply {
                    timeInMillis = periodStart
                    add(Calendar.DAY_OF_YEAR, dayIndex - 1)
                }.get(Calendar.DAY_OF_WEEK) == scheduledDay
            }
            // İlk kayıt, seçilen haftalık gün farklı olsa bile gerçek bir başlangıç ödemesidir.
            val startIsScheduledDay = startCalendar.get(Calendar.DAY_OF_WEEK) == scheduledDay
            (scheduledOccurrences + if (isStartPeriod && !startIsScheduledDay) 1 else 0)
                .coerceAtLeast(1)
        }
        // Oluşturulduğu ayda ilk kayıt zaten gerçekleşmiş ödeme sayılır.
        RecurringFrequency.MONTHLY -> 1
    }
}

private fun encodeTransactions(items: List<TransactionItem>): String = JSONArray().apply {
    items.forEach { item ->
        put(JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("amount", item.amount)
            put("type", item.type.name)
            put("category", item.category.name)
            put("categoryId", item.categoryId)
            put("subCategoryId", item.subCategoryId ?: JSONObject.NULL)
            put("currencyCode", item.currencyCode)
            put("accountId", item.accountId)
            put("receiptUri", item.receiptUri ?: JSONObject.NULL)
            put("paymentMethod", item.paymentMethod.name)
            put("timestampMillis", item.timestampMillis)
            put("isAiScanned", item.isAiScanned)
            put("isRecurring", item.isRecurring)
            put("recurringFrequency", item.recurringFrequency.name)
            put("recurringDayOfWeek", item.recurringDayOfWeek)
            put("recurringDayOfMonth", item.recurringDayOfMonth)
            put("note", item.note)
            put("recurringId", item.recurringId ?: JSONObject.NULL)
            if (item.type == TransactionType.TRANSFER) {
                put("transferToAccountId", item.transferToAccountId ?: JSONObject.NULL)
                put("transferToAmount", item.transferToAmount ?: JSONObject.NULL)
            }
        })
    }
}.toString()

private fun decodeTransactions(prefs: SharedPreferences): List<TransactionItem> {
    val raw = prefs.getString("transactions_json", null) ?: return emptyList()
    return runCatching {
        val json = JSONArray(raw)
        buildList {
            val seenIds = mutableSetOf<String>()
            for (index in 0 until json.length()) {
                val obj = json.optJSONObject(index) ?: continue
                val type = runCatching { TransactionType.valueOf(obj.optString("type")) }.getOrNull() ?: continue
                val amount = normalizeMoney(obj.optDouble("amount", Double.NaN)) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                if (!seenIds.add(id)) continue
                val storedCategoryName = obj.optString("category")
                val storedCategory = TransactionCategory.fromLegacyName(storedCategoryName)
                val category = storedCategory?.takeIf { it.defaultType == type }
                    ?: fallbackCategory(type)
                val isTransfer = type == TransactionType.TRANSFER
                val isRecurring = obj.optBoolean("isRecurring", false)
                val recurringId = if (isRecurring) {
                    obj.optString("recurringId").takeIf { it.isNotBlank() && it != "null" } ?: id
                } else null
                add(
                    TransactionItem(
                        id = id,
                        title = obj.optString("title").trim().ifBlank { category.label },
                        amount = amount,
                        type = type,
                        category = category,
                        // Özel kategori kimliği (custom_...) yedekten/eski JSON'dan okunurken kaybolmasın.
                        categoryId = obj.optString("categoryId").takeIf { it.startsWith("custom_") }
                            ?: TransactionCategory.fromId(obj.optString("categoryId"))?.id ?: category.id,
                        subCategoryId = obj.optString("subCategoryId").takeIf { it.isNotBlank() && it != "null" },
                        currencyCode = obj.optString("currencyCode", "TRY"),
                        accountId = obj.optString("accountId", "default"),
                        receiptUri = obj.optString("receiptUri").takeIf { it.isNotBlank() && it != "null" },
                        paymentMethod = runCatching { PaymentMethod.valueOf(obj.optString("paymentMethod")) }
                            .getOrDefault(PaymentMethod.CREDIT_CARD),
                        timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                        isAiScanned = obj.optBoolean("isAiScanned", false),
                        isRecurring = isRecurring,
                        recurringFrequency = runCatching { RecurringFrequency.valueOf(obj.optString("recurringFrequency")) }
                            .getOrDefault(RecurringFrequency.MONTHLY),
                        recurringDayOfWeek = obj.optInt("recurringDayOfWeek", 1).coerceIn(1, 7),
                        recurringDayOfMonth = obj.optInt("recurringDayOfMonth", 1).coerceIn(1, 31),
                        note = obj.optString("note"),
                        recurringId = recurringId,
                        transferToAccountId = if (isTransfer) {
                            obj.optString("transferToAccountId").takeIf { it.isNotBlank() && it != "null" }
                        } else null,
                        transferToAmount = if (isTransfer) {
                            obj.optDouble("transferToAmount", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                        } else null
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

private fun encodeCustomCategories(groups: List<CategoryWithSubCategories>): String = JSONArray().apply {
    groups.forEach { group ->
        put(JSONObject().apply {
            put("id", group.category.id)
            put("type", group.category.type.name)
            put("name", group.category.nameKey)
            put("icon", group.category.iconName)
            put("color", group.category.colorHex)
            put("custom", group.category.isCustom)
            put("sort", group.category.sortOrder)
            put("subs", JSONArray().apply {
                group.subCategories.filter { it.isCustom }.forEach { sub ->
                    put(JSONObject().apply {
                        put("id", sub.id)
                        put("name", sub.nameKey)
                        put("icon", sub.iconName)
                        put("sort", sub.sortOrder)
                    })
                }
            })
        })
    }
}.toString()

private fun decodeCustomCategories(raw: String): Pair<List<com.gokhan.goflows.data.local.entity.CategoryEntity>, List<com.gokhan.goflows.data.local.entity.SubCategoryEntity>> {
    val cats = mutableListOf<com.gokhan.goflows.data.local.entity.CategoryEntity>()
    val subs = mutableListOf<com.gokhan.goflows.data.local.entity.SubCategoryEntity>()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return cats to subs
    for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
        val type = runCatching { TransactionType.valueOf(obj.optString("type")) }.getOrNull() ?: continue
        if (obj.optBoolean("custom", false)) {
            cats += com.gokhan.goflows.data.local.entity.CategoryEntity(
                id = id,
                type = type,
                nameKey = obj.optString("name"),
                iconName = obj.optString("icon", "category"),
                colorHex = obj.optString("color", "#5FA8A0"),
                isCustom = true,
                sortOrder = obj.optInt("sort", 0)
            )
        }
        val subArray = obj.optJSONArray("subs") ?: continue
        for (j in 0 until subArray.length()) {
            val sub = subArray.optJSONObject(j) ?: continue
            val subId = sub.optString("id").takeIf { it.isNotBlank() } ?: continue
            subs += com.gokhan.goflows.data.local.entity.SubCategoryEntity(
                id = subId,
                parentCategoryId = id,
                nameKey = sub.optString("name"),
                iconName = sub.optString("icon", "category"),
                isCustom = true,
                sortOrder = sub.optInt("sort", 0)
            )
        }
    }
    return cats to subs
}

private fun encodeCategoryLimits(limits: Map<TransactionCategory, Double>): String = JSONObject().apply {
    limits.forEach { (category, amount) ->
        if (category.canHaveLimit && amount.isFinite() && amount > 0.0) put(category.name, amount)
    }
}.toString()

private fun decodeCategoryLimits(prefs: SharedPreferences): Map<TransactionCategory, Double> {
    // Yeni kullanıcı hazır limitlerle değil, boş bir limit listesiyle başlar.
    if (!prefs.contains("category_limits_json")) return emptyMap()
    return runCatching {
        val json = JSONObject(prefs.getString("category_limits_json", "{}") ?: "{}")
        buildMap {
            val keys = json.keys()
            while (keys.hasNext()) {
                val storedName = keys.next()
                val category = TransactionCategory.fromLegacyName(storedName) ?: continue
                val amount = json.optDouble(storedName, Double.NaN)
                if (category.canHaveLimit && amount.isFinite() && amount > 0.0) {
                    put(category, maxOf(get(category) ?: 0.0, amount))
                }
            }
        }
    }.getOrDefault(emptyMap())
}

private fun readSavedMoney(prefs: SharedPreferences, key: String, defaultValue: Double): Double =
    prefs.getString(key, null)?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: defaultValue

data class SavingsContribution(
    val id: String = UUID.randomUUID().toString(),
    val amount: Double,
    val timestampMillis: Long = System.currentTimeMillis()
)

private fun encodeSavingsContributions(items: List<SavingsContribution>): String = JSONArray().apply {
    items.forEach { item ->
        put(JSONObject().apply {
            put("id", item.id)
            put("amount", item.amount)
            put("timestampMillis", item.timestampMillis)
        })
    }
}.toString()

private fun decodeSavingsContributions(prefs: SharedPreferences): List<SavingsContribution> {
    val raw = prefs.getString("savings_contributions_json", null) ?: return emptyList()
    return runCatching {
        val json = JSONArray(raw)
        buildList {
            val seen = mutableSetOf<String>()
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val amount = normalizeMoney(item.optDouble("amount", Double.NaN)) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                if (!seen.add(id)) continue
                add(SavingsContribution(id, amount, item.optLong("timestampMillis", System.currentTimeMillis())))
            }
        }
    }.getOrDefault(emptyList())
}

private fun formatSignedCurrency(amount: Double, type: TransactionType, showDecimals: Boolean = true): String {
    val prefix = if (type == TransactionType.INCOME) "+" else "-"
    return "$prefix${formatCurrency(amount, showDecimals)}"
}

private fun formatNetCurrency(net: Double): String {
    val prefix = when {
        net > 0.0 -> "+"
        net < 0.0 -> "-"
        else -> ""
    }
    return "$prefix${formatCurrency(net, showDecimals = true)}"
}

/** Düzenleme/arama alanına yazılacak tutar metni (binlik ayracsız, virgüllü, gereksiz sıfırlar atılmış). */
private fun formatAmountForInput(value: Double): String =
    formatAmount(value, stripZeros = true, groupDigits = false)

/**
- Arama ve başlık eşleştirme anahtarı: Türkçe'ye uygun küçük harfe çevirir (İ/I sorunu olmaz)
- ve Türkçe karakterleri sadeleştirir ("Doğalgaz" -> "dogalgaz").
 */
private fun String.searchKey(): String =
    lowercase(TurkishLocale)
        .replace('ı', 'i')
        .replace('ş', 's')
        .replace('ğ', 'g')
        .replace('ü', 'u')
        .replace('ö', 'o')
        .replace('ç', 'c')
        .trim()

/**
 * Bütçe dönemi başlangıç günü (Ayarlar → Bütçe Dönem Başlangıcı, 1-28).
 * Örn. 15 seçiliyse "Aralık" dönemi 15 Aralık – 14 Ocak arasını kapsar.
 * Tüm ay gruplamaları [yearMonthOf] üzerinden bu kurala uyar.
 */
internal object BudgetPeriod {
    var startDay by mutableIntStateOf(1)
}

/** Bir anın ait olduğu bütçe dönemi (yıl, ay). Başlangıç günü 1 ise takvim ayıyla aynıdır. */
private fun yearMonthOf(millis: Long): Pair<Int, Int> {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH)
    return if (cal.get(Calendar.DAY_OF_MONTH) < BudgetPeriod.startDay.coerceIn(1, 28)) {
        shiftYearMonth(year, month, -1)
    } else {
        year to month
    }
}

/** Dönemin ilk gününün başlangıcı (00:00). */
private fun periodStartMillis(year: Int, month: Int): Long =
    Calendar.getInstance().apply {
        clear()
        set(year, month, BudgetPeriod.startDay.coerceIn(1, 28))
    }.timeInMillis

/** Dönemin gün sayısı (başlangıç gününden bir sonraki dönemin başlangıcına kadar). */
private fun periodLengthDays(year: Int, month: Int): Int {
    val (nextYear, nextMonth) = shiftYearMonth(year, month, 1)
    val days = (periodStartMillis(nextYear, nextMonth) - periodStartMillis(year, month)) / 86_400_000.0
    return Math.round(days).toInt().coerceAtLeast(1)
}

/** Bir anın kendi dönemi içindeki gün sırası (1'den başlar). */
private fun dayIndexInPeriod(millis: Long): Int {
    val (year, month) = yearMonthOf(millis)
    val days = (startOfDayMillis(millis) - periodStartMillis(year, month)) / 86_400_000.0
    return Math.round(days).toInt() + 1
}

/** Başlangıç günü 1 değilse dönemin tarih aralığı, ör. "15 Ara – 14 Oca"; aksi halde null. */
private fun formatPeriodRange(year: Int, month: Int): String? {
    if (BudgetPeriod.startDay <= 1) return null
    val start = Calendar.getInstance().apply { timeInMillis = periodStartMillis(year, month) }
    val (nextYear, nextMonth) = shiftYearMonth(year, month, 1)
    val end = Calendar.getInstance().apply {
        timeInMillis = periodStartMillis(nextYear, nextMonth)
        add(Calendar.DAY_OF_YEAR, -1)
    }
    return "${start.get(Calendar.DAY_OF_MONTH)} ${formatShortMonth(start.get(Calendar.MONTH))} – " +
        "${end.get(Calendar.DAY_OF_MONTH)} ${formatShortMonth(end.get(Calendar.MONTH))}"
}

/** Ayın günü taşmasına (29-31) takılmadan yıl/ay kaydırır. */
private fun shiftYearMonth(year: Int, month: Int, delta: Int): Pair<Int, Int> {
    val total = year * 12 + month + delta
    return Math.floorDiv(total, 12) to Math.floorMod(total, 12)
}

private fun startOfDayMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

/** Arayüz dilinin yerel kurallarına göre tarih biçimi ("Aralık 2026", "December 2026", "2026年12月"). */
internal fun formatLocalized(skeleton: String, millis: Long): String {
    val locale = Strings.locale
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)
    return java.text.SimpleDateFormat(pattern, locale).format(java.util.Date(millis))
}

private fun monthMillis(year: Int, month: Int): Long =
    Calendar.getInstance().apply {
        clear()
        set(year, month.coerceIn(0, 11), 1, 12, 0)
    }.timeInMillis

private fun formatMonthYearTitle(year: Int, month: Int): String =
    formatLocalized("MMMMy", monthMillis(year, month)).replaceFirstChar { it.titlecase(Strings.locale) }

private fun formatShortMonth(month: Int): String =
    java.text.SimpleDateFormat("LLL", Strings.locale).format(java.util.Date(monthMillis(2000, month)))
        .replaceFirstChar { it.titlecase(Strings.locale) }

/** Calendar.DAY_OF_WEEK (1 = Pazar) için arayüz dilinde tam gün adı. */
private fun weekdayName(calendarDayOfWeek: Int): String =
    java.text.DateFormatSymbols.getInstance(Strings.locale).weekdays[calendarDayOfWeek.coerceIn(1, 7)]
        .replaceFirstChar { it.titlecase(Strings.locale) }

private fun formatDayGroupHeader(dayStartMillis: Long): Pair<String, String> {
    val todayStart = startOfDayMillis(System.currentTimeMillis())
    val yesterdayStart = Calendar.getInstance().apply {
        timeInMillis = todayStart
        add(Calendar.DAY_OF_YEAR, -1)
    }.timeInMillis

    val cal = Calendar.getInstance().apply { timeInMillis = dayStartMillis }
    val weekday = weekdayName(cal.get(Calendar.DAY_OF_WEEK))
    val dayMonth = formatLocalized("dMMM", dayStartMillis)

    val primary = when (dayStartMillis) {
        todayStart -> txt(R.string.bugun)
        yesterdayStart -> txt(R.string.dun)
        else -> dayMonth
    }
    val secondary = if (dayStartMillis == todayStart || dayStartMillis == yesterdayStart) {
        formatLocalized("dMMMEEEE", dayStartMillis)
    } else {
        weekday
    }
    return primary to secondary
}

private fun formatTimeHHmm(millis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val hour = cal.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val minute = cal.get(Calendar.MINUTE).toString().padStart(2, '0')
    return "$hour:$minute"
}

// -----------------------------------------------------------------------------
// KART DİZİLİM KURALLARI
// -----------------------------------------------------------------------------

private fun rowRangeOf(cards: List<DashboardCardItem>, index: Int): IntRange {
    var start = 0
    while (start < cards.size) {
        val isPair = !cards[start].isExpanded && cards.getOrNull(start + 1)?.isExpanded == false
        val end = if (isPair) start + 1 else start
        if (index <= end) return start..end
        start = end + 1
    }
    return index..index
}

private fun moveCard(cards: List<DashboardCardItem>, fromId: String, toId: String): List<DashboardCardItem> {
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

private fun fillGaps(cards: List<DashboardCardItem>): List<DashboardCardItem> {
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

private val DashboardCardsSaver = listSaver<List<DashboardCardItem>, String>(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoFlowsMainScreen(
    userId: String,
    onLogout: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showCardManagerSheet by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showBudgetChartDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    // İşlemler, limitler, birikim ve profil her hesap için ayrı tutulur.
    val prefs = remember(context, userId) { UserDataStore.userPrefs(context, userId) }
    val transactionViewModel: TransactionViewModel = viewModel(
        key = "transactions_$userId",
        factory = TransactionViewModel.factory(context.applicationContext as Application, userId)
    )
    val expenseCategoryGroups by transactionViewModel.expenseCategories.collectAsState()
    val incomeCategoryGroups by transactionViewModel.incomeCategories.collectAsState()
    val frequentExpenseSubCategories by transactionViewModel.frequentExpenseSubCategories.collectAsState()
    val frequentIncomeSubCategories by transactionViewModel.frequentIncomeSubCategories.collectAsState()
    val accountEntities by transactionViewModel.accounts.collectAsState()
    val accounts = remember(accountEntities) { accountEntities.map { AccountUi(it) } }
    val activeAccounts = remember(accounts) { accounts.filterNot { it.isArchived } }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    val assetEntities by transactionViewModel.assets.collectAsState()
    val tradeEntities by transactionViewModel.assetTrades.collectAsState()
    var showInvestments by rememberSaveable { mutableStateOf(false) }
    // Transfer düzenleyici: null ise kapalı; açıkken düzenlenen kaydı (yeni transferde null) taşır.
    var transferEditor by remember { mutableStateOf<TransferEditorRequest?>(null) }
    val settingsPrefs = remember(context) { SettingsPreferences(context) }
    val settingsState by settingsPrefs.settings.collectAsState(initial = SettingsUiState())
    var isLeftHanded by remember { mutableStateOf(prefs.getBoolean("left_handed", false)) }

    var profileEmail by rememberSaveable { mutableStateOf(prefs.getString("profile_email", "") ?: "") }
    var profileName by rememberSaveable { mutableStateOf(prefs.getString("profile_name", null) ?: profileEmail.substringBefore('@')) }
    var profilePhotoPath by rememberSaveable { mutableStateOf(prefs.getString("profile_photo_path", null)) }
    // Yeni kullanıcıda ülke ve para birimi cihaz bölgesinden gelir (desteklenmiyorsa ABD / USD).
    val deviceCountry = remember { AppCountry.deviceDefault() }
    var currency by rememberSaveable { mutableStateOf(prefs.getString("currency", null) ?: deviceCountry.defaultCurrency.displayLabel) }
    var country by rememberSaveable { mutableStateOf(prefs.getString("profile_country", null) ?: deviceCountry.storageName) }

    LaunchedEffect(profileEmail, profileName, profilePhotoPath, currency, country) {
        prefs.edit {
            putString("profile_email", profileEmail)
            putString("profile_name", profileName)
            if (profilePhotoPath != null) {
                putString("profile_photo_path", profilePhotoPath)
            } else {
                remove("profile_photo_path")
            }
            putString("currency", currency)
            putString("profile_country", country)
        }
    }

    var dashboardCards by rememberSaveable(stateSaver = DashboardCardsSaver) {
        mutableStateOf(DashboardCardType.entries.map { DashboardCardItem(it) })
    }

    // Finansal kayıtlar demo veriden değil, cihazda saklanan gerçek kullanıcı verisinden yüklenir.
    val transactions = remember { mutableStateListOf<TransactionItem>() }
    var roomInitialized by remember { mutableStateOf(false) }

    val categoryLimits = remember(prefs) {
        mutableStateMapOf<TransactionCategory, Double>().apply {
            putAll(decodeCategoryLimits(prefs).filterKeys { it.canHaveLimit })
        }
    }

    var savingsTarget by rememberSaveable { mutableDoubleStateOf(readSavedMoney(prefs, "savings_target", 0.0)) }
    var savingsCurrent by rememberSaveable { mutableDoubleStateOf(readSavedMoney(prefs, "savings_current", 0.0)) }
    val savingsContributions = remember(prefs) {
        mutableStateListOf<SavingsContribution>().apply { addAll(decodeSavingsContributions(prefs)) }
    }

    LaunchedEffect(savingsContributions.toList()) {
        prefs.edit { putString("savings_contributions_json", encodeSavingsContributions(savingsContributions)) }
    }

    // Ana para birimi ve ülke (sayı biçimi) tercihleri; tüm tutar gösterimleri bunlara bağlıdır.
    val mainCurrency = AppCurrency.fromSetting(currency)
    val selectedCountry = AppCountry.fromName(country)
    SideEffect {
        CurrencyPreference.main = mainCurrency
        CurrencyPreference.locale = selectedCountry.locale
    }
    LaunchedEffect(mainCurrency) {
        settingsPrefs.setCurrencySymbol(mainCurrency.symbol)
    }

    // Günlük döviz kurları: önce cihazdaki son kurlar, ardından (eskiyse) internetten güncellenir.
    LaunchedEffect(Unit) {
        ExchangeRateRepository.loadCached(context)
        ExchangeRateRepository.refresh(context)
    }
    val exchangeRates = ExchangeRateRepository.rates
    LaunchedEffect(isLeftHanded) {
        settingsPrefs.setOneHandedMode(if (isLeftHanded) OneHandedMode.LEFT else OneHandedMode.RIGHT)
    }
    // "Bakiyeleri gizle" tüm ekranda formatCurrency üzerinden uygulanır.
    LaunchedEffect(settingsState.hideBalances) {
        BalancePrivacy.hidden = settingsState.hideBalances
    }
    // Bütçe dönemi başlangıç günü tüm ay gruplamalarına (yearMonthOf) uygulanır.
    SideEffect { BudgetPeriod.startDay = settingsState.budgetStartDay }

    LaunchedEffect(transactionViewModel) {
        val migratedFromPreferences = decodeTransactions(prefs).map { it.toRoomEntity() }
        val storedTransactions = transactionViewModel.initializeTransactions(
            migratedFromPreferences,
            defaultCurrencyCode = AppCurrency.fromSetting(currency).code
        )
        val loaded = storedTransactions.map { it.toUiItem() }
        transactions.clear()
        // Kayıt bazlı para biriminden önceki sürümlerde tüm tutarlar ana birim kabul ediliyordu
        // ama "TRY" etiketiyle saklanıyordu. Bir kereliğine o zamanki ana birimle etiketlenir.
        if (!prefs.getBoolean(KEY_CURRENCY_PER_TRANSACTION, false)) {
            val legacyMain = AppCurrency.fromSetting(prefs.getString("currency", null)).code
            transactions.addAll(loaded.map { it.copy(currencyCode = legacyMain) })
            // Bayrak, etiketler veritabanına yazıldıktan sonra (aşağıdaki eşitlemede) kaydedilir.
        } else {
            transactions.addAll(loaded)
        }
        roomInitialized = true
    }
    LaunchedEffect(roomInitialized, transactions.toList()) {
        if (roomInitialized) {
            prefs.edit { putString("transactions_json", encodeTransactions(transactions)) }
            transactionViewModel.syncTransactions(transactions.map { it.toRoomEntity() })
            if (!prefs.getBoolean(KEY_CURRENCY_PER_TRANSACTION, false)) {
                prefs.edit { putBoolean(KEY_CURRENCY_PER_TRANSACTION, true) }
            }
        }
    }

    // Hesaplama ve gösterim için ana para birimine çevrilmiş görünüm. Kaydetme/düzenleme
    // her zaman [transactions] içindeki özgün kayıt üzerinden yapılır (bkz. originalOf).
    val displayTransactions = remember(transactions.toList(), mainCurrency, exchangeRates) {
        transactions.map { it.inMainCurrency(mainCurrency, exchangeRates) }
    }
    val unconvertedCount = displayTransactions.count {
        it.type != TransactionType.TRANSFER &&
            it.originalAmount == null && !it.currencyCode.equals(mainCurrency.code, ignoreCase = true)
    }
    // Hesap bakiyeleri (her hesap kendi biriminde) ve ana birimdeki toplam varlık.
    val accountBalances = remember(accountEntities, transactions.toList(), tradeEntities, exchangeRates) {
        AccountBalances.compute(
            accountEntities.map { AccountInfo(it.id, it.currencyCode, it.openingBalance) },
            // Yatırım alım/satımları yalnızca bakiyeyi etkiler; gelir/gider sayılmaz.
            transactions.map { it.toMovement() } + tradeMovements(tradeEntities, accountEntities),
            exchangeRates
        )
    }
    val (accountsTotal, accountsTotalApproximate) = remember(activeAccounts, accountBalances, mainCurrency, exchangeRates) {
        AccountBalances.total(
            activeAccounts.map { AccountInfo(it.id, it.entity.currencyCode, it.entity.openingBalance) },
            accountBalances,
            mainCurrency.code,
            exchangeRates
        )
    }
    val accountsWithRecords = remember(transactions.toList(), tradeEntities) {
        buildSet {
            tradeEntities.forEach { trade -> trade.accountId?.let { add(it) } }
            transactions.forEach { item ->
                add(item.accountId)
                item.transferToAccountId?.let { add(it) }
            }
        }
    }
    // Yatırım portföyü (ana birimde); fiyatlar PriceRepository durumundan okunur.
    LaunchedEffect(context) { PriceRepository.loadCached(context) }
    LaunchedEffect(assetEntities.map { it.id to it.currencyCode }, mainCurrency) {
        if (assetEntities.isNotEmpty()) {
            PriceRepository.refresh(context, assetEntities.map { it.priceRequest(mainCurrency.code) })
        }
    }
    val portfolio = summarize(computeHoldings(assetEntities, tradeEntities, exchangeRates, mainCurrency.code))

    // ---- Bildirimler ----
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) ReminderWorker.runNow(context) }

    LaunchedEffect(Unit) {
        GoFlowsNotifications.ensureChannels(context)
        ReminderWorker.schedule(context)
    }
    // Bildirimler açıksa ve izin yoksa (Android 13+) izni bir kez iste; reddedilirse
    // Ayarlar → Bildirimler içinden tekrar açılabilir.
    LaunchedEffect(settingsState.budgetAlertsEnabled, settingsState.paymentRemindersEnabled) {
        val wantsNotifications = settingsState.budgetAlertsEnabled || settingsState.paymentRemindersEnabled
        if (wantsNotifications &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            !GoFlowsNotifications.canPost(context) &&
            !prefs.getBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, false)
        ) {
            prefs.edit { putBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, true) }
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Ödeme hatırlatıcıları: veri veya ayar değişince arka plan kontrolünü hemen çalıştır.
    LaunchedEffect(roomInitialized, transactions.toList(), settingsState.paymentRemindersEnabled, settingsState.storyHorizonDays) {
        if (roomInitialized && settingsState.paymentRemindersEnabled) {
            kotlinx.coroutines.delay(1_500) // Room yazımının bitmesini bekle
            ReminderWorker.runNow(context)
        }
    }
    // Bütçe sınırı uyarıları: içinde bulunulan dönemde bir kategori limitinin %80'ine
    // ve %100'üne ulaşıldığında, her eşik için dönemde bir kez bildirim.
    LaunchedEffect(roomInitialized, displayTransactions, categoryLimits.toMap(), settingsState.budgetAlertsEnabled, BudgetPeriod.startDay) {
        if (!roomInitialized || !settingsState.budgetAlertsEnabled || categoryLimits.isEmpty()) return@LaunchedEffect
        val period = yearMonthOf(System.currentTimeMillis())
        val periodTag = "${period.first}-${period.second}"
        val spentByCategory = displayTransactions
            .filter { it.type == TransactionType.EXPENSE && yearMonthOf(it.timestampMillis) == period }
            .groupBy { it.category }
            .mapValues { (_, items) -> items.sumOf { it.amount } }
        val notified = prefs.getStringSet(KEY_NOTIFIED_BUDGET_ALERTS, emptySet()).orEmpty()
        val marks = notified.filter { it.contains("|$periodTag|") }.toMutableSet()
        categoryLimits.toMap().forEach { (category, limit) ->
            if (limit <= 0.0) return@forEach
            val spent = spentByCategory[category] ?: 0.0
            val threshold = when {
                spent >= limit -> 100
                spent >= limit * 0.8 -> 80
                else -> return@forEach
            }
            val mark = "${category.name}|$periodTag|$threshold"
            if (mark in marks) return@forEach
            val (title, text) = if (threshold == 100) {
                txt(R.string.limiti_asildi, category.label) to
                    txt(R.string.bu_donem_harcadin_limitin, formatCurrency(spent), formatCurrency(limit))
            } else {
                txt(R.string.limitinin_80_ine_ulastin, category.label) to
                    txt(R.string.kalan_limit, formatCurrency(limit - spent), formatCurrency(limit))
            }
            GoFlowsNotifications.post(context, GoFlowsNotifications.CHANNEL_BUDGET, mark.hashCode(), title, text)
            marks += mark
            if (threshold == 100) marks += "${category.name}|$periodTag|80"
        }
        if (marks != notified) prefs.edit { putStringSet(KEY_NOTIFIED_BUDGET_ALERTS, marks) }
    }

    fun originalOf(item: TransactionItem): TransactionItem =
        transactions.firstOrNull { it.id == item.id } ?: item.copy(
            amount = item.originalAmount ?: item.amount,
            originalAmount = null
        )
    LaunchedEffect(categoryLimits.toMap()) {
        prefs.edit { putString("category_limits_json", encodeCategoryLimits(categoryLimits)) }
    }
    LaunchedEffect(savingsTarget) {
        prefs.edit { putString("savings_target", savingsTarget.toString()) }
    }
    LaunchedEffect(savingsCurrent) {
        prefs.edit { putString("savings_current", savingsCurrent.toString()) }
    }

    var editorInitialType by remember { mutableStateOf<TransactionType?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionItem?>(null) }
    val activeType = editingTransaction?.type ?: editorInitialType

    // AI fiş akışından açılan düzenleyicide tür zaten giderdir; üstteki tür seçici gizlenir.
    var editorFromAiFlow by remember { mutableStateOf(false) }

    // Düzenleyici açıkken başka bir menüye geçilmek istenirse burada tutulur:
    // kaydedilmemiş değişiklik varsa önce uyarı gösterilir, sonra geçiş yapılır.
    var pendingTabAfterEditor by remember { mutableStateOf<Int?>(null) }
    var pendingProfileAfterEditor by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Fiş tarama ve AI hızlı işlem merkezi akışı
    var showAiInputHub by remember { mutableStateOf(false) }
    var voicePrefillTitle by remember { mutableStateOf<String?>(null) }
    var voicePresetCategory by remember { mutableStateOf<TransactionCategory?>(null) }
    var voicePresetSubCategoryId by remember { mutableStateOf<String?>(null) }
    // Sesli girişte söylenen para birimi (ör. "50 pounds" → GBP); söylenmediyse null ve ana para birimi kullanılır.
    var voicePresetCurrencyCode by remember { mutableStateOf<String?>(null) }
    var isProcessingGallery by remember { mutableStateOf(false) }

    var showReceiptScanner by remember { mutableStateOf(false) }
    var scannedPhotoPath by remember { mutableStateOf<String?>(null) }
    var scannedTotalText by remember { mutableStateOf<String?>(null) }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isProcessingGallery = true
            coroutineScope.launch {
                val result = analyzeReceiptUri(context, uri)
                isProcessingGallery = false
                showAiInputHub = false
                if (result != null) {
                    scannedPhotoPath = result.first.absolutePath
                    scannedTotalText = result.second
                    voicePrefillTitle = null
                    voicePresetCategory = null
                    voicePresetSubCategoryId = null
                    voicePresetCurrencyCode = null
                    editingTransaction = null
                    editorFromAiFlow = true
                    editorInitialType = TransactionType.EXPENSE
                }
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val results = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = results?.firstOrNull() ?: ""
            if (spokenText.isNotBlank()) {
                val parsed = VoiceExpenseParser.parse(spokenText, Strings.locale.toLanguageTag(), mainCurrency.code)
                scannedTotalText = parsed.amountText
                voicePrefillTitle = parsed.title
                    ?: parsed.subCategoryId?.let { CategoryNameResolver.resolve(context, it) }
                    ?: parsed.categoryId?.let { TransactionCategory.fromId(it)?.label }
                    ?: txt(R.string.harcama)
                voicePresetCategory = TransactionCategory.fromId(parsed.categoryId)
                voicePresetSubCategoryId = parsed.subCategoryId
                voicePresetCurrencyCode = parsed.currencyCode
                showAiInputHub = false
                scannedPhotoPath = null
                editingTransaction = null
                editorFromAiFlow = true
                editorInitialType = TransactionType.EXPENSE
            }
        }
    }

    // Düzenleyici kapandığında bekleyen menü veya profil geçişini uygula.
    LaunchedEffect(activeType, pendingTabAfterEditor, pendingProfileAfterEditor) {
        if (activeType == null) {
            if (pendingProfileAfterEditor) {
                showSettings = true
                pendingProfileAfterEditor = false
            } else if (pendingTabAfterEditor != null) {
                selectedTab = pendingTabAfterEditor!!
                pendingTabAfterEditor = null
            }
        }
    }

    fun commitCards(cards: List<DashboardCardItem>) {
        val (visible, hidden) = cards.partition { it.isVisible }
        dashboardCards = fillGaps(visible) + hidden
    }

    fun updateCard(cardId: String, transform: (DashboardCardItem) -> DashboardCardItem) {
        commitCards(dashboardCards.map { if (it.type.id == cardId) transform(it) else it })
    }

    val toggleCardExpand: (String) -> Unit = { id ->
        updateCard(id) { it.copy(isExpanded = !it.isExpanded) }
    }

    val hideCard: (String) -> Unit = { id ->
        updateCard(id) { it.copy(isVisible = false) }
    }

    val setVisibleCardsOrder: (List<DashboardCardItem>) -> Unit = { reorderedVisible ->
        val hidden = dashboardCards.filterNot { it.isVisible }
        commitCards(reorderedVisible + hidden)
    }

    fun saveTransaction(item: TransactionItem) {
        val safeAmount = normalizeMoney(item.amount) ?: return
        val safeCategory = item.category.takeIf { it.defaultType == item.type }
            ?: fallbackCategory(item.type)
        val isTransfer = item.type == TransactionType.TRANSFER
        // Transferin iki ucu da geçerli ve farklı hesap olmalı; tutar hedef birimde saklanır.
        val safeTransferAmount = if (isTransfer) {
            val target = item.transferToAccountId?.takeIf { it != item.accountId } ?: return
            if (target.isBlank()) return
            normalizeMoney(item.transferToAmount ?: safeAmount) ?: return
        } else null
        val oldRecurringId = transactions.firstOrNull { it.id == item.id }?.recurringId
        val recurrenceToStop = if (!item.isRecurring) {
            (item.recurringId ?: oldRecurringId)?.takeIf { it.isNotBlank() }
        } else null

        // Bir tekrarlayan işlemi kapatınca yalnızca o satırı değil, bağlı planı da sonlandır.
        if (recurrenceToStop != null) {
            transactions.indices.forEach { index ->
                val existing = transactions[index]
                if (existing.recurringId == recurrenceToStop) {
                    transactions[index] = existing.copy(isRecurring = false, recurringId = null)
                }
            }
        }

        val safeItem = item.copy(
            title = item.title.trim().ifBlank { safeCategory.label },
            amount = safeAmount,
            originalAmount = null,
            category = safeCategory,
            categoryId = if (isTransfer) TransactionCategory.TRANSFER.id else item.categoryId,
            subCategoryId = if (isTransfer) null else item.subCategoryId,
            isRecurring = item.isRecurring && !isTransfer,
            transferToAccountId = if (isTransfer) item.transferToAccountId else null,
            transferToAmount = safeTransferAmount,
            recurringId = if (item.isRecurring && !isTransfer) {
                item.recurringId?.takeIf { it.isNotBlank() } ?: item.id
            } else null
        )
        val existingIndex = transactions.indexOfFirst { it.id == safeItem.id }
        if (existingIndex >= 0) transactions[existingIndex] = safeItem
        else transactions.add(0, safeItem)
    }

    fun deleteTransactionWithUndo(item: TransactionItem) {
        val index = transactions.indexOfFirst { it.id == item.id }
        if (index < 0) return
        // Geri alındığında gösterim kopyası değil, özgün kayıt geri eklenir.
        val removedItem = transactions.removeAt(index)
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = txt(R.string.silindi, item.title),
                actionLabel = txt(R.string.geri_al),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                transactions.add(index.coerceIn(0, transactions.size), removedItem)
            }
        }
    }

    fun deleteMultipleWithUndo(ids: Set<String>) {
        if (ids.isEmpty()) return
        val removed = transactions.filter { it.id in ids }
        transactions.removeAll { it.id in ids }
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = txtPlural(R.plurals.islem_silindi, removed.size),
                actionLabel = txt(R.string.geri_al),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                transactions.addAll(0, removed)
            }
        }
    }

    fun repeatTransactionNow(item: TransactionItem) {
        val copy = originalOf(item).copy(
            id = UUID.randomUUID().toString(),
            timestampMillis = System.currentTimeMillis(),
            isRecurring = false,
            recurringId = null
        )
        transactions.add(0, copy)
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = txt(R.string.bugune_tekrarlandi, item.title),
                duration = SnackbarDuration.Short
            )
        }
    }

    // ---- Ana para birimi / ülke değişikliği ----
    var pendingCurrencyChange by remember { mutableStateOf<AppCurrency?>(null) }
    var pendingCountrySuggestion by remember { mutableStateOf<AppCountry?>(null) }

    fun hasMoneyData(): Boolean =
        transactions.isNotEmpty() || categoryLimits.isNotEmpty() ||
            savingsTarget > 0.0 || savingsCurrent > 0.0 || savingsContributions.isNotEmpty() ||
            accountEntities.any { it.openingBalance != 0.0 }

    fun requestMainCurrencyChange(target: AppCurrency) {
        if (target == mainCurrency) return
        // Henüz para verisi yoksa çevrilecek bir şey yoktur; doğrudan geçilir. Boş hesaplar
        // (ör. ilk açılışta oluşan ana hesap) yeni ana birime taşınır.
        if (!hasMoneyData()) {
            accountEntities
                .filter { it.currencyCode.equals(mainCurrency.code, ignoreCase = true) }
                .forEach { account ->
                    coroutineScope.launch { transactionViewModel.saveAccount(account.copy(currencyCode = target.code)) }
                }
            currency = target.displayLabel
            return
        }
        pendingCurrencyChange = target
        coroutineScope.launch { ExchangeRateRepository.refresh(context) }
    }

    /**
     * Ana birimi değiştirir. Limitler ve birikim (ana birimde tutulan bütçe ayarları) her zaman
     * çevrilir; [convertRecords] true ise işlemler de bugünkü kurla kalıcı olarak dönüştürülür.
     */
    fun applyMainCurrencyChange(target: AppCurrency, rates: ExchangeRates, convertRecords: Boolean) {
        val from = mainCurrency
        // Limit ve birikim değerleri yuvarlanmadan çevrilir: TL → € → TL gibi gidiş-dönüşlerde
        // kuruş sapması (2.500 → 2.500,08) oluşmaz; ekranda zaten biçimlenerek gösterilir.
        fun convertSetting(value: Double): Double =
            rates.convert(value, from.code, target.code) ?: value

        categoryLimits.keys.toList().forEach { key ->
            categoryLimits[key]?.let { categoryLimits[key] = convertSetting(it) }
        }
        savingsTarget = convertSetting(savingsTarget)
        savingsCurrent = convertSetting(savingsCurrent)
        savingsContributions.indices.forEach { index ->
            val contribution = savingsContributions[index]
            savingsContributions[index] = contribution.copy(amount = convertSetting(contribution.amount))
        }
        if (convertRecords) {
            // Eski ana birimdeki hesaplar yeni birime geçer; döviz hesapları (ör. € hesabı) ve
            // onlardaki kayıtlar kendi biriminde kalır. Transferde iki uç ayrı ayrı ele alınır.
            val convertedAccounts = accountEntities
                .filter { it.currencyCode.equals(from.code, ignoreCase = true) }
                .map { it.id }
                .toSet()
            accountEntities.filter { it.id in convertedAccounts }.forEach { account ->
                val opening = rates.convert(account.openingBalance, from.code, target.code) ?: account.openingBalance
                coroutineScope.launch {
                    transactionViewModel.saveAccount(
                        account.copy(currencyCode = target.code, openingBalance = roundMoney(opening, target.fractionDigits))
                    )
                }
            }
            transactions.indices.forEach { index ->
                var item = transactions[index]
                if (item.accountId in convertedAccounts && !item.currencyCode.equals(target.code, ignoreCase = true)) {
                    rates.convert(item.amount, item.currencyCode, target.code)?.let { converted ->
                        item = item.copy(amount = roundMoney(converted, target.fractionDigits), currencyCode = target.code)
                    }
                }
                val received = item.transferToAmount
                if (item.type == TransactionType.TRANSFER && item.transferToAccountId in convertedAccounts && received != null) {
                    rates.convert(received, from.code, target.code)?.let { converted ->
                        item = item.copy(transferToAmount = roundMoney(converted, target.fractionDigits))
                    }
                }
                if (item != transactions[index]) transactions[index] = item
            }
            val convertedTrades = tradeEntities.filter { it.accountId in convertedAccounts && it.cashAmount != null }.map { trade ->
                val converted = rates.convert(trade.cashAmount ?: 0.0, from.code, target.code)
                trade.copy(cashAmount = converted?.let { roundMoney(it, target.fractionDigits) } ?: trade.cashAmount)
            }
            if (convertedTrades.isNotEmpty()) coroutineScope.launch { transactionViewModel.saveTrades(convertedTrades) }
        }
        currency = target.displayLabel
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = txt(R.string.ana_para_birimi_olarak, target.displayName(Strings.locale), target.symbol),
                duration = SnackbarDuration.Short
            )
        }
    }

    val activity = context as? Activity
    BackHandler(enabled = activeType == null && !showCardManagerSheet && !showSettings && !showReceiptScanner && !showBudgetChartDialog && !showAiInputHub && !showAccounts && !showInvestments) {
        activity?.moveTaskToBack(true)
    }

    // İşlem satırları hesap adlarını buradan okur (gönderen → alan hesap, hesap etiketi).
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }
    // Özel kategoriler (kimlik → kayıt): işlem satırları gerçek adı/simgesi için buradan okur.
    val customCategoriesById = remember(expenseCategoryGroups, incomeCategoryGroups) {
        (expenseCategoryGroups + incomeCategoryGroups).map { it.category }.filter { it.isCustom }.associateBy { it.id }
    }
    CompositionLocalProvider(
        LocalAccounts provides accountsById,
        LocalCategoryEntities provides customCategoriesById
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (showBudgetChartDialog) {
            BudgetMonthlyChartDialog(
                transactions = displayTransactions,
                onDismiss = { showBudgetChartDialog = false }
            )
        }
        Scaffold(
            containerColor = GoFlowsColors.background,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color.White,
                        actionColor = GoFlowsColors.green,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            topBar = {
                GoFlowsTopBar(
                    barColor = GoFlowsColors.surface,
                    // İşlem düzenleyici açıkken kategori düzenleme kısayolu gizlenir.
                    showCardEditIcon = selectedTab == 0 && activeType == null,
                    onEditCardsClick = { showCardManagerSheet = true },
                    profileName = profileName,
                    profilePhotoPath = profilePhotoPath,
                    onProfileClick = {
                        if (activeType != null) {
                            pendingProfileAfterEditor = true
                            pendingTabAfterEditor = null
                        } else {
                            showSettings = true
                        }
                    }
                )
            },
            bottomBar = {
                GoFlowsBottomBar(
                    barColor = GoFlowsColors.surface,
                    selectedIndex = selectedTab,
                    onTabSelected = { tab ->
                        // Düzenleyici açıkken sekme değişikliği doğrudan uygulanmaz;
                        // kaydedilmemiş değişiklik varsa düzenleyici uyarı gösterir.
                        if (activeType != null) {
                            pendingProfileAfterEditor = false
                            pendingTabAfterEditor = tab
                        } else {
                            pendingProfileAfterEditor = false
                            selectedTab = tab
                        }
                    },
                    onAiTap = {
                        showAiInputHub = true
                    },
                    onAiLongPress = {
                        editorFromAiFlow = false
                        editingTransaction = null
                        editorInitialType = TransactionType.INCOME
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Dönem başlangıç günü değişince ekranlar yeni dönemle baştan kurulur.
                key(BudgetPeriod.startDay) {
                when (selectedTab) {
                    0 -> GenelBakisContent(
                        cards = dashboardCards,
                        transactions = displayTransactions,
                        unconvertedCount = unconvertedCount,
                        upcomingHorizonDays = settingsState.storyHorizonDays,
                        categoryLimits = categoryLimits.toMap(),
                        savingsCurrent = savingsCurrent,
                        savingsTarget = savingsTarget,
                        savingsContributions = savingsContributions,
                        onToggleExpand = toggleCardExpand,
                        onHideCard = hideCard,
                        onReorderVisibleCards = setVisibleCardsOrder,
                        onSeeAllTransactionsClick = { selectedTab = 1 },
                        onBudgetCardClick = { showBudgetChartDialog = true },
                        accountsTotal = accountsTotal,
                        accountsTotalApproximate = accountsTotalApproximate,
                        accountCount = activeAccounts.size,
                        onAccountsCardClick = { showAccounts = true },
                        portfolio = portfolio,
                        onInvestmentsCardClick = { showInvestments = true }
                    )
                    1 -> IslemlerContent(
                        transactions = displayTransactions,
                        onEditTransaction = { item ->
                            if (item.type == TransactionType.TRANSFER) {
                                transferEditor = TransferEditorRequest(originalOf(item))
                            } else {
                                editorFromAiFlow = false
                                editorInitialType = null
                                editingTransaction = originalOf(item)
                            }
                        },
                        onDeleteTransaction = { item -> deleteTransactionWithUndo(item) },
                        onDeleteMultiple = { ids -> deleteMultipleWithUndo(ids) },
                        onRepeatTransaction = { item -> repeatTransactionNow(item) }
                    )
                    2 -> ButceContent(
                        transactions = displayTransactions,
                        categoryLimits = categoryLimits.toMap(),
                        savingsCurrent = savingsCurrent,
                        savingsTarget = savingsTarget,
                        savingsContributions = savingsContributions,
                        onUpdateSavingsTarget = { newTarget ->
                            if (newTarget.isFinite() && newTarget >= 0.0) savingsTarget = newTarget
                        },
                        onUpdateSavingsCurrent = { newCurrent ->
                            if (newCurrent.isFinite() && newCurrent >= 0.0) savingsCurrent = newCurrent
                        },
                        onUpdateCategoryLimit = { cat, newLimit ->
                            if (cat.canHaveLimit) {
                                if (newLimit <= 0.0) {
                                    categoryLimits.remove(cat)
                                } else {
                                    categoryLimits[cat] = newLimit
                                }
                            }
                        },
                        onAddToSavings = { delta ->
                            val amountToAdd = if (delta.isFinite() && delta > 0.0) {
                                minOf(delta, (savingsTarget - savingsCurrent).coerceAtLeast(0.0))
                            } else 0.0
                            if (amountToAdd > 0.0) {
                                savingsCurrent = (savingsCurrent + amountToAdd).coerceAtMost(savingsTarget)
                                savingsContributions.add(SavingsContribution(amount = amountToAdd))
                                coroutineScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        message = txt(R.string.birikim_kumbarasina_eklendi, formatCurrency(amountToAdd)),
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            }
                        },
                        onMarkRecurringPaid = { template ->
                            val paidItem = originalOf(template).copy(
                                id = UUID.randomUUID().toString(),
                                timestampMillis = System.currentTimeMillis(),
                                recurringId = recurringKey(template)
                            )
                            transactions.add(0, paidItem)
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    message = txt(R.string.odendi_olarak_islendi, template.title),
                                    duration = SnackbarDuration.Short
                                )
                            }
                        },
                        onQuickAddExpenseForCategory = { cat ->
                            editorFromAiFlow = false
                            editingTransaction = TransactionItem(
                                title = "",
                                amount = 0.0,
                                type = TransactionType.EXPENSE,
                                category = cat
                            )
                            editorInitialType = null
                        }
                    )
                    3 -> RaporlarContent(transactions = displayTransactions)
                }
                }
            }

            if (showCardManagerSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showCardManagerSheet = false },
                    containerColor = Color(0xFF1A222B),
                    contentColor = Color.White
                ) {
                    CardManagerSheetContent(
                        cards = dashboardCards,
                        onToggleVisibility = { id ->
                            updateCard(id) { it.copy(isVisible = !it.isVisible) }
                        }
                    )
                }
            }

            if (activeType != null) {
                val isFreshCategoryPreset = editingTransaction != null &&
                        editingTransaction?.amount == 0.0 &&
                        editingTransaction?.title.isNullOrBlank()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF131921))
                        .zIndex(999f)
                ) {
                    TransactionEditorSheet(
                        categoryViewModel = transactionViewModel,
                        initialType = activeType,
                        existingItem = if (isFreshCategoryPreset) null else editingTransaction,
                        presetCategory = voicePresetCategory ?: (if (isFreshCategoryPreset) editingTransaction?.category else null),
                        presetSubCategoryId = voicePresetSubCategoryId ?: (if (isFreshCategoryPreset) editingTransaction?.subCategoryId else null),
                        categoryUsage = transactions.groupingBy { it.category }.eachCount(),
                        currencyCode = mainCurrency.code,
                        accounts = activeAccounts,
                        categoryUsageById = transactions.groupingBy { it.categoryId }.eachCount(),
                        expenseCategoryGroups = expenseCategoryGroups,
                        incomeCategoryGroups = incomeCategoryGroups,
                        frequentExpenseSubCategories = frequentExpenseSubCategories,
                        frequentIncomeSubCategories = frequentIncomeSubCategories,
                        scannedPhotoPath = scannedPhotoPath,
                        scannedTotalText = scannedTotalText,
                        initialTitle = voicePrefillTitle,
                        presetCurrencyCode = voicePresetCurrencyCode,
                        // AI fiş akışında tür zaten giderdir; üstteki Gelir/Gider seçici gösterilmez.
                        showTypeSelector = !editorFromAiFlow,
                        pendingExitRequest = pendingTabAfterEditor != null || pendingProfileAfterEditor,
                        onCancelPendingExit = {
                            pendingTabAfterEditor = null
                            pendingProfileAfterEditor = false
                        },
                        onAmountImeDone = {},
                        onCustomCategoryDeleted = { deletedId ->
                            // Silinen özel kategorideki kayıtlar bellekte de "Diğer"e taşınır;
                            // aksi halde sonraki eşitleme var olmayan kategoriyi yazmaya çalışırdı.
                            transactions.indices.forEach { index ->
                                val existing = transactions[index]
                                if (existing.categoryId == deletedId) {
                                    val fallback = fallbackCategory(existing.type)
                                    transactions[index] = existing.copy(
                                        category = fallback,
                                        categoryId = fallback.id,
                                        subCategoryId = null
                                    )
                                }
                            }
                        },
                        onSave = { saved ->
                            saveTransaction(saved)
                            editorInitialType = null
                            editingTransaction = null
                            scannedPhotoPath = null
                            scannedTotalText = null
                            voicePrefillTitle = null
                            voicePresetCategory = null
                            voicePresetSubCategoryId = null
                            voicePresetCurrencyCode = null
                            editorFromAiFlow = false
                        },
                        onDelete = if (!isFreshCategoryPreset && editingTransaction != null) {
                            {
                                val target = editingTransaction!!
                                deleteTransactionWithUndo(target)
                                editorInitialType = null
                                editingTransaction = null
                                scannedPhotoPath = null
                                scannedTotalText = null
                                voicePrefillTitle = null
                                voicePresetCategory = null
                                voicePresetSubCategoryId = null
                                voicePresetCurrencyCode = null
                                editorFromAiFlow = false
                            }
                        } else null,
                        onDismiss = {
                            editorInitialType = null
                            editingTransaction = null
                            scannedPhotoPath = null
                            scannedTotalText = null
                            voicePrefillTitle = null
                            voicePresetCategory = null
                            voicePresetSubCategoryId = null
                            voicePresetCurrencyCode = null
                            editorFromAiFlow = false
                        }
                    )
                }
            }
        }

        // Hesaplar ekranı (tam ekran overlay): bakiyeler, hesap ekleme/düzenleme, transfer.
        if (showAccounts) {
            AccountsScreen(
                accounts = accounts,
                balances = accountBalances,
                total = accountsTotal,
                totalApproximate = accountsTotalApproximate,
                accountsWithRecords = accountsWithRecords,
                nextSortOrder = (accountEntities.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                onBack = { showAccounts = false },
                onSaveAccount = { entity -> coroutineScope.launch { transactionViewModel.saveAccount(entity) } },
                onDeleteAccount = { account ->
                    coroutineScope.launch {
                        transactionViewModel.deleteAccount(account.id)
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = txt(R.string.silindi, account.displayName),
                            duration = SnackbarDuration.Short
                        )
                    }
                },
                onNewTransfer = { transferEditor = TransferEditorRequest(null) }
            )
        }

        // Yatırımlar ekranı (tam ekran overlay): altın, hisse, kripto; fiyatlar otomatik.
        if (showInvestments) {
            InvestmentsScreen(
                assets = assetEntities,
                trades = tradeEntities,
                accounts = accounts,
                rates = exchangeRates,
                country = selectedCountry,
                onBack = { showInvestments = false },
                onSaveTrade = { asset, trade -> coroutineScope.launch { transactionViewModel.saveTrade(asset, trade) } },
                onDeleteTrade = { trade -> coroutineScope.launch { transactionViewModel.deleteTrade(trade.id) } },
                onDeleteAsset = { asset ->
                    coroutineScope.launch {
                        transactionViewModel.deleteAsset(asset.id)
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(message = txt(R.string.silindi, asset.displayName), duration = SnackbarDuration.Short)
                    }
                }
            )
        }

        transferEditor?.let { request ->
            TransferEditorDialog(
                accounts = accounts,
                existing = request.existing,
                rates = exchangeRates,
                onSave = { item ->
                    saveTransaction(item)
                    transferEditor = null
                },
                onDelete = request.existing?.let { existing ->
                    {
                        deleteTransactionWithUndo(existing)
                        transferEditor = null
                    }
                },
                onDismiss = { transferEditor = null }
            )
        }

        // AI Hızlı İşlem Seçim Ekranı (tam ekran overlay).
        if (showAiInputHub) {
            AiInputHubOverlay(
                isLeftHanded = isLeftHanded,
                isProcessingGallery = isProcessingGallery,
                onDismiss = { showAiInputHub = false },
                onReceiptScan = {
                    showAiInputHub = false
                    showReceiptScanner = true
                },
                onGallerySelect = {
                    galleryPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onVoiceInput = {
                    showAiInputHub = false
                    runCatching {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Strings.locale.toLanguageTag())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, txt(R.string.voice_prompt))
                        }
                        voiceLauncher.launch(intent)
                    }.onFailure {
                        // fallback
                    }
                },
                onManualEntry = {
                    showAiInputHub = false
                    scannedPhotoPath = null
                    scannedTotalText = null
                    voicePrefillTitle = null
                    editingTransaction = null
                    editorFromAiFlow = true
                    editorInitialType = TransactionType.EXPENSE
                },
                onIncomeEntry = {
                    showAiInputHub = false
                    scannedPhotoPath = null
                    scannedTotalText = null
                    voicePrefillTitle = null
                    editingTransaction = null
                    editorFromAiFlow = true
                    editorInitialType = TransactionType.INCOME
                }
            )
        }

        // Fiş tarama kamerası (tam ekran overlay).
        if (showReceiptScanner) {
            // Geri tuşu yalnızca tarama ekranını kapatır (yoksa sistem uygulamayı kapatıyordu).
            // Yedek kameranın kendi BackHandler'ı sonra eklendiği için o açıkken öncelik ondadır.
            BackHandler { showReceiptScanner = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1000f)
            ) {
                ReceiptScanScreen(
                    isLeftHanded = isLeftHanded,
                    onClose = { showReceiptScanner = false },
                    onCaptured = { photoFile, totalText ->
                        showReceiptScanner = false
                        scannedPhotoPath = photoFile.absolutePath
                        scannedTotalText = totalText
                        editingTransaction = null
                        editorFromAiFlow = true
                        editorInitialType = TransactionType.EXPENSE
                    },
                    onManualEntry = {
                        showReceiptScanner = false
                        scannedPhotoPath = null
                        scannedTotalText = null
                        editingTransaction = null
                        editorFromAiFlow = true
                        editorInitialType = TransactionType.EXPENSE
                    }
                )
            }
        }

        // Profil ikonu ile açılan sadeleştirilmiş Ayarlar ekranı (tam ekran overlay).
        if (showSettings) {
            SettingsScreen(
                onBack = { showSettings = false },
                profileName = profileName,
                onUpdateProfileName = { profileName = it },
                profileEmail = profileEmail,
                onUpdateProfileEmail = { profileEmail = it },
                profilePhotoPath = profilePhotoPath,
                onUpdateProfilePhoto = { profilePhotoPath = it },
                currency = mainCurrency.displayLabel,
                onUpdateCurrency = { label -> requestMainCurrencyChange(AppCurrency.fromSetting(label)) },
                country = selectedCountry.storageName,
                onUpdateCountry = { name ->
                    val newCountry = AppCountry.fromName(name)
                    country = newCountry.storageName
                    // Ülke değişince o ülkenin para birimine geçmeyi öner (zorunlu değil).
                    if (newCountry.defaultCurrency != mainCurrency) pendingCountrySuggestion = newCountry
                },
                ratesStatus = exchangeRatesStatusText(exchangeRates, ExchangeRateRepository.isRefreshing, ExchangeRateRepository.lastRefreshFailed),
                onRefreshRates = { coroutineScope.launch { ExchangeRateRepository.refresh(context, force = true) } },
                transactions = transactions,
                onCreateBackup = {
                    JSONObject().apply {
                        put("transactions_json", encodeTransactions(transactions))
                        put("category_limits_json", encodeCategoryLimits(categoryLimits))
                        put("savings_contributions_json", encodeSavingsContributions(savingsContributions))
                        put("savings_target", savingsTarget)
                        put("savings_current", savingsCurrent)
                        // Limitler ve birikim ana para biriminde tutulduğu için birimi de yedeklenir.
                        put("main_currency", mainCurrency.code)
                        put("accounts_json", encodeAccounts(accountEntities))
                        put("investments_json", encodeInvestments(assetEntities, tradeEntities))
                        // Özel kategoriler de yedeklenir; yoksa yedekteki işlemler kategorisini kaybeder.
                        put("custom_categories_json", encodeCustomCategories(
                            (expenseCategoryGroups + incomeCategoryGroups)
                                .filter { it.category.isCustom || it.subCategories.any { sub -> sub.isCustom } }
                        ))
                    }.toString()
                },
                onRestoreBackup = { json ->
                    try {
                        val obj = JSONObject(json)
                        val txRaw = obj.optString("transactions_json", "")
                        val limitsRaw = obj.optString("category_limits_json", "")
                        val contribRaw = obj.optString("savings_contributions_json", "")
                        prefs.edit {
                            if (txRaw.isNotBlank()) putString("transactions_json", txRaw)
                            if (limitsRaw.isNotBlank()) putString("category_limits_json", limitsRaw)
                            if (contribRaw.isNotBlank()) putString("savings_contributions_json", contribRaw)
                            if (obj.has("savings_target")) putString("savings_target", obj.getDouble("savings_target").toString())
                            if (obj.has("savings_current")) putString("savings_current", obj.getDouble("savings_current").toString())
                        }
                        transactions.clear()
                        transactions.addAll(decodeTransactions(prefs))
                        categoryLimits.clear()
                        categoryLimits.putAll(decodeCategoryLimits(prefs).filterKeys { it.canHaveLimit })
                        savingsContributions.clear()
                        savingsContributions.addAll(decodeSavingsContributions(prefs))
                        savingsTarget = readSavedMoney(prefs, "savings_target", savingsTarget)
                        savingsCurrent = readSavedMoney(prefs, "savings_current", savingsCurrent)
                        val restoredMain = AppCurrency.fromCode(obj.optString("main_currency"))
                        restoredMain?.let { currency = it.displayLabel }
                        // Hesapları olmayan (eski sürüm) yedekte mevcut hesaplar korunur.
                        val accountsRaw = obj.optString("accounts_json", "")
                        if (accountsRaw.isNotBlank()) {
                            val restoredAccounts = decodeAccounts(accountsRaw)
                            coroutineScope.launch {
                                transactionViewModel.replaceAccounts(restoredAccounts, (restoredMain ?: mainCurrency).code)
                            }
                        }
                        // Özel kategoriler, işlemlerden önce yazılmalıdır (yabancı anahtar).
                        obj.optString("custom_categories_json", "").takeIf { it.isNotBlank() }?.let(::decodeCustomCategories)?.let { (cats, subs) ->
                            coroutineScope.launch { transactionViewModel.restoreCustomCategories(cats, subs) }
                        }
                        obj.optString("investments_json", "").takeIf { it.isNotBlank() }?.let(::decodeInvestments)?.let { (assets, trades) ->
                            coroutineScope.launch { transactionViewModel.replaceInvestments(assets, trades) }
                        }
                        true
                    } catch (e: Exception) {
                        e.printStackTrace()
                        false
                    }
                },
                onClearAllData = {
                    // "Tüm işlemleri, limitleri ve birikimleri temizle": birikim hedefi ve
                    // katkılar dahil hiçbir finansal veri geride kalmaz.
                    transactions.clear()
                    categoryLimits.clear()
                    savingsContributions.clear()
                    savingsCurrent = 0.0
                    savingsTarget = 0.0
                    // Hesaplar da sıfırlanır: yalnızca boş ana hesap kalır.
                    coroutineScope.launch { transactionViewModel.replaceAccounts(emptyList(), mainCurrency.code) }
                    coroutineScope.launch { transactionViewModel.replaceInvestments(emptyList(), emptyList()) }
                    prefs.edit { remove(KEY_NOTIFIED_BUDGET_ALERTS) }
                },
                onNavigateToTab = { tab ->
                    showSettings = false
                    selectedTab = tab
                },
                onLogout = onLogout
            )
        }

        pendingCountrySuggestion?.let { suggested ->
            CountryCurrencySuggestionDialog(
                country = suggested,
                current = mainCurrency,
                onAccept = {
                    pendingCountrySuggestion = null
                    requestMainCurrencyChange(suggested.defaultCurrency)
                },
                onDismiss = { pendingCountrySuggestion = null }
            )
        }

        pendingCurrencyChange?.let { target ->
            MainCurrencyChangeDialog(
                from = mainCurrency,
                to = target,
                rates = exchangeRates,
                isRefreshing = ExchangeRateRepository.isRefreshing,
                onApply = { convertRecords ->
                    exchangeRates?.let { applyMainCurrencyChange(target, it, convertRecords) }
                    pendingCurrencyChange = null
                },
                onRetry = { coroutineScope.launch { ExchangeRateRepository.refresh(context, force = true) } },
                onDismiss = { pendingCurrencyChange = null }
            )
        }
    }
    }
}

// -----------------------------------------------------------------------------
// ANA PARA BİRİMİ VE ÜLKE DEĞİŞİKLİĞİ
// -----------------------------------------------------------------------------

private fun formatRate(value: Double): String =
    NumberFormat.getNumberInstance(CurrencyPreference.locale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 4
        roundingMode = RoundingMode.HALF_UP
    }.format(value)

/** Ayarlarda gösterilen kur durumu: "13 Ara 18:40 · ExchangeRate-API" gibi. */
private fun exchangeRatesStatusText(rates: ExchangeRates?, isRefreshing: Boolean, failed: Boolean): String {
    if (isRefreshing) return txt(R.string.kurlar_guncelleniyor)
    if (rates == null) {
        return if (failed) txt(R.string.kurlar_alinamadi_internet_baglan) else txt(R.string.kurlar_henuz_alinmadi)
    }
    val time = formatLocalized("dMMMjjmm", rates.updatedAtMillis)
    val suffix = if (failed) txt(R.string.son_guncelleme_basarisiz) else ""
    return txt(R.string.guncellendi_kaynak, time, ExchangeRateRepository.SOURCE_NAME, suffix)
}

@Composable
private fun CountryCurrencySuggestionDialog(
    country: AppCountry,
    current: AppCurrency,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val suggested = country.defaultCurrency
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = { Text(txt(R.string.para_birimi_de_degissin), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Text(
                txt(R.string.icin_yaygin_para_birimi, country.displayName(Strings.locale), suggested.displayName(Strings.locale), suggested.symbol) +
                    txt(R.string.ana_para_birimini_yapmak, suggested.symbol) +
                    txt(R.string.istersen_ile_devam_edebilirsin, current.displayName(Strings.locale), country.displayName(Strings.locale)),
                color = GoFlowsColors.textSecondary,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onAccept) {
                Text(txt(R.string.kullan, suggested.symbol), color = GoFlowsColors.green, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.ile_devam_et, current.symbol), color = GoFlowsColors.textSecondary)
            }
        }
    )
}

/**
 * Ana para birimi değişikliği onayı. Profesyonel finans uygulamalarındaki gibi iki yol sunar:
 * kayıtlar kendi birimlerinde kalır ve kurla çevrilerek gösterilir (önerilen) ya da
 * tüm kayıtlar bugünkü kurla kalıcı olarak yeni birime dönüştürülür.
 */
@Composable
private fun MainCurrencyChangeDialog(
    from: AppCurrency,
    to: AppCurrency,
    rates: ExchangeRates?,
    isRefreshing: Boolean,
    onApply: (convertRecords: Boolean) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val canConvert = rates?.canConvert(from.code, to.code) == true
    var convertRecords by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GoFlowsColors.card,
        title = {
            Text(
                txt(R.string.ana_para_birimi_2, from.symbol, to.symbol),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!canConvert) {
                    Text(
                        if (isRefreshing) txt(R.string.guncel_doviz_kurlari_aliniyor)
                        else txt(R.string.mevcut_tutarlari_cevirmek_icin),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 14.sp
                    )
                    if (isRefreshing) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = GoFlowsColors.green)
                    }
                } else {
                    val rate = rates!!.convert(1.0, to.code, from.code) ?: 0.0
                    Text(
                        txt(R.string.guncel_kur_1, to.symbol, formatRate(rate), from.symbol),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    CurrencyChangeOption(
                        selected = !convertRecords,
                        title = txt(R.string.kayitlari_oldugu_gibi_koru),
                        description = txt(R.string.eski_islemlerin_olarak_kalir, from.symbol, to.symbol, to.symbol),
                        onClick = { convertRecords = false }
                    )
                    CurrencyChangeOption(
                        selected = convertRecords,
                        title = txt(R.string.tum_kayitlari_ya_cevir, to.symbol),
                        description = txt(R.string.butun_islemler_bugunku_kurla, to.symbol),
                        onClick = { convertRecords = true }
                    )
                    Text(
                        txt(R.string.kategori_limitlerin_ve_birikim, to.symbol),
                        color = GoFlowsColors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            if (canConvert) {
                TextButton(onClick = { onApply(convertRecords) }) {
                    Text(txt(R.string.uygula), color = GoFlowsColors.green, fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onRetry, enabled = !isRefreshing) {
                    Text(txt(R.string.tekrar_dene), color = GoFlowsColors.green, fontWeight = FontWeight.Bold)
                }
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
private fun CurrencyChangeOption(
    selected: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(
                1.dp,
                if (selected) GoFlowsColors.green else GoFlowsColors.divider,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = GoFlowsColors.green)
        )
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(Modifier.height(3.dp))
            Text(description, color = GoFlowsColors.textSecondary, fontSize = 12.sp)
        }
    }
}

// -----------------------------------------------------------------------------
// ÜST BAR
// -----------------------------------------------------------------------------
@Composable
private fun AppLogoIcon(modifier: Modifier = Modifier, iconSize: androidx.compose.ui.unit.Dp = 36.dp) {
    Box(
        modifier = modifier
            .size(iconSize)
            .clip(RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.app_logo),
            contentDescription = txt(R.string.app_logo),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun GoFlowsTopBar(
    barColor: Color,
    showCardEditIcon: Boolean,
    onEditCardsClick: () -> Unit,
    profileName: String,
    profilePhotoPath: String? = null,
    onProfileClick: () -> Unit
) {
    Surface(color = barColor, shadowElevation = 4.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppLogoIcon(iconSize = 36.dp)
                Spacer(Modifier.width(10.dp))
                Text("GoFlows", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showCardEditIcon) {
                    IconButton(onClick = onEditCardsClick) {
                        Icon(
                            Icons.Outlined.DashboardCustomize,
                            contentDescription = txt(R.string.kartlari_duzenle),
                            tint = GoFlowsColors.textSecondary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onProfileClick,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                ) {
                    ProfileAvatarImage(
                        photoPath = profilePhotoPath,
                        profileName = profileName,
                        size = 38.dp,
                        backgroundColor = Color(0xFF252E38),
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// ALT BAR VE ANİMASYONLU MERKEZ AI (+) BUTONU
// -----------------------------------------------------------------------------

@Composable
fun GoFlowsBottomBar(
    barColor: Color,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    onAiTap: () -> Unit,
    onAiLongPress: () -> Unit
) {
    Surface(color = barColor, shadowElevation = 8.dp) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(68.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                BottomNavItem(txt(R.string.genel_bakis), NavGlyph.HOME, selectedIndex == 0) { onTabSelected(0) }
                Box(modifier = Modifier.offset(x = (-14).dp)) {
                    BottomNavItem(txt(R.string.islemler), NavGlyph.RECEIPT, selectedIndex == 1) { onTabSelected(1) }
                }
                Spacer(modifier = Modifier.width(72.dp))
                BottomNavItem(txt(R.string.butce), NavGlyph.WALLET, selectedIndex == 2) { onTabSelected(2) }
                BottomNavItem(txt(R.string.raporlar), NavGlyph.CHART, selectedIndex == 3) { onTabSelected(3) }
            }

            Box(
                modifier = Modifier
                    .navigationBarsPadding()
                    .offset(y = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                // Gelir kısayolu yanlışlıkla tetiklenmesin diye uzun basma süresi iki katı.
                val baseViewConfig = LocalViewConfiguration.current
                val slowLongPress = remember(baseViewConfig) { SlowLongPressViewConfiguration(baseViewConfig) }
                CompositionLocalProvider(LocalViewConfiguration provides slowLongPress) {
                    CenterAiWavePlusButton(onTap = onAiTap, onLongPress = onAiLongPress)
                }
            }
        }
    }
}

/** Uzun basma süresini iki katına çıkaran ViewConfiguration sarmalayıcısı. */
private class SlowLongPressViewConfiguration(
    private val base: ViewConfiguration
) : ViewConfiguration by base {
    override val longPressTimeoutMillis: Long
        get() = base.longPressTimeoutMillis * 2
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CenterAiWavePlusButton(
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "ai_wave_plus_transition")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ai_wave_phase"
    )
    val outerBreath by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_outer_breath"
    )
    val plusPulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_plus_pulse"
    )

    // Merkez simge döngüsü: artı (gelir/gider) -> fiş (OCR) -> mikrofon (ses)
    val reducedMotion = rememberReducedMotion()
    val glyphPhaseAnim by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = AI_GLYPH_COUNT.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ai_glyph_phase"
    )
    val glyphPhase = if (reducedMotion || isPressed) 0f else glyphPhaseAnim
    val ringSpinAnim by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ai_ring_spin"
    )
    val ringSpin = if (reducedMotion) 0f else ringSpinAnim

    // Basılı tutma halkası: uzun basma süresince dolar, dolunca gelir kısayolu tetiklenir.
    val longPressMs = LocalViewConfiguration.current.longPressTimeoutMillis.toInt()
    val holdProgress by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = if (isPressed) tween(durationMillis = longPressMs, easing = LinearEasing) else snap(),
        label = "ai_hold_progress"
    )
    val holdDone = isPressed && holdProgress >= 0.999f
    // Gelir büyümesi: basılıyken doğrudan bar ilerlemesini (holdProgress) kullanır, böylece
    // bar ile birebir senkron olur; bırakınca bu değer yumuşakça eski boyuta döner.
    val incomeGrow by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = if (isPressed) {
            tween(durationMillis = longPressMs, easing = LinearEasing)
        } else {
            tween(durationMillis = 320, easing = FastOutSlowInEasing)
        },
        label = "ai_income_grow"
    )

    // Durum renkleri: dokununca (gider) yumuşakça kırmızıya, halka dolunca (gelir) yeşile döner.
    val scope = rememberCoroutineScope()
    val redAmount = remember { Animatable(0f) }
    val greenAmount by animateFloatAsState(
        targetValue = if (holdDone) 1f else 0f,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "ai_income_green"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else outerBreath,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "ai_plus_press_scale"
    )

    val midEmerald = GoFlowsColors.green
    // Yapay zeka renkleri: mavi -> yeşil -> sarı -> kırmızı geçişi, dinlenme halinde halkada döner.
    val tintTarget = if (greenAmount >= redAmount.value) GoFlowsColors.green else GoFlowsColors.red
    val tintAmount = maxOf(greenAmount, redAmount.value)
    val palette = AiGradientColors.map { lerp(it, tintTarget, tintAmount) }
    val accent = lerp(AiAccentColor, tintTarget, tintAmount)
    val deepSphere = Color(0xFF0F1B3D)

    Box(
        modifier = Modifier
            .size(90.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                clip = false
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = txt(R.string.hizli_islem_ekle),
                onLongClickLabel = txt(R.string.gelir_ekle),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        // Önce kırmızıya yumuşak geçiş, sonra menü; ardından yapay zeka renklerine dönüş.
                        redAmount.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
                        onTap()
                        delay(450)
                        redAmount.animateTo(0f, tween(durationMillis = 500, easing = FastOutSlowInEasing))
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension * 0.41f
            val innerSphereRadius = size.minDimension * 0.255f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette[0].copy(alpha = 0.28f),
                        palette[2].copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerRadius * 1.26f
                ),
                radius = outerRadius * 1.26f,
                center = center
            )

            drawCircle(
                color = accent.copy(alpha = 0.34f),
                radius = outerRadius + 2.5.dp.toPx(),
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            rotate(degrees = ringSpin, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(palette, center),
                    radius = outerRadius,
                    center = center,
                    style = Stroke(width = 2.6.dp.toPx())
                )
            }

            if (holdProgress > 0f) {
                val r = outerRadius + 5.dp.toPx()
                drawArc(
                    color = lerp(Color.White, GoFlowsColors.green, greenAmount),
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            val waveReach = outerRadius * 0.96f
            val waveStart = innerSphereRadius * 0.72f
            val waveAmpBase = 4.6.dp.toPx()
            val waveBrush = Brush.horizontalGradient(
                palette,
                startX = center.x - outerRadius,
                endX = center.x + outerRadius
            )

            for (side in listOf(-1f, 1f)) {
                val steps = 30
                for (i in 0 until steps) {
                    val t0 = i.toFloat() / steps
                    val t1 = (i + 1).toFloat() / steps
                    val r0 = waveStart + (waveReach - waveStart) * t0
                    val r1 = waveStart + (waveReach - waveStart) * t1

                    val envelope0 = sin(t0 * PI).toFloat().coerceAtLeast(0.15f)
                    val envelope1 = sin(t1 * PI).toFloat().coerceAtLeast(0.15f)

                    val y0 = center.y + sin(t0 * 11f + wavePhase * side) * waveAmpBase * envelope0
                    val y1 = center.y + sin(t1 * 11f + wavePhase * side) * waveAmpBase * envelope1

                    val x0 = center.x + side * r0
                    val x1 = center.x + side * r1

                    drawLine(
                        brush = waveBrush,
                        start = Offset(x0, y0),
                        end = Offset(x1, y1),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        alpha = (0.35f + 0.55f * envelope0).coerceIn(0f, 1f)
                    )
                }
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette[0].copy(alpha = 0.55f),
                        deepSphere.copy(alpha = 0.92f),
                        Color(0xFF0A1128).copy(alpha = 0.96f)
                    ),
                    center = Offset(
                        center.x - innerSphereRadius * 0.25f,
                        center.y - innerSphereRadius * 0.25f
                    ),
                    radius = innerSphereRadius * 1.15f
                ),
                radius = innerSphereRadius,
                center = center
            )

            for (ringIdx in 1..3) {
                val frac = ringIdx / 3.5f
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f * frac),
                    radius = innerSphereRadius * frac,
                    center = center,
                    style = Stroke(width = 0.9.dp.toPx())
                )
            }

            rotate(degrees = -ringSpin, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(palette, center),
                    radius = innerSphereRadius,
                    center = center,
                    alpha = 0.8f,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }

            drawAiGlyphs(
                center = center,
                unit = innerSphereRadius,
                phase = glyphPhase,
                pulse = plusPulse,
                accent = accent,
                animated = !reducedMotion,
                // Basılı tutarken simge kademeli büyür (gelir), dokununca küçülür (gider).
                glyphScale = 1f + 0.15f * (if (isPressed) holdProgress else incomeGrow) - 0.25f * redAmount.value
            )
        }

        // Halka dolunca beliren "Gelir" çipi: bırakınca gelir ekranının açılacağını söyler.
        val chipAlpha by animateFloatAsState(
            targetValue = if (holdDone) 1f else 0f,
            animationSpec = tween(durationMillis = 150),
            label = "ai_income_chip_alpha"
        )
        if (chipAlpha > 0f) {
            Text(
                text = txt(R.string.gelir),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        alpha = chipAlpha
                        val s = 0.8f + 0.2f * chipAlpha
                        scaleX = s
                        scaleY = s
                    }
                    .clip(RoundedCornerShape(50))
                    .background(midEmerald)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun BottomNavItem(label: String, glyph: NavGlyph, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) GoFlowsColors.green else GoFlowsColors.textSecondary
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NavGlyphIcon(glyph = glyph, tint = tint, selected = selected)
        Spacer(Modifier.height(2.dp))
        Text(label, color = tint, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

// =============================================================================
// SEKME 3: RAPORLAR & ANALİZ EKRANI
// =============================================================================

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
    var highlightedCategory by remember { mutableStateOf<TransactionCategory?>(null) }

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

    val categoryBreakdown = remember(monthTransactions, breakdownType) {
        monthTransactions
            .filter { it.type == breakdownType }
            .groupBy { it.category }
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
        val today = Calendar.getInstance()
        selectedYear = today.get(Calendar.YEAR)
        selectedMonth = today.get(Calendar.MONTH)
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
                            color = if (selected) Color.White else GoFlowsColors.textSecondary,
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
                        .groupBy { it.category }
                        .maxByOrNull { (_, list) -> list.sumOf { it.amount } }
                        ?.key
            )
        }
    }
}

@Composable
private fun ReportKpiTile(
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
private fun SixMonthCashflowChartCard(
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
                        color = Color.White,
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
private fun CategoryDonutBreakdownCard(
    breakdownType: TransactionType,
    onBreakdownTypeChange: (TransactionType) -> Unit,
    entries: List<Pair<TransactionCategory, Double>>,
    highlightedCategory: TransactionCategory?,
    onHighlightCategory: (TransactionCategory) -> Unit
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
                    color = Color.White,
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
                            color = activePair?.first?.accentColor ?: Color.White,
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
                                color = Color.White,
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
                                color = Color.White,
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
private fun PaymentMethodBreakdownCard(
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
                    color = Color.White,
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
                                color = Color.White,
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
private fun ReportSmartInsightsCard(
    monthIncome: Double,
    monthExpense: Double,
    prevMonthExpense: Double,
    comparisonLabel: String,
    topExpenseCategory: TransactionCategory?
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
                    tint = GoFlowsColors.green,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = txt(R.string.ozet_icgoruler),
                    color = Color.White,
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
private fun InsightBulletRow(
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
            color = Color(0xFFE2E8F0),
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

// =============================================================================
// SEKME 2: BÜTÇE PLANLAMA EKRANI
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ButceContent(
    transactions: List<TransactionItem>,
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
        val today = Calendar.getInstance()
        selectedYear = today.get(Calendar.YEAR)
        selectedMonth = today.get(Calendar.MONTH)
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
                            color = Color.White,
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
                                    tint = GoFlowsColors.green,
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
                                            color = Color.White,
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
                CategoryBudgetCard(
                    category = category,
                    spent = spent,
                    limit = limit,
                    onClick = { editingCategory = category },
                    onQuickAddClick = { onQuickAddExpenseForCategory(category) }
                )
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
                containerColor = Color(0xFF1A222B),
                contentColor = Color.White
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

        if (showSavingsTargetDialog) {
            val parsedTarget = parseMoneyInput(savingsTargetDraft, allowZero = true)
            val parsedCurrent = parseMoneyInput(savingsCurrentDraft, allowZero = true)
            KeyboardAwareDialog(
                onDismissRequest = { showSavingsTargetDialog = false },
                containerColor = Color(0xFF1A222B),
                title = { Text(txt(R.string.birikim_bilgileri), color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = savingsCurrentDraft,
                            onValueChange = { savingsCurrentDraft = it.take(16) },
                            singleLine = true,
                            label = { Text(txt(R.string.mevcut_birikim, CurrencyPreference.symbol)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoFlowsColors.green,
                                unfocusedBorderColor = GoFlowsColors.divider,
                                focusedLabelColor = GoFlowsColors.green,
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
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoFlowsColors.green,
                                unfocusedBorderColor = GoFlowsColors.divider,
                                focusedLabelColor = GoFlowsColors.green,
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
                    ) { Text(txt(R.string.kaydet), color = GoFlowsColors.green, fontWeight = FontWeight.Bold) }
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
private fun BudgetCockpitCard(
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
                        color = Color(0xFFCBD5E1),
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
                            color = Color.White,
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
private fun BudgetLegendDot(label: String, color: Color) {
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
private fun CategoryBudgetCard(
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
                            color = Color.White,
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
                        tint = Color.White,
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
private data class LimitScale(val step: Float, val max: Float, val presets: List<Double>)

private fun limitScaleFor(currency: AppCurrency): LimitScale = when (currency) {
    AppCurrency.TRY -> LimitScale(250f, 300_000f, listOf(1_500.0, 3_000.0, 5_000.0, 10_000.0))
    AppCurrency.JPY -> LimitScale(1_000f, 1_500_000f, listOf(10_000.0, 30_000.0, 50_000.0, 100_000.0))
    else -> LimitScale(10f, 20_000f, listOf(100.0, 250.0, 500.0, 1_000.0))
}

@Composable
private fun CategoryLimitEditorSheet(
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
                    color = Color.White,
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
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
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
                        color = Color.White,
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
                colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.green)
            ) {
                Text(txt(R.string.limiti_kaydet), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun RecurringObligationsCard(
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
                    Text(txt(R.string.sabit_planli_odemeler), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                            Text(item.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun SavingsGoalBudgetCard(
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
                        color = Color.White,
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
                        containerColor = GoFlowsColors.green.copy(alpha = 0.2f),
                        contentColor = GoFlowsColors.green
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
    var showCategoryDialog by remember { mutableStateOf(false) }

    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val inSelectionMode = selectedIds.isNotEmpty()

    BackHandler(enabled = inSelectionMode) {
        selectedIds = emptySet()
    }

    LaunchedEffect(searchQuery, activeFilter, selectedCategory) {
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

    val filteredTransactions = remember(monthTransactions, searchQuery, activeFilter, selectedCategory) {
        val q = searchQuery.searchKey()
        monthTransactions.filter { item ->
            val matchesQuery = q.isEmpty() ||
                    item.title.searchKey().contains(q) ||
                    item.category.label.searchKey().contains(q) ||
                    item.note.searchKey().contains(q) ||
                    formatAmountForInput(item.amount).searchKey().contains(q) ||
                    item.amount.roundToInt().toString().contains(q)

            val matchesFilter = when (activeFilter) {
                QuickFilter.ALL -> true
                QuickFilter.INCOME -> item.type == TransactionType.INCOME
                QuickFilter.EXPENSE -> item.type == TransactionType.EXPENSE
                QuickFilter.AI_SCANNED -> item.isAiScanned
                QuickFilter.RECURRING -> item.isRecurring
            }

            val matchesCategory = selectedCategory == null || item.category == selectedCategory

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
        val today = Calendar.getInstance()
        selectedYear = today.get(Calendar.YEAR)
        selectedMonth = today.get(Calendar.MONTH)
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
                        hasActiveCategory = selectedCategory != null,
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
                                else -> GoFlowsColors.green.copy(alpha = 0.55f)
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
                                    color = if (selected) Color.White else GoFlowsColors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }

                        if (selectedCategory != null) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedCategory = null },
                                shape = RoundedCornerShape(12.dp),
                                color = selectedCategory!!.accentColor.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, selectedCategory!!.accentColor.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = selectedCategory!!.label,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = txt(R.string.kategoriyi_kaldir),
                                        tint = Color.White,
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
                        hasFilter = searchQuery.isNotBlank() || activeFilter != QuickFilter.ALL || selectedCategory != null,
                        onClearFilters = {
                            searchQuery = ""
                            activeFilter = QuickFilter.ALL
                            selectedCategory = null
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
                                    color = Color.White,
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
                selectedCategory = selectedCategory,
                onSelect = { cat ->
                    selectedCategory = cat
                    showCategoryDialog = false
                },
                onDismiss = { showCategoryDialog = false }
            )
        }
    }
}

@Composable
private fun MonthNavigatorBar(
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
                Icon(Icons.Default.ChevronLeft, contentDescription = txt(R.string.onceki_ay), tint = Color.White)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = GoFlowsColors.green,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = title,
                        color = Color.White,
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
                        Text(txt(R.string.bugun), color = GoFlowsColors.green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.Default.ChevronRight, contentDescription = txt(R.string.sonraki_ay), tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun MultiSelectActionBar(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = GoFlowsColors.cardActive,
        border = BorderStroke(1.dp, GoFlowsColors.green.copy(alpha = 0.45f))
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
                    Icon(Icons.Default.Close, contentDescription = txt(R.string.secimi_iptal_et), tint = Color.White)
                }
                Text(
                    text = txtPlural(R.plurals.islem_secildi, selectedCount),
                    color = Color.White,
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
private fun MonthlyFlowSummaryCard(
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
private fun TransactionSearchBar(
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
                focusedBorderColor = GoFlowsColors.green,
                unfocusedBorderColor = GoFlowsColors.divider,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = GoFlowsColors.green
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
                    if (hasActiveCategory) GoFlowsColors.green else GoFlowsColors.divider
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = txt(R.string.kategori_filtresi),
                        tint = if (hasActiveCategory) GoFlowsColors.green else Color.White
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
                        .background(GoFlowsColors.green)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableTransactionRow(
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
                    SwipeToDismissBoxValue.StartToEnd -> GoFlowsColors.green.copy(alpha = 0.25f)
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
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = GoFlowsColors.green)
                        Spacer(Modifier.width(8.dp))
                        Text(txt(R.string.tekrarla), color = GoFlowsColors.green, fontWeight = FontWeight.Bold, fontSize = 13.sp)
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
                color = if (isSelected) GoFlowsColors.green else GoFlowsColors.divider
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
                            if (isSelected) GoFlowsColors.green
                            else rowAccent.copy(alpha = 0.14f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.Check else rowIcon,
                        contentDescription = rowLabel,
                        tint = if (isSelected) Color.White else rowAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                val accountsById = LocalAccounts.current
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (item.type == TransactionType.TRANSFER) transferRouteLabel(item, accountsById) else item.title,
                        color = Color.White,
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
                                tint = GoFlowsColors.green,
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
private fun EmptyTransactionsCard(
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
                    tint = GoFlowsColors.green,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (hasFilter) txt(R.string.filtreye_uygun_islem_bulunamadi) else txt(R.string.bu_donemde_henuz_islem),
                color = Color.White,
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
                    border = BorderStroke(1.dp, GoFlowsColors.green),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(txt(R.string.filtreleri_temizle), color = GoFlowsColors.green, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CategoryPickerDialog(
    selectedCategory: TransactionCategory?,
    onSelect: (TransactionCategory?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A222B),
        titleContentColor = Color.White,
        title = { Text(txt(R.string.kategoriye_gore_filtrele), fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(null) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedCategory == null) GoFlowsColors.cardActive else GoFlowsColors.card
                ) {
                    Text(
                        txt(R.string.tum_kategoriler),
                        color = Color.White,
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
                            Text(cat.label, color = Color.White, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(txt(R.string.kapat), color = GoFlowsColors.green, fontWeight = FontWeight.Bold)
            }
        }
    )
}

// -----------------------------------------------------------------------------
// İŞLEM EKLEME / DÜZENLEME BOTTOM SHEET
// -----------------------------------------------------------------------------

/**
 * Tarama akışında çekilen fiş fotoğrafı. Bellek dostu çözünürlükle arka planda
 * çözümlenir ve gider sayfasının üst bölümünde gösterilir.
 */
@Composable
private fun ScannedReceiptPhoto(path: String) {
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
                    color = GoFlowsColors.green,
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
private data class TransactionEditorSnapshot(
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
    val accountId: String
)

/**
 * Düzenleyicideki seçim çipleri. "Sabit / Tekrarlayan" ve "AI Fişli" aynı
 * bileşenden üretilir; böylece yükseklikleri ve görünümleri birebir aynıdır.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditorToggleChip(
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
            .height(56.dp)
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
                    color = if (selected && enabled) Color.White else GoFlowsColors.textSecondary.copy(alpha = if (enabled) 1f else 0.45f),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransactionEditorSheet(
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
    showTypeSelector: Boolean = true,
    pendingExitRequest: Boolean = false,
    onCancelPendingExit: () -> Unit = {},
    onAmountImeDone: () -> Unit,
    onSave: (TransactionItem) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    onCustomCategoryDeleted: (String) -> Unit = {}
) {
    var showUnsavedDialog by remember { mutableStateOf(false) }

    var type by remember { mutableStateOf(existingItem?.type ?: initialType) }
    var isAiScanned by remember {
        mutableStateOf(existingItem?.isAiScanned ?: (scannedPhotoPath != null || !scannedTotalText.isNullOrBlank()))
    }
    var amountText by remember {
        mutableStateOf(
            existingItem?.amount?.takeIf { it > 0.0 }?.let { formatAmount(it, stripZeros = false, groupDigits = false) }
                ?: scannedTotalText?.let { raw -> parseMoneyInput(raw)?.let { formatAmount(it, stripZeros = false, groupDigits = false) } ?: raw }
                ?: ""
        )
    }
    var title by remember { mutableStateOf(existingItem?.title ?: initialTitle.orEmpty()) }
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
            amountText = formatAmount(parsedScannedTotal, stripZeros = false, groupDigits = false)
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
    var paymentMethod by remember { mutableStateOf<PaymentMethod?>(existingItem?.paymentMethod) }
    var isRecurring by remember { mutableStateOf(existingItem?.isRecurring ?: false) }
    var recurringFrequency by remember { mutableStateOf(existingItem?.recurringFrequency ?: RecurringFrequency.MONTHLY) }
    var recurringDayOfWeek by remember { mutableIntStateOf(existingItem?.recurringDayOfWeek ?: 1) }
    var recurringDayOfMonth by remember {
        mutableIntStateOf(existingItem?.recurringDayOfMonth ?: Calendar.getInstance().get(Calendar.DAY_OF_MONTH))
    }
    var showRecurringSettings by remember { mutableStateOf(false) }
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
        accountId = accountId
    )
    val initialSnapshot = remember { currentSnapshot() }
    // Fişten gelen tutar ve fotoğraf ilk snapshot'a dahil olsa da kullanıcı
    // henüz kaydetmediği için bu taslak her çıkış türünde onay istemelidir.
    val isDirty = currentSnapshot() != initialSnapshot || scannedPhotoPath != null

    val keyboardController = LocalSoftwareKeyboardController.current

    fun formatCurrentAmount() {
        val parsed = parseMoneyInput(amountText)
        if (parsed != null && parsed > 0.0) {
            amountText = formatAmount(parsed, stripZeros = false, groupDigits = false)
        }
    }

    val parsedAmount = parseMoneyInput(amountText) ?: 0.0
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
            .background(Color(0xFF131921))
            .statusBarsPadding()
            .navigationBarsPadding()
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
                    tint = Color.White
                )
            }

            Text(
                text = if (existingItem == null) txt(R.string.yeni_islem_ekle) else txt(R.string.islemi_duzenle),
                color = Color.White,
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
        if (scannedPhotoPath != null) {
            ScannedReceiptPhoto(path = scannedPhotoPath)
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
                placeholder = { Text("0,00", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = GoFlowsColors.textSecondary.copy(alpha = 0.5f)) },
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
                            Text(selectedCurrency.symbol, color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                            AppCurrency.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${option.symbol}  ${option.displayName(Strings.locale)} (${option.code})",
                                            color = if (option == selectedCurrency) GoFlowsColors.green else Color.White,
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
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )
            Row(
                modifier = Modifier.wrapContentWidth(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorToggleChip(
                    label = txt(R.string.ai_fisli),
                    icon = Icons.Default.AutoAwesome,
                    selected = isAiScanned,
                    accentColor = GoFlowsColors.green,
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
                focusedBorderColor = GoFlowsColors.green,
                unfocusedBorderColor = GoFlowsColors.divider,
                focusedLabelColor = GoFlowsColors.green,
                unfocusedLabelColor = GoFlowsColors.textSecondary,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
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
                        }.getOrDefault(GoFlowsColors.green)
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
                                    category = categoryModel ?: category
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
                                    color = Color.White,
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
                                        .background(GoFlowsColors.green),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = txt(R.string.kategori_ekle),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(txt(R.string.ekle), color = Color.White, fontSize = 11.sp, maxLines = 1)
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
            }.getOrDefault(GoFlowsColors.green)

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
                                    color = Color.White,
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
                                            text = if (subCategory.nameKey == "Diğer") txt(R.string.diger) else CategoryNameResolver.resolve(LocalContext.current, subCategory.nameKey),
                                            color = Color.White,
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
                title = { Text(txt(R.string.duzenle), color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = manageName,
                            onValueChange = { manageName = it },
                            label = { Text(txt(R.string.kategori_adi)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoFlowsColors.green,
                                unfocusedBorderColor = GoFlowsColors.divider,
                                focusedLabelColor = GoFlowsColors.green,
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
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.green)
                    ) { Text(txt(R.string.kaydet), color = Color.White, fontWeight = FontWeight.Bold) }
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
                title = { Text(txt(R.string.duzenle), color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = manageName,
                            onValueChange = { manageName = it },
                            label = { Text(txt(R.string.alt_kategori_adi)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoFlowsColors.green,
                                unfocusedBorderColor = GoFlowsColors.divider,
                                focusedLabelColor = GoFlowsColors.green,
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
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.green)
                    ) { Text(txt(R.string.kaydet), color = Color.White, fontWeight = FontWeight.Bold) }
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
                title = { Text(txt(R.string.n_1_4_kategori_adini), color = Color.White, fontWeight = FontWeight.Bold) },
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
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoFlowsColors.green,
                                unfocusedBorderColor = GoFlowsColors.divider,
                                focusedLabelColor = GoFlowsColors.green,
                                unfocusedLabelColor = GoFlowsColors.textSecondary
                            )
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = newCategoryName.isNotBlank(),
                        onClick = { categoryCreationStep = 2 },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.green)
                    ) {
                        Text(txt(R.string.ileri_simge_sec), color = Color.White, fontWeight = FontWeight.Bold)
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
                        Text(txt(R.string.n_2_4_kategori_simgesini), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        OutlinedTextField(
                            value = iconSearchQuery,
                            onValueChange = { iconSearchQuery = it },
                            placeholder = { Text(txt(R.string.simge_ara), color = GoFlowsColors.textSecondary) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoFlowsColors.green,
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
                                    color = if (isSelected) GoFlowsColors.green.copy(alpha = 0.25f) else GoFlowsColors.surface,
                                    border = BorderStroke(1.dp, if (isSelected) GoFlowsColors.green else GoFlowsColors.divider)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            iconOption.icon,
                                            contentDescription = iconOption.name,
                                            tint = if (isSelected) GoFlowsColors.green else Color.White,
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
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.green)
                    ) {
                        Text(txt(R.string.ileri_alt_kategoriye_gec), color = Color.White, fontWeight = FontWeight.Bold)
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
                title = { Text(txt(R.string.n_3_4_alt_kategori), color = Color.White, fontWeight = FontWeight.Bold) },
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
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoFlowsColors.green,
                                unfocusedBorderColor = GoFlowsColors.divider,
                                focusedLabelColor = GoFlowsColors.green,
                                unfocusedLabelColor = GoFlowsColors.textSecondary
                            )
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = newSubCategoryName.isNotBlank(),
                        onClick = { categoryCreationStep = 4 },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.green)
                    ) {
                        Text(txt(R.string.ileri_alt_kategori_simgesi), color = Color.White, fontWeight = FontWeight.Bold)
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
                        Text(txt(R.string.n_4_4_alt_kategori), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        OutlinedTextField(
                            value = iconSearchQuery,
                            onValueChange = { iconSearchQuery = it },
                            placeholder = { Text(txt(R.string.simge_ara), color = GoFlowsColors.textSecondary) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoFlowsColors.green,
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
                                    color = if (isSelected) GoFlowsColors.green.copy(alpha = 0.25f) else GoFlowsColors.surface,
                                    border = BorderStroke(1.dp, if (isSelected) GoFlowsColors.green else GoFlowsColors.divider)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            iconOption.icon,
                                            contentDescription = iconOption.name,
                                            tint = if (isSelected) GoFlowsColors.green else Color.White,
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
                                selectedSubCategoryId = subId
                                categoryCreationStep = 0
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.green)
                    ) {
                        Text(txt(R.string.tamamla_kaydet), color = Color.White, fontWeight = FontWeight.Bold)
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
                        border = BorderStroke(1.dp, if (selected) GoFlowsColors.green else GoFlowsColors.divider)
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
                                tint = if (selected) GoFlowsColors.green else GoFlowsColors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                method.label,
                                color = if (selected) Color.White else GoFlowsColors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (showRecurringSettings) {
            val weekDays = (1..7).map { weekdayName(it) }
            KeyboardAwareDialog(
                onDismissRequest = { showRecurringSettings = false },
                title = {
                    Text(
                        txt(R.string.tekrarlama_ayarlari),
                        color = Color.White,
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
                            onValueChange = { input ->
                                val normalized = input.replace(".", ",")
                                val decimalIndex = normalized.indexOf(',')
                                draftRecurringAmount = if (decimalIndex >= 0) {
                                    normalized.substring(0, decimalIndex + 1) +
                                            normalized.substring(decimalIndex + 1).filter(Char::isDigit).take(2)
                                } else {
                                    normalized.filter(Char::isDigit)
                                }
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
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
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
                                        selectedLabelColor = Color.White,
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
                                        .background(Color(0xFF23CEF6).copy(alpha = 0.10f))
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
                                                Color(0xFF23CEF6)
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
                                    contentColor = Color.White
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
                                        text = { Text(item.label, color = Color.White) },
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
                                            if (selected) GoFlowsColors.green else GoFlowsColors.divider
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                method.icon,
                                                contentDescription = null,
                                                tint = if (selected) GoFlowsColors.green else GoFlowsColors.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                method.label,
                                                color = if (selected) Color.White else GoFlowsColors.textSecondary,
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
                            amountText = formatAmountForInput(parseMoneyInput(draftRecurringAmount) ?: 0.0)
                            recurringFrequency = draftRecurringFrequency
                            recurringDayOfWeek = draftRecurringDayOfWeek
                            recurringDayOfMonth = draftRecurringDayOfMonth
                            category = draftRecurringCategory
                            selectedCategoryId = draftRecurringCategory.id
                            selectedSubCategoryId = null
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
                containerColor = Color(0xFF1A222B),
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
                    val resolvedTitle = title.trim().ifEmpty { category.label }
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
                        receiptUri = scannedPhotoPath ?: existingItem?.receiptUri,
                        paymentMethod = paymentMethod ?: PaymentMethod.CREDIT_CARD,
                        timestampMillis = existingItem?.timestampMillis ?: System.currentTimeMillis(),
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
                Text(txt(R.string.kaydet), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = txt(R.string.islemi_kaydetmeden_cikiyorsunuz),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsavedDialog = false
                        formatCurrentAmount()
                        val resolvedTitle = title.trim().ifEmpty { category.label }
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
                            receiptUri = scannedPhotoPath ?: existingItem?.receiptUri,
                            paymentMethod = paymentMethod ?: PaymentMethod.CREDIT_CARD,
                            timestampMillis = existingItem?.timestampMillis ?: System.currentTimeMillis(),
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
                    },
                    enabled = isValid,
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.green),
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
                    Text(txt(R.string.kaydi_sil), fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            containerColor = Color(0xFF1A222B),
            shape = RoundedCornerShape(16.dp)
        )
    }
}

// =============================================================================
// SEKME 0: GENEL BAKIŞ VE 120HZ SÜRÜKLE-BIRAK KART DÜZENİ
// =============================================================================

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
    accountsTotal: Double = 0.0,
    accountsTotalApproximate: Boolean = false,
    accountCount: Int = 0,
    onAccountsCardClick: () -> Unit = {},
    portfolio: PortfolioSummary? = null,
    onInvestmentsCardClick: () -> Unit = {}
) {
    val visibleCards = cards.filter { it.isVisible }
    val visibleIds = visibleCards.map { it.type.id }
    val latestCards by rememberUpdatedState(visibleCards)

    val currentYm = yearMonthOf(System.currentTimeMillis())
    val currentMonthTransactions = remember(transactions.toList()) {
        transactions.filter { yearMonthOf(it.timestampMillis) == currentYm }
    }
    // Kartlar ve harcama önerisi Bütçe ekranıyla aynı hesaptan beslenir.
    val snapshot = remember(transactions.toList(), savingsContributions.toList()) {
        computeMonthBudgetSnapshot(transactions, savingsContributions, currentYm.first, currentYm.second)
    }
    // Ayarlar → Üst Ödeme Halkaları: kaç gün içindeki ödemelerin "yaklaşan" sayılacağı.
    val upcoming = remember(transactions.toList(), upcomingHorizonDays) {
        UpcomingPayments.compute(transactions.toRecurringRecords(), upcomingHorizonDays)
    }
    val figures = remember(currentMonthTransactions, snapshot, upcoming, categoryLimits, savingsCurrent, savingsTarget, accountsTotal, accountsTotalApproximate, accountCount, portfolio) {
        val monthExpenses = currentMonthTransactions.filter { it.type == TransactionType.EXPENSE }
        val trackedSpent = monthExpenses.filter { it.category in categoryLimits }.sumOf { it.amount }
        DashboardFigures(
            monthlyIncome = snapshot.income,
            monthlyExpense = snapshot.fixedExpense + snapshot.variableExpense,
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
            portfolio = portfolio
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
                            color = Color.White,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            item(key = "spending_suggestion", span = { GridItemSpan(maxLineSpan) }) {
                SpendingSuggestionPagerCard(snapshot)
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
                            if (card.type == DashboardCardType.BUDGET) {
                                onBudgetCardClick()
                            } else if (card.type == DashboardCardType.ACCOUNTS && selectedId == null) {
                                onAccountsCardClick()
                            } else if (card.type == DashboardCardType.INVESTMENTS && selectedId == null) {
                                onInvestmentsCardClick()
                            } else {
                                if (selectedId != id) {
                                    selectedId = null
                                    resetDrag()
                                }
                            }
                        }
                    )
                }
            }

            item(key = "bottom_transactions", span = { GridItemSpan(maxLineSpan) }) {
                RecentTransactionsCard(
                    recentItems = transactions.sortedByDescending { it.timestampMillis }.take(3),
                    onSeeAllClick = onSeeAllTransactionsClick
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
        targetValue = if (card.isExpanded) 142.dp else 120.dp,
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
            border = if (isDropTarget) BorderStroke(2.dp, GoFlowsColors.green) else null,
            colors = CardDefaults.cardColors(
                containerColor = when {
                    isDragging -> Color(0xFF2A3B49)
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
                    .background(Color.Black)
                    .border(1.dp, Color(0xFF334155), CircleShape)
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
private fun EditSizePopup(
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
            .background(GoFlowsColors.green)
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .pointerInput(Unit) { detectTapGestures { } }
            .clickable(onClick = onToggleSize)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isExpanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
            contentDescription = if (isExpanded) txt(R.string.kucult) else txt(R.string.buyut),
            tint = Color.White,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (isExpanded) txt(R.string.kucult) else txt(R.string.buyut),
            color = Color.White,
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
    val portfolio: PortfolioSummary? = null
) {
    val savingsPercent: Int?
        get() = if (savingsTarget > 0.0) ((savingsCurrent / savingsTarget) * 100).roundToInt() else null
}

@Composable
private fun DashboardCardBody(card: DashboardCardItem, figures: DashboardFigures) {
    val savingsPercent = figures.savingsPercent
    when (card.type) {
        DashboardCardType.BUDGET -> BudgetCardContent(card.isExpanded, figures.monthlyIncome, figures.monthlyExpense)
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
                Color(0xFFF5C542)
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
    }
}

@Composable
private fun BudgetCardContent(
    isExpanded: Boolean,
    monthlyIncome: Double,
    monthlyExpense: Double
) {
    Column(
        Modifier.fillMaxSize().padding(if (isExpanded) 16.dp else 14.dp),
        // Geniş kartta başlık ile tutarlar birlikte ortalanır; aralarında boşluk açılmaz.
        verticalArrangement = if (isExpanded) {
            Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
        } else {
            Arrangement.SpaceBetween
        }
    ) {
        Text(
            txt(R.string.butce),
            color = Color.White,
            fontSize = if (isExpanded) 17.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(if (isExpanded) Alignment.CenterHorizontally else Alignment.Start)
        )
        if (isExpanded) {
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
            TransactionMiniRow(txt(R.string.gelir), formatCurrency(monthlyIncome), GoFlowsColors.green)
            TransactionMiniRow(txt(R.string.gider), formatCurrency(monthlyExpense), GoFlowsColors.red)
        }
    }
}

@Composable
private fun CompactCardContent(title: String, value: String, subtitle: String, valueColor: Color) {
    Column(
        Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = valueColor, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1)
        // Uzun dillerde (Almanca, Japonca) alt yazı iki satıra sığsın diye satır aralığı sıkı tutulur.
        Text(subtitle, color = GoFlowsColors.textSecondary, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// -----------------------------------------------------------------------------
// HARCAMA ÖNERİSİ
// -----------------------------------------------------------------------------

@Composable
private fun SpendingSuggestionPagerCard(snapshot: MonthBudgetSnapshot) {
    val pages = when {
        snapshot.income <= 0.0 -> listOf(
            Triple(txt(R.string.gunluk_harcama_onerisi), "—", txt(R.string.oneri_icin_bu_aya)),
            Triple(txt(R.string.haftalik_harcama_onerisi), "—", txt(R.string.oneri_icin_bu_aya)),
            Triple(txt(R.string.aylik_harcama_onerisi), "—", txt(R.string.oneri_icin_bu_aya))
        )
        snapshot.safeToSpend <= 0.0 -> listOf(
            Triple(txt(R.string.gunluk_harcama_onerisi), txt(R.string.gun_3, formatCurrency(0.0, showDecimals = false)), txt(R.string.bu_ayki_harcanabilir_butcen)),
            Triple(txt(R.string.haftalik_harcama_onerisi), txt(R.string.hafta, formatCurrency(0.0, showDecimals = false)), txt(R.string.bu_ayki_harcanabilir_butcen)),
            Triple(txt(R.string.aylik_harcama_onerisi), txt(R.string.ay, formatCurrency(0.0, showDecimals = false)), txt(R.string.giderler_ve_planli_odemeler))
        )
        else -> {
            val weekly = snapshot.dailySafeLimit * minOf(7, snapshot.remainingDays)
            listOf(
                Triple(
                    txt(R.string.gunluk_harcama_onerisi),
                    txt(R.string.gun_3, formatCurrency(snapshot.dailySafeLimit, showDecimals = false)),
                    txtPlural(R.plurals.ay_sonuna_kadar_kalan, snapshot.remainingDays)
                ),
                Triple(
                    txt(R.string.haftalik_harcama_onerisi),
                    txt(R.string.hafta, formatCurrency(weekly, showDecimals = false)),
                    txtPlural(R.plurals.onumuzdeki_gun_icin_harcanabilir, minOf(7, snapshot.remainingDays))
                ),
                Triple(
                    txt(R.string.aylik_harcama_onerisi),
                    txt(R.string.ay, formatCurrency(snapshot.safeToSpend, showDecimals = false)),
                    txt(R.string.giderler_planli_odemeler_ve)
                )
            )
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = GoFlowsColors.card)
    ) {
        Column(Modifier.padding(14.dp)) {
            HorizontalPager(state = pagerState) { page ->
                val (title, amount, description) = pages[page]
                Column(Modifier.fillMaxWidth()) {
                    Text(title, color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(5.dp))
                    Text(amount, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Text(description, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                repeat(pages.size) { index ->
                    val active = pagerState.currentPage == index
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (active) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (active) GoFlowsColors.green else Color(0xFF475569))
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// SON İŞLEMLER
// -----------------------------------------------------------------------------

@Composable
fun RecentTransactionsCard(
    recentItems: List<TransactionItem>,
    onSeeAllClick: () -> Unit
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
                Text(txt(R.string.son_islemler), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    text = txt(R.string.tumu_2),
                    color = GoFlowsColors.green,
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
                        title = if (item.type == TransactionType.TRANSFER) transferRouteLabel(item, accountsById) else item.title,
                        amount = signedAmountText(item),
                        color = amountColorOf(item.type)
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionMiniRow(title: String, amount: String, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            color = Color(0xFFCBD5E1),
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

@Composable
fun CardManagerSheetContent(cards: List<DashboardCardItem>, onToggleVisibility: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(txt(R.string.ana_ekran_kartlarini_yonet), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(5.dp))
        Text(
            txt(R.string.gorunmesini_istedigin_kartlari),
            fontSize = 13.sp,
            color = GoFlowsColors.textSecondary
        )
        Spacer(Modifier.height(16.dp))

        cards.sortedBy { it.type.ordinal }.forEach { item ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(item.type.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.height(3.dp))
                    Text(item.type.description, color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                }
                Switch(
                    checked = item.isVisible,
                    onCheckedChange = { onToggleVisibility(item.type.id) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GoFlowsColors.green,
                        uncheckedThumbColor = Color(0xFFCBD5E1),
                        uncheckedTrackColor = Color(0xFF374151)
                    )
                )
            }
            HorizontalDivider(color = Color(0xFF293440), thickness = 0.6.dp)
        }
        Spacer(Modifier.height(24.dp))
    }
}

// -----------------------------------------------------------------------------
// AI HIZLI İŞLEM SEÇİM HUB OVERLAY
// -----------------------------------------------------------------------------

@Composable
private fun AiInputHubOverlay(
    isLeftHanded: Boolean,
    isProcessingGallery: Boolean,
    onDismiss: () -> Unit,
    onReceiptScan: () -> Unit,
    onGallerySelect: () -> Unit,
    onVoiceInput: () -> Unit,
    onManualEntry: () -> Unit,
    onIncomeEntry: () -> Unit
) {
    BackHandler(enabled = !isProcessingGallery) {
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(950f)
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(enabled = !isProcessingGallery) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = Color(0xFF1E293B),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.3f))
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = txt(R.string.hizli_islem_ekle),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(Modifier.height(20.dp))

                if (isProcessingGallery) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = GoFlowsColors.green)
                        Text(
                            text = txt(R.string.fis_analiz_ediliyor),
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Akıllı giriş yolları: fiş, galeri, ses
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AiHubOptionCard(
                                title = txt(R.string.fis_tara),
                                icon = Icons.Default.DocumentScanner,
                                modifier = Modifier.weight(1f),
                                onClick = onReceiptScan
                            )
                            AiHubOptionCard(
                                title = txt(R.string.galeriden_sec),
                                icon = Icons.Default.PhotoLibrary,
                                modifier = Modifier.weight(1f),
                                onClick = onGallerySelect
                            )
                            AiHubOptionCard(
                                title = txt(R.string.sesle_yaz),
                                icon = Icons.Default.Mic,
                                modifier = Modifier.weight(1f),
                                onClick = onVoiceInput
                            )
                        }
                        // Elle giriş: gider ve gelir yan yana, ikisi de görünür
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AiHubOptionCard(
                                title = txt(R.string.gider_ekle),
                                icon = Icons.AutoMirrored.Filled.TrendingDown,
                                tint = GoFlowsColors.red,
                                modifier = Modifier.weight(1f),
                                onClick = onManualEntry
                            )
                            AiHubOptionCard(
                                title = txt(R.string.gelir_ekle),
                                icon = Icons.AutoMirrored.Filled.TrendingUp,
                                tint = GoFlowsColors.green,
                                modifier = Modifier.weight(1f),
                                onClick = onIncomeEntry
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun AiHubOptionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = GoFlowsColors.green,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(90.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF283548),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}


@Composable
private fun BudgetMonthlyChartDialog(
    transactions: List<TransactionItem>,
    onDismiss: () -> Unit
) {
    val monthlyPoints = remember(transactions.toList()) {
        (5 downTo 0).map { monthsAgo ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = System.currentTimeMillis()
                add(Calendar.MONTH, -monthsAgo)
            }
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH)
            
            val label = formatShortMonth(month)

            val monthTxs = transactions.filter { tx ->
                val txCal = Calendar.getInstance().apply { timeInMillis = tx.timestampMillis }
                txCal.get(Calendar.YEAR) == year && txCal.get(Calendar.MONTH) == month
            }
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
                            color = Color.White,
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
                        Icon(Icons.Default.Close, contentDescription = txt(R.string.kapat), tint = Color.White, modifier = Modifier.size(16.dp))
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
                    Text(txt(R.string.gelir), color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.width(20.dp))
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(GoFlowsColors.red))
                    Spacer(Modifier.width(6.dp))
                    Text(txt(R.string.gider), color = Color.White, fontSize = 12.sp)
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = GoFlowsColors.green),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(txt(R.string.tamam), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

