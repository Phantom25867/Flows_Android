package com.gokhan.goflows.data.cloud

/**
 * Tek bir Firestore belgesini (bütçe, ortak ayarlar) yerel durumla eşitler. Ana iş parçacığında
 * çağrılır; kilit gerekmez.
 *
 * - İlk eşitlemede sunucu görüntüsü beklenir: belge varsa bulut kazanır, yoksa yerel değer
 *   (boş değilse) yüklenir.
 * - Sonrasında buluttan gelen her değer yerele uygulanır, yerel değişiklik bilinen bulut
 *   değerinden farklıysa yazılır. Uygulanan bulut değeri yerele yansıdığında fark kalmaz.
 */
class DocMirror<T>(
    alreadySynced: Boolean,
    private val readLocal: () -> T,
    private val isEmpty: (T) -> Boolean,
    private val applyLocal: (T) -> Unit,
    private val push: (T) -> Unit,
    private val onFirstSyncDone: () -> Unit
) {
    private var ready = alreadySynced
    private var known: T? = null
    private var knownLoaded = false

    private fun knownValue(): T? {
        if (!knownLoaded) {
            knownLoaded = true
            if (ready) known = readLocal()
        }
        return known
    }

    fun onRemote(remote: T?, fromCache: Boolean) {
        knownValue()
        if (!ready) {
            if (fromCache) return
            ready = true
            onFirstSyncDone()
            if (remote != null) {
                known = remote
                if (readLocal() != remote) applyLocal(remote)
            } else {
                val local = readLocal()
                if (!isEmpty(local)) push(local)
                known = local
            }
            return
        }
        // Belge yoksa (henüz yazılmamış ya da hesap siliniyor) yerel değere dokunulmaz.
        if (remote == null) return
        known = remote
        if (readLocal() != remote) applyLocal(remote)
    }

    fun onLocal(local: T) {
        if (!ready) return
        val current = knownValue()
        if (local == current) return
        if (current == null && isEmpty(local)) return
        push(local)
        known = local
    }
}
