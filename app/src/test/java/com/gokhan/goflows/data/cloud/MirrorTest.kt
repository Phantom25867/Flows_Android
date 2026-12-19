package com.gokhan.goflows.data.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorTest {

    private val same: (String, String) -> Boolean = { a, b -> a == b }

    @Test
    fun `ilk eşitlemede bulut kazanır, yalnızca yereldekiler yüklenir, silme olmaz`() {
        val remote = mapOf("a" to "bulut-a", "b" to "bulut-b")
        val local = mapOf("a" to "yerel-a", "c" to "yerel-c")
        val (toLocal, toCloud) = MirrorDiff.firstMerge(remote, local, same)
        assertEquals(setOf("bulut-a", "bulut-b"), toLocal.upserts.toSet())
        assertTrue(toLocal.deletes.isEmpty())
        assertEquals(listOf("yerel-c"), toCloud.upserts)
        assertTrue(toCloud.deletes.isEmpty())
    }

    @Test
    fun `buluttan silinen kayıt yerelde de silinir, hiç görülmemiş yerel kayıt silinmez`() {
        val previous = mapOf("a" to "1", "b" to "2")
        val remote = mapOf("a" to "1")
        val local = mapOf("a" to "1", "b" to "2", "c" to "çevrimdışı")
        val changes = MirrorDiff.remoteChanged(previous, remote, local, same)
        assertEquals(listOf("b"), changes.deletes)
        assertTrue(changes.upserts.isEmpty())
    }

    @Test
    fun `yerel değişiklik yalnızca farkı yazar`() {
        val known = mapOf("a" to "1", "b" to "2")
        val local = mapOf("a" to "1", "c" to "3")
        val changes = MirrorDiff.localChanged(known, local, same)
        assertEquals(listOf("3"), changes.upserts)
        assertEquals(listOf("b"), changes.deletes)
    }

    @Test
    fun `belge eşitleme - ilk eşitlemede önbellek beklenir, bulut belgesi varsa o kazanır`() {
        var local = "yerel"
        val pushed = mutableListOf<String>()
        var done = false
        val m = DocMirror(
            alreadySynced = false,
            readLocal = { local },
            isEmpty = { it.isEmpty() },
            applyLocal = { local = it },
            push = { _, v -> pushed += v },
            onFirstSyncDone = { done = true }
        )
        m.onLocal("yerel-2")
        m.onRemote(null, fromCache = true)
        assertTrue(pushed.isEmpty())
        m.onRemote("bulut", fromCache = false)
        assertEquals("bulut", local)
        assertTrue(done)
        m.onLocal("bulut")
        assertTrue(pushed.isEmpty())
        m.onLocal("yeni")
        assertEquals(listOf("yeni"), pushed)
    }

    @Test
    fun `belge eşitleme - bulutta belge yoksa dolu yerel değer yüklenir, boş değer yüklenmez`() {
        val pushed = mutableListOf<String>()
        DocMirror(false, { "yerel" }, { it.isEmpty() }, {}, { _, v -> pushed += v }, {}).onRemote(null, false)
        assertEquals(listOf("yerel"), pushed)
        pushed.clear()
        DocMirror(false, { "" }, { it.isEmpty() }, {}, { _, v -> pushed += v }, {}).onRemote(null, false)
        assertTrue(pushed.isEmpty())
    }

    @Test
    fun `henüz buluta gitmemiş yerel düzenleme bulutun eski haliyle ezilmez`() {
        val previous = mapOf("a" to "1", "b" to "2")
        val remote = mapOf("a" to "1", "b" to "2")
        val local = mapOf("a" to "1-yeni", "b" to "2")
        val changes = MirrorDiff.remoteChanged(previous, remote, local, same)
        assertTrue(changes.upserts.isEmpty())
        assertTrue(changes.deletes.isEmpty())
        // Ardından yerel düzenleme buluta yazılır.
        assertEquals(listOf("1-yeni"), MirrorDiff.localChanged(remote, local, same).upserts)
    }

    @Test
    fun `yerelde silinen kayıt buluttan geri gelmez`() {
        val previous = mapOf("a" to "1", "b" to "2")
        val remote = mapOf("a" to "1", "b" to "2")
        val local = mapOf("a" to "1")
        val changes = MirrorDiff.remoteChanged(previous, remote, local, same)
        assertTrue(changes.upserts.isEmpty())
        assertEquals(listOf("b"), MirrorDiff.localChanged(remote, local, same).deletes)
    }

    @Test
    fun `iki tarafta da değişen kayıtta bulut kazanır, yalnızca bulutta değişen yerele gelir`() {
        val previous = mapOf("a" to "1", "b" to "2")
        val remote = mapOf("a" to "1-bulut", "b" to "2-bulut", "c" to "yeni")
        val local = mapOf("a" to "1-yerel", "b" to "2")
        val changes = MirrorDiff.remoteChanged(previous, remote, local, same)
        assertEquals(setOf("1-bulut", "2-bulut", "yeni"), changes.upserts.toSet())
        assertTrue(changes.deletes.isEmpty())
    }

    @Test
    fun `belge eşitleme - yazılmamış yerel düzenleme gelen bulut değeriyle birleşir, ezilmez`() {
        var local = mapOf("a" to 1, "b" to 1)
        val pushed = mutableListOf<Pair<Map<String, Int>?, Map<String, Int>>>()
        val m = DocMirror(
            alreadySynced = true,
            readLocal = { local },
            isEmpty = { it.isEmpty() },
            applyLocal = { local = it },
            push = { p, v -> pushed += p to v },
            onFirstSyncDone = {},
            merge = { p, r, l -> (p.keys + r.keys + l.keys).associateWith { k -> if (l[k] != p[k]) l[k]!! else r[k]!! } }
        )
        m.onLocal(local) // bilinen değer yüklenir, fark yok
        // Bu cihazda "a" değişti ama bekleme süresi dolmadan başka cihazın "b" değişikliği geldi.
        local = mapOf("a" to 2, "b" to 1)
        m.onRemote(mapOf("a" to 1, "b" to 5), fromCache = false)
        assertEquals(mapOf("a" to 2, "b" to 5), local)
        // Yalnızca birleşmiş değer, bilinen bulut değerine göre yazılır.
        assertEquals(listOf(mapOf("a" to 1, "b" to 5) to mapOf("a" to 2, "b" to 5)), pushed)
        // Bekleme dolunca aynı değer yeniden yazılmaz.
        m.onLocal(local)
        assertEquals(1, pushed.size)
    }

    @Test
    fun `belge eşitleme - yerel yazım önceki bulut değeriyle birlikte gönderilir`() {
        var local = "a"
        val pushed = mutableListOf<Pair<String?, String>>()
        val m = DocMirror(true, { local }, { it.isEmpty() }, { local = it }, { p, v -> pushed += p to v }, {})
        m.onLocal(local)
        local = "b"
        m.onLocal(local)
        assertEquals(listOf<Pair<String?, String>>("a" to "b"), pushed)
    }

    @Test
    fun `uygulanamayan kayıt için bulutun yeni hali değil önceki hali bilinir`() {
        val previous = mapOf("t1" to "eski", "t2" to "x")
        val remote = mapOf("t1" to "yeni", "t2" to "x", "t3" to "gelmedi")
        val local = mapOf("t1" to "eski", "t2" to "x", "kopya" to "k")
        val known = MirrorDiff.knownAfterApply(remote, setOf("t1", "t3", "kopya"), previous, local)
        // t1 için eski hal bilinir: yerel eski hal buluttakinin üzerine geri yazılmaz.
        assertEquals("eski", known["t1"])
        // Yerelde olmayan t3 bilinmez: ne silinir ne yazılır.
        assertTrue("t3" !in known)
        // applyLocal'in yerelden kaldırdığı kayıt bilinir; ardından localChanged onu buluttan siler.
        assertEquals("k", known["kopya"])
        assertTrue(MirrorDiff.localChanged(known, mapOf("t1" to "eski", "t2" to "x"), same).upserts.isEmpty())
        assertEquals(listOf("kopya"), MirrorDiff.localChanged(known, mapOf("t1" to "eski", "t2" to "x"), same).deletes)
    }
}
