package com.gokhan.goflows.data.cloud

/**
 * Yerel kopya ile Firestore koleksiyonu arasındaki farkların saf hesabı (Android bağımlılığı yok,
 * JVM testleriyle sınanır). Bütün haritalar belge kimliği → kayıt biçimindedir.
 *
 * - [firstMerge]: bu cihazın ilk eşitlemesi. Bulut kazanır; yalnızca yerelde olan kayıtlar yüklenir,
 *   hiçbir şey silinmez. Böylece eşitleme öncesi telefonda biriken veri kaybolmaz.
 * - [remoteChanged]: buluttan yeni anlık görüntü geldi; yerelde ne değişmeli?
 *   Silme yalnızca daha önce bulutta görülüp artık olmayan kayıtlar içindir.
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
        val upserts = remote.filter { (id, r) -> local[id]?.let { !same(it, r) } ?: true }.values.toList()
        val deletes = previous.keys.filter { it !in remote && it in local }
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
}
