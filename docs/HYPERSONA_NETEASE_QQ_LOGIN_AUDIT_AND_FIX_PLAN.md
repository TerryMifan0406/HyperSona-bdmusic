# 网易云与 QQ 音乐登录接入审计及修复计划

审计日期：2026-12-21  
范围：bdFun 当前 HyperSona 登录接入与仓库内 HyperSona Android 实现的静态对照  
状态：仅审计和计划；本次没有修改登录实现、界面或依赖。

## 摘要

当前代码存在一个已确认的网易云账号状态回退问题：网页登录回调执行了 Cookie 导入和 `validate()`，但没有把验证结果写入 UI 状态。之后账号页的刷新只调用 `snapshot()`；该接口只读取本地加密凭据并返回 `STORED_UNVERIFIED`，不会验证服务器登录态。于是有效登录结果会被未验证快照覆盖，页面继续显示未连接或待验证。

QQ 音乐方面，bdFun 没有完整复用 HyperSona 已验证的 `QqMusicRepository` 账号路径，而是在 `HyperSonaAuthBackend.kt` 中实现了精简版服务。代码差异足以形成高风险故障点，但当前没有设备 Cookie 样本和脱敏运行日志，尚不能断言它是本次 QQ 登录失败的唯一根因。优先疑点是 Cookie 跨域合并/同名字段去重，以及账号资料响应解析与 HyperSona 原实现不一致。

## 代码路径与证据

### 网易云：确定的状态覆盖问题

bdFun 登录回调位于 `app/src/main/kotlin/com/aritxonly/bdfun/HyperSonaAccountActivity.kt`：

1. Web 登录页面读取多个网易域名的 Cookie 后调用 `onCookieAcquired`（约 405–424 行）。
2. 登录回调调用 `neteaseAccount.importCookie(cookie)`，随后调用 `neteaseAccount.validate()`，但两者返回的快照都被丢弃（约 227–235 行）。
3. 回调完成后增加 `refreshToken`，触发 `refreshAccounts()`（约 127–153 行）。
4. `refreshAccounts()` 对网易只调用 `neteaseAccount.snapshot()`，再用 `state == CONNECTED` 决定连线状态和头像缓存（约 129–148 行）。

HyperSona 的 `NeteaseAccountService` 中，`importCookie()` 成功后明确返回 `STORED_UNVERIFIED`；只有 `validate()` 才请求验证器并可能返回 `CONNECTED`（`m1.3/shared/platform/src/commonMain/kotlin/com/musicfusion/platform/netease/NeteaseAccountService.kt`，约 103–150、181–220 行）。因此 bdFun 的顺序是“验证一次 → 丢弃结果 → 用未验证状态覆盖”。这与 HyperSona 原始 Android 登录路径不同：`AndroidMusicFusionApp.kt` 的网易导入处理会保留并显示 `validate()` 返回的快照（约 768–807 行；网页登录入口约 1603–1608 行）。

**判断：已确认的 UI 状态管理 bug。** 它能解释网易云凭据可能已保存、但账号页仍然显示未连接/待验证。是否还同时存在 Cookie 提取或服务端拒绝问题，需要按计划增加脱敏状态记录后确认。

### QQ 音乐：登录链路偏离 HyperSona 原实现

HyperSona 原版 `NeteaseWebLoginScreen` 在 QQ 登录成功时从 `https://y.qq.com` 读取 Cookie，并在登录页主域完成加载后尝试读取；之后 `QqMusicRepository.importCookie()` 会保存 Cookie 并调用 `account()` 验证（`m1.3/apps/androidApp/src/main/kotlin/com/musicfusion/android/NeteaseWebLoginScreen.kt` 约 50–78、131–137 行；`QqMusicRepository.kt` 约 40–74 行）。

bdFun 的差异：

- 从 `y.qq.com`、`c.y.qq.com`、`u.y.qq.com`、`login.qq.com` 四个域读取 Cookie，展平后以 Cookie 名称做 `distinctBy`（`HyperSonaAccountActivity.kt` 约 405–420 行）。不同域同名 Cookie 只留下先出现的一项，可能丢掉某个接口实际需要的值；当前代码没有按请求目标域构造 Cookie，也没有记录每个域分别读到哪些字段。
- 使用自写的 `QqMusicAccountService`，没有调用 HyperSona 原版 `QqMusicRepository` 的 `account()` / `importCookie()`。原版包含统一请求封装、响应检查和账号状态分类；bdFun 的实现只发一个直接 `HttpURLConnection` 请求（`HyperSonaAuthBackend.kt` 约 159–198、210–242 行；原版 `QqMusicRepository.kt` 约 263–300 行）。
- 两边账号资料响应读取形状不同。原版 `profile()` 返回 `data` 对象，再从该对象读取 `nick` / `nickname`；bdFun 的 `profile()` 进一步要求 `data.creator`（原版 `QqMusicRepository.kt` 约 263–269 行；bdFun `HyperSonaAuthBackend.kt` 约 235–238 行）。若接口返回原版预期的 `data.nick` 结构，bdFun 会把成功的资料响应当作异常，转入仅凭 UIN 推断连接的兜底分支。
- QQ WebView 读取登录态是手动按钮触发；HyperSona 原版还在登录主域 `onPageFinished` 时自动尝试读取。自动读取差异本身不证明手动读取失败，但会让两条流程的时机和 Cookie 可用性不同。

**判断：高风险实现偏差，根因未完全确认。** 必须先采集无敏感值的 Cookie 字段名/来源域、`hasLogin` 判定、凭据存储结果、账号验证结果和接口响应分类，才能区分“Cookie 未提取”“域间字段冲突”“Keystore 保存失败”与“资料 API/解析失败”。不得记录 Cookie 值、完整 UIN、响应正文或二维码内容。

## 其他共因风险

1. **返回值被静默吞掉。** 网易和 QQ 的 Web 登录回调均忽略 `importCookie()` 与验证结果，页面只增加刷新计数并返回平台页（`HyperSonaAccountActivity.kt` 约 227–245 行）。当前可见状态不一定反映存储失败、Cookie 格式错误、服务端拒绝、网络失败等实际结果。
2. **刷新语义混用。** `snapshot()` 在网易实现中是本地读取；`validate()` 才进行服务端校验。UI 将二者混用成同一个“刷新账号”动作，导致连接状态不可预测。
3. **本地 AAR 版本来源未在集成代码中锁定说明。** bdFun 通过 `app/libs/hypersona/*.aar` 引入 model/security/auth/network/platform（`app/build.gradle.kts` 约 157–163 行）。修复前应确认这些 AAR 对应的 HyperSona 源码版本与本仓库 `m1.3` 源码一致，特别是 QQ 验证与 Cookie 解析实现；当前静态审计未建立逐文件构建哈希映射。
4. **缺少运行现场。** 当前环境没有连接 Android 设备，无法取得登录时的 logcat，也未使用用户的真实登录凭据复现。因此 QQ 的最终根因及网易是否有第二个 Cookie 层问题需要真机验证。

## 修复计划

### 阶段 A：增加可诊断状态，先确保不泄露凭据

1. 在 WebView Cookie 读取边界记录平台、来源域、每域 Cookie 字段名集合、是否命中必要字段、是否触发导入；不记录任何值。
2. 在账号服务边界记录存储结果类别和验证状态枚举（例如 `STORED_UNVERIFIED`、`CONNECTED`、`CREDENTIAL_REJECTED`、`NETWORK_ERROR`、`STORAGE_UNAVAILABLE`）。避免把整个异常或 HTTP 响应正文直接写入日志。
3. 登录流程把导入和验证的最终状态传回页面；不得只依赖全局刷新计数推断结果。
4. 保留一组人工复现记录：系统版本、Android System WebView 版本、网络类型、平台、登录页最终 host、Cookie 字段名清单和状态枚举。

### 阶段 B：修复网易云状态流

1. 将 `validate()` 的最终 `NeteaseAccountSnapshot` 作为本次登录操作的权威结果，并立即更新账号页状态和已缓存资料。
2. 将“读取本地快照”与“向服务端验证”区分开：仅本地快照不能把账号标记为已连接，也不能覆盖同一登录操作刚得到的验证结果。
3. `importCookie()` 返回无效/存储失败时停止后续验证，并把准确状态显示给用户；验证网络失败与凭据拒绝分开展示。
4. 对多域 Cookie 读取先对照 HyperSona 原始主域行为和 `NeteaseCookieParser` 所需字段。若保留多域采集，必须避免无条件同名去重造成主域有效值被子域旧值覆盖。

### 阶段 C：恢复 QQ 音乐与 HyperSona 的等价账号验证

1. 优先复用或等价移植 HyperSona `QqMusicRepository` 的 Cookie 解析、账号验证、HTTP 请求封装和响应检查；避免只重写一个最小资料请求。
2. 对不同来源域的 Cookie 保留来源信息，明确生成登录验证请求需要的 Cookie 集合；不要先跨域展平再按名称随意丢弃重复字段。
3. 将账号资料解析对齐原版 HyperSona 返回结构，支持已观察到的响应形态并对未知结构返回独立状态，不用泛化异常掩盖解析错误。
4. 确认 `hasLogin()` 的 UIN 与 token 规则覆盖 QQ 登录和微信登录两种 Cookie 形态；记录字段是否存在，不记录字段值。
5. 验证头像、昵称读取失败时，登录态判定与资料可用性分离，避免资料接口单点失败导致整个账号显示未连接。

### 阶段 D：测试与设备验收

**自动化覆盖：**

- 网易：Cookie 不含 `MUSIC_U`、安全存储失败、验证成功、凭据拒绝、网络错误；验证成功后触发 UI 刷新必须仍然显示 `CONNECTED`。
- QQ：不同 host Cookie 合并、同名字段冲突、QQ UIN 登录、微信登录、必要 token 缺失、保存失败、资料 API 成功/未知结构/网络失败。
- UI 状态：导入快照和验证快照按状态枚举更新，不允许 `snapshot()` 将刚验证成功的状态回退成未验证。
- 测试数据全部使用合成 Cookie 和虚构身份，不使用任何真实会话值。

**真机验收：**

1. 清除应用内该平台凭据后，从 bdFun 登录入口完整完成网易云登录；确认导入成功、验证为 `CONNECTED`、昵称/头像可读取、退回再打开状态仍一致。
2. 对 QQ 音乐执行同样流程，分别覆盖 QQ 账号和微信关联账号（若实际支持）。
3. 重启应用后复核状态；在无网、服务端拒绝和安全存储异常情形下确认显示具体失败状态，而非误报“未连接”。
4. 同一设备分别用 HyperSona 与 bdFun 登录，比较仅脱敏的字段名和状态枚举，确认问题发生在 WebView Cookie、Cookie 转换、存储还是验证阶段。
5. 导出 logcat 片段前检查无 Cookie 值、token、二维码 payload 或完整账号标识。

## 优先级与验收出口

| 优先级 | 项目 | 结论/完成标准 |
|---|---|---|
| P0 | 网易验证状态被本地快照覆盖 | 单测与真机均证明验证成功后页面保持 `CONNECTED` |
| P0 | 登录结果和失败原因可观察 | 每个阶段能区分 Cookie、存储、网络、拒绝和解析问题，日志无凭据值 |
| P1 | QQ Cookie 跨域采集与同名字段处理 | 合成冲突用例通过，并在真机确认对应域字段完整 |
| P1 | QQ 账号验证实现对齐 HyperSona | 使用等价账号验证逻辑；成功账号可读取昵称/头像或准确显示资料接口故障 |
| P2 | AAR 与源码版本可追溯 | 文档记录每个 AAR 的来源提交/版本和 SHA-256，确认与审计源码一致 |

本计划完成前不建议继续通过页面层“刷新计数”或缓存头像兜底判断网易/QQ 是否已登录；应先以账号服务返回的结构化状态为准。

## 修复实施记录（2026-12-21）

已在 bdFun 代码中实施以下修复：

- 网易账号页刷新改为调用 `validate()`；网页登录导入后保留验证快照并立即更新平台资料缓存，不再用本地 `snapshot()` 覆盖刚得到的验证结果。
- 网易和 QQ 的 WebView Cookie 采集均按 HyperSona 登录页从对应主域读取，不再跨域展平后按名称去重；QQ 多个来源域的同名 Cookie 不会互相覆盖。
- QQ Cookie 登录判定对齐 HyperSona，要求有效用户标识和 `qm_keyst` / `qqmusic_key` / `musickey` 之一。QQ 资料解析兼容 `data.creator` 与 `data` 本身包含昵称的响应形态；昵称不可用不再否定已经成功的登录验证。
- QQ 凭据被服务端拒绝、网络不可用、响应结构未知分别返回独立的可见状态；网络或资料请求失败不再仅凭 UIN 推断为已登录。
- 登录结果仍只记录在页面状态与资料缓存中；没有新增 Cookie、token、二维码或完整账号标识日志。
- QQ 资料请求补齐 HyperSona 的通用 Web 请求行为：`g_tk`、Referer/Origin/User-Agent、超时、HTTP 状态分类、响应 `code` 检查与 JSONP 外壳剥离。之前 bdFun 直接把响应文本交给 `JSONObject`，对 JSONP 响应会解析失败，这是 QQ 资料读取持续失败的直接差异。
- WebView 在登录主域完成页面加载后会按 HyperSona 逻辑自动检测并提交登录 Cookie；仍保留 bdFun 原生“读取登录态”按钮供用户手动重试。QQ 清除本地账号时也同步清除 HyperSona 使用的 QQ WebView Cookie 域。
- 已将 `app/libs/hypersona` 五个 AAR 与本地 `m1.3/shared` 构建产物逐个比对 SHA-256，五项完全一致：auth `F529FFBCC67C81142A9456F79B37C6E73253FF3DFD08D46483132DE65C874315`、model `53E5634CC7FCBD7D320D2C6547F402AB28770ED47E285DDFDA8EF88BAC308ACE`、network `8D04FBCF35E650BC04AE374D58D5CD0B4727ECD0919AB9E89D2092D3D78ABA98`、platform `97F4F955B8987F0EEEF69604B253E554E106279C4CA87C9FA8DD61C72497B08E`、security `8E5BB5EB7AB8D83FF9FF3D476264FF3AE8268B10A7D5998C553FA9F2A16E081E`。

构建通过：`:app:assembleDebug -PreleaseVersion=1.3.5`。尚未连接 Android 设备，因此真机网页登录、WebView Cookie 域覆盖及服务端响应验收仍待设备验证；编译成功不代表已完成真机登录验收。
