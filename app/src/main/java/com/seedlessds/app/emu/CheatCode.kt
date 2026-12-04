package com.seedlessds.app.emu

/** Builds Action Replay codes and cheat names for the core's cheat file. */
object CheatCode {
    private const val MAX_NAME = 60

    /** One "write this value every frame" line for a main RAM offset. */
    fun write(offset: Int, width: MemorySearch.Width, value: Long): IntArray {
        require(offset in 0..MemorySearch.RAM_SIZE - width.bytes && offset % width.bytes == 0)
        require(value in 0..width.max)
        val type = when (width) {
            MemorySearch.Width.WORD -> 0x00000000
            MemorySearch.Width.HALF -> 0x10000000
            MemorySearch.Width.BYTE -> 0x20000000
        }
        return intArrayOf(type or (MemorySearch.RAM_BASE + offset), value.toInt())
    }

    /** Names are stored on one short line of a text file. */
    fun cleanName(name: String): String =
        name.filterNot { it.isISOControl() || it.isSurrogate() }.trim().take(MAX_NAME).trim()
}
