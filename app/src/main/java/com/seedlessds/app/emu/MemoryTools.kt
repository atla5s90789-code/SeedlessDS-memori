package com.seedlessds.app.emu

import com.seedlessds.app.SeedlessBridge

/** Search state, memory writes and value freezing for the running game. */
object MemoryTools {
    data class Frozen(val offset: Int, val width: MemorySearch.Width, val value: Long)

    private val lock = Any()
    private val frozen = LinkedHashMap<Int, Frozen>()
    private var freezer: Thread? = null

    val search = MemorySearch { buffer ->
        synchronized(lock) { SeedlessBridge.readMemory(0, buffer, buffer.size) == buffer.size }
    }

    fun write(offset: Int, width: MemorySearch.Width, value: Long): Boolean = synchronized(lock) {
        val bytes = MemorySearch.encode(value, width)
        SeedlessBridge.writeMemory(offset.toLong(), bytes, bytes.size) == bytes.size
    }

    fun frozenValues(): List<Frozen> = synchronized(lock) { frozen.values.toList() }

    fun freeze(offset: Int, width: MemorySearch.Width, value: Long) = synchronized(lock) {
        frozen[offset] = Frozen(offset, width, value)
        if (freezer == null) freezer = Thread(::freezeLoop, "memory-freeze").apply { isDaemon = true; start() }
    }

    fun unfreeze(offset: Int) {
        synchronized(lock) { frozen.remove(offset) }
    }

    /** Call before a game is loaded or closed: nothing may be written after this returns. */
    fun reset() {
        synchronized(lock) { frozen.clear() }
        search.reset()
    }

    private fun freezeLoop() {
        while (true) {
            synchronized(lock) {
                if (frozen.isEmpty()) {
                    freezer = null
                    return
                }
                for (entry in frozen.values) write(entry.offset, entry.width, entry.value)
            }
            Thread.sleep(16)
        }
    }
}
