# 仓库 JSON 云控设置

客户端在首页回到前台时拉取 [config/settings.json](../config/settings.json)。正式构建默认读取 QxTeak/bdFun 的 GitHub Raw 文件。可用 `-PremoteSettingsGiteeUrl=https://gitee.com/组织/仓库/raw/main/config/settings.json` 配置镜像。GitHub 无法返回有效且适用的配置时，客户端尝试 Gitee。`-PremoteSettingsGithubUrl=` 可用于只使用 Gitee 的构建。

云端 `settings` 数组沿用设置清单的 `pref_name` 和 `options[].value`。例如 `{"pref_name":"color_style","visible":false}` 隐藏对应设置项，也会将它从设置搜索移除。`options` 可以筛选 APK 已内置的选项，保留本地文案和顺序。设置值由用户操作写入，云端显隐不会清除已保存的选择。标记了 `cloud_managed` 的设置只有明确下发 `visible: true` 才显示。

顶层 `settings` 适用于所有客户端。可选的 `rollout.settings` 在命中灰度时覆盖对应字段。`rollout.percent` 使用 0–100 的整数，`rollout.minVersionCode` 可限制最低 Android versionCode。已有分桶保存在本地，同一安装上比例扩大会保留原有成员。拉取配置时不会发送分桶。

初始配置仅开放 Hyper。「设计风格」使用整行的 `visible` 开关，打开时同时开放 OriginUI 与 COUI，实际风格由用户选择。开始送测时递增 `revision`，调整 `rollout.percent`，然后把同一份 JSON 同步到镜像。暂停送测时把比例改回 0 并递增 `revision`。如果回退前选过 OriginUI 或 COUI，客户端会暂时采用 Hyper，重新开放时可以恢复原选择。

同一进程内前台拉取间隔为 15 分钟。有网络错误、非法响应或旧版本时，客户端可继续使用 24 小时内的有效缓存。缓存过期后按 APK 自带的可见性恢复。
