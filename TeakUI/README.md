# bdFun 设计适配层

`:TeakUI` 仅保存 bdFun 品牌色板、专用图标与视频菜单适配，公共组件由固定版本的 [AdaptiveTeakUI](https://github.com/AritxOnly/AdaptiveTeakUI) 提供。页面直接依赖 `libs.adaptive.teakui`；需要 bdFun 专用适配时再依赖 `:TeakUI`。

`BdFunPalette` 是品牌颜色的唯一宿主定义；公共主题、页面骨架和控件属于组件库。修改色板后运行 `bash ./gradlew :TeakUI:testDebugUnitTest`。
