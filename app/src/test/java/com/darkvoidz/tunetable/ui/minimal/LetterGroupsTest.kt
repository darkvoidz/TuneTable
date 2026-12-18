package com.darkvoidz.tunetable.ui.minimal

import com.darkvoidz.tunetable.data.model.ShelfItem
import org.junit.Assert.assertEquals
import org.junit.Test

class LetterGroupsTest {
    private fun item(title: String) = ShelfItem(title, "", null, null, "MPRE$title")

    @Test
    fun `titles group a to z, numbers and symbols under the hash first`() {
        val groups = letterGroups(listOf("bloodless", "Arijit", "21", "The Beatles", "alpha", "Élan").map(::item))
        assertEquals(listOf('#', 'a', 'b'), groups.map { it.first })
        assertEquals(listOf("21", "Élan"), groups[0].second.map { it.title })
        assertEquals(listOf("alpha", "Arijit"), groups[1].second.map { it.title })
        assertEquals(listOf("The Beatles", "bloodless"), groups[2].second.map { it.title })
    }
}
