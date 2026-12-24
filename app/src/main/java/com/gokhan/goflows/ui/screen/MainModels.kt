package com.gokhan.goflows.ui.screen

import com.gokhan.goflows.ui.theme.ThemeState
import com.gokhan.goflows.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.compositionLocalOf
import com.gokhan.goflows.data.accounts.AccountBalances
import com.gokhan.goflows.data.accounts.AccountMovement
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.reminders.RecurringRecord
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType
import java.util.UUID
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.i18n.AppLanguage
import com.gokhan.goflows.i18n.Strings
import android.content.res.Configuration
import java.util.Locale
import androidx.annotation.StringRes

// -----------------------------------------------------------------------------
// TEMA RENKLERİ
// -----------------------------------------------------------------------------

/**
 * Ekranların kullandığı renkler. Değerler seçili temadan (ThemeState) okunur; Compose durumu
 * oldukları için tema ya da mod değişince bütün ekranlar kendiliğinden yeniden çizilir.
 *
 * - accent / onAccent: marka (vurgu) rengi; butonlar, anahtarlar, seçili öğeler, odak kenarları
 * - green / red: gelir ve gider (anlamı olan renkler, temayla değişmez)
 * - orange / blue: uyarı ve bilgi
 * - textPrimary: ana yazı rengi (koyu modda beyaz, açık modda koyu)
 * Vurgu ya da gelir/gider renkli zemin üstündeki yazı için onAccent ya da Color.White kullanılır.
 */
internal object GoFlowsColors {
    private val p get() = ThemeState.palette
    val isLight: Boolean get() = p.isLight
    val background: Color get() = p.background
    val surface: Color get() = p.surface
    val card: Color get() = p.card
    val cardActive: Color get() = p.cardActive
    val divider: Color get() = p.divider
    val textPrimary: Color get() = p.textPrimary
    val textSecondary: Color get() = p.textSecondary
    val accent: Color get() = p.accent
    val onAccent: Color get() = p.onAccent
    val green: Color get() = p.income
    val red: Color get() = p.expense
    val orange: Color get() = p.warning
    val blue: Color get() = p.info
}

/** Sabit bir vurgunun koyu ve açık temadaki karşılığı; açık zeminde okunurluğu korur. */
internal fun themed(dark: Color, light: Color): Color = if (GoFlowsColors.isLight) light else dark

/** Altın / yatırım vurgusu. */
internal val GoldAccent: Color get() = themed(dark = Color(0xFFF5C542), light = Color(0xFFB7791F))

// -----------------------------------------------------------------------------
// VERİ MODELLERİ - KARTLAR VE İŞLEMLER
// -----------------------------------------------------------------------------

/** İlk açılışta tüm kartlar açık (görünür) gelir; kayıtlı düzen bunu ezmez. */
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
    FAMILY("family", R.string.fam_title, R.string.fam_card_desc, false, true),
    CARDS("cards", R.string.kartlarim, R.string.bu_ay_kredi_kartiyla, false, true),
    LIMITS("limits", R.string.kategori_limitleri, R.string.market_yakit_ve_fatura, true, true),
    GOALS("goals", R.string.finansal_hedefler, R.string.kisa_ve_uzun_vadeli, false, true),
    // Kimlik "market_prices" kalır (kayıtlı kart düzeni bozulmasın); kart artık "Ürünler".
    MARKET_PRICES("market_prices", R.string.products_title, R.string.products_start, true, true);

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
    @StringRes internal val labelRes: Int,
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

internal val subCategoryAccentPalette = listOf(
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

internal fun subCategoryAccentColor(sortOrder: Int): Color =
    subCategoryAccentPalette[Math.floorMod(sortOrder, subCategoryAccentPalette.size)]

internal data class CategoryIconOption(val name: String, val icon: ImageVector)

internal val categoryIconOptions = listOf(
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
/**
 * Özel (kullanıcının kendi adıyla eklediği) kategoriye ait kayıt. Yerleşik kategori kimlikleri
 * enum'un id'sidir; özel kategorilerin kimliği "custom_" ile başlar. Özel kategori harcaması, enum
 * tarafındaki "Genel" kategorisi olarak saklansa da o kategorinin limitine sayılmaz.
 */
internal val TransactionItem.isCustomCategory: Boolean
    get() = categoryId.startsWith("custom_")

internal val LocalCategoryEntities = compositionLocalOf<Map<String, com.gokhan.goflows.data.local.entity.CategoryEntity>> { emptyMap() }

/** Bütün alt kategoriler (kimlik → kayıt): CSV gibi yerler alt kategori adını buradan okur. */
internal val LocalSubCategories = compositionLocalOf<Map<String, com.gokhan.goflows.data.local.entity.SubCategoryEntity>> { emptyMap() }

/**
 * Raporlarda ve dışa aktarmada bir kaydın kategorisi. Hazır kategoriler kendi adı,
 * simgesi ve rengiyle; kullanıcının eklediği özel kategoriler de "Diğer"e karışmadan
 * kendi adıyla görünür. [id] kategori kimliğidir; gruplama buna göre yapılır.
 */
internal data class CategoryDisplay(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val accentColor: Color
)

internal fun TransactionCategory.toDisplay() = CategoryDisplay(id, label, icon, accentColor)

internal fun categoryDisplayOf(
    item: TransactionItem,
    custom: Map<String, com.gokhan.goflows.data.local.entity.CategoryEntity>
): CategoryDisplay {
    val entity = custom[item.categoryId]?.takeIf { it.type == item.type }
    return if (entity != null) {
        CategoryDisplay(
            id = entity.id,
            label = entity.nameKey,
            icon = subCategoryIcon(entity.iconName),
            accentColor = runCatching { Color(android.graphics.Color.parseColor(entity.colorHex)) }
                .getOrDefault(item.category.accentColor)
        )
    } else {
        item.category.toDisplay()
    }
}

/** Kaydın kategori adı (özel kategoriler kendi adıyla). */
internal fun categoryLabelOf(
    item: TransactionItem,
    custom: Map<String, com.gokhan.goflows.data.local.entity.CategoryEntity>
): String = custom[item.categoryId]?.takeIf { it.type == item.type }?.nameKey ?: item.category.label

/**
 * Başlığın gösterilecek hali. Açıklama boşsa ya da eski kayıtlarda yerleşik bir kategori adıyla birebir
 * aynıysa (eski sürümler kategori adını o anki dilde başlığa yazıyordu) güncel dildeki kategori adı gösterilir.
 * Veride değişiklik yapılmaz.
 */
internal fun shownTitle(
    title: String,
    categoryLabel: String,
    builtInNames: Set<String> = BuiltInCategoryNames.all
): String {
    val trimmed = title.trim()
    return if (trimmed.isEmpty() || trimmed in builtInNames) categoryLabel else trimmed
}

internal fun TransactionItem.displayTitle(): String = shownTitle(title, category.label)

/** Düzenleyicinin başlık alanına girecek değer: yerleşik kategori adı kullanıcının yazdığı metin değildir. */
internal fun editableTitle(title: String, builtInNames: Set<String> = BuiltInCategoryNames.all): String {
    val trimmed = title.trim()
    return if (trimmed.isEmpty() || trimmed in builtInNames) "" else trimmed
}

/**
 * Yerleşik kategori adlarının desteklenen her dildeki karşılıkları. Eski kayıtların başlıklarını tanımak için
 * kullanılır; dil değişince yeniden hesaplanmaz çünkü tüm diller birlikte toplanır.
 */
internal object BuiltInCategoryNames {
    val all: Set<String> by lazy {
        val base = Strings.requireContext()
        val result = HashSet<String>()
        AppLanguage.entries.filter { it != AppLanguage.SYSTEM }.forEach { language ->
            val configuration = Configuration(base.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language.tag))
            }
            val localized = base.createConfigurationContext(configuration)
            TransactionCategory.entries.forEach { result += localized.getString(it.labelRes).trim() }
        }
        result
    }
}

internal fun subCategoryIcon(iconName: String): ImageVector =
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
internal const val KEY_CURRENCY_PER_TRANSACTION = "currency_per_transaction_v1"
internal const val KEY_NOTIFIED_BUDGET_ALERTS = "notified_budget_alerts"

/**
 * Kaydın ana para birimindeki görünüm kopyasını üretir. Kur yoksa kayıt olduğu gibi döner
 * (originalAmount boş kalır; ekranlar bunu "çevrilemedi" olarak gösterir).
 */
internal fun TransactionItem.inMainCurrency(main: AppCurrency, rates: ExchangeRates?): TransactionItem {
    if (currencyCode.equals(main.code, ignoreCase = true)) return this
    val converted = rates?.convert(amount, currencyCode, main.code) ?: return this
    return copy(amount = converted, originalAmount = amount)
}

/** Tekrarlayan giderleri yaklaşan ödeme / hatırlatıcı hesabının girdisine çevirir. */
internal fun List<TransactionItem>.toRecurringRecords(): List<RecurringRecord> =
    filter { it.type == TransactionType.EXPENSE && it.isRecurring }.map {
        RecurringRecord(
            key = recurringKey(it),
            title = it.title,
            categoryId = it.category.id,
            amount = it.amount,
            currencyCode = it.currencyCode,
            frequency = it.recurringFrequency.name,
            dayOfWeek = it.recurringDayOfWeek,
            dayOfMonth = it.recurringDayOfMonth,
            timestampMillis = it.timestampMillis
        )
    }

internal fun TransactionItem.toRoomEntity() = TransactionEntity(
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
internal fun amountColorOf(type: TransactionType): Color = when (type) {
    TransactionType.INCOME -> GoFlowsColors.green
    TransactionType.EXPENSE -> GoFlowsColors.red
    TransactionType.TRANSFER -> GoFlowsColors.blue
}

/** Kaydın kendi birimindeki tutarı işaretiyle yazar; transfer işaretsizdir. */
internal fun signedAmountText(item: TransactionItem): String {
    val sign = when (item.type) {
        TransactionType.INCOME -> "+"
        TransactionType.EXPENSE -> "-"
        TransactionType.TRANSFER -> ""
    }
    return sign + formatOriginalCurrency(item)
}

/** "Ana hesap → Euro hesabı" */
internal fun transferRouteLabel(item: TransactionItem, accounts: Map<String, AccountUi>): String {
    val from = accounts[item.accountId]?.displayName ?: "?"
    val to = item.transferToAccountId?.let { accounts[it]?.displayName } ?: "?"
    return "$from → $to"
}

/** Farklı birimdeki hesaba geçen tutar ("→ 1.000,00 €"); aynı birimde boş. */
internal fun transferReceivedLabel(item: TransactionItem, accounts: Map<String, AccountUi>): String {
    val received = item.transferToAmount ?: return ""
    val target = item.transferToAccountId?.let { accounts[it] } ?: return ""
    if (target.currency.code.equals(item.currencyCode, ignoreCase = true)) return ""
    return "→ " + formatCurrency(received, currency = target.currency)
}

/** Transfer düzenleyicisinin açılma isteği; [existing] düzenlenen kayıttır (yeni transferde null). */
internal class TransferEditorRequest(val existing: TransactionItem?)

/**
 * Kategorisi çözülemeyen kayıt (ör. kullanıcının eklediği özel kategori) için türüne uygun
 * "Diğer" kategorisi. Böylece bütçe/rapor toplamlarında özel kategoriler yanlışlıkla
 * Yemek ya da Maaş kategorisine karışmaz.
 */
internal fun fallbackCategory(type: TransactionType): TransactionCategory = when (type) {
    TransactionType.INCOME -> TransactionCategory.OTHER_INCOME
    TransactionType.EXPENSE -> TransactionCategory.GENERAL
    TransactionType.TRANSFER -> TransactionCategory.TRANSFER
}

/**
 * Kaydedilecek kategori kimliği. Fiş taramasında kategori okunamayınca düzenleyici hiçbir kategoriyi
 * seçili göstermez (kimlik boş kalır); kullanıcı seçmeden kaydederse boş kimlik buluta gidiyor,
 * Firestore kuralları (categoryId boş olamaz) yazımı reddediyor ve aynı paketteki diğer kayıtlar da
 * eşitlenemiyordu. Boş kimlikte kaydın yerleşik kategorisi kullanılır.
 */
internal fun storedCategoryId(item: TransactionItem, safeCategory: TransactionCategory): String =
    if (item.type == TransactionType.TRANSFER) TransactionCategory.TRANSFER.id
    else item.categoryId.ifBlank { safeCategory.id }

/** Kaydın hesap bakiyelerine etkisi (bkz. AccountBalances). */
internal fun TransactionItem.toMovement() = AccountMovement(
    accountId = accountId,
    type = type,
    amount = originalAmount ?: amount,
    currencyCode = currencyCode,
    toAccountId = transferToAccountId,
    toAmount = transferToAmount
)

internal fun TransactionEntity.toUiItem(): TransactionItem {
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

internal enum class QuickFilter(@StringRes private val labelRes: Int) {
    ALL(R.string.tumu),
    INCOME(R.string.gelirler),
    EXPENSE(R.string.giderler),
    AI_SCANNED(R.string.ai_fisli),
    RECURRING(R.string.sabit_tekrarlayan);

    val label: String get() = txt(labelRes)
}

internal enum class ReportScope(@StringRes private val labelRes: Int) {
    MONTHLY(R.string.aylik_gorunum),
    SIX_MONTHS(R.string.son_6_ay_trend);

    val label: String get() = txt(labelRes)
}

internal data class MonthlyTrendPoint(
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
