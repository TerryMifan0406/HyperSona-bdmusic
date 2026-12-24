# “我的”页设置入口恢复计划

审计日期：2026-12-22  
状态：已按计划修复并成功构建 debug APK（1.4.16）；本文创建时未修改应用代码或构建 APK。  
目标：恢复“我的”页原生设置图标的显示及点击导航，不改变现有 UI 设计、组件、动画或设置页内容。

## 根因

底栏动态页被移除后，主底栏页索引从“首页 0、动态 1、我的 2”变为“首页 0、我的 1”。但我的页顶栏仍使用旧的页索引 `2`：

- `MainDestinations.kt` 当前只注册“首页”和“我的”两个底栏目的地，因此“我的”页实际索引为 `1`。
- `MainMineChrome.kt` 仍以 `pageFloat() > 1.01f` 判断顶栏是否可见；稳定停留在“我的”页时 `pageFloat()` 为 `1f`，条件不成立。
- 同文件的 `translationX = (2f - page) * size.width` 和 `alpha = (page - 1f).coerceIn(0f, 1f)` 也残留旧索引。即使只调整显隐条件，顶栏仍可能处于错误位置或透明状态。
- `MainScaffold.kt` 仍无条件绘制 `MainFeedChrome`，而动态顶栏仍使用页索引 `1`。动态页移除后，这条顶栏与“我的”页重叠；存在 B 站会话时它还可能后绘制并盖住设置入口。
- `MineTopAppBar(showSettings = true)` 已启用按钮，Teak 原生设置图标、点击回调和 `navigateToSettings()` 导航均仍存在。问题发生在图标所在的整条顶栏外层。

因此，先前只把 `showSettings` 改为 `true` 没有触及真正的阻断条件，入口自然没有恢复。

## 修复范围

### P0：将我的页顶栏绑定到实际目的地索引

1. 在 `MainMineChrome` 中从主导航目的地列表取得“我的”页索引，或通过明确的目的地索引参数传入；不要继续在顶栏逻辑中写死旧页码 `2`。
2. 让顶栏可见条件、横向位移和透明度统一基于同一个 `minePageIndex`：
   - 稳定停在“我的”页时顶栏已放置、位移为零、透明度为 1。
   - 从其他页切入或离开时，继续沿用现有连续页进度和原有过渡曲线。
3. 保持 `MineTopAppBar`、Teak 设置图标、玻璃材质、尺寸、点击反馈及 `navigateToSettings(context)` 不变。
4. 不改 `SettingsActivity`、设置页内容、顶栏排版、主题材质或其他页面 UI。
5. 仅在主导航目的地仍包含 `dynamics` 时绘制 `MainFeedChrome`，避免已移除的动态顶栏占用“我的”页位置。

### P1：清理本次页索引变更留下的旧引用

1. 搜索所有仍以 `2` 表示“我的”页的主底栏引用，包括 `MainHomeBarContent.kt` 的账户/个人入口回调。
2. 依据当前目的地 key（例如 `mine`）取得索引，或更新为当前实际索引 `1`，避免跳到不存在的第 2 页。
3. 检查已移除的动态顶栏调用是否仍无条件存在，避免两个 chrome 占用同一页码。
4. 仅处理主底栏目的地索引；首页内部的分段 pager、歌单 Cover Flow 等独立 pager 索引不纳入替换。

### P2：防止后续再次错位

1. 优先以目的地 key 查询“我的”页索引，不在多个文件重复维护数字常量。
2. 若项目已有导航索引辅助方法，复用该方法；否则新增范围最小的内部索引查询，不引入新 UI 或导航框架。
3. 在代码注释中说明顶栏的页码来自主底栏目的地顺序，避免删改底栏后只更新页面内容、不更新 chrome。

## 预计涉及文件

- `app/src/main/kotlin/com/aritxonly/bdfun/presentation/shell/MainMineChrome.kt`：顶栏显隐、位移和透明度的索引依据。
- `app/src/main/kotlin/com/aritxonly/bdfun/presentation/shell/MainHomeBarContent.kt`：核查并修正残留的“我的”页硬编码跳转索引。
- `app/src/main/kotlin/com/aritxonly/bdfun/presentation/shell/MainDestinations.kt`：作为实际目的地顺序的来源，只读或仅在必要时为索引查询提供依据。
- `app/src/main/kotlin/com/aritxonly/bdfun/presentation/mine/MineTopAppBar.kt`、`TeakNavigator.kt`：预期保持不变；修复后确认原生设置图标和设置导航仍接通。

## 验收标准

1. 打开应用并进入“我的”页，顶部原生设置图标稳定可见。
2. 点击图标可进入原有 `SettingsActivity`；系统返回后回到“我的”页。
3. 从首页进入“我的”以及从“我的”返回首页时，现有顶栏显隐、位置和透明度过渡正常。
4. 其他主题模式及宽屏/折叠屏下仍使用原有 Teak 图标和材质组件，按钮没有被父级布局隐藏或裁剪。
5. 主底栏中进入“我的”的其他入口指向有效目的地，不再使用已不存在的索引 `2`。
6. 首页、播放器、歌单页、底栏外观、设置页内容及既有动画没有无关变化。

## 实施后验证

- 静态检查主底栏目的地数量、顺序，以及所有指向“我的”页的索引引用。
- 按项目现有构建流程编译 debug APK；不新增测试套件，除非实现过程中发现已有测试机制适合覆盖该索引映射。
- 在真机或现有模拟器上完成以上入口与返回验收，并记录实际安装 APK 的版本号，避免用旧包判断修复结果。

## 历史追溯边界

当前工作树差异显示，移除动态页的改动与顶栏旧索引并存；本地 Git 历史只有一个 grafted 提交，无法可靠确定这是哪一次调试操作或具体时间引入。修复依据是现存代码关系：目的地列表已变为两项，而我的页顶栏仍按旧的第 2 页计算。

## 实施记录

- `MainMineChrome` 现使用主导航中 `mine` 目的地的实际索引统一计算显隐、位移和透明度。
- 主导航不含 `dynamics` 时不再绘制动态顶栏；首页个人入口也按 `mine` key 导航。
- `:app:assembleDebug` 成功；归档文件为 `build/versions/app-debug-1.4.16.apk`，版本名为 `1.4.16-debug`。
- 已执行 `git diff --check`，没有补丁空白错误。未进行真机安装验收。
