package com.gokhan.goflows.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Varsayılan kategori tohumunun (DefaultCategoriesSeeder) kaynak metni ile dil dosyalarını ve
 * simge eşlemesini karşılaştırır. Android bağımlılığı yoktur; dosyalar modül dizininden okunur.
 */
class DefaultCategoriesSeederTest {
    private val seederText = File("src/main/java/com/gokhan/goflows/data/local/DefaultCategoriesSeeder.kt").readText()
    // Simge eşlemesi (subCategoryIcon / categoryIconOptions) MainModels.kt içindedir.
    private val screenText = File("src/main/java/com/gokhan/goflows/ui/screen/MainModels.kt").readText()
    private val languageFolders = listOf(
        "values", "values-tr", "values-de", "values-fr", "values-es",
        "values-pt", "values-it", "values-pl", "values-ja", "values-ko"
    )

    private data class Seed(val id: String, val icon: String, val subs: List<Pair<String, String>>)

    private fun parseSeeds(): List<Seed> {
        val head = Regex("""CategorySeed\("(\w+)", TransactionType\.\w+, "(\w+)", "#[0-9A-Fa-f]{6}", (listOf\(|emptyList\(\))""")
        val subRegex = Regex(""""(\w+)" to "(\w+)"""")
        val starts = head.findAll(seederText).toList()
        return starts.mapIndexed { i, m ->
            val end = if (i + 1 < starts.size) starts[i + 1].range.first else seederText.length
            val block = seederText.substring(m.range.last, end)
            Seed(m.groupValues[1], m.groupValues[2], subRegex.findAll(block).map { it.groupValues[1] to it.groupValues[2] }.toList())
        }
    }

    @Test
    fun `her tohum kategorisi ve alt kategorisi on dilde cevrilmis`() {
        val seeds = parseSeeds()
        assertTrue(seeds.size >= 17)
        val keys = seeds.flatMap { seed -> listOf(seed.id) + seed.subs.map { "${seed.id}_${it.first}" } }
        languageFolders.forEach { folder ->
            val xml = File("src/main/res/$folder/strings_app.xml").readText()
            val missing = keys.filter { !xml.contains("name=\"$it\"") }
            assertEquals("$folder dilinde eksik çeviri: $missing", emptyList<String>(), missing)
        }
    }

    @Test
    fun `her ana kategorinin Diger alt kategorisi vardir`() {
        val withoutOther = parseSeeds()
            .filter { it.subs.isNotEmpty() }
            .filter { seed -> seed.subs.none { it.first == "other" || seed.id + "_" + it.first in setOf("exp_general_uncategorized", "inc_other_miscellaneous") } }
        assertEquals(emptyList<String>(), withoutOther.map { it.id })
    }

    @Test
    fun `tohumdaki her simge adi arayuzde bir simgeye eslenir`() {
        val icons = parseSeeds().flatMap { seed -> listOf(seed.icon) + seed.subs.map { it.second } }.toSet()
        val unmapped = icons.filter { !screenText.contains("\"$it\"") }
        assertEquals("Eşlemesi olmayan simgeler (varsayılan Category simgesine düşer): $unmapped", emptyList<String>(), unmapped)
    }
}
