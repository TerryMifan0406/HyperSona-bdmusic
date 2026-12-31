# HyperSona

> 一个开源的、HyperOS 风格的聚合音乐播放器。

HyperSona 是基于 [bdFun](https://github.com/QxTeak/bdFun) 二次开发的第三方非官方开源音乐播放器，沿用其 HyperOS 4 / TeakUI 视觉与交互体系，接入酷狗音乐、网易云音乐、QQ 音乐等平台，提供歌单、播放、歌词、音质切换与平板宽屏体验。

- 当前版本：`1.1.22`
- 项目仓库：<https://github.com/TerryMifan0406/HyperSona-bdmusic>
- 下载地址：<https://github.com/TerryMifan0406/HyperSona-bdmusic/releases/tag/v1.1.22>
- 源码下载：Release 附件 `HyperSona-V1.1.22-source.zip`（或仓库 `v1.1.22` 标签）
- 用户须知：[USER_NOTICE.md](USER_NOTICE.md)
- 第三方声明：[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
- 开源许可证：[GPL-3.0](LICENSE)

> 本项目为第三方非官方客户端，与酷狗音乐、网易云音乐、QQ 音乐、哔哩哔哩等平台及其关联公司无任何隶属、授权或合作关系。项目仅用于学习、研究与技术交流，不提供、不包含、不传播任何破解内容、付费内容绕过机制或会员权益破解功能。使用前请完整阅读 [USER_NOTICE.md](USER_NOTICE.md)。

## 功能特性

- **多平台聚合**：支持酷狗音乐、网易云音乐、QQ 音乐账号接入与切换；支持网页登录、Cookie 导入、酷狗二维码登录，登录凭据通过 Android Keystore 加密保存在本机。
- **首页 CoverFlow**：每日推荐、排行榜、雷达推荐、我喜欢与红心电台以 3D CoverFlow 卡片展示；宽屏下卡片按投影宽度等距排布。
- **播放与队列**：全屏播放器、后台播放与媒体通知、播放队列、倍速与定时关闭、本地与在线歌曲统一播放。
- **Apple Music 风格歌词**：逐字渐变扫光、当前行聚焦放大、非当前行柔和模糊、点击歌词跳转，以及基于阻尼弹簧的逐行滚动动画。
- **音质切换**：按平台读取实际可用档位，使用原生胶囊按钮与形变菜单切换并记住默认音质。
- **宽屏与平板**：播放页在平板横屏下采用左 1/3 播放控制 + 右 2/3 歌词的分栏布局；设置、收藏与列表页面支持宽屏双栏与居中限宽。
- **外观**：HyperOS 4 / 经典 / 官方风格与玻璃材质；「我的」页带 HyperSona 渐变字标与版本信息。
- **自定义音源**：支持导入和管理落雪 LX 音源脚本，自动跨平台换源与歌词回退；自定义音源开关首次安装默认关闭。
- **播放体验**：无 VIP 权限账号可开启「VIP 歌曲试听 5 秒后自动跳过」（每首 VIP 试听 5 秒后自动跳转，关闭后按官方默认 30 秒试听，有 VIP 权限不受影响，并与 VIP 过滤开关互斥）；修复 QQ 音乐官方线路 VIP 歌曲试听流（RS02）与 vkey 解析被直接跳过的问题；酷狗「我喜欢」收藏与跨平台搜索/回退修复。
- **歌单管理**：在线/本地/聚合歌单支持首字母、添加时间正倒序与自定义排序；支持分段管理、批次单独命名与排序、分割线长按拖动整批及自动滚动、右侧杠快速跳转与左滑选中拖动插入；支持分段全选。本地融合歌单可在设置中开启按歌名艺人自动去重，并调整酷狗/网易云/QQ 的去重保留平台优先级。
- **蓝牙断开暂停**：新增「蓝牙设备断开自动暂停」功能（默认开启），蓝牙耳机或音箱断开连接时自动暂停音乐播放，可在设置 → 音乐与歌词 → 播放与过滤中关闭。

## 项目结构

```text
app/                 主应用（包名 com.Terry.aritxonly.teak.sona）
core/                纯 Kotlin 模型、领域规则与跨屏状态
feature/             按业务拆分的功能状态与界面
infra/               网络、存储与播放基础设施
TeakUI/              bdFun 专用设计适配
danmaku-engine/      弹幕解析与渲染引擎（Apache-2.0）
hypersona/           HyperSona 共享模块源码（shared 与 third_party/lyrickt）
docs/                设计、修复与来源说明
tools/               构建准备、架构检查与工具脚本
```

## 构建

环境要求：

- JDK 21
- Android SDK Platform 37.2 / Build Tools 37.0.0
- Gradle Wrapper（仓库自带）
- Python 3（仅首次准备本地依赖快照时需要）

首次构建先准备固定版本的 UI 源码快照：

```bash
python3 tools/setup-adaptive-teakui.py
python3 tools/setup-miuix.py
```

构建 Debug APK（版本号 `1.1.22`）：

```bash
# Linux / macOS
./gradlew :app:assembleDebug "-PreleaseVersion=1.1.22"

# Windows
gradlew.bat :app:assembleDebug "-PreleaseVersion=1.1.22"
```

构建 Release APK：

```bash
./gradlew :app:assembleRelease "-PreleaseVersion=1.1.22"
```

说明：

- AdaptiveTeakUI 与 Miuix 固定快照由脚本准备到 `.local/`，不纳入仓库；如已在本机准备，可用 `ADAPTIVE_TEAKUI_SOURCE` / `MIUIX_SOURCE` 指定路径。
- `hypersona/` 已包含 HyperSona 的 `shared` 模块与 `third_party/lyrickt` 源码，构建默认从仓库内解析，无需额外克隆；如需改用外部 HyperSona 源码树，可设置 `HYPERSONA_SOURCE`。
- `app/src/main/jniLibs/` 已包含酷狗 MD3Music Rust 本地服务（`libkugou_server.so`）的预编译库。
- `app/build.gradle.kts` 默认版本为 `1.1.22`，同时兼容 `x.y.z` 与 `preview-y.z` 格式。
- 如本机未配置 Android SDK，请在项目根目录创建 `local.properties`：

```properties
sdk.dir=/path/to/Android/Sdk
```

## 致谢

HyperSona 基于 bdFun 开发，并参考、使用了以下开源项目与公开资料。感谢项目作者为开源社区所做的贡献：

- [bdFun](https://github.com/QxTeak/bdFun)：HyperSona 的基础项目
- [ComposeCarouselSlider](https://github.com/Ali0092/ComposeCarouselSlider)（Apache-2.0）：CoverFlow 卡片变换
- [Apple-Music-Lyric-Animation](https://github.com/HuangRunHua/Apple-Music-Lyric-Animation)：Apple Music 风格歌词与播放页视觉
- [Tcrrry-Lyrics-Plugin](https://github.com/tcrrry/Tcrrry-Lyrics-Plugin) / [AM++](https://github.com/Zennmn/AM-plus-plus)（Apache-2.0）：LyricKt 歌词渲染
- [md3Music](https://github.com/zzyoxml/md3Music)：酷狗协议与功能参考
- [AliveSmusic](https://github.com/1989930042-pixel/AliveSmusic) / [AuraPlayer](https://github.com/ColdP/AuraPlayer)：音质与 QQ 音乐模式参考
- [Kanade](https://github.com/rcmiku/Kanade)：网易云音乐交互参考
- [Hyper-PiliPlus](https://github.com/AritxOnly/Hyper-PiliPlus)（fork [@Mutx163](https://github.com/Mutx163)）与 [PiliPlus](https://github.com/bggRGjQaUbCoE/PiliPlus)：玻璃材质、功能与交互参考
- [HyperIsland](https://github.com/1812z/HyperIsland)：关于页动态背景与渐进模糊参考
- [Miuix](https://github.com/compose-miuix-ui/miuix)、[AdaptiveTeakUI](https://github.com/AritxOnly/AdaptiveTeakUI)、[COUI](https://github.com/suqi8/coui)、[Deadliner](https://github.com/AritxOnly/Deadliner)
- [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)、[Shapes](https://github.com/Kyant0/Shapes)：柔光玻璃与胶囊形状
- [BiliPai](https://github.com/jay3-yy/BiliPai)、[Guiyuan](https://github.com/CHS-Haple/Guiyuan)、[bilibili-API-collect](https://github.com/SocialSisterYi/bilibili-API-collect)、[BilibiliSponsorBlock](https://github.com/BilibiliSponsorBlock/plugin)、[bilibili-dafeiyu-blocker](https://github.com/ybyz2/bilibili-dafeiyu-blocker)
- [Telegram Android](https://github.com/TelegramMessenger/Telegram-Android)：图片查看器交互参考
- AndroidX / Jetpack Compose、Media3 / ExoPlayer、OkHttp、Coil、Kotlin / kotlinx.coroutines、ZXing、JNA

应用内「我的 → 关于 → 引用」展示了同一份致谢清单。

## 许可证

本项目基于 bdFun 并以 **GNU General Public License v3.0（GPL-3.0）** 分发，完整文本见 [LICENSE](LICENSE)。

你可以自由使用、修改、再分发，但需要：

1. 保留 `LICENSE`、`THIRD_PARTY_NOTICES.md` 以及上游来源与许可证声明；
2. 对外分发修改版时，按 GPL-3.0 提供对应完整源码；
3. 不额外添加与 GPL-3.0 冲突的限制。

第三方组件与参考项目的许可说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 免责声明

- 本项目按“现状”提供，不对稳定性、可用性、安全性作任何保证。
- 歌曲信息、播放地址、歌词、封面、评论等内容均来自对应平台公开或官方接口，版权归原平台及权利人所有，本项目不主张任何内容权利。
- 因平台接口调整、策略变化、服务中断或不可抗力导致的功能失效或损失，开发者不承担责任。
- 使用本项目即表示你已阅读并同意完整的使用须知；如不同意，请停止使用并删除本项目。完整独立文档见 [USER_NOTICE.md](USER_NOTICE.md)。
