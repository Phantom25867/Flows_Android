package com.gokhan.goflows.data.family

import com.gokhan.goflows.data.cloud.CloudModels
import com.gokhan.goflows.data.currency.ExchangeRates
import com.gokhan.goflows.data.local.entity.TransactionEntity
import com.gokhan.goflows.data.model.TransactionType
import java.math.BigDecimal
import java.security.SecureRandom
import java.util.Calendar
import java.util.Locale
import java.util.Random
import java.util.TimeZone

/**
 * Aile bütçesinin saf modelleri ve Firestore dönüşümleri (Android bağımlılığı yok, JVM testli).
 *
 * Alanlar ve sınırlar Flows_Web deposundaki `docs/veri-modeli.md` → "Aile bütçesi" ve
 * `firestore.rules` (match /households, /invites) ile birebir aynıdır:
 * - `households/{hid}`: ad, yönetici, üyeler (en çok 6), üye adları, ailenin para birimi,
 *   ayrılan/çıkarılan üyelerin adları (`formerNames`, en çok 50)
 * - `households/{hid}/transactions/{txId}`: kişisel işlem alanları + `createdBy`; hesap her zaman `"family"`,
 *   kategori yalnızca yerleşik kategori, transfer yok
 * - `households/{hid}/budget/current`: aile limitleri (ailenin para biriminde), birikim alanları 0
 * - `invites/{code}`: 6 karakterlik davet kodu, en çok 7 gün geçerli
 *
 * `updatedAt` (sunucu zaman damgası) ve `FieldValue` kullanan güncellemeler [FamilyRepository] içindedir.
 */
object FamilyModels {

    const val MAX_MEMBERS = 6
    const val FAMILY_ACCOUNT_ID = "family"
    const val MAX_NAME_LENGTH = 60
    const val MAX_MEMBER_NAME_LENGTH = 100

    /** Kurallardaki sınır: en çok 50 eski üye adı (`formerNames`) saklanır. */
    const val MAX_FORMER_NAMES = 50

    const val INVITE_LENGTH = 6

    /** Davet kodu alfabesi: `A–Z` ve `2–9`; karışan `0 O 1 I L` yok (kurallar: `^[A-HJKMNP-Z2-9]{6}$`). */
    const val INVITE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    /** Kurallar en çok 7 gün kabul eder; cihaz saati biraz ileride olsa da reddedilmesin diye pay bırakılır. */
    const val INVITE_VALIDITY_MILLIS = 7L * 24 * 60 * 60 * 1000 - 10L * 60 * 1000

    private val INVITE_PATTERN = Regex("^[A-HJKMNP-Z2-9]{6}$")
    private val CURRENCY_CODE = Regex("^[A-Z]{3}$")

    /** Aile işlemlerinde kullanılabilen yerleşik gider kategorileri (uygulamadaki sırayla). */
    val EXPENSE_CATEGORY_IDS = listOf(
        "exp_dining", "exp_housing", "exp_transport", "exp_shopping", "exp_subscriptions",
        "exp_health", "exp_lifestyle", "exp_finance", "exp_family", "exp_general"
    )

    /** Aile işlemlerinde kullanılabilen yerleşik gelir kategorileri. */
    val INCOME_CATEGORY_IDS = listOf(
        "inc_salary", "inc_business", "inc_investments", "inc_rental", "inc_digital", "inc_benefits", "inc_other"
    )

    const val FALLBACK_EXPENSE_CATEGORY = "exp_general"
    const val FALLBACK_INCOME_CATEGORY = "inc_other"

    /** Ailenin ortak dönem başlangıç günü sınırları (kişisel `budgetStartDay` ile aynı: 1–28). */
    const val MIN_PERIOD_START_DAY = 1
    const val MAX_PERIOD_START_DAY = 28

    /** Yerleşik alt kategori kimliği: `<yerleşik kategori>_<küçük harf ve alt çizgi>` (özel alt kategoriler `custom_sub_…`). */
    private val BUILT_IN_SUB_SUFFIX = Regex("^[a-z_]+$")

    // ---------- Aile belgesi ----------

    data class Household(
        val id: String,
        val name: String,
        val ownerUid: String,
        val memberUids: List<String>,
        val memberNames: Map<String, String>,
        val mainCurrency: String,
        val joinCode: String?,
        val createdAt: Long,
        /** Ailenin ortak dönem başlangıç günü (1–28); eski ailelerde yok (null), üyenin kendi günü kullanılır. */
        val periodStartDay: Int? = null,
        /** Ayrılan ya da çıkarılan üyelerin adları (uid → ad): eklediği kayıtlarda adı görünmeye devam eder. */
        val formerNames: Map<String, String> = emptyMap()
    ) {
        val isFull: Boolean get() = memberUids.size >= MAX_MEMBERS

        fun isOwner(uid: String): Boolean = ownerUid == uid

        /** Aile dönemlerinde kullanılacak gün: ailenin günü, yoksa üyenin kişisel bütçe başlangıç günü. */
        fun periodStartDayOr(personalStartDay: Int): Int =
            periodStartDay ?: personalStartDay.coerceIn(MIN_PERIOD_START_DAY, MAX_PERIOD_START_DAY)

        /** Kaydı yalnızca ekleyen üye ya da yönetici düzenleyip silebilir. */
        fun canEdit(tx: FamilyTransaction, uid: String): Boolean =
            uid.isNotBlank() && (tx.createdBy == uid || isOwner(uid))

        /** Aile limitlerini yalnızca yönetici değiştirir ve siler (kurallar da böyle). */
        fun canEditLimits(uid: String): Boolean = uid.isNotBlank() && isOwner(uid)

        fun isMember(uid: String): Boolean = uid in memberUids

        /** Üyenin görünen adı; ayrılmış üyede ya da ad yoksa null. */
        fun nameOf(uid: String): String? = memberNames[uid]?.takeIf { it.isNotBlank() && uid in memberUids }

        /**
         * Kaydı ekleyenin görünen adı: üyenin adı; adı olmayan üyede [NameLabels.unnamedMember];
         * ayrılmış üyede saklanan eski adı ("Cem (eski üye)"), o da yoksa [NameLabels.formerMember].
         */
        fun displayNameOf(uid: String, labels: NameLabels): String {
            memberNames[uid]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
            if (uid in memberUids) return labels.unnamedMember
            val former = formerNames[uid]?.trim()?.takeIf { it.isNotEmpty() }
            return if (former != null) labels.formerNamed(former) else labels.formerMember
        }

        /**
         * Yönetici ayrılırken yöneticiliği alacak üye: kalanların en eskisi. `memberUids` katılma
         * sırasıyla tutulur (`arrayUnion` sona ekler), bu yüzden listedeki ilk diğer üye en eskisidir.
         */
        fun successorFor(uid: String): String? = memberUids.firstOrNull { it != uid }
    }

    /** Üye adlarının çevirileri: arayüz katmanı verir (bu dosya Android kaynaklarına bağlı değil). */
    data class NameLabels(
        /** Adı olmayan (güncel) üye, ör. "Üye". */
        val unnamedMember: String,
        /** Adı saklanmamış eski üye, ör. "Eski üye". */
        val formerMember: String,
        /** Adı saklanmış eski üye, ör. "Cem" → "Cem (eski üye)". */
        val formerNamed: (String) -> String
    )

    fun householdFromMap(docId: String, d: Map<String, Any?>): Household? {
        val name = (d["name"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val owner = (d["ownerUid"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val members = (d["memberUids"] as? List<*>)?.mapNotNull { it as? String }?.distinct().orEmpty()
        if (members.isEmpty()) return null
        return Household(
            id = docId,
            name = name,
            ownerUid = owner,
            memberUids = members,
            memberNames = stringMap(d["memberNames"]),
            mainCurrency = (d["mainCurrency"] as? String)?.takeIf { CURRENCY_CODE.matches(it) } ?: "TRY",
            joinCode = (d["joinCode"] as? String)?.takeIf { it.isNotBlank() },
            createdAt = (d["createdAt"] as? Number)?.toLong() ?: 0L,
            periodStartDay = parsePeriodStartDay(d["periodStartDay"]),
            formerNames = stringMap(d["formerNames"])
        )
    }

    /** Belgedeki bir haritanın yalnızca metin anahtar ve metin değerli girdileri (bozuk girdiler atlanır). */
    private fun stringMap(value: Any?): Map<String, String> =
        (value as? Map<*, *>)
            ?.mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? String)?.let { key to it } } }
            ?.toMap().orEmpty()

    /** Belgedeki `periodStartDay`: 1–28 arası tam sayı değilse (yok, bozuk, aralık dışı) null. */
    fun parsePeriodStartDay(value: Any?): Int? {
        val number = value as? Number ?: return null
        val asDouble = number.toDouble()
        if (!asDouble.isFinite() || asDouble != Math.floor(asDouble)) return null
        val day = number.toLong()
        return if (day in MIN_PERIOD_START_DAY..MAX_PERIOD_START_DAY) day.toInt() else null
    }

    /** Yazılacak dönem günü: 1–28 aralığına sıkıştırılır. */
    fun clampPeriodStartDay(day: Int): Int = day.coerceIn(MIN_PERIOD_START_DAY, MAX_PERIOD_START_DAY)

    fun cleanFamilyName(name: String): String = name.trim().take(MAX_NAME_LENGTH)

    fun cleanMemberName(name: String): String = name.trim().take(MAX_MEMBER_NAME_LENGTH)

    /**
     * Yeni aile belgesi: kuran kişi tek üye ve yöneticidir, `joinCode` yazılmaz (kurallar oluştururken
     * reddeder). Dönem başlangıcı kurucunun kişisel bütçe başlangıç günüdür (1–28).
     * `updatedAt` yazım sırasında eklenir.
     */
    fun newHouseholdMap(
        id: String,
        name: String,
        ownerUid: String,
        ownerName: String,
        mainCurrency: String,
        createdAt: Long,
        periodStartDay: Int = MIN_PERIOD_START_DAY
    ): Map<String, Any?> = mapOf(
        "id" to id,
        "name" to cleanFamilyName(name).ifEmpty { "?" },
        "ownerUid" to ownerUid,
        "memberUids" to listOf(ownerUid),
        "memberNames" to mapOf(ownerUid to cleanMemberName(ownerName)),
        "mainCurrency" to (mainCurrency.uppercase().takeIf { CURRENCY_CODE.matches(it) } ?: "TRY"),
        "periodStartDay" to clampPeriodStartDay(periodStartDay),
        "createdAt" to createdAt.coerceAtLeast(0L),
        "updatedBy" to CloudModels.SOURCE
    )

    /** `updateDoc` ile tek üyenin adını yazmak/silmek için alan yolu (`memberNames.<uid>`). */
    fun memberNameField(uid: String): String = "memberNames.$uid"

    /** `updateDoc` ile ayrılan üyenin eski adını yazmak için alan yolu (`formerNames.<uid>`). */
    fun formerNameField(uid: String): String = "formerNames.$uid"

    /**
     * Üye ayrılırken ya da çıkarılırken saklanacak eski adı (kırpılmış, en çok 100 karakter); adı yoksa
     * ya da 50 eski ad dolduysa (bu uid zaten kayıtlı değilse) null. Hesap silinirken ad saklanmaz.
     */
    fun formerNameToKeep(household: Household, uid: String): String? {
        val name = household.memberNames[uid]?.let(::cleanMemberName)?.takeIf { it.isNotEmpty() } ?: return null
        if (uid !in household.formerNames && household.formerNames.size >= MAX_FORMER_NAMES) return null
        return name
    }

    // ---------- Aile işlemleri ----------

    /** Aile işlemi: kişisel işlem alanları + ekleyen üyenin uid'i. */
    data class FamilyTransaction(val entity: TransactionEntity, val createdBy: String) {
        val id: String get() = entity.id
    }

    fun isBuiltInCategory(categoryId: String, type: TransactionType): Boolean = when (type) {
        TransactionType.EXPENSE -> categoryId in EXPENSE_CATEGORY_IDS
        TransactionType.INCOME -> categoryId in INCOME_CATEGORY_IDS
        TransactionType.TRANSFER -> false
    }

    /** Alt kategori, verilen yerleşik kategorinin yerleşik alt kategorisi mi (ör. `exp_dining_cafes`)? */
    fun isBuiltInSubCategory(subCategoryId: String?, categoryId: String): Boolean {
        if (subCategoryId == null || (categoryId !in EXPENSE_CATEGORY_IDS && categoryId !in INCOME_CATEGORY_IDS)) return false
        val prefix = categoryId + "_"
        return subCategoryId.startsWith(prefix) && BUILT_IN_SUB_SUFFIX.matches(subCategoryId.removePrefix(prefix))
    }

    /**
     * Kaydı aile alanının kurallarına getirir: transfer gidere çevrilir, hesap `"family"` olur,
     * yerleşik olmayan kategori "Diğer"e düşer, yalnızca kategorisine ait yerleşik alt kategori
     * korunur (özel alt kategori boşaltılır), transfer alanları boşaltılır, fiş yolu (cihaza özel) atılır.
     */
    fun normalize(entity: TransactionEntity): TransactionEntity {
        val type = if (entity.type == TransactionType.TRANSFER) TransactionType.EXPENSE else entity.type
        val category = entity.categoryId.takeIf { isBuiltInCategory(it, type) }
            ?: if (type == TransactionType.INCOME) FALLBACK_INCOME_CATEGORY else FALLBACK_EXPENSE_CATEGORY
        return entity.copy(
            type = type,
            categoryId = category,
            subCategoryId = entity.subCategoryId.takeIf { isBuiltInSubCategory(it, category) },
            accountId = FAMILY_ACCOUNT_ID,
            receiptUri = null,
            transferToAccountId = null,
            transferToAmount = null
        )
    }

    fun transactionToMap(tx: FamilyTransaction): Map<String, Any?> =
        CloudModels.transactionToMap(normalize(tx.entity)) + ("createdBy" to tx.createdBy)

    /**
     * Kişisel kayıttan aileye eklenecek kopya ("Aileye de ekle"): yalnızca gelir ve gider; yeni kimlik,
     * hesap `"family"`, tekrar yok (sonraki tekrarlar aileye gitmez), AI fişi ve fiş yolu yok, transfer
     * alanları yok, ekleyen bu kullanıcı. Yerleşik kategori ve yerleşik alt kategori aynen kalır; özel
     * kategori giderde `exp_general`, gelirde `inc_other` olur (alt kategori boşaltılır).
     * Transferde null döner.
     */
    fun familyCopyOf(personal: TransactionEntity, newId: String, createdBy: String): FamilyTransaction? {
        if (personal.type != TransactionType.EXPENSE && personal.type != TransactionType.INCOME) return null
        val builtIn = isBuiltInCategory(personal.categoryId, personal.type)
        val category = if (builtIn) personal.categoryId
        else if (personal.type == TransactionType.INCOME) FALLBACK_INCOME_CATEGORY else FALLBACK_EXPENSE_CATEGORY
        val subCategory = personal.subCategoryId.takeIf { builtIn && isBuiltInSubCategory(it, category) }
        val entity = TransactionEntity(
            id = newId,
            title = personal.title,
            amount = personal.amount,
            currencyCode = personal.currencyCode,
            type = personal.type,
            categoryId = category,
            subCategoryId = subCategory,
            accountId = FAMILY_ACCOUNT_ID,
            timestamp = personal.timestamp,
            note = personal.note,
            isRecurring = false,
            recurringPeriod = null,
            receiptUri = null,
            paymentMethod = personal.paymentMethod,
            isAiScanned = false,
            recurringDayOfWeek = 1,
            recurringDayOfMonth = 1,
            recurringId = null
        )
        return FamilyTransaction(entity, createdBy)
    }

    /** Bozuk belge ya da (aile alanında olmaması gereken) transfer null döner. */
    fun transactionFromMap(docId: String, d: Map<String, Any?>): FamilyTransaction? {
        val entity = CloudModels.transactionFromMap(docId, d) ?: return null
        if (entity.type == TransactionType.TRANSFER) return null
        val createdBy = (d["createdBy"] as? String).orEmpty()
        return FamilyTransaction(normalize(entity), createdBy)
    }

    // ---------- Aile limitleri ----------

    /** Limit belgesi: yalnızca yerleşik gider kategorileri; aile birikimi kullanılmaz (0). */
    fun budgetToMap(categoryLimits: Map<String, Double>): Map<String, Any?> =
        CloudModels.budgetToMap(
            CloudModels.Budget(
                categoryLimits = categoryLimits.filterKeys { it in EXPENSE_CATEGORY_IDS },
                savingsTarget = 0.0,
                savingsCurrent = 0.0
            )
        )

    fun limitsFromMap(d: Map<String, Any?>?): Map<String, Double> =
        d?.let { CloudModels.budgetFromMap(it).categoryLimits.filterKeys { key -> key in EXPENSE_CATEGORY_IDS } }.orEmpty()

    // ---------- Davet kodları ----------

    data class Invite(
        val code: String,
        val householdId: String,
        val createdBy: String,
        val createdAt: Long,
        val expiresAt: Long
    ) {
        fun isValid(nowMillis: Long): Boolean = expiresAt > nowMillis
    }

    private val secureRandom: Random by lazy { SecureRandom() }

    fun generateInviteCode(random: Random = secureRandom): String =
        buildString(INVITE_LENGTH) {
            repeat(INVITE_LENGTH) { append(INVITE_ALPHABET[random.nextInt(INVITE_ALPHABET.length)]) }
        }

    fun isValidInviteCode(code: String): Boolean = INVITE_PATTERN.matches(code)

    /** Kullanıcının yazdığı kodu sadeleştirir: boşluk ve tireler atılır, büyük harfe çevrilir. */
    fun normalizeInviteCode(input: String): String =
        input.uppercase().filter { it.isLetterOrDigit() }.take(INVITE_LENGTH)

    fun newInvite(code: String, householdId: String, createdBy: String, nowMillis: Long): Invite =
        Invite(code, householdId, createdBy, nowMillis, nowMillis + INVITE_VALIDITY_MILLIS)

    /** Davet belgesi; kurallar bu beş alan dışında alan kabul etmez (`updatedAt` yok). */
    fun inviteToMap(invite: Invite): Map<String, Any?> = mapOf(
        "code" to invite.code,
        "householdId" to invite.householdId,
        "createdBy" to invite.createdBy,
        "createdAt" to invite.createdAt,
        "expiresAt" to invite.expiresAt
    )

    fun inviteFromMap(docId: String, d: Map<String, Any?>): Invite? {
        val householdId = (d["householdId"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val expiresAt = (d["expiresAt"] as? Number)?.toLong() ?: return null
        return Invite(
            code = docId,
            householdId = householdId,
            createdBy = (d["createdBy"] as? String).orEmpty(),
            createdAt = (d["createdAt"] as? Number)?.toLong() ?: 0L,
            expiresAt = expiresAt
        )
    }

    // ---------- CSV dışa aktarma ----------

    /** CSV başlığı ve hücre metinlerinin çevirileri: arayüz katmanı verir. */
    data class CsvLabels(
        /** Sırasıyla: tarih, tür, başlık, kategori, alt kategori, tutar, para birimi, not, ekleyen. */
        val header: List<String>,
        val income: String,
        val expense: String,
        val names: NameLabels,
        /** Kategori kimliğinin görünen adı (ör. `exp_dining` → "Yeme & İçme"). */
        val categoryName: (String) -> String,
        /** Alt kategori kimliğinin görünen adı. */
        val subCategoryName: (String) -> String
    )

    /**
     * Aile kayıtlarının CSV metni (ilk satır başlık). Aile kayıtları yedeğe girmediği için her üye
     * kendi kopyasını indirebilir. Web ile aynı biçim: `;` ayraçlı, her alan çift tırnak içinde (içteki
     * tırnaklar ikilenir), satırlar `\n` ile; tarih yerel saatle YYYY-MM-DD, tutar ondalık virgüllü
     * ("12,5"), kayıtlar eskiden yeniye. Dosyaya yazarken başa UTF-8 BOM eklenir (Excel için).
     */
    fun familyCsv(
        household: Household,
        transactions: List<FamilyTransaction>,
        labels: CsvLabels,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val rows = ArrayList<List<String>>(transactions.size + 1)
        rows += labels.header
        val calendar = Calendar.getInstance(timeZone)
        for (tx in transactions.sortedBy { it.entity.timestamp }) {
            val e = tx.entity
            rows += listOf(
                csvDate(calendar, e.timestamp),
                if (e.type == TransactionType.INCOME) labels.income else labels.expense,
                e.title,
                labels.categoryName(e.categoryId),
                e.subCategoryId?.let(labels.subCategoryName).orEmpty(),
                csvAmount(e.amount),
                e.currencyCode.ifBlank { household.mainCurrency },
                e.note,
                household.displayNameOf(tx.createdBy, labels.names)
            )
        }
        return rows.joinToString("\n") { row -> row.joinToString(";") { "\"" + it.replace("\"", "\"\"") + "\"" } }
    }

    private fun csvDate(calendar: Calendar, millis: Long): String {
        calendar.timeInMillis = millis
        return "%04d-%02d-%02d".format(
            Locale.ROOT,
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    /** Bilimsel gösterim ve binlik ayracı olmadan, gereksiz sıfırlar atılmış, ondalık virgüllü tutar. */
    fun csvAmount(value: Double): String =
        BigDecimal.valueOf(if (value.isFinite()) value else 0.0)
            .stripTrailingZeros()
            .toPlainString()
            .replace('.', ',')

    // ---------- Özet ----------

    data class MemberTotal(
        val uid: String,
        /** Ayrılmış üyede null ("Eski üye" yazılır). */
        val name: String?,
        val isCurrentMember: Boolean,
        val expense: Double,
        val income: Double
    )

    data class CategoryTotal(
        val categoryId: String,
        val spent: Double,
        val limit: Double?
    ) {
        /** Harcamanın limite oranı; limit yoksa null. */
        val ratio: Double? get() = limit?.takeIf { it > 0.0 }?.let { spent / it }
    }

    data class Summary(
        val currency: String,
        val income: Double,
        val expense: Double,
        val members: List<MemberTotal>,
        val categories: List<CategoryTotal>,
        /** Kuru bulunamadığı için toplama girmeyen kayıt sayısı. */
        val unconvertedCount: Int
    ) {
        val totalLimit: Double get() = categories.sumOf { it.limit ?: 0.0 }
    }

    /**
     * Bu bütçe döneminin aile özeti, ailenin para biriminde.
     *
     * [periodOf] bir anın ait olduğu bütçe dönemini verir (uygulamada `yearMonthOf`, bütçe başlangıç
     * gününe göre kayar). Yalnızca `INCOME` / `EXPENSE` sayılır. Üyeler `memberUids` sırasıyla
     * (harcamasız üyeler de) gelir, ardından ayrılmış üyelerin kayıtları. Kategoriler: harcaması ya da
     * limiti olan yerleşik gider kategorileri, harcamaya göre çoktan aza.
     */
    fun summarize(
        transactions: List<FamilyTransaction>,
        household: Household,
        limits: Map<String, Double>,
        rates: ExchangeRates?,
        period: Pair<Int, Int>,
        periodOf: (Long) -> Pair<Int, Int>
    ): Summary {
        val currency = household.mainCurrency
        var income = 0.0
        var expense = 0.0
        var unconverted = 0
        val memberExpense = LinkedHashMap<String, Double>()
        val memberIncome = LinkedHashMap<String, Double>()
        val categorySpent = HashMap<String, Double>()

        for (tx in transactions) {
            val e = tx.entity
            if (e.type != TransactionType.INCOME && e.type != TransactionType.EXPENSE) continue
            if (periodOf(e.timestamp) != period) continue
            val amount = if (e.currencyCode.equals(currency, ignoreCase = true)) e.amount
            else rates?.convert(e.amount, e.currencyCode, currency)
            if (amount == null || !amount.isFinite()) {
                unconverted++
                continue
            }
            if (e.type == TransactionType.EXPENSE) {
                expense += amount
                memberExpense[tx.createdBy] = (memberExpense[tx.createdBy] ?: 0.0) + amount
                categorySpent[e.categoryId] = (categorySpent[e.categoryId] ?: 0.0) + amount
            } else {
                income += amount
                memberIncome[tx.createdBy] = (memberIncome[tx.createdBy] ?: 0.0) + amount
            }
        }

        val current = household.memberUids.map { uid ->
            MemberTotal(uid, household.nameOf(uid), true, memberExpense[uid] ?: 0.0, memberIncome[uid] ?: 0.0)
        }
        val former = (memberExpense.keys + memberIncome.keys)
            .filter { it !in household.memberUids }
            .distinct()
            .map { uid -> MemberTotal(uid, null, false, memberExpense[uid] ?: 0.0, memberIncome[uid] ?: 0.0) }
            .sortedByDescending { it.expense }

        val validLimits = limits.filter { (id, value) -> id in EXPENSE_CATEGORY_IDS && value.isFinite() && value > 0.0 }
        val categories = (categorySpent.keys + validLimits.keys)
            .distinct()
            .map { id -> CategoryTotal(id, categorySpent[id] ?: 0.0, validLimits[id]) }
            .sortedWith(
                compareByDescending<CategoryTotal> { it.spent }
                    .thenBy { EXPENSE_CATEGORY_IDS.indexOf(it.categoryId).let { i -> if (i < 0) Int.MAX_VALUE else i } }
            )

        return Summary(
            currency = currency,
            income = income,
            expense = expense,
            members = current + former,
            categories = categories,
            unconvertedCount = unconverted
        )
    }
}
