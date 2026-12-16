package com.gokhan.goflows.data.investments

import com.gokhan.goflows.data.currency.AppCountry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InvestmentsTest {
    private val now = 1_800_000_000_000L

    @Test
    fun `turkce sayi bicimi cozulur`() {
        assertEquals(6152.0, PriceParsers.parseTurkishNumber("6.152")!!, 0.0)
        assertEquals(3_071_850.0, PriceParsers.parseTurkishNumber("3.071.850")!!, 0.0)
        assertEquals(17_228.71, PriceParsers.parseTurkishNumber("17.228,71")!!, 0.001)
        assertEquals(67.49, PriceParsers.parseTurkishNumber("67,49")!!, 0.001)
        assertNull(PriceParsers.parseTurkishNumber(""))
    }

    @Test
    fun `altinkaynak yaniti alis ve satis ile cozulur`() {
        val raw = """[{"Alis":"6.152","Satis":"6.234","Kod":"GA","Aciklama":"Gram Altın ","GuncellenmeZamani":"13.12.2026 23:32:29"},
            {"Alis":"10.037","Satis":"10.320","Kod":"C","Aciklama":"Çeyrek"},
            {"Alis":"3.720,43","Satis":"3.720,43","Kod":"XAUUSD","Aciklama":"ONS"},
            {"Alis":"","Satis":"1","Kod":"BOZUK"}]"""
        val quotes = PriceParsers.altinkaynak(raw, now)
        assertEquals(6152.0, quotes.getValue("GA").price, 0.0)
        assertEquals(6234.0, quotes.getValue("GA").ask!!, 0.0)
        assertEquals("TRY", quotes.getValue("C").currency)
        assertEquals("USD", quotes.getValue("XAUUSD").currency)
        assertEquals(3720.43, quotes.getValue("XAUUSD").price, 0.001)
        assertTrue("BOZUK" !in quotes)
    }

    @Test
    fun `bozuk yanit bos sonuc verir`() {
        assertTrue(PriceParsers.altinkaynak("<html>", now).isEmpty())
        assertNull(PriceParsers.goldApi("{}", now))
        assertNull(PriceParsers.yahooChart("""{"chart":{"result":null}}""", now))
    }

    @Test
    fun `gold api istenen birimde ons fiyati verir`() {
        val quote = PriceParsers.goldApi("""{"currency":"EUR","price":3457.16,"symbol":"XAU"}""", now)!!
        assertEquals("EUR", quote.currency)
        assertEquals(3457.16, quote.price, 0.001)
    }

    @Test
    fun `coingecko tercih edilen birimi ve degisimi alir`() {
        val raw = """{"bitcoin":{"try":2453049,"try_24h_change":0.35,"usd":47938},"ethereum":{"usd":1475.86}}"""
        val quotes = PriceParsers.coinGeckoPrices(raw, listOf("TRY", "USD"), now)
        assertEquals("TRY", quotes.getValue("bitcoin").currency)
        assertEquals(0.35, quotes.getValue("bitcoin").changePercent!!, 0.0001)
        assertEquals("USD", quotes.getValue("ethereum").currency)
    }

    @Test
    fun `yahoo grafik yaniti ve londra penisi cozulur`() {
        val ist = PriceParsers.yahooChart(
            """{"chart":{"result":[{"meta":{"currency":"TRY","symbol":"THYAO.IS","regularMarketPrice":334.0,"chartPreviousClose":330.0,"regularMarketTime":1797001793}}]}}""",
            now
        )!!
        assertEquals("TRY", ist.currency)
        assertEquals(334.0, ist.price, 0.0)
        assertEquals(1.2121, ist.changePercent!!, 0.001)

        val lon = PriceParsers.yahooChart(
            """{"chart":{"result":[{"meta":{"currency":"GBp","regularMarketPrice":115.5,"regularMarketChangePercent":3.68}}]}}""",
            now
        )!!
        assertEquals("GBP", lon.currency)
        assertEquals(1.155, lon.price, 0.0001)
        assertEquals(3.68, lon.changePercent!!, 0.0001)
    }

    @Test
    fun `yahoo aramasi yalniz menkul kiymetleri dondurur`() {
        val raw = """{"quotes":[
            {"symbol":"THYAO.IS","shortname":"TURK HAVA YOLLARI","exchange":"IST","quoteType":"EQUITY"},
            {"symbol":"TRY=X","shortname":"USD/TRY","quoteType":"CURRENCY"},
            {"symbol":"TKHVY","shortname":"Turk Hava Yollari AO","exchange":"PNK","quoteType":"EQUITY"}]}"""
        val results = PriceParsers.yahooSearch(raw)
        assertEquals(listOf("THYAO.IS", "TKHVY"), results.map { it.symbol })
    }

    @Test
    fun `arama ulkenin borsasini one alir`() {
        val symbols = listOf("TU5A.F", "TKHVY", "THYAO.IS")
        assertEquals("THYAO.IS", StockMarkets.rankForCountry(symbols, AppCountry.TURKEY) { it }.first())
        assertEquals("TKHVY", StockMarkets.rankForCountry(symbols, AppCountry.USA) { it }.first())
        assertEquals("TU5A.F", StockMarkets.rankForCountry(symbols, AppCountry.GERMANY) { it }.first())
    }

    @Test
    fun `ortalama maliyet ve gerceklesen kar hesaplanir`() {
        val position = Position.of(
            listOf(
                TradeInfo(TradeSide.BUY, 10.0, 100.0, 1),
                TradeInfo(TradeSide.BUY, 10.0, 200.0, 2),
                TradeInfo(TradeSide.SELL, 5.0, 300.0, 3)
            )
        )
        assertEquals(15.0, position.quantity, 1e-9)
        assertEquals(150.0, position.averageCost, 1e-9)
        assertEquals(750.0, position.realizedProfit, 1e-9)
        assertEquals(750.0, position.unrealizedProfit(200.0), 1e-9)
        assertEquals(33.333, position.unrealizedPercent(200.0)!!, 0.001)
    }

    @Test
    fun `eldekinden fazla satis miktari sinirlanir ve pozisyon kapanir`() {
        val position = Position.of(
            listOf(
                TradeInfo(TradeSide.BUY, 0.1, 50.0, 1),
                TradeInfo(TradeSide.BUY, 0.2, 50.0, 2),
                TradeInfo(TradeSide.SELL, 0.3, 60.0, 3),
                TradeInfo(TradeSide.SELL, 1.0, 60.0, 4)
            )
        )
        assertEquals(0.0, position.quantity, 0.0)
        assertEquals(3.0, position.realizedProfit, 1e-9)
        assertNull(position.unrealizedPercent(70.0))
    }

    @Test
    fun `hedef pazarlarda turkiyeye ozel altin urunu cikmaz ve yerel borsa one alinir`() {
        listOf(AppCountry.BRAZIL, AppCountry.POLAND, AppCountry.UK, AppCountry.USA).forEach { country ->
            assertTrue(MetalCatalog.forCountry(country).all { it.source == PriceSource.GOLD_API })
        }
        assertEquals(listOf(".SA"), StockMarkets.suffixesFor(AppCountry.BRAZIL))
        assertEquals(listOf(".WA"), StockMarkets.suffixesFor(AppCountry.POLAND))
        assertEquals(listOf(".L"), StockMarkets.suffixesFor(AppCountry.UK))
        assertEquals(listOf(".IS"), StockMarkets.suffixesFor(AppCountry.TURKEY))
        val symbols = listOf("PETR4.SA", "PKO.WA", "VOD.L", "AAPL")
        assertEquals("PETR4.SA", StockMarkets.rankForCountry(symbols, AppCountry.BRAZIL) { it }.first())
        assertEquals("PKO.WA", StockMarkets.rankForCountry(symbols, AppCountry.POLAND) { it }.first())
        assertEquals("VOD.L", StockMarkets.rankForCountry(symbols, AppCountry.UK) { it }.first())
        assertEquals("AAPL", StockMarkets.rankForCountry(symbols, AppCountry.USA) { it }.first())
    }

    @Test
    fun `altin katalogu ulkeye gore degisir`() {
        val turkey = MetalCatalog.forCountry(AppCountry.TURKEY)
        assertTrue(turkey.any { it.code == "C" && it.source == PriceSource.ALTINKAYNAK })
        val germany = MetalCatalog.forCountry(AppCountry.GERMANY)
        assertTrue(germany.all { it.source == PriceSource.GOLD_API })
        val gram = germany.first { it.id == "xau_gram" }
        assertEquals(1.0, 31.1034768 * gram.perUnitFactor, 1e-9)
    }

    @Test
    fun `onbellek gidis donus korunur`() {
        val quotes = mapOf("YAHOO:AAPL" to Quote(338.65, "USD", now, 1.2), "ALTINKAYNAK:C" to Quote(10037.0, "TRY", now, ask = 10320.0))
        assertEquals(quotes, PriceParsers.decodeCache(PriceParsers.encodeCache(quotes)))
    }

    @Test
    fun `katalog urunu kaynak koduna ve carpana cevrilir`() {
        val quarter = InvestmentValuation.priceKey(PriceSource.ALTINKAYNAK, "tr_quarter")
        assertEquals(PriceKey(PriceSource.ALTINKAYNAK, "C", 1.0), quarter)
        val stock = InvestmentValuation.priceKey(PriceSource.YAHOO, "AAPL")
        assertEquals(PriceKey(PriceSource.YAHOO, "AAPL", 1.0), stock)
    }

    @Test
    fun `birim fiyat kur ve carpanla hesaplanir`() {
        val ounce = Quote(3110.34768, "USD", now)
        val convert: (Double, String, String) -> Double? = { amount, from, to ->
            when {
                from == to -> amount
                from == "USD" && to == "TRY" -> amount * 40.0
                else -> null
            }
        }
        val gram = InvestmentValuation.unitPrice(ounce, 1.0 / MetalCatalog.GRAMS_PER_TROY_OUNCE, "TRY", convert = convert)!!
        assertEquals(4000.0, gram, 1e-6)
        assertNull(InvestmentValuation.unitPrice(ounce, 1.0, "EUR", convert = convert))
        val coin = Quote(10037.0, "TRY", now, ask = 10320.0)
        assertEquals(10320.0, InvestmentValuation.unitPrice(coin, 1.0, "TRY", useAsk = true, convert = convert)!!, 0.0)
    }
}
