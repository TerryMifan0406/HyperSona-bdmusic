# 网易云“我喜欢的音乐”读取修复计划

审计日期：2026-12-21  
范围：bdFun 当前集成的 HyperSona 网易云歌单读取链路，并与开源客户端听屿的实现做静态对照  
状态：仅审计与计划；本文创建时没有修改功能代码、UI、动画或 APK。

## 结论摘要

**P0 根因：Hypersona 的 `user/playlist` 请求没有携带当前账号的 `uid`。**

`NeteaseCloudRepository.playlistPage()` 会先请求账号资料做登录校验，但没有保留资料返回的用户 ID；随后 `NeteaseCloudApi.userPlaylists()` 只发送 `limit`、`offset` 和 `includeVideo`。请求体由 `bizJson()` 组装，而该函数只补充 `csrf_token`，不会自动加入 `uid`。因此，“登录验证成功”不代表“账号歌单请求带有正确用户标识”。

听屿的 `PlatformLibraryClient.playlists()` 在访问同一类 `user/playlist` 接口时，明确把 `profile.userId` 作为 `uid` 发送。这个差异是当前最直接、最有证据支持的原因。来源：听屿 [`PlatformLibraryClient.kt`](https://github.com/qiuyuxc/tingyu/blob/main/android/src/main/kotlin/com/qiuyuxc/tingyu/PlatformLibraryClient.kt)；bdFun/Hypersona 本地实现见下方代码路径。

当前卡片逻辑在拿到用户歌单页之后才会寻找“我喜欢的音乐”。所以，优先级应是先修请求参数；单独调整歌单名称匹配、分页上限或卡片状态，不能补上缺失的 `uid`。

## 当前故障链

1. 首页请求网易云“我喜欢”卡片的数据。
2. `HyperSonaAuthBackend.loadNeteaseHomePlaylist()` 调用 `neteaseAccount.validate()`；验证成功后继续读取歌单。
3. `NeteaseCloudRepository.playlistPage()` 调用 `api.accountProfile()`，但只检查成功与否，没有把 profile 的 `userId` 传给下一步。
4. `NeteaseCloudApi.userPlaylists()` 调用 `user/playlist`，请求体缺少 `uid`。
5. 如果接口因此失败，bdFun 上层将其折叠为“无法读取账号歌单”；如果接口返回了非预期列表，则后面的喜欢歌单识别会报告找不到目标歌单。

相关代码：

- `m1.3/shared/platform/src/commonMain/kotlin/com/musicfusion/platform/netease/NeteaseCloudRepository.kt`：`playlistPage()`，约第 27 行起。
- `m1.3/shared/platform/src/commonMain/kotlin/com/musicfusion/platform/netease/NeteaseCloudApi.kt`：`userPlaylists()`，约第 244 行；`bizJson()`，约第 888 行；`parsePlaylist()`，约第 935 行。
- `app/src/main/kotlin/com/aritxonly/bdfun/account/HyperSonaAuthBackend.kt`：`loadNeteaseHomePlaylist()` 的 `LIKED_SONGS` 分支，约第 112 行起。

## 次级风险（不应与 P0 混为一谈）

### 喜欢歌单归属校验不足

目前 `parsePlaylist()` 看到 `specialType == 5` 或特定歌单名就标记为喜欢歌单，没有要求创建者是当前账号。听屿的对应逻辑会检查特殊类型及歌单归属。若接口同时返回订阅歌单或同名歌单，Hypersona 可能误选。修复时应使用当前 profile 的用户 ID 校验 creator；歌单名仅作为兼容回退，并且仍需归属检查。

### 歌单详情可能只返回部分曲目

当前 `playlistTracks()` 先解析 `playlist.tracks`；只有解析结果为空时才回退读取 `trackIds`。如果服务端返回了非空但不完整的 `tracks`，缺失曲目不会补齐。听屿会读取 `trackIds` 并按页补充歌曲详情。这个问题影响歌单内容完整性，但通常发生在歌单已经找到之后，不是 P0 请求失败的解释。

### 分页不是主因

bdFun 已尝试分页查找喜欢歌单。分页逻辑只有在用户歌单接口成功返回后才会运行，因此增加页数不能修复缺少 `uid` 的请求。修复 P0 后再验证分页边界，避免把多个问题混在一次改动里。

## 修复计划

### P0：修正用户歌单请求身份参数

1. 在 `playlistPage()` 中使用同一次凭据验证得到的账号 profile，并保留其 `userId`。
2. 将非空 `uid` 加入 `user/playlist` 请求参数；账号 ID 缺失时返回明确的解析/账号状态错误，不发送没有目标用户的请求。
3. 保持现有 Cookie、CSRF、加密方式和 UI 不变，只修正请求载荷与必要的数据传递。
4. 避免额外重复的 profile 请求：如果架构允许，验证与分页共享同一个 profile 结果；否则优先保证 UID 来源明确、可测试。

### P1：可靠识别“我喜欢的音乐”

1. 首选条件为 `specialType == 5` 且 creator 的用户 ID 与当前账号一致。
2. 对接口确实缺少 `specialType` 的兼容情况，可使用精确名称匹配，但仍需确认归属。
3. 遇到多个候选时优先选择归属当前账号的系统喜欢歌单；若无唯一有效候选，返回可区分的失败结果，不静默选第一项。

### P2：确保曲目列表完整

1. 将详情响应里的 `trackIds` 作为完整顺序依据，而不是仅在 `tracks` 为空时才使用。
2. 先利用详情响应中已有的歌曲对象；对剩余 ID 分批调用歌曲详情接口，并按原始 ID 顺序合并。
3. 明确处理超过单次详情请求上限的列表，移除当前固定截断造成的静默缺曲风险。
4. 保留真实失败信息：歌单详情失败、歌曲详情失败、空歌单分别处理，不能把失败转成“成功但空列表”。

### P3：诊断信息与 UI 约束

1. 只在功能状态模型/安全日志中区分“用户歌单请求失败”“未找到本账号喜欢歌单”“歌单详情失败”“曲目详情失败”。
2. 不记录 Cookie、token、完整账号 ID 或原始响应正文。
3. 不新增页面、不调整卡片或页面布局；如需改变卡片状态文案，沿用现有组件和布局。

## 测试与验收

### 自动化测试

- 构造已登录账号的 profile，断言 `user/playlist` 请求载荷包含对应 `uid`、正确分页参数及 `includeVideo=false`。
- profile 的 UID 为空时，断言请求不会发出，并得到明确失败结果。
- 返回多个系统/订阅歌单时，只选择当前账号拥有的喜欢歌单。
- `tracks` 只返回部分歌曲、`trackIds` 返回完整列表时，验证补齐结果数量与顺序正确。
- 歌单请求错误与曲目详情请求错误分别返回，不被压成空列表。
- 以上使用合成响应及虚构 ID，不读取或保存真实登录凭据。

### 真机验收

1. 使用已登录网易云账号打开“我喜欢”卡片，确认可读取歌单且首曲封面正常。
2. 选取曲目数量较多的账号，确认返回顺序与平台歌单一致、没有只显示响应中的前几首。
3. 用空歌单/网络失败场景确认状态能区分“歌单为空”和“请求失败”。
4. 确认其他平台切换、卡片布局、打开关闭转场均未变化。

## 修改范围与发布出口

实现时只需修改网易云 repository/API 的请求参数与解析、对应单元测试，以及必要的错误分类；不改登录 UI、首页布局、卡片比例或动画代码。完成测试后再按项目版本规则递增版本号，构建新 APK 并单独保留产物。

本计划本身不包含代码实施或 APK 构建。
