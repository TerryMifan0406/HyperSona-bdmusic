package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.infra.bili.dto.CastPlayUrlDto
import org.json.JSONObject

/**
 * TV playurl 的 data.durl 只取第一段。
 *
 * 与 PiliPlus 的投屏一致：只投 `durl.first`，备用地址按 backup_url 顺序补；
 * 时长优先 data.timelength，缺失时回退 durl[].length（PiliPlus 两个字段都读）。
 */
internal fun readCastPlayUrl(data: JSONObject): CastPlayUrlDto {
    val first = data.optJSONArray("durl")?.optJSONObject(0)
    return CastPlayUrlDto(
        url = first?.s("url").orEmpty(),
        backups = jsonStrings(first?.optJSONArray("backup_url")),
        durationMs = data.l("timelength").takeIf { it > 0 } ?: first?.l("length") ?: 0L,
    )
}
