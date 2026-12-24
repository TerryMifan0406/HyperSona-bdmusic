package com.aritxonly.bdfun.core.domain

/**
 * 打开视频时按当前网络类型选默认清晰度。
 *
 * 无线网络用无线档、移动数据用移动档；两档都只是「进页面时的默认值」，
 * 移动网自动档的封顶仍由 [AutomaticVideoQualitySelector] 负责，不在这里重复判断。
 */
fun defaultVideoQuality(cellular: Boolean, wifiQuality: Int, cellularQuality: Int): Int =
    if (cellular) cellularQuality else wifiQuality
