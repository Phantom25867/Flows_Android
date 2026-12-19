package com.gokhan.goflows.data.cloud

/**
 * Tek bir Firestore belgesini (bütçe, ortak ayarlar) yerel durumla eşitler. Ana iş parçacığında
 * çağrılır; kilit gerekmez.
 *
 * - İlk eşitlemede sunucu görüntüsü beklenir: belge varsa bulut kazanır, yoksa yerel değer
 *   (boş değilse) yüklenir.
 * - Sonrasında buluttan gelen her değer yerele uygulanır, yerel değişiklik bilinen bulut
 *   değerinden farklıysa yazılır. Uygulanan bulut değeri yerele yansıdığında fark kalmaz.
 * - [push] bilinen son bulut değerini de alır (ilk yazımda null). Böylece yazan taraf belgenin
 *   tamamını değil yalnızca değişen alanları gönderebilir; çevrimdışı yapılan bir değişiklik bağlantı
 *   gelince başka cihazda değişen alanları ezmez.
 * - Henüz buluta gitmemiş bir yerel düzenleme varken bulut değeri gelirse [merge] ile üç yönlü
 *   birleştirilir (varsayılan: bulut kazanır). Bütçe ve ayarlarda alan bazında birleştirilir: yalnızca
 *   yerelde değişen alanlar korunur ve hemen yazılır.
 */
class DocMirror<T>(
    alreadySynced: Boolean,
    private val readLocal: () -> T,
    private val isEmpty: (T) -> Boolean,
    private val applyLocal: (T) -> Unit,
    private val push: (previous: T?, value: T) -> Unit,
    private val onFirstSyncDone: () -> Unit,
    private val merge: (previous: T, remote: T, local: T) -> T = { _, remote, _ -> remote }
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
                if (!isEmpty(local)) push(null, local)
                known = local
            }
            return
        }
        // Belge yoksa (henüz yazılmamış ya da hesap siliniyor) yerel değere dokunulmaz.
        if (remote == null) return
        val previous = known
        val local = readLocal()
        // Yerel değer bilinen bulut değerinden farklıysa henüz yazılmamış bir düzenleme vardır.
        val merged = if (previous != null && local != previous) merge(previous, remote, local) else remote
        known = remote
        if (local != merged) applyLocal(merged)
        if (merged != remote) {
            push(remote, merged)
            known = merged
        }
    }

    fun onLocal(local: T) {
        if (!ready) return
        val current = knownValue()
        if (local == current) return
        if (current == null && isEmpty(local)) return
        push(current, local)
        known = local
    }
}
