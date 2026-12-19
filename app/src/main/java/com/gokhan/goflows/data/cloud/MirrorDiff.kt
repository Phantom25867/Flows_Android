package com.gokhan.goflows.data.cloud

/**
 * Yerel kopya ile Firestore koleksiyonu arasındaki farkların saf hesabı (Android bağımlılığı yok,
 * JVM testleriyle sınanır). Bütün haritalar belge kimliği → kayıt biçimindedir.
 *
 * - [firstMerge]: bu cihazın ilk eşitlemesi. Bulut kazanır; yalnızca yerelde olan kayıtlar yüklenir,
 *   hiçbir şey silinmez. Böylece eşitleme öncesi telefonda biriken veri kaybolmaz.
 * - [remoteChanged]: buluttan yeni anlık görüntü geldi; yerelde ne değişmeli?
 *   Silme yalnızca daha önce bulutta görülüp artık olmayan kayıtlar içindir. Yalnızca yerelde
 *   değişmiş (henüz yazılmamış) kayıtlar bulutun eski haliyle ezilmez.
 * - [localChanged]: yerel liste değişti; buluta ne yazılmalı?
 */
object MirrorDiff {

    data class Changes<T>(val upserts: List<T>, val deletes: List<String>) {
        val isEmpty: Boolean get() = upserts.isEmpty() && deletes.isEmpty()
    }

    fun <T> firstMerge(
        remote: Map<String, T>,
        local: Map<String, T>,
        same: (T, T) -> Boolean
    ): Pair<Changes<T>, Changes<T>> {
        val toLocal = remote.filter { (id, r) -> local[id]?.let { !same(it, r) } ?: true }.values.toList()
        val toCloud = local.filterKeys { it !in remote }.values.toList()
        return Changes(toLocal, emptyList<String>()) to Changes(toCloud, emptyList())
    }

    fun <T> remoteChanged(
        previous: Map<String, T>,
        remote: Map<String, T>,
        local: Map<String, T>,
        same: (T, T) -> Boolean
    ): Changes<T> {
        // Üç yönlü birleştirme: [previous] son bilinen bulut durumudur. Bir kayıt yalnızca bulutta
        // değiştiyse yerele uygulanır. Yalnızca yerelde değiştiyse (henüz buluta gitmemiş bir düzenleme
        // ya da silme) yerel hali korunur; ardından localChanged onu buluta yazar. İki tarafta da
        // değiştiyse bulut kazanır.
        fun changed(a: T?, b: T?): Boolean = when {
            a == null && b == null -> false
            a == null || b == null -> true
            else -> !same(a, b)
        }
        val upserts = remote.filter { (id, r) ->
            val l = local[id]
            val p = previous[id]
            when {
                l != null && same(l, r) -> false
                !changed(p, r) && changed(p, l) -> false
                else -> true
            }
        }.values.toList()
        val deletes = previous.keys.filter { id ->
            id !in remote && id in local
        }
        return Changes(upserts, deletes)
    }

    fun <T> localChanged(
        known: Map<String, T>,
        local: Map<String, T>,
        same: (T, T) -> Boolean
    ): Changes<T> {
        val upserts = local.filter { (id, l) -> known[id]?.let { !same(it, l) } ?: true }.values.toList()
        val deletes = known.keys.filter { it !in local }
        return Changes(upserts, deletes)
    }

    /**
     * Bulut görüntüsü uygulandıktan sonra bilinen durum. Uygulanamayan ([skipped]) kayıtlar için
     * bulutun yeni hali değil, önceden bilinen hali ([previous]) ya da yoksa uygulamadan önceki yerel
     * hali ([localBefore]) tutulur. Böylece:
     * - yerelde hiç olmayan kayıt (varlığı gelmemiş alım/satım) buluttan silinmez,
     * - yerelde duran eski hali, buluttaki yeni değişikliğin üzerine geri yazılmaz,
     * - [applyLocal] yerelden kaldırdığı kayıt (birleştirilen kopya varlık) buluttan da silinir.
     */
    fun <T> knownAfterApply(
        remote: Map<String, T>,
        skipped: Set<String>,
        previous: Map<String, T>?,
        localBefore: Map<String, T>
    ): Map<String, T> {
        if (skipped.isEmpty()) return remote
        val kept = skipped.mapNotNull { id -> (previous?.get(id) ?: localBefore[id])?.let { id to it } }
        return remote.filterKeys { it !in skipped } + kept
    }
}
