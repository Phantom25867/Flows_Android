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

    data class Result(
        val amountText: String?,
        val title: String?,
        val categoryId: String?,
        val subCategoryId: String?
    )

    private class Rule(
        val subCategoryId: String,
        val keywords: Map<String, List<String>>,
        val brands: List<String> = emptyList(),
        /** Genel kural (ör. "üyelik"): yalnızca başka bir kural eşleşmezse kazanır ("gym membership" → spor). */
        val generic: Boolean = false
    ) {
        val categoryId: String get() = subCategoryId.split('_').take(2).joinToString("_")
    }

    // Sıra önemlidir: ilk eşleşen kural kazanır (ör. yakıt, ısınma faturasından önce).
    private val RULES = listOf(
        Rule(
            "exp_dining_online_food",
            mapOf(
                "tr" to listOf("sipariş", "paket servis", "eve yemek"), "en" to listOf("takeaway", "takeout", "food delivery"),
                "de" to listOf("lieferung", "lieferdienst"), "fr" to listOf("livraison"), "es" to listOf("a domicilio", "pedido de comida"),
                "pt" to listOf("delivery", "entrega de comida"), "it" to listOf("consegna a domicilio"), "pl" to listOf("dostawa jedzenia"),
                "ja" to listOf("出前", "デリバリー"), "ko" to listOf("배달")
            ),
            brands = listOf("yemeksepeti", "getir yemek", "uber eats", "deliveroo", "glovo", "just eat", "ifood", "wolt", "doordash", "lieferando", "pyszne", "trendyol yemek")
        ),
        Rule(
            "exp_dining_groceries",
            mapOf(
                "tr" to listOf("market", "manav", "süpermarket", "bakkal", "kasap"), "en" to listOf("grocery", "groceries", "supermarket"),
                "de" to listOf("supermarkt", "lebensmittel", "einkauf"), "fr" to listOf("courses", "supermarché", "épicerie"),
                "es" to listOf("supermercado", "compra", "mercado"), "pt" to listOf("mercado", "supermercado", "feira"),
                "it" to listOf("spesa", "supermercato", "alimentari"), "pl" to listOf("zakupy", "spożywcze", "sklep"),
                "ja" to listOf("スーパー", "食料品", "買い物"), "ko" to listOf("마트", "장보기", "슈퍼")
            ),
            brands = listOf("migros", "bim", "a101", "şok market", "carrefour", "hakmar", "file market", "lidl", "aldi", "rewe", "edeka", "kaufland",
                "tesco", "sainsbury", "walmart", "costco", "kroger", "mercadona", "auchan", "leclerc", "intermarché", "esselunga", "conad",
                "biedronka", "żabka", "pão de açúcar", "continente", "pingo doce", "イオン", "이마트", "홈플러스")
        ),
        Rule(
            "exp_dining_cafes",
            mapOf(
                "tr" to listOf("kahve", "kafe"), "en" to listOf("coffee", "cafe", "café"), "de" to listOf("kaffee", "café"),
                "fr" to listOf("café"), "es" to listOf("café", "cafetería"), "pt" to listOf("café", "cafeteria"),
                "it" to listOf("caffè", "caffe"), "pl" to listOf("kawa", "kawiarnia"), "ja" to listOf("コーヒー", "カフェ"), "ko" to listOf("커피", "카페")
            ),
            brands = listOf("starbucks", "costa coffee", "tim hortons", "dunkin", "kahve dünyası", "espresso lab", "스타벅스", "ドトール")
        ),
        Rule(
            "exp_dining_restaurants",
            mapOf(
                "tr" to listOf("restoran", "lokanta", "yemek"), "en" to listOf("restaurant", "dinner", "lunch", "breakfast", "dining"),
                "de" to listOf("restaurant", "essen", "mittagessen", "abendessen"), "fr" to listOf("restaurant", "dîner", "déjeuner"),
                "es" to listOf("restaurante", "cena", "comida", "almuerzo"), "pt" to listOf("restaurante", "jantar", "almoço"),
                "it" to listOf("ristorante", "cena", "pranzo", "pizzeria"), "pl" to listOf("restauracja", "obiad", "kolacja"),
                "ja" to listOf("レストラン", "外食", "ランチ", "ディナー"), "ko" to listOf("식당", "외식", "점심", "저녁")
            ),
            brands = listOf("mcdonald", "burger king", "kfc", "domino", "pizza hut", "subway", "popeyes", "five guys", "chipotle", "taco bell", "wendy", "chick-fil-a")
        ),
        Rule(
            "exp_housing_rent_mortgage",
            mapOf(
                "tr" to listOf("kira", "konut kredisi"), "en" to listOf("rent", "mortgage"), "de" to listOf("miete", "hypothek"),
                "fr" to listOf("loyer", "hypothèque"), "es" to listOf("alquiler", "hipoteca"), "pt" to listOf("aluguel", "aluguer", "renda da casa"),
                "it" to listOf("affitto", "mutuo"), "pl" to listOf("czynsz", "wynajem"), "ja" to listOf("家賃"), "ko" to listOf("월세", "집세")
            )
        ),
        Rule(
            "exp_housing_dues",
            mapOf(
                "tr" to listOf("aidat"), "en" to listOf("hoa", "condo fee"), "de" to listOf("hausgeld", "nebenkosten"), "fr" to listOf("charges de copropriété"),
                "es" to listOf("comunidad"), "pt" to listOf("condomínio", "condominio"), "it" to listOf("condominio"), "pl" to listOf("wspólnota"),
                "ja" to listOf("管理費"), "ko" to listOf("관리비")
            )
        ),
        Rule(
            "exp_housing_electricity",
            mapOf(
                "tr" to listOf("elektrik"), "en" to listOf("electricity", "electric bill", "power bill"), "de" to listOf("strom"),
                "fr" to listOf("électricité"), "es" to listOf("luz", "electricidad"), "pt" to listOf("luz", "energia"),
                "it" to listOf("luce", "elettricità"), "pl" to listOf("prąd"), "ja" to listOf("電気"), "ko" to listOf("전기")
            )
        ),
        Rule(
            "exp_transport_fuel_ev_charging",
            mapOf(
                "tr" to listOf("benzin", "mazot", "akaryakıt", "yakıt", "şarj", "motorin"), "en" to listOf("gas", "gasoline", "petrol", "fuel", "charging"),
                "de" to listOf("tanken", "benzin", "diesel", "sprit"), "fr" to listOf("essence", "carburant", "gazole"),
                "es" to listOf("gasolina", "combustible", "gasóleo"), "pt" to listOf("gasolina", "combustível", "gasóleo"),
                "it" to listOf("benzina", "carburante", "gasolio"), "pl" to listOf("paliwo", "benzyna", "tankowanie"),
                "ja" to listOf("ガソリン", "給油"), "ko" to listOf("주유", "기름값")
            ),
            brands = listOf("shell", "opet", "petrol ofisi", "bp", "esso", "totalenergies", "aral", "repsol", "galp", "orlen", "chevron")
        ),
        Rule(
            "exp_housing_gas_heating",
            mapOf(
                "tr" to listOf("doğalgaz", "dogalgaz", "ısınma"), "en" to listOf("gas bill", "heating"), "de" to listOf("gas", "heizung"),
                "fr" to listOf("gaz", "chauffage"), "es" to listOf("gas", "calefacción"), "pt" to listOf("gás", "aquecimento"),
                "it" to listOf("gas", "riscaldamento"), "pl" to listOf("gaz", "ogrzewanie"), "ja" to listOf("ガス"), "ko" to listOf("가스", "난방")
            )
        ),
        Rule(
            "exp_housing_water_waste",
            mapOf(
                "tr" to listOf("su faturası"), "en" to listOf("water bill", "water utility"), "de" to listOf("wasser"), "fr" to listOf("eau"),
                "es" to listOf("agua"), "pt" to listOf("água", "agua"), "it" to listOf("acqua"), "pl" to listOf("woda"), "ja" to listOf("水道"), "ko" to listOf("수도")
            )
        ),
        Rule(
            "exp_housing_internet_tv",
            mapOf(
                "tr" to listOf("internet", "tv", "televizyon"), "en" to listOf("internet", "wifi", "cable"), "de" to listOf("internet", "wlan"),
                "fr" to listOf("internet", "box"), "es" to listOf("internet", "fibra"), "pt" to listOf("internet"), "it" to listOf("internet", "fibra"),
                "pl" to listOf("internet"), "ja" to listOf("インターネット", "ネット代"), "ko" to listOf("인터넷")
            )
        ),
        Rule(
            "exp_housing_mobile_phone",
            mapOf(
                "tr" to listOf("telefon faturası", "fatura", "hat"), "en" to listOf("phone bill", "mobile bill"), "de" to listOf("handy", "handyrechnung"),
                "fr" to listOf("forfait", "téléphone"), "es" to listOf("móvil", "teléfono"), "pt" to listOf("celular", "telemóvel"),
                "it" to listOf("telefono", "cellulare"), "pl" to listOf("telefon", "abonament"), "ja" to listOf("携帯", "スマホ代"), "ko" to listOf("통신비", "휴대폰")
            ),
            brands = listOf("turkcell", "vodafone", "türk telekom", "verizon", "at&t", "t-mobile", "movistar")
        ),
        Rule(
            "exp_housing_renovation_furniture",
            mapOf(
                "tr" to listOf("mobilya", "tamirat", "tadilat"), "en" to listOf("furniture", "renovation"), "de" to listOf("möbel", "renovierung"),
                "fr" to listOf("meubles", "travaux"), "es" to listOf("muebles", "reforma"), "pt" to listOf("móveis", "reforma"),
                "it" to listOf("mobili", "ristrutturazione"), "pl" to listOf("meble", "remont"), "ja" to listOf("家具"), "ko" to listOf("가구")
            ),
            brands = listOf("ikea", "koçtaş", "bauhaus", "leroy merlin", "home depot")
        ),
        Rule(
            "exp_transport_public_transit",
            mapOf(
                "tr" to listOf("otobüs", "metro", "tramvay", "istanbulkart", "marmaray", "vapur", "dolmuş"), "en" to listOf("bus", "subway", "metro", "train", "transit"),
                "de" to listOf("bus", "bahn", "u-bahn", "fahrkarte"), "fr" to listOf("bus", "métro", "train"), "es" to listOf("autobús", "metro", "tren"),
                "pt" to listOf("ônibus", "autocarro", "metrô", "metro", "trem", "comboio"), "it" to listOf("autobus", "metro", "treno"),
                "pl" to listOf("autobus", "metro", "tramwaj", "pociąg"), "ja" to listOf("電車", "バス", "地下鉄", "交通費"), "ko" to listOf("버스", "지하철", "교통비")
            )
        ),
        Rule(
            "exp_transport_taxi_rideshare",
            mapOf(
                "tr" to listOf("taksi"), "en" to listOf("taxi", "cab"), "de" to listOf("taxi"), "fr" to listOf("taxi"), "es" to listOf("taxi"),
                "pt" to listOf("táxi", "taxi"), "it" to listOf("taxi"), "pl" to listOf("taksówka"), "ja" to listOf("タクシー"), "ko" to listOf("택시")
            ),
            brands = listOf("uber", "bolt", "lyft", "cabify", "bitaksi", "martı", "freenow")
        ),
        Rule(
            "exp_transport_parking_tolls",
            mapOf(
                "tr" to listOf("otopark", "köprü", "hgs", "ogs", "otoyol"), "en" to listOf("parking", "toll"), "de" to listOf("parken", "parkhaus", "maut"),
                "fr" to listOf("parking", "péage"), "es" to listOf("parking", "aparcamiento", "peaje"), "pt" to listOf("estacionamento", "pedágio", "portagem"),
                "it" to listOf("parcheggio", "pedaggio"), "pl" to listOf("parking", "parkowanie"), "ja" to listOf("駐車", "高速代"), "ko" to listOf("주차", "통행료")
            )
        ),
        Rule(
            "exp_transport_maintenance_repair",
            mapOf(
                "tr" to listOf("oto servis", "araba bakım", "lastik", "tamir"), "en" to listOf("car repair", "mechanic", "oil change", "tires"),
                "de" to listOf("werkstatt", "reparatur", "reifen"), "fr" to listOf("garage", "réparation", "pneus"), "es" to listOf("taller", "mecánico", "neumáticos"),
                "pt" to listOf("oficina", "mecânico", "pneus"), "it" to listOf("officina", "meccanico", "gomme"), "pl" to listOf("mechanik", "warsztat", "opony"),
                "ja" to listOf("車検", "修理"), "ko" to listOf("정비", "수리")
            )
        ),
        Rule(
            "exp_shopping_apparel_footwear",
            mapOf(
                "tr" to listOf("giyim", "kıyafet", "ayakkabı", "elbise", "mont"), "en" to listOf("clothes", "clothing", "shoes", "jacket"),
                "de" to listOf("kleidung", "schuhe"), "fr" to listOf("vêtements", "chaussures"), "es" to listOf("ropa", "zapatos"),
                "pt" to listOf("roupa", "roupas", "sapatos"), "it" to listOf("vestiti", "scarpe", "abbigliamento"), "pl" to listOf("ubrania", "buty"),
                "ja" to listOf("服", "靴"), "ko" to listOf("옷", "신발")
            ),
            brands = listOf("zara", "h&m", "lc waikiki", "defacto", "koton", "mavi", "boyner", "uniqlo", "primark", "nike", "adidas", "mango")
        ),
        Rule(
            "exp_shopping_electronics_software",
            mapOf(
                "tr" to listOf("elektronik", "bilgisayar", "kulaklık"), "en" to listOf("electronics", "laptop", "computer", "headphones"),
                "de" to listOf("elektronik", "laptop", "computer"), "fr" to listOf("électronique", "ordinateur"), "es" to listOf("electrónica", "ordenador", "portátil"),
                "pt" to listOf("eletrônicos", "computador"), "it" to listOf("elettronica", "computer"), "pl" to listOf("elektronika", "laptop", "komputer"),
                "ja" to listOf("家電", "パソコン"), "ko" to listOf("전자제품", "노트북")
            ),
            brands = listOf("media markt", "mediamarkt", "teknosa", "vatan", "best buy", "fnac", "apple store", "saturn")
        ),
        Rule(
            "exp_shopping_cosmetics_personal_care",
            mapOf(
                "tr" to listOf("kozmetik", "parfüm", "makyaj"), "en" to listOf("cosmetics", "makeup", "perfume", "skincare"), "de" to listOf("kosmetik", "drogerie", "parfum"),
                "fr" to listOf("cosmétiques", "maquillage", "parfum"), "es" to listOf("cosméticos", "maquillaje", "perfume"), "pt" to listOf("cosméticos", "maquiagem", "perfume"),
                "it" to listOf("cosmetici", "trucco", "profumo"), "pl" to listOf("kosmetyki", "perfumy"), "ja" to listOf("化粧品"), "ko" to listOf("화장품")
            ),
            brands = listOf("rossmann", "watsons", "gratis", "sephora", "douglas", "boots", "dm drogerie", "올리브영")
        ),
        Rule(
            "exp_shopping_hair_salon",
            mapOf(
                "tr" to listOf("kuaför", "berber"), "en" to listOf("haircut", "barber", "hair salon"), "de" to listOf("friseur"), "fr" to listOf("coiffeur"),
                "es" to listOf("peluquería", "barbero"), "pt" to listOf("cabeleireiro", "barbeiro"), "it" to listOf("parrucchiere", "barbiere"),
                "pl" to listOf("fryzjer"), "ja" to listOf("美容院", "床屋"), "ko" to listOf("미용실")
            )
        ),
        Rule(
            "exp_subscriptions_streaming_media",
            emptyMap(),
            brands = listOf("netflix", "spotify", "youtube", "disney", "prime video", "hbo", "max", "apple music", "apple tv", "deezer", "exxen", "blutv", "gain")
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
                "pl" to listOf("subskrypcja"), "ja" to listOf("サブスク", "会費"), "ko" to listOf("구독", "멤버십")
            ),
            generic = true
        ),
        Rule(
            "exp_health_pharmacy_medicine",
            mapOf(
                "tr" to listOf("eczane", "ilaç"), "en" to listOf("pharmacy", "medicine", "drugstore", "prescription"), "de" to listOf("apotheke", "medikament"),
                "fr" to listOf("pharmacie", "médicament"), "es" to listOf("farmacia", "medicamento"), "pt" to listOf("farmácia", "remédio", "medicamento"),
                "it" to listOf("farmacia", "medicina"), "pl" to listOf("apteka", "leki"), "ja" to listOf("薬局", "薬"), "ko" to listOf("약국", "약")
            ),
            brands = listOf("walgreens", "cvs", "rite aid")
        ),
        Rule(
            "exp_health_doctor_dentist",
            mapOf(
                "tr" to listOf("doktor", "hastane", "diş", "muayene"), "en" to listOf("doctor", "hospital", "dentist", "clinic"),
                "de" to listOf("arzt", "zahnarzt", "krankenhaus"), "fr" to listOf("médecin", "docteur", "dentiste", "hôpital"),
                "es" to listOf("médico", "doctor", "dentista", "hospital"), "pt" to listOf("médico", "dentista", "hospital", "consulta"),
                "it" to listOf("medico", "dentista", "ospedale"), "pl" to listOf("lekarz", "dentysta", "szpital"), "ja" to listOf("病院", "歯医者"), "ko" to listOf("병원", "치과")
            )
        ),
        Rule(
            "exp_health_sports_fitness",
            mapOf(
                "tr" to listOf("spor salonu", "fitness", "spor"), "en" to listOf("gym", "fitness"), "de" to listOf("fitnessstudio", "sport"),
                "fr" to listOf("salle de sport", "sport"), "es" to listOf("gimnasio"), "pt" to listOf("academia", "ginásio"), "it" to listOf("palestra"),
                "pl" to listOf("siłownia"), "ja" to listOf("ジム"), "ko" to listOf("헬스장")
            )
        ),
        Rule(
            "exp_health_eyewear_medical_devices",
            mapOf(
                "tr" to listOf("gözlük", "lens"), "en" to listOf("glasses", "contact lenses", "optician"), "de" to listOf("brille", "kontaktlinsen"),
                "fr" to listOf("lunettes"), "es" to listOf("gafas", "lentillas"), "pt" to listOf("óculos"), "it" to listOf("occhiali"),
                "pl" to listOf("okulary"), "ja" to listOf("眼鏡", "メガネ"), "ko" to listOf("안경")
            )
        ),
        Rule(
            "exp_lifestyle_flights_lodging",
            mapOf(
                "tr" to listOf("uçak", "otel", "tatil", "uçuş"), "en" to listOf("flight", "hotel", "vacation", "holiday"), "de" to listOf("flug", "hotel", "urlaub"),
                "fr" to listOf("vol", "hôtel", "vacances"), "es" to listOf("vuelo", "hotel", "vacaciones"), "pt" to listOf("voo", "hotel", "férias"),
                "it" to listOf("volo", "hotel", "vacanza"), "pl" to listOf("lot", "hotel", "wakacje"), "ja" to listOf("航空券", "ホテル", "旅行"), "ko" to listOf("항공권", "호텔", "여행")
            ),
            brands = listOf("airbnb", "booking", "pegasus", "thy", "ryanair", "easyjet", "lufthansa", "expedia")
        ),
        Rule(
            "exp_lifestyle_cinema_concert_events",
            mapOf(
                "tr" to listOf("sinema", "konser", "bilet", "tiyatro"), "en" to listOf("movie", "cinema", "concert", "ticket", "theater"),
                "de" to listOf("kino", "konzert", "theater"), "fr" to listOf("cinéma", "concert", "théâtre"), "es" to listOf("cine", "concierto", "entradas", "teatro"),
                "pt" to listOf("cinema", "show", "ingresso", "teatro"), "it" to listOf("cinema", "concerto", "biglietto", "teatro"),
                "pl" to listOf("kino", "koncert", "bilet", "teatr"), "ja" to listOf("映画", "コンサート"), "ko" to listOf("영화", "콘서트")
            )
        ),
        Rule(
            "exp_lifestyle_hobbies_games",
            mapOf(
                "tr" to listOf("oyun", "hobi"), "en" to listOf("game", "gaming", "hobby"), "de" to listOf("spiel", "hobby"), "fr" to listOf("jeu", "loisir"),
                "es" to listOf("juego", "hobby"), "pt" to listOf("jogo"), "it" to listOf("gioco", "hobby"), "pl" to listOf("gra", "hobby"),
                "ja" to listOf("ゲーム", "趣味"), "ko" to listOf("게임", "취미")
            ),
            brands = listOf("steam", "playstation", "xbox", "nintendo")
        ),
        Rule(
            "exp_lifestyle_books_publications",
            mapOf(
                "tr" to listOf("kitap", "dergi"), "en" to listOf("book", "books", "magazine"), "de" to listOf("buch", "bücher", "zeitschrift"),
                "fr" to listOf("livre", "magazine"), "es" to listOf("libro", "revista"), "pt" to listOf("livro", "revista"), "it" to listOf("libro", "rivista"),
                "pl" to listOf("książka", "czasopismo"), "ja" to listOf("本", "雑誌"), "ko" to listOf("책", "잡지")
            )
        ),
        Rule(
            "exp_finance_taxes_fees",
            mapOf(
                "tr" to listOf("vergi", "harç", "ceza"), "en" to listOf("tax", "taxes", "fine"), "de" to listOf("steuer", "gebühr", "bußgeld"),
                "fr" to listOf("impôt", "taxe", "amende"), "es" to listOf("impuesto", "multa"), "pt" to listOf("imposto", "multa"), "it" to listOf("tasse", "multa"),
                "pl" to listOf("podatek", "mandat"), "ja" to listOf("税金"), "ko" to listOf("세금")
            )
        ),
        Rule(
            "exp_finance_debt_loan_payments",
            mapOf(
                "tr" to listOf("kredi", "taksit", "borç"), "en" to listOf("loan", "installment", "debt"), "de" to listOf("kredit", "rate", "schulden"),
                "fr" to listOf("crédit", "prêt", "mensualité"), "es" to listOf("préstamo", "cuota", "deuda"), "pt" to listOf("empréstimo", "parcela", "dívida", "prestação"),
                "it" to listOf("prestito", "rata", "debito"), "pl" to listOf("rata", "pożyczka", "kredyt"), "ja" to listOf("ローン", "返済"), "ko" to listOf("대출", "할부")
            )
        ),
        Rule(
            "exp_finance_insurance",
            mapOf(
                "tr" to listOf("sigorta", "kasko"), "en" to listOf("insurance"), "de" to listOf("versicherung"), "fr" to listOf("assurance"),
                "es" to listOf("seguro"), "pt" to listOf("seguro"), "it" to listOf("assicurazione"), "pl" to listOf("ubezpieczenie"),
                "ja" to listOf("保険"), "ko" to listOf("보험")
            )
        ),
        Rule(
            "exp_family_education_courses",
            mapOf(
                "tr" to listOf("okul", "kurs", "eğitim", "dershane"), "en" to listOf("school", "courses", "online course", "tuition"), "de" to listOf("schule", "kurs", "studium"),
                "fr" to listOf("école", "cours", "formation"), "es" to listOf("colegio", "escuela", "curso", "matrícula"), "pt" to listOf("escola", "curso", "faculdade"),
                "it" to listOf("scuola", "corso", "università"), "pl" to listOf("szkoła", "kurs", "studia"), "ja" to listOf("学費", "塾"), "ko" to listOf("학원", "학비")
            )
        ),
        Rule(
            "exp_family_child_care",
            mapOf(
                "tr" to listOf("kreş", "bakıcı", "bebek bezi"), "en" to listOf("daycare", "babysitter", "diapers"), "de" to listOf("kita", "babysitter", "windeln"),
                "fr" to listOf("crèche", "nounou", "couches"), "es" to listOf("guardería", "pañales"), "pt" to listOf("creche", "fraldas"),
                "it" to listOf("asilo nido", "pannolini"), "pl" to listOf("żłobek", "przedszkole", "pieluchy"), "ja" to listOf("保育園", "おむつ"), "ko" to listOf("어린이집", "기저귀")
            )
        ),
        Rule(
            "exp_family_pets_vet",
            mapOf(
                "tr" to listOf("kedi", "köpek", "veteriner", "mama"), "en" to listOf("vet", "pet", "dog", "cat"), "de" to listOf("tierarzt", "hund", "katze"),
                "fr" to listOf("vétérinaire", "chien", "chat"), "es" to listOf("veterinario", "perro", "gato"), "pt" to listOf("veterinário", "cachorro", "cão", "gato"),
                "it" to listOf("veterinario", "cane", "gatto"), "pl" to listOf("weterynarz", "pies", "kot"), "ja" to listOf("ペット", "動物病院"), "ko" to listOf("동물병원", "반려동물")
            )
        ),
        Rule(
            "exp_family_gifts_donations",
            mapOf(
                "tr" to listOf("hediye", "bağış"), "en" to listOf("gift", "donation", "present"), "de" to listOf("geschenk", "spende"),
                "fr" to listOf("cadeau", "don"), "es" to listOf("regalo", "donación"), "pt" to listOf("presente", "doação"), "it" to listOf("regalo", "donazione"),
                "pl" to listOf("prezent", "darowizna"), "ja" to listOf("プレゼント", "寄付"), "ko" to listOf("선물", "기부")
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
            "eine", "und", "mit", "euro", "cent", "dollar", "franken", "ich", "habe", "zum", "zur"),
        "fr" to setOf("aujourd'hui", "hier", "dépensé", "payé", "acheté", "pour", "chez", "au", "à", "le", "la", "les", "un", "une", "et",
            "de", "du", "des", "euros", "euro", "centimes", "dollars", "j'ai", "en"),
        "es" to setOf("hoy", "ayer", "gasté", "pagué", "compré", "para", "en", "el", "la", "los", "las", "un", "una", "y", "de", "del",
            "euros", "euro", "pesos", "dólares", "céntimos", "con", "por"),
        "pt" to setOf("hoje", "ontem", "gastei", "paguei", "comprei", "para", "no", "na", "em", "o", "a", "os", "as", "um", "uma", "e",
            "de", "do", "da", "reais", "real", "euros", "euro", "centavos", "com"),
        "it" to setOf("oggi", "ieri", "speso", "pagato", "comprato", "per", "al", "alla", "in", "il", "lo", "la", "i", "gli", "le", "un",
            "una", "e", "di", "del", "della", "euro", "centesimi", "ho", "con"),
        "pl" to setOf("dzisiaj", "dziś", "wczoraj", "wydałem", "wydałam", "zapłaciłem", "zapłaciłam", "kupiłem", "kupiłam", "za", "w", "na",
            "do", "i", "z", "złotych", "złote", "zł", "groszy", "euro"),
        "ja" to setOf("円", "で", "に", "を", "の", "は", "今日", "昨日", "払った", "買った"),
        "ko" to setOf("원", "에서", "에", "을", "를", "의", "은", "는", "오늘", "어제")
    )

    // Fransızca/Lehçe tanıma binlikleri bölünmez boşlukla yazabilir ("1 250"); normal boşluk ayrı sayı sayılır.
    private val NUMBER = Regex("""\d{1,3}(?:[  ]\d{3})+(?:[.,]\d+)?|\d+(?:[.,]\d+)*""")

    /** Tutarın para tutarı olduğunu gösteren kelimeler (sayıdan hemen sonra gelir). */
    private val CURRENCY_WORDS = setOf(
        "dollar", "dollars", "bucks", "euro", "euros", "pound", "pounds", "quid", "lira", "liras", "tl", "yen", "won",
        "franc", "francs", "franken", "real", "reais", "peso", "pesos", "zł", "złotych", "złote", "zloty", "usd", "eur", "gbp", "try",
        "円", "원", "엔"
    )

    /** Ondalık kısmı ayrı söylenen birimler: "12 dollars and 50 cents". */
    private val CENT_WORDS = setOf("cent", "cents", "kuruş", "centime", "centimes", "céntimo", "céntimos", "centavo", "centavos", "centesimi", "groszy", "grosze")

    private val CURRENCY_SYMBOLS = "$€£¥₺₩₹"

    fun parse(spokenText: String, languageCode: String): Result {
        val language = languageCode.substringBefore('-').lowercase(Locale.ROOT)
        val locale = Locale.forLanguageTag(languageCode)
        val lower = spokenText.lowercase(locale)

        val brandHit = RULES.firstNotNullOfOrNull { rule -> rule.brands.firstOrNull { matches(lower, it, language) }?.let { rule to it } }
        val rule = brandHit?.first ?: bestKeywordRule(lower, language)

        val title = brandHit?.second?.let { brand -> titleCase(brand, locale) } ?: extractTitle(spokenText, language, locale)

        return Result(
            amountText = extractAmount(spokenText, lower, brandHit?.second),
            title = title,
            categoryId = rule?.categoryId,
            subCategoryId = rule?.subCategoryId
        )
    }

    /**
     * En özel eşleşme kazanır: daha uzun anahtar kelime ("gas bill") kısa olanı ("gas") yener; eşitlikte
     * listedeki sıra geçerlidir. Genel kurallar ("membership") yalnızca başka kural yoksa seçilir.
     */
    private fun bestKeywordRule(lower: String, language: String): Rule? {
        val hits = RULES.mapNotNull { r ->
            r.keywords[language].orEmpty().filter { matches(lower, it, language) }.maxOfOrNull { it.length }?.let { r to it }
        }
        val specific = hits.filterNot { it.first.generic }.ifEmpty { hits }
        return specific.maxByOrNull { it.second }?.first
    }

    /**
     * Tutarı bulur. Marka adındaki sayılar ("Microsoft 365", "A101") ve harfe bitişik sayılar atlanır;
     * para birimi işaretiyle ($20) ya da kelimesiyle (20 dollars) gelen sayı adetten ("3 coffees") önce gelir.
     * Sonuç noktalı ondalıkla düz yazılır ("1250.50"): virgül/nokta binlik mi ondalık mı, burada çözülür.
     */
    private fun extractAmount(spokenText: String, lower: String, brand: String?): String? {
        val brandRange = brand?.let { b -> lower.indexOf(b.lowercase(Locale.ROOT)).takeIf { it >= 0 }?.let { it until it + b.length } }
        val candidates = NUMBER.findAll(spokenText).filter { m ->
            // Yalnızca alfabe harflerine bitişik sayılar (A101, 3G) tutar değildir; Japonca/Korece boşluksuz yazılır.
            val glued = (m.range.first > 0 && isAlphabetLetter(spokenText[m.range.first - 1])) ||
                (m.range.last + 1 < spokenText.length && isAlphabetLetter(spokenText[m.range.last + 1]))
            val inBrand = brandRange != null && m.range.first in brandRange
            !glued && !inBrand
        }.toList()
        if (candidates.isEmpty()) return null

        fun nextWord(from: Int): Pair<String, Int>? {
            val m = Regex("""^[\s ]*([\p{L}$CURRENCY_SYMBOLS]+)""").find(lower.substring(from)) ?: return null
            return m.groupValues[1] to (from + m.range.last + 1)
        }
        fun hasCurrency(m: MatchResult): Boolean {
            val before = spokenText.substring(0, m.range.first).trimEnd()
            if (before.isNotEmpty() && before.last() in CURRENCY_SYMBOLS) return true
            val after = spokenText.substring(m.range.last + 1).trimStart()
            if (after.isNotEmpty() && after.first() in CURRENCY_SYMBOLS) return true
            val word = nextWord(m.range.last + 1)?.first ?: return false
            return word in CURRENCY_WORDS || CURRENCY_WORDS.any { isCjkChar(it.first()) && word.startsWith(it) }
        }

        val chosen = candidates.firstOrNull(::hasCurrency) ?: candidates.first()
        var amount = normalizeNumber(chosen.value) ?: return null

        // "12 dollars and 50 cents": ondalık kısım ayrı söylenmişse eklenir.
        if (!amount.contains('.')) {
            var cursor = chosen.range.last + 1
            nextWord(cursor)?.takeIf { it.first in CURRENCY_WORDS }?.let { cursor = it.second }
            nextWord(cursor)?.takeIf { it.first in setOf("and", "und", "et", "y", "e", "i", "ve") }?.let { cursor = it.second }
            val centMatch = Regex("""^[\s ]*(\d{1,2})[\s ]+(\p{L}+)""").find(lower.substring(cursor))
            if (centMatch != null && centMatch.groupValues[2] in CENT_WORDS) {
                amount += "." + centMatch.groupValues[1].padStart(2, '0')
            }
        }
        return amount
    }

    /**
     * "1,250" / "1.250" / "1,250.50" / "1.250,50" / "12,50" / "1 250" → noktalı düz sayı.
     * Tek ayırıcı ve ardından tam 3 hane varsa binliktir (konuşulan tutarlarda 3 haneli kuruş olmaz);
     * aksi halde ondalıktır. İki farklı ayırıcı varsa sondaki ondalıktır.
     */
    internal fun normalizeNumber(raw: String): String? {
        val text = raw.replace(" ", "").replace(" ", "")
        val lastComma = text.lastIndexOf(',')
        val lastDot = text.lastIndexOf('.')
        val result = when {
            lastComma >= 0 && lastDot >= 0 -> {
                val decimalSep = if (lastComma > lastDot) ',' else '.'
                val groupSep = if (decimalSep == ',') '.' else ','
                text.replace(groupSep.toString(), "").replace(decimalSep, '.')
            }
            lastComma >= 0 || lastDot >= 0 -> {
                val sep = if (lastComma >= 0) ',' else '.'
                val parts = text.split(sep)
                if (parts.size > 2 || parts.last().length == 3) parts.joinToString("") else parts.joinToString(".")
            }
            else -> text
        }
        return result.takeIf { it.toBigDecimalOrNull() != null }
    }

    private fun isCjk(language: String) = language == "ja" || language == "ko" || language == "zh"

    private fun isCjkChar(c: Char) = Character.UnicodeScript.of(c.code) in CJK_SCRIPTS

    private fun isAlphabetLetter(c: Char) = c.isLetter() &&
        Character.UnicodeScript.of(c.code) in setOf(Character.UnicodeScript.LATIN, Character.UnicodeScript.CYRILLIC, Character.UnicodeScript.GREEK)

    /** İngilizcede kelimeye eklenebilecek çekim ekleri: "train" → "trains" olur ama "training" olmaz. */
    private val ENGLISH_SUFFIXES = setOf("s", "es")

    /**
     * Kelime başı eşleşmesi; kısa kelimelerde tam kelime, CJK dillerde alt metin. Eklemeli dillerde
     * (Türkçe vb.) uzun kelimeler ek alabilir ("marketten"); İngilizcede yalnızca çoğul eki kabul edilir,
     * yoksa "rent" → "rental", "train" → "training" gibi yanlış eşleşmeler olur.
     */
    internal fun matches(lowerText: String, keyword: String, language: String): Boolean {
        val key = keyword.lowercase(Locale.ROOT)
        if (isCjk(language) || key.any { Character.UnicodeScript.of(it.code) in CJK_SCRIPTS }) return lowerText.contains(key)
        var index = lowerText.indexOf(key)
        while (index >= 0) {
            val startOk = index == 0 || !lowerText[index - 1].isLetterOrDigit()
            val end = index + key.length
            val endOk = end >= lowerText.length || !lowerText[end].isLetterOrDigit()
            val suffixOk = if (language == "en") {
                val suffix = lowerText.substring(end).takeWhile { it.isLetterOrDigit() }
                suffix in ENGLISH_SUFFIXES
            } else key.length > 3
            if (startOk && (endOk || suffixOk)) return true
            index = lowerText.indexOf(key, index + 1)
        }
        return false
    }

    private val CJK_SCRIPTS = setOf(
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL
    )

    private fun extractTitle(spokenText: String, language: String, locale: Locale): String? {
        val stop = STOP_WORDS[language].orEmpty()
        if (isCjk(language)) {
            var cleaned = spokenText.replace(NUMBER, " ")
            stop.forEach { cleaned = cleaned.replace(it, " ") }
            return cleaned.trim().split(Regex("\\s+")).firstOrNull { it.isNotBlank() }
        }
        val words = spokenText
            .replace(NUMBER, " ")
            .replace(Regex("""['’]\p{L}+"""), "")
            .split(Regex("""[\s.,?!:;()\-_/"€$£¥₺₩₹]+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() && it.lowercase(locale) !in stop }
        if (words.isEmpty()) return null
        return titleCase(words.take(2).joinToString(" "), locale)
    }

    private fun titleCase(text: String, locale: Locale): String =
        text.split(' ').joinToString(" ") { word -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() } }
}
