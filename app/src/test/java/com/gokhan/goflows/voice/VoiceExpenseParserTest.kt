package com.gokhan.goflows.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceExpenseParserTest {

    @Test
    fun `turkce market cumlesi`() {
        val r = VoiceExpenseParser.parse("150 lira market alışverişi", "tr-TR")
        assertEquals("150", r.amountText)
        assertEquals("exp_dining_groceries", r.subCategoryId)
        assertEquals("exp_dining", r.categoryId)
    }

    @Test
    fun `marka adi basliga yazilir`() {
        val r = VoiceExpenseParser.parse("Migros'ta 320 lira", "tr-TR")
        assertEquals("exp_dining_groceries", r.subCategoryId)
        assertEquals("Migros", r.title)
    }

    @Test
    fun `kisa kelime baska kelimenin icinde eslesmez`() {
        // "su" (Türkçe su faturası) "sushi" içinde eşleşmemeli.
        val r = VoiceExpenseParser.parse("sushi 400", "tr-TR")
        assertNull(r.subCategoryId)
    }

    @Test
    fun `ingilizce kahve`() {
        val r = VoiceExpenseParser.parse("spent 4.50 on coffee", "en-US")
        assertEquals("4.50", r.amountText)
        assertEquals("exp_dining_cafes", r.subCategoryId)
        assertEquals("Coffee", r.title)
    }

    @Test
    fun `almanca tanken`() {
        val r = VoiceExpenseParser.parse("60 Euro tanken", "de-DE")
        assertEquals("exp_transport_fuel_ev_charging", r.subCategoryId)
    }

    @Test
    fun `fransizca loyer`() {
        val r = VoiceExpenseParser.parse("loyer 850 euros", "fr-FR")
        assertEquals("exp_housing_rent_mortgage", r.subCategoryId)
    }

    @Test
    fun `lehce apteka`() {
        val r = VoiceExpenseParser.parse("apteka 35 złotych", "pl-PL")
        assertEquals("exp_health_pharmacy_medicine", r.subCategoryId)
    }

    @Test
    fun `japonca bosluksuz cumle`() {
        val r = VoiceExpenseParser.parse("コーヒー500円", "ja-JP")
        assertEquals("500", r.amountText)
        assertEquals("exp_dining_cafes", r.subCategoryId)
    }

    @Test
    fun `korece taksi`() {
        val r = VoiceExpenseParser.parse("택시 12000원", "ko-KR")
        assertEquals("exp_transport_taxi_rideshare", r.subCategoryId)
    }

    @Test
    fun `baska dilin anahtar kelimesi karismaz`() {
        // "gas" İngilizcede yakıttır; Almancada ısınma faturasıdır.
        assertEquals("exp_transport_fuel_ev_charging", VoiceExpenseParser.parse("gas 40", "en-US").subCategoryId)
        assertEquals("exp_housing_gas_heating", VoiceExpenseParser.parse("Gas 40 Euro", "de-DE").subCategoryId)
    }

    // --- Tutar ---

    @Test
    fun `harfe bitisik rakam sayi sayilmaz`() {
        val r = VoiceExpenseParser.parse("A101'de 150 lira", "tr-TR")
        assertEquals("150", r.amountText)
        assertEquals("A101", r.title)
        assertEquals("exp_dining_groceries", r.subCategoryId)
        assertEquals("150", VoiceExpenseParser.parse("microsoft 365 150 lira", "tr-TR").amountText)
    }

    @Test
    fun `para birimine bitisik sayi secilir`() {
        assertEquals("45", VoiceExpenseParser.parse("3 kahve 45 lira", "tr-TR").amountText)
        assertEquals("300", VoiceExpenseParser.parse("2 bilet 300", "tr-TR").amountText)
        assertEquals("12.50", VoiceExpenseParser.parse("2 coffees $12.50", "en-US").amountText)
    }

    @Test
    fun `binlik ayraclar dile gore okunur`() {
        assertEquals("1500", VoiceExpenseParser.parse("kira 1.500 lira", "tr-TR").amountText)
        assertEquals("1500", VoiceExpenseParser.parse("rent 1,500 dollars", "en-US").amountText)
        assertEquals("1234.50", VoiceExpenseParser.parse("Miete 1.234,50 Euro", "de-DE").amountText)
        assertEquals("1234.50", VoiceExpenseParser.parse("rent 1,234.50 dollars", "en-US").amountText)
        assertEquals("1500", VoiceExpenseParser.parse("loyer 1\u202F500 euros", "fr-FR").amountText)
        assertEquals("1500", VoiceExpenseParser.parse("czynsz 1\u00A0500 zł", "pl-PL").amountText)
        assertEquals("12.50", VoiceExpenseParser.parse("kahve 12,50 lira", "tr-TR").amountText)
        assertEquals("1500000", VoiceExpenseParser.parse("1.500.000 TL", "tr-TR").amountText)
    }

    @Test
    fun `buyuk ve kucuk birim birlestirilir`() {
        assertEquals("12.50", VoiceExpenseParser.parse("12 lira 50 kuruş market", "tr-TR").amountText)
        assertEquals("12.50", VoiceExpenseParser.parse("12 pounds 50", "en-GB").amountText)
        assertEquals("0.50", VoiceExpenseParser.parse("50 cents", "en-US").amountText)
    }

    @Test
    fun `lehce grosze cogulu da kucuk birimdir`() {
        // 2-4, 22-24 ... ile "grosze" denir; eskiden tutar 10 kalıyor, "Grosze" başlığa giriyordu.
        val r = VoiceExpenseParser.parse("10 złotych 22 grosze bilet", "pl-PL")
        assertEquals("10.22", r.amountText)
        assertEquals("PLN", r.currencyCode)
        assertEquals("Bilet", r.title)
    }

    @Test
    fun `italyanca euro e centesimi baglacla okunur`() {
        val r = VoiceExpenseParser.parse("Conad 12 euro e 50", "it-IT")
        assertEquals("12.50", r.amountText)
        assertEquals("EUR", r.currencyCode)
        assertEquals("Conad", r.title)

        assertEquals("3.20", VoiceExpenseParser.parse("caffè 3 euro e 20 centesimi", "it-IT").amountText)
        assertEquals("10.22", VoiceExpenseParser.parse("bilet 10 zł i 22 grosze", "pl-PL").amountText)
    }

    @Test
    fun `italyanca baglactan sonra gelen adet kucuk birim sayilmaz`() {
        assertEquals("30", VoiceExpenseParser.parse("30 euro e 2 pizze", "it-IT").amountText)
        assertEquals("1234.50", VoiceExpenseParser.parse("televisore 1.234,50 euro", "it-IT").amountText)
    }

    @Test
    fun `brezilya reali sembol ve kelimeyle taninir`() {
        assertEquals("30.50", VoiceExpenseParser.parse("R$ 30,50 mercado", "pt-BR").amountText)
        assertEquals("BRL", VoiceExpenseParser.parse("30 reais mercado", "pt-BR").currencyCode)
        assertEquals("1500", VoiceExpenseParser.parse("gastei 1.500 reais no aluguel", "pt-BR").amountText)
    }

    // --- Para birimi ---

    @Test
    fun `turkce kullanici sterlin soyleyince GBP`() {
        val r = VoiceExpenseParser.parse("50 pounds taxi", "tr-TR", "TRY")
        assertEquals("50", r.amountText)
        assertEquals("GBP", r.currencyCode)
        assertEquals("exp_transport_taxi_rideshare", r.subCategoryId)
        assertEquals("GBP", VoiceExpenseParser.parse("50 sterlin kahve", "tr-TR", "TRY").currencyCode)
        assertEquals("GBP", VoiceExpenseParser.parse("£50 coffee", "tr-TR", "TRY").currencyCode)
    }

    @Test
    fun `para birimi sembol ve kelimelerden bulunur`() {
        assertEquals("EUR", VoiceExpenseParser.parse("60 Euro tanken", "de-DE", "TRY").currencyCode)
        assertEquals("USD", VoiceExpenseParser.parse("12 dolar kahve", "tr-TR", "TRY").currencyCode)
        assertEquals("TRY", VoiceExpenseParser.parse("150 TL market", "tr-TR", "USD").currencyCode)
        assertEquals("PLN", VoiceExpenseParser.parse("apteka 35 złotych", "pl-PL", "EUR").currencyCode)
        assertEquals("JPY", VoiceExpenseParser.parse("コーヒー500円", "ja-JP", "TRY").currencyCode)
        assertEquals("KRW", VoiceExpenseParser.parse("택시 12000원", "ko-KR", "TRY").currencyCode)
        assertEquals("BRL", VoiceExpenseParser.parse("30 reais mercado", "pt-BR", "TRY").currencyCode)
    }

    @Test
    fun `para birimi soylenmezse null`() {
        assertNull(VoiceExpenseParser.parse("market 150", "tr-TR", "TRY").currencyCode)
        // "Europe" bir para birimi değildir.
        assertNull(VoiceExpenseParser.parse("Europe hotel 200", "en-US", "TRY").currencyCode)
    }

    @Test
    fun `genel dolar ana para birimi dolar ailesindeyse onu secer`() {
        assertEquals("CAD", VoiceExpenseParser.parse("12 dollars coffee", "en-CA", "CAD").currencyCode)
        assertEquals("USD", VoiceExpenseParser.parse("12 dollars coffee", "en-US", "TRY").currencyCode)
    }

    @Test
    fun `para birimi kelimesi basliga girmez`() {
        val r = VoiceExpenseParser.parse("50 pounds sandwich", "tr-TR", "TRY")
        assertEquals("Sandwich", r.title)
    }

    // --- Marka cakismalari ---

    @Test
    fun `gunluk kelimelerle cakisan markalar yanlis kategori vermez`() {
        assertEquals("exp_shopping_apparel_footwear", VoiceExpenseParser.parse("boots 80 dollars", "en-US").subCategoryId)
        assertNull(VoiceExpenseParser.parse("orange juice 3 dollars", "en-US").subCategoryId)
        assertNull(VoiceExpenseParser.parse("mango 5 dollars", "en-US").subCategoryId)
        assertEquals("exp_transport_public_transit", VoiceExpenseParser.parse("subway ticket 3 dollars", "en-US").subCategoryId)
        assertEquals("exp_housing_gas_heating", VoiceExpenseParser.parse("gas bill 50 dollars", "en-GB").subCategoryId)
    }

    @Test
    fun `zayif marka baska eslesme yoksa yine de bulunur`() {
        assertEquals("exp_shopping_apparel_footwear", VoiceExpenseParser.parse("Mavi 500 lira", "tr-TR").subCategoryId)
        assertEquals("exp_transport_taxi_rideshare", VoiceExpenseParser.parse("Bolt 120 lira", "tr-TR").subCategoryId)
    }

    // --- Dil bağımsız kategori ---

    @Test
    fun `arayuz dili disinda konusulunca da kategori bulunur`() {
        // Arayüz Türkçe, konuşma İngilizce / Almanca / Fransızca.
        assertEquals("exp_dining_cafes", VoiceExpenseParser.parse("coffee 4 pounds", "tr-TR").subCategoryId)
        assertEquals("exp_transport_fuel_ev_charging", VoiceExpenseParser.parse("60 Euro tanken", "tr-TR").subCategoryId)
        assertEquals("exp_housing_rent_mortgage", VoiceExpenseParser.parse("loyer 850 euros", "en-US").subCategoryId)
        assertEquals("exp_dining_cafes", VoiceExpenseParser.parse("コーヒー500円", "tr-TR").subCategoryId)
        assertEquals("exp_transport_taxi_rideshare", VoiceExpenseParser.parse("택시 12000원", "en-US").subCategoryId)
    }

    @Test
    fun `desteklenmeyen dilde de kategori bulunur`() {
        assertEquals("exp_housing_rent_mortgage", VoiceExpenseParser.parse("rent 900 euro", "nl-NL").subCategoryId)
    }

    @Test
    fun `yabanci dilin kisa kelimesi yanlis eslesmez`() {
        // Türkçe "hat" (telefon hattı) İngilizce arayüzde konuşulan "hat" ile karışmaz.
        assertNull(VoiceExpenseParser.parse("hat 30 dollars", "en-US").subCategoryId)
        // Lehçe "lot" (uçuş), İngilizce "a lot" ile karışmaz.
        assertNull(VoiceExpenseParser.parse("a lot 30 dollars", "de-DE").subCategoryId)
    }

    // --- Yeni kategoriler ---

    @Test
    fun `eksik alt kategoriler`() {
        assertEquals("exp_dining_nightlife", VoiceExpenseParser.parse("pub 40 pounds", "en-GB").subCategoryId)
        assertEquals("exp_finance_bank_fees_interest", VoiceExpenseParser.parse("banka masrafı 25 lira", "tr-TR").subCategoryId)
        assertEquals("exp_transport_insurance_registration", VoiceExpenseParser.parse("kasko 4500 lira", "tr-TR").subCategoryId)
        assertEquals("exp_transport_loan_leasing", VoiceExpenseParser.parse("car loan 300 dollars", "en-US").subCategoryId)
        assertEquals("exp_finance_insurance", VoiceExpenseParser.parse("sigorta 900 lira", "tr-TR").subCategoryId)
    }

    // --- Sesle gelir ---

    @Test
    fun `maas cumlesi gelir olarak okunur`() {
        val r = VoiceExpenseParser.parse("maaş yattı 45000 lira", "tr-TR")
        assertEquals(true, r.isIncome)
        assertEquals("inc_salary", r.categoryId)
        assertEquals("inc_salary_primary_salary", r.subCategoryId)
        assertEquals("45000", r.amountText)
        assertEquals("TRY", r.currencyCode)
    }

    @Test
    fun `kira geliri gelir, kira gider`() {
        assertEquals("inc_rental", VoiceExpenseParser.parse("kira geliri 15000", "tr-TR").categoryId)
        val rent = VoiceExpenseParser.parse("kira 15000", "tr-TR")
        assertEquals(false, rent.isIncome)
        assertEquals("exp_housing_rent_mortgage", rent.subCategoryId)
    }

    @Test
    fun `gelir vergisi gider kalir`() {
        val r = VoiceExpenseParser.parse("gelir vergisi 2000 lira", "tr-TR")
        assertEquals(false, r.isIncome)
        assertEquals("exp_finance_taxes_fees", r.subCategoryId)
    }

    @Test
    fun `gelir kelimesi baska kelimenin basinda gelir sayilmaz`() {
        assertEquals(false, VoiceExpenseParser.parse("eve gelirken 30 lira ekmek", "tr-TR").isIncome)
    }

    @Test
    fun `diger dillerde gelir`() {
        assertEquals("inc_salary", VoiceExpenseParser.parse("got my salary 3200 dollars", "en-US").categoryId)
        assertEquals("inc_salary", VoiceExpenseParser.parse("Gehalt 2800 Euro", "de-DE").categoryId)
        assertEquals("inc_other", VoiceExpenseParser.parse("freelance income 500 euros", "en-GB").categoryId)
        assertEquals("inc_salary", VoiceExpenseParser.parse("給料 250000円", "ja-JP").categoryId)
    }

    @Test
    fun `cince kahve ve yuan`() {
        val r = VoiceExpenseParser.parse("咖啡35块", "zh-Hans")
        assertEquals("35", r.amountText)
        assertEquals("exp_dining_cafes", r.subCategoryId)
        assertEquals("CNY", r.currencyCode)
        assertEquals("咖啡", r.title)
    }

    @Test
    fun `geleneksel cince taksi ana para birimi tayvan dolari`() {
        val r = VoiceExpenseParser.parse("計程車 250 元", "zh-Hant", "TWD")
        assertEquals("250", r.amountText)
        assertEquals("exp_transport_taxi_rideshare", r.subCategoryId)
        assertEquals("TWD", r.currencyCode)
    }

    @Test
    fun `cince dolar yuan sayilmaz`() {
        assertEquals("USD", VoiceExpenseParser.parse("酒店 120 美元", "zh-Hans").currencyCode)
        assertEquals("JPY", VoiceExpenseParser.parse("电影 1800 日元", "zh-Hans").currencyCode)
    }

    @Test
    fun `cince maas gelirdir`() {
        val r = VoiceExpenseParser.parse("发工资 8000", "zh-Hans")
        assertEquals(true, r.isIncome)
        assertEquals("inc_salary", r.categoryId)
    }

    @Test
    fun `felemenkce boodschappen ve kurus`() {
        val r = VoiceExpenseParser.parse("boodschappen 42 euro en 50 cent", "nl-NL")
        assertEquals("42.50", r.amountText)
        assertEquals("exp_dining_groceries", r.subCategoryId)
        assertEquals("EUR", r.currencyCode)
    }

    @Test
    fun `felemenkce virgul ondaliktir`() {
        assertEquals("3.75", VoiceExpenseParser.parse("koffie 3,75", "nl-NL").amountText)
        assertEquals("exp_dining_cafes", VoiceExpenseParser.parse("koffie 3,75", "nl-NL").subCategoryId)
    }

    @Test
    fun `rupiah hindistan rupisi sanilmaz ve peso ana para birimine gore`() {
        assertEquals("IDR", VoiceExpenseParser.parse("makan 50000 rupiah", "en-US").currencyCode)
        assertEquals("CLP", VoiceExpenseParser.parse("taxi 8000 pesos", "es-CL", "CLP").currencyCode)
        assertEquals("MXN", VoiceExpenseParser.parse("taxi 80 pesos", "es-MX").currencyCode)
    }
}
