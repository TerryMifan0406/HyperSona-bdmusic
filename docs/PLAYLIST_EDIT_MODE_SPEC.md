# HyperSona 歌单详情编辑态与左滑删除 UI 开发规格（v1.0）

> 对应版本：`1.0 beta 3`
> 涉及页面：`MusicPlaylistActivity`（歌单详情页，覆盖平台歌单快捷入口 / 平台全部歌单 / 本地自建歌单）
> 关联修复：歌单详情「播放全部 / 单曲」打开播放页显示“还没有播放中的歌曲”的播放队列缺陷
>
> 本文从 UI 开发者视角把需求拆成：范围、页面结构、状态机、交互手势、动效、原生组件约束、边界与验收标准，作为实现与回归的统一依据。

---

## 1. 背景与目标

### 1.1 缺陷修复目标
从「歌单」TAB 打开平台歌单详情，点击「播放全部」或任意歌曲后，应像首页 CoverFlow 卡片一样立即建立播放队列并开始播放，同时打开展开态播放页时顶部应直接显示当前歌曲信息，不得出现“还没有播放中的歌曲 / 没有正在播放的歌曲”的空态。

**根因**：歌单详情播放远端曲目时，队列元素以空 URL 入队，由 `MusicPlayback.playIndex` 按需解析；但 `MusicPlayback.playQueue` 仍用 `it.url.isNotBlank()` 过滤队列，导致远端曲目被全部过滤，队列为空却没有建立 `current`，随后打开的 `MusicPlayerActivity` 只能渲染空态文案。

**修复**：
- `MusicPlayback.playQueue` 的入队过滤改为 `it.isLocal || it.url.isNotBlank() || it.track.id.isNotBlank()`，允许携带曲目 ID 的远端项以元数据形式入队；
- `playQueue` 同步写入 `queue/index` 后再打开 `MusicPlayerActivity`，保证展开态首帧即可读到 `current`；
- 远端播放地址仍由 `playIndex` 按需解析；解析失败时保留当前歌曲展示但不再用空 URL 强行起播。

### 1.2 新增交互目标
本地自建歌单详情页增加歌曲管理能力：
1. **长按歌曲进入编辑状态**：进入编辑态并默认选中被长按的歌曲，同时触发系统长按触感反馈；
2. **编辑态多选删除**：点击歌曲切换勾选，底部编辑栏支持全选/取消全选与删除所选；
3. **左滑删除单曲**：任意歌曲行向左跟手拖动可露出红色删除动作，点击后走二次确认；
4. **二次确认弹窗**：任何删除动作（单曲左滑删除、编辑态批量删除）都必须先弹出 `TeakUI AlertDialog` 原生确认弹窗，确认后才移除，取消/点空白/返回关闭弹窗不改变数据；
5. **原生组件与原生动效**：新增界面元素 100% 使用 bdFun / AdaptiveTeakUI 的原生图标组件、按钮、复选框、弹窗与 Compose 原生过渡动画，不引入第三方图标或自定义弹窗。

### 1.3 范围边界
| 页面 | 编辑态 | 左滑删除 | 删除语义 |
|---|---|---|---|
| 本地自建歌单详情（`PlaylistRequest.Local`） | 支持 | 支持 | 仅从歌单 `songIds` 移除，不删除已导入的本地文件，也不删除 MediaStore 中的设备歌曲 |
| 平台歌单详情（`PlaylistRequest.Remote` / `Shortcut`） | 只读（不支持进入编辑态/左滑） | 不支持 | 平台云端歌单的写操作（移除平台歌单曲目）不在本版本范围，避免未验证的远端写接口误改用户账号数据 |

> 播放缺陷修复对平台歌单、快捷入口歌单、本地歌单全部生效。

---

## 2. 页面信息架构

### 2.1 普通态（浏览）
```
┌──────────────────────────────────────┐
│ [‹ 返回]  歌单标题                     │  ← 顶栏（TeakTopGlassButton + TeakLargeTitle）
│           本地歌单 / 平台名称           │
├──────────────────────────────────────┤
│ ┌──────────────────────────────────┐ │
│ │ [封面 104dp]  歌单名              │ │  ← 歌单头卡（22dp 圆角，surfaceContainer）
│ │               2 首歌曲            │ │
│ │ [▶ 播放全部]   [＋ 添加歌曲]       │ │  ← 仅本地歌单有「添加歌曲」
│ └──────────────────────────────────┘ │
│ 歌曲                              2 首 │  ← 列表分组标题
│ ┌──────────────────────────────────┐ │
│ │ 01  [封面] 歌曲标题        ← 左滑  │ │  ← PlaylistTrackRow（16dp 圆角）
│ │            歌手 · 专辑      [删除] │ │     左滑露出 84dp 红色删除动作
│ └──────────────────────────────────┘ │
│ ┌──────────────────────────────────┐ │
│ │ 02  [封面] 歌曲标题               │ │
│ └──────────────────────────────────┘ │
└──────────────────────────────────────┘
```
- 点击歌曲：远端歌单立即 `MusicPlayback.playQueue` 并打开 `MusicPlayerActivity`；本地歌单解析本地路径后入队并打开播放页。
- 长按歌曲（仅本地歌单）：进入编辑态并选中该歌曲。
- 左滑歌曲（仅本地歌单）：行内容随手指左移，露出右侧删除动作区。

### 2.2 编辑态
```
┌──────────────────────────────────────┐
│ [× 退出]  歌单标题            [✓ 完成] │  ← 返回键变为退出编辑；右上「完成」按钮
│           已选 1 首                   │  ← 副标题切换为已选数量
├──────────────────────────────────────┤
│ ┌──────────────────────────────────┐ │
│ │ [封面]  歌单名  2 首歌曲          │ │
│ │      [删除图标] 点击歌曲勾选 · 左滑单曲删除 │ │  ← 头卡动作区 AnimatedContent 切换为提示
│ └──────────────────────────────────┘ │
│ 编辑歌曲                      已选 1/2 │  ← 分组标题切换
│ ┌──────────────────────────────────┐ │
│ │ [☑] [封面] 歌曲标题               │ │  ← 选中行浅主色不透明底 + 勾选态
│ └──────────────────────────────────┘ │
│ ┌──────────────────────────────────┐ │
│ │ [☐] [封面] 歌曲标题               │ │
│ └──────────────────────────────────┘ │
│                                      │
│ ┌──────────────────────────────────┐ │
│ │ [☐ 全选]   已选 1 首   [🗑 删除]  │ │  ← 底部编辑栏（TeakGlassSurface，底部滑入）
│ └──────────────────────────────────┘ │
└──────────────────────────────────────┘
```
- 编辑态点击歌曲 = 切换勾选，不播放；
- 已选数量与全选状态实时联动；列表底部内边距随编辑栏出现而增加（30dp → 112dp），避免最后一行被遮挡；
- 有行处于左滑展开态时，点击任意行先收起该行，不触发播放/勾选；
- 编辑态仍可左滑单曲删除（走相同二次确认）。

### 2.3 二次确认弹窗
使用 `com.aritxonly.teakui.modal.AlertDialog`（Miuix 原生 Dialog 动效与外观）：

- **单曲删除**（左滑触发）：
  - 标题：`删除歌曲？`
  - 正文：`将从「{歌单名}」移除「{歌曲名}」，本地文件不会被删除。`
  - 按钮：`取消`（默认次要样式） / `删除`（`destructive = true` 红色危险样式）
- **批量删除**（编辑态底部删除触发）：
  - 多选标题：`删除所选歌曲？`
  - 多选正文：`将从「{歌单名}」移除 {N} 首歌曲，本地文件不会被删除。`
  - 单选（编辑态只选一首）：与单曲删除文案一致
  - 按钮：`取消` / `删除`（危险样式）
- 弹窗显示期间点击外部/返回 = 取消，关闭展开的滑动行，不产生任何数据修改；
- 确认后弹窗按原生 Dialog 动效退出，列表条目按 `animateItem` 动效移除并更新计数。

---

## 3. 状态模型与状态迁移

```kotlin
var editing by remember(request) { mutableStateOf(false) }
var selectedSongIds by remember(request) { mutableStateOf<Set<String>>(emptySet()) }
var openSwipeTrackId by remember(request) { mutableStateOf<String?>(null) }
var pendingDelete by remember(request) { mutableStateOf<PendingTrackDelete?>(null) }

data class PendingTrackDelete(val ids: Set<String>, val label: String? = null)
```

| 当前状态 | 事件 | 结果 |
|---|---|---|
| 普通态 | 长按歌曲（本地） | `editing=true`，`selectedSongIds={该曲 id}`，`openSwipeTrackId=null`，触感反馈 `HapticFeedbackType.LongPress` |
| 普通态 | 左滑歌曲 | 行位移吸附到 `-84dp`，`openSwipeTrackId=该曲 id`（同时最多一行展开） |
| 普通态 | 点击歌曲 | 播放并打开播放页 |
| 普通态/编辑态 | 点击另一行 / 空白处 | 若有展开行：先收起该行，不执行其他动作 |
| 编辑态 | 点击歌曲 | 切换该曲在 `selectedSongIds` 中的勾选 |
| 编辑态 | 点击底部「全选/取消全选」 | 全选当前全部歌曲 / 清空选择 |
| 编辑态/普通态 | 点击左滑删除动作 | `pendingDelete={该曲 id, title}`；收起滑动行；弹窗 |
| 编辑态 | 点击底部「删除」且已选>0 | `pendingDelete={selectedSongIds, label}`；弹窗 |
| 弹窗显示 | 取消/返回/点外 | `pendingDelete=null`，数据不变 |
| 弹窗显示 | 确认删除 | IO 线程写入 `LocalMusicStore.removeSongsFromPlaylist`，刷新 `localPlaylist/localSongs/result`，`selectedSongIds -= ids`，toast `已从歌单移除 N 首歌曲`；若歌单已空则退出编辑态 |
| 编辑态 | 顶栏返回 / `完成` 按钮 / 系统返回键 | `exitEdit()`：清空 `editing`、`selectedSongIds`、`pendingDelete`、`openSwipeTrackId` |
| 编辑态 | 下拉刷新 / ON_RESUME 重新加载 | 将 `selectedSongIds` 与当前有效歌曲 id 取交集；歌单为空时自动退出编辑态 |
| 删除后歌单为空 | 确认删除完成 | 自动退出编辑态，显示「歌单暂无歌曲」 |

说明：
- 编辑态和勾选是页面会话状态；不写入本地持久化存储；
- 删除只移除歌单 `songIds`，不删除 `filesDir/local_music/imported` 中的音频文件，不删除系统 MediaStore 音频；正在播放的队列不因移除歌单条目而中断或变更。

---

## 4. 手势与动效规格

### 4.1 左滑露出删除动作
| 项 | 规格 |
|---|---|
| 触发方向 | 仅水平向左；向右拖回 0 位置关闭 |
| 跟手方式 | `Modifier.draggable(orientation = Horizontal)`，位移通过 `Animatable` 实时 `snapTo` |
| 最大露出宽度 | `84.dp`（删除动作区，红色 `colorScheme.error` 底，`AppGlyph(teakIcons.Delete)` + “删除” 12sp `colorScheme.onError`） |
| 吸附阈值 | 松手时位移超过 `42%` 动作宽度，或左滑速度 `< -1400 px/s` → 展开；否则回弹关闭 |
| 吸附动画 | `spring<Float>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)` |
| 互斥 | 列表级 `openSwipeTrackId` 保证同时只展开一行；打开新行时旧行通过 `LaunchedEffect(open)` 自动回弹关闭 |
| 垂直滚动冲突 | 使用 `draggable` 的方向锁定参与系统手势判定，不影响 `LazyColumn` 纵向滚动 |
| 删除动作点击 | 仅在行已展开（`open == true`）时可点击；点击后弹出二次确认弹窗 |

### 4.2 编辑态进出动效
| 动画对象 | 实现 | 参数 |
|---|---|---|
| 底部编辑栏 | `AnimatedVisibility` + `slideInVertically` + `fadeIn` / `slideOutVertically` + `fadeOut` | 进入 220ms 下滑入 + 180ms 淡入；退出 180ms + 120ms |
| 头卡动作区 | `AnimatedContent(targetState = editing)` | `fadeIn(180ms)+slideInHorizontally(width/6)` 与 `fadeOut(120ms)+slideOutHorizontally(-width/6)` 组合 |
| 行首序号 ↔ 复选框 | `AnimatedContent(targetState = editing && editable)` | `fadeIn(160ms) togetherWith fadeOut(120ms)` |
| 行选中背景 | `animateColorAsState` | 180ms `tween`；选中色 = `lerp(surfaceContainer, primary, 0.12f)`（**必须是不透明混合色**，不能直接用半透明 `primary.copy(alpha=…)`，否则会透出滑动层红色底与删除图标） |
| 列表底部留白 | `animateDpAsState` | 30dp ↔ 112dp，220ms `tween` |
| 条目移除/重排 | `Modifier.animateItem` | fadeIn 200ms，placement `spring(StiffnessMediumLow)`，fadeOut 160ms |
| 确认弹窗 | `TeakUI AlertDialog`（Miuix 原生 Dialog） | 使用组件自带转场，不自定义弹窗动画 |
| 原生图标 | `AppGlyph` + `AdaptiveTeakUIIcons.current`（`teakIcons`） | 不使用 Material3 `Icon` 作为新界面图标 |

### 4.3 原生视觉 Token
| 元素 | 规格 |
|---|---|
| 页面顶部 | `statusBarsPadding` + 顶栏行（返回键 8dp 顶底边距） |
| 头卡 | 22dp 圆角，`surfaceContainer`，内边距 14dp，封面 104dp / 18dp 圆角 |
| 歌曲行 | 16dp 圆角，`surfaceContainer` 底，水平 10dp / 垂直 9dp 内边距，封面 48dp / 12dp 圆角，行间距 8dp |
| 行首列 | 宽 34dp；普通态显示两位序号 12sp `onBackgroundVariant`；编辑态显示 `TeakCheckbox` |
| 底部编辑栏 | `TeakGlassSurface`，26dp 圆角，内边距 10dp；`TeakCheckbox` + “全选” 13sp；“已选 N 首” 13sp；删除按钮 40dp 高、`ButtonDefaults.buttonColors(error/onError)`；`navigationBarsPadding` + 14dp 底部外边距 |
| 顶栏按钮 | 返回/退出编辑 `TeakTopGlassButton`（`ChevronBackward` / `Close`），「完成」`TeakSlotButton`（`Ok` 图标 + 文字） |
| 危险色 | 删除按钮/左滑动作统一 `MiuixTheme.colorScheme.error` + `onError`；确认弹窗 `TextButton(destructive = true)` |

---

## 5. 组件与文件落点

| 文件 | 职责 |
|---|---|
| `app/.../bdfun/MusicPlaylistActivity.kt` | 歌单详情页：播放全部/单曲、编辑态状态机、长按进入编辑、多选、左滑露出删除、二次确认弹窗、底部编辑栏、头卡/行 UI |
| `app/.../bdfun/account/MusicPlayback.kt` | `playQueue` 允许远端空 URL 的元数据入队；播放时 `playIndex` 按需解析 |
| `app/.../bdfun/account/LocalMusicStore.kt` | 新增 `removeSongsFromPlaylist(playlistId, songIds)` 批量移除歌单歌曲 ID（保留本地文件） |
| `app/.../bdfun/presentation/home/MusicPlaylistTab.kt` | 平台歌单 TAB 入口（不改交互） |
| `app/.../bdfun/presentation/home/LocalMusicTab.kt` | 本地 TAB 中自建歌单卡片通过 `localIntent` 进入详情页 |

---

## 6. 边界与异常处理

1. **平台歌单只读**：长按/左滑不改变平台歌单；远端详情页不显示编辑入口。
2. **歌单为空**：显示空态文案；「播放全部」禁用；不会进入编辑态。
3. **左滑多行**：同一时间仅一行展开；点击其他行先关闭当前行，不触发播放/勾选。
4. **勾选后刷新**：刷新/返回页面重新读取数据时，勾选集合与有效歌曲集合求交集；歌单被删或为空时自动退出编辑态。
5. **弹窗与列表状态**：打开弹窗时收起左滑行；取消/点外关闭后不保留展开行。
6. **删除失败/已不存在**：若目标歌曲已不在歌单，`removedCount=0`，toast `歌曲已不在歌单中`，仍刷新列表状态。
7. **删除与播放互不影响**：从歌单移除歌曲不会删除导入文件/设备文件，也不会停止当前播放；已播放队列保持原样。
8. **长标题/长歌单名**：文本单行/双行 `TextOverflow.Ellipsis`，弹窗文案自动换行。
9. **动效开关**：接入系统/项目动画开关时，弹窗与滑动吸附遵循 Compose 动画框架；页面编辑态瞬态无网络请求。

---

## 7. 验收标准（QA Checklist）

- [ ] 未登录平台账号：平台歌单 TAB 仍显示登录提示；歌单详情快捷入口显示登录提示，不崩溃。
- [ ] 已登录平台账号：歌单 TAB 获取并显示歌单；进入歌单详情点击「播放全部」→ 立即打开 `MusicPlayerActivity`，顶部显示第一首歌曲标题/歌手并开始播放，不再出现“还没有播放中的歌曲”。
- [ ] 已登录平台账号：歌单详情点击任意歌曲 → 打开播放页显示该歌曲并播放；队列页可看到整张歌单曲目，下一首按需解析成功。
- [ ] 本地歌单详情长按歌曲 → 进入编辑态并自动勾选该曲，顶栏显示「完成」/「×」，副标题显示“已选 N 首”，头卡动作区变为提示文案，底部滑入编辑栏。
- [ ] 编辑态点击歌曲可多选/取消；全选/取消全选生效；「已选 N 首」与分组标题“已选 N/M”同步更新。
- [ ] 编辑态点击底部「删除」→ 弹出原生 `AlertDialog`（标题/正文/取消/红色删除按钮），取消不删，确认后移除且列表平滑更新。
- [ ] 普通态/编辑态左滑歌曲 → 跟手露出红色删除动作；松手按阈值吸附；点击动作弹单曲删除确认框；确认后仅移除该歌单条目，本地文件仍在。
- [ ] 同时只展开一行；点击其他行先收起展开行；垂直滚动不受影响。
- [ ] 删除到歌单为空 → 自动退出编辑态并显示空态；头卡歌曲数、列表分组计数同步为 0。
- [ ] 编辑态点「完成」/顶栏 ×/系统返回键 → 退出编辑态且不删除任何歌曲。
- [ ] 全页面图标均来自 bdFun 原生图标库（`AppGlyph` + `teakIcons`）；弹窗、按钮、复选框、玻璃底栏均为 TeakUI/Miuix 组件；无 Material3 图标/第三方弹窗。
- [ ] 构建 `:app:assembleDebug` 通过，`1.0 beta 3` 装机回归无崩溃。

---

## 8. 后续可选演进（不在本版本实现）

- **平台歌单歌曲移除**：需分别接入网易云、QQ、酷狗的平台写接口并做登录态真实回归后再开放编辑态；本地先保持只读可避免误改用户云端歌单。
- **删除撤销（Undo）**：可复用 `TeakUI` 的提示/粒子组件做 Snackbar 级撤销，保留 3~5 秒临时缓存；本版本按需求采用二次确认弹窗。
- **排序/拖拽**：与左滑手势冲突，需单独的拖拽手柄与排序持久化模型，不在本期范围。
