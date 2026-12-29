package com.aritxonly.bdfun.account

data class LxSourceMeta(
    val name: String,
    val description: String = "",
    val version: String = "",
    val author: String = "",
    val homepage: String = "",
    val id: String = "user_api_hypersona",
)

data class LxSourceCapability(
    val actions: Set<String>,
    val qualities: List<String>,
)

data class LxSourceInitInfo(
    val sources: Map<String, LxSourceCapability>,
)

data class LxSourceSummary(
    val id: String,
    val name: String,
    val description: String = "",
    val version: String = "",
    val author: String = "",
    val origin: String = "",
    val importedAt: Long = 0L,
)

data class LxSourceState(
    val loaded: Boolean = false,
    val hasScript: Boolean = false,
    val name: String = "",
    val initializing: Boolean = false,
    val initialized: Boolean = false,
    val error: String? = null,
    val sources: Set<String> = emptySet(),
    val capabilities: Map<String, LxSourceCapability> = emptyMap(),
    val activeId: String = "",
    val history: List<LxSourceSummary> = emptyList(),
)

internal data class LxSourceRecord(
    val id: String,
    val meta: LxSourceMeta,
    val script: String,
    val origin: String = "",
    val importedAt: Long = 0L,
) {
    fun summary(): LxSourceSummary = LxSourceSummary(
        id = id,
        name = meta.name,
        description = meta.description,
        version = meta.version,
        author = meta.author,
        origin = origin,
        importedAt = importedAt,
    )
}

internal data class LxQualityChoice(
    val lxQuality: String,
    val quality: MusicQuality,
    val codec: String,
    val bitrate: Int,
)

data class LxSourceResolution(
    val source: ResolvedMusicSource? = null,
    val error: String? = null,
)

sealed interface LxImportResult {
    data class Success(val name: String, val sources: Set<String>) : LxImportResult
    data class Failure(val message: String) : LxImportResult
}
