# Hyper-PiliPlus 动态流对齐

参考 [AritxOnly/Hyper-PiliPlus](https://github.com/AritxOnly/Hyper-PiliPlus/tree/0d08dd25bdeaa9a55e5a0e333154b681fd8048fe)，核对日期 2026-11-11。按其服务端接口契约和动态页行为实现 Compose 版本，保留 bdFun / Deadliner 的主题、玻璃材质、刷新和自适应外壳。

## 数据与交互

- `lib/http/dynamics.dart`：分类与单 UP 统一使用 `/x/polymer/web-dynamic/v1/feed/all`。分类传 `type`，UP 传 `host_mid`，两者互斥；分页传服务端 `offset`，不再固定 `page=1`，不再用空间接口替代 UP 关注流。
- `lib/common/constants.dart`：动态 feed 的 `features` 与参考版本一致。
- `lib/pages/dynamics/controller.dart`、`lib/models/dynamics/up.dart`：首次加载/刷新请求 `/portal?up_list_more=1&web_location=333.1365`，UP 列表分页请求 `/uplist`，传 `offset/platform/web_location`。保留接口排序、更新标记和直播列表，不再从已加载动态中推断作者或按本地已读记录重排。
- `lib/models/common/dynamic/dynamics_type.dart`：全部、投稿、番剧、专栏、UP。分类/UP 分别缓存列表和游标；选择头像进入对应 UP，再点当前头像刷新，刷新作用于当前分类/UP。“我”入口使用当前账号。
- `lib/pages/dynamics/widgets/live_rcmd_panel.dart`、`lib/models/dynamics/result.dart`：渲染 `major.live_rcmd` 和 `subscription_new.live_rcmd` 的封面、标题、直播状态、分区与观看提示，保留服务端 `module_tag.text`。bdFun 尚无内置直播播放器，点击打开对应 B 站直播间链接。
- 不自行产生、替换或重排推荐内容；显示服务端在当前账号、分类和游标下返回的动态流。

## 状态与界面

- 删除本地每次截断 15 条的队列，按服务端分页展示和去重；重复/空游标终止分页，空内容页最多连续补取 5 页，仍可手动加载更多。
- 请求代次保护防止旧分类、旧 UP 或旧分页覆盖新结果；取消异常向上传递；刷新失败保留原内容，重试保留原请求类型；切账号重建动态状态。
- 动态在 736dp 起使用两列卡片，窄屏单列；横向 UP 头像列表和独立的可折叠“正在直播”区域置于内容顶部。更新提示为头像右上角圆点，名称居中，点击已读不改变行高。保留已有 Deadliner 玻璃分类栏和 APP 材质参数。
- 消息页“回复与@”使用 MIUIX `MiuixIcons.Messages`（与主页消息入口一致）；“新增粉丝”使用 `MiuixIcons.Contacts`。

## 验证

上一版使用 Android 35 模拟器补充验证了消息图标、分类切换、UP 筛选、分页和宽窄屏切换，动态数据来自临时可控 fixture，不代表真实账号个性化推荐验证。随后用户要求停止模拟器测试，后续以真机 APK 验证为主；临时 Debug 入口已移除。

本轮补充：窗口按 edge-to-edge 绘制并允许覆盖所有刘海边缘，系统导航栏不额外添加对比度底色；播放器详情背景覆盖安全区，宽屏顶栏不再把系统侧边 inset 当成整个栏的留白。消息和设置将状态栏留白放进滚动内容；空间页改用原生 LazyColumn 滚动，736dp 起左侧 300–360dp 资料列、右侧内容列，窄屏头图与内容在同一个列表内自然滚动。恢复主页头像，消息入口显示服务端未读数量，0 隐藏、超过 99 显示 99+，页面回到前台时刷新。

构建检查覆盖 Debug、Release 和 25 项回归用例（包括新增的单双列尺寸边界）；本轮实机的 OEM 窗口边缘表现交由用户验收。


## 2026-11-11 真机布局反馈

界面入口收敛为“全部 / 视频 / 番剧”；article/up 协议支持保留，UP 通过作者导航进入。
宽屏采用窄作者侧栏与 280–560dp 自适应瀑布流，窄屏采用横向作者导航与单列流。
切换布局只改变展示，复用同一动态状态、服务端顺序、分页游标和点赞状态。

## 2026-11-27 卡片菜单与举报接口

动态卡片省略号 / 长按的条目与首页视频卡片不同，但外壳、形变动画与危险色完全复用：`TeakMorphMenuHost` + 每卡一个 `TeakMorphMenuState`，长按走页面级点锚点（`TeakMorphPointAnchor`，不画图标副本），宿主挂在主壳玻璃采样树外的 `MainFeedChrome`。条目为：添加至稍后再看、复制、关闭自动播放、分享、取消关注（红）、举报（红）。「关闭自动播放」写既有 `settings.dynamicAutoPlay=false`；稍后再看、取消关注分别复用 `VideoActionsRepository.watchLater/follow`；复制优先正文、其次标题、最后网页链接；分享链接为 `https://t.bilibili.com/{id}`。

举报接口没有照 bdFun 旧代码猜：端点与字段对齐 PiliPlus 固定参考实现 `lib/http/user.dart` 的 `UserHttp.dynamicReport`（`Api.dynamicReport = /x/dynamic/feed/dynamic_report/add`），form 提交 `accused_uid`、`dynamic_id`、`reason_type`、`reason_desc`，`csrf` 放查询串。理由编号取自 `ReportOptions.dynamicReport`，落在 `core:domain/DynamicReportReason`；其中「其他」(`reason_type=0`) 必须带文字说明，本轮不提供，避免提交服务端必拒的空说明。端口在 `FeedPageRepository.reportDynamic`，实现在 `infra:bili`，UI 侧先选理由再提交，成功/失败都走页面 toast。

举报需要登录账号，真实提交结果无法用游客/离线样本代替；PR 需附手动验证：登录 → 打开某条动态的省略号/长按 → 选理由提交 → 观察服务端返回与 toast。

## 2026-11-27 UP 切页推动与头像环出屏方向

UP 之间切换用真正的 `HorizontalPager`，参数和空间页 `SpaceContentPager` 一致（`beyondViewportPageCount = 1`、`overscrollEffect = null`、默认翻页物理）：头像行固定在 pager 外（窄屏顶部、宽屏为作者侧栏），每个 UP 是 pager 的一页，页内只有动态卡片。停稳后才提交 `filterMid`；相邻页通过 `prefetchUp` 预取首屏，离开时 `seedPreview` 留下当前首屏，往回滑不白屏。不要手写拖动阻尼/两段位移或整屏快照：前者手感对不上，后者会闪帧并把 UP 栏搬走。

头像环的方向记忆修了两个根因：①锚点是 root 坐标，判断左右必须换成卡片内坐标再和覆盖层宽度比较，宽屏有作者侧栏时差一整个侧栏；②头像也会因为整张头像卡纵向滚出列表而被回收，最后一次测量是完整可见的，不能按水平位置猜左右——只认真正探出视口的那一侧，探不出时用头像行此刻的滚动方向兜底，拿不到就保持未知。

## 2026-11-28 UP 页：点 UP 头像开新页

点头像不再原地换筛选，而是整块上移开一页（`presentation/feed/FeedUpTransition.kt`）：

- 底层分类列表走 `teakSearchUnderlay`（上移 106dp / 模糊 / 淡出），UP 页整块从卡片原位升到顶栏位置，
  弹簧与搜索一镜到底同一条（`TeakSearchTransitionDefaults.spec()`）；顶栏分类分段按同一条时间线
  向内缩到 0.9 再淡出，淡透后从组合里撤掉——`graphicsLayer` 的 alpha 不影响命中测试，
  留着会把顶栏头像的点击吃掉（这是「点其他 UP 头像却跳走」的根因）。
- 退让层要画「切页前那一份列表」并停在原来的滚动位置：`filterTo` 会立刻把 `items` 换成目标 UP 的，
  直接复用会出现「卡片先消失、空白再上移」；它还必须有自己的 `LazyStaggeredGridState`，
  否则和 UP 页的常驻列表抢同一个状态。
- 窄屏顶栏＝悬浮头像行：不要圆角卡片、不排直播头像，「全部动态」退化为退出键；
  背后是这一页自己的 backdrop 采样出的渐进模糊（`teakProgressiveBarBlur(backdropOverride = ...)`），
  卡片从模糊下穿过，列表顶部留白按顶栏测量高度算。宽屏仍是作者侧栏 + pager 两栏。
- 头像环只在 UP 页参与动画：进页第一帧 `snapTo` 直接套在当前 UP 上，之后切换才播环绕；
  动态页的环固定停在「全部动态」，点 UP 不移动环。
- UP 页的卡片跟随当前分段（`feedItemsForTab`）：服务端分类与 `host_mid` 互斥，
  所以「视频 / 番剧」在客户端按附件特征筛，筛空时给提示而不是白屏。
- 退出只有三个入口：返回键、点「全部动态」、在列表顶部下拉超过 76dp（`FeedUpExitPull`，这一页不刷新）；
  退场动画期间 `interactive = false`，整页吃掉点击，pager 停稳回调也不会把刚退出的 UP 再 filterTo 回来。



## 2026-11-28 UP 页顶栏：模糊与头像名称同一拍

- 窄屏 UP 页的悬浮顶栏（头像行）不再常驻模糊：停在列表顶部时材质进度为 0（看不到模糊），一离开顶部就在固定 260ms 内补到 1（`rememberFeedUpHeaderProgress`，`FastOutSlowInEasing`），回到顶部同一条时间线反向；时长与手指速度无关。`teakProgressiveBarBlur(materialProgress = ...)` 接这个进度。
- 头像下面的名称（`AuthorAvatar` / `AllFeedAvatar` / `LiveAvatar` 那行 9.5sp 小字）拿同一个 State：`LocalFeedAvatarLabelFade` 由 UP 页顶栏提供，`feedAvatarLabelFade` 只改绘制期 alpha，**不参与布局**，所以行高、列表顶部留白、卡片位置都不变，也不会出现跳一下。名称淡出与模糊渐显因此严格同拍。
- 动态页那张头像卡片不提供该 CompositionLocal，名称照旧常显；宽屏走作者侧栏，不受影响。
