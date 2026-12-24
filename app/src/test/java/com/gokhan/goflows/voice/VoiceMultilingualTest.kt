package com.gokhan.goflows.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Uygulamanın 13 dilinde sesle harcama: tutar, para birimi, kategori, alt kategori ve açıklamaya yazılan
 * mağaza adı. Cümleler Google ses tanımasının yazdığı biçimdedir (özel adlar büyük harfle).
 */
class VoiceMultilingualTest {

    private fun check(
        text: String,
        language: String,
        amount: String?,
        subCategoryId: String?,
        merchant: String?,
        currency: String? = null,
        mainCurrency: String? = null
    ): VoiceExpenseParser.Result {
        val r = VoiceExpenseParser.parse(text, language, mainCurrency)
        assertEquals("tutar: $text", amount, r.amountText)
        assertEquals("alt kategori: $text", subCategoryId, r.subCategoryId)
        assertEquals("kategori: $text", subCategoryId?.split('_')?.take(2)?.joinToString("_"), r.categoryId)
        assertEquals("mağaza: $text", merchant, r.merchant)
        if (merchant != null) assertEquals("açıklama mağaza olmalı: $text", merchant, r.title)
        if (currency != null) assertEquals("para birimi: $text", currency, r.currencyCode)
        assertFalse("gider olmalı: $text", r.isIncome)
        return r
    }

    // --- Türkçe ---

    @Test
    fun `turkce magaza aciklamaya yazilir`() {
        check("Migros'ta 250 lira market alışverişi", "tr-TR", "250", "exp_dining_groceries", "Migros", "TRY")
        check("Kahve Dünyası'nda 120 lira", "tr-TR", "120", "exp_dining_cafes", "Kahve Dünyası")
        check("Opet'te 1500 lira benzin aldım", "tr-TR", "1500", "exp_transport_fuel_ev_charging", "Opet")
        check("Trendyol'dan ayakkabı 1500 lira", "tr-TR", "1500", "exp_shopping_apparel_footwear", "Trendyol")
        check("Şok'ta 85 lira", "tr-TR", "85", "exp_dining_groceries", "Şok")
        check("bugün Mado'da 300 lira dondurma", "tr-TR", "300", null, "Mado")
        check("Bugün Mado'da 300 lira dondurma", "tr-TR", "300", null, "Mado")
    }

    @Test
    fun `turkce buyuk I iceren marka turkce kucuk harfte de bulunur`() {
        // "IKEA".lowercase(tr) = "ıkea": marka eskiden bulunmuyor, açıklama "IKEA Mobilya" oluyordu.
        check("IKEA'dan 3000 lira mobilya", "tr-TR", "3000", "exp_housing_renovation_furniture", "IKEA")
        // Marka söylendiği gibi yazılır ("Bim" değil).
        check("BİM'de 150 lira", "tr-TR", "150", "exp_dining_groceries", "BİM")
    }

    @Test
    fun `turkce sehir adi magaza sayilmaz`() {
        val r = check("İstanbul'da 200 lira yemek", "tr-TR", "200", "exp_dining_restaurants", null)
        assertEquals("İstanbul Yemek", r.title)
    }

    @Test
    fun `turkce tutar kaliplari`() {
        check("kahveye 45 lira verdim", "tr-TR", "45", "exp_dining_cafes", null, "TRY")
        check("12 kahve", "tr-TR", "12", "exp_dining_cafes", null)
        check("kahve 1.250,75 lira", "tr-TR", "1250.75", "exp_dining_cafes", null)
        check("döner 150 lira", "tr-TR", "150", "exp_dining_restaurants", null)
        check("ekmek 15 lira", "tr-TR", "15", "exp_dining_groceries", null)
        check("çay 20 lira", "tr-TR", "20", "exp_dining_cafes", null)
    }

    @Test
    fun `genel kelime daha belirgin kelimeyi ezmez`() {
        // "sipariş" artık yemek siparişi sayılmaz; "ayakkabı" kazanır.
        check("ayakkabı siparişi 500 lira", "tr-TR", "500", "exp_shopping_apparel_footwear", null)
        check("yemek siparişi 300 lira", "tr-TR", "300", "exp_dining_online_food", null)
        check("telefon faturası 400 lira", "tr-TR", "400", "exp_housing_mobile_phone", null)
        check("fatura 400 lira", "tr-TR", "400", "exp_housing_mobile_phone", null)
    }

    // --- İngilizce ---

    @Test
    fun `ingilizce at ile magaza`() {
        check("spent 12.50 on coffee at Starbucks", "en-US", "12.50", "exp_dining_cafes", "Starbucks")
        check("groceries at Whole Foods 85.20", "en-US", "85.20", "exp_dining_groceries", "Whole Foods")
        check("lunch at the Cheesecake Factory 45 dollars", "en-US", "45", "exp_dining_restaurants", "Cheesecake Factory", "USD")
        check("bought shoes from Zara for 80 dollars", "en-US", "80", "exp_shopping_apparel_footwear", "Zara")
        check("McDonald's 12 dollars", "en-US", "12", "exp_dining_restaurants", "McDonald's")
    }

    @Test
    fun `ingilizce kisi ve sehir magaza degildir`() {
        check("lunch in Paris 30 euros", "en-US", "30", "exp_dining_restaurants", null, "EUR")
        check("paid 30 dollars at the gas station", "en-US", "30", "exp_transport_fuel_ev_charging", null)
        check("dinner in New York 80 dollars", "en-US", "80", "exp_dining_restaurants", null)
        check("got 100 dollars from Dad", "en-US", "100", null, null)
    }

    @Test
    fun `en uzun anahtar kelime kazanir`() {
        // "trainers" eskiden "train" (ulaşım) ile eşleşiyordu.
        check("trainers 60 pounds", "en-GB", "60", "exp_shopping_apparel_footwear", null, "GBP")
    }

    // --- Almanca ---

    @Test
    fun `almanca bei ile magaza`() {
        check("12,50 Euro bei Rewe", "de-DE", "12.50", "exp_dining_groceries", "Rewe", "EUR")
        check("Tanken bei Aral 70 Euro", "de-DE", "70", "exp_transport_fuel_ev_charging", "Aral")
        // Almancada her isim büyük harfle yazılır: yalnızca ilk kelime mağazadır.
        check("bei Netto Getränke 12 Euro", "de-DE", "12", null, "Netto")
        check("Essen bei Freunden 20 Euro", "de-DE", "20", "exp_dining_restaurants", null)
        // "einkaufen" genel kelimedir: ayakkabı alışverişi market sayılmaz.
        check("Schuhe einkaufen 80 Euro", "de-DE", "80", "exp_shopping_apparel_footwear", null)
        check("Pizza 12 Euro", "de-DE", "12", "exp_dining_restaurants", null)
        check("Brot beim Bäcker 4,20 Euro", "de-DE", "4.20", "exp_dining_groceries", null)
    }

    // --- Fransızca ---

    @Test
    fun `fransizca chez ile magaza`() {
        check("12,50 € chez Carrefour", "fr-FR", "12.50", "exp_dining_groceries", "Carrefour", "EUR")
        check("courses chez Monoprix 45 euros", "fr-FR", "45", "exp_dining_groceries", "Monoprix")
        check("déjeuner chez moi 15 euros", "fr-FR", "15", "exp_dining_restaurants", null)
        val r = check("prime d'assurance 50 euros", "fr-FR", "50", "exp_finance_insurance", null)
        assertEquals("Prime Assurance", r.title)
    }

    // --- İspanyolca ---

    @Test
    fun `ispanyolca en ile magaza`() {
        check("15 euros en Mercadona", "es-ES", "15", "exp_dining_groceries", "Mercadona", "EUR")
        check("ropa en Zara 60 euros", "es-ES", "60", "exp_shopping_apparel_footwear", "Zara")
        check("cena en Madrid 40 euros", "es-ES", "40", "exp_dining_restaurants", null)
        check("compras de ropa 50 euros", "es-ES", "50", "exp_shopping_apparel_footwear", null)
        check("hice la compra 32,40 euros", "es-ES", "32.40", "exp_dining_groceries", null)
    }

    // --- Portekizce (Brezilya) ---

    @Test
    fun `portekizce no na ile magaza`() {
        check("gastei 50 reais no Pão de Açúcar", "pt-BR", "50", "exp_dining_groceries", "Pão de Açúcar", "BRL")
        check("almoço no Outback 90 reais", "pt-BR", "90", "exp_dining_restaurants", "Outback")
        check("gasolina no posto 200 reais", "pt-BR", "200", "exp_transport_fuel_ev_charging", null)
        check("jantar em São Paulo 120 reais", "pt-BR", "120", "exp_dining_restaurants", null)
        // Portekizce "compras" (alışveriş) İspanyolca "compra" (market) sayılmaz.
        check("compras na Renner 150 reais", "pt-BR", "150", null, "Renner")
    }

    // --- İtalyanca ---

    @Test
    fun `italyanca da al ile magaza`() {
        check("20 euro da Esselunga", "it-IT", "20", "exp_dining_groceries", "Esselunga", "EUR")
        check("spesa all'Esselunga 45 euro", "it-IT", "45", "exp_dining_groceries", "Esselunga")
        check("caffè al Bar Mario 3 euro", "it-IT", "3", "exp_dining_cafes", "Bar Mario")
        check("cena al ristorante 50 euro", "it-IT", "50", "exp_dining_restaurants", null)
    }

    // --- Lehçe ---

    @Test
    fun `lehce w ile magaza ve cekimli marka`() {
        check("35 zł w Biedronce", "pl-PL", "35", "exp_dining_groceries", "Biedronka", "PLN")
        check("zakupy w Lidlu 120 zł", "pl-PL", "120", "exp_dining_groceries", "Lidl")
        check("kosmetyki w Rossmannie 60 zł", "pl-PL", "60", "exp_shopping_cosmetics_personal_care", "Rossmann")
        check("obiad w Warszawie 80 zł", "pl-PL", "80", "exp_dining_restaurants", null)
        check("buty w sklepie 200 zł", "pl-PL", "200", "exp_shopping_apparel_footwear", null)
    }

    // --- Felemenkçe ---

    @Test
    fun `felemenkce bij ile magaza`() {
        check("25 euro bij Albert Heijn", "nl-NL", "25", "exp_dining_groceries", "Albert Heijn", "EUR")
        check("boodschappen bij de Jumbo 35 euro", "nl-NL", "35", "exp_dining_groceries", "Jumbo")
        check("koffie bij Starbucks 4,50", "nl-NL", "4.50", "exp_dining_cafes", "Starbucks")
        check("tanken bij Shell 60 euro", "nl-NL", "60", "exp_transport_fuel_ev_charging", "Shell")
    }

    // --- Japonca ---

    @Test
    fun `japonca de ile magaza`() {
        check("セブンイレブンで500円", "ja-JP", "500", "exp_dining_groceries", "セブンイレブン", "JPY")
        check("ローソンでお弁当600円", "ja-JP", "600", "exp_dining_groceries", "ローソン")
        check("Amazonで本2000円", "ja-JP", "2000", "exp_lifestyle_books_publications", "Amazon")
        // Ödeme aracı ve genel kelime mağaza değildir.
        check("カードで3000円払った", "ja-JP", "3000", null, null)
        check("ランチで1000円", "ja-JP", "1000", "exp_dining_restaurants", null)
        check("マクドナルドで800円", "ja-JP", "800", "exp_dining_restaurants", "マクドナルド")
    }

    @Test
    fun `japonca tam genislikli ve birimli sayilar`() {
        check("コーヒー５００円", "ja-JP", "500", "exp_dining_cafes", null, "JPY")
        check("ランチ1万2千円", "ja-JP", "12000", "exp_dining_restaurants", null, "JPY")
        check("五百円 コーヒー", "ja-JP", "500", "exp_dining_cafes", null)
        check("ホテル２万円", "ja-JP", "20000", "exp_lifestyle_flights_lodging", null)
    }

    // --- Korece ---

    @Test
    fun `korece eseo ile magaza ve man cheon birimleri`() {
        check("이마트에서 3만 5천원", "ko-KR", "35000", "exp_dining_groceries", "이마트", "KRW")
        check("스타벅스에서 커피 5천원", "ko-KR", "5000", "exp_dining_cafes", "스타벅스")
        check("편의점에서 오천 원", "ko-KR", "5000", null, "편의점")
        check("집에서 배달 2만원", "ko-KR", "20000", "exp_dining_online_food", null)
        check("택시비 만원", "ko-KR", "10000", "exp_transport_taxi_rideshare", null)
        check("맥도날드에서 9천원", "ko-KR", "9000", "exp_dining_restaurants", "맥도날드")
        check("관리비 15만원", "ko-KR", "150000", "exp_housing_dues", null)
    }

    @Test
    fun `korece basliktaki won hecesi kelimeden silinmez`() {
        // Eskiden "원" her yerden silindiği için "병원" (hastane) başlığı "병" oluyordu.
        val r = check("병원 5만원", "ko-KR", "50000", "exp_health_doctor_dentist", null)
        assertEquals("병원", r.title)
    }

    // --- Çince ---

    @Test
    fun `basitlestirilmis cince zai ile magaza`() {
        check("在全家买了咖啡25元", "zh-Hans", "25", "exp_dining_cafes", "全家", "CNY")
        check("在麦当劳吃饭45元", "zh-Hans", "45", "exp_dining_restaurants", "麦当劳")
        check("在淘宝上买衣服200元", "zh-Hans", "200", "exp_shopping_apparel_footwear", "淘宝")
        check("午饭三十块", "zh-Hans", "30", "exp_dining_restaurants", null, "CNY")
        check("打车两百块", "zh-Hans", "200", "exp_transport_taxi_rideshare", null)
        check("咖啡30块钱", "zh-Hans", "30", "exp_dining_cafes", null, "CNY")
        // "两块蛋糕" (iki dilim pasta) tutar değildir; tutar 30 元'dir.
        check("两块蛋糕30元", "zh-Hans", "30", null, null, "CNY")
        check("在肯德基花了50块", "zh-Hans", "50", "exp_dining_restaurants", "肯德基")
        // "现在" (şimdi) içindeki "在" yer bildirmez.
        check("现在花了100元", "zh-Hans", "100", null, null)
        check("在家吃饭100元", "zh-Hans", "100", "exp_dining_restaurants", null)
        // "一块" (birlikte) sayı değildir; tutar 200 kalır.
        check("我们一块吃饭花了200元", "zh-Hans", "200", "exp_dining_restaurants", null)
    }

    @Test
    fun `geleneksel cince tayvan dolari ve magaza`() {
        check("在星巴克喝咖啡 120 元", "zh-Hant", "120", "exp_dining_cafes", "星巴克", "TWD", "TWD")
        check("在全聯買菜 350 元", "zh-Hant", "350", "exp_dining_groceries", "全聯", "TWD", "TWD")
    }

    // --- Gelir alt kategorileri ---

    @Test
    fun `gelirde alt kategori de atanir`() {
        fun income(text: String, language: String, sub: String) {
            val r = VoiceExpenseParser.parse(text, language)
            assertTrue("gelir olmalı: $text", r.isIncome)
            assertEquals(text, sub, r.subCategoryId)
            assertEquals(text, sub.split('_').take(2).joinToString("_"), r.categoryId)
            assertNull("gelirde mağaza yok: $text", r.merchant)
        }
        income("maaş yattı 45000 lira", "tr-TR", "inc_salary_primary_salary")
        income("ikramiye 10000 lira", "tr-TR", "inc_salary_bonus_commission")
        income("harçlık 200 lira", "tr-TR", "inc_other_gifts_allowance")
        income("ürün iadesi 300 lira", "tr-TR", "inc_other_refunds_reimbursements")
        income("kira geliri 15000", "tr-TR", "inc_rental_residential")
        income("refund 25 dollars", "en-US", "inc_other_refunds_reimbursements")
        income("Weihnachtsgeld 1200 Euro", "de-DE", "inc_salary_bonus_commission")
        income("salaire 2500 euros", "fr-FR", "inc_salary_primary_salary")
        income("sueldo 1800 euros", "es-ES", "inc_salary_primary_salary")
        income("salário 4000 reais", "pt-BR", "inc_salary_primary_salary")
        income("stipendio 1600 euro", "it-IT", "inc_salary_primary_salary")
        income("pensja 6000 zł", "pl-PL", "inc_salary_primary_salary")
        income("給料 250000円", "ja-JP", "inc_salary_primary_salary")
        income("월급 300만원", "ko-KR", "inc_salary_primary_salary")
        income("发工资 8000", "zh-Hans", "inc_salary_primary_salary")
        income("發工資 50000 元", "zh-Hant", "inc_salary_primary_salary")
        income("salaris 3000 euro", "nl-NL", "inc_salary_primary_salary")
        income("freelance income 500 euros", "en-GB", "inc_other_miscellaneous")
    }

    @Test
    fun `sigorta primi gelir sayilmaz`() {
        // Fransızca "prime" sigorta primi de demektir; gelir kelimesi olarak kullanılmaz.
        assertFalse(VoiceExpenseParser.parse("prime d'assurance 50 euros", "fr-FR").isIncome)
        assertFalse(VoiceExpenseParser.parse("iade kargo ücreti 30 lira", "tr-TR").isIncome)
        assertFalse(VoiceExpenseParser.parse("receita médica 50 reais", "pt-BR").isIncome)
        assertFalse(VoiceExpenseParser.parse("biglietto di entrata 15 euro", "it-IT").isIncome)
        assertFalse(VoiceExpenseParser.parse("sigorta primi 900 lira", "tr-TR").isIncome)
        val fee = VoiceExpenseParser.parse("prowizja bankowa 5 zł", "pl-PL")
        assertFalse(fee.isIncome)
        assertEquals("exp_finance_bank_fees_interest", fee.subCategoryId)
    }

    // --- Uç durumlar ---

    @Test
    fun `bos ve yalnizca bosluk sonucu cokmeden bos doner`() {
        listOf("", "   ", "\n\t").forEach { text ->
            val r = VoiceExpenseParser.parse(text, "tr-TR")
            assertNull(r.amountText)
            assertNull(r.title)
            assertNull(r.categoryId)
            assertNull(r.merchant)
        }
    }

    @Test
    fun `yalnizca sayi ya da yalnizca kelime`() {
        val number = VoiceExpenseParser.parse("42", "en-US")
        assertEquals("42", number.amountText)
        assertNull(number.categoryId)
        val words = VoiceExpenseParser.parse("coffee", "en-US")
        assertNull(words.amountText)
        assertEquals("exp_dining_cafes", words.subCategoryId)
    }

    @Test
    fun `cok buyuk sayi tutar sayilmaz eksi isareti yok sayilir`() {
        assertNull(VoiceExpenseParser.parse("99999999999999999999 dollars", "en-US").amountText)
        assertEquals("999999999999", VoiceExpenseParser.parse("999999999999 won", "ko-KR").amountText)
        assertEquals("50", VoiceExpenseParser.parse("spent -50 dollars", "en-US").amountText)
    }

    @Test
    fun `karisik dil arayuz dilinden bagimsiz okunur`() {
        // Arayüz Türkçe, cümle İngilizce: "at" kalıbı yine çalışır.
        check("coffee at Starbucks 5 dollars", "tr-TR", "5", "exp_dining_cafes", "Starbucks", "USD")
        // Arayüz Almanca, cümle Türkçe.
        check("Migros'ta 100 lira", "de-DE", "100", "exp_dining_groceries", "Migros", "TRY")
    }

    @Test
    fun `rakamla soylenen bin ve milyon`() {
        check("kira 2 bin 500 lira", "tr-TR", "2500", "exp_housing_rent_mortgage", null, "TRY")
        check("kasko 1,5 bin lira", "tr-TR", "1500", "exp_transport_insurance_registration", null)
        check("rent 2 thousand dollars", "en-US", "2000", "exp_housing_rent_mortgage", null, "USD")
        check("Miete 1 Tausend Euro", "de-DE", "1000", "exp_housing_rent_mortgage", null, "EUR")
        check("loyer 2 mille euros", "fr-FR", "2000", "exp_housing_rent_mortgage", null)
        check("alquiler 1,2 mil euros", "es-ES", "1200", "exp_housing_rent_mortgage", null)
        check("aluguel 3 mil reais", "pt-BR", "3000", "exp_housing_rent_mortgage", null, "BRL")
        check("czynsz 2 tysiące złotych", "pl-PL", "2000", "exp_housing_rent_mortgage", null, "PLN")
        check("huur 1 duizend euro", "nl-NL", "1000", "exp_housing_rent_mortgage", null)
        // Yazıyla söylenen sayıdaki "bin" tek başına 1000 sayılmaz (yanlış tutar yazılmasın).
        assertNull(VoiceExpenseParser.parse("iki bin lira kira", "tr-TR").amountText)
        assertEquals("1000", VoiceExpenseParser.normalizeSpoken("1 bin", "tr"))
    }

    // --- Sayı yardımcıları ---

    @Test
    fun `cjk rakam yazimi`() {
        assertEquals(3500L, VoiceExpenseParser.cjkNumeralValue("三千五百"))
        assertEquals(105L, VoiceExpenseParser.cjkNumeralValue("一百零五"))
        assertEquals(15L, VoiceExpenseParser.cjkNumeralValue("十五"))
        assertEquals(250L, VoiceExpenseParser.cjkNumeralValue("二五〇"))
        assertEquals(35000L, VoiceExpenseParser.cjkNumeralValue("三万五千"))
        assertEquals(5000L, VoiceExpenseParser.cjkNumeralValue("오천"))
        assertEquals(10000L, VoiceExpenseParser.cjkNumeralValue("만"))
        assertNull(VoiceExpenseParser.cjkNumeralValue("abc"))
    }

    @Test
    fun `tanima metni hazirlanir`() {
        assertEquals("コーヒー500円", VoiceExpenseParser.normalizeSpoken("コーヒー５００円"))
        assertEquals("1,500 円", VoiceExpenseParser.normalizeSpoken("１，５００\u3000円"))
        assertEquals("ランチ12000円", VoiceExpenseParser.normalizeSpoken("ランチ1万2千円"))
        assertEquals("35000원", VoiceExpenseParser.normalizeSpoken("3만 5천원"))
        assertEquals("25000元", VoiceExpenseParser.normalizeSpoken("2.5万元"))
        assertEquals("A101'de", VoiceExpenseParser.normalizeSpoken("A101'de"))
    }

    // --- Tablolar ---

    @Test
    fun `atanan her alt kategori varsayilan kategorilerde var`() {
        val seeder = File("src/main/java/com/gokhan/goflows/data/local/DefaultCategoriesSeeder.kt").readText()
        val head = Regex("""CategorySeed\("(\w+)",""")
        val sub = Regex(""""(\w+)" to "\w+"""")
        val starts = head.findAll(seeder).toList()
        val seeded = starts.flatMapIndexed { i, m ->
            val end = if (i + 1 < starts.size) starts[i + 1].range.first else seeder.length
            sub.findAll(seeder.substring(m.range.last, end)).map { "${m.groupValues[1]}_${it.groupValues[1]}" }.toList()
        }.toSet()
        val missing = VoiceExpenseParser.assignableSubCategoryIds() - seeded
        assertEquals("Tohumda olmayan alt kategoriler: $missing", emptySet<String>(), missing)
    }

    @Test
    fun `her alt kategorinin her dilde anahtar kelimesi var`() {
        // zh hem basitleştirilmiş hem geleneksel yazımları kapsar; abonelik markaları yalnızca markayla bulunur.
        val languages = setOf("en", "tr", "de", "fr", "es", "pt", "it", "pl", "ja", "ko", "zh", "nl")
        val brandOnly = setOf("exp_subscriptions_streaming_media", "exp_subscriptions_cloud_productivity")
        val gaps = VoiceExpenseParser.keywordLanguages()
            .filterKeys { it !in brandOnly }
            .mapValues { (_, have) -> languages - have }
            .filterValues { it.isNotEmpty() }
        assertEquals("Anahtar kelimesi eksik diller: $gaps", emptyMap<String, Set<String>>(), gaps)
    }
}
