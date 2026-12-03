package com.seedlessds.app.emu

import java.util.BitSet

/**
 * Value search over DS main RAM. Values are unsigned little-endian and naturally aligned.
 * Pure logic (no Android dependencies) so it can be unit tested.
 */
class MemorySearch(private val readRam: (ByteArray) -> Boolean) {
    enum class Width(val bytes: Int) {
        BYTE(1), HALF(2), WORD(4);

        val max: Long get() = (1L shl (bytes * 8)) - 1
    }

    enum class Filter { EQUAL, CHANGED, UNCHANGED, INCREASED, DECREASED }

    /** [widths] lists every size still matching at this offset, smallest first. */
    data class Hit(val offset: Int, val widths: List<Width>, val value: Long, val previous: Long) {
        /** Smallest matching size that can hold [newValue], or null if none can. */
        fun widthFor(newValue: Long): Width? = widths.firstOrNull { newValue in 0..it.max }
    }

    private var snapshot: ByteArray? = null
    /** The scan before [snapshot], so results can show what a value changed from. */
    private var earlier: ByteArray? = null
    private val candidates = LinkedHashMap<Width, BitSet>()

    val active: Boolean get() = snapshot != null

    @Synchronized
    fun reset() {
        snapshot = null
        earlier = null
        candidates.clear()
    }

    /** Starts a search. A null [value] means the value is unknown: keep everything. */
    @Synchronized
    fun start(widths: List<Width>, value: Long?): Boolean {
        val now = ByteArray(RAM_SIZE)
        if (!readRam(now)) return false
        candidates.clear()
        for (width in widths.sortedBy { it.bytes }) {
            if (value != null && value !in 0..width.max) continue
            val count = RAM_SIZE / width.bytes
            val set = BitSet(count)
            if (value == null) set.set(0, count)
            else for (i in 0 until count) if (read(now, i * width.bytes, width) == value) set.set(i)
            candidates[width] = set
        }
        snapshot = now
        earlier = null
        return true
    }

    /** Narrows the results by comparing with the previous scan. [value] is only used by EQUAL. */
    @Synchronized
    fun refine(filter: Filter, value: Long? = null): Boolean {
        val before = snapshot ?: return false
        if (filter == Filter.EQUAL && value == null) return false
        val now = ByteArray(RAM_SIZE)
        if (!readRam(now)) return false
        for ((width, set) in candidates) {
            var i = set.nextSetBit(0)
            while (i >= 0) {
                val offset = i * width.bytes
                val current = read(now, offset, width)
                val old = read(before, offset, width)
                val keep = when (filter) {
                    Filter.EQUAL -> current == value
                    Filter.CHANGED -> current != old
                    Filter.UNCHANGED -> current == old
                    Filter.INCREASED -> current > old
                    Filter.DECREASED -> current < old
                }
                if (!keep) set.clear(i)
                i = set.nextSetBit(i + 1)
            }
        }
        earlier = before
        snapshot = now
        return true
    }

    /** Number of distinct addresses still matching. */
    @Synchronized
    fun count(): Int {
        val all = BitSet(RAM_SIZE)
        for ((width, set) in candidates) {
            var i = set.nextSetBit(0)
            while (i >= 0) {
                all.set(i * width.bytes)
                i = set.nextSetBit(i + 1)
            }
        }
        return all.cardinality()
    }

    /** The first [limit] matching addresses, with current values. */
    @Synchronized
    fun results(limit: Int): List<Hit> {
        val before = earlier ?: snapshot ?: return emptyList()
        val now = ByteArray(RAM_SIZE)
        if (!readRam(now)) return emptyList()
        val offsets = java.util.TreeSet<Int>()
        for ((width, set) in candidates) {
            var i = set.nextSetBit(0)
            var taken = 0
            while (i >= 0 && taken < limit) {
                offsets.add(i * width.bytes)
                taken++
                i = set.nextSetBit(i + 1)
            }
        }
        return offsets.take(limit).map { offset ->
            val widths = candidates.filter { (w, set) -> offset % w.bytes == 0 && set.get(offset / w.bytes) }.keys.toList()
            // Show the widest match so a large value is not displayed truncated.
            val shown = widths.last()
            Hit(offset, widths, read(now, offset, shown), read(before, offset, shown))
        }
    }

    companion object {
        const val RAM_SIZE = 0x400000
        const val RAM_BASE = 0x02000000

        fun read(ram: ByteArray, offset: Int, width: Width): Long {
            var value = 0L
            for (i in 0 until width.bytes) value = value or ((ram[offset + i].toLong() and 0xFF) shl (8 * i))
            return value
        }

        fun encode(value: Long, width: Width): ByteArray =
            ByteArray(width.bytes) { (value ushr (8 * it)).toByte() }
    }
}
