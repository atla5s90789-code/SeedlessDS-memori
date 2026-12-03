package com.seedlessds.app.emu

import com.seedlessds.app.emu.MemorySearch.Filter
import com.seedlessds.app.emu.MemorySearch.Width
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemorySearchTest {
    private val ram = ByteArray(MemorySearch.RAM_SIZE)
    private val search = MemorySearch { it.also { out -> ram.copyInto(out) }; true }
    private val all = Width.values().toList()

    private fun put(offset: Int, value: Long, width: Width) =
        MemorySearch.encode(value, width).copyInto(ram, offset)

    @Test fun autoSearchNarrowsToTheChangingValue() {
        put(0x100, 100, Width.HALF)
        put(0x200, 100, Width.WORD)
        assertTrue(search.start(all, 100))
        assertEquals(2, search.count())
        put(0x100, 75, Width.HALF)
        assertTrue(search.refine(Filter.EQUAL, 75))
        val hit = search.results(10).single()
        assertEquals(0x100, hit.offset)
        assertEquals(75L, hit.value)
        assertEquals(100L, hit.previous)
    }

    @Test fun largeValuesSkipSmallWidths() {
        put(0x40, 70000, Width.WORD)
        search.start(all, 70000)
        val hit = search.results(10).single()
        assertEquals(listOf(Width.WORD), hit.widths)
        assertEquals(70000L, hit.value)
    }

    @Test fun writeWidthIsTheSmallestThatFits() {
        put(0x10, 5, Width.BYTE)
        search.start(all, 5)
        val hit = search.results(10).single()
        assertEquals(Width.BYTE, hit.widthFor(200))
        assertEquals(Width.HALF, hit.widthFor(999))
        assertEquals(Width.WORD, hit.widthFor(100000))
        assertNull(hit.widthFor(-1))
    }

    @Test fun unknownValueFilters() {
        put(0x20, 10, Width.BYTE)
        search.start(listOf(Width.BYTE), null)
        assertEquals(MemorySearch.RAM_SIZE, search.count())
        put(0x20, 12, Width.BYTE)
        search.refine(Filter.INCREASED)
        assertEquals(1, search.count())
        search.refine(Filter.UNCHANGED)
        assertEquals(1, search.count())
        put(0x20, 3, Width.BYTE)
        search.refine(Filter.DECREASED)
        assertEquals(1, search.count())
        search.refine(Filter.CHANGED)
        assertEquals(0, search.count())
    }

    @Test fun lastWordOfRamAndUnsignedValues() {
        put(MemorySearch.RAM_SIZE - 4, 0xFFFFFFFFL, Width.WORD)
        search.start(listOf(Width.WORD), 0xFFFFFFFFL)
        assertEquals(MemorySearch.RAM_SIZE - 4, search.results(10).single().offset)
    }

    @Test fun unreadableMemoryAndMissingValue() {
        val broken = MemorySearch { false }
        assertFalse(broken.start(all, 1))
        assertFalse(broken.active)
        search.start(all, 0)
        assertFalse(search.refine(Filter.EQUAL, null))
        search.reset()
        assertFalse(search.refine(Filter.CHANGED))
    }
}
