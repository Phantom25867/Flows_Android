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
            push = { pushed += it },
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
        DocMirror(false, { "yerel" }, { it.isEmpty() }, {}, { pushed += it }, {}).onRemote(null, false)
        assertEquals(listOf("yerel"), pushed)
        pushed.clear()
        DocMirror(false, { "" }, { it.isEmpty() }, {}, { pushed += it }, {}).onRemote(null, false)
        assertTrue(pushed.isEmpty())
    }
}
