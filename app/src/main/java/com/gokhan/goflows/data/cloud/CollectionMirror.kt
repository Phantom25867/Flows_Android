package com.gokhan.goflows.data.cloud

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Bir Firestore koleksiyonunu yerel kopyayla (Room ya da ekran durumu) iki yönlü eşitler.
 *
 * Firestore asıl kaynaktır. [known], bulutta olduğu bilinen son durumdur:
 * - Bu cihazda daha önce eşitleme yapıldıysa ([alreadySynced]) başlangıçta yerel durumla aynı kabul
 *   edilir; Firestore yerel yazımları önbelleğine hemen aldığı için bu güvenlidir. Böylece çevrimdışı
 *   açılışta da dinleyici önbellekten gelen görüntüyle hemen çalışır.
 * - İlk eşitlemede sunucudan gelen ilk görüntü beklenir (önbellekteki boş görüntü, buluttaki veriyi
 *   ezmesin diye), sonra [MirrorDiff.firstMerge] ile birleştirilir.
 *
 * Buluttan gelen değişiklik yerele uygulandıktan sonra yerel liste [known] ile aynı olur, bu yüzden
 * geri yazılmaz (yankı oluşmaz). Bütün adımlar tek bir kilitle sırayla çalışır.
 *
 * [applyLocal] uygulayamadığı kayıtların kimliklerini döndürür (örneğin varlığı henüz gelmemiş
 * alım/satım). Bunlar [known]'a girmez; böylece ne buluttan silinir ne de buluta geri yazılır,
 * bir sonraki görüntüde ya da [retry] ile tekrar denenir.
 */
class CollectionMirror<T>(
    private val label: String,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val idOf: (T) -> String,
    private val same: (T, T) -> Boolean,
    private val alreadySynced: Boolean,
    private val onFirstSyncDone: () -> Unit,
    private val readLocal: suspend () -> List<T>,
    private val applyLocal: suspend (upserts: List<T>, deletes: List<String>) -> Set<String>,
    private val push: (upserts: List<T>, deletes: List<String>) -> Unit
) {
    private val mutex = Mutex()
    private var known: Map<String, T>? = null
    private var lastRemote: Map<String, T>? = null
    private var lastFromCache = true
    private var initialized = false

    private suspend fun ensureInitialized() {
        if (initialized) return
        initialized = true
        if (alreadySynced) known = readLocal().associateBy(idOf)
    }

    /** Buluttan yeni anlık görüntü. [fromCache]: görüntü sunucudan değil, cihazdaki önbellekten. */
    fun onRemote(remote: Map<String, T>, fromCache: Boolean) {
        scope.launch(dispatcher) {
            mutex.withLock {
                ensureInitialized()
                lastRemote = remote
                lastFromCache = fromCache
                val local = readLocal().associateBy(idOf)
                val previous = known
                if (previous == null) {
                    if (fromCache) return@withLock
                    val (toLocal, toCloud) = MirrorDiff.firstMerge(remote, local, same)
                    val skipped = if (toLocal.isEmpty) emptySet() else applyLocal(toLocal.upserts, toLocal.deletes)
                    if (!toCloud.isEmpty) push(toCloud.upserts, emptyList())
                    known = remote.filterKeys { it !in skipped } + toCloud.upserts.associateBy(idOf)
                    onFirstSyncDone()
                    return@withLock
                }
                val toLocal = MirrorDiff.remoteChanged(previous, remote, local, same)
                val skipped = if (toLocal.isEmpty) emptySet() else applyLocal(toLocal.upserts, toLocal.deletes)
                val nowKnown = remote.filterKeys { it !in skipped }
                known = nowKnown
                // Çevrimdışıyken eklenip henüz buluta gitmemiş yerel kayıtlar burada yazılır.
                pushLocalDiff(nowKnown, if (toLocal.isEmpty) local else readLocal().associateBy(idOf))
            }
        }
    }

    /** Yerel liste değişti (Room akışı ya da ekran durumu). [localList] yalnızca tetikleyicidir. */
    @Suppress("UNUSED_PARAMETER")
    fun onLocal(localList: List<T>) {
        scope.launch(dispatcher) {
            mutex.withLock {
                ensureInitialized()
                val current = known ?: return@withLock
                // [localList] akış yayınladığında yakalanmıştı; kilidi bekleyen sürede buluttan gelen bir
                // kayıt yerele yazılmış olabilir. Eski listeyle karşılaştırmak o kaydı silinmiş sanıp
                // buluttan da sildirirdi, bu yüzden kilidin içinde güncel yerel durum okunur.
                pushLocalDiff(current, readLocal().associateBy(idOf))
            }
        }
    }

    /** Son bulut görüntüsünü yeniden uygular (bağımlı olduğu koleksiyon güncellendiğinde). */
    fun retry() {
        val remote = lastRemote ?: return
        onRemote(remote, lastFromCache)
    }

    private fun pushLocalDiff(current: Map<String, T>, local: Map<String, T>) {
        val toCloud = MirrorDiff.localChanged(current, local, same)
        if (toCloud.isEmpty) return
        push(toCloud.upserts, toCloud.deletes)
        known = current - toCloud.deletes.toSet() + toCloud.upserts.associateBy(idOf)
    }

    override fun toString(): String = "CollectionMirror($label)"
}
