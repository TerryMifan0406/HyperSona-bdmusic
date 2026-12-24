package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.R

/**
 * bdFun 专用素材，随应用资源一起维护。
 * 只暴露 drawable 契约，让播放器与输入框继续沿用原尺寸、按压和 tint。
 */
internal object TeakIcon {
    val Star = R.drawable.act_star
    val Share = R.drawable.act_share

    val CommentBubble = R.drawable.comment_bubble

    val Fullscreen = R.drawable.ic_fullscreen
    val Play = R.drawable.fs_play
    val SeekThumb = R.drawable.ic_seek_thumb

    // 用户为本轮全屏播放器提供的图标（黑底白图已转透明 PNG）
    val PlayerPlay = R.drawable.fs_play
    val PlayerDanmakuOn = R.drawable.fs_danmaku_on
    val PlayerDanmakuOff = R.drawable.fs_danmaku_off
    val PlayerDanmakuSettings = R.drawable.fs_danmaku_settings
    val PlayerNext = R.drawable.fs_next
    val PlayerComment = R.drawable.fs_comment
    val PlayerStar = R.drawable.fs_star
    val PlayerShare = R.drawable.fs_share
}
