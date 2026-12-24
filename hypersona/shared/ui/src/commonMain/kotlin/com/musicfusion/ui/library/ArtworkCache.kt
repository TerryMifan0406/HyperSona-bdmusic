package com.musicfusion.ui.library

/**
 * A small bounded cache for decoded artwork source bytes. It intentionally
 * never grows with the size of the music library; evicted tracks fall back to
 * the generated artwork placeholder and can be loaded again on demand.
 */
internal class ArtworkCache(
    private val maxEntries: Int = 200,
    private val maxBytes: Long = 32L * 1024 * 1024
) {
    private val entries = LinkedHashMap<String, ByteArray>()
    private var totalBytes = 0L

    fun get(trackId: String): ByteArray? = entries[trackId]

    fun remove(trackId: String) {
        entries.remove(trackId)?.let { totalBytes -= it.size }
    }

    fun put(trackId: String, bytes: ByteArray) {
        entries.remove(trackId)?.let { totalBytes -= it.size }
        entries[trackId] = bytes
        totalBytes += bytes.size
        val iterator = entries.entries.iterator()
        while ((entries.size > maxEntries || totalBytes > maxBytes) && iterator.hasNext()) {
            val entry = iterator.next()
            totalBytes -= entry.value.size
            iterator.remove()
        }
    }

    fun retainAll(ids: Set<String>) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (!ids.contains(entry.key)) {
                totalBytes -= entry.value.size
                iterator.remove()
            }
        }
    }

    fun clear() {
        entries.clear()
        totalBytes = 0L
    }

    fun size(): Int = entries.size

    fun bytes(): Long = totalBytes
}
