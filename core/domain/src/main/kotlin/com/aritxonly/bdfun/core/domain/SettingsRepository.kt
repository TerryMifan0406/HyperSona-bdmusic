package com.aritxonly.bdfun.core.domain

interface AppearanceSettings {
    var dynamicColor: Boolean
    var refractionEnabled: Boolean
    var tabClickRefresh: Boolean
    var bottomBarRaise: Boolean
    var animationsEnabled: Boolean
    /** 预测性返回：手指返回手势过程中是否预览上一页；关闭时松手才提交。 */
    var predictiveBackEnabled: Boolean
    var darkMode: Int
    var colorStyle: Int
    var designStyle: Int
    var interfaceStyle: Int
    var homeChannels: Set<String>
    /** 首页频道 Tab 的显示顺序；只影响顺序，是否显示仍由 [homeChannels] 决定。 */
    var homeChannelOrder: List<String>
    /** 动态页顶部 Tab 的显示开关；「全部」始终开启。 */
    var dynamicFeedTabs: Set<String>
    /** 动态页顶部 Tab 的顺序。 */
    var dynamicFeedTabOrder: List<String>
    var dynamicUpdateReminder: Boolean
    /** 动态页「直播UP主显示」：关闭后头像行不再列出直播 UP。 */
    var liveUpDisplay: Boolean
    /** 查看动态/转发动态大图时，底部动态信息面板是否默认展开。 */
    var photoViewerDynamicInfo: Boolean
    var homeCardStyle: Int
    var showRecommendationTags: Boolean
    /** 首页大卡自动播放：只在大卡样式下生效，默认关闭（避免首页一进来就耗流量）。 */
    var homeLargeAutoPlay: Boolean
    /** 首页大卡自动播放是否静音（默认静音，卡片上的喇叭按钮切换）。 */
    var homeLargeAutoPlayMuted: Boolean
    /** 首页大卡自动播放默认画质，最高 1080P(80)。 */
    var homeLargeAutoPlayQuality: Int
    var shadowsEnabled: Boolean
    var scrollTopEnabled: Boolean
    var scrollTopSide: Int
    var scrollTopPages: Set<String>
    var blurEnabled: Boolean
    /** 全局触感/震动总开关；关闭后 App 内不再触发任何震动。 */
    var vibrationEnabled: Boolean
    var commentFontScale: Float
    var splashWallpaper: String
    var fontScale: Float
    fun isScrollTopPageEnabled(page: String): Boolean
    fun setScrollTopPageEnabled(page: String, enabled: Boolean)
    fun prepareBlurSession()
    fun markBlurSessionHealthy()
}

interface PlaybackSettings {
    var adaptiveBuffering: Boolean
    /** 旧版单一默认清晰度；仅保留兼容读取与旧备份回滚，新逻辑不再写入。 */
    var qualityPreference: Int
    /** 无线网络默认清晰度；0 = 自动。 */
    var wifiQualityPreference: Int
    /** 移动网络默认清晰度；0 = 自动。移动网自动档的封顶仍由选档器负责。 */
    var cellularQualityPreference: Int
    var lowPower: Boolean
    var autoRotate: Boolean
    var showPortraitEntry: Boolean
    var videoImmersiveStatusBar: Boolean
    var backgroundPlay: Boolean
    /** 后台播放（退出 App/锁屏）时自动进入画中画；只在 [backgroundPlay] 开启时出现。 */
    var backgroundPip: Boolean
    /** 旧开关：退出视频页停止。现在只是 continueAfterVideoExit 的反向别名。 */
    var stopOnVideoPageExit: Boolean
    /** 退出视频页后是否继续播放（默认关）。开始页和设置页是同一个设置。 */
    var continueAfterVideoExit: Boolean
    var showDiscAfterVideo: Boolean
    var exitVideoControl: Int
    var discBreathEnabled: Boolean
    var discBreathCoverColor: Boolean
    var autoPlay: Boolean
    /** 视频开始播放时自动进入全屏（默认关）。 */
    var autoFullscreen: Boolean
    /** 视频播放结束后自动退出全屏（默认关）。 */
    var autoExitFullscreen: Boolean
    var autoPlayNext: Boolean
    /** 全屏循环播放：0 不循环 / 1 单集循环 / 2 列表循环。换视频、重进页面都要沿用上次的选择。 */
    var loopMode: Int
    var dynamicAutoPlay: Boolean
    var dynamicAutoPlayMuted: Boolean
    var dynamicAutoPlayQuality: Int
    var bluetoothLatencyEnabled: Boolean
    var loudnessEq: Boolean
    var resumePlayback: Boolean
    var gestureBrightnessVolume: Boolean
    var gestureCenterFullscreen: Boolean
    var gestureBoostSwipe: Boolean
    var defaultPlaybackSpeed: Float
    var boostDefaultSpeed: Float
    var showFullscreenTime: Boolean
    var showFullscreenActions: Boolean
    var showFullscreenRecommendations: Boolean
    var progressBarMode: Int
    var chapterProgressAlwaysVisible: Boolean
    /** 空降助手：0 关闭 / 1 提示 / 2 自动跳过。 */
    var sponsorSkipMode: Int
    var bluetoothLatencyMs: Int
    var decoderMode: Int
    var codecPreference: String
    var cdnService: String
    /** 自动过滤并从播放列表队列中剔除 VIP/付费歌曲；不修改平台原歌单。 */
    var filterVipTracks: Boolean
    /** 无 VIP 权限时官方线路 VIP 歌曲试听 5 秒后自动跳过；与 filterVipTracks 互斥。 */
    var vipPreviewSkip: Boolean
}

interface DanmakuSettings {
    var danmakuEnabled: Boolean
    var danmakuScale: Float
    var danmakuSpeed: Float
    var danmakuOn: Boolean
    var danmakuScaleInline: Float
    var danmakuScaleFullscreen: Float
    /** 直播弹幕字号与视频分开（直播默认 1 倍）。 */
    var liveDanmakuScaleInline: Float
    var liveDanmakuScaleFullscreen: Float
    var danmakuArea: Float
    var danmakuSpeedPref: Float
    var danmakuOpacity: Float
    var danmakuStroke: Float
    var danmakuLowRefresh: Boolean
    var danmakuPortraitGuard: Boolean
    var danmakuDedupe: Boolean
    var danmakuSubtitleGuard: Boolean
    var danmakuBlockScroll: Boolean
    var danmakuBlockFixed: Boolean
    var danmakuBlockColor: Boolean
    var danmakuBlockAdvanced: Boolean
    var danmakuBlockCount: Boolean
    var danmakuKeywordFilter: Boolean
    var danmakuKeywords: Set<String>
    var hotDanmakuEnabled: Boolean
    /** 视频互动（弹幕投票/评分/关注等指令卡片）：关闭后播放器不再显示这些浮层。 */
    var videoInteraction: Boolean
}

interface MessageSettings {
    var showIpLocation: Boolean
    var sentHistoryEntry: Boolean
    /** 评论区 AI 人格账号（「大肥鱼」类）屏蔽总开关；默认关闭，不改变现有阅读体验。 */
    var commentAiBlockEnabled: Boolean
    /** 屏蔽强度：1 小杯 / 2 标准 / 3 杀戮 / 4 只屏蔽 @（取值对齐上游脚本的 tier）。 */
    var commentAiBlockStrength: Int
    /** 楼中楼处理：0 只删命中的楼中楼 / 1 整楼删除 / 2 不管楼中楼。 */
    var commentAiBlockReplyMode: Int
}

interface GeneralSettings {
    var previewNoticeAcked: Boolean
    var smartRefresh: Boolean
    var notifAsked: Boolean
    var recommendWeb: Boolean
    var showViewerCount: Boolean
    var showHotSearch: Boolean
    /** 搜索首页是否展示「搜索记录」板块。 */
    var showSearchHistory: Boolean
    /** 搜索首页是否展示「搜索发现」板块（与热搜是两个独立开关）。 */
    var showSearchDiscovery: Boolean
    /** 搜索输入时是否展示搜索建议。 */
    var showSearchSuggestions: Boolean
    var autoCheckUpdate: Boolean
    /** 冷启动直接进入竖屏模式（与长按首页进入的是同一个竖屏信息流）；退出后回首页。 */
    var launchPortraitFeed: Boolean
    /**
     * 屏蔽所有竖屏模式相关功能：竖屏信息流/预加载不再创建、首页长按入口失效、
     * 视频详情的「竖屏模式进入通道」强制关闭且置灰。
     */
    var portraitModeDisabled: Boolean
    var onboardingAcked: Boolean
    var termsAckedVersion: String
    var lastSeenVersion: String
    val searchHistory: List<String>
    fun addSearchHistory(keyword: String)
    fun clearSearchHistory()

    /**
     * 批量移除首页搜索记录：按关键词精确匹配，一次写入落盘。
     * 全删完时直接清空键，与 [clearSearchHistory] 结果一致。
     */
    fun removeSearchHistory(keywords: Collection<String>)
    /**
     * 页面级搜索记录（收藏 / 历史 / 稍后再看等）：和首页搜索历史互相隔离，
     * 只记录发生在该页面的关键词，不读写 `searchHistory`。
     */
    fun searchHistory(scope: String): List<String>
    fun addSearchHistory(scope: String, keyword: String)
    fun clearSearchHistory(scope: String)
}

interface SettingsRepository : AppearanceSettings, PlaybackSettings, DanmakuSettings, MessageSettings, GeneralSettings {
    val appearance: AppearanceSettings
    val playback: PlaybackSettings
    val danmaku: DanmakuSettings
    val message: MessageSettings
    val general: GeneralSettings
}
