package com.gokhan.goflows.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DashboardCardsStorageTest {

    @Test
    fun `card layout survives a round trip`() {
        val cards = DashboardCardType.entries.reversed().mapIndexed { index, type ->
            DashboardCardItem(type, isExpanded = index % 2 == 0, isVisible = index % 3 != 0)
        }
        assertEquals(cards, decodeDashboardCards(encodeDashboardCards(cards)))
    }

    @Test
    fun `missing cards are appended with defaults and unknown ones are skipped`() {
        val first = DashboardCardType.entries.last()
        val decoded = decodeDashboardCards("${first.id}:1:0;eski-kart:1:1;${first.id}:0:1")!!
        assertEquals(DashboardCardItem(first, isExpanded = true, isVisible = false), decoded.first())
        assertEquals(DashboardCardType.entries.size, decoded.size)
        assertEquals(DashboardCardType.entries.toSet(), decoded.map { it.type }.toSet())
        assertEquals(DashboardCardItem(DashboardCardType.entries.first()), decoded[1])
    }

    @Test
    fun `nothing saved or unreadable data gives null`() {
        assertNull(decodeDashboardCards(null))
        assertNull(decodeDashboardCards(""))
        assertNull(decodeDashboardCards("bozuk;veri"))
    }

    private fun cards(vararg visible: Boolean): List<DashboardCardItem> =
        visible.mapIndexed { index, isVisible -> DashboardCardItem(DashboardCardType.entries[index], isVisible = isVisible) }

    @Test
    fun `card manager moves a visible card within the visible block`() {
        val list = cards(true, true, true, false)
        val moved = moveVisibleCardAt(list, 0, 2)
        assertEquals(listOf(list[1], list[2], list[0], list[3]), moved)
        assertEquals(listOf(list[1], list[0], list[2], list[3]), moveVisibleCardAt(list, 1, 0))
    }

    @Test
    fun `card manager never moves into or out of the hidden block`() {
        val list = cards(true, true, false, false)
        assertEquals(list, moveVisibleCardAt(list, 1, 2))
        assertEquals(list, moveVisibleCardAt(list, 2, 0))
        assertEquals(list, moveVisibleCardAt(list, 0, 0))
        assertEquals(list, moveVisibleCardAt(list, -1, 1))
        assertEquals(list, moveVisibleCardAt(list, 0, 9))
    }
}
