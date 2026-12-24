package com.aritxonly.bdfun.infra.bili.dto

/**
 * 投屏用的渐进流（TV playurl 的 durl）。
 *
 * 投屏设备只认单文件 MP4，DASH 分轨在这里不可用，所以只保留整段地址；
 * 字段与 PiliPlus 的 Durl 一致：url / backup_url / length。
 */
internal data class CastPlayUrlDto(
    val url: String,
    val backups: List<String>,
    val durationMs: Long,
)
