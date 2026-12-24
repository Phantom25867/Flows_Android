package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Fişten kategori + alt kategori tahmini ve açıklama alanına yazılan mağaza adı, uygulamanın 13 dilinde.
 * Kategori ürün satırlarından değil, mağaza adı / unvan / alt bilgiden gelmeli.
 */
class ReceiptOcrCategoryTest {

    private fun scan(languageTag: String, text: String) =
        ReceiptTextAnalyzer(Locale.forLanguageTag(languageTag)).analyze(text.trimIndent())

    private fun assertReceipt(
        languageTag: String,
        text: String,
        merchant: String,
        total: Double,
        currency: String,
        category: TransactionCategory,
        subCategoryId: String?
    ) {
        val result = scan(languageTag, text)
        assertEquals("$languageTag mağaza", merchant, result.merchantName)
        assertTrue("$languageTag mağaza okundu", result.merchantDetected)
        assertEquals("$languageTag toplam", total, result.totalAmount!!, 0.001)
        assertEquals("$languageTag para birimi", currency, result.currencyCode)
        assertEquals("$languageTag kategori", category, result.suggestedCategory)
        assertEquals("$languageTag alt kategori", subCategoryId, result.suggestedSubCategoryId)
    }

    @Test
    fun `tr - adresteki SOK kisaltmasi Sok Market sayilmaz`() {
        val result = scan(
            "tr-TR",
            """
            YILDIZ GIDA SAN. VE TİC. LTD. ŞTİ.
            ATATÜRK CAD. GÜL SOK. NO:5
            KADIKÖY / İSTANBUL
            TARİH: 24.12.2026 SAAT: 14:22
            FİŞ NO: 4101
            EKMEK          *15,00
            SÜT 1 LT       *42,50
            TOPKDV         *5,75
            TOPLAM         *57,50
            NAKİT          *60,00
            """
        )
        assertEquals("Yıldız Gıda", result.merchantName)
        assertNull(result.chainId)
        assertEquals(57.5, result.totalAmount!!, 0.001)
        assertEquals(TransactionCategory.DINING, result.suggestedCategory)
    }

    @Test
    fun `tr - Sok logo satiri ve FILE urunu`() {
        val sok = scan("tr-TR", "ŞOK\nGÜL SOK. NO:5\nFİLE TORBA *2,50\nEKMEK *15,00\nTOPLAM *17,50")
        assertEquals("Şok Market", sok.merchantName)
        assertEquals("sok", sok.chainId)
        assertEquals("exp_dining_groceries", sok.suggestedSubCategoryId)

        val file = scan("tr-TR", "KARDEŞLER MARKET\nFİLE TORBA *2,50\nEKMEK *15,00\nTOPLAM *17,50")
        assertEquals("Kardeşler Market", file.merchantName)
        assertNull(file.chainId)
        assertEquals("exp_dining_groceries", file.suggestedSubCategoryId)
    }

    @Test
    fun `tr - restoran eczane akaryakit`() {
        assertReceipt(
            "tr-TR",
            """
            LEZZET DURAĞI RESTORAN
            BAĞDAT CAD. NO:12
            TEL: 0216 555 11 22
            ADANA KEBAP     *320,00
            AYRAN           *40,00
            TOPKDV          *32,73
            TOPLAM          *360,00
            KREDİ KARTI     *360,00
            """,
            "Lezzet Durağı Restoran", 360.0, "TRY", TransactionCategory.DINING, "exp_dining_restaurants"
        )
        assertReceipt(
            "tr-TR",
            """
            ŞİFA ECZANESİ
            İNÖNÜ MAH. 12. SOK. NO:3
            PAROL 500 MG    *45,00
            TOPLAM          *45,00
            """,
            "Şifa Eczanesi", 45.0, "TRY", TransactionCategory.HEALTH, "exp_health_pharmacy_medicine"
        )
        assertReceipt(
            "tr-TR",
            """
            OPET
            ANKARA YOLU CAD. NO:1
            MOTORİN 40,12 LT X 42,90
            TOPLAM          *1.721,15
            """,
            "Opet", 1721.15, "TRY", TransactionCategory.TRANSPORT, "exp_transport_fuel_ev_charging"
        )
    }

    @Test
    fun `tr - kafe fisinde kahve urunu market sayilmaz ve market fisindeki kahve kafe sayilmaz`() {
        val market = scan("tr-TR", "HAKMAR\nTÜRK KAHVESİ 100G *89,90\nKAHVE KREMASI *45,00\nTOPLAM *134,90")
        assertEquals("exp_dining_groceries", market.suggestedSubCategoryId)
        val unknownShop = scan("tr-TR", "AYDIN TİCARET\nKAHVE *45,00\nTOPLAM *45,00")
        assertEquals(TransactionCategory.GENERAL, unknownShop.suggestedCategory)
        assertNull(unknownShop.suggestedSubCategoryId)
    }

    @Test
    fun `en - kafe ve adres satiri magaza adi olmaz`() {
        assertReceipt(
            "en-US",
            """
            Blue Bottle Coffee
            123 Market St, San Francisco
            Phone: (415) 555-0199
            Latte            5.50
            Croissant        4.25
            Subtotal         9.75
            Sales Tax        0.84
            Total           10.59
            VISA ****1234
            """,
            "Blue Bottle Coffee", 10.59, "USD", TransactionCategory.DINING, "exp_dining_cafes"
        )
        // Logo okunamadıysa ilk satır adrestir: mağaza adı yazılmaz.
        val noLogo = scan("en-US", "123 Market St\nSan Francisco CA 94105\nLatte 5.50\nTotal 5.50")
        assertTrue(!noLogo.merchantDetected || !noLogo.merchantName.contains("Market St"))
    }

    @Test
    fun `de - apotheke`() {
        assertReceipt(
            "de-DE",
            """
            Adler-Apotheke
            Hauptstraße 5, 10115 Berlin
            Ibuprofen 400     6,95
            Nasenspray        4,50
            SUMME EUR        11,45
            MwSt 19%          1,83
            EC-Karte         11,45
            """,
            "Adler-Apotheke", 11.45, "EUR", TransactionCategory.HEALTH, "exp_health_pharmacy_medicine"
        )
    }

    @Test
    fun `fr - boulangerie`() {
        assertReceipt(
            "fr-FR",
            """
            Boulangerie Dupont
            12 rue de la Paix 75002 Paris
            Baguette          1,20
            Croissant x2      2,60
            TOTAL TTC         3,80
            TVA 5,5%          0,20
            CB                3,80
            """,
            "Boulangerie Dupont", 3.80, "EUR", TransactionCategory.DINING, "exp_dining_cafes"
        )
    }

    @Test
    fun `es - mercadona`() {
        assertReceipt(
            "es-ES",
            """
            MERCADONA S.A.
            C/ Mayor 10, Madrid
            LECHE 0,95
            PAN 1,10
            TOTAL (€) 2,05
            TARJETA 2,05
            """,
            "Mercadona", 2.05, "EUR", TransactionCategory.DINING, "exp_dining_groceries"
        )
    }

    @Test
    fun `pt-BR - drogaria`() {
        assertReceipt(
            "pt-BR",
            """
            Drogaria São Paulo
            Av. Paulista 1000, São Paulo
            CNPJ 61.412.110/0001-55
            DIPIRONA 12,90
            TOTAL R$ 12,90
            CARTÃO 12,90
            """,
            "Drogaria São Paulo", 12.90, "BRL", TransactionCategory.HEALTH, "exp_health_pharmacy_medicine"
        )
    }

    @Test
    fun `it - ristorante`() {
        assertReceipt(
            "it-IT",
            """
            Ristorante Da Mario
            Via Roma 1 Milano
            COPERTO 2,00
            PIZZA MARGHERITA 8,00
            TOTALE COMPLESSIVO 10,00
            PAGAMENTO CONTANTE 10,00
            """,
            "Ristorante Da Mario", 10.0, "EUR", TransactionCategory.DINING, "exp_dining_restaurants"
        )
    }

    @Test
    fun `pl - orlen`() {
        assertReceipt(
            "pl-PL",
            """
            PKN ORLEN S.A.
            Stacja Paliw nr 123
            ul. Warszawska 1, Kraków
            NIP 774-00-01-454
            ON EFECTA 40,00 L x 6,49 259,60
            SUMA PLN 259,60
            KARTA 259,60
            """,
            "Orlen", 259.60, "PLN", TransactionCategory.TRANSPORT, "exp_transport_fuel_ev_charging"
        )
    }

    @Test
    fun `nl - albert heijn`() {
        assertReceipt(
            "nl-NL",
            """
            Albert Heijn
            Damrak 1 Amsterdam
            MELK 1,29
            BROOD 2,49
            TOTAAL 3,78
            PIN 3,78
            BTW 9% 0,31
            """,
            "Albert Heijn", 3.78, "EUR", TransactionCategory.DINING, "exp_dining_groceries"
        )
    }

    @Test
    fun `ja - konbini ve kanji adi`() {
        assertReceipt(
            "ja-JP",
            """
            ファミリーマート 渋谷店
            東京都渋谷区1-2-3
            おにぎり ¥150
            お茶 ¥140
            小計 ¥290
            消費税 ¥23
            合計 ¥313
            お預り ¥500
            お釣り ¥187
            """,
            "ファミリーマート 渋谷店", 313.0, "JPY", TransactionCategory.DINING, "exp_dining_groceries"
        )
    }

    @Test
    fun `ko - yakguk`() {
        assertReceipt(
            "ko-KR",
            """
            온누리약국
            서울시 강남구 테헤란로 1
            타이레놀 3,500
            합계 3,500원
            카드 3,500
            """,
            "온누리약국", 3500.0, "KRW", TransactionCategory.HEALTH, "exp_health_pharmacy_medicine"
        )
    }

    @Test
    fun `zh-Hans - restoran`() {
        assertReceipt(
            "zh-CN",
            """
            海底捞火锅
            北京市朝阳区建国路88号
            桌号: 12
            毛肚 ¥68.00
            虾滑 ¥48.00
            合计 ¥116.00
            微信支付 ¥116.00
            """,
            "海底捞火锅", 116.0, "CNY", TransactionCategory.DINING, "exp_dining_restaurants"
        )
    }

    @Test
    fun `zh-Hant - market`() {
        assertReceipt(
            "zh-TW",
            """
            7-ELEVEN 統一超商
            台北市信義路五段7號
            御飯糰 NT$35
            綠茶 NT$25
            總計 NT$60
            現金 NT$100
            找零 NT$40
            """,
            "7-Eleven", 60.0, "TWD", TransactionCategory.DINING, "exp_dining_groceries"
        )
    }

    @Test
    fun `tahmin edilen her alt kategori yerlesik ve kendi kategorisine ait`() {
        val seeder = File("src/main/java/com/gokhan/goflows/data/local/DefaultCategoriesSeeder.kt").readText()
        val seeded = mutableSetOf<String>()
        Regex("""CategorySeed\("(\w+)"[^)]*?listOf\((.*?)\)\)""", RegexOption.DOT_MATCHES_ALL).findAll(seeder).forEach { match ->
            val parent = match.groupValues[1]
            Regex(""""(\w+)" to """").findAll(match.groupValues[2]).forEach { seeded += "${parent}_${it.groupValues[1]}" }
        }
        assertTrue("yerleşik alt kategoriler okunamadı", seeded.size > 50)
        for (id in RECEIPT_GUESS_SUBCATEGORY_IDS) {
            assertTrue("$id yerleşik alt kategori değil", id in seeded)
        }
    }
}
