# bdFun 的 AdaptiveTeakUI 接入约定

bdFun 通过 Gradle composite build 接入 AdaptiveTeakUI。固定版本由 `gradle/adaptive-teakui/revision` 管理。公共组件用法见 [AdaptiveTeakUI API 参考](https://github.com/AritxOnly/AdaptiveTeakUI/tree/main/apiref)。

## 播放器图标

[PlayerGlyphs.kt](../TeakUI/src/main/kotlin/com/aritxonly/bdfun/design/PlayerGlyphs.kt) 为 bdFun 的视频与直播共用播放图标提供绘制。调用方从 `com.aritxonly.bdfun.design` 导入：

| API | bdFun 用途 |
| --- | --- |
| `PlayGlyph(res, tint, size)` | 由调用方传入 `TeakIcon.PlayerPlay`；默认 24dp，内容描述为「播放」。 |
| `PauseGlyph(tint)` | 保留播放器的两条 6 × 22dp 胶囊与 5dp 间距。 |
| `PixelIcon(res, modifier, tint, contentDescription)` | 绘制调用方传入的播放器资源，复用 AdaptiveTeakUI 的抗锯齿 Painter。 |

视频和直播都依赖 bdFun 的 `:TeakUI`。业务图标资源和播放动作由调用方提供。三个绘制入口最初由 bdFun 播放器整理到 AdaptiveTeakUI，现归回 bdFun 的展示层。

## 界面预设

bdFun 将主题厂商模式和界面预设分别保存。厂商模式使用 AdaptiveTeakUI 的 `ThemeMode`；下表是 bdFun 的 `interface_style` 存储约定：

| 存储值 | 预设 | bdFun 布局 |
| --- | --- | --- |
| `0` | 官方 `Official` | 悬浮导航、圆角内容卡片。 |
| `1` | 经典 `Classic` | 贴边导航、分隔线与下划线分段；列表与评论区按对应场景采用平面布局。 |
| `2` | `HyperOS 4`（`HyperOs4`） | 保留现代卡片几何，启用底部搜索栏及其转场。 |

[主壳](../app/src/main/kotlin/com/aritxonly/bdfun/App.kt) 将保存值同步给 `TeakUiStyle.style`；`TeakStyle.fromStoredValue` 将未知值回退为 `Official`。`TeakDesign` 决定卡片形状、分组标题留白、列表间距，`TeakLayout` 决定贴边布局与底部搜索。主导航的应用级组合见 [MainBottomNavigation.kt](../app/src/main/kotlin/com/aritxonly/bdfun/presentation/shell/MainBottomNavigation.kt)。

现有库版本保留这组兼容入口。经典分组用 `teakSectionSurface` 绘制不裁切子内容的表面，`teakClassicBarGlass` 为经典顶栏和底栏绘制等强度模糊；关闭高级材质时回退为平面底色。公共组件的主题接入仍使用 `TeakUITheme`。[v0.1.0 样式声明](https://github.com/AritxOnly/AdaptiveTeakUI/blob/v0.1.0/components/src/main/kotlin/com/aritxonly/teakui/theme/TeakStyle.kt)

## 首页与视频页材质

- 首页频道使用共享分段组件处理拖动及分页位置。bdFun 的双行首页顶栏由 [MainHomeChrome.kt](../app/src/main/kotlin/com/aritxonly/bdfun/presentation/shell/MainHomeChrome.kt) 按主工具行设置 `materialContentHeightLimit`，分段行继续正常测量。
- 弹幕设置、倍速等播放器控件若绘制在正文的材质录制层内，使用非采样表面。调用 `TeakGlassPanel` 时可传入 `solid = true`，避免读回同一个 backdrop。播放器下方的独立渐进材质已由外层处理状态栏时，可用 `includeStatusBar = false`。
- 白色直播控件的深色遮罩由 bdFun 提供。顶栏、详情和普通玻璃控件的阴影由主题适配器选取，对话框和底部面板分别从应用提供的材质调节参数读取样式。
