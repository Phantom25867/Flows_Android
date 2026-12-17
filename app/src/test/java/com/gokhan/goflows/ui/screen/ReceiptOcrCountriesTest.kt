package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/**
 * Uygulamanın desteklediği her ülkeden (AppCountry) gerçekçi fiş ve fatura metinleri: market adı,
 * toplam ve para birimi doğru bulunmalı. Metinler ML Kit / Vision çıktısına benzer satırlardır;
 * ayrıştırıcıya ülke tercihinin yerel ayarı verilir (ReceiptOcrManager'daki gibi).
 */
class ReceiptOcrCountriesTest {

    private fun scan(localeTag: String, text: String): ReceiptScanResult =
        ReceiptTextAnalyzer(Locale.forLanguageTag(localeTag)).analyze(text.trimIndent())

    private fun check(
        localeTag: String,
        text: String,
        merchant: String,
        total: Double,
        currency: String
    ): ReceiptScanResult {
        val result = scan(localeTag, text)
        assertEquals("$localeTag market adı", merchant, result.merchantName)
        assertEquals("$localeTag toplam", total, result.totalAmount ?: Double.NaN, 0.001)
        assertEquals("$localeTag para birimi", currency, result.currencyCode)
        return result
    }

    // -------------------------------------------------------------------------
    // Türkiye
    // -------------------------------------------------------------------------

    @Test
    fun `TR e-arsiv faturada odenecek tutar secilir`() {
        check(
            "tr-TR",
            """
            TEKNOSA İÇ VE DIŞ TİCARET A.Ş.
            e-Arşiv Fatura
            Fatura No: TKS2026000012345
            Tarih: 12.12.2026
            KULAKLIK 1 AD 1.045,00
            Mal Hizmet Toplam Tutarı 1.045,00
            Hesaplanan KDV %20 209,00
            Vergiler Dahil Toplam Tutar 1.254,00
            Ödenecek Tutar 1.254,00 TL
            """,
            "Teknosa İç Dış Ticaret", 1254.0, "TRY"
        ).also { assertEquals(209.0, it.taxAmount, 0.001) }
    }

    // -------------------------------------------------------------------------
    // İngilizce konuşulan ülkeler
    // -------------------------------------------------------------------------

    @Test
    fun `US market fisi`() {
        check(
            "en-US",
            """
            TRADER JOE'S
            2001 Point West Way
            Sacramento CA 95815
            BANANAS 0.99
            MILK WHOLE GAL 3.49
            EGGS LARGE DOZEN 2.99
            SUBTOTAL $7.47
            TAX 0.00
            TOTAL $7.47
            VISA $7.47
            CHANGE $0.00
            """,
            "Trader Joe's", 7.47, "USD"
        )
    }

    @Test
    fun `US faturada amount due secilir`() {
        check(
            "en-US",
            """
            ACME WEB SERVICES LLC
            INVOICE
            Invoice # INV-20931
            Invoice Date: 12/01/2026
            Web hosting (Dec) 1 x 49.00 49.00
            Domain renewal 1 x 1,015.00 1,015.00
            Subtotal 1,064.00
            Sales Tax (8.25%) 87.78
            Total 1,151.78
            Amount Due USD 1,151.78
            """,
            "Acme Web Services", 1151.78, "USD"
        )
    }

    @Test
    fun `GB market fisi`() {
        check(
            "en-GB",
            """
            TESCO
            Superstore
            Tel: 0345 677 9000
            VAT No: GB 220 4302 31
            WARBURTONS BREAD £1.35
            SEMI SKIMMED MILK 4PT £1.65
            BANANAS LOOSE £0.78
            TOTAL £3.78
            VISA DEBIT £3.78
            CHANGE DUE £0.00
            """,
            "Tesco", 3.78, "GBP"
        )
    }

    @Test
    fun `GB faturada invoice total secilir`() {
        check(
            "en-GB",
            """
            Northwind Consulting Ltd
            INVOICE
            Invoice No: 1042
            Date: 03/12/2026
            Consulting services 10 hrs 850.00
            Net total 850.00
            VAT 20% 170.00
            Invoice total £1,020.00
            """,
            "Northwind Consulting", 1020.0, "GBP"
        )
    }

    @Test
    fun `IE market fisi`() {
        check(
            "en-IE",
            """
            DUNNES STORES
            Cornelscourt Dublin 18
            VAT Reg No IE 4567890K
            BRENNANS BREAD €2.10
            AVONMORE MILK 2L €2.49
            TOTAL €4.59
            CARD €4.59
            """,
            "Dunnes Stores", 4.59, "EUR"
        )
    }

    @Test
    fun `CA market fisi dolar isareti CAD olur`() {
        check(
            "en-CA",
            """
            LOBLAWS
            Store 1234 Toronto
            MILK 2% 4L 6.49
            BREAD 3.29
            PAPER TOWELS 5.99 H
            SUBTOTAL 15.77
            HST 13% 0.78
            TOTAL $16.55
            DEBIT $16.55
            """,
            "Loblaws", 16.55, "CAD"
        )
    }

    @Test
    fun `AU market fisi GST dahil satiri toplam sayilmaz`() {
        check(
            "en-AU",
            """
            WOOLWORTHS
            ABN 88 000 014 675
            Bread 3.50
            Milk 2L 3.10
            Chocolate # 5.00
            SUBTOTAL 11.60
            TOTAL $11.60
            EFTPOS $11.60
            GST included in total $0.45
            """,
            "Woolworths", 11.60, "AUD"
        )
    }

    @Test
    fun `NZ market fisi Tip Top urun adi toplam sanilmaz`() {
        val result = check(
            "en-NZ",
            """
            PAK'nSAVE
            Albany Auckland
            GST No: 123-456-789
            Anchor Milk 2L 4.39
            Tip Top Bread 3.50
            Total $7.89
            EFTPOS $7.89
            GST content $1.03
            """,
            "PAK'nSAVE", 7.89, "NZD"
        )
        assertEquals(listOf(4.39, 3.50), result.items.map { it.amount })
    }

    @Test
    fun `SG market fisi`() {
        check(
            "en-SG",
            """
            NTUC FairPrice Co-operative Ltd
            GST Reg No: M2-0002004-1
            MILO 1.5KG 22.50
            EGGS 10S 3.95
            SUBTOTAL 26.45
            TOTAL S$26.45
            NETS 26.45
            GST 9% INCL 2.18
            """,
            "FairPrice", 26.45, "SGD"
        )
    }

    @Test
    fun `IN market fisi Rs ve CGST SGST`() {
        check(
            "en-IN",
            """
            DMart
            Avenue Supermarts Ltd
            GSTIN: 27AACCA8432H1Z2
            TOOR DAL 1KG 145.00
            BASMATI RICE 5KG 520.00
            Total Qty: 2
            CGST @2.5% 15.83
            SGST @2.5% 15.83
            GRAND TOTAL Rs. 665.00
            UPI 665.00
            """,
            "DMart", 665.0, "INR"
        )
    }

    @Test
    fun `IN faturada lakh basamaklamasi`() {
        check(
            "en-IN",
            """
            Sharma Electronics Pvt Ltd
            TAX INVOICE
            GSTIN: 07ABCDE1234F1Z5
            Laptop 1 x 1,00,000.00
            Taxable Value 1,00,000.00
            CGST 9% 9,000.00
            SGST 9% 9,000.00
            Total Amount Payable ₹1,18,000.00
            """,
            "Sharma Electronics", 118000.0, "INR"
        )
    }

    @Test
    fun `ZA market fisi R oneki`() {
        check(
            "en-ZA",
            """
            PICK n PAY
            Pick n Pay Retailers (Pty) Ltd
            VAT No: 4370101592
            FULL CREAM MILK 2L R32.99
            WHITE BREAD R18.99
            TOTAL R51.98
            CARD R51.98
            VAT 15% INCL R6.78
            CHANGE R0.00
            """,
            "Pick n Pay", 51.98, "ZAR"
        )
    }

    // -------------------------------------------------------------------------
    // Almanca konuşulan ülkeler
    // -------------------------------------------------------------------------

    @Test
    fun `DE market fisi verilen nakit ve para ustu toplam sayilmaz`() {
        check(
            "de-DE",
            """
            REWE Markt GmbH
            Hauptstr. 12
            10115 Berlin
            UID Nr.: DE812706034
            BIO VOLLMILCH 1,19 B
            BROT 2,49 B
            PFAND 0,25 A
            SUMME EUR 3,93
            Geg. Bar EUR 5,00
            Rückgeld EUR 1,07
            B= 7,0% 3,44 0,24 3,68
            """,
            "REWE", 3.93, "EUR"
        )
    }

    @Test
    fun `DE faturada Rechnungsbetrag secilir`() {
        check(
            "de-DE",
            """
            Stadtwerke Musterstadt GmbH
            Rechnung
            Rechnungsnummer: 2026-118833
            Rechnungsdatum: 01.12.2026
            Strom Grundpreis 12,50
            Arbeitspreis 245 kWh 1.078,40
            Nettobetrag 1.090,90
            zzgl. 19% MwSt. 207,27
            Rechnungsbetrag 1.298,17 EUR
            """,
            "Stadtwerke Musterstadt", 1298.17, "EUR"
        )
    }

    @Test
    fun `AT market fisi`() {
        check(
            "de-AT",
            """
            BILLA AG
            Filiale 1234 Wien
            UID: ATU12345678
            Milch 1,29
            Semmel 4 x 0,35 1,40
            SUMME EUR 2,69
            BAR EUR 10,00
            RÜCKGELD EUR 7,31
            """,
            "Billa", 2.69, "EUR"
        )
    }

    @Test
    fun `CH market fisi kesme isaretli binlik`() {
        check(
            "de-CH",
            """
            Coop City Basel
            Kaffeemaschine 1'199.00
            Gipfeli 3 x 1.20 3.60
            Total CHF 1'202.60
            TWINT 1'202.60
            MWST 8.1% 90.06
            """,
            "Coop", 1202.60, "CHF"
        )
    }

    @Test
    fun `CH Migros fisi Turk Migros zincirine yazilmaz`() {
        val result = check(
            "de-CH",
            """
            MIGROS
            Genossenschaft Migros Zürich
            MWST-Nr. CHE-105.830.084 MWST
            M-Budget Milch 1L 1.40
            Brot 2.95
            Total CHF 4.35
            Karte 4.35
            """,
            "Migros", 4.35, "CHF"
        )
        assertNull(result.chainId)
    }

    @Test
    fun `CH faturada tipografik kesme isareti`() {
        check(
            "de-CH",
            """
            Muster Treuhand AG
            Rechnung Nr. 2026-77
            Buchhaltung 2026 1’400.00
            MWST 8.1% 113.40
            Rechnungsbetrag CHF 1’513.40
            """,
            "Muster Treuhand", 1513.40, "CHF"
        )
    }

    // -------------------------------------------------------------------------
    // Fransızca ve Felemenkçe
    // -------------------------------------------------------------------------

    @Test
    fun `FR market fisi total a payer ve SIRET`() {
        check(
            "fr-FR",
            """
            E.LECLERC
            HYPERMARCHE
            SIRET 123 456 789 00012
            LAIT DEMI ECREME 1,15
            BAGUETTE 0,95
            TOTAL À PAYER 2,10 €
            CB 2,10 €
            TVA 5,50% 0,11
            """,
            "E.Leclerc", 2.10, "EUR"
        )
    }

    @Test
    fun `FR faturada bosluklu binlik ve net a payer`() {
        check(
            "fr-FR",
            """
            SARL DUPONT RENOVATION
            FACTURE N° F2026-045
            Date : 05/12/2026
            Peinture salon 1 040,00
            Total HT 1 040,00
            TVA 20 % 208,00
            Montant TTC 1 248,00
            Net à payer 1 248,00 €
            """,
            "Dupont Renovation", 1248.0, "EUR"
        )
    }

    @Test
    fun `BE market fisi Bancontact ve TVA numarasi`() {
        check(
            "fr-BE",
            """
            DELHAIZE
            Rue Royale 120 Bruxelles
            TVA BE 0402.206.045
            PAIN GRIS 2,79
            LAIT 1L 1,09
            TOTAL 3,88
            BANCONTACT 3,88
            """,
            "Delhaize", 3.88, "EUR"
        )
    }

    @Test
    fun `NL market fisi TOTAAL PIN BTW`() {
        check(
            "nl-NL",
            """
            Albert Heijn
            AH 1234 Amsterdam
            HALFVOLLE MELK 1,19
            BRUIN BROOD 2,39
            SUBTOTAAL 3,58
            TOTAAL 3,58
            PIN 3,58
            BTW 9% 3,28 0,30
            """,
            "Albert Heijn", 3.58, "EUR"
        )
    }

    @Test
    fun `NL faturada totaal te betalen`() {
        check(
            "nl-NL",
            """
            Bakkerij de Vries B.V.
            Factuur
            Factuurnummer: 2026-118
            Taarten levering 100,00
            Totaal excl. BTW 100,00
            BTW 21% 21,00
            Totaal te betalen € 121,00
            """,
            "Bakkerij De Vries", 121.0, "EUR"
        ).also { assertEquals(21.0, it.taxAmount, 0.001) }
    }

    // -------------------------------------------------------------------------
    // Güney Avrupa ve Latin Amerika
    // -------------------------------------------------------------------------

    @Test
    fun `IT faturada totale fattura`() {
        check(
            "it-IT",
            """
            Idraulica Bianchi S.r.l.
            FATTURA N. 45/2026
            Partita IVA 01234567890
            Riparazione caldaia 1.000,00
            Imponibile 1.000,00
            IVA 22% 220,00
            Totale fattura 1.220,00
            """,
            "Idraulica Bianchi", 1220.0, "EUR"
        )
    }

    @Test
    fun `ES Mercadona fisi`() {
        check(
            "es-ES",
            """
            MERCADONA, S.A. A-46103834
            C/ Mayor 1 Valencia
            FACTURA SIMPLIFICADA: 2345-012-123456
            LECHE ENTERA 0,89
            PAN 1,20
            TOTAL (€) 2,09
            TARJETA BANCARIA 2,09
            IVA BASE IMPONIBLE (€) CUOTA (€)
            4% 2,01 0,08
            """,
            "Mercadona", 2.09, "EUR"
        )
    }

    @Test
    fun `ES faturada importe total`() {
        check(
            "es-ES",
            """
            Reformas García S.L.
            Factura n.º 2026/118
            Pintura salón 1.000,00
            Base imponible 1.000,00
            IVA 21% 210,00
            Importe total 1.210,00 €
            """,
            "Reformas García", 1210.0, "EUR"
        )
    }

    @Test
    fun `PT market fisi`() {
        check(
            "pt-PT",
            """
            PINGO DOCE
            NIF 500829993
            LEITE MEIO GORDO 0,79
            PAO DE FORMA 1,50
            TOTAL A PAGAR 2,29
            MULTIBANCO 2,29
            IVA 6% 0,13
            """,
            "Pingo Doce", 2.29, "EUR"
        )
    }

    @Test
    fun `BR market fisi`() {
        check(
            "pt-BR",
            """
            SUPERMERCADO BOA VISTA LTDA
            CNPJ 12.345.678/0001-90
            ARROZ 5KG 27,90
            FEIJAO 1KG 8,49
            VALOR TOTAL R$ 36,39
            DINHEIRO 50,00
            TROCO 13,61
            """,
            "Supermercado Boa Vista", 36.39, "BRL"
        )
    }

    @Test
    fun `MX OXXO fisi dolar isareti MXN olur`() {
        check(
            "es-MX",
            """
            OXXO
            CADENA COMERCIAL OXXO SA DE CV
            RFC CCO8605231N4
            COCA COLA 600ML $18.00
            SABRITAS $17.50
            TOTAL $35.50
            EFECTIVO $50.00
            CAMBIO $14.50
            IVA INCLUIDO $4.90
            """,
            "OXXO", 35.50, "MXN"
        )
    }

    // -------------------------------------------------------------------------
    // Orta ve Doğu Avrupa
    // -------------------------------------------------------------------------

    @Test
    fun `PL faturada bosluklu binlik ve do zaplaty`() {
        check(
            "pl-PL",
            """
            Usługi Remontowe Nowak Sp. z o.o.
            Faktura VAT nr FV/12/2026
            NIP 525-000-00-00
            Malowanie 1 000,00
            Wartość netto 1 000,00
            VAT 23% 230,00
            Razem do zapłaty 1 230,00 zł
            """,
            "Usługi Remontowe Nowak", 1230.0, "PLN"
        ).also { assertEquals(230.0, it.taxAmount, 0.001) }
    }

    @Test
    fun `CZ market fisi CELKEM ve Kc`() {
        check(
            "cs-CZ",
            """
            Albert Česká republika, s.r.o.
            IČO: 44012373 DIČ: CZ44012373
            ROHLÍK 4 x 2,90 11,60
            MLÉKO 1L 24,90
            CELKEM 36,50 Kč
            Platba kartou 36,50
            DPH 12% 3,91
            """,
            "Albert", 36.50, "CZK"
        ).also { assertEquals(listOf("ROHLÍK", "MLÉKO"), it.items.map { item -> item.name }) }
    }

    @Test
    fun `CZ faturada celkem k uhrade dar bosluk`() {
        check(
            "cs-CZ",
            """
            Novák Stavby s.r.o.
            Faktura - daňový doklad
            Oprava střechy 10 000,00
            Základ daně 10 000,00
            DPH 21 % 2 100,00
            Celkem k úhradě 12${'\u202F'}100,00 Kč
            """,
            "Novák Stavby", 12100.0, "CZK"
        )
    }

    @Test
    fun `HU market fisi forint ondaliksiz`() {
        check(
            "hu-HU",
            """
            SPAR Magyarország Kft.
            1234 Budapest, Fő utca 1.
            Adószám: 10485824-2-44
            TEJ 2,8% 1L 389 Ft
            FÉLBARNA KENYÉR 549 Ft
            RÉSZÖSSZESEN 938
            ÖSSZESEN: 938 Ft
            BANKKÁRTYA 938 Ft
            AFA B 27% 199
            """,
            "Spar", 938.0, "HUF"
        )
    }

    @Test
    fun `HU faturada fizetendo`() {
        check(
            "hu-HU",
            """
            Kovács és Társa Bt.
            Számla
            Számla sorszáma: 2026/0042
            Tanácsadás 10 000 Ft
            Nettó összesen 10 000 Ft
            ÁFA 27% 2 700 Ft
            Fizetendő: 12 700 Ft
            """,
            "Kovács És Társa", 12700.0, "HUF"
        )
    }

    @Test
    fun `RO market fisi TOTAL ve LEI`() {
        check(
            "ro-RO",
            """
            MEGA IMAGE SRL
            CIF: RO6719278
            LAPTE 1,5% 1L 7,49 B
            PAINE 3,99 A
            SUBTOTAL 11,48
            TOTAL 11,48 LEI
            CARD 11,48
            TOTAL TVA 1,13
            REST 0,00
            """,
            "Mega Image", 11.48, "RON"
        )
    }

    @Test
    fun `RO faturada total de plata`() {
        check(
            "ro-RO",
            """
            Construct Instal SRL
            Factură fiscală nr. 118
            CUI: RO12345678
            Manoperă 1.000,00
            Total fără TVA 1.000,00
            TVA 19% 190,00
            Total de plată 1.190,00 lei
            """,
            "Construct Instal", 1190.0, "RON"
        )
    }

    @Test
    fun `GR market fisi Yunan alfabesi`() {
        check(
            "el-GR",
            """
            ΑΒ ΒΑΣΙΛΟΠΟΥΛΟΣ Α.Ε.
            ΑΦΜ 094025817
            ΓΑΛΑ 1L 1,45
            ΨΩΜΙ 1,20
            ΜΕΡΙΚΟ ΣΥΝΟΛΟ 2,65
            ΣΥΝΟΛΟ 2,65
            ΜΕΤΡΗΤΑ 5,00
            ΡΕΣΤΑ 2,35
            ΦΠΑ 13% 0,30
            """,
            "AB Vassilopoulos", 2.65, "EUR"
        )
    }

    @Test
    fun `GR faturada Latin harfli fis yazimi`() {
        check(
            "el-GR",
            """
            SKLAVENITIS
            AFM 800764388
            GALA 1L 1,45
            PSOMI 1,20
            SYNOLO 2,65 EUR
            KARTA 2,65
            FPA 13% 0,30
            """,
            "Sklavenitis", 2.65, "EUR"
        )
    }

    // -------------------------------------------------------------------------
    // İskandinavya ve Finlandiya
    // -------------------------------------------------------------------------

    @Test
    fun `SE market fisi kr isveç kronu olur`() {
        check(
            "sv-SE",
            """
            ICA Supermarket Hornstull
            Org.nr 556123-4567
            MJÖLK 1,5L 18,95
            BRÖD 32,50
            Totalt 51,45 kr
            Kort 51,45
            Moms% Moms Netto Brutto
            12,00 5,51 45,94 51,45
            """,
            "ICA", 51.45, "SEK"
        )
    }

    @Test
    fun `SE faturada att betala ve bosluklu binlik`() {
        check(
            "sv-SE",
            """
            Byggfirma Lind AB
            Faktura
            Fakturanummer 1188
            Snickeriarbete 1 000,00
            Summa exkl. moms 1 000,00
            Moms 25% 250,00
            Att betala 1 250,00 kr
            """,
            "Byggfirma Lind", 1250.0, "SEK"
        ).also { assertEquals(250.0, it.taxAmount, 0.001) }
    }

    @Test
    fun `NO market fisi kr norveç kronu olur`() {
        check(
            "nb-NO",
            """
            REMA 1000
            Org.nr NO 912 345 678 MVA
            LETTMELK 1L 21,90
            GROVBRØD 34,90
            TOTALT 56,80 kr
            BANKKORT 56,80
            MVA 15% 7,41
            """,
            "Rema 1000", 56.80, "NOK"
        )
    }

    @Test
    fun `NO faturada a betale`() {
        check(
            "nb-NO",
            """
            Rørlegger Hansen AS
            Faktura nr 2026-55
            Arbeid 4 timer 3 200,00
            MVA 25% 800,00
            Å betale kr 4 000,00
            """,
            "Rørlegger Hansen", 4000.0, "NOK"
        )
    }

    @Test
    fun `DK market fisi I ALT ve Dankort`() {
        check(
            "da-DK",
            """
            NETTO
            Salling Group A/S
            CVR 35954716
            MINIMÆLK 1L 10,95
            RUGBRØD 18,00
            I ALT 28,95 kr.
            DANKORT 28,95
            HERAF MOMS 5,79
            """,
            "Netto", 28.95, "DKK"
        )
    }

    @Test
    fun `DK faturada at betale`() {
        check(
            "da-DK",
            """
            Tømrer Jensen ApS
            Faktura 2026-12
            Tømrerarbejde 1.000,00
            Subtotal 1.000,00
            Moms 25% 250,00
            At betale 1.250,00 kr.
            """,
            "Tømrer Jensen", 1250.0, "DKK"
        )
    }

    @Test
    fun `FI market fisi YHTEENSA ve ALV`() {
        check(
            "fi-FI",
            """
            Prisma Kannelmäki
            Y-tunnus 1234567-8
            MAITO 1L 1,09
            RUISLEIPÄ 2,49
            YHTEENSÄ 3,58
            PANKKIKORTTI 3,58
            ALV 14% 0,44
            """,
            "Prisma", 3.58, "EUR"
        )
    }

    @Test
    fun `FI faturada maksettava`() {
        check(
            "fi-FI",
            """
            Sähkö Virtanen Oy
            Lasku 2026-88
            Asennustyö 1 000,00
            Veroton yhteensä 1 000,00
            ALV 25,5% 255,00
            Maksettava yhteensä 1 255,00 €
            """,
            "Sähkö Virtanen", 1255.0, "EUR"
        )
    }

    // -------------------------------------------------------------------------
    // Doğu Asya
    // -------------------------------------------------------------------------

    @Test
    fun `JP konbini fisi`() {
        check(
            "ja-JP",
            """
            セブン-イレブン
            渋谷駅前店
            東京都渋谷区道玄坂1-2-3
            登録番号 T1234567890123
            おにぎり ¥150
            お茶 ¥140
            小計 ¥290
            (8%対象 ¥290)
            内消費税等 ¥21
            合計 ¥290
            お預り ¥500
            お釣り ¥210
            """,
            "セブン-イレブン", 290.0, "JPY"
        )
    }

    @Test
    fun `JP faturada ご請求金額`() {
        check(
            "ja-JP",
            """
            株式会社サンプル商事
            請求書
            コンサルティング費用 ¥110,000
            小計 ¥110,000
            消費税(10%) ¥11,000
            ご請求金額 ¥121,000
            """,
            "サンプル商事", 121000.0, "JPY"
        )
    }

    @Test
    fun `KR market fisi`() {
        check(
            "ko-KR",
            """
            GS25 역삼점
            사업자번호 123-45-67890
            삼각김밥 1,500원
            바나나우유 1,700원
            과세물품가액 2,909
            부가세 291
            합계 3,200원
            카드 3,200원
            """,
            "GS25", 3200.0, "KRW"
        )
    }

    @Test
    fun `KR faturada 청구금액`() {
        check(
            "ko-KR",
            """
            (주)한빛소프트웨어
            거래명세서
            유지보수 50,000
            공급가액 50,000
            부가세 5,000
            청구금액 55,000원
            """,
            "한빛소프트웨어", 55000.0, "KRW"
        )
    }

    @Test
    fun `CN market fisi 合计 ve 找零`() {
        check(
            "zh-CN",
            """
            永辉超市
            福州市鼓楼区五四路1号
            收银员: 1023
            可口可乐 500ml 3.50
            面包 6.80
            合计: 10.30
            应收: 10.30
            实收: 20.00
            找零: 9.70
            """,
            "永辉超市", 10.30, "CNY"
        )
    }

    @Test
    fun `CN faturada 应付金额 ve 元`() {
        check(
            "zh-CN",
            """
            上海星辰科技有限公司
            增值税普通发票
            技术服务费 1,000.00
            税额 60.00
            价税合计 1,060.00
            应付金额 1,060.00元
            """,
            "上海星辰科技", 1060.0, "CNY"
        )
    }

    @Test
    fun `HK market fisi HK dolari`() {
        check(
            "zh-HK",
            """
            惠康 Wellcome
            旺角分店
            維他奶 250ml 6.20
            出前一丁 15.90
            總計 TOTAL HK$22.10
            八達通 OCTOPUS 22.10
            """,
            "Wellcome", 22.10, "HKD"
        )
    }

    @Test
    fun `TW market fisi ondaliksiz`() {
        check(
            "zh-TW",
            """
            全聯福利中心
            統一編號: 12345678
            鮮乳 936ml 85
            吐司 45
            總計 130
            現金 200
            找零 70
            """,
            "全聯福利中心", 130.0, "TWD"
        )
    }

    // -------------------------------------------------------------------------
    // Azerbaycan
    // -------------------------------------------------------------------------

    @Test
    fun `AZ market fisi CEMI ve AZN`() {
        check(
            "az-AZ",
            """
            BRAVO SUPERMARKET
            VÖEN: 1234567891
            Süd 1L 2.10
            Çörək 0.70
            CƏMİ 2.80 AZN
            Nağd 5.00
            Qalıq 2.20
            ƏDV 18% 0.43
            """,
            "Bravo", 2.80, "AZN"
        )
    }

    @Test
    fun `AZ faturada odenilecek mebleg manat isareti`() {
        check(
            "az-AZ",
            """
            Araz Logistika MMC
            Hesab-faktura № 118
            Daşıma xidməti 1 000.00
            ƏDV 18% 180.00
            Ödəniləcək məbləğ 1 180.00 ₼
            """,
            "Araz Logistika", 1180.0, "AZN"
        )
    }

    // -------------------------------------------------------------------------
    // Belirsiz para birimi işaretleri ve sayı biçimleri
    // -------------------------------------------------------------------------

    @Test
    fun `kr isareti ulke tercihine gore SEK NOK DKK olur`() {
        val text = "BUTIK\nVARA 10,00\nTOTALT 10,00 kr"
        assertEquals("SEK", scan("sv-SE", text).currencyCode)
        assertEquals("NOK", scan("nb-NO", text).currencyCode)
        assertEquals("DKK", scan("da-DK", text).currencyCode)
    }

    @Test
    fun `dolar isareti ulke tercihine gore cozulur`() {
        val text = "SHOP\nITEM 10.00\nTOTAL $10.00"
        mapOf(
            "en-US" to "USD", "en-CA" to "CAD", "en-AU" to "AUD", "en-NZ" to "NZD",
            "en-SG" to "SGD", "zh-HK" to "HKD", "zh-TW" to "TWD", "es-MX" to "MXN"
        ).forEach { (tag, code) -> assertEquals(tag, code, scan(tag, text).currencyCode) }
    }

    @Test
    fun `yen isareti Cin tercihinde CNY olur`() {
        assertEquals("CNY", scan("zh-CN", "永辉超市\n面包 6.80\n合计 ¥6.80").currencyCode)
        assertEquals("JPY", scan("ja-JP", "ローソン\nパン ¥150\n合計 ¥150").currencyCode)
    }

    @Test
    fun `aksansiz AFA satiri eski Afgan parasi sanilmaz`() {
        val result = scan("hu-HU", "TESCO\nKENYÉR 549\nÖSSZESEN 549 Ft\nAFA 27% 117")
        assertEquals("HUF", result.currencyCode)
        assertEquals(549.0, result.totalAmount!!, 0.001)
    }

    @Test
    fun `sayi bicimleri`() {
        assertEquals(1234.5, parseAmount("1'234.50", 2)!!, 0.001)
        assertEquals(1234.5, parseAmount("1’234.50", 2)!!, 0.001)
        assertEquals(1234.56, parseAmount("1 234,56", 2)!!, 0.001)
        assertEquals(1234.56, parseAmount("1\u202F234,56", 2)!!, 0.001)
        assertEquals(1234.56, parseAmount("1\u00A0234,56", 2)!!, 0.001)
        assertEquals(123456.0, parseAmount("1,23,456.00", 2)!!, 0.001)
        assertEquals(1500.0, parseAmount("1,500", 0)!!, 0.001)
        assertEquals(12700.0, parseAmount("12 700", 2)!!, 0.001)
    }

    @Test
    fun `ulke ve dil yazi sistemi secimi`() {
        assertEquals(ReceiptScript.JAPANESE, ReceiptScript.choose("tr", "JP", "JPY"))
        assertEquals(ReceiptScript.KOREAN, ReceiptScript.choose("en", "KR", "KRW"))
        assertEquals(ReceiptScript.CHINESE, ReceiptScript.choose("en", "CN", "CNY"))
        assertEquals(ReceiptScript.CHINESE, ReceiptScript.choose("en", "HK", "HKD"))
        assertEquals(ReceiptScript.CHINESE, ReceiptScript.choose("en", "TW", "TWD"))
        assertEquals(ReceiptScript.LATIN, ReceiptScript.choose("en", "SG", "SGD"))
        assertEquals(ReceiptScript.LATIN, ReceiptScript.choose("el", "GR", "EUR"))
        assertEquals(ReceiptScript.LATIN, ReceiptScript.choose("tr", "AZ", "AZN"))
    }
}
