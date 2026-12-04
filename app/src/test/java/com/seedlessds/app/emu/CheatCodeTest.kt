package com.seedlessds.app.emu

import com.seedlessds.app.emu.MemorySearch.Width
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CheatCodeTest {
    @Test fun codeTypeFollowsTheWidth() {
        assertArrayEquals(intArrayOf(0x02000100, 99999), CheatCode.write(0x100, Width.WORD, 99999))
        assertArrayEquals(intArrayOf(0x12000102, 999), CheatCode.write(0x102, Width.HALF, 999))
        assertArrayEquals(intArrayOf(0x22000103, 255), CheatCode.write(0x103, Width.BYTE, 255))
        assertArrayEquals(intArrayOf(0x023FFFFC, -1), CheatCode.write(0x3FFFFC, Width.WORD, 0xFFFFFFFFL))
    }

    @Test fun rejectsValuesAndAddressesThatDoNotFit() {
        assertThrows(IllegalArgumentException::class.java) { CheatCode.write(0, Width.BYTE, 256) }
        assertThrows(IllegalArgumentException::class.java) { CheatCode.write(1, Width.HALF, 1) }
        assertThrows(IllegalArgumentException::class.java) { CheatCode.write(0x400000, Width.BYTE, 1) }
    }

    @Test fun namesStayOnOneShortLine() {
        assertEquals("Uang tak habis", CheatCode.cleanName("  Uang\n tak habis\r "))
        assertEquals(60, CheatCode.cleanName("a".repeat(200)).length)
        assertEquals("", CheatCode.cleanName(" \n "))
    }
}
