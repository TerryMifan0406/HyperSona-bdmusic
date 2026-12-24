package com.musicfusion.sync

object LogicalMediaId {
    /**
     * Stable cross-device identity derived from normalized metadata, never a
     * local path. Ambiguous duplicates remain separate IDs and can be handled
     * by the user; this function must not merge by path or file name alone.
     */
    fun from(title: String, artist: String, album: String, durationMs: Long): String {
        val normalized = listOf(title, artist, album)
            .joinToString("\u001f") { it.trim().lowercase() } + "\u001f" + durationMs
        var hash = -0x340d631b7bdddcdbL
        normalized.forEach { ch ->
            hash = hash xor ch.code.toLong()
            hash *= 0x100000001b3L
        }
        return "media-" + hash.toULong().toString(16)
    }
}

class SyncEngine(
    private val provider: SyncProvider,
    private val deviceId: String,
    private val policy: SyncPolicy = SyncPolicy()
) {
    suspend fun synchronize(
        localChanges: List<SyncChange>,
        cursor: SyncCursor?
    ): SyncOutcome {
        val allowed = localChanges.filter { policy.allows(it.entityType) }
        val download = when (val result = provider.download(cursor)) {
            is SyncProviderResult.Failure -> return failed(result.error, cursor ?: SyncCursor())
            is SyncProviderResult.Success -> result.value
        }
        val upload = when (val result = provider.upload(allowed)) {
            is SyncProviderResult.Failure -> return failed(result.error, download.cursor)
            is SyncProviderResult.Success -> result.value
        }
        val merged = linkedMapOf<String, SyncChange>()
        val conflicts = mutableListOf<SyncConflict>()
        (download.changes + upload).forEach { change ->
            if (!policy.allows(change.entityType)) return@forEach
            val existing = merged[change.key()]
            if (existing == null) {
                merged[change.key()] = change
            } else {
                when {
                    change.version > existing.version -> merged[change.key()] = change
                    change.version < existing.version -> Unit
                    !existing.sameContent(change) -> {
                        val changeIsLocal = change.deviceId == deviceId
                        conflicts += SyncConflict(
                            change.key(),
                            if (changeIsLocal) change else existing,
                            if (changeIsLocal) existing else change
                        )
                    }
                    else -> Unit
                }
            }
        }
        val nextVersion = maxOf(
            download.cursor.version,
            download.changes.maxOfOrNull { it.version } ?: 0L,
            merged.values.maxOfOrNull { it.version } ?: 0L
        )
        return SyncOutcome(
            status = if (conflicts.isEmpty()) SyncStatus.SUCCESS else SyncStatus.CONFLICT,
            cursor = SyncCursor(nextVersion),
            changes = merged.values.toList(),
            conflicts = conflicts,
            error = null
        )
    }

    private fun failed(error: SyncError, cursor: SyncCursor): SyncOutcome = SyncOutcome(
        status = if (error.kind == SyncErrorKind.CONFLICT) SyncStatus.CONFLICT else SyncStatus.ERROR,
        cursor = cursor,
        changes = emptyList(),
        conflicts = emptyList(),
        error = error
    )
}
