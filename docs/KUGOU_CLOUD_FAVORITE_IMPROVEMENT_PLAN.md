# 酷狗云端单曲收藏改进计划

审计日期：2026-12-22  
范围：bdFun 当前酷狗收藏接线，与本机留存的 MD3Music 收藏实现对照  
状态：已按本文完成实现；云端账号下的最终行为仍需真机登录验收。

## 结论

bdFun 没接通酷狗收藏，不是因为完全没有可用的云端写入方式，而是把“没有独立的单曲收藏端点”误判成“无法收藏”。MD3Music 的实际做法是把歌曲写入酷狗账号的“我喜欢”歌单：添加走 `/playlist/tracks/add`，取消收藏走 `/playlist/tracks/del`。

当前 bdFun 的收藏分发对酷狗固定返回 `false`。同时，酷狗歌单读取只给 UI 返回合成歌单 ID，没有把可写的用户歌单 `listId` 传出来；歌曲映射也没有保留添加歌单需要的 `albumId`、`albumAudioId`。因此，现有入口既没有写请求，也缺少构造正确请求所需的数据。

## 与 MD3Music 的实现差异

| 环节 | MD3Music | bdFun 当前状态 |
|---|---|---|
| 定位“我喜欢” | 调用用户歌单接口，按歌单名“我喜欢”或 `is_def == 2` 匹配，并缓存歌单对象及真实 `listId`。 | 读取时能按名称找到歌单，但结果 ID 被替换为 `kugou:liked_songs`，无法直接用于写入。 |
| 添加歌曲 | 构造 `歌名|hash|albumId|albumAudioId`，调用 `/playlist/tracks/add`。 | 没有调用酷狗写接口；收藏方法对酷狗直接返回失败。 |
| 识别歌曲 | 以酷狗 hash 作为云端收藏身份。 | 读取列表时 `id` 使用 `songId`（有值时）或 hash，`playbackId` 才放 hash；写入身份尚未统一。 |
| 取消收藏 | `/playlist/tracks/del` 需要歌单记录 `fileid`；MD3Music 先缓存映射，缺失时从最新歌单页按 hash 回查。 | 没有删除请求，也未保存或回查 `fileid`。 |
| 登录与凭证 | `KugouApiClient` 复用已登录账号凭证并调用写接口。 | 凭证由 HyperSona 的 `KugouAccountService` 管理；应用层没有可用的写入 repository 方法，不应从 UI 层拼接凭证请求。 |
| UI 状态 | 本地先更新，再后台同步；失败主要写日志，界面可能暂时显示本地状态。 | 只有云端返回成功才更新红心；失败时保留旧状态。 |

MD3Music 的核心代码位置：

- `m1.3/reports/evidence/md3music-upstream/md3Music-e770cc376df295136c161816d21b1a2b368cd182/lib/providers/favorites_provider.dart`：找“我喜欢”、`toggleFavorite()`、记录 `fileid` 以及删除前回查。
- `m1.3/reports/evidence/md3music-upstream/md3Music-e770cc376df295136c161816d21b1a2b368cd182/lib/utils/playlist_write_payload.dart`：构造四段式添加数据。
- `m1.3/reports/evidence/md3music-upstream/md3Music-e770cc376df295136c161816d21b1a2b368cd182/lib/services/kugou_api/kugou_api_client.dart`：`addPlaylistTracks()` 与 `deletePlaylistTracks()` 的 query 请求封装。

bdFun 的对照位置：

- `app/src/main/kotlin/com/aritxonly/bdfun/account/HyperSonaAuthBackend.kt`：`loadKugouHomePlaylist()` 丢弃真实歌单 ID；`setTrackLiked()` 对酷狗返回 `false`。
- `m1.3/shared/platform/src/commonMain/kotlin/com/musicfusion/platform/kugou/KugouCloudApi.kt`：`KugouCloudTrack` 已有 `hash`、`albumAudioId`、`albumId`、`songId` 字段；`KugouCloudPlaylist` 已有 `listId`。
- `m1.3/shared/platform/src/commonMain/kotlin/com/musicfusion/platform/kugou/KugouCloudRepository.kt`：现有 repository 提供读取与播放接口，尚无添加/删除用户歌单曲目的公开写方法。

## 改进原则

1. 将云端写入放在 `shared/platform` 的酷狗 API/repository 边界，沿用现有 transport、签名参数和账号凭证管理。不要在 Compose/UI 直接发 HTTP，也不要把 token 或 Cookie 暴露给 app 层。
2. 用 hash 作为酷狗歌曲的收藏状态 key；不要把播放 ID、songId、hash、歌单记录 fileid 混作一个字段。
3. 新增收藏只在成功回执后确认红心；若采用即时反馈，必须有 pending 状态及失败回滚，不能像 MD3Music 某些路径那样只更新本地、后台失败后仍长期显示已收藏。
4. 取消收藏必须按真实歌单记录 `fileid` 删除。不能把 hash 直接传给删除接口，也不能把写请求返回成功当作歌曲确已移除。
5. 不改变页面结构、爱心位置、图标风格或动画；只补齐现有按钮的云端行为与必要状态同步。

## 实施阶段

### P0：建立写 API 与数据边界

1. 在 `KugouCloudApi` 增加添加曲目与删除曲目的请求方法，输入使用明确的曲目/歌单数据类型，不接受 UI 拼好的任意字符串。
2. 在 `KugouCloudRepository` 增加 `addTrackToPlaylist()` 和 `removeTrackFromPlaylist()`，内部获取 `KugouApiCredential`，将认证、路由参数、响应解析和错误分类留在 shared/platform。
3. 将写响应解析为明确结果：成功、无凭证、凭证失效、请求失败、响应结构未知。仅 HTTP 200 或非空响应不代表写入成功。
4. 确认当前 app 使用的 HyperSona AAR 与 `m1.3/shared/platform` 源码来源。如果 app 依赖预编译 AAR，需先构建并更新对应 AAR，再接入公开 repository 方法；不要只改 app 的调用代码。

### P1：保留真实“我喜欢”歌单信息

1. 在加载酷狗“我喜欢”时保留 `KugouCloudPlaylist.listId`，并继续确认 `name == 我喜欢` 或系统默认标识对应的是当前登录用户的歌单。
2. 不把真实 ID 放入 UI 文案；在内部结果模型中单独保留可写的 listId，避免用 `globalCollectionId` 或 `kugou:liked_songs` 代替。
3. 缓存按账号身份和凭证版本隔离；换账号、登出、重新登录后清除 listId 与曲目状态缓存。
4. 若找不到真实 listId，返回明确失败，不回退到未经确认的固定 ID。

### P2：补齐添加歌曲数据

1. 将 `HyperSonaTrack` 映射成酷狗写入专用引用，至少包含 `hash`、标题、`albumId`、`albumAudioId`；这些字段来自 `KugouCloudTrack`，应在 `loadKugouHomePlaylist()`、酷狗搜索结果以及其他供爱心操作的曲目来源中保留。
2. 按 MD3Music 格式生成 `title|hash|albumId|albumAudioId`；缺失 albumId 时按协议填 `0`，albumAudioId 必须按项目协议规范处理，不得误填 songId。
3. `addPlaylistTracks()` 使用真实 listId 和 URL query 参数提交；对标题和字段做 URL 编码，不手工拼接未编码 URL。
4. 成功后刷新或失效“我喜欢”歌单缓存，使红心状态和卡片封面/首曲数据在后续读取时一致。
5. 重复添加前先核对“我喜欢”云端列表中的 hash，防止同一曲目重复写入。

### P3：补齐取消收藏和回查

1. 读取“我喜欢”曲目时建立 `hash -> fileid` 映射；只有从该用户的目标歌单读取到的 fileid 才可用于删除。
2. 如果内存缓存没有 fileid，使用不读旧缓存的请求刷新歌单列表，先查第一页，再按接口总数查询末页；找到 hash 后取对应 fileid。
3. 找不到 fileid 时返回失败并保留红心状态，不把 hash 直接传给 `/playlist/tracks/del`。
4. 删除请求结束后重新读取或定向确认该 hash 已不在目标歌单中。接口回执虽成功但曲目仍存在时，按失败处理并记录不含凭证的诊断信息。
5. 账号切换或歌单更新后废弃旧 fileid，避免拿旧记录 ID 删除新歌单记录。

### P4：状态反馈与诊断

1. 收藏期间暂时禁用同一曲目的重复点击，避免并发添加/删除导致状态翻转错乱。
2. 成功后更新当前歌曲列表与已收藏 ID 集合；失败后维持原状态并给出短提示。
3. 日志只记录平台、操作类型、脱敏后的错误类别和是否找到 listId/fileid；不记录 Cookie、token、完整账号 ID、原始响应或完整歌曲写 payload。
4. 账号尚未连接时不发写请求；凭证失效与网络错误分别归类，不能统一报成收藏成功或暂不支持。

## 验收

### 自动化验证

- 已连接账号能找到带真实 listId 的“我喜欢”歌单；缺少 listId 时不发写请求。
- 添加 payload 的字段顺序为标题、hash、albumId、albumAudioId，中文与特殊字符经 query 编码后可正确还原。
- 曲目只允许以 hash 作为收藏状态身份；播放 ID 或 songId 不能替代 hash。
- 添加成功更新收藏状态；无凭证、服务端拒绝、网络失败、未知响应均不更新红心。
- 删除优先使用缓存 fileid；缓存缺失时刷新歌单并按 hash 回查；始终不以 hash 代替 fileid。
- 删除服务端回执成功但曲目仍存在时，收藏状态保留为已收藏并返回可诊断失败。
- 账号切换后不复用上一个账号的 listId、fileid 或喜欢状态。

### 真机验收

1. 在酷狗账号下从每日推荐与排行榜各收藏一首歌曲，重进页面后红心仍为红色，且酷狗“我喜欢”歌单能读到对应 hash。
2. 对已收藏歌曲取消收藏，确认云端曲目消失；再次点红心能重新添加。
3. 在网络断开、账号过期、找不到目标歌单三种情况下确认状态不会错误变红或错误变空心。
4. 切换网易云、QQ、酷狗账号后确认收藏状态不串号。
5. 检查现有布局、图标、封面流、转场与播放器外观没有变化。

## 发布出口

实现阶段需要修改酷狗 shared/platform API/repository、bdFun 的 track 与 playlist 内部模型映射、收藏状态同步及对应测试。完成验证后按项目规则递增版本号并生成独立 APK，保留旧版。此计划本身不包含功能实现或 APK 构建。

## 实现记录（2026-12-22）

- `KugouCloudApi` 新增 `/playlist/tracks/add` 与 `/playlist/tracks/del` 写入口；添加 payload 按标题、hash、albumId、albumAudioId 生成并作为 query 参数编码。删除只接受歌单记录 `fileid`。
- 用户歌单曲目映射保留 `fileid`；repository 每次收藏操作从当前凭证下重新读取真实“我喜欢”歌单及 listId，避免跨账号复用歌单或记录 ID。缺少 hash、listId 或 fileid 时失败关闭。
- 添加前检查“我喜欢”曲目，成功后回读确认；取消收藏先按 hash 查记录 fileid，删除后再回读。酷狗收藏状态统一使用 hash；同首歌写入进行中会拦截重复点击。现有控件布局、爱心图标和动画未改。
- 使用 `:shared:platform:bundleAndroidMainAar` 构建平台 AAR，再更新 bdFun 引用；原平台 AAR 备份为 `app/libs/hypersona/hypersona-platform-before-kugou-favorite-20261222.aar`。
- `:app:assembleDebug --project-prop releaseVersion=1.4.14` 构建成功，归档文件为 `build/versions/app-debug-1.4.14.apk`；1.4.12 和 1.4.13 均保留。
- 已验证平台 AAR 与 app 编译/打包；未在本轮连接真实酷狗账号发起云端收藏，因此服务端回执及不同账号的实际行为仍以真机验收为准。
