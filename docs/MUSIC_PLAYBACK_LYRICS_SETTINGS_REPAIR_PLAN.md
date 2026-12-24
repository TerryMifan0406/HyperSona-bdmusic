# QQ 播放、酷狗歌词与设置页修复计划

审计日期：2026-12-22  
状态：1.4.22 的 QQ 播放与酷狗歌词未通过真机式模拟器验收；1.4.23 针对性代码修改已写入，当前构建被缺失的 Miuix `build-logic` composite 文件阻断，尚未安装验收。  
范围：只处理 QQ 已登录歌单无法播放、酷狗歌曲歌词持续为空、“我的”页设置内容为空三项问题。网易云不在本计划范围内，也不是完成这三项修复的前置条件。

## 结论摘要

| 问题 | 当前判断 | 证据强度 |
|---|---|---|
| QQ 歌单可见但不能播放 | 登录态至少能被账号页识别；更可能卡在歌曲 ID、vkey 响应解析或播放 URL 交接。尚未取得失败曲目的设备响应，不能把缺认证字段或响应结构变化写成已确认根因。 | 待真机确认 |
| 酷狗歌词始终为空 | 当前歌词流程对歌曲标识组合尝试后，只接受 `preferredText` 非空的响应；候选 ID 是否对应接口所需的实际 Audio ID、接口是否返回其他格式、解析是否丢弃文本，均需要逐层取证。 | 代码路径已确认，具体失败点待验证 |
| “我的”页设置为空 | `settings-index.json` 声明了 `settings/lyrics` 分类，但 `settings-seperation.json` 没有对应一级入口；分组解码要求两者路由集合完全一致，失败后 `SettingsStore` 返回空分组。 | 静态代码可确认 |

## 1. QQ：歌单可见但无法播放

### 已观察到的现象

- 用户已完成 QQ 音乐微信扫码登录；账号页显示登录成功及账号名，因此目前没有证据表明 QQ 登录整体失效。
- QQ 歌单能够显示，说明至少有一条账号凭证读取和歌单数据读取路径可用。
- 播放仍失败，故排查重点应放在“歌单条目 → 播放曲目标识 → vkey → 播放 URL → 播放器”链路，不能仅凭播放失败回头改登录入口。

### 初步根因假设

1. **曲目标识类型不匹配。** 歌单对象可能同时含歌曲 ID、`songmid`、`strMediaMid` 等字段；vkey 接口所需字段若拿错，可能返回业务成功但没有对应播放地址。
2. **vkey 响应解析过于固定。** 当前代码读取 `data.midurlinfo[0].purl`，假设 `midurlinfo` 是对象且含 `list` 数组。若设备返回结构不同或字段为空，解析结果会成为空播放地址。
3. **认证字段或凭证选取不完整。** vkey 请求的 `comm` 字段与同文件通用 QQ RPC 的认证参数可能不一致。补 `authst`、`platform` 或调整凭证优先级属于候选修复，必须先用实际请求/响应验证，不能预设它就是原因。
4. **播放地址已解析但没有交给播放器。** 即使 `purl` 非空，还要确认域名拼接、URL 编码、请求头及播放器 `MediaItem` 设置没有在交接处丢失。

### 修复步骤

1. 固定一首当前 QQ 歌单中可复现的歌曲，记录脱敏后的曲目标识类型、vkey HTTP 状态、QQ 业务码、响应字段结构、`purl` 是否为空，以及最终播放器收到的 URL 是否有效。不得记录 Cookie、token 或完整原始响应。
2. 对照实际响应确认 vkey 接口需要的歌曲字段；在请求构造处传入正确标识，并保留现有登录 Cookie 与播放器行为。
3. 根据实际响应兼容必要的字段形态，至少区分“接口拒绝/无权限”“无可用音质或资源”“响应解析失败”“播放地址已获得但播放器失败”，避免都折叠成同一个空地址。
4. 只有当抓取结果显示认证参数缺失导致业务拒绝時，才补齐 `authst`、`platform` 或调整凭证识别；随后重试同一曲目确认业务码和 `purl` 的变化。
5. 如果播放 URL 已有效，再沿播放器入口追踪 URL、请求头及播放错误码，修复实际断点。

### 验收条件

- 已登录 QQ 账号的歌单仍可见，至少一首原先失败的歌曲能够开始播放。
- 通过日志可区分 vkey 请求失败、无资源、解析失败和播放器失败；日志不包含 Cookie/token。
- 网易云、酷狗的播放链路和现有页面布局、动画不发生无关变化。

## 2. 酷狗：歌曲歌词始终为空

### 已观察到的代码路径

- `HyperSonaAuthBackend.lyrics()` 对酷狗同时组合尝试 `playbackId`/`id` 与 `kugouAlbumAudioId`/`id`，并在 `preferredText` 非空时停止。
- 只有 `preferredText` 非空才会生成歌词结果；所有请求返回空文本、错误被压成非成功结果，或响应未映射到 `preferredText`，都会在上层表现为“暂无歌词”。
- `MusicLyrics.kt` 处理 LRC、增强 LRC、KRC 等歌词文本。若接口返回的是当前解析器没有识别的格式，歌词可能被丢弃或解析成空。
- 用户此前观察到酷狗扫码页面曾提示登录成功，但账号列表一度仍显示未登录。这说明账号显示状态曾不一致，需在排查歌词时确认当前酷狗凭证是否已保存并可供歌词请求复用；它本身尚不足以证明歌词失败由登录态造成。

### 初步根因假设

1. 传给歌词接口的 `hash` 与 `albumAudioId` 来源不对应，特别是 `id` 作为兜底值时可能并非接口要求的酷狗 Audio ID。
2. 歌词请求实际失败或遭拒，但上层将失败、无歌词和解析失败都折叠为 `null`，所以界面只显示同一种状态。
3. 接口返回了歌词，但歌词类型/字段映射或解析器没有保留响应文本。
4. 当前歌曲确实没有歌词。该情况必须与前三类故障分开，不能由单首歌推断整个酷狗模式不可用。

### 修复步骤

1. 先用一首已知有歌词的酷狗歌曲核对账号状态：确认扫码凭证确实落库，并且账号页与歌词请求使用同一会话。只记录登录状态和脱敏诊断值，不输出凭证。
2. 为同一歌曲记录脱敏的 hash/Audio ID 标识来源、HTTP 与业务结果类别、返回的歌词字段名/格式及文本是否为空；分别测试主 ID 与备用 ID，找出实际命中组合。
3. 若确认主请求应使用歌曲实际 Audio ID，则优先传入该字段；只有该请求无效时才按已验证的备用 ID 回退。不要把不确定的 `id` 伪装成已确认 Audio ID。
4. 若响应含歌词，补齐对应字段映射或格式解析；解析器应保留合法的普通 LRC/KRC 内容，并对不支持格式返回可诊断结果，而非静默变成“无歌词”。
5. 将“未登录/请求失败/接口明确无歌词/格式不支持/解析失败”分成内部结果状态，界面继续使用现有组件和视觉风格。

### 验收条件

- 至少两首平台确认有歌词的酷狗歌曲能显示歌词，其中一首用于主 ID 验收，一首用于备用/边界情况验收。
- 确认无歌词的歌曲仍能显示现有空状态；请求失败和解析失败可从安全日志区分。
- 歌词时间轴可随播放进度更新；不改歌词页 UI、动画或播放器布局。

## 3. “我的”页设置内容为空

### 已确认根因

- `settings-index.json` 声明了 `settings/lyrics` 分类。
- `settings-seperation.json` 的一级分组没有 `settings/lyrics` 路由。
- `SettingsSeperationIndex` 要求所有一级入口路由与索引中除 `root_footer` 外的分类路由完全相等。当前缺少歌词路由会导致分组解码失败。
- `SettingsStore.loadSettingsSeperation()` 捕获解码错误后返回 `emptyList()`，因此设置分类页没有内容。该回退保护了应用启动，但把配置错误表现成空白页。

### 修复步骤

1. 在 `settings-seperation.json` 为 `settings/lyrics` 添加一个一级入口，沿用现有原生图标名、颜色格式和分组数据结构。
2. 核对索引与分组中的全部路由：每个非 `root_footer` 分类恰好出现一次，不添加重复或不存在的路由。
3. 解码设置索引与分组，确认不再落入空列表回退；进入“我的”页原生设置入口后，确认现有分类及歌词设置项均可见、可打开。
4. 保持“我的”页设置图标、Teak 原生组件、设置页布局和动画不变；本项只修正设置分组配置。

### 验收条件

- “我的”页设置入口可达，设置首页不再为空白。
- 外观、播放器、内容与个人、应用信息等原有分类均显示；歌词分类显示其既有设置项。
- 路由无重复、无缺项，日志中不再出现 `settings-seperation` 解析失败。

## 执行顺序与范围控制

1. 先修设置分组配置：根因已由静态代码确认，变更面最小，可单独验收。
2. 再修酷狗歌词：先确认当前账号会话与响应，再修 ID、响应映射或歌词解析中有证据支持的具体断点。
3. 最后修 QQ 播放：先拿到设备上的 vkey 和播放器链路证据，再决定是否修改认证参数、响应解析或播放器交接。
4. 每项分开记录变更和验收结果；不顺手改网易云、不重做登录 UI、不改首页或播放器界面。
5. 如果后续实施并形成新版本，按项目现有规则递增版本号并保留旧版 APK；本计划本身不改版本、不构建 APK。

## 本轮未做事项

- 未改 UI 或动画。
- 未新增自动化测试；构建与模拟器验收待本轮完成。
- QQ 的 vkey 实际响应和酷狗歌词接口实际响应仍需模拟器复现；当前模拟器安装的是旧版 `1.4.2-debug`，不能把旧版状态当作新改动的验收结果。

## 实施记录

- 设置分组新增 `settings/lyrics` 入口，使其与设置索引路由集合一致。
- QQ 歌曲映射不再把数值 `songid` 当作 vkey 所需的 `songmid`；vkey 请求补齐与通用 RPC 一致的认证字段，并兼容 `midurlinfo` 为数组、对象列表或对象自身带 `purl` 的响应形态。
- 模拟器诊断确认酷狗歌词每次以 `UNKNOWN_SHAPE` 失败。根因是 bdFun 构造 `KugouCloudRepository` 时没有注入 `KugouMd3Transport`，令 repository 的 `md3Bridge` 恒为 `null`；这条路径会直接返回“未启用 MD3Music 歌词协议”。因此前一版仅尝试歌曲 ID 不可能修好歌词。
- 已参照 HyperSona 的 `RustKugouCore` 与 `Md3RustKugouTransport` 接线，将嵌入式 Rust 服务 transport 接入 bdFun，加入 JNA 依赖和四种 ABI 的 `libkugou_server.so`；保留真实 hash/Audio ID 优先顺序。
- debug 日志只记录候选数量、结果类别、定时文本是否存在及安全失败类别；不记录曲目 ID、Cookie、token 或原始响应。
- 设置路由和 QQ 播放修复已装入模拟器 `1.4.21-debug`：设置首页显示“歌词”分类；QQ 登录 Terry 的一首每日推荐歌曲成功进入播放状态。
- 由于 1.4.21 APK 已生成，增加 Rust transport 后版本再递增到 `1.4.22`，保留 1.4.21 归档。
- `1.4.22-debug` 已成功构建并安装到模拟器；logcat 确认 x86_64 的 `libkugou_server.so` 成功加载，启动无崩溃。
- “我的”页设置分类曾在 1.4.21 模拟器安装验收中确认包含“歌词”；QQ 登录账号播放一首推荐曲目进入播放状态。
- 1.4.22 安装后尚未捕获一条新的 `MUSIC_LYRICS` 结果日志，因此 Rust transport 已装载，但“歌曲 → MD3 搜词/取词 → 解析显示”的端到端成功尚未确认。旧日志里的 `UNKNOWN_SHAPE` 是未注入 transport 的 1.4.21 结果，不能拿来评价 1.4.22。

## 复核后重新修改（2026-12-22）

用户在 1.4.22 模拟器中实际操作后确认：QQ 歌单能显示，但点击播放提示“暂时无法获取歌单的播放地址”；酷狗播放器歌词页仍显示“暂无歌词”。因此此前“QQ 歌曲进入播放状态”的说法不构成验收，且没有证据证明 QQ 音频实际播放或酷狗歌词已显示。

### 本轮代码修改

- QQ 歌曲模型增加 `qqMediaMid` 和 `qqSongType`，从搜索结果及 QQ 歌单歌曲结构保留媒体文件标识与歌曲类型。
- QQ vkey 请求改为传递歌曲 `songmid`、`songtype` 与媒体文件标识对应的多组文件名（M800/M500/M300/C400/F000），避免只请求 `M800<songmid>.mp3` 导致 `purl` 为空。
- vkey 响应按数组及对象列表收集第一个非空 `purl`，并补充不含凭证、曲目标识或原始响应的 `QQ_PLAYBACK` 诊断类别。
- 酷狗歌词诊断增加文本长度和时间轴格式检查；MD3 本地传输记录歌词接口路径、HTTP 状态或传输异常类型，不写入 Cookie、歌词正文或完整响应。
- 设置入口已经由用户确认出现，保留原设置配置与界面。

### 验收状态

- 这次不能沿用 1.4.22 的结果。需要新构建安装后，在已登录的模拟器里实际触发 QQ 歌曲播放并确认 Media3 到达 `STATE_READY` 且播放进度递增，再点击一首确认有歌词的酷狗歌曲，检查歌词行是否真实出现。
- 本轮当前尝试构建时，源码配置的 Miuix composite checkout 缺少其 `build-logic` 内容，Gradle 在 `module.spotless` 插件解析阶段停止；因此新改动尚未编译或安装，也尚未端到端验收。

## QQ 音乐播放修复（2026-12-23，1.4.42）

- 复现：1.4.41 带登录态请求 `CgiGetVkey`（带多文件名候选、`cv=4747474`、`authst/platform`）返回 `dataCode=0` 但全部 `purl` 为空；分条日志显示 `midurlinfo` 各条 `result=101404`。
- 根因：播放地址请求的 `comm`/`filename` 组合不被 vkey 接口接受；同一账号下 `comm` 使用 `ct=24, cv=0`、不传 `authst/platform`、不传 `filename` 的 `CgiGetVkey` 立即返回有效 `purl`。
- 修复：`qqToken(modern)` 按普通/新版分别取字段计算 `g_tk` / `g_tk_new_20200303`；`playbackUrl` 改为 POST JSON，优先请求无 `filename` 的参考实现，多策略回退（`UrlGetVkey`、带候选文件名），并用安全诊断日志记录每次尝试的返回码与 `purl` 数量（不记录 Cookie/token/完整响应）。
- 验证：1.4.42 装机（`emulator-5554`）实测《Don't Leave (Explicit)》《24 Hours》均在首个策略命中 `result=url_available`，Media3 `STATE_PLAYING` 且进度递增。
- 产物：`C:\Users\w\Downloads\bdFun-1.4.42-debug-62B48EA5.apk`，SHA-256 `62B48EA54077029235BFCF4E01DF08877AC17765983DB373B6FCA48CF674D5D0`。
## QQ 音乐歌词修复（2026-12-24，1.4.43）

- 现象：1.4.42 播放正常但 QQ 歌词始终显示“暂无歌词”；日志为 `MUSIC_LYRICS lookup_finished provider=QQ available=false textChars=0`。
- 根因：`httpJson` 未带 `Referer`（且 UA 仅为 `Mozilla/5.0`），QQ 歌词接口返回 `retcode=-1310`；同请求补 `Referer: https://y.qq.com/` 后匿名与登录态均返回歌词。
- 修复：`httpJson` 统一带 `Referer/Origin/桌面 UA`；QQ 歌词请求补 `notice=0`、`needNewCode=0`、`g_tk`，并记录 `retcode/code/lyric` 长度诊断（不记录正文/Cookie）。
- 验证：1.4.43 装机实测 `provider=qq response retcode=0 code=0 lyricChars=1577`、`available=true`，播放器歌词页正常滚动显示。
- 产物：`C:\Users\w\Downloads\bdFun-1.4.43-debug-B6D2649D.apk`，SHA-256 `B6D2649D71B4B6DFB81D3FDB6F80BA941F6532DEB0F5D92047EE27420A0A0752`。

## 歌词字号与行距调整（2026-12-24，1.4.44）

- 现象：所有平台歌词页字号和行距过大；旧样式 `fontSizeSp=38`，而 `TeakMd3LyricsView.baseLineHeightSp` 实际按 `fontSize * (fontSize / 15) * lineSpacing` 计算，38sp 下行高约 135sp。
- 修复：`MusicPlayerActivity` 统一歌词默认字号改为 26sp（可选 18..36sp），并按字号反算 `lineSpacing = 21 / fontSize`，使实际行高稳定为字号的 1.4 倍；`SettingsDetailContent` 字号滑杆范围与默认值同步更新。所有音乐平台共用该歌词视图。
- 验证：1.4.44 装机（QQ 账号）播放《The Way We Were》，`MUSIC_LYRICS` 日志 `retcode=0`、`available=true`、`textChars=1577`；歌词页字号与行距正常，一屏可见约 9 行，当前行清晰、非当前行虚化。
- 产物：`C:\Users\w\Downloads\bdFun-1.4.44-debug-0B8119FD.apk`，SHA-256 `0B8119FDD18FA270D749F3067C7DFF28680AB922E3B01D568EE8BA101B666A9D`。

## 当前歌词行上移（2026-12-24，1.4.45）

- 现象：正在播放的当前歌词位于屏幕约 70% 高度，整体偏下。
- 根因：`TeakMd3Lyrics.kt` 的居中逻辑直接把 `LazyListItemInfo.offset` 当作视口坐标与 `anchorY` 比较，但该 offset 从 contentPadding 之后算起，少加了 `topPaddingPx`，实际落点为 `topPadding + anchorY`（约 2 倍锚点）。
- 修复：`m1.3/shared/ui/.../TeakMd3Lyrics.kt` 计算当前行中心时补上 `topPaddingPx`，当前行按 `alignPosition=0.36` 准确停在歌词区域 36% 处（整屏约 43% 高度）。
- 验证：1.4.45 装机播放 QQ 歌曲，歌词页当前行 uiautomator bounds 中心 y=1042/2400（约 43%），一屏上方与下方均保留足够行数。
- 产物：`C:\Users\w\Downloads\bdFun-1.4.45-debug-7B49F3A6.apk`，SHA-256 `7B49F3A607343B73AAF7CAA80170524299B65F50FA7525F08DF941479926F859`。

## 歌词页帧率优化（2026-12-24，1.4.46）

- 现象：歌词页体感帧率不足 30fps。模拟器 `top -H` 对比：`lyric_glow=true` 时 RenderThread 约 84%、主线程约 20%；`lyric_glow=false` 时 RenderThread 约 8%。
- 根因：`ActiveLyricText` 每帧读取播放位置并在组合期重建 `AnnotatedString` 与 `Shadow(blurRadius = 12f * bump)` 文本软模糊，导致逐帧重组、重排和昂贵的文本阴影绘制。
- 修复（`m1.3/shared/ui/.../TeakMd3Lyrics.kt`）：
  - `ActiveLyricText` 用 `TextMeasurer.measure` 对整句静态排版一次，`ActiveLyricLayoutCache` 缓存 `TextLayoutResult` 与 `ActiveWordLayout`（按行 `getBoundingBox` 切分字词区间，不随播放进度变化）。
  - 通过 `Layout + Modifier.drawBehind` 在绘制期读取 `positionState.value`，逐字计算当前进度、平滑度、alpha、上浮、bump 与缩放；使用 `withTransform(translate/scale) + clipRect(segment) + drawText(layoutResult, ...)` 绘制，不再逐帧组合。
  - 移除文本 `Shadow` 软模糊，改为每词预建一次 `Brush.radialGradient`，在绘制期按 `radiusX/radiusY/glowAlpha` 绘制椭圆径向光斑近似辉光；`Md3InterludeDots` 的 `positionState.value` 读取移入 `Canvas` 绘制 lambda。
  - 移除 `ActiveLyricText` 未使用的 `textAlign` 参数，并补充 `semantics { this[SemanticsProperties.Text] = listOf(AnnotatedString(fullText)) }` 供无障碍与自动化读取完整歌词。
- 验证（1.4.46 最新构建，模拟器 60Hz 1080x2400，默认 `lyric_glow=true`、`lyric_blur=true`）：
  - 帧率：`dumpsys gfxinfo com.aritxonly.bdfun.debug framestats` 12 秒窗口 `Total frames rendered: 771`（约 60fps），`Janky frames: 0 (0.00%)`、`Number Missed Vsync: 0`、`Number Slow UI thread: 0`、`Number Slow issue draw commands: 0`、`Number Frame deadline missed: 0`；120 帧 `IntendedVsync` 间隔 avg/p50/p90/p99 均 16.67ms，60Hz 满帧。
  - 线程占用：`top -H` 主线程约 12%~16%、RenderThread 约 16%、ExoPlayer 约 8%、MediaCodec 约 4%（优化前 RenderThread 约 84%）。
  - 视觉/功能：浅色与深色主题下歌词正常显示、当前行约 43% 位置（uiautomator 当前句 bounds 中心 y≈1045/2400）；QQ 播放与歌词日志正常（`purlCount=1`、`lyricChars=1577`、`available=true`），应用日志无异常。
  - 说明：模拟器固定 60Hz，已实测满 60fps；真机 120Hz 上限需在真机复核。
- 产物：`C:\Users\w\Downloads\bdFun-1.4.46-debug-EF30A927.apk`（归档 `build\versions\bdFun-1.4.46-debug-EF30A927.apk`），SHA-256 `EF30A927144B50FB9222FDE331AF3600424D79CA09C696D39643C5165E5639A2`。

## QQ / 酷狗收藏修复（2026-12-24，1.4.47）

- 现象：QQ 模式与酷狗模式点击收藏（首页音乐歌单与播放页心形）提示失败或收藏不生效。
- 根因（QQ）：
  - `toHyperSonaTrack` 的 `playbackId` 只读 `songid/songId`，QQ 每日推荐/歌单等来源实际使用数字 `id`，导致 `playbackId=null`；收藏写入因 songId 为空直接返回 false（旧日志表现为 `playbackIdPresent=false`）。
  - `setTrackLiked` 使用 GET + 精简 `comm` 且未带 `tid`/`bFmtUtf8`，`songType` 固定 0；即使拿到数字 songId，`dirId=201` 在网页/PC 信封下也会被 QQ 返回业务码 `80105`。
- 根因（酷狗）：收藏写入仍走 legacy `gateway.kugou.com` 直连；MD3 桥接缺少 `/playlist/tracks/add|del` 本地签名路由、`parseTrack` 漏映射 `fileid` 且 `parsePlaylist` 未识别 `is_def=2` 收藏歌单，旧实现还依赖 legacy 接口二次确认。
- 修复：
  - QQ（`HyperSonaAuthBackend.kt`）：`playbackId` 补读数字 `id`（`songid/songId/id`，正整数校验），`HyperSonaTrack` 新增 `qqCatalogType`（读取 `type` 并回退 `songtype`），按上游 `to_songlist_write_type` 映射 `songType`（0/1→0，5/111/112/113→原值，其余→1）；`setTrackLiked` 改为 POST JSON `musicu.fcg`，`dirId=201`、`tid=0`、`bFmtUtf8=true`、`v_songInfo=[{songId,songType}]`，写入专用 Android 客户端 `comm`（`ct=11`、`cv/v=14090008`、`chid=10003505`、`qq`、`authst`、`tmeAppID=qqmusic`、`tmeLoginType`），并同时校验外层 `code`、业务 `req_0.code`、`data.retCode` 三层结果码；新增 `MUSIC_FAVORITE` 安全诊断日志（只记录 id/类型/结果码，不打印 Cookie/token/响应原文）。
  - 酷狗（`m1.3/shared/platform/.../kugou`）：`KugouMd3Bridge` 新增 `addPlaylistTrack` / `deletePlaylistTrack` 经本地 Rust 签名路由 `/playlist/tracks/add|del`（GET，`listid`+`data`（`标题|hash|album_id|album_audio_id`）/`fileids`，`bypassCache=true`，Cookie/Authorization 透传），要求 `status=1 && error_code=0`；`parseTrack` 补 `songId`/`curMark`/`fileId`（`fileid/file_id`）；`parsePlaylist` 识别 `is_def/isDef=2` 并新增 `KugouCloudPlaylist.isDefaultFavorite`；`KugouCloudRepository` 查询/写入优先 MD3 路由，仅 NETWORK 失败回退 legacy，收藏歌单匹配同时支持 `isDefaultFavorite`、`我喜欢`、`红心`。
  - 测试：`KugouMd3BridgeTest` 新增 3 项（add 管道载荷、del fileid 解析、拒绝不回落 legacy），均通过；原有 `lyricsFetchLrcKrcAndLanguageMetadataThroughRustRoutes` 因既有实现同时按 hash 与歌名搜索会产生 2 次 `/search/lyric`，其断言仍写 1 次，属既有失败，与本次无关。
- 验证（1.4.47，模拟器 `emulator-5554`，QQ 与酷狗账号均已登录）：
  - QQ 首页收藏：`add` 日志 `songId=481164075 ... rootCode=0 responseCode=0 retCode=0 success=true`，心形变红；`del` 成功恢复空心；重新 `add` 后杀进程重启首页仍为红心（服务端读回生效），随后 `del` 恢复。
  - 酷狗首页收藏：`add` 日志 `listId=2 listCount=94 defaultFavorite=true result=success`，心形变红；重启后仍为红心（读回生效），`del` 成功（`listCount=95`）。
  - 播放页收藏：酷狗、QQ 均实测 `add` 成功心形变红、`del` 成功恢复空心；QQ 播放/歌词日志正常（`playbackIdPresent=true`、`purlCount=1`）。
- 产物：`C:\Users\w\Downloads\bdFun-1.4.47-debug-DEA0F7A4.apk`（归档 `build\versions\bdFun-1.4.47-debug-DEA0F7A4.apk`），SHA-256 `DEA0F7A4304430881BFCF2EC86531EE75DC3536BE71E6998560F88A7F6524AFB`。

## 酷狗歌单歌曲名去扩展名与歌手修正（2026-12-24，1.4.48）

- 现象：酷狗「我喜欢」歌单详情里歌曲标题带 `.mp3`（如 `LA Girls.mp3`、`Iceberg (冰山).mp3`），歌手全部显示「未知歌手」。
- 根因：`/playlist/track/all/new` 返回的条目字段是 `name`（形如 `LANY - dna.mp3`）、`singerinfo[]`、`albuminfo`、`timelen`、`fileid`、`mixsongid`；`KugouMd3Bridge.parseTrack` 把 `name` 直接当歌名，未去掉扩展名，未解析 `singerinfo`/`Singers`/`authors` 数组，也未读取 `albuminfo.name` 与 `timelen`。
- 修复：`KugouMd3Bridge.parseTrack` 支持 `name/filename/audio_name` 的「歌手 - 歌名.扩展名」拆分与去后缀（`stripKugouAudioExtension` 覆盖 mp3/flac/wav/ape/m4a/ogg/aac/wma/opus/alac/aiff）；解析 `singerinfo`/`Singers`/`singers`/`authors` 数组歌手与 `albuminfo.name`/`album_info.name`；`durationMs` 补 `timelen`；legacy `KugouCloudApi.toTrack` 标题同步去扩展名。
- 验证：1.4.48 装机打开酷狗「我喜欢」，标题恢复为 `LA Girls`、`Iceberg (冰山)`、`Unloving You` 等，副标题正常显示歌手与专辑（如 `Charlie Puth · Voicenotes`、`Brian Cheng · Iceberg (冰山)`）；`KugouMd3BridgeTest` 新增歌单字段解析测试通过。
- 说明：按用户要求，自本版起产物只保留在 `build\versions`，不再复制到 `Downloads`。
- 产物：`build\versions\bdFun-1.4.48-debug-E6C1B2BF.apk`，SHA-256 `E6C1B2BF7772C16AB77FBAB811F713FF7E69C0057D5C7CD9D6F8A85DBA9AA3FD`。

## 全平台音质模式切换（2026-12-24，1.4.49）

- 参考：GitHub `1989930042-pixel/AliveSmusic`（音质目录 `QualityCatalog.kt`、`PlaybackPreferences.kt`、`AuraViewModel.refreshQualities/selectQuality` 以及 QQ/网易云/酷狗音质解析）；仅作实现参考，不引入其依赖。
- 平台音质目录（按接口能力）：
  - 酷狗：标准（128 MP3）/ 高品（320 MP3）/ 无损（FLAC），对当前曲目逐档探测真实可用性。
  - QQ：标准 / 较高 / HQ 高品质 / SQ 无损品质 / Hi-Res / 臻品音质 / 臻品全景声 / 臻品母带；通过 `music.pf_song_detail_svr/get_song_detail_yqq` 的 `track_info.file`（`size_128mp3`、`size_192ogg`、`size_192aac`、`size_320mp3`、`size_flac`、`size_ape`、`size_hires`、`size_new[]`）获取曲目可用档位。
  - 网易云：标准 / 较高 / 极高 / 无损 / Hi-Res / 高清臻音 / 沉浸环绕声 / 杜比全景声 / 臻音全景声 / 超清母带；通过 `/weapi/song/music/detail/get` 的 `l/m/h/sq/hr/je/sk/db/vi/jm` 解析每首可用档位；`trackUrl` 补 `dolby` 档并支持 `sky` 的 `immerseType=c51`。
- 交互与实现：
  - 播放页标题下方新增音质胶囊，显示实际音质/编码/码率（如 `无损 · FLAC`、`较高 · OGG · 192 kb/s`）；点击展开该曲真实可用档位列表，切换后保存为平台默认并重解析当前流，保留播放位置与播放/暂停状态。
  - 设置 → 歌词 → 播放音质 → 音质设置 可分别为酷狗/网易云/QQ 选择默认音质，修改时若当前播放属于该平台会立即应用；配置存放于 `music_quality` SharedPreferences。
  - QQ 按目标档位生成 vkey filename 候选链（AI00/RS01/Q000/Q001/F000/A000/M800/O600/C600/M500/C400 等），并从 purl 文件名识别实际返回档位；酷狗复用 MD3/legacy 探测并按实际返回 quality 过滤；网易云复用既有 `trackUrl` 并传入目标 level。新增 `MUSIC_QUALITY` 安全诊断日志（provider/options/请求与实际 quality/codec/bitrate，不打印 URL 参数或凭证）。
- 验证：
  - `NeteaseCloudApiTest.songQualityDetailsParsesAvailableLevels` 通过；临时桌面探针实测公开曲目 `186016` 返回 `standard/higher/exhigh/lossless`（44.1kHz，128/192/320/935kbps），探针已删除；网易云匿名取流被拒符合预期。
  - 酷狗（Terry 已登录）：播放《Does It Feel》菜单显示 标准/高品/无损，切无损成功（胶囊显示 `无损 · FLAC`，进度从 1:39 继续走到 2:11）；再切高品日志 `switch provider=KUGOU requested=HIGHER actual=HIGHER codec=MP3 bitrate=320000 positionMs=38840 wasPlaying=true`。
  - QQ（Terry 已登录）：播放《The Way We Were》菜单显示 7 档及编码/码率；选 SQ 无损因当前账号无该档权限（vkey 104003）自动回退，日志 `requested=LOSSLESS actual=HIGHER codec=OGG purlName=O600...OGG`，胶囊显示 `较高 · OGG · 192 kb/s` 且进度保持继续播放；选 HQ 同样回退到较高，验证了自动降级与真实档位显示。
  - 网易云账号当前未登录，未实测登录态播放切换；质量详情接口解析已用真实返回验证。
  - 设置页（歌词 → 音质设置）三平台默认音质列表与选中态已装机核对，偏好落盘正常。
  - `KugouMd3BridgeTest` 新增测试通过（既有歌词测试断言失败仍与本次无关）。
- 产物：`build\versions\bdFun-1.4.49-debug-56FB25C8.apk`（仅 versions，未复制 Downloads），SHA-256 `56FB25C8C71A22FC974F540CEAC59FE3F553AA8504E63136EE473499D7B121E5`。

## Apple Music 聚焦歌词样式与原生歌词设置页（2026-12-24，1.4.50）

- 参考：GitHub `HuangRunHua/Apple-Music-Lyric-Animation`（`LyricCell.swift`、`MusicLyrics.swift`、`PlayView.swift`、`MusicInfoView.swift` 与背景渐变资源）：粉色渐变背景（`#FFDDE1 → #EE9CA7`）、白色粗体歌词、当前行大号无模糊、非当前行统一柔和模糊、左对齐、顶部封面/歌名/歌手信息头、点击歌词 seek 与列表平滑滚动。
- 歌词页样式：
  - `MusicPlayerActivity.kt`：切到歌词面板时背景以 300ms 动画淡入 `#FFDDE1 → #EE9CA7` 渐变，顶栏图标和标题同步渐变为白色；新增 `AppleMusicLyricHeader`（58dp 圆角封面、白色粗体歌名/歌手、原生 `More` 图标圆形按钮打开播放队列）。
  - 新增 `account/LyricsStylePreferences.kt`：统一读写 `music_lyrics` 共享偏好并映射 `Md3LyricStyle`；默认字号 26sp、实际行高 1.4×、置左对齐、当前行位置 36%（整屏约 43%）、静态聚焦样式（`glowEnabled=false`）、非当前行模糊开启、翻译副行开启；播放器监听偏好变化实时刷新。
  - `m1.3/shared/ui/.../TeakMd3Lyrics.kt`：默认样式改为 Apple Music 聚焦样式（粗体 700、非当前行 25/30 缩放与统一 2dp 模糊、非当前行不透明度 0.86、左对齐、水平内边距可配置）；关闭逐字辉光时当前行走静态 `Text` 快速路径，开启逐字辉光时沿用 1.4.46 的排版缓存绘制优化。
- 设置界面（全部原生组件/图标/转场）：
  - 新增 `presentation/settings/page/LyricsStyleSettingsPage.kt`：使用 `TeakSettingsPage`、`TeakSettingsCard`、`TeakSettingsGroupCard`、`TeakSettingsSwitchRow`、`TeakSettingsDropdownRow`、`TeakPreferenceSlider`、`TeakSettingsActionRow` 与 `AppGlyph(teakIcons.Reset)` 原生图标，移除旧的 Material3 Slider/FilterChip/Switch；「Apple Music 歌词样式预览」卡片随字号/行距/对齐/模糊/副行用原生 `animateFloatAsState`/`animateDpAsState`/`spring`/`tween` 联动。该页沿用现有 `SettingsDestination.Lyrics` 详情路由，由设置页原生 `NavDisplay` + `NavTransitions.MiuixDefault` 页面转场呈现。
  - 可调项：字号 18..36sp、行距 1.15..1.8×、当前行位置 22%..55%、对齐方式（置左/居中/置右）、非当前行模糊、逐字扫光与辉光（可选旧动效）、翻译/罗马音副行与内容、LyricInfo 词幕推送、恢复 Apple Music 默认样式。
  - 同期把 1.4.49 的「音质设置」页改为原生 `TeakSettingsPage`/`TeakSettingsGroupCard`/`TeakSettingsDropdownRow`/`TeakSettingsValueRow`（移除自绘 LazyColumn 与 Material3 RadioButton）。
  - `settings-index.json` 动作标题更新为「歌词样式与显示」，并执行 `tools/sync-settings-catalog.py` 同步。
- 验证：1.4.50 装机播放酷狗《Does It Feel》打开歌词页，实拍确认粉彩渐变、白色顶栏、封面/歌名/歌手信息头、左对齐白色粗体当前行、非当前行统一模糊与翻译副行；设置页实拍确认原生卡片/滑杆/开关/下拉弹层与实时预览；切换对齐到居中后 `music_lyrics` 落盘 `Center`，恢复默认按钮重置为 `Left`/26sp/1.4×/36%；`:app:assembleDebug` 通过。
- 产物：`build\versions\bdFun-1.4.50-debug-314FCCFE.apk`（仅 versions），SHA-256 `314FCCFE1CA913F3B16AF4496CD3B85C85968CB4C197B54A017013192F43F273`。

## 歌词封面模糊背景、逐字渐变高亮与帧率优化（2026-12-24，1.4.51）

- 背景：歌词页不再使用粉色渐变，改为封面高斯模糊背景（封面放大 1.08 避免模糊边缘，48dp blur），仅叠加 16%→46% 深色渐变保证白字可读；普通播放页主题遮罩随歌词模式淡出，顶栏/信息头保持白色。
- 逐字歌词：恢复 Apple Music 同款逐字进度并默认开启（`lyric_glow` 默认 true，设置项改名「逐字渐变高亮与辉光」）；`ActiveLyricText` 在 draw 阶段读取平滑位置：整行先画一次未唱半透明底字，已唱词实心亮白，当前词用 `drawText(brush=...)` 横向渐变扫光（亮白→透明羽化边界），并叠加当前词径向辉光；LRC 无逐字时间时整行按行进度渐变扫光。
- 帧率优化：
  - 当前行缩放动画改为在 `graphicsLayer` 绘制阶段读取 `scaleState.value`，避免行切换时整行重组；
  - 未唱底字整行一次 `drawText`，仅对已唱/当前词做裁剪绘制；静态 `TextLayoutResult` 缓存与径向渐变缓存沿用；
  - 实测模拟器 60Hz 播放酷狗《Does It Feel》歌词页 12 秒窗口（包含当前行切换）：`Total frames rendered: 774`，`Janky frames: 1 (0.13%)`，`Number Missed Vsync: 0`，`Number Slow UI thread: 0`，`Number Slow issue draw commands: 1`，`Number Frame deadline missed: 1`。
- 验证：1.4.51 装机截图确认封面模糊背景、白色顶栏/信息头、左对齐粗体当前行、当前词渐变扫光（如 `While the truth is written all` 亮白、`over your face` 渐暗）及非当前行模糊；`:app:assembleDebug` 通过。
- 产物：`build\versions\bdFun-1.4.51-debug-870B2730.apk`（仅 versions），SHA-256 `870B2730A97DDF93377E1874A2ABF3E5DFB4FFFE978D3E5BE4F1957EB15D0F5E`。

## 播放页音质选项卡原生组件化（2026-12-24，1.4.52）

- 现象：播放页标题下方的音质胶囊仍是自绘 `Row + Text + Icon`，下拉菜单使用 Material3 `DropdownMenu/DropdownMenuItem` 与字符 `✓`，与 bdFun 原生视觉/手感不一致。
- 修改（`MusicPlayerActivity.kt`）：
  - 音质胶囊改为 `TeakGlassButton(capsule = true, minHeight = 30.dp)`，内容使用原生 `AppGlyph(teakIcons.VolumeUp)`、`AppGlyph(teakIcons.lucide.ChevronDown)` 与 `MiuixTheme.textStyles.body2`；胶囊由 `TeakMorphMenuAnchor` 登记为菜单锚点，点击箭头通过 `animateFloatAsState + spring` 在 `graphicsLayer` 绘制期旋转（跟随菜单开合，避免逐帧重组）。
  - 删除 Material3 `DropdownMenu/DropdownMenuItem` 与自绘菜单项，改为根 `Box` 中的 `TeakMorphMenuHost` + `TeakMenuItem`：使用 Miuix `GlassTransformPopup` 原生形变/弹簧过渡，选中项由 `GlassPopupItem` 原生勾选图标与主题色标识；加载/失败/空档位显示原生禁用项或错误色菜单项，选择动作经 `dismiss { ... }` 等收起形变结束后再执行。
  - 菜单项保留平台档位摘要（如 `高品 · MP3 · 320 kb/s`、`无损 · FLAC`），高度沿用原生 `TeakMenuItem`。
- 验证（1.4.52，模拟器 `emulator-5554`，酷狗《Does It Feel》）：装机实拍胶囊为原生玻璃胶囊（喇叭图标 + 摘要 + 下箭头）；点击展开 Miuix 玻璃形变菜单，选中项显示原生粉色勾选图标；返回键仅关闭菜单并停留在播放器；切到 `高品 · MP3 · 320 kb/s` 后胶囊即时更新，`shared_prefs/music_quality.xml` 落盘 `kugou_quality=HIGHER`，进度从 0:08 继续播放至 0:28；`:app:assembleDebug` 通过。
- 产物：`build\versions\bdFun-1.4.52-debug-DE0AD3A9.apk`（仅 versions），SHA-256 `DE0AD3A9C094EFC05BA2DC423CFE6592C343FB86A45DF2913E2CB7CBF9BD8DE2`。

## 歌词换行物理弹簧牵连与“我的”页设置入口收口（2026-12-24，1.4.53）

- 参考源码：学习 `C:\Users\w\Documents\Codex-Restored-Projects\HyperModifier模块修复\MusicFusion`（与工作区同源）中 HyperSona 歌词栈：`m1.3/third_party/lyrickt/.../LyricSpring.kt`、`NativeLyricsView.kt`（`updateFocus`/`startMoveBody`/`rebaseActiveSprings`/`DeferredLyricSpring`）与 `AmllWordMotion.kt`。
  - 核心机制：列表布局瞬时对齐到 anchor，每行以旧视觉位置与速度为初值独立跑解析式阻尼弹簧；按可见行从上到下 50ms 递减（`/1.05`）stagger，越靠后的行越晚跟随，形成非线性牵连；行间隔越短刚度越高（`170 + 50 * ratio`，`damping = sqrt(stiffness) * 2.2`，`mass = 0.9`）；跳转/慢速使用 `mass 0.9 / stiffness 90 / damping 15`（轻微回弹）；新目标在 stagger 延迟内到来时保留旧轨迹与速度并延迟切换（`DeferredLyricSpring`）。
- 歌词滚动实现：
  - 新增 `m1.3/shared/ui/.../teak/LyricScrollMotion.kt`：移植弹簧解析解（临界/过阻尼与欠阻尼闭式轨迹）、逐行 `LyricRowSpringMotion`（`retarget` 保留位置与速度、`startFrom` 延迟起振、`hold` 远跳等待、`advance` 逐帧更新 `translationY`）、`followLyricScroll` 编排（顺序换行时 `scrollBy` 瞬时对齐 + 捕获可见行旧位置 + stagger 重定向；点击跳转/大跨度用慢弹簧且不 stagger；首次进入直接对齐；行间隔由当前句与上一句 `startMs` 计算；末句使用收尾参数）。
  - `TeakMd3Lyrics.kt`：删除 `animateScrollBy(tween(FastOutSlowInEasing))` 线性滚动；每行通过 `graphicsLayer { translationY = motion.translationY.floatValue }` 在绘制期读取物理偏移（不逐帧重组），`Md3InterludeDots` 同样接入；`onSeek` 标记 900ms 内的点击跳转并交由慢弹簧处理。
  - 帧率：12 秒播放 + 自动换行实测 `Total frames rendered: 733`、`Janky frames: 0 (0.00%)`、`Number Missed Vsync: 0`、`Number Slow UI thread: 0`、`Number Slow issue draw commands: 0`、`Number Frame deadline missed: 0`；当前行主文本 bounds 中心 y=1184，与吸收头部后的 anchor `499 + 0.36 × 1901 ≈ 1183` 对齐。
- “我的”页：`ui/HyperSonaAboutPage.kt` 删除“应用”分组内的“设置”行整组，保留 `MainMineChrome` 右上角 `MineTopAppBar(showSettings = true)` 设置图标；`MainTabPager.kt` 同步移除不再使用的 `onOpenSettings` 参数与 `navigateToSettings` 导入。装机截图确认“我的”页账号分组后直接进入“开发者”，右上角设置按扭仍可用。
- 验证：1.4.53 装机播放酷狗《Does It Feel》打开歌词页，多次自动换行及点击歌词跳转均平滑落位、无越界/崩溃；`:app:assembleDebug` 通过。
- 产物：`build\versions\bdFun-1.4.53-debug-CD8DD9D8.apk`（仅 versions），SHA-256 `CD8DD9D8B43599F5576B16A599149DD2FCD01733A13286BB9A7F48537FFBB86A`。

## 平板端首页迷你播放器间距与宽屏播放页左右分栏（2026-12-24，1.4.54）

- 首页收起态播放控件（`presentation/shell/MainScaffold.kt`）：
  - 宽屏底栏 `MainWideNavigation` 贴底并使用 `MainWideNavigationEdgePadding = 20.dp`、没有额外 `navigationBarsPadding`；旧迷你播放器仍用 `Height + 12.dp + navigationBarsPadding()`，与底栏胶囊/搜索钮几乎贴在一起。
  - 修复：`wideNavigation` 时迷你播放器改用与宽屏底栏同一基线：不叠加 `navigationBarsPadding`，水平边距 `20.dp` 与底栏对齐，底部间距 `TeakFloatingTabBarDefaults.Height(52.dp) + 20.dp + 20.dp = 92.dp`（底栏上方留 20dp）；手机窄屏保持原 `navigationBarsPadding + 14.dp/Height+12.dp` 不变。
- 宽屏播放页（`MusicPlayerActivity.kt`）：
  - 判定：`smallestScreenWidthDp >= 600 && screenWidthDp > screenHeightDp`（平板/展开折叠屏横屏）；手机与平板竖屏仍走原垂直布局和歌词入口。
  - 宽屏默认页改为 `Row` 左右 1:2 分栏：左 1/3 为 `PlayerMainContent(widePane=true)`，封面尺寸限制为 `min(78% 栏宽, 94% 可用高度, 320.dp)` 并居中，标题/歌手/音质胶囊/进度条/收藏/随机循环/上下首与播放键完整保留；宽屏下整页沿用歌词模式深色封面模糊背景（`lyricsScrim` 在宽屏 player 面板为 1），左栏文字/控件切换为白色/半透明白，进度条轨道使用白色半透明。
  - 右 2/3 直接内嵌 `LyricsContent(showHeader=false)`：去掉原来的封面/歌名信息头以留出歌词空间，沿用 1.4.53 的逐行物理弹簧换行、当前行 36% 锚点（整屏约 43%）、非当前行模糊与翻译副行，宽度随右栏自适应。
  - 省略宽屏歌词页与入口：宽屏顶栏只保留返回、歌曲评论、播放队列与标题，不再显示「歌词」图标；原歌词面板页在宽屏不可达，旋转进入宽屏时若停留在 lyrics 面板会自动回落到分栏播放页；评论/队列仍可切入全屏面板并通过返回回到分栏。
- 验证（模拟平板 2560×1600、320dpi、横屏 1280×800dp）：
  - 首页实拍：迷你播放器上移并与宽屏胶囊底栏/右下搜索钮留出约 20dp 间距，水平边缘与底栏对齐。
  - 宽屏播放页实拍与 uiautomator：左栏进度条 bounds `[48,1196][853,1260]`、封面 `[137,274][765,902]`（约 314dp 方形）；右栏歌词文本起始 x=917；顶栏仅剩 2 个操作图标（评论/队列），无歌词入口；当前行约在屏幕 43% 高度，翻译副行与模糊正常。
  - 宽屏下原生音质形变菜单、队列页、评论页均可打开；恢复手机分辨率 1080×2400/420dpi 后播放器仍为原垂直布局并保留歌词入口与原有 3 个顶栏图标；`:app:assembleDebug` 通过。
- 产物：`build\versions\bdFun-1.4.54-debug-C79A6849.apk`（仅 versions），SHA-256 `C79A684971B52E0156B5839751D0DE1B832FBEACB2AA23D2AF74641CEC1F7FFF`。

## 平板首页 CoverFlow 卡片等间距（2026-12-24，1.4.55）

- 现象：平板模式下首页「每日推荐」与前后的卡片挤在一起（相邻卡片被中心卡遮住、没有可见间隙），而外侧卡片之间却有明显空隙；滑到首/末卡片时还会出现某段间距异常放大。
- 根因（`MainTabPager.kt` 的 `MusicHomeCoverFlow`）：卡片水平位移原为 `-offset * size.width * 0.35f`，线性把相邻卡往中心卡下面拉 0.35 卡宽，而旋转/缩放后的外侧卡投影变窄，导致中心-相邻间隙为 0、相邻-外卡间隙约 84px；且 `offset` 先被夹在 `[-2,2]`，第 3 张以外同屏卡片拿到相同位移，在首/末页出现额外大空隙。
- 修复（仅宽屏，手机保持原参数）：`BoxWithConstraints` 中 `maxWidth >= 600.dp` 时按旋转卡片实际投影宽度（约 0.525 × 内层卡宽）重新计算每档位移：
  - 相邻卡从原向内收拢改为按 `gap - 2 * 6dp` 外移，与中心卡留出统一视觉间距；
  - 外卡位移扣除投影宽度与 page 宽差，使中心↔相邻↔外卡之间的可见间距相同；
  - 平移计算改用未夹取的原始页偏移，超过 2 页的卡片继续按等步长向外排列，首/末页与其他页间距一致；
  - 宽度 1280dp 横屏下目标间距取上限 24dp；平板竖屏（800dp）自动收敛到 6dp 以不超出屏幕；手机 `balancedWide=false` 继续使用旧 coverflow 公式。
- 验证（模拟平板 2560×1600 / 320dpi 横屏）：
  - 初始「每日推荐」居中时在卡片区域 y=470 扫描实际像素：`[452..699] [748..995] [1044..1515] [1564..1811] [1860..2107]`，四段间距全部为 48px（24dp），左右严格对称；
  - 左滑切到最后的「红心电台」后，可见卡片间隙仍全部为 48~49px，不再出现旧版首/末页的大空洞；滑动/点击切换正常；
  - 恢复手机 1080×2400 / 420dpi 后首页 coverflow 仍为原布局；`:app:assembleDebug` 通过。
- 产物：`build\versions\bdFun-1.4.55-debug-84F7D206.apk`（仅 versions），SHA-256 `84F7D2069F6A677BE575BBE7398D40F8E2F60669EF206B5ABBDE41C4C1F7A336`。

## HyperSona 品牌收尾：包名 / 应用名 / 图标（2026-12-24，1.4.56）

- 包名：`app/build.gradle.kts` 默认 `applicationId` 改为 `com.Terry.aritxonly.teak.sona`（`namespace` 维持 `com.aritxonly.bdfun` 以保留全部源码包与类名；`-Ppkg=` 覆盖能力保留）；移除 debug 的 `applicationIdSuffix=".debug"`，debug 构建产物包名即精确的 `com.Terry.aritxonly.teak.sona`。`FileProvider` authority 继续使用 `${applicationId}.fileprovider` 自动跟随。
- 应用名：`res/values/strings.xml` 的 `app_name` 改为 `HyperSona`；同步更新引导页 Welcome/Complete 标题、`BdFunMark` 无障碍描述与音乐通知占位文案中的品牌名。
- 应用图标：以用户提供的 `渐变红粉圆角应用图标.png`（1254×1254，红粉渐变圆角方形 + 白色 S 弧形标志）为源，生成并替换：
  - `mipmap-mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi/ic_launcher.png`（48/72/96/144/192px，保留圆角透明外沿）；
  - `drawable-nodpi/ic_launcher_adaptive_foreground.png`（1080×1080，透明画布内图案居中于 72dp 安全区，四周约 16.7% 透明留白）与 `ic_launcher_adaptive_background.png`（1080×1080，按原图四角取色生成的全铺红粉渐变，防止圆形/超椭圆蒙版露底）；沿用现有 `mipmap-anydpi-v26/ic_launcher.xml` 引用；
  - `drawable-nodpi/ic_launcher_foreground.png`（432×432，供引导页/开屏图形复用，同样保留 16.7% 留白）。
- 验证：
  - `aapt2 dump badging`：`package: name='com.Terry.aritxonly.teak.sona'`、`application-label:'HyperSona'`、`application-icon-*` 指向 `mipmap-anydpi-v26/ic_launcher.xml`；`versionName='1.4.56-debug'`。
  - 模拟器覆盖安装后 `pm list packages` 中出现 `com.Terry.aritxonly.teak.sona`（仅一个 `TermsActivity` LAUNCHER 入口）；首次启动引导页显示新圆角图标与 `HyperSona` 标题，直接启动 `MainActivity` 首页正常、无崩溃；桌面应用列表显示 `HyperSona` 新图标（红粉渐变 + 白色 S，圆形蒙版下边缘干净）。
  - `:app:assembleDebug` 通过。
- 产物：`build\versions\bdFun-1.4.56-debug-A17E834E.apk`（仅 versions），SHA-256 `A17E834EFA7114ABF6909D651F48E30FEF4706287136A5BA3E38CBE313C6342F`。

## “我的”页人员重排 / 引用扩充 / 用户须知（2026-12-24，1.4.57）

- “我的”页（`ui/HyperSonaAboutPage.kt`）：
  - 「开发者」分组只保留 `TerryMifan`，头像来自用户提供的图片（居中裁切头肩区域生成 `res/drawable-nodpi/dev_terrymifan.jpg`，512×512 JPEG），沿用原版 bdFun `DeveloperRow` 的 42dp 圆形头像 + 名字排版；未提供公开主页链接，因此该行不显示跳转箭头、不响应点击。
  - 「贡献者」分组按原顺序收入 `AritxOnly`、`Teak`、`xu-bu`、`maochenyu-me`，头像与 GitHub 链接保持原值。
  - 「关于」分组新增「用户须知」入口，打开 `UserNoticeActivity`；保留「引用」「项目地址」。
  - `DeveloperRow`（`SettingsVisualRows.kt`）对空 URL 增加无链接适配（不可点击且不显示右箭头），其余有 URL 的行保持原行为。
- 设置索引同步（`app/src/main/assets/settings-index.json`、`docs/settings-organizer/catalog.js`）：`settings/about` 的开发者/贡献者分组改为 `developer_terrymifan`、`contributor_aritx`、`contributor_teak`、`contributor_xubu`、`contributor_maochenyu`，并在「关于」分组加入 `user_notice`；索引项总数 87 → 89，同步更新 `JsonSettingsIndexCodecTest` 断言。`IndexedSettingsActions.kt` 增加新键到 `DeveloperRow`/`SettingsDestination.UserNotice` 的映射；`SettingsDestination`、`SettingsDetailContent`、`SettingsScreenRoute` 接入内嵌用户须知页与独立 Activity 导航；`SettingsBrowser` 旋转恢复白名单加入 `UserNotice`。
- “引用”页（`ui/CreditsScreen.kt`）：
  - 开头说明改为“HyperSona 基于 bdFun 开发，并参考、使用了以下开源项目与公开资料”。
  - 首屏依次加入 `bdFun`（`https://github.com/QxTeak/bdFun`）、`CoverFlow（ComposeCarouselSlider）`（`https://github.com/Ali0092/ComposeCarouselSlider`）、`Apple Music 风格歌词`（`https://github.com/HuangRunHua/Apple-Music-Lyric-Animation`）。
  - 补充 LyricKt（`tcrrry/Tcrrry-Lyrics-Plugin`）、AM++（`Zennmn/AM-plus-plus`）、md3Music、AliveSmusic、AuraPlayer、Kanade、AdaptiveTeakUI、COUI、Deadliner、bilibili-dafeiyu-blocker、Telegram Android、JNA 等实际依赖或参考项目；原 Hyper-PiliPlus、PiliPlus、BiliPai、Miuix 等条目保留。
- 用户须知：
  - 软件内新增 `ui/UserNoticeContent.kt`（七节：非官方说明、数据来源与版权、使用规范与账号安全、隐私与权限、开源许可与致谢、风险提示与免责声明、反馈与更新）与 `ui/UserNoticeScreen.kt`（`TeakSettingsPage` + `TeakSettingsCard` 原生分节卡片）、`UserNoticeActivity.kt` 及 Manifest 注册；`HyperSonaAboutPage` 可进入，设置索引也可打开。
  - 开始页（`NoticePage.kt` / `TermsSheet.kt` / `TermsScreen.kt`）改为 HyperSona 音乐客户端文案，弹层直接渲染同一份分节文本，标题改为「用户须知」。
  - 仓库根目录新增独立 Markdown `USER_NOTICE.md`（面向 GitHub，含完整隐私、权限、开源许可、致谢项目链接、免责声明与反馈方式），不放入 APK；`README.md` 免责声明补上指向该文档与 `THIRD_PARTY_NOTICES.md` 的链接。
- 验证：
  - `:app:assembleDebug -PreleaseVersion=1.4.57` 通过；`aapt2 dump badging` 确认包名 `com.Terry.aritxonly.teak.sona`、应用名 `HyperSona`、版本 `1.4.57-debug`。
  - 模拟器 `emulator-5554`（1080×2400 / 420dpi）首次启动走完引导页，确认新版「重要提醒」与「用户须知」弹层七节内容显示正常；进入「我的」页确认开发者仅 `TerryMifan`（新头像显示正常、无箭头）、贡献者依次显示 `AritxOnly`/`Teak`/`xu-bu`/`maochenyu-me`；滚动到底部点击「用户须知」打开独立页（七节卡片正常），返回后点击「引用」确认首屏为 bdFun、CoverFlow、Apple Music 风格歌词、LyricKt、AM++、md3Music、AliveSmusic 等，长 URL 省略显示且整行可点击；覆盖安装后再次进入「我的」页确认状态保持。
  - 索引 JSON 解析校验共 98 项（含 `settings/about` 15 项与 `root_footer` 2 项）；`settings/about` 删除 2 个旧开发者键，新增 1 个开发者 + 2 个贡献者 + 1 个用户须知动作（该页 13 → 15 项，整份索引 96 → 98 项）；尝试运行 `:infra:storage:testDebugUnitTest` 时 Windows Gradle Test Executor 启动阶段报 `ClassNotFoundException`/管道关闭（既有测试环境问题），未获得该单测结果。
- 产物：`build\versions\bdFun-1.4.57-debug-7BF9E081.apk`（仅 versions），SHA-256 `7BF9E081E4AD29A8EF30336CCEFC8986FCB81D54DF70612D8D63D95325773176`。

## “我的”页 HyperSona 标题 / 首版版本号 / 开发者头像 / 开屏（2026-12-24，1.0 beta 1）

- 版本命名：按用户要求 HyperSona 第一个版本定为 `1.0 beta 1`。`app/build.gradle.kts` 的 `releaseVersion` 默认值改为 `"1.0 beta 1"`，版本解析新增 `x.y beta z` 格式（`versionCode = 1_000_000 + x*10_000 + y*100 + z`，`1.0 beta 1` = `1010001`，高于旧 1.4.x 的 `10457`，可直接覆盖安装；仍兼容原 `preview-y.z` / `x.y.z` 格式）。
- “我的”页顶部（`ui/HyperSonaAboutPage.kt`）：把原来的 276dp 留白占位替换为 `HyperSonaAboutHero`，居中显示大号 `HyperSona` 渐变字样（`BasicText` + `Brush.horizontalGradient`，浅色蓝→紫→粉、深色亮蓝紫→浅粉自适应），下方居中显示去除 `-debug` 后缀的版本号 `1.0 beta 1`；字号 50sp / 版本 16sp，顶部留白高度保持不变，原有“账号”卡片位置不变。
- 开发者头像：重新从用户原图（512×704）生成 `res/drawable-nodpi/dev_terrymifan.jpg`（512×512）。底部用原图地面做轻微延展后，以人物全身为中心裁切（裁切框 460×460：x=24、y=262），人物头顶至鞋底完整居中显示，不再只露出上半身；42dp 圆形头像内可见完整人物。
- 开屏（`ui/SplashWallpaper.kt`）：删除默认展示的 `bdfun_splash` 品牌字图，未设置自定义开屏壁纸时只显示纯色底（浅色 `#F3F3F3` / 深色黑）并按原时序淡出；保留自定义页面壁纸铺满逻辑。旧 `bdfun_splash.png` 资源暂留未引用。
- 仓库整理：`settings.gradle.kts` 与 `app/build.gradle.kts` 的 HyperSona 共享模块解析优先使用仓库内 `hypersona/`，其次 `HYPERSONA_SOURCE` 环境变量与旧的 `../../../../m1.3`；上传仓库包含 `hypersona/shared` 与 `hypersona/third_party/lyrickt`，可独立于外部 m1.3 目录构建。根目录 `README.md` 重写为 HyperSona 说明（功能、结构、构建、致谢、许可证与免责声明），保留 `USER_NOTICE.md` 并链接。
- 验证：
  - `:app:assembleDebug "-PreleaseVersion=1.0 beta 1"` 通过；`aapt2 dump badging` 显示 `versionCode='1010001'`、`versionName='1.0 beta 1-debug'`、`application-label:'HyperSona'`；覆盖安装成功（`versionCode=1010001`、`versionName=1.0 beta 1-debug`）。
  - 模拟器 1080×2400 / 420dpi 浅色与深色模式截图确认：“我的”页顶部显示蓝紫粉渐变 `HyperSona` 居中大字，下方显示 `1.0 beta 1`；开发者行 TerryMifan 头像为完整人物居中；账号/贡献者排版与原有滚动正常。
  - 重新冷启动截图确认系统启动页仅显示 HyperSona 新应用图标，进入应用后的默认开屏为纯色底，不再出现 bdFun 字样；覆盖安装后状态保持。
- 产物：`build\versions\bdFun-1.0-beta1-debug-27BF4EF2.apk`（仅 versions），SHA-256 `27BF4EF2D578BAB75E985093C0AAC81CCB8547B815FF21B9C463EDB50ADEBC92`（取代此前含 bdFun 开屏的 `556ED415` 构建）。