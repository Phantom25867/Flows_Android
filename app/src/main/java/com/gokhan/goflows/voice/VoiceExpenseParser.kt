package com.gokhan.goflows.voice

import java.util.Locale

/**
 * Sesle söylenen harcama cümlesini ("Migros'ta 150 lira market alışverişi", "spent 12.50 on coffee")
 * tutar, başlık ve kategoriye ayırır. Saf Kotlin: JVM testleriyle doğrulanır.
 *
 * Anahtar kelimeler arayüz diline göre seçilir; marka adları her dilde geçerlidir.
 * Eşleşme kelime başına göre yapılır ("marketten" → "market"), kısa kelimeler (≤3 harf) ise
 * tam kelime olmalıdır ("su" → "sushi" ile eşleşmez). Japonca/Korece'de kelime boşluğu
 * olmadığından alt metin araması kullanılır.
 */
object VoiceExpenseParser {

    /** [amountText] her zaman noktalı ondalıkla normalleşir ("1500", "12.50"); [currencyCode] söylenmediyse null. */
    data class Result(
        val amountText: String?,
        val title: String?,
        val categoryId: String?,
        val subCategoryId: String?,
        val currencyCode: String? = null,
        /** Cümle bir gelir anlatıyorsa ("maaş yattı 30000", "got my salary") true; [categoryId] gelir kategorisidir. */
        val isIncome: Boolean = false,
        /** Söylenen mağaza ("Migros'ta", "at Starbucks"); varsa [title] da odur (fiş taramasındaki gibi açıklama alanı). */
        val merchant: String? = null
    )

    /** [subCategoryId]: seed'lenen gelir alt kategorisi (DefaultCategoriesSeeder: "<kategori>_<alt>"). */
    private class IncomeRule(val subCategoryId: String, val words: Map<String, List<String>>) {
        val categoryId: String get() = subCategoryId.split('_').take(2).joinToString("_")
    }

    // Gelir sözcükleri tam kelime olarak eşleşir ("gelirken" gelir sayılmaz); çok kelimeli ifadeler bütün olarak aranır.
    // Sıra önemlidir: kira geliri, kira giderinden (exp_housing_rent_mortgage) önce yakalanır; prim/ikramiye maaştan önce.
    private val INCOME_RULES = listOf(
        IncomeRule(
            "inc_rental_residential",
            mapOf(
                "tr" to listOf("kira geliri", "kira gelirim", "kira geldi", "kirayı aldım", "kiracı ödedi"),
                "en" to listOf("rental income", "rent received", "tenant paid"),
                "de" to listOf("mieteinnahme", "mieteinnahmen", "miete erhalten"),
                "es" to listOf("ingreso por alquiler", "alquiler cobrado"),
                "fr" to listOf("revenu locatif", "revenus locatifs", "loyer reçu"),
                "it" to listOf("affitto incassato", "reddito da affitto"),
                "pt" to listOf("renda de aluguel", "aluguel recebido"),
                "pl" to listOf("przychód z najmu", "czynsz otrzymany"),
                "ja" to listOf("家賃収入"),
                "ko" to listOf("임대 수입", "임대수입"),
                "zh" to listOf("租金收入", "收到房租"),
                "nl" to listOf("huurinkomsten", "huur ontvangen")
            )
        ),
        IncomeRule(
            "inc_salary_bonus_commission",
            mapOf(
                "tr" to listOf("ikramiye", "ikramiyem", "ikramiyesi", "prim", "primim"),
                "en" to listOf("bonus"),
                "de" to listOf("bonus", "weihnachtsgeld", "urlaubsgeld"),
                "es" to listOf("paga extra", "aguinaldo"),
                "fr" to listOf("prime de fin d'année", "treizième mois"),
                "it" to listOf("tredicesima", "quattordicesima", "premio di produzione"),
                "pt" to listOf("bônus", "bónus", "décimo terceiro"),
                "pl" to listOf("premia", "trzynastka"),
                "ja" to listOf("ボーナス", "賞与"),
                "ko" to listOf("보너스", "상여금"),
                "zh" to listOf("奖金", "獎金", "年终奖", "年終獎"),
                "nl" to listOf("bonus", "dertiende maand", "vakantiegeld")
            )
        ),
        IncomeRule(
            "inc_salary_primary_salary",
            mapOf(
                "tr" to listOf("maaş", "maaşım", "maaşı", "maaşımı", "maaşlar"),
                "en" to listOf("salary", "paycheck", "paycheque", "payday", "wage", "wages"),
                "de" to listOf("gehalt", "lohn"),
                "es" to listOf("salario", "sueldo", "nómina"),
                "fr" to listOf("salaire", "paie"),
                "it" to listOf("stipendio", "salario"),
                "pt" to listOf("salário", "ordenado"),
                "pl" to listOf("pensja", "wypłata", "wynagrodzenie"),
                "ja" to listOf("給料", "給与"),
                "ko" to listOf("월급", "급여"),
                "zh" to listOf("工资", "工資", "薪水", "发工资", "發工資"),
                "nl" to listOf("salaris", "loon")
            )
        ),
        IncomeRule(
            "inc_other_refunds_reimbursements",
            mapOf(
                // Yalın "iade" gider de olabilir ("iade kargo ücreti"); yalnızca para geri geldiğini anlatanlar.
                "tr" to listOf("iadesi", "para iadesi", "iade geldi", "iade aldım"),
                "en" to listOf("refund", "refunded", "reimbursement", "reimbursed"),
                "de" to listOf("erstattung", "rückerstattung", "erstattet"),
                "es" to listOf("reembolso", "devolución"),
                "fr" to listOf("remboursement", "remboursé"),
                "it" to listOf("rimborso", "rimborsato"),
                "pt" to listOf("reembolso", "estorno"),
                "pl" to listOf("zwrot pieniędzy", "zwrot"),
                "ja" to listOf("返金", "払い戻し"),
                "ko" to listOf("환불"),
                "zh" to listOf("退款", "退钱", "退錢"),
                "nl" to listOf("terugbetaling", "restitutie")
            )
        ),
        IncomeRule(
            "inc_other_gifts_allowance",
            mapOf(
                "tr" to listOf("harçlık", "harçlığım"),
                "en" to listOf("allowance", "pocket money"),
                "de" to listOf("taschengeld"),
                "es" to listOf("paga semanal", "mesada"),
                "fr" to listOf("argent de poche"),
                "it" to listOf("paghetta"),
                "pt" to listOf("mesada"),
                "pl" to listOf("kieszonkowe"),
                "ja" to listOf("お小遣い", "小遣い"),
                "ko" to listOf("용돈"),
                "zh" to listOf("零花钱", "零花錢", "零用钱", "零用錢"),
                "nl" to listOf("zakgeld")
            )
        ),
        IncomeRule(
            "inc_other_miscellaneous",
            mapOf(
                "tr" to listOf("gelir", "geliri", "gelirim", "kazandım", "kazanç", "para geldi", "para yattı"),
                "en" to listOf("income", "earned", "got paid", "i received"),
                "de" to listOf("einnahme", "einnahmen", "verdient", "einkommen"),
                "es" to listOf("ingreso", "ingresos", "gané", "cobré"),
                "fr" to listOf("revenu", "revenus", "gagné", "j'ai reçu"),
                // "entrata" (giriş: "biglietto di entrata") ve "receita" (reçete: "receita médica") gelir sayılmaz.
                "it" to listOf("reddito", "guadagnato", "incassato"),
                "pt" to listOf("renda extra", "ganhei", "recebi"),
                "pl" to listOf("przychód", "dochód", "zarobiłem", "zarobiłam"),
                "ja" to listOf("収入"),
                "ko" to listOf("수입"),
                "zh" to listOf("收入", "赚了", "賺了"),
                "nl" to listOf("inkomen", "inkomsten", "verdiend")
            )
        )
    )

    private fun isCjkWord(word: String) = word.any { it.code > 0x2E80 }

    /** Söylenen cümlede gelir sözcüğü varsa gelir kategorisinin kimliği; yoksa null. */
    internal fun incomeCategory(lower: String, language: String): String? = incomeRule(lower, language)?.categoryId

    private fun incomeRule(lower: String, language: String): IncomeRule? {
        val joined = " " + lower.split(Regex("[^\\p{L}\\p{N}']+")).filter { it.isNotEmpty() }.joinToString(" ") + " "
        fun has(word: String) = if (isCjkWord(word)) lower.contains(word) else joined.contains(" $word ")
        for (rule in INCOME_RULES) if (rule.words[language].orEmpty().any(::has)) return rule
        for (rule in INCOME_RULES) {
            for ((wordLanguage, words) in rule.words) {
                if (wordLanguage != language && words.any { (it.length > 3 || isCjkWord(it)) && has(it) }) return rule
            }
        }
        return null
    }

    private class Rule(
        val subCategoryId: String,
        val keywords: Map<String, List<String>>,
        val brands: List<String> = emptyList(),
        // Gündelik kelimeyle çakışan markalar: yalnızca hiçbir anahtar kelime eşleşmezse bakılır.
        val weakBrands: List<String> = emptyList(),
        // Genel kelimeler ("sipariş", "compra", "Einkauf"): yalnızca başka hiçbir anahtar kelime eşleşmezse bakılır.
        // Yoksa "ayakkabı siparişi" yemek siparişi, "compras de ropa" market alışverişi sayılıyordu.
        val weakKeywords: Map<String, List<String>> = emptyMap()
    ) {
        val categoryId: String get() = subCategoryId.split('_').take(2).joinToString("_")
    }

    // Sıra önemlidir: ilk eşleşen kural kazanır (ör. yakıt, ısınma faturasından önce).
    private val RULES = listOf(
        Rule(
            "exp_dining_online_food",
            mapOf(
                "tr" to listOf("yemek siparişi", "paket servis", "eve yemek"), "en" to listOf("takeaway", "takeout", "food delivery"),
                "de" to listOf("lieferung", "lieferdienst"), "fr" to listOf("livraison"), "es" to listOf("a domicilio", "pedido de comida"),
                "pt" to listOf("delivery", "entrega de comida"), "it" to listOf("consegna a domicilio"), "pl" to listOf("dostawa jedzenia"),
                "ja" to listOf("出前", "デリバリー"), "ko" to listOf("배달"), "zh" to listOf("外卖", "外賣", "点外卖", "點外賣", "送餐"),
                "nl" to listOf("bezorging", "maaltijdbezorging", "afhaal")
            ),
            weakKeywords = mapOf("tr" to listOf("sipariş")),
            brands = listOf("yemeksepeti", "getir yemek", "uber eats", "deliveroo", "glovo", "just eat", "ifood", "wolt", "doordash", "lieferando", "pyszne", "trendyol yemek")
        ),
        Rule(
            "exp_dining_groceries",
            mapOf(
                "tr" to listOf("market", "manav", "süpermarket", "bakkal", "kasap", "fırın", "ekmek", "süt", "sebze", "meyve"),
                "en" to listOf("grocery", "groceries", "supermarket", "bakery", "bread", "milk"),
                "de" to listOf("supermarkt", "lebensmittel", "wocheneinkauf", "bäcker", "bäckerei", "brot", "milch"),
                "fr" to listOf("courses", "supermarché", "épicerie", "boulangerie", "pain"),
                "es" to listOf("supermercado", "la compra", "mercado", "panadería", "pan"), "pt" to listOf("mercado", "supermercado", "feira", "padaria", "pão"),
                "it" to listOf("spesa", "supermercato", "alimentari", "panificio", "pane"), "pl" to listOf("zakupy spożywcze", "spożywcze", "spożywczy", "piekarnia", "chleb"),
                "ja" to listOf("スーパー", "食料品", "パン屋"), "ko" to listOf("마트", "장보기", "슈퍼", "빵집"), "zh" to listOf("超市", "买菜", "買菜", "菜市场", "菜市場", "便利店", "杂货", "雜貨", "面包", "麵包"),
                "nl" to listOf("boodschappen", "supermarkt", "bakker", "brood")
            ),
            weakKeywords = mapOf(
                "es" to listOf("compra", "compras"), "de" to listOf("einkauf", "einkaufen"), "pl" to listOf("zakupy", "sklep"),
                "ja" to listOf("買い物")
            ),
            brands = listOf("migros", "bim", "a101", "şok market", "carrefour", "hakmar", "file market", "lidl", "aldi", "rewe", "edeka", "kaufland",
                "tesco", "sainsbury", "walmart", "costco", "kroger", "mercadona", "auchan", "leclerc", "intermarché", "esselunga", "conad",
                "biedronka", "biedronce", "żabka", "żabce", "pão de açúcar", "albert heijn", "セブンイレブン", "ファミリーマート", "ファミマ", "ローソン", "7-eleven", "seven eleven", "continente", "pingo doce", "イオン", "이마트", "홈플러스", "롯데마트", "세븐일레븐",
                "全聯", "全联", "家乐福", "家樂福"),
            weakBrands = listOf("jumbo", "şok")
        ),
        Rule(
            "exp_dining_cafes",
            mapOf(
                "tr" to listOf("kahve", "kafe", "çay"), "en" to listOf("coffee", "cafe", "café", "tea"), "de" to listOf("kaffee", "café"),
                "fr" to listOf("café"), "es" to listOf("café", "cafetería"), "pt" to listOf("café", "cafeteria"),
                "it" to listOf("caffè", "caffe"), "pl" to listOf("kawa", "kawiarnia"), "ja" to listOf("コーヒー", "カフェ"), "ko" to listOf("커피", "카페"), "zh" to listOf("咖啡", "奶茶"),
                "nl" to listOf("koffie", "koffietentje")
            ),
            brands = listOf("starbucks", "costa coffee", "tim hortons", "dunkin", "kahve dünyası", "espresso lab", "스타벅스", "ドトール",
                "スターバックス", "スタバ", "星巴克", "瑞幸")
        ),
        Rule(
            "exp_dining_restaurants",
            mapOf(
                "tr" to listOf("restoran", "lokanta", "yemek", "kahvaltı", "döner", "kebap", "lahmacun", "pide"),
                "en" to listOf("restaurant", "dinner", "lunch", "breakfast", "pizza", "burger", "kebab"),
                "de" to listOf("restaurant", "essen", "mittagessen", "abendessen"), "fr" to listOf("restaurant", "dîner", "déjeuner"),
                "es" to listOf("restaurante", "cena", "comida", "almuerzo"), "pt" to listOf("restaurante", "jantar", "almoço"),
                "it" to listOf("ristorante", "cena", "pranzo", "pizzeria"), "pl" to listOf("restauracja", "obiad", "kolacja"),
                "ja" to listOf("レストラン", "外食", "ランチ", "ディナー"), "ko" to listOf("식당", "외식", "점심", "저녁"), "zh" to listOf("餐厅", "餐廳", "饭店", "飯店", "吃饭", "吃飯", "喫飯", "午饭", "午飯", "晚饭", "晚飯", "早饭", "早飯", "午餐", "晚餐"),
                "nl" to listOf("restaurant", "uit eten", "lunch", "diner")
            ),
            brands = listOf("mcdonald", "burger king", "kfc", "domino", "pizza hut", "popeyes", "five guys",
                "マクドナルド", "吉野家", "すき家", "맥도날드", "롯데리아", "麦当劳", "麥當勞", "肯德基"),
            weakBrands = listOf("subway")
        ),
        Rule(
            "exp_dining_nightlife",
            mapOf(
                "tr" to listOf("bar", "pub", "gece kulübü", "meyhane"), "en" to listOf("bar", "pub", "nightclub", "club", "drinks"),
                "de" to listOf("kneipe", "nachtclub", "bar"), "fr" to listOf("boîte de nuit", "bar"), "es" to listOf("discoteca", "bar", "copas"),
                "pt" to listOf("balada", "boate", "bar"), "it" to listOf("discoteca", "bar"), "pl" to listOf("klub", "pub", "bar"),
                "ja" to listOf("居酒屋", "バー", "クラブ"), "ko" to listOf("술집", "바", "클럽"), "zh" to listOf("酒吧", "夜店", "喝酒"),
                "nl" to listOf("kroeg", "café", "bar", "club")
            )
        ),
        Rule(
            "exp_housing_rent_mortgage",
            mapOf(
                "tr" to listOf("kira", "konut kredisi"), "en" to listOf("rent", "mortgage"), "de" to listOf("miete", "hypothek"),
                "fr" to listOf("loyer", "hypothèque"), "es" to listOf("alquiler", "hipoteca"), "pt" to listOf("aluguel", "aluguer", "renda da casa"),
                "it" to listOf("affitto", "mutuo"), "pl" to listOf("czynsz", "wynajem"), "ja" to listOf("家賃"), "ko" to listOf("월세", "집세"), "zh" to listOf("房租", "房贷", "房貸", "租金"),
                "nl" to listOf("huur", "hypotheek")
            )
        ),
        Rule(
            "exp_housing_dues",
            mapOf(
                "tr" to listOf("aidat"), "en" to listOf("hoa", "condo fee"), "de" to listOf("hausgeld", "nebenkosten"), "fr" to listOf("charges de copropriété"),
                "es" to listOf("comunidad"), "pt" to listOf("condomínio", "condominio"), "it" to listOf("condominio"), "pl" to listOf("wspólnota"),
                "ja" to listOf("管理費"), "ko" to listOf("관리비"), "zh" to listOf("物业费", "物業費", "管理费", "管理費"),
                "nl" to listOf("vve", "servicekosten")
            )
        ),
        Rule(
            "exp_housing_electricity",
            mapOf(
                "tr" to listOf("elektrik"), "en" to listOf("electricity", "electric bill", "power bill"), "de" to listOf("strom"),
                "fr" to listOf("électricité"), "es" to listOf("luz", "electricidad"), "pt" to listOf("luz", "energia"),
                "it" to listOf("luce", "elettricità"), "pl" to listOf("prąd"), "ja" to listOf("電気"), "ko" to listOf("전기"), "zh" to listOf("电费", "電費"),
                "nl" to listOf("stroom", "elektriciteit")
            )
        ),
        Rule(
            "exp_housing_gas_heating",
            mapOf(
                "tr" to listOf("doğalgaz", "dogalgaz", "ısınma"), "en" to listOf("gas bill", "heating"), "de" to listOf("gas", "heizung"),
                "fr" to listOf("gaz", "chauffage"), "es" to listOf("gas", "calefacción"), "pt" to listOf("gás", "aquecimento"),
                "it" to listOf("gas", "riscaldamento"), "pl" to listOf("gaz", "ogrzewanie"), "ja" to listOf("ガス"), "ko" to listOf("가스", "난방"), "zh" to listOf("燃气", "燃氣", "煤气", "煤氣", "暖气", "暖氣", "取暖"),
                "nl" to listOf("gas", "verwarming")
            )
        ),
        Rule(
            "exp_transport_fuel_ev_charging",
            mapOf(
                "tr" to listOf("benzin", "mazot", "akaryakıt", "yakıt", "şarj", "motorin"), "en" to listOf("gas", "gasoline", "petrol", "fuel", "charging"),
                "de" to listOf("tanken", "benzin", "diesel", "sprit"), "fr" to listOf("essence", "carburant", "gazole"),
                "es" to listOf("gasolina", "combustible", "gasóleo"), "pt" to listOf("gasolina", "combustível", "gasóleo"),
                "it" to listOf("benzina", "carburante", "gasolio"), "pl" to listOf("paliwo", "benzyna", "tankowanie"),
                "ja" to listOf("ガソリン", "給油"), "ko" to listOf("주유", "기름값"), "zh" to listOf("加油", "油费", "油費", "汽油", "充电", "充電"),
                "nl" to listOf("tanken", "benzine", "diesel", "brandstof")
            ),
            brands = listOf("opet", "petrol ofisi", "bp", "esso", "totalenergies", "aral", "repsol", "galp", "orlen", "chevron"),
            weakBrands = listOf("shell")
        ),
        Rule(
            "exp_housing_water_waste",
            mapOf(
                "tr" to listOf("su faturası", "su"), "en" to listOf("water bill", "water"), "de" to listOf("wasser"), "fr" to listOf("eau"),
                "es" to listOf("agua"), "pt" to listOf("água", "agua"), "it" to listOf("acqua"), "pl" to listOf("woda"), "ja" to listOf("水道"), "ko" to listOf("수도"), "zh" to listOf("水费", "水費"),
                "nl" to listOf("waterrekening", "afval")
            )
        ),
        Rule(
            "exp_housing_internet_tv",
            mapOf(
                "tr" to listOf("internet", "tv", "televizyon"), "en" to listOf("internet", "wifi", "cable"), "de" to listOf("internet", "wlan"),
                "fr" to listOf("internet", "box"), "es" to listOf("internet", "fibra"), "pt" to listOf("internet"), "it" to listOf("internet", "fibra"),
                "pl" to listOf("internet"), "ja" to listOf("インターネット", "ネット代"), "ko" to listOf("인터넷"), "zh" to listOf("宽带", "寬頻", "寬帶", "网费", "網費"),
                "nl" to listOf("internet", "wifi")
            )
        ),
        Rule(
            "exp_housing_mobile_phone",
            mapOf(
                "tr" to listOf("telefon faturası", "hat"), "en" to listOf("phone bill", "mobile bill"), "de" to listOf("handy", "handyrechnung"),
                "fr" to listOf("forfait", "téléphone"), "es" to listOf("móvil", "teléfono"), "pt" to listOf("celular", "telemóvel"),
                "it" to listOf("telefono", "cellulare"), "pl" to listOf("telefon", "abonament"), "ja" to listOf("携帯", "スマホ代"), "ko" to listOf("통신비", "휴대폰"), "zh" to listOf("话费", "話費", "手机费", "手機費", "流量"),
                "nl" to listOf("telefoon", "beltegoed")
            ),
            weakKeywords = mapOf("tr" to listOf("fatura")),
            brands = listOf("turkcell", "vodafone", "türk telekom", "verizon", "at&t", "t-mobile", "movistar")
        ),
        Rule(
            "exp_housing_renovation_furniture",
            mapOf(
                "tr" to listOf("mobilya", "tamirat", "tadilat"), "en" to listOf("furniture", "renovation"), "de" to listOf("möbel", "renovierung"),
                "fr" to listOf("meubles", "travaux"), "es" to listOf("muebles", "reforma"), "pt" to listOf("móveis", "reforma"),
                "it" to listOf("mobili", "ristrutturazione"), "pl" to listOf("meble", "remont"), "ja" to listOf("家具"), "ko" to listOf("가구"), "zh" to listOf("家具", "傢俱", "装修", "裝修"),
                "nl" to listOf("meubels", "verbouwing", "klussen")
            ),
            brands = listOf("ikea", "koçtaş", "bauhaus", "leroy merlin", "home depot")
        ),
        Rule(
            "exp_transport_insurance_registration",
            mapOf(
                "tr" to listOf("kasko", "trafik sigortası", "araç muayene", "araba sigortası"), "en" to listOf("car insurance", "vehicle registration", "auto insurance"),
                "de" to listOf("kfz-versicherung", "autoversicherung", "kfz-steuer"), "fr" to listOf("assurance auto", "carte grise"),
                "es" to listOf("seguro del coche", "seguro de coche", "itv"), "pt" to listOf("seguro do carro", "seguro auto", "ipva"),
                "it" to listOf("assicurazione auto", "bollo auto"), "pl" to listOf("ubezpieczenie oc", "ubezpieczenie samochodu"),
                "ja" to listOf("自動車保険", "車検"), "ko" to listOf("자동차보험", "자동차 보험"), "zh" to listOf("车险", "車險", "年检", "年檢"),
                "nl" to listOf("autoverzekering", "wegenbelasting", "apk")
            )
        ),
        Rule(
            "exp_transport_loan_leasing",
            mapOf(
                "tr" to listOf("araba kredisi", "araç kredisi", "leasing"), "en" to listOf("car loan", "car lease", "auto loan", "leasing"),
                "de" to listOf("autokredit", "leasing"), "fr" to listOf("crédit auto", "leasing"), "es" to listOf("préstamo del coche", "préstamo de coche", "leasing"),
                "pt" to listOf("financiamento do carro", "financiamento do veículo", "leasing"), "it" to listOf("prestito auto", "leasing"),
                "pl" to listOf("kredyt samochodowy", "leasing"), "ja" to listOf("自動車ローン"), "ko" to listOf("자동차 대출", "자동차대출"), "zh" to listOf("车贷", "車貸"),
                "nl" to listOf("autolening", "lease")
            )
        ),
        Rule(
            "exp_transport_public_transit",
            mapOf(
                "tr" to listOf("otobüs", "metro", "tramvay", "istanbulkart", "marmaray", "vapur", "dolmuş"), "en" to listOf("bus", "subway", "metro", "train", "transit"),
                "de" to listOf("bus", "bahn", "u-bahn", "fahrkarte"), "fr" to listOf("bus", "métro", "train"), "es" to listOf("autobús", "metro", "tren"),
                "pt" to listOf("ônibus", "autocarro", "metrô", "metro", "trem", "comboio"), "it" to listOf("autobus", "metro", "treno"),
                "pl" to listOf("autobus", "metro", "tramwaj", "pociąg"), "ja" to listOf("電車", "バス", "地下鉄", "交通費"), "ko" to listOf("버스", "지하철", "교통비"), "zh" to listOf("地铁", "地鐵", "公交", "火车票", "火車票", "高铁", "高鐵"),
                "nl" to listOf("trein", "bus", "metro", "tram")
            )
        ),
        Rule(
            "exp_transport_taxi_rideshare",
            mapOf(
                "tr" to listOf("taksi"), "en" to listOf("taxi", "cab"), "de" to listOf("taxi"), "fr" to listOf("taxi"), "es" to listOf("taxi"),
                "pt" to listOf("táxi", "taxi"), "it" to listOf("taxi"), "pl" to listOf("taksówka"), "ja" to listOf("タクシー"), "ko" to listOf("택시"), "zh" to listOf("打车", "打車", "出租车", "計程車", "出租車", "的士", "滴滴"),
                "nl" to listOf("taxi")
            ),
            brands = listOf("uber", "lyft", "cabify", "bitaksi", "martı", "freenow"),
            weakBrands = listOf("bolt")
        ),
        Rule(
            "exp_transport_parking_tolls",
            mapOf(
                "tr" to listOf("otopark", "köprü", "hgs", "ogs", "otoyol"), "en" to listOf("parking", "toll"), "de" to listOf("parken", "parkhaus", "maut"),
                "fr" to listOf("parking", "péage"), "es" to listOf("parking", "aparcamiento", "peaje"), "pt" to listOf("estacionamento", "pedágio", "portagem"),
                "it" to listOf("parcheggio", "pedaggio"), "pl" to listOf("parking", "parkowanie"), "ja" to listOf("駐車", "高速代"), "ko" to listOf("주차", "통행료"), "zh" to listOf("停车", "停車", "过路费", "過路費"),
                "nl" to listOf("parkeren", "tol")
            )
        ),
        Rule(
            "exp_transport_maintenance_repair",
            mapOf(
                "tr" to listOf("oto servis", "araba bakım", "lastik", "tamir"), "en" to listOf("car repair", "mechanic", "oil change", "tires"),
                "de" to listOf("werkstatt", "reparatur", "reifen"), "fr" to listOf("garage", "réparation", "pneus"), "es" to listOf("taller", "mecánico", "neumáticos"),
                "pt" to listOf("oficina", "mecânico", "pneus"), "it" to listOf("officina", "meccanico", "gomme"), "pl" to listOf("mechanik", "warsztat", "opony"),
                "ja" to listOf("車検", "修理"), "ko" to listOf("정비", "수리"), "zh" to listOf("保养", "保養", "修车", "修車"),
                "nl" to listOf("garage", "onderhoud", "reparatie")
            )
        ),
        Rule(
            "exp_shopping_apparel_footwear",
            mapOf(
                "tr" to listOf("giyim", "kıyafet", "ayakkabı", "elbise", "mont"), "en" to listOf("clothes", "clothing", "shoes", "jacket", "boots", "sneakers", "trainers"),
                "de" to listOf("kleidung", "schuhe"), "fr" to listOf("vêtements", "chaussures"), "es" to listOf("ropa", "zapatos"),
                "pt" to listOf("roupa", "roupas", "sapatos"), "it" to listOf("vestiti", "scarpe", "abbigliamento"), "pl" to listOf("ubrania", "buty"),
                "ja" to listOf("服", "靴"), "ko" to listOf("옷", "신발"), "zh" to listOf("衣服", "鞋子", "鞋"),
                "nl" to listOf("kleding", "schoenen")
            ),
            brands = listOf("zara", "h&m", "lc waikiki", "defacto", "koton", "boyner", "uniqlo", "primark", "nike", "adidas"),
            weakBrands = listOf("mavi")
        ),
        Rule(
            "exp_shopping_electronics_software",
            mapOf(
                "tr" to listOf("elektronik", "bilgisayar", "kulaklık"), "en" to listOf("electronics", "laptop", "computer", "headphones"),
                "de" to listOf("elektronik", "laptop", "computer"), "fr" to listOf("électronique", "ordinateur"), "es" to listOf("electrónica", "ordenador", "portátil"),
                "pt" to listOf("eletrônicos", "computador"), "it" to listOf("elettronica", "computer"), "pl" to listOf("elektronika", "laptop", "komputer"),
                "ja" to listOf("家電", "パソコン"), "ko" to listOf("전자제품", "노트북"), "zh" to listOf("电脑", "電腦", "手机", "手機", "耳机", "耳機", "电器", "電器"),
                "nl" to listOf("laptop", "elektronica")
            ),
            brands = listOf("media markt", "mediamarkt", "teknosa", "vatan", "best buy", "fnac", "apple store", "saturn")
        ),
        Rule(
            "exp_shopping_cosmetics_personal_care",
            mapOf(
                "tr" to listOf("kozmetik", "parfüm", "makyaj"), "en" to listOf("cosmetics", "makeup", "perfume", "skincare"), "de" to listOf("kosmetik", "drogerie", "parfum"),
                "fr" to listOf("cosmétiques", "maquillage", "parfum"), "es" to listOf("cosméticos", "maquillaje", "perfume"), "pt" to listOf("cosméticos", "maquiagem", "perfume"),
                "it" to listOf("cosmetici", "trucco", "profumo"), "pl" to listOf("kosmetyki", "perfumy"), "ja" to listOf("化粧品"), "ko" to listOf("화장품"), "zh" to listOf("化妆品", "化妝品", "护肤", "護膚", "香水"),
                "nl" to listOf("cosmetica", "make-up", "parfum")
            ),
            brands = listOf("rossmann", "watsons", "sephora", "douglas", "dm drogerie", "올리브영"),
            weakBrands = listOf("gratis")
        ),
        Rule(
            "exp_shopping_hair_salon",
            mapOf(
                "tr" to listOf("kuaför", "berber"), "en" to listOf("haircut", "barber", "hair salon"), "de" to listOf("friseur"), "fr" to listOf("coiffeur"),
                "es" to listOf("peluquería", "barbero"), "pt" to listOf("cabeleireiro", "barbeiro"), "it" to listOf("parrucchiere", "barbiere"),
                "pl" to listOf("fryzjer"), "ja" to listOf("美容院", "床屋"), "ko" to listOf("미용실"), "zh" to listOf("理发", "理髮", "美发", "美髮", "剪头发", "剪頭髮"),
                "nl" to listOf("kapper")
            )
        ),
        Rule(
            "exp_subscriptions_streaming_media",
            emptyMap(),
            brands = listOf("netflix", "spotify", "youtube", "disney", "prime video", "hbo", "apple music", "apple tv", "deezer", "exxen", "blutv")
        ),
        Rule(
            "exp_subscriptions_cloud_productivity",
            emptyMap(),
            brands = listOf("icloud", "google one", "chatgpt", "claude", "dropbox", "microsoft 365", "office 365", "notion", "adobe")
        ),
        Rule(
            "exp_subscriptions_memberships",
            mapOf(
                "tr" to listOf("üyelik", "abonelik"), "en" to listOf("membership", "subscription"), "de" to listOf("abo", "abonnement", "mitgliedschaft"),
                "fr" to listOf("abonnement"), "es" to listOf("suscripción", "membresía"), "pt" to listOf("assinatura"), "it" to listOf("abbonamento"),
                "pl" to listOf("subskrypcja"), "ja" to listOf("サブスク", "会費"), "ko" to listOf("구독", "멤버십"), "zh" to listOf("会员", "會員", "会费", "會費"),
                "nl" to listOf("lidmaatschap", "contributie")
            )
        ),
        Rule(
            "exp_health_pharmacy_medicine",
            mapOf(
                "tr" to listOf("eczane", "ilaç"), "en" to listOf("pharmacy", "medicine", "drugstore"), "de" to listOf("apotheke", "medikament"),
                "fr" to listOf("pharmacie", "médicament"), "es" to listOf("farmacia", "medicamento"), "pt" to listOf("farmácia", "remédio", "medicamento"),
                "it" to listOf("farmacia", "medicina"), "pl" to listOf("apteka", "leki"), "ja" to listOf("薬局", "薬"), "ko" to listOf("약국", "약"), "zh" to listOf("药店", "藥店", "买药", "買藥"),
                "nl" to listOf("apotheek", "medicijnen")
            )
        ),
        Rule(
            "exp_health_doctor_dentist",
            mapOf(
                "tr" to listOf("doktor", "hastane", "diş", "dişçi", "diş hekimi", "muayene"), "en" to listOf("doctor", "hospital", "dentist", "clinic"),
                "de" to listOf("arzt", "zahnarzt", "krankenhaus"), "fr" to listOf("médecin", "docteur", "dentiste", "hôpital"),
                "es" to listOf("médico", "doctor", "dentista", "hospital"), "pt" to listOf("médico", "dentista", "hospital", "consulta"),
                "it" to listOf("medico", "dentista", "ospedale"), "pl" to listOf("lekarz", "dentysta", "szpital"), "ja" to listOf("病院", "歯医者"), "ko" to listOf("병원", "치과"), "zh" to listOf("医院", "醫院", "看病", "牙医", "牙醫"),
                "nl" to listOf("huisarts", "tandarts", "ziekenhuis", "dokter")
            )
        ),
        Rule(
            "exp_health_sports_fitness",
            mapOf(
                "tr" to listOf("spor salonu", "fitness", "spor"), "en" to listOf("gym", "fitness"), "de" to listOf("fitnessstudio", "sport"),
                "fr" to listOf("salle de sport", "sport"), "es" to listOf("gimnasio"), "pt" to listOf("academia", "ginásio"), "it" to listOf("palestra"),
                "pl" to listOf("siłownia"), "ja" to listOf("ジム"), "ko" to listOf("헬스장"), "zh" to listOf("健身", "健身房"),
                "nl" to listOf("sportschool", "fitness")
            )
        ),
        Rule(
            "exp_health_eyewear_medical_devices",
            mapOf(
                "tr" to listOf("gözlük", "lens"), "en" to listOf("glasses", "contact lenses", "optician"), "de" to listOf("brille", "kontaktlinsen"),
                "fr" to listOf("lunettes"), "es" to listOf("gafas", "lentillas"), "pt" to listOf("óculos"), "it" to listOf("occhiali"),
                "pl" to listOf("okulary"), "ja" to listOf("眼鏡", "メガネ"), "ko" to listOf("안경"), "zh" to listOf("眼镜", "眼鏡"),
                "nl" to listOf("bril", "lenzen")
            )
        ),
        Rule(
            "exp_lifestyle_flights_lodging",
            mapOf(
                "tr" to listOf("uçak", "otel", "tatil", "uçuş"), "en" to listOf("flight", "hotel", "vacation", "holiday"), "de" to listOf("flug", "hotel", "urlaub"),
                "fr" to listOf("vol", "hôtel", "vacances"), "es" to listOf("vuelo", "hotel", "vacaciones"), "pt" to listOf("voo", "hotel", "férias"),
                "it" to listOf("volo", "hotel", "vacanza"), "pl" to listOf("lot", "hotel", "wakacje"), "ja" to listOf("航空券", "ホテル", "旅行"), "ko" to listOf("항공권", "호텔", "여행"), "zh" to listOf("机票", "機票", "酒店", "旅游", "旅遊", "住宿"),
                "nl" to listOf("vlucht", "hotel", "vakantie")
            ),
            brands = listOf("airbnb", "booking", "pegasus", "thy", "ryanair", "easyjet", "lufthansa", "expedia")
        ),
        Rule(
            "exp_lifestyle_cinema_concert_events",
            mapOf(
                "tr" to listOf("sinema", "konser", "bilet", "tiyatro"), "en" to listOf("movie", "cinema", "concert", "ticket", "theater"),
                "de" to listOf("kino", "konzert", "theater"), "fr" to listOf("cinéma", "concert", "théâtre"), "es" to listOf("cine", "concierto", "entradas", "teatro"),
                "pt" to listOf("cinema", "show", "ingresso", "teatro"), "it" to listOf("cinema", "concerto", "biglietto", "teatro"),
                "pl" to listOf("kino", "koncert", "bilet", "teatr"), "ja" to listOf("映画", "コンサート"), "ko" to listOf("영화", "콘서트"), "zh" to listOf("电影", "電影", "演唱会", "演唱會", "门票", "門票"),
                "nl" to listOf("bioscoop", "concert", "kaartje", "theater")
            )
        ),
        Rule(
            "exp_lifestyle_hobbies_games",
            mapOf(
                "tr" to listOf("oyun", "hobi"), "en" to listOf("game", "hobby"), "de" to listOf("spiel", "hobby"), "fr" to listOf("jeu", "loisir"),
                "es" to listOf("juego", "hobby"), "pt" to listOf("jogo"), "it" to listOf("gioco", "hobby"), "pl" to listOf("gra", "hobby"),
                "ja" to listOf("ゲーム", "趣味"), "ko" to listOf("게임", "취미"), "zh" to listOf("游戏", "遊戲", "爱好", "愛好"),
                "nl" to listOf("hobby", "game")
            ),
            brands = listOf("playstation", "xbox", "nintendo"),
            weakBrands = listOf("steam")
        ),
        Rule(
            "exp_lifestyle_books_publications",
            mapOf(
                "tr" to listOf("kitap", "dergi"), "en" to listOf("book", "books", "magazine"), "de" to listOf("buch", "bücher", "zeitschrift"),
                "fr" to listOf("livre", "magazine"), "es" to listOf("libro", "revista"), "pt" to listOf("livro", "revista"), "it" to listOf("libro", "rivista"),
                "pl" to listOf("książka", "czasopismo"), "ja" to listOf("本", "雑誌"), "ko" to listOf("책", "잡지"), "zh" to listOf("买书", "買書", "杂志", "雜誌", "书店", "書店"),
                "nl" to listOf("boek", "tijdschrift")
            )
        ),
        Rule(
            "exp_finance_taxes_fees",
            mapOf(
                "tr" to listOf("vergi", "harç", "ceza"), "en" to listOf("tax", "taxes", "fine"), "de" to listOf("steuer", "gebühr", "bußgeld"),
                "fr" to listOf("impôt", "taxe", "amende"), "es" to listOf("impuesto", "multa"), "pt" to listOf("imposto", "multa"), "it" to listOf("tasse", "multa"),
                "pl" to listOf("podatek", "mandat"), "ja" to listOf("税金"), "ko" to listOf("세금"), "zh" to listOf("税", "稅", "罚款", "罰款"),
                "nl" to listOf("belasting", "boete")
            )
        ),
        Rule(
            "exp_finance_debt_loan_payments",
            mapOf(
                "tr" to listOf("kredi", "taksit", "borç"), "en" to listOf("loan", "installment", "debt"), "de" to listOf("kredit", "rate", "schulden"),
                "fr" to listOf("crédit", "prêt", "mensualité"), "es" to listOf("préstamo", "cuota", "deuda"), "pt" to listOf("empréstimo", "parcela", "dívida", "prestação"),
                "it" to listOf("prestito", "rata", "debito"), "pl" to listOf("rata", "pożyczka", "kredyt"), "ja" to listOf("ローン", "返済"), "ko" to listOf("대출", "할부"), "zh" to listOf("还款", "還款", "贷款", "貸款", "还钱", "還錢"),
                "nl" to listOf("aflossing", "lening")
            )
        ),
        Rule(
            "exp_finance_bank_fees_interest",
            mapOf(
                "tr" to listOf("banka masrafı", "komisyon", "faiz", "hesap işletim"), "en" to listOf("bank fee", "atm fee", "interest", "overdraft"),
                "de" to listOf("bankgebühr", "kontogebühr", "zinsen"), "fr" to listOf("frais bancaires", "agios", "intérêts"),
                "es" to listOf("comisión bancaria", "comisión", "intereses"), "pt" to listOf("tarifa bancária", "juros", "anuidade"),
                "it" to listOf("commissioni", "interessi", "canone conto"), "pl" to listOf("opłata bankowa", "prowizja", "odsetki"),
                "ja" to listOf("手数料", "利息"), "ko" to listOf("수수료", "이자"), "zh" to listOf("手续费", "手續費", "利息"),
                "nl" to listOf("bankkosten", "rente")
            )
        ),
        Rule(
            "exp_finance_investments_savings",
            mapOf(
                "tr" to listOf("yatırım", "birikim", "tasarruf"), "en" to listOf("investment", "savings"), "de" to listOf("investition", "sparen", "sparplan"),
                "fr" to listOf("investissement", "épargne"), "es" to listOf("inversión", "ahorro"), "pt" to listOf("investimento", "poupança"),
                "it" to listOf("investimento", "risparmio"), "pl" to listOf("inwestycja", "oszczędności"), "ja" to listOf("投資", "貯金"), "ko" to listOf("투자", "저축"), "zh" to listOf("投资", "投資", "存钱", "存錢"),
                "nl" to listOf("beleggen", "sparen")
            )
        ),
        Rule(
            "exp_finance_insurance",
            mapOf(
                "tr" to listOf("sigorta"), "en" to listOf("insurance"), "de" to listOf("versicherung"), "fr" to listOf("assurance"),
                "es" to listOf("seguro"), "pt" to listOf("seguro"), "it" to listOf("assicurazione"), "pl" to listOf("ubezpieczenie"),
                "ja" to listOf("保険"), "ko" to listOf("보험"), "zh" to listOf("保险", "保險"),
                "nl" to listOf("verzekering")
            )
        ),
        Rule(
            "exp_family_education_courses",
            mapOf(
                "tr" to listOf("okul", "kurs", "eğitim", "dershane"), "en" to listOf("school", "course", "tuition"), "de" to listOf("schule", "kurs", "studium"),
                "fr" to listOf("école", "cours", "formation"), "es" to listOf("colegio", "escuela", "curso", "matrícula"), "pt" to listOf("escola", "curso", "faculdade"),
                "it" to listOf("scuola", "corso", "università"), "pl" to listOf("szkoła", "kurs", "studia"), "ja" to listOf("学費", "塾"), "ko" to listOf("학원", "학비"), "zh" to listOf("学费", "學費", "培训", "培訓", "补习", "補習"),
                "nl" to listOf("school", "cursus", "collegegeld")
            )
        ),
        Rule(
            "exp_family_child_care",
            mapOf(
                "tr" to listOf("kreş", "bakıcı", "bebek bezi"), "en" to listOf("daycare", "babysitter", "diapers"), "de" to listOf("kita", "babysitter", "windeln"),
                "fr" to listOf("crèche", "nounou", "couches"), "es" to listOf("guardería", "pañales"), "pt" to listOf("creche", "fraldas"),
                "it" to listOf("asilo nido", "pannolini"), "pl" to listOf("żłobek", "przedszkole", "pieluchy"), "ja" to listOf("保育園", "おむつ"), "ko" to listOf("어린이집", "기저귀"), "zh" to listOf("幼儿园", "幼兒園", "托儿所", "託兒所", "尿布", "纸尿裤", "紙尿褲"),
                "nl" to listOf("kinderopvang", "luiers", "crèche")
            )
        ),
        Rule(
            "exp_family_pets_vet",
            mapOf(
                "tr" to listOf("kedi", "köpek", "veteriner", "mama"), "en" to listOf("vet", "pet", "dog", "cat"), "de" to listOf("tierarzt", "hund", "katze"),
                "fr" to listOf("vétérinaire", "chien", "chat"), "es" to listOf("veterinario", "perro", "gato"), "pt" to listOf("veterinário", "cachorro", "cão", "gato"),
                "it" to listOf("veterinario", "cane", "gatto"), "pl" to listOf("weterynarz", "pies", "kot"), "ja" to listOf("ペット", "動物病院"), "ko" to listOf("동물병원", "반려동물"), "zh" to listOf("宠物", "寵物", "猫粮", "貓糧", "狗粮", "狗糧"),
                "nl" to listOf("dierenarts", "hond", "kat")
            )
        ),
        Rule(
            "exp_family_gifts_donations",
            mapOf(
                "tr" to listOf("hediye", "bağış"), "en" to listOf("gift", "donation", "present"), "de" to listOf("geschenk", "spende"),
                "fr" to listOf("cadeau", "don"), "es" to listOf("regalo", "donación"), "pt" to listOf("presente", "doação"), "it" to listOf("regalo", "donazione"),
                "pl" to listOf("prezent", "darowizna"), "ja" to listOf("プレゼント", "寄付"), "ko" to listOf("선물", "기부"), "zh" to listOf("礼物", "禮物", "红包", "紅包", "捐款"),
                "nl" to listOf("cadeau", "donatie")
            )
        )
    )

    /** Başlığa alınmayacak dolgu kelimeleri (fiiller, para birimi adları, edatlar). */
    private val STOP_WORDS: Map<String, Set<String>> = mapOf(
        "tr" to setOf("bugün", "dün", "yarın", "aldım", "al", "ödeme", "ödedim", "harcadım", "harca", "verdim", "ver", "tuttum", "tut",
            "gittim", "git", "için", "ile", "ve", "bir", "bu", "şu", "o", "tane", "adet", "paket", "kutu", "tl", "lira", "türk",
            "dolar", "euro", "avro", "kuruş", "sent", "ödedik", "harcadık", "yaptım", "da", "de", "ta", "te"),
        "en" to setOf("today", "yesterday", "spent", "spend", "paid", "pay", "bought", "buy", "for", "on", "at", "in", "the", "a", "an",
            "and", "my", "of", "to", "dollars", "dollar", "bucks", "euros", "euro", "pounds", "pound", "cents", "i", "we", "with"),
        "de" to setOf("heute", "gestern", "ausgegeben", "bezahlt", "gekauft", "für", "bei", "im", "in", "am", "der", "die", "das", "ein",
            "eine", "und", "mit", "euro", "cent", "dollar", "franken", "ich", "habe", "zum", "zur", "beim"),
        "fr" to setOf("aujourd'hui", "hier", "dépensé", "payé", "acheté", "pour", "chez", "au", "à", "le", "la", "les", "un", "une", "et",
            "de", "du", "des", "euros", "euro", "centimes", "dollars", "j'ai", "en"),
        "es" to setOf("hoy", "ayer", "gasté", "pagué", "compré", "para", "en", "el", "la", "los", "las", "un", "una", "y", "de", "del",
            "euros", "euro", "pesos", "dólares", "céntimos", "con", "por"),
        "pt" to setOf("hoje", "ontem", "gastei", "paguei", "comprei", "para", "no", "na", "em", "o", "a", "os", "as", "um", "uma", "e",
            "de", "do", "da", "reais", "real", "euros", "euro", "centavos", "com"),
        "it" to setOf("oggi", "ieri", "speso", "pagato", "comprato", "per", "al", "alla", "in", "il", "lo", "la", "i", "gli", "le", "un",
            "una", "e", "di", "del", "della", "euro", "centesimi", "ho", "con"),
        "pl" to setOf("dzisiaj", "dziś", "wczoraj", "wydałem", "wydałam", "zapłaciłem", "zapłaciłam", "kupiłem", "kupiłam", "za", "w", "na",
            "do", "i", "z", "złotych", "złote", "złoty", "zł", "groszy", "grosze", "euro"),
        "ja" to setOf("円", "で", "に", "を", "の", "は", "今日", "昨日", "払った", "買った"),
        "ko" to setOf("원", "에서", "에", "을", "를", "의", "은", "는", "오늘", "어제"),
        "zh" to setOf("花了", "买了", "買了", "付了", "用了", "今天", "昨天", "人民币", "人民幣", "在", "块", "塊", "元", "的", "了"),
        "nl" to setOf("vandaag", "gisteren", "uitgegeven", "betaald", "gekocht", "voor", "bij", "in", "op", "de", "het", "een",
            "en", "met", "euro", "cent", "ik", "heb", "aan", "van", "we", "hebben")
    )

    /** Tutarın tam kısmındaki en çok hane (999.999.999.999). */
    private const val MAX_INTEGER_DIGITS = 12

    /** Ondalık ayracı nokta olan diller; diğerlerinde virgüldür ("1.500" = binlik, "1,5" = ondalık). */
    private val DOT_DECIMAL_LANGUAGES = setOf("en", "ja", "ko", "zh")


    // Sayı: "1 500,50" (bölünmez boşluklu binlik) veya "1.500,50"; harfe bitişik rakamlar (A101) sayı değildir.
    // Düz boşluklu binlik ("1 500") bilerek desteklenmez: "microsoft 365 150 lira" gibi cümlelerde iki ayrı sayıdır.
    private val NUMBER_TOKEN = Regex(
        """(?<![\p{IsLatin}\d])(?:\d{1,3}(?:[\u00A0\u202F]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d+)*)"""
    )
    private val ANY_DIGITS = Regex("""\d+(?:[.,]\d+)*""")
    private val SMALL_NUMBER = Regex("""(?<![\p{IsLatin}\d])\d{1,2}(?![\d.,])""")

    private class CurrencyTerm(val text: String, val codes: List<String>, val exact: Boolean = false) {
        private val isLatinWord = text.all { it.isLetter() && Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
        val regex: Regex = when {
            isLatinWord && exact -> Regex(LATIN_BEFORE_PATTERN + Regex.escape(text) + """(?!\p{L})""")
            isLatinWord -> Regex(LATIN_BEFORE_PATTERN + Regex.escape(text) + """\p{L}{0,3}(?!\p{L})""")
            // "块/塊" aynı zamanda "parça" ölçü sözcüğüdür ("两块蛋糕" = iki dilim pasta): ardından başka bir
            // Çince sözcük geliyorsa para birimi sayılmaz; "30块", "30块钱", "三块五" para birimidir.
            text == "块" || text == "塊" -> Regex(Regex.escape(text) + """(?![\p{IsHan}&&[^钱錢零一二两兩三四五六七八九十]])""")
            else -> Regex(Regex.escape(text))
        }
    }

    private const val LATIN_BEFORE_PATTERN = """(?<!\p{IsLatin})"""

    private fun t(text: String, vararg codes: String, exact: Boolean = false) = CurrencyTerm(text, codes.toList(), exact)

    // Genel adlar (dolar, kron, yuan) birden çok para birimini kapsar: ana para birimi o ailedeyse o seçilir.
    private val CURRENCY_TERMS: List<CurrencyTerm> = listOf(
        t("₺", "TRY"), t("tl", "TRY", exact = true), t("lira", "TRY"), t("try", "TRY", exact = true),
        t("us$", "USD"), t("r$", "BRL"), t("nz$", "NZD"), t("mx$", "MXN"), t("hk$", "HKD"), t("c$", "CAD"), t("a$", "AUD"), t("s$", "SGD"),
        t("$", "USD", "CAD", "AUD", "NZD", "HKD", "SGD", "TWD", "MXN", "ARS", "CLP", "COP"),
        t("dolar", "USD", "CAD", "AUD", "NZD", "HKD", "SGD", "TWD"), t("dollar", "USD", "CAD", "AUD", "NZD", "HKD", "SGD", "TWD"),
        t("dólar", "USD", "CAD", "AUD", "NZD", "HKD", "SGD", "TWD"), t("buck", "USD"), t("usd", "USD", exact = true),
        t("ドル", "USD", "CAD", "AUD", "NZD", "HKD", "SGD", "TWD"), t("달러", "USD", "CAD", "AUD", "NZD", "HKD", "SGD", "TWD"),
        t("€", "EUR"), t("euro", "EUR"), t("avro", "EUR"), t("eur", "EUR", exact = true), t("ユーロ", "EUR"), t("유로", "EUR"),
        t("£", "GBP"), t("pound", "GBP"), t("sterlin", "GBP"), t("sterling", "GBP"), t("quid", "GBP", exact = true), t("gbp", "GBP", exact = true),
        t("funt", "GBP"), t("pfund", "GBP"), t("libra", "GBP"), t("esterlina", "GBP"), t("ポンド", "GBP"), t("파운드", "GBP"),
        t("¥", "JPY", "CNY"), t("yen", "JPY"), t("jen", "JPY"), t("iene", "JPY"), t("jpy", "JPY", exact = true), t("円", "JPY"), t("엔", "JPY"),
        t("₩", "KRW"), t("won", "KRW"), t("krw", "KRW", exact = true), t("원", "KRW"),
        t("chf", "CHF", exact = true), t("frank", "CHF"), t("franc", "CHF", exact = true), t("francs", "CHF", exact = true), t("franco", "CHF", exact = true),
        t("francos", "CHF", exact = true), t("franken", "CHF", exact = true),
        t("zł", "PLN", exact = true), t("zloty", "PLN"), t("złoty", "PLN"), t("złot", "PLN"), t("zlot", "PLN"), t("pln", "PLN", exact = true),
        t("reais", "BRL", exact = true), t("real", "BRL", exact = true), t("brl", "BRL", exact = true),
        t("peso", "MXN", "ARS", "CLP", "COP", "PHP"), t("mxn", "MXN", exact = true), t("ars", "ARS", exact = true), t("clp", "CLP", exact = true),
        t("cad", "CAD", exact = true), t("aud", "AUD", exact = true), t("nzd", "NZD", exact = true), t("sgd", "SGD", exact = true), t("hkd", "HKD", exact = true),
        t("kč", "CZK", exact = true), t("koruna", "CZK"), t("czk", "CZK", exact = true), t("forint", "HUF"), t("huf", "HUF", exact = true),
        t("kron", "SEK", "NOK", "DKK"), t("sek", "SEK", exact = true), t("nok", "NOK", exact = true), t("dkk", "DKK", exact = true),
        // "rupiah", "rupi"den önce gelmeli: eşit uzunluktaki eşleşmede listede önce gelen kalır.
        t("rupiah", "IDR"), t("idr", "IDR", exact = true), t("rp", "IDR", exact = true),
        t("₹", "INR"), t("rupee", "INR"), t("rupi", "INR"), t("inr", "INR", exact = true),
        t("yuan", "CNY"), t("rmb", "CNY", exact = true), t("cny", "CNY", exact = true),
        // "元" / "块" Çin, Tayvan, Hong Kong ve Makao'da yerel paranın birimidir; ana para birimi bunlardansa o seçilir.
        t("元", "CNY", "TWD", "HKD", "MOP"), t("块", "CNY", "TWD", "HKD", "MOP"), t("塊", "CNY", "TWD", "HKD", "MOP"),
        t("美元", "USD"), t("美金", "USD"), t("欧元", "EUR"), t("歐元", "EUR"), t("英镑", "GBP"), t("英鎊", "GBP"),
        t("日元", "JPY"), t("韩元", "KRW"), t("韓元", "KRW"), t("港币", "HKD"), t("港幣", "HKD"), t("港元", "HKD"),
        t("新台币", "TWD"), t("新臺幣", "TWD"), t("台币", "TWD"), t("臺幣", "TWD"), t("澳门币", "MOP"), t("澳門幣", "MOP"),
        t("人民币", "CNY"), t("人民幣", "CNY"),
        t("rand", "ZAR"), t("zar", "ZAR", exact = true), t("₼", "AZN"), t("manat", "AZN"), t("azn", "AZN", exact = true),
        t("lei", "RON", exact = true), t("ron", "RON", exact = true),
        t("₪", "ILS"), t("shekel", "ILS"), t("şekel", "ILS"), t("ils", "ILS", exact = true),
        t("฿", "THB"), t("baht", "THB"), t("thb", "THB", exact = true), t("ringgit", "MYR"), t("myr", "MYR", exact = true),
        t("₱", "PHP"), t("dirham", "AED"), t("dirhem", "AED"), t("aed", "AED", exact = true),
        t("riyal", "SAR"), t("sar", "SAR", exact = true), t("soles", "PEN", exact = true),
        t("₸", "KZT"), t("tenge", "KZT"), t("kzt", "KZT", exact = true),
        t("₴", "UAH"), t("hryvnia", "UAH"), t("grivna", "UAH"), t("uah", "UAH", exact = true),
        t("₾", "GEL"), t("lari", "GEL", exact = true), t("pataca", "MOP")
    )

    private val MINOR_UNIT = Regex(
        """(?<!\p{IsLatin})(?:kuruş|cents?|centimes?|céntimos?|centavos?|centesimi|groszy|grosze|grosz|pence|penny|pennies|pfennig)(?!\p{L})|센트|セント"""
    )

    /** Büyük ve küçük birim arasındaki bağlaç: it/pt "e", pl "i", es "y", fr "et", de "und", en "and", tr "ve". */
    private val MINOR_CONNECTOR = Regex("""^\s+(?:e|i|y|et|und|and|ve|en)(?=\s)""")

    private class Mention(val start: Int, val end: Int, val codes: List<String>)

    private fun currencyMentions(flat: String): List<Mention> {
        val all = CURRENCY_TERMS.flatMap { term -> term.regex.findAll(flat).map { Mention(it.range.first, it.range.last + 1, term.codes) }.toList() }
        // Çakışmalarda en uzun eşleşme kalır ("r$" varken "$" atılır).
        val kept = mutableListOf<Mention>()
        for (m in all.sortedWith(compareBy<Mention> { it.start }.thenByDescending { it.end - it.start })) {
            if (kept.none { m.start < it.end && it.start < m.end }) kept += m
        }
        return kept
    }

    private fun resolveCurrency(codes: List<String>, mainCurrencyCode: String?): String =
        mainCurrencyCode?.uppercase(Locale.ROOT)?.takeIf { it in codes } ?: codes.first()

    /**
     * Söylenen sayıyı noktalı ondalığa çevirir. Tek ayraç ve 3 haneli kuyruk ("1.500", "1,500") ise
     * ayraç dilin ondalık ayracıysa ondalık, değilse binliktir.
     */
    internal fun normalizeNumber(raw: String, language: String): String? {
        val t = raw.replace(Regex("[\u00A0\u202F]"), "")
        if (t.isEmpty() || !t.first().isDigit()) return null
        val decimalSep = if (language in DOT_DECIMAL_LANGUAGES) '.' else ','
        val hasDot = '.' in t
        val hasComma = ',' in t
        val (intPart, frac) = when {
            hasDot && hasComma -> {
                val sep = if (t.lastIndexOf('.') > t.lastIndexOf(',')) '.' else ','
                val idx = t.lastIndexOf(sep)
                t.substring(0, idx).filter { it.isDigit() } to t.substring(idx + 1)
            }
            hasDot || hasComma -> {
                val sep = if (hasDot) '.' else ','
                if (t.count { it == sep } > 1) {
                    t.filter { it.isDigit() } to ""
                } else {
                    val idx = t.indexOf(sep)
                    val head = t.substring(0, idx)
                    val tail = t.substring(idx + 1)
                    val grouping = tail.length == 3 && head.length in 1..3 && head != "0" && sep != decimalSep
                    if (grouping) (head + tail) to "" else head to tail
                }
            }
            else -> t to ""
        }
        if (intPart.isEmpty() || !intPart.all { it.isDigit() } || !frac.all { it.isDigit() }) return null
        val normalizedInt = intPart.trimStart('0').ifEmpty { "0" }
        // Bir trilyonu aşan "tutar" yanlış tanınmış bir rakam dizisidir (telefon, kart no); tutar sayılmaz.
        if (normalizedInt.length > MAX_INTEGER_DIGITS) return null
        return if (frac.isEmpty()) normalizedInt else "$normalizedInt.$frac"
    }

    private class Amount(val text: String, val currency: Mention?, val consumed: List<IntRange>)

    /** Para birimi kelimesine bitişik sayıyı (yoksa sonuncuyu) seçer; "12 lira 50 kuruş" → 12.50. */
    private fun extractAmount(flat: String, language: String, mentions: List<Mention>): Amount? {
        val numbers = NUMBER_TOKEN.findAll(flat).toList()
        if (numbers.isEmpty()) return null
        fun gapIsBlank(from: Int, to: Int) = from <= to && flat.substring(from, to).all { it.isWhitespace() || it == '\'' || it == '’' }

        for (number in numbers) {
            val start = number.range.first
            val end = number.range.last + 1
            val mention = mentions.firstOrNull { it.start >= end && gapIsBlank(end, it.start) }
                ?: mentions.firstOrNull { it.end <= start && gapIsBlank(it.end, start) }
                ?: continue
            val value = normalizeNumber(number.value, language) ?: continue
            val consumed = mutableListOf(start until end, mention.start until mention.end)
            var text = value
            // Büyük birimden sonra gelen küçük birim: "12 lira 50 kuruş", "12 euros 50", "£12 and 50 pence" değil.
            if (mention.start >= end && '.' !in value) {
                // "12 euro e 50", "12 zł i 50 groszy": aradaki bağlaç atlanır.
                val skip = MINOR_CONNECTOR.find(flat.substring(mention.end))?.value?.length ?: 0
                val rest = flat.substring(mention.end + skip)
                val minorNumber = SMALL_NUMBER.find(rest)
                if (minorNumber != null && rest.substring(0, minorNumber.range.first).all { it.isWhitespace() }) {
                    val afterNumber = rest.substring(minorNumber.range.last + 1)
                    val minorWord = MINOR_UNIT.find(afterNumber)?.takeIf { afterNumber.substring(0, it.range.first).isBlank() }
                    val isLast = afterNumber.all { !it.isLetterOrDigit() }
                    if (minorWord != null || (isLast && minorNumber.value.length == 2)) {
                        text = "$value." + minorNumber.value.padStart(2, '0')
                        val base = mention.end + skip
                        consumed += (base + minorNumber.range.first) until (base + minorNumber.range.last + 1)
                        if (minorWord != null) {
                            val wordStart = base + minorNumber.range.last + 1 + minorWord.range.first
                            consumed += wordStart until (wordStart + minorWord.value.length)
                        }
                    }
                }
            }
            return Amount(text, mention, consumed)
        }

        // Para birimi söylenmemiş: son sayı ("2 bilet 300" → 300). Sadece küçük birim varsa ("50 cents") yüzdeliğe çevrilir.
        val number = numbers.last()
        val end = number.range.last + 1
        val value = normalizeNumber(number.value, language) ?: return null
        val minor = MINOR_UNIT.find(flat, end)?.takeIf { gapIsBlank(end, it.range.first) }
        if (minor != null && '.' !in value) {
            val cents = value.toBigDecimalOrNull()?.movePointLeft(2)?.setScale(2)?.toPlainString()
            if (cents != null) return Amount(cents, null, listOf(number.range.first until end, minor.range))
        }
        return Amount(value, null, listOf(number.range.first until end))
    }

    private class RuleHit(val rule: Rule, val brand: String?)

    /** Test için: ayrıştırıcının atayabildiği tüm (gider ve gelir) alt kategori kimlikleri. */
    internal fun assignableSubCategoryIds(): Set<String> =
        (RULES.map { it.subCategoryId } + INCOME_RULES.map { it.subCategoryId }).toSet()

    /** Test için: her alt kategorinin anahtar kelimesi olan diller (yalnızca markayla bulunanlar boştur). */
    internal fun keywordLanguages(): Map<String, Set<String>> =
        RULES.associate { it.subCategoryId to it.keywords.filterValues { words -> words.isNotEmpty() }.keys } +
            INCOME_RULES.associate { it.subCategoryId to it.words.filterValues { words -> words.isNotEmpty() }.keys }

    /** Başka dilin kısa (≤3 harf) kelimeleri yanlış eşleşmeye açıktır ("hat", "su", "lot"); yalnızca İngilizce kısa kelimeler ve CJK kabul edilir. */
    private fun usableForeign(word: String, keywordLanguage: String) =
        word.length > 3 || keywordLanguage == "en" || word.any { it.code > 0x2E80 }

    /**
     * Eşleşen en uzun anahtar kelimenin kuralı; eşitlikte listede önce gelen kural kazanır.
     * En uzun eşleşme, kelime başı eşleşmesinin yan etkisini önler: "trainers" (giyim) "train" (ulaşım),
     * "gas bill" (ısınma) "gas" (yakıt), "su faturası" (su) "fatura" karşısında kazanır.
     */
    private fun longestKeyword(lower: String, language: String, weak: Boolean, foreign: Boolean): Rule? {
        var best: Rule? = null
        var bestLength = 0
        for (rule in RULES) {
            val table = if (weak) rule.weakKeywords else rule.keywords
            for ((keywordLanguage, words) in table) {
                if ((keywordLanguage == language) == foreign) continue
                for (word in words) {
                    if (word.length <= bestLength) continue
                    if (foreign && !usableForeign(word, keywordLanguage)) continue
                    if (matches(lower, word, keywordLanguage)) {
                        best = rule
                        bestLength = word.length
                    }
                }
            }
        }
        return best
    }

    /** Türkçe küçük harfte "IKEA" → "ıkea", "BIM" → "bım" olur; markalar dilden bağımsız küçük harfli metinde de aranır. */
    private fun matchesEither(lower: String, flat: String, keyword: String, language: String) =
        matches(lower, keyword, language) || matches(flat, keyword, language)

    private fun findRule(lower: String, flat: String, language: String): RuleHit? {
        // 1) Net markalar (her dilde geçerli, anahtar kelimelerden önce).
        for (rule in RULES) rule.brands.firstOrNull { matchesEither(lower, flat, it, language) }?.let { return RuleHit(rule, it) }
        // 2) Arayüz dilinin anahtar kelimeleri, 3) başka dilde konuşulduysa diğer dillerin kelimeleri.
        longestKeyword(lower, language, weak = false, foreign = false)?.let { return RuleHit(it, null) }
        longestKeyword(lower, language, weak = false, foreign = true)?.let { return RuleHit(it, null) }
        // 4) Genel kelimeler ("sipariş", "compra"): başka hiçbir kelime yoksa.
        // Başka dilin genel kelimesine bakılmaz: Portekizce "compras" (alışveriş) İspanyolca "compra" (market) değildir.
        longestKeyword(lower, language, weak = true, foreign = false)?.let { return RuleHit(it, null) }
        // 5) Günlük kelimeyle çakışan zayıf markalar en sona kalır.
        for (rule in RULES) rule.weakBrands.firstOrNull { matchesEither(lower, flat, it, language) }?.let { return RuleHit(rule, it) }
        return null
    }

    /** Çekimli ya da farklı yazılan marka adlarının açıklamaya yazılacak hâli ("w Biedronce" → "Biedronka"). */
    private val BRAND_DISPLAY = mapOf(
        "biedronce" to "Biedronka", "żabce" to "Żabka", "7-eleven" to "7-Eleven", "seven eleven" to "7-Eleven"
    )

    private class Span(val text: String, val range: IntRange)

    /** Markanın söylendiği yazılış ("BİM", "KFC", "McDonald's"); tamamen küçük harfle tanındıysa baş harfler büyütülür. */
    private fun brandSpan(text: String, flat: String, brand: String, language: String, locale: Locale): Span? {
        val index = indexOfKeyword(flat, brand.lowercase(Locale.ROOT), language)
        if (index < 0) return null
        var end = index + brand.length
        // İngilizce iyelik ekli markalar: "McDonald's", "Domino's", "Sainsbury's".
        if (end + 1 < text.length && (text[end] == '\'' || text[end] == '’') && text[end + 1] == 's' &&
            (end + 2 == text.length || !text[end + 2].isLetter())
        ) end += 2
        val raw = text.substring(index, end)
        val display = BRAND_DISPLAY[brand] ?: if (raw.none { it.isUpperCase() }) titleCase(raw, locale) else raw
        return Span(display, index until end)
    }

    // --- Mağaza adı (açıklama alanına) ---

    /** Büyük harfle başlayan özel ad kelimesi ("Starbucks", "Trader Joe's", "A101"). */
    private const val CAP_WORD = """\p{Lu}[\p{L}\p{M}\p{N}&'’.+\-]*"""

    /** Çok kelimeli mağaza adlarının bağlaçları ("Pão de Açúcar", "Marks and Spencer"). */
    private const val NAME_CONNECTOR = """(?:&|and|de|do|da|dos|das|del|della|di|du|des|van|von|der|den|la|le|el|of)"""

    /**
     * Dile özgü yer edatı + büyük harfli özel ad: "at Starbucks", "bei Lidl", "chez Carrefour", "en Mercadona",
     * "no Pão de Açúcar", "da Esselunga", "w Biedronce", "bij (de) Albert Heijn". Almancada her isim büyük
     * harfle yazıldığı için yalnızca edattan sonraki ilk kelime alınır ("bei Netto Getränke" → "Netto").
     */
    private fun latinPlaceRegex(prepositions: String, articles: String?, maxWords: Int, elided: String? = null): Regex {
        val lead = buildString {
            append("(?:(?i:").append(prepositions).append(")\\s+")
            if (elided != null) append("|(?i:").append(elided).append(")['’]")
            append(")")
            if (articles != null) append("(?:(?i:").append(articles).append(")\\s+)?")
        }
        val name = "$CAP_WORD(?:\\s+(?:$NAME_CONNECTOR\\s+)?$CAP_WORD){0,${maxWords - 1}}"
        return Regex("""(?<![\p{L}\p{N}])$lead($name)""")
    }

    private val LATIN_PLACES: Map<String, Regex> = mapOf(
        "en" to latinPlaceRegex("at|from", "the", 4),
        "de" to latinPlaceRegex("bei", null, 1),
        "fr" to latinPlaceRegex("chez", null, 4),
        "es" to latinPlaceRegex("en", "el|la|los|las", 4),
        "pt" to latinPlaceRegex("no|na|nos|nas|em", null, 4),
        "it" to latinPlaceRegex("da|dal|dalla|al|alla|presso", null, 4, elided = "all|dall"),
        "pl" to latinPlaceRegex("w|we", null, 4),
        "nl" to latinPlaceRegex("bij", "de|het", 4)
    )

    /** Türkçe: kesme işaretli bulunma/ayrılma eki alan özel ad ("Migros'ta", "Kahve Dünyası'nda", "IKEA'dan"). */
    private val TURKISH_PLACE = Regex(
        """((?:\p{Lu}[\p{L}\p{M}\p{N}&.+\-]*\s+){0,2}\p{Lu}[\p{L}\p{M}\p{N}&.+\-]*)['’](?:n?da|n?de|ta|te|n?dan|n?den|tan|ten)(?:ki)?(?![\p{L}])"""
    )

    /** Japonca: katakana/Latin ad + "で" ("セブンイレブンで"); "です/でした" ve "カードで" (ödeme aracı) sayılmaz. */
    private val JAPANESE_PLACE = Regex("""(?<![\p{IsKatakana}ー・A-Za-z0-9&'])([\p{IsKatakana}ー・A-Za-z0-9&'.\-]{2,20})で(?![すし])""")

    /** Korece: ad + "에서" ("이마트에서"). */
    private val KOREAN_PLACE = Regex("""(?<![가-힣A-Za-z0-9])([가-힣A-Za-z0-9&]{1,20})에서""")

    /** Çince: "在" + ad + fiil/sayı ("在全家买了", "在星巴克喝"); "现在/正在/不在" gibi kelimelerdeki "在" sayılmaz. */
    private val CHINESE_PLACE = Regex(
        """(?<![现現正实實存不还還自所好内內])在([^\s\d,.!?，。！？、了]{1,12}?)(?:上|里|裡)?""" +
            """(?=买|買|花|吃|喝|消费|消費|付|充|加油|购|購|刷|点|點|订|訂|办|辦|交|缴|繳|看|打|用|理发|理髮|剪|坐|搭|住|了|\d|\s|[,.!?，。！？、]|$)"""
    )
    private const val CHINESE_VERB_START = "买買花吃喝消付充加购購刷点點订訂办辦交缴繳看打用理剪坐搭住线線"

    /** Mağaza adı olmayan büyük harfli kelimeler: şehir/ülke adları, günler, bayramlar, aile ve ödeme araçları. */
    private val NOT_A_MERCHANT: Set<String> = setOf(
        // şehir ve ülke
        "istanbul", "ankara", "izmir", "antalya", "bursa", "adana", "konya", "london", "londra", "paris", "berlin", "madrid",
        "barcelona", "roma", "rome", "milano", "milan", "napoli", "lisboa", "lisbon", "porto", "amsterdam", "rotterdam",
        "utrecht", "bruxelles", "brussels", "wien", "vienna", "münchen", "munich", "hamburg", "köln", "frankfurt", "new york",
        "tokyo", "seoul", "beijing", "shanghai", "warszawa", "warszawie", "kraków", "krakowie", "gdańsku", "wrocławiu",
        "poznaniu", "polsce", "niemczech", "türkiye", "turkey", "germany", "deutschland", "france", "francia", "frankreich",
        "spain", "españa", "spanien", "italy", "italia", "italien", "portugal", "brasil", "brazil", "europe", "europa",
        "avrupa", "amerika", "america", "usa", "japan", "japonya", "korea", "china", "holland", "nederland", "almanya",
        "fransa", "ispanya", "italya", "hollanda", "ingiltere", "england", "são paulo", "rio",
        // günler, aylar, bayramlar
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday", "january", "february", "march",
        "april", "may", "june", "july", "august", "september", "october", "november", "december", "christmas", "easter",
        "weihnachten", "ostern", "noël", "navidad", "natal", "natale", "pasqua", "kerst", "kerstmis", "święta", "wielkanoc",
        "bugün", "dün", "sabah", "akşam", "öğle", "öğlen", "gece", "hafta", "pazartesi", "salı", "çarşamba", "perşembe",
        "cuma", "cumartesi",
        // aile ve kişiler
        "mom", "mum", "dad", "mama", "papa", "mommy", "daddy", "grandma", "grandpa", "anne", "annem", "baba", "babam",
        "mutter", "vater", "eltern", "freunden", "freund", "freundin", "oma", "opa", "arbeit", "kollegen", "familie",
        "nachbarn", "mère", "père", "madre", "padre", "mãe", "pai", "mamma",
        // ödeme araçları ve yerler (ja/ko/zh)
        "カード", "クレジットカード", "クレカ", "デビットカード", "現金", "ポイント", "ペイペイ", "paypay", "suica", "スイカ", "pasmo",
        "パスモ", "アプリ", "ネット", "スマホ", "ネットショップ",
        "집", "회사", "학교", "온라인", "인터넷", "밖", "시내", "여기", "거기", "저기", "동네", "길", "앱", "카드",
        "家", "网上", "網上", "网店", "網店", "线上", "線上", "这里", "這裡", "这儿", "這兒", "那里", "那裡", "外面", "公司",
        "学校", "學校", "路上", "家里", "家裡"
    )

    private fun fold(text: String) = String(CharArray(text.length) { text[it].lowercaseChar() })

    /** Tüm kuralların anahtar kelimeleri (katlanmış): genel bir kelime ("Supermarkt", "カフェ") mağaza adı sayılmaz. */
    private val ALL_KEYWORDS: Set<String> by lazy {
        RULES.flatMap { rule -> (rule.keywords.values + rule.weakKeywords.values).flatten() }.map(::fold).toSet()
    }

    private val ALL_CURRENCY_WORDS: Set<String> by lazy { CURRENCY_TERMS.map { fold(it.text) }.toSet() }

    private fun isGenericWord(word: String): Boolean {
        val key = fold(word)
        return key in ALL_KEYWORDS || key in ALL_STOP_WORDS_FOLDED || key in ALL_CURRENCY_WORDS || key in NOT_A_MERCHANT
    }

    /**
     * Cümlede mağaza söylendiyse ("Migros'ta", "at Starbucks", "セブンイレブンで") adı ve metindeki yeri; yoksa null.
     * Temkinlidir: yanlış bir mağaza adı hiç yazmamaktan kötüdür; şehir, gün, kişi ve genel kelimeler alınmaz.
     */
    private fun findMerchant(text: String, language: String): Span? {
        val candidates = mutableListOf<MatchResult>()
        // Kalıp sırası: arayüz dili, sonra Türkçe kesme işaretli ek ve İngilizce "at/from" (en yaygın karışık kullanım).
        LATIN_PLACES[language]?.let { candidates += it.findAll(text) }
        candidates += TURKISH_PLACE.findAll(text)
        if (language != "en") LATIN_PLACES["en"]?.let { candidates += it.findAll(text) }
        candidates += JAPANESE_PLACE.findAll(text)
        candidates += KOREAN_PLACE.findAll(text)
        candidates += CHINESE_PLACE.findAll(text)
        for (match in candidates) {
            val group = match.groups[1] ?: continue
            cleanMerchant(text, group.value, group.range.first)?.let { return it }
        }
        return null
    }

    private fun cleanMerchant(text: String, raw: String, start: Int): Span? {
        val cjk = raw.any { Character.UnicodeScript.of(it.code) in CJK_SCRIPTS }
        if (cjk) {
            val name = raw.trim()
            if (name.isEmpty() || isGenericWord(name)) return null
            if (CHINESE_VERB_START.indexOf(name.first()) >= 0) return null
            val from = start + raw.indexOf(name)
            return Span(name, from until from + name.length)
        }
        // Kelimeler ve konumları; sondaki noktalama atılır ("Starbucks." → "Starbucks").
        val words = Regex("""\S+""").findAll(raw).map { m ->
            val word = m.value.trimEnd('.', '\'', '’', '-', ',')
            word to (start + m.range.first)
        }.filter { it.first.isNotEmpty() }.toMutableList()
        // Baştaki dolgu kelimeleri ("Bugün Mado'da" → "Mado").
        while (words.isNotEmpty() && fold(words.first().first).let { it in ALL_STOP_WORDS_FOLDED || it in NOT_A_MERCHANT }) {
            words.removeAt(0)
        }
        if (words.isEmpty()) return null
        val name = words.joinToString(" ") { it.first }
        if (fold(name) in NOT_A_MERCHANT || words.any { fold(it.first) in NOT_A_MERCHANT }) return null
        if (name.length > MAX_MERCHANT_LENGTH || name.none { it.isLetter() }) return null
        // Tek kelimelik genel ad ("Supermarkt", "Restaurant") mağaza adı değildir.
        if (words.size == 1 && isGenericWord(name)) return null
        // Cümle başındaki büyük harf özel ad göstermez: başta duran çok kelimeli adın ilk kelimesi genelse alınmaz.
        if (words.first().second == 0 && words.size > 1 && isGenericWord(words.first().first)) return null
        val from = words.first().second
        val last = words.last()
        return Span(name, from until last.second + last.first.length)
    }

    private const val MAX_MERCHANT_LENGTH = 40

    // --- CJK ve tam genişlikli sayılar ---

    private val HAN_DIGITS = mapOf(
        '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '兩' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7,
        '八' to 8, '九' to 9, '일' to 1, '이' to 2, '삼' to 3, '사' to 4, '오' to 5, '육' to 6, '칠' to 7, '팔' to 8, '구' to 9
    )
    private val SMALL_UNITS = mapOf('十' to 10L, '百' to 100L, '千' to 1000L, '십' to 10L, '백' to 100L, '천' to 1000L)
    private val BIG_UNITS = mapOf('万' to 10_000L, '萬' to 10_000L, '만' to 10_000L, '亿' to 100_000_000L, '億' to 100_000_000L, '억' to 100_000_000L)
    private const val MONEY_UNIT_CHARS = "원円元块塊圆圓"

    /** "三千五百" → 3500, "一百零五" → 105, "十五" → 15, "오천" → 5000; çözülemezse null. */
    internal fun cjkNumeralValue(numeral: String): Long? {
        if (numeral.isEmpty()) return null
        if (numeral.none { it in SMALL_UNITS || it in BIG_UNITS }) {
            // Birimsiz yazım rakam rakam okunur ("二五〇" → 250).
            return numeral.map { HAN_DIGITS[it] ?: return null }.joinToString("").toLongOrNull()
        }
        var total = 0L
        var section = 0L
        var number = 0L
        for (c in numeral) {
            when (c) {
                in HAN_DIGITS -> number = HAN_DIGITS.getValue(c).toLong()
                in SMALL_UNITS -> {
                    section += (if (number == 0L) 1L else number) * SMALL_UNITS.getValue(c)
                    number = 0L
                }
                in BIG_UNITS -> {
                    section += number
                    total += (if (section == 0L) 1L else section) * BIG_UNITS.getValue(c)
                    section = 0L
                    number = 0L
                }
                else -> return null
            }
        }
        return total + section + number
    }

    // "五百円", "三十块", "两百元": yalnızca para birimi önünde (yoksa "一起", "十分" gibi kelimeler sayıya döner).
    private val HAN_NUMERAL_BEFORE_UNIT = Regex(
        """[零〇一二两兩三四五六七八九十百千万萬亿億]+(?=\s*(?:元|块|塊|円|圆|圓|日元|美元|美金|欧元|歐元|英镑|英鎊|港币|港幣|港元|台币|臺幣|人民币|人民幣|韩元|韓元|ドル|ユーロ|ポンド))"""
    )
    // "오천 원", "만원": birim içeren Hangul sayı + "원" ("이 원피스" sayı değildir).
    private val HANGUL_NUMERAL_BEFORE_WON = Regex("""(?<![가-힣])[일이삼사오육칠팔구]*[십백천만억][일이삼사오육칠팔구십백천만억]*(?=\s*원)""")

    /** Rakamla yazılmış CJK birimli sayılar: "1万2千円" → 12000, "3만 5천원" → 35000, "2.5万" → 25000. */
    private fun convertDigitMultipliers(s: String): String {
        val out = StringBuilder(s.length)
        var i = 0
        val number = Regex("""\d{1,3}(?:,\d{3})+(?:\.\d+)?|\d+(?:\.\d+)?""")
        fun skipSpaces(from: Int): Int {
            var k = from
            while (k < s.length && s[k] == ' ') k++
            return k
        }
        while (i < s.length) {
            // Latin harfe bitişik rakam (A101) sayı değildir; CJK harfe bitişik olabilir ("ランチ1万円").
            val startsNumber = s[i] in '0'..'9' &&
                (i == 0 || !((s[i - 1].code < 0x80 && s[i - 1].isLetterOrDigit()) || s[i - 1] == '.' || s[i - 1] == ','))
            if (startsNumber) {
                var total = java.math.BigDecimal.ZERO
                var lastUnit = Long.MAX_VALUE
                var groups = 0
                var k = i
                var end = i
                while (true) {
                    val m = number.matchAt(s, k) ?: break
                    val value = m.value.replace(",", "").toBigDecimalOrNull() ?: break
                    val afterNumber = m.range.last + 1
                    val u = skipSpaces(afterNumber)
                    val unit = if (u < s.length) BIG_UNITS[s[u]] ?: SMALL_UNITS[s[u]] else null
                    if (unit != null && unit < lastUnit) {
                        total += value * java.math.BigDecimal.valueOf(unit)
                        lastUnit = unit
                        groups++
                        end = u + 1
                        k = skipSpaces(end)
                        continue
                    }
                    // Son birimsiz kalan ("1万2000円", "3만 5000원"): bitişikse ya da ardından para birimi geliyorsa.
                    if (groups > 0 && '.' !in m.value && value < java.math.BigDecimal.valueOf(lastUnit)) {
                        val adjacent = k == end
                        val next = skipSpaces(afterNumber)
                        val beforeMoney = next < s.length && MONEY_UNIT_CHARS.indexOf(s[next]) >= 0
                        if (adjacent || beforeMoney) {
                            total += value
                            end = afterNumber
                        }
                    }
                    break
                }
                if (groups > 0) {
                    out.append(total.stripTrailingZeros().toPlainString())
                    i = end
                    continue
                }
            }
            out.append(s[i])
            i++
        }
        return out.toString()
    }

    /**
     * Tanınan metni ayrıştırmaya hazırlar: tam genişlikli rakam, harf ve noktalama ("５００円", "１，５００") ASCII'ye,
     * CJK birimli sayılar ("1万円", "3만 5천원", "五百円", "오천 원") rakama çevrilir.
     */
    /** Rakamdan sonra söylenen büyüklük kelimeleri: "2 bin", "1,5 milyon", "3 mil", "2 tysiące", "5 thousand". */
    private val WORD_MULTIPLIERS: Map<String, Long> = mapOf(
        "bin" to 1_000L, "thousand" to 1_000L, "tausend" to 1_000L, "mille" to 1_000L, "mila" to 1_000L, "mil" to 1_000L,
        "tysiąc" to 1_000L, "tysiące" to 1_000L, "tysięcy" to 1_000L, "duizend" to 1_000L,
        "milyon" to 1_000_000L, "million" to 1_000_000L, "millions" to 1_000_000L, "millionen" to 1_000_000L,
        "millón" to 1_000_000L, "millones" to 1_000_000L, "milhão" to 1_000_000L, "milhões" to 1_000_000L,
        "milione" to 1_000_000L, "milioni" to 1_000_000L, "milion" to 1_000_000L, "miliony" to 1_000_000L,
        "milionów" to 1_000_000L, "miljoen" to 1_000_000L
    )

    private val WORD_MULTIPLIER_REGEX = Regex(
        """(?<![\p{L}\d.,])(\d+(?:[.,]\d+)?)\s*(""" + WORD_MULTIPLIERS.keys.sortedByDescending { it.length }.joinToString("|") +
            """)(?![\p{L}])(?:\s+(\d{1,3})(?![\d.,]))?""",
        RegexOption.IGNORE_CASE
    )

    /** Para birimi kelimesi ya da simgesi metnin bu konumunda (baştaki boşluklardan sonra) başlıyor mu. */
    private fun currencyStartsAt(text: String, from: Int): Boolean {
        var k = from
        while (k < text.length && text[k].isWhitespace()) k++
        if (k >= text.length) return false
        val rest = fold(text.substring(k))
        return currencyMentions(rest).any { it.start == 0 }
    }

    /**
     * "2 bin 500 lira" → "2500 lira", "1,5 milyon" → "1500000". Sondaki birimsiz sayı ("2 bin 500") yalnızca
     * ardından para birimi geliyorsa ya da metin bitiyorsa eklenir. Rakamsız "bin lira" çevrilmez: "iki bin lira"
     * gibi yazıyla söylenen sayıda tutar yanlış (1000) olurdu; yanlış tutar hiç tutar olmamasından kötüdür.
     */
    private fun convertWordMultipliers(text: String, language: String): String =
        WORD_MULTIPLIER_REGEX.replace(text) { m ->
            val multiplier = WORD_MULTIPLIERS[m.groupValues[2].lowercase(Locale.ROOT)] ?: return@replace m.value
            val base = normalizeNumber(m.groupValues[1], language)?.toBigDecimalOrNull() ?: return@replace m.value
            var value = base * java.math.BigDecimal.valueOf(multiplier)
            val trailing = m.groups[3]
            var rest = ""
            if (trailing != null) {
                val after = trailing.range.last + 1
                if (after == text.length || currencyStartsAt(text, after)) value += trailing.value.toBigDecimal() else rest = " " + trailing.value
            }
            value.stripTrailingZeros().toPlainString() + rest
        }

    internal fun normalizeSpoken(spokenText: String, language: String = "en"): String {
        val ascii = String(CharArray(spokenText.length) { index ->
            val c = spokenText[index]
            when (c) {
                in '\uFF01'..'\uFF5E' -> (c.code - 0xFEE0).toChar()
                '\u3000' -> ' '
                '\uFFE5' -> '¥'
                '\uFFE6' -> '₩'
                '\uFFE1' -> '£'
                else -> c
            }
        })
        val withDigits = convertDigitMultipliers(convertWordMultipliers(ascii, language))
        val withHan = HAN_NUMERAL_BEFORE_UNIT.replace(withDigits) { m ->
            // Tek başına "一" ("一块儿" = birlikte) sayıya çevrilmez.
            if (m.value == "一") m.value else cjkNumeralValue(m.value)?.toString() ?: m.value
        }
        return HANGUL_NUMERAL_BEFORE_WON.replace(withHan) { m -> cjkNumeralValue(m.value)?.toString() ?: m.value }
    }

    /**
     * [mainCurrencyCode]: kullanıcının ana para birimi. "dolar" gibi genel bir ad birden çok para birimine
     * uyuyorsa (USD/CAD/AUD…) ana para birimi o aileden ise o seçilir.
     */
    fun parse(spokenText: String, languageCode: String, mainCurrencyCode: String? = null): Result {
        val language = languageCode.substringBefore('-').lowercase(Locale.ROOT)
        val locale = Locale.forLanguageTag(languageCode)
        val text = normalizeSpoken(spokenText.trim(), language)
        if (text.isBlank()) return Result(null, null, null, null)
        val lower = text.lowercase(locale)
        // Aynı uzunlukta küçük harf: konumlar metinle birebir örtüşür (İ → i uzunluğu değiştirmez).
        val flat = fold(text)

        val mentions = currencyMentions(flat)
        val amount = extractAmount(flat, language, mentions)
        val currency = amount?.currency?.let { resolveCurrency(it.codes, mainCurrencyCode) }

        val hit = findRule(lower, flat, language)
        // Gelir sözcüğü, marka ya da vergi kuralı yoksa gider kelimelerinin önüne geçer ("kira geliri" gelirdir,
        // "gelir vergisi" ise gider).
        val income = incomeRule(lower, language)?.takeIf { rule ->
            hit == null || (hit.brand == null &&
                // Yalnızca genel gelir kelimesi vergiye yenilir; "harçlık" (harç değil) ve "maaş" gelir kalır.
                !(hit.rule.subCategoryId == "exp_finance_taxes_fees" && rule.subCategoryId == "inc_other_miscellaneous"))
        }
        if (income != null) {
            return Result(
                amountText = amount?.text,
                title = extractTitle(text, language, locale, amount?.consumed.orEmpty()),
                categoryId = income.categoryId,
                subCategoryId = income.subCategoryId,
                currencyCode = currency,
                isIncome = true
            )
        }

        // Açıklama: fiş taramasındaki gibi mağaza adı. Önce söylenen yer ("Migros'ta", "at Starbucks"), içinde
        // bilinen marka varsa markanın adı ("w Biedronce" → "Biedronka"); yer yoksa marka; o da yoksa ilk kelimeler.
        val merchantSpan = findMerchant(text, language)?.takeIf { span -> amount?.consumed.orEmpty().none { it.overlaps(span.range) } }
        val brand = hit?.brand?.let { brandSpan(text, flat, it, language, locale) ?: Span(BRAND_DISPLAY[it] ?: titleCase(it, locale), IntRange.EMPTY) }
        val merchant = when {
            merchantSpan == null -> brand?.text
            brand != null && brand.range.overlaps(merchantSpan.range) -> brand.text
            else -> merchantSpan.text
        }
        val title = merchant ?: extractTitle(text, language, locale, amount?.consumed.orEmpty())

        return Result(
            amountText = amount?.text,
            title = title,
            categoryId = hit?.rule?.categoryId,
            subCategoryId = hit?.rule?.subCategoryId,
            currencyCode = currency,
            merchant = merchant
        )
    }

    private fun IntRange.overlaps(other: IntRange) = !isEmpty() && !other.isEmpty() && first <= other.last && other.first <= last

    /** Söylenen tutar: noktalı ondalık metni, söylendiyse para birimi ve [text] (hazırlanmış metin) içinde kapladığı aralıklar. */
    internal class SpokenAmount(val amountText: String, val currencyCode: String?, val consumed: List<IntRange>, val text: String)

    /** Sesli harcamadaki tutar çözümünün aynısı (sesle fiyat için); tutar yoksa null. */
    internal fun spokenAmount(spokenText: String, languageCode: String, mainCurrencyCode: String? = null): SpokenAmount? {
        val language = languageCode.substringBefore('-').lowercase(Locale.ROOT)
        val text = normalizeSpoken(spokenText, language)
        val flat = fold(text)
        val mentions = currencyMentions(flat)
        val amount = extractAmount(flat, language, mentions) ?: return null
        val currency = amount.currency?.let { resolveCurrency(it.codes, mainCurrencyCode) }
        return SpokenAmount(amount.text, currency, amount.consumed, text)
    }

    private fun isCjk(language: String) = language == "ja" || language == "ko" || language == "zh"

    /** Kelime başı eşleşmesi; kısa kelimelerde tam kelime, CJK dillerde alt metin. */
    internal fun matches(lowerText: String, keyword: String, language: String): Boolean =
        indexOfKeyword(lowerText, keyword.lowercase(Locale.ROOT), language) >= 0

    private fun indexOfKeyword(lowerText: String, key: String, language: String): Int {
        if (key.isEmpty()) return -1
        if (isCjk(language) || key.any { Character.UnicodeScript.of(it.code) in CJK_SCRIPTS }) return lowerText.indexOf(key)
        var index = lowerText.indexOf(key)
        while (index >= 0) {
            val startOk = index == 0 || !lowerText[index - 1].isLetterOrDigit()
            val end = index + key.length
            val endOk = end >= lowerText.length || !lowerText[end].isLetterOrDigit()
            if (startOk && (endOk || key.length > 3)) return index
            index = lowerText.indexOf(key, index + 1)
        }
        return -1
    }

    private val ALL_STOP_WORDS: Set<String> = STOP_WORDS.values.flatten().toSet()
    private val ALL_STOP_WORDS_FOLDED: Set<String> by lazy { ALL_STOP_WORDS.map(::fold).toSet() }

    private fun extractTitle(spokenText: String, language: String, locale: Locale, consumed: List<IntRange>): String? {
        // Seçilen tutar ve para birimi kelimeleri başlıktan çıkarılır (diğer kelimelere dokunulmaz).
        val cleanedChars = spokenText.toCharArray()
        consumed.forEach { range -> for (i in range) if (i in cleanedChars.indices) cleanedChars[i] = ' ' }
        val text = String(cleanedChars)
        val hasCjk = spokenText.any { Character.UnicodeScript.of(it.code) in CJK_SCRIPTS }
        if (isCjk(language) || hasCjk) {
            val noDigits = text.replace(ANY_DIGITS, " ")
            if (noDigits.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HANGUL }) {
                // Korecede kelimeler boşlukla ayrılır: ekler yalnızca kelime sonundan atılır ("카페에서" → "카페");
                // eskiden "원" her yerden silindiği için "병원" (hastane) "병" oluyordu.
                val stopKo = STOP_WORDS["ko"].orEmpty()
                return noDigits.split(Regex("""[\s,.!?]+"""))
                    .filter { it.isNotBlank() && it !in stopKo }
                    .map { token -> KOREAN_PARTICLES.firstOrNull { token.length > it.length && token.endsWith(it) }?.let { token.dropLast(it.length) } ?: token }
                    .firstOrNull { it.isNotBlank() && it !in stopKo }
            }
            val stop = STOP_WORDS[language].orEmpty() + STOP_WORDS["ja"].orEmpty() + STOP_WORDS["ko"].orEmpty() + STOP_WORDS["zh"].orEmpty()
            var cleaned = text.replace(ANY_DIGITS, " ")
            stop.forEach { cleaned = cleaned.replace(it, " ") }
            return cleaned.trim().split(Regex("\\s+")).firstOrNull { it.isNotBlank() }
        }
        // Başka dilde konuşulmuş olabilir: dolgu kelimeleri tüm dillerden çıkarılır.
        val stop = ALL_STOP_WORDS
        val words = text
            .replace(ANY_DIGITS, " ")
            // Fransızca/İtalyanca kesme: "d'assurance" → "assurance"; Türkçe ek: "Migros'ta" → "Migros".
            .replace(ELISION, "")
            .replace(Regex("""['’]\p{L}+"""), "")
            .split(Regex("""[\s.,?!:;()\-_/"€$£¥₺₩₹]+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() && it.lowercase(locale) !in stop }
        if (words.isEmpty()) return null
        return titleCase(words.take(2).joinToString(" "), locale)
    }

    private val KOREAN_PARTICLES = listOf("에서", "으로", "에", "을", "를", "의", "은", "는")
    private val ELISION = Regex("""(?i)(?<![\p{L}])(?:l|d|j|s|n|c|m|t|qu|all|dell|nell|dall|sull|un)['’](?=\p{L})""")

    private fun titleCase(text: String, locale: Locale): String =
        text.split(' ').joinToString(" ") { word -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() } }

    private val CJK_SCRIPTS = setOf(
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL
    )
}
