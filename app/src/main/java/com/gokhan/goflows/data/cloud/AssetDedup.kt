package com.gokhan.goflows.data.cloud

/**
 * Aynı yatırım varlığının (kaynak + sembol + birim) iki cihazda ayrı kimlikle eklenmesi.
 *
 * Bütün istemciler aynı kuralla tek bir "asıl" varlık seçer: en erken `createdAt`, eşitse en küçük
 * kimlik. Kopyanın alım/satımları asıla taşınır, kopya silinir. Kural her cihazda aynı sonucu verdiği
 * için cihazlar birbirinin yaptığını geri almaz. Saf Kotlin; JVM testleriyle sınanır (iOS
 * `AssetDedup`, web `canonicalAssets` ile aynı kural).
 */
object AssetDedup {

    data class Key(val source: String, val symbol: String, val currencyCode: String)

    /** [a], [b]'den önce mi (asıl olmaya daha uygun mu)? */
    fun isBefore(aCreatedAt: Long, aId: String, bCreatedAt: Long, bId: String): Boolean =
        aCreatedAt < bCreatedAt || (aCreatedAt == bCreatedAt && aId < bId)

    /**
     * Kopya kimlik → asıl kimlik. Yalnızca kopyalar listelenir; tekil varlıklar ve asıllar haritada yoktur.
     */
    fun <A> aliases(
        assets: Collection<A>,
        id: (A) -> String,
        key: (A) -> Key,
        createdAt: (A) -> Long
    ): Map<String, String> {
        val result = mutableMapOf<String, String>()
        assets.groupBy(key).values.filter { it.size > 1 }.forEach { group ->
            val canonical = group.reduce { best, a ->
                if (isBefore(createdAt(a), id(a), createdAt(best), id(best))) a else best
            }
            group.filter { id(it) != id(canonical) }.forEach { result[id(it)] = id(canonical) }
        }
        return result
    }
}
