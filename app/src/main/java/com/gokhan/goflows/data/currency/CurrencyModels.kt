package com.gokhan.goflows.data.currency

import java.text.Collator
import java.util.Currency
import java.util.Locale

/** Listeyi [pinned] en başta olacak şekilde döndürür; [pinned] null ya da listede yoksa liste aynen kalır. */
fun <T> List<T>.pinnedFirst(pinned: T?): List<T> =
    if (pinned == null || pinned !in this) this else listOf(pinned) + filter { it != pinned }

/**
 * Uygulamanın desteklediği para birimleri.
 * Saf Kotlin tutulur (Android bağımlılığı yok) ki JVM testleriyle doğrulanabilsin.
 *
 * [storageName] yalnızca kayıtlı ayar metni ("₺ Türk Lirası (TRY)") için tutulur; ekranda
 * [displayName] ile arayüz dilinde ad gösterilir.
 */
enum class AppCurrency(
    val code: String,
    val symbol: String,
    val storageName: String,
    val fractionDigits: Int = 2
) {
    TRY("TRY", "₺", "Türk Lirası"),
    USD("USD", "$", "Amerikan Doları"),
    EUR("EUR", "€", "Euro"),
    GBP("GBP", "£", "İngiliz Sterlini"),
    JPY("JPY", "¥", "Japon Yeni", fractionDigits = 0),
    KRW("KRW", "₩", "Güney Kore Wonu", fractionDigits = 0),
    CHF("CHF", "CHF", "İsviçre Frangı"),
    CAD("CAD", "C$", "Kanada Doları"),
    AUD("AUD", "A$", "Avustralya Doları"),
    NZD("NZD", "NZ$", "Yeni Zelanda Doları"),
    BRL("BRL", "R$", "Brezilya Reali"),
    MXN("MXN", "MX$", "Meksika Pesosu"),
    PLN("PLN", "zł", "Polonya Zlotisi"),
    CZK("CZK", "Kč", "Çek Korunası"),
    HUF("HUF", "Ft", "Macar Forinti"),
    RON("RON", "lei", "Rumen Leyi"),
    SEK("SEK", "SEK", "İsveç Kronu"),
    NOK("NOK", "NOK", "Norveç Kronu"),
    DKK("DKK", "DKK", "Danimarka Kronu"),
    INR("INR", "₹", "Hindistan Rupisi"),
    CNY("CNY", "CN¥", "Çin Yuanı"),
    HKD("HKD", "HK$", "Hong Kong Doları"),
    TWD("TWD", "NT$", "Yeni Tayvan Doları"),
    SGD("SGD", "S$", "Singapur Doları"),
    ZAR("ZAR", "R", "Güney Afrika Randı"),
    AZN("AZN", "₼", "Azerbaycan Manatı");

    /** Ayarlarda ve eski kayıtlarda kullanılan biçim: "₺ Türk Lirası (TRY)". Çevrilmez. */
    val displayLabel: String get() = "$symbol $storageName ($code)"

    /** Para biriminin [locale] dilindeki adı ("Euro", "ユーロ", "Türk lirası"). */
    fun displayName(locale: Locale): String =
        runCatching { Currency.getInstance(code).getDisplayName(locale) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() && it != code }
            ?.replaceFirstChar { it.titlecase(locale) }
            ?: storageName

    companion object {
        fun fromCode(code: String?): AppCurrency? =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) }

        /** "₺ Türk Lirası (TRY)" gibi eski ayar metinlerinden de para birimini çözer. */
        fun fromSetting(value: String?): AppCurrency {
            if (value.isNullOrBlank()) return TRY
            Regex("\\(([A-Za-z]{3})\\)").find(value)?.groupValues?.get(1)?.let { code ->
                fromCode(code)?.let { return it }
            }
            fromCode(value)?.let { return it }
            return entries.firstOrNull { value.trim().startsWith(it.symbol) } ?: TRY
        }

        /**
         * Seçim listelerindeki sıra: dünyada en çok kullanılandan en aza (BIS Üç Yıllık Anketi,
         * Nisan 2025, döviz işlem hacmi payı). CZK, RON ve AZN ankette ayrı yer almadığı için sondadır.
         * Enum sırası kayıtlarla uyum için değişmez; listeler bunu kullanır.
         * Web (`src/lib/currency.ts` CURRENCIES) ve iOS (`AppCurrency.byUsage`) aynı sırayı kullanır;
         * değiştirirsen üçünü birlikte değiştir.
         */
        val byUsage: List<AppCurrency> = listOf(
            USD, EUR, JPY, GBP, CNY, CHF, AUD, CAD, HKD, SGD,
            INR, KRW, SEK, MXN, NZD, NOK, TWD, BRL, ZAR, PLN,
            DKK, TRY, HUF, CZK, RON, AZN
        )

        /** [byUsage] sırası; [pinned] verilirse en başta (ör. ilk açılışta seçilen para birimi). */
        fun pickerOrder(pinned: AppCurrency?): List<AppCurrency> = byUsage.pinnedFirst(pinned)
    }
}

/**
 * Ülke tercihi: varsayılan para birimini ve sayı biçimini (ondalık/binlik ayıracı) belirler.
 * [storageName] kayıtlı ayar değeridir (eski sürümlerle uyumlu); ekranda [displayName] kullanılır.
 */
enum class AppCountry(
    val storageName: String,
    val localeTag: String,
    val defaultCurrency: AppCurrency
) {
    TURKEY("Türkiye", "tr-TR", AppCurrency.TRY),
    USA("Amerika Birleşik Devletleri", "en-US", AppCurrency.USD),
    UK("İngiltere", "en-GB", AppCurrency.GBP),
    IRELAND("İrlanda", "en-IE", AppCurrency.EUR),
    CANADA("Kanada", "en-CA", AppCurrency.CAD),
    AUSTRALIA("Avustralya", "en-AU", AppCurrency.AUD),
    NEW_ZEALAND("Yeni Zelanda", "en-NZ", AppCurrency.NZD),
    GERMANY("Almanya", "de-DE", AppCurrency.EUR),
    AUSTRIA("Avusturya", "de-AT", AppCurrency.EUR),
    SWITZERLAND("İsviçre", "de-CH", AppCurrency.CHF),
    FRANCE("Fransa", "fr-FR", AppCurrency.EUR),
    BELGIUM("Belçika", "fr-BE", AppCurrency.EUR),
    NETHERLANDS("Hollanda", "nl-NL", AppCurrency.EUR),
    ITALY("İtalya", "it-IT", AppCurrency.EUR),
    SPAIN("İspanya", "es-ES", AppCurrency.EUR),
    PORTUGAL("Portekiz", "pt-PT", AppCurrency.EUR),
    BRAZIL("Brezilya", "pt-BR", AppCurrency.BRL),
    MEXICO("Meksika", "es-MX", AppCurrency.MXN),
    POLAND("Polonya", "pl-PL", AppCurrency.PLN),
    CZECHIA("Çekya", "cs-CZ", AppCurrency.CZK),
    HUNGARY("Macaristan", "hu-HU", AppCurrency.HUF),
    ROMANIA("Romanya", "ro-RO", AppCurrency.RON),
    GREECE("Yunanistan", "el-GR", AppCurrency.EUR),
    SWEDEN("İsveç", "sv-SE", AppCurrency.SEK),
    NORWAY("Norveç", "nb-NO", AppCurrency.NOK),
    DENMARK("Danimarka", "da-DK", AppCurrency.DKK),
    FINLAND("Finlandiya", "fi-FI", AppCurrency.EUR),
    JAPAN("Japonya", "ja-JP", AppCurrency.JPY),
    SOUTH_KOREA("Güney Kore", "ko-KR", AppCurrency.KRW),
    CHINA("Çin", "zh-CN", AppCurrency.CNY),
    HONG_KONG("Hong Kong", "zh-HK", AppCurrency.HKD),
    TAIWAN("Tayvan", "zh-TW", AppCurrency.TWD),
    SINGAPORE("Singapur", "en-SG", AppCurrency.SGD),
    INDIA("Hindistan", "en-IN", AppCurrency.INR),
    SOUTH_AFRICA("Güney Afrika", "en-ZA", AppCurrency.ZAR),
    AZERBAIJAN("Azerbaycan", "az-AZ", AppCurrency.AZN);

    val locale: Locale get() = Locale.forLanguageTag(localeTag)

    /** Ülkenin [locale] dilindeki adı ("Germany", "Deutschland", "ドイツ"). */
    fun displayName(locale: Locale): String =
        Locale.Builder().setRegion(this.locale.country).build().getDisplayCountry(locale)
            .takeIf { it.isNotBlank() } ?: storageName

    companion object {
        fun fromName(value: String?): AppCountry =
            entries.firstOrNull { it.storageName.equals(value?.trim(), ignoreCase = true) } ?: TURKEY

        /** Kayıtlı ülke adına uyan ülke; bilinmiyorsa null (varsayılana düşmez). */
        fun fromStorageOrNull(value: String?): AppCountry? =
            entries.firstOrNull { it.storageName.equals(value?.trim(), ignoreCase = true) }

        /** Cihazın bölgesine uyan ülke (ilk kurulumda varsayılan için); bilinmiyorsa null. */
        fun fromRegion(regionCode: String?): AppCountry? =
            entries.firstOrNull { it.locale.country.equals(regionCode, ignoreCase = true) }

        /** Yeni kullanıcı için varsayılan ülke: cihaz bölgesi, desteklenmiyorsa ABD. */
        fun deviceDefault(regionCode: String? = Locale.getDefault().country): AppCountry =
            fromRegion(regionCode) ?: USA

        /**
         * İlk açılış sorusunda önce seçili gelecek ülke: verilen bölgelerden ilk desteklenen
         * (sırayla SIM ülkesi, mobil şebeke ülkesi, sistem bölgesi); hiçbiri uymazsa ABD.
         */
        fun firstLaunchGuess(vararg regionCodes: String?): AppCountry =
            regionCodes.firstNotNullOfOrNull { code -> code?.takeIf { it.isNotBlank() }?.let(::fromRegion) } ?: USA

        /** Seçim listesi için [locale] diline göre alfabetik sıralı ülkeler. */
        fun sortedFor(locale: Locale): List<AppCountry> {
            val collator = Collator.getInstance(locale)
            return entries.sortedWith { a, b -> collator.compare(a.displayName(locale), b.displayName(locale)) }
        }
    }
}

/**
 * Tek bir baz para birimine göre kurlar: 1 [base] = rates[kod] birim.
 * Çapraz kur (örn. TRY → EUR) baz üzerinden hesaplanır.
 */
data class ExchangeRates(
    val base: String,
    val rates: Map<String, Double>,
    val updatedAtMillis: Long
) {
    private fun rateOf(code: String): Double? =
        if (code.equals(base, ignoreCase = true)) 1.0
        else rates[code.uppercase()]?.takeIf { it.isFinite() && it > 0.0 }

    fun canConvert(from: String, to: String): Boolean =
        from.equals(to, ignoreCase = true) || (rateOf(from) != null && rateOf(to) != null)

    /** [amount] tutarını [from] biriminden [to] birimine çevirir; kur yoksa null döner. */
    fun convert(amount: Double, from: String, to: String): Double? {
        if (from.equals(to, ignoreCase = true)) return amount
        val fromRate = rateOf(from) ?: return null
        val toRate = rateOf(to) ?: return null
        return amount / fromRate * toRate
    }
}
