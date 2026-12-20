# 10 · Orca 产品 Runtime 集成攻坚与 R1 证据报告

> 日期：2026-12-20；分支：`agent/v2-orca`（基线 `e639b11`，worktree `D:\Workspace\Orca\MCode\worktrees\v2-orca`）。  
> 目标：按用户要求 §05 攻击 Orca Runtime 集成——查清 R1 失败根因、用真实实验取证、把 Orca 能力做成**真实接入 MCode 端口契约**的产品化代码，并在无法通过 R1 的地方给出客观阻塞证据与等价能力替代架构。  
> **结论先行：R1 仍未通过，Orca 仍不应作为默认主 Runtime，也不应在 UI 中冒充已完成产品 Runtime。** 但本轮已把 `:runtime:orca` 从孤立 RPC 客户端推进到可被 `RuntimeGateway` 注册的 `AgentRuntimePort` / `AccountCenterPort` / `RuntimeSupervisorPort` 产品适配器，并补齐 AES-256-GCM、自动重连+订阅重放、二进制帧与 v2 token auth 能力声明；这些能力均在 JVM 单测与真实 Orca 1.4.315 服务端 loopback 上实际跑通。

---

## 1. R1 失败根因分析（绑定源码/测试/实测）

### 1.1 G1 启动延迟（R-01）：仍远超预算

- 历史 R0 证据：`orca-ide serve` 从进程启动到 `orca_server_ready` 约 **20–21 秒**（API 37 x86_64 模拟器，PRoot + Debian Bookworm x64，Orca 1.4.315）。
- 本轮复测（同一 `Pixel_8_API37` / `emulator-5554`，重建 POC PRoot 环境，服务器日志 `START Sun Dec 20 03:16:31 UTC`，ready JSON 时间 `2026-12-20T03:17:01.033Z`）：**约 30.0 秒**。本轮模拟器同时已有 MCode 自身 OpenCode 运行时进程在跑，仍属真实设备负载下的负向证据；不把它冒充 p50。
- 源码/日志根因：
  1. 启动链是 4 个独立 Node/原生进程：`orca-ide` CLI 监督器 → `orcad-server.js` 主服务 → `daemon-entry.js` 终端守护 → `orca-terminal-host` PTY host；每层都要 Node 启动、加载/校验、SQLite profile 初始化与 PTY 自检（`pty-spawn`, 377–524ms）。
  2. 启动期存在外部网络探测（`[agent-state-rules] download failed: fetch failed`、`[orcad-telemetry] profile_state_authority_selected`、CA 证书缺失日志），在精简 rootfs 上产生等待/失败路径；遥测与外联审计（R-10）也未完成。
  3. 没有产品级预热、温启动池或服务保持策略；Android 后台限制/低内存回调与 idle stop 尚未接入主 App。
- 判定：G1 **不通过（负向）**；按门槛 >12 s 应触发“不默认采用 Orca 作主 Runtime”的回退评估。

### 1.2 G2 空闲资源（R-02）：空闲 PSS ≈ 530 MB，超 ≤350 MB 预算

本轮真实服务端空闲（无任何 Agent 回合）重新采样（`adb shell run-as com.movn.mcode cat /proc/<pid>/smaps_rollup`）：

| 进程 | RSS | PSS |
| --- | ---: | ---: |
| `node .../orcad/out/cli/index.js serve ...`（pid 18330） | 108,408 KB | 79,931 KB |
| `node .../orcad/orcad-server.js ...`（pid 18353） | 426,364 KB | 396,941 KB |
| `node --max-semi-space-size=4 .../daemon-entry.js ...`（pid 18388） | 82,496 KB | 53,043 KB |
| `orca-terminal-host ...` | 584 KB | 未计入（极小） |
| **合计** | **约 617,852 KB（≈603 MiB）** | **529,915 KB（≈517.5 MiB）** |

- 与既有 R1 记录（约 525 MB PSS）一致，不是偶发；其中主 `orcad` 单进程 PSS 约 397 MB，已超过整体 350 MB 预算。
- 根因：4 个常驻进程、双 Node 服务端叠加、服务端 bundle 大（Node 24 + 25 MB orcad-server.js + mobile-web 等）、无按需停止/共享进程设计；`--max-semi-space-size=4` 只作用于 daemon。
- 数据仍来自 x86_64 模拟器，不能替代 ARM64 真机，但已足以维持 R-02 高风险与 G2 负向结论。

### 1.3 生命周期 / PRoot / 进程语义（R-03）

- 实测约束：
  - Android shell 域 `/data/local/tmp` 不能监听 Unix Socket（EACCES），必须在应用私有目录/`runas_app` 域运行（与 R0 D-01 一致）。
  - 需要显式 `TMPDIR=/tmp` 与可写的 `PROOT_TMP_DIR`；本轮还实际踩到空 `tmp` 目录导致 proot 起不来，补齐后恢复。
  - PRoot 嵌套下 toybox `tar` 解包 Debian rootfs 出现硬链接权限告警（`tar: can't link 'usr/bin/perl' ... Permission denied`），但不阻塞 `/bin/sh`/Node。
  - 停止语义：对本轮 `proot --kill-on-exit` 主进程（pid 18326）发送 SIGINT 后，`sleep 3` 复查时 CLI/orcad/daemon/PTY host 仍在运行；随后才退出。说明**不能把 `RuntimeSupervisorPort.stop()` 简单等同于一次 destroy 调用**，必须在 Android 侧显式验证进程树清空、超时升级 SIGKILL、清理残留 socket/pid 文件，并把超时/失败显式报告给 `RuntimeOperationState.Failed`。
- 已实现：`OrcaRuntimeSupervisor` 状态机（NotInstalled/Stopped/Starting/Ready/Stopping/Failed）、ready 超时后强制 stop、意外退出转 `Failed(recoverable=true)`、lease 工作计数（`RuntimeLeaseAware`）；`ProcessBuilderOrcaLauncher` 提供真实 `ProcessBuilder` 启动/行日志脱敏/退出等待，PRoot argv 由 Android 层通过 `OrcaProcessSpec` 注入。
- 未完成：Android 真实 FGS/WakeLock/Job/Alarm 绑定、进程树递归 kill+校验、重启/升级中断/Doze 专项测试、ARM64 真机。

### 1.4 G3 真实三 Agent E2E（R-04）：仍被环境与仓库外依赖阻塞

- 本轮真实服务端在应用私有 PRoot 内可启动，认证后 `agentSession.agents` 返回 13 个已注册 Agent（含 `codex`、`opencode`、`opencode2`、`antigravity`、`claude` 等，均带 `managedRuntime` 或能力表）；MCode 映射后只保留 `CODEX / OPENCODE / ANTIGRAVITY` 三个。
- 但该 POC rootfs 只有最小 Debian Bookworm，没有安装 OpenCode / Codex / Antigravity 本体，没有真实账号凭据/OAuth；服务端数据目录为全新空 profile，`accounts.list` 中 Codex 为 systemDefault `hasAuth=false`、Antigravity 无已登录账号。
- 未执行也无法在本轮诚实声称完成：在 Orca 会话里分别跑真实流水线（登录、模型目录、流式回答、工具、审批/提问、取消、重启恢复、附件），以及 MCode `present` 交付/设置/日程 MCP 桥在 Orca 会话内的兼容验证。配置冲突（Orca 注入自身 hook/env/agent 配置 vs MCode 的 `opencode.json`/Codex config/MCP）也**未被真实会话验证**。
- 判定：G3 **阻塞/未验证**。

### 1.5 G4 协议客户端（R-05）：本轮补齐多项，但仍有明确缺口

既有源码级缺口（本轮开始时）：
- `OrcaE2eeV2ClientSession` 创建 hello 时无条件过滤 `aes-256-gcm`，`acceptReadyText` 只接受 `xsalsa20-poly1305`；没有 AES-GCM 帧布局与 AEAD AAD 实现。
- `OrcaRpcClient` 没有自动重连/退避，`connect` 只能手动重连；连接断开时订阅直接失败关闭，没有跨重连的订阅注册/重放。
- `onMessage(bytes)` 直接 `terminate("Unexpected binary WebSocket frame")`，没有二进制帧解密/分发，也没有二进制发送。
- v2 token auth 只发 `{type,v,transcriptHashB64,deviceToken}`，**没有携带 `clientCapabilities`**；真实服务端对 structured agent session 的读取/写入/typed turn rows 以 `clientCapabilities` 做门控（源码 `structured-agent-session-policy.ts`/`agent-session-runtime-capabilities.ts`），且 headless server 不提供 `runtime.clientCapabilities.update`（本轮实测返回 `client_capabilities_update_unsupported`）。这是“真实服务端上 agentSession 全部不可用”的关键根因。

本轮已实现并验证：
1. **AES-256-GCM**：`OrcaJceAesGcm`（布局 `iv(12)||tag(16)||ciphertext`，42 字节头作 AAD，IV 公式与上游 `mobile-e2ee-v2-framing.ts` 一致）+ `OrcaE2eeV2Framing`/session 协商；用 Node `crypto` 生成的金样向量校验（key=0x07*32, sessionId=0x08*32, payload="e2ee-auth", desktop→mobile binary counter 7 → `080802030000000000000007d591be53aa977c645ba6df098e5629c627e80abd5c8eb312a4`），验证篡改/重放/方向/kind/跨 session/延迟 sessionId 字节拒绝。
2. **v2 auth 能力声明**：`sealAuth(deviceToken, clientCapabilities)` 支持可选 `clientCapabilities` 数组；`OrcaClientCapabilities.PRODUCT` 声明 `agent-session.structured.v1`、`agent-session.structured.registered-agents.v1`、`agent-session.turn-item.v1`、`agent-session.subscribe-installs-host.v1`、`agent-session.question-answers.v1`、`agent-session.accepted-send.v1`、`agent-session.pending-send-result.v1`。真实服务端上成功解锁 `agentSession.agents` 并只返回 MCode 目标 Agent（`[CODEX, OPENCODE, ANTIGRAVITY]`）。
3. **自动重连 + 订阅重放**：`OrcaConnectionManager` 实现指数退避 `[500,1000,2000,4000,8000,15000,30000,60000]`、最多 12 次、`verify` 终态区分（认证拒绝/协议错误不循环、瞬态错误耗尽后显式 `reconnectExhausted`）；`subscribe` 句柄跨重连存活，重连后按原 method/params 重放；`close` 取消进行中重试并关闭句柄。用 MockWebServer 假桌面端验证：掉线→新连接→同一句柄收到第二次 ready/事件、鉴权拒绝不重连、503 耗尽后停止、关闭后不再重试。
4. **二进制帧**：`OrcaRpcClient` 认证后对 WebSocket binary 帧走 `session.openBinary`，共享 text/binary 入站计数器，解密后分发给 `addBinaryFrameListener`；`sendBinary` 用同一出站计数器密封发送；坏帧按协议错误关闭连接。假服务端验证 text/binary 交错、AES-GCM 下二进制、篡改帧失败。
5. **产品适配器**：见 §2。

仍未完成（G4 未关闭）：
- Relay 传输/票据交换/relayHostId 握手；legacy E2EE 降级/关闭；device-key（Ed25519）认证；压缩帧（`COMPRESSED_FRAMES_CLIENT_CAPABILITY` 未声明，服务端当前不会发压缩帧，但未实现解压）；动态 `runtime.clientCapabilities.update`（服务端不支持，已确认只走 auth）；真实服务端上的自动重连/二进制终端帧/真实 Agent 会话的端到端；方法白名单只覆盖最小子集，其余能力（附件、fork、worktree、terminal UI、MCP 等）未接入。

---

## 2. 本轮实际实现的产品化代码

全部位于 `runtime/orca`，未改动 `MCodeV1App.kt` / `MainActivity` / feature 层 / 未新增 Gradle 模块；`verifyV1ModuleBoundaries` 23/23 通过（`:runtime:orca` 仍只依赖 `:runtime:api` 与 `:core:common`）。

### 2.1 协议/客户端层增强

| 文件 | 变更 |
| --- | --- |
| `OrcaCrypto.kt` | `OrcaCrypto` 增 `supportsAes256Gcm`、默认 JCE `sealAes256Gcm/openAes256Gcm`；新增 `OrcaJceAesGcm`（标准 AES/GCM/NoPadding 转成上游 `iv||tag||ciphertext` 布局）。LazySodium 现有实现自动支持。 |
| `OrcaE2eeV2.kt` | framing 支持 `cipher` 参数、`encodeAesGcmIv`；session 支持 cipher 协商（默认行为不变：不主动 offer `ciphers`，仍选 xsalsa；显式 offer 时支持 aes-256-gcm）；`sealAuth` 支持可选 `clientCapabilities`。 |
| `OrcaRpcClient.kt` | `OrcaConnectionInfo.cipher`；构造参数 `offeredCiphers`、`authClientCapabilities`；`addBinaryFrameListener`、`sendBinary`；`onMessage(bytes)` 认证后解密分发，握手阶段仍按协议错误处理；`SubscriptionHandle` 实现新接口。 |
| `SubscriptionHandle.kt` | 实现 `OrcaManagedSubscription`。 |
| `OrcaConnectionManager.kt`（新） | `OrcaRuntimeTransport` / `OrcaManagedSubscription` / `DirectOrcaTransport`、`OrcaReconnectPolicy`、`OrcaClientCapabilities`、`OrcaConnectionManager`（自动重连、退避、订阅重放、终态/耗尽状态、线程安全句柄）。 |
| `OrcaMethodAllowlist.kt` | 新增 `PRODUCT_METHODS` 与 `product()`：仅追加 structured session 生命周期/审批/提问/选项与 `agentSession.history/agents`；默认白名单保持只读不变，桌面管理/删除/终端/自动化等方法仍拒绝。 |

### 2.2 产品端口适配器

| 文件 | 角色 | 真实能力与诚实边界 |
| --- | --- | --- |
| `OrcaRuntimeProfile.kt`（新） | 启动规范/命令/ready 解析/launcher | `OrcaServerLaunchSpec` 强制 loopback、合法端口、绝对 guest 路径、非空白/无控制字符 instanceId；`OrcaServerCommandBuilder` 生成 `bin/orca-ide serve --json --bind 127.0.0.1 --pairing-address 127.0.0.1 --port N` 与最小环境 `ORCA_USER_DATA_PATH/ORCA_INSTANCE_ID/HOME/TMPDIR/TMP/TEMP`，永不输出 `--allow-public`；`OrcaReadyParser` 严格校验 `orca_server_ready`、schema、pairing.available、endpoint 一致性、`toString()` 不泄漏 token/公钥/URL；`ProcessBuilderOrcaLauncher` 启动 OS 进程、脱敏日志、等待 ready/exited、支持优雅/强制停止（PRoot argv 由 Android 层注入）。 |
| `OrcaRuntimeSupervisor.kt`（新） | `RuntimeSupervisorPort` + `RuntimeLeaseAware` | 状态机与真实进程监督；ready 超时/非法 payload（非 loopback、非 runtime scope）/launcher 抛错都转 `Failed` 并 stop 进程；意外退出转 `Failed(recoverable=true)`；`activeWorkCount` 统计真实 lease；安装/更新/回滚/删数据委托 `OrcaArtifactManager`，未配置时返回 `BackendUnavailable` 而非假装成功；`activePairingInfo()/activePairingCode()/activeEndpoint()` 供连接层使用；暴露 `currentReady` 只读信息。 |
| `OrcaAgentRuntimeAdapter.kt`（新） | `AgentRuntimePort` | 实现：`refreshHealth()`（有 supervisor 且 Ready 时镜像；否则连接后查 `status.get`）；`refreshAgents()`（`agentSession.agents`，仅映射 OpenCode/Codex/Antigravity，并按真实注册结果报告 `supportsAgent` / 能力）；`listConversations()`（`agentSession.subscribeStatus` 首帧 snapshot）；`createConversation`（`agentSession.create`，envelope + canonical SHA-256 fingerprint + null runtime fence）；`sendTurn`（`agentSession.send`，带 fence/operation id/fingerprint，refusal 映射，timeout 映射为 `UnconfirmedDelivery` 不盲目重试；附件明确 `NotSupported`）；`cancelTurn`（`agentSession.cancel`）；`respondToApproval`（按 prompt option intent 映射）；`respondToQuestion`（单问题 selectedOptions/freeText → answers；多问题明确 `NotSupported`）；`updateSessionOptions`（`agentSession.setOption` 对 model/effort/fastMode；`agentId` 明确 `NotSupported`）；`closeConversation`（`agentSession.close`）；`observeConversation`（`agentSession.subscribe` snapshot/batch/reset 翻译为 `TurnStarted/TextDelta/ToolActivity(ToolPhase)/ApprovalRequested/QuestionAsked/TurnFinished`，支持 `textAppend` 增量）；turn lease 通过 supervisor 记入/释放；未观测 Agent 能力全为默认 UNKNOWN/不声称支持；实现范围外能力明确 `UNSUPPORTED`。 |
| `OrcaAccountCenterAdapter.kt`（新） | `AccountCenterPort` | `accounts.list`（显式刷新 `refreshUsage=true`）与 `accounts.subscribe`（ready/snapshot 覆盖缓存；usageDelta 不伪造增量）；`OrcaAccountsNormalizer` 只映射 Codex/Antigravity/OpenCode，忽略 Claude/Devin 等；Codex 多账号隔离 `ISOLATED_PARALLEL`，Antigravity/OpenCode 共享登录语义 `SHARED_LOGIN_NEW_SESSIONS`；planLabel/email/百分比只来自真实字段，缺失为 null；`ProviderRateLimits` 的 session/weekly/monthly/buckets 转 `UsageWindow`（ms→s 重置时间，真实 usedPercent，不反算 remaining）；error/unavailable/missing-credentials/no-subscription 等转 `UsageSnapshot.Unavailable` 对应状态；账户增删/切换/登录向导未接线，明确 `NotSupported`/空 authMethods。 |
| `OrcaRuntimeBackend.kt`（新） | 产品组合根 | 把 `OrcaRpcClient(product allowlist, auth caps)` + `OrcaConnectionManager`（自动重连/订阅重放）+ 三个适配器组合起来；`connect(pairing, endpointOverride, timeout)` 成功后自动 refreshHealth/refreshAgents/account.start；`startAndConnect(reason)` 走 supervisor 启动再连接；`registerWithGateway(gateway)` 只用实时观测到的 Agent 集合注册 `RegisteredBackend`（未连接/无 Agent 返回 false，不污染 Gateway）；`disconnect()/stopRuntime()`。 |

### 2.3 自动化测试（JVM，本地假 Orca 服务端走真实 E2EE v2 帧）

新增/更新测试共 **59 项**（全部通过，0 失败 0 跳过）：

- `OrcaE2eeV2AesGcmTest`（3）：Node 金样 AES-GCM 帧、篡改/重放/方向/kind/跨 session 拒绝、session 协商与双向加解密/计数器共享、无 AES 原语时省略并拒绝。
- `OrcaRpcBinaryFrameTest`（2）：认证后收发二进制帧与 text 共享计数器、坏/篡改二进制帧触发协议错误关闭、未连接 sendBinary 清晰失败。
- `OrcaConnectionManagerTest`（4）：掉线自动重连并重放订阅（句柄存活、后续 unsubscribe）、鉴权拒绝不循环、503 耗尽后停止、close 取消重试并关闭句柄。
- `OrcaRpcClientTest`（13，含新增 2）：原有连接/白名单/错误/订阅/重连测试 + v2 auth `clientCapabilities` 帧校验 + AES-GCM 协商与二进制收发。
- `OrcaE2eeV2Test`（8）、`OrcaMethodAllowlistTest`（4）、`OrcaPairingCodeTest`（6）原有协议测试更新/保留。
- `OrcaRuntimeProfileTest`（3）：启动参数/环境/安全校验；ready JSON 解析与脱敏；恶意/不一致 ready 拒绝。
- `OrcaRuntimeSupervisorTest`（6）：未配置诚实失败；启动→Ready→lease 计数→停止/幂等；意外退出 Failed(recoverable)；超时/非 runtime scope/launch 异常停止进程并失败；artifact 操作委托/progress/失败；与 `RuntimeLifecycleCoordinator` 联合租约/空闲停止。
- `OrcaAccountCenterAdapterTest`（4）：真实形态 AccountsSnapshot 归一化（Codex/Antigravity/OpenCode、planLabel、usage windows/buckets、错误/不可用态、空/未知 provider 忽略、OpenCode Go 默认账号）；假服务端 `accounts.list/accounts.subscribe` 刷新与订阅更新；未实现账户操作明确 NotSupported。
- `OrcaAgentRuntimeAdapterTest`（6）：未连接诚实状态/拒绝；health/agents/能力/listConversations；create/send/cancel/close 的 Node 交叉校验 fingerprint/operation id/fence（固定向量 `7714c301...`（create）、`f0c21c04...`（send）、`5c8e613a...`（cancel）由 Node 脚本独立计算后写入测试）、refusal/超时语义、lease 获取/释放；history fence 回退；订阅事件流翻译（8 个事件）、审批/提问/选项响应与 fingerprint/fence 递增；`OrcaRuntimeBackend` 连接→仅注册已观测 Agent→Gateway ORCA_PRIMARY 路由与未支持 Agent 回退 native。
- `FakeOrcaServer.kt` 支持客户端 cipher 选择、共享计数器二进制加解密、auth `clientCapabilities` 记录/校验。

### 2.4 真实服务端 loopback 联调（Android 仪器测试，实际执行）

环境与步骤：在 `Pixel_8_API37`（Android 17 / API 37，x86_64，`emulator-5554`）应用私有目录重建 POC PRoot（Termux proot 5.1.107.105 同源 + Debian Bookworm x64 OCI 层 + Orca v1.4.315 x64 包，SHA-256 与锁版本沿用 R0/POC），以 `run-as com.movn.mcode` 应用域启动 `orca-ide serve --json --bind 127.0.0.1 --pairing-address 127.0.0.1 --port 6768`；主机侧只通过临时 instrumentation 参数传入 pairing URL，未写入仓库/文档；联调后已删除 `files/poc-r1` 与 `/data/local/tmp/mcode-poc-r1`、卸载独立测试包 `com.movn.mcode.runtime.orca.test`，未卸载/重装/强停 `com.movn.mcode`，应用数据目录保留原状。

| 验证 | 命令（核心） | 结果 |
| --- | --- | --- |
| JVM 单测 | `.\gradlew.bat :runtime:orca:testDebugUnitTest --console=plain` | **59 tests, 0 failed, 0 skipped**（11 个测试类） |
| 模块边界 | `python scripts\verify_v1_module_boundaries.py` | **SUMMARY: 23 passed, 0 failed / RESULT: PASS** |
| 仪器测试 APK 构建 | `.\gradlew.bat :runtime:orca:assembleDebugAndroidTest --console=plain` | BUILD SUCCESSFUL |
| 既有真实服务端客户端测试 | `am instrument ... -e class com.movn.mcode.runtime.orca.OrcaR1LiveClientTest` | **OK (1 test)**（v2 direct+pairing deviceToken、status/accounts/worktree、accounts.subscribe、手动重连与日志脱敏） |
| 真实服务端 AES-GCM + 产品集成 | `am instrument ... -e class com.movn.mcode.runtime.orca.OrcaProductLiveLoopbackTest` | **OK (2 tests)**：① 成功协商 **`aes-256-gcm`**（`connectionInfo.cipher=aes-256-gcm`），`status.get` 成功，`agentSession.agents` 在 auth capabilities 下成功；② `OrcaRuntimeBackend.connect` 真实连接成功，`refreshHealth` 得到 `version=1.4.315`（`detail=protocol=3`），`refreshAgents` 得到 `[CODEX, OPENCODE, ANTIGRAVITY]`，`OrcaAccountCenterAdapter.refresh()` 得到 3 个真实（新 profile 未登录态）Provider 账号快照，`registerWithGateway` 成功并按实测 Agent 路由，`stopRuntime` 干净停止 |
| 现有设备状态保护 | 联调后检查 | 模拟器仅 `emulator-5554`，`com.movn.mcode` 仍安装，原 OpenCode 运行时未受影响；无 Orca POC 进程/文件/测试包残留 |

发现并验证的关键协议事实：真实 1.4.315 服务端上调用 `runtime.clientCapabilities.update` 返回 `client_capabilities_update_unsupported`；能力必须放在 v2 `e2ee_auth` 帧的 `clientCapabilities` 字段（服务端 `hostReadsTokenCapabilities('direct') = true`）。本轮据此实现并通过真实服务端验证。

---

## 3. 产品如何使用（主 Agent 接线所需精确 API）

> 本轮不修改 `MCodeV1App.kt` / `MainActivity` / feature 层。主线应在 R1 未通过期间保持 `RuntimeEngineMode.NATIVE` 或仅显式 feature-gate；Orca 适配器只有在确认可用时才注册。

1. **构造 supervisor（Android 侧提供 PRoot/安装器）**
   ```kotlin
   val backendRef = RuntimeBackendRef(
       id = "orca-local", kind = RuntimeBackendKind.ORCA_LOCAL,
       instanceId = "<per-install-id>", displayName = "Orca",
   )
   val launchSpec = OrcaServerLaunchSpec(
       instanceId = "<per-install-id>",
       userDataPath = "/poc/data", // guest 内应用私有路径
       port = 6768,
   )
   val launcher = ProcessBuilderOrcaLauncher { spec ->
       // 主 Agent 用 MCode 现有 PRoot 启动器/ProcessTree 封装构造 argv/env；
       // 必须包含 --kill-on-exit 等并自行负责 Android 进程树清理验证。
       OrcaProcessSpec(program = prootPath, arguments = prootArgs + OrcaServerCommandBuilder.build(spec).guestArguments,
           environment = env + OrcaServerCommandBuilder.build(spec).environment)
   }
   val supervisor = OrcaRuntimeSupervisor(
       backend = backendRef,
       launcher = launcher,
       launchSpec = launchSpec,
       installedVersion = installedOrcaVersion, // 未安装传 null，则 start 返回 BackendUnavailable
       artifactManager = /* 可选：OrcaArtifactManager 实现 slot 下载/校验/切换/回滚/删数据 */,
   )
   ```
   `ProcessBuilderOrcaLauncher` 只负责 OS 进程、读取 stdout 的 `orca_server_ready`、脱敏日志与 stop；PRoot 绑定、Debian rootfs、应用私有目录、进程树清理仍由主线 Android 运行时层提供，当前**未完成**这些 Android 专属接线与真机验证。

2. **组合后端并连接**
   ```kotlin
   val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
   val orcaBackend = OrcaRuntimeBackend(
       backend = backendRef,
       supervisor = supervisor,
       scope = scope,
       reconnectPolicy = OrcaReconnectPolicy.DEFAULT,
       // 默认 allowlist = OrcaMethodAllowlist.product()
       // 默认 crypto = LazySodiumOrcaCrypto，auth 固定携带 OrcaClientCapabilities.PRODUCT
   )
   // 启动服务端并连接（或使用现有 pairing 直接 connect）
   val result = orcaBackend.startAndConnect(StartReason.USER_ACTION)
   // 或：val result = orcaBackend.connect(pairing, endpointOverride = null, requestTimeoutMillis = 10_000)
   ```
   `connect` 成功后会自然完成 `refreshHealth` / `refreshAgents` / `account.start()`（失败不会伪造 Ready/连接）。
   已启动的 supervisor 也可单独由生命周期层 `start/stop`；`OrcaRuntimeBackend.connect` 也支持外部受监督服务（此时 `refreshHealth` 会在连接活跃时查 `status.get`）。

3. **注册到 `RuntimeGateway`**
   ```kotlin
   if (r1GatePassed && orcaBackend.registerWithGateway(gateway)) {
       gateway.setEngineMode(RuntimeEngineMode.ORCA_PRIMARY) // 仅 R1 通过后
   }
   // 否则保持 NATIVE；Orca 未连接或 Agent 未在宿主注册时 registerWithGateway 返回 false
   ```
   - `registerWithGateway` 只对 `agentSession.agents` 实测返回的 Agent 调用 `supportsAgent` 并写入 `RegisteredBackend.supportedAgents`; 未上报的 Agent 不会错误路由到 Orca（`RuntimeGateway` 回退 native）。
   - `orcaBackend.agent` 是 `AgentRuntimePort`（`OrcaAgentRuntimeAdapter`）；`orcaBackend.account` 是 `AccountCenterPort`（`OrcaAccountCenterAdapter`）；`orcaBackend.connection` 是 `OrcaConnectionManager`。
   - 会话绑定：`createConversation` 生成并返回 `ConversationSummary`（`ConversationRef(backendId, instanceId, nativeSessionId)`）；`observeConversation/sendTurn/cancelTurn/respondTo*/updateSessionOptions/closeConversation` 均通过该 ID 工作。当前 `ConversationId` 格式为 `"orca-local:<nativeSessionId>"`（用于跨组件映射；主线如自有 ConversationId 需要在 App Core 侧建立映射）。
   - AccountCenter：`observeAccounts()` / `observeUsage(provider, accountId)` / `refresh()` 可用；账户添加/删除/切换/登录仍明确 `NotSupported`，主线须隐藏/说明或继续使用原生账号流程。

4. **生命周期与租约**
   - `OrcaRuntimeSupervisor` 已实现 `RuntimeLeaseAware`；主线现有的 `RuntimeLifecycleCoordinator` 获取 lease 时，应同时调用 `supervisor.noteLease(kind, lease.id)`，释放时 `supervisor.noteLeaseReleased(lease.id)`（或由主 Agent 增加组合观察器）。`OrcaAgentRuntimeAdapter` 在 `sendTurn` 接受后自动登记 `AGENT_TURN` lease，在终态 `TurnFinished` / `cancel` / `closeConversation` 释放。
   - `OrcaRuntimeBackend.stopRuntime(reason)` 会先 `disconnect()`（关订阅/停账号流并关 WebSocket），再 `supervisor.stop(reason)`；`disconnect()` 只断 RPC 不断服务端。Android FGS/WakeLock/Doze/低内存回调尚未在模块内实现，主线需把 `RuntimeLifecycleCoordinator` 指令映射到现有服务并调用 `stopRuntime`。

5. **安全与配置边界**
   - 适配器不读取/改写任何 MCode/Orca 配置文件，不写 Orca profile，不复制 token；pairing 只在 `OrcaPairingCode`/`OrcaReadyInfo` 内存对象中，`toString()` 脱敏。
   - `OrcaRuntimeBackend` 默认 `offeredCiphers = null`（沿用 xsalsa 默认兼容），如需 AES-GCM 可显式传 `offeredCiphers = listOf("aes-256-gcm", "xsalsa20-poly1305")`（真实服务端已验证单 offer `aes-256-gcm` 成功；`OrcaRpcClient`/`OrcaRuntimeBackend` 已支持）。
   - 方法白名单默认 `product()`；后续引入附件/terminal/worktree 等需显式扩展白名单并补测试，禁止直接放开桌面管理方法。

---

## 4. R1 门槛状态与结论

| 门槛 | 状态 | 依据 |
| --- | --- | --- |
| G1 启动与可用性 | **未通过（负向）** | 复测约 30.0 s，历史 20–21 s；预算 ≤8 s，>12 s 应回退；无产品级预热/温启动证据 |
| G2 资源与功耗 | **未通过（负向，真机待测）** | 空闲 PSS ≈ 530 MB / RSS ≈ 604 MB，超 ≤350 MB 建议预算；ARM64 真机/前后台/Doze 未测 |
| G3 真实 Agent E2E | **阻塞/未验证** | POC rootfs 无 Agent 本体与真实凭据；服务端只证明了注册表与协议可用，三 Agent 全链路、MCode present/settings/schedule MCP 兼容仍未跑 |
| G4 客户端与协议 | **部分补齐，未关闭** | 已实测：direct pairing + E2EE v2、AES-256-GCM、v2 auth capabilities、自动重连/订阅重放、二进制帧（假服务端）、产品适配器+Gateway；未完成：Relay、legacy/device-key、压缩帧、真实服务端上的重连/二进制终端/真实会话恢复、真实 Agent 流式事件全链路 |
| G5 合规与安全 | **未关闭** | 外联/遥测（`agent-state-rules` 下载尝试、`orcad-telemetry`）、许可证聚合、Keystore 存储配对 token 等仍待做 |

**结论：R1 未通过。** 产品默认 Runtime 必须继续使用经过验证的原生 `LocalRuntimeTarget`/`Codex`/`Antigravity` 适配层；`OrcaRuntimeBackend` 作为**显式 feature-gated 的可选后端**保留，不得静默切换已有会话，也不得把它当作 R1 通过的产品默认路径。

---

## 5. 等价能力替代架构（R1 未通过时的主线方案，映射到现有端口）

若后续仍无法收敛内存/冷启动/三 Agent E2E，按 ADR-0002 采用“原生 Runtime 为主 + 吸收 Orca 语义”的等价架构：

1. **`AgentRuntimePort`**：以现有 `RuntimeRegistry`/`LocalRuntimeTarget`/`CodexTarget`/`AntigravityTarget`/`RemoteRuntimeTarget` 为执行后端，在 `:runtime:agents` 或 app 适配器层实现与 `OrcaAgentRuntimeAdapter` 相同端口契约（health/agents/capabilities/conversation events/approval/question/turn lease）；把本轮验证过的事件翻译原则（durable snapshot→domain events、未确认投递不重试、能力显式声明）移植到原生适配器。
2. **`AccountCenterPort`**：以现有 Codex app-server、Antigravity `agy /usage`、OpenCode Go usage API 为真实源，按 ADR-0004 归一化为 `ProviderAccount`/`UsageSnapshot`；本轮 `OrcaAccountsNormalizer` 可作为融合/对照实现；Codex 多账号隔离可复用现有隔离 home 方案；不引入 Orca server。
3. **`RuntimeSupervisorPort` / `RuntimeLeaseAware`**：用本轮 `OrcaRuntimeSupervisor` 的状态机/lease 模型包装现有 `LocalRuntimeManager`/`LocalRuntimeService`，统一 `RuntimeLifecycleCoordinator` 的租约/FGS/WakeLock/空闲停止；原生运行时无需常驻 4 个 Node 进程，天然规避 G1/G2。
4. **`WorktreePort`/Terminal**：保留现有原生 git 命令与 Android PTY（已在产品重构中验证）；不移植 Orca terminal host。
5. **Orca 可选后端**：`OrcaRuntimeBackend` 保持现状，可在高内存设备/R1 重跑通过后作为可选 `ORCA_LOCAL` 注册；其协议客户端（AES-GCM、重连、订阅重放、能力声明、二进制帧）也可独立用于未来接入其他 Orca 主机，但不应成为 v1.0 默认路径的前置条件。

---

## 6. 诚实限制与后续动作

- 真实服务端联调只覆盖只读/连接/协议/能力/账户快照/网关注册；**未**在真实服务端上执行 `agentSession.create/send/cancel/subscribe` 与真实 Agent 回合；相关适配器逻辑目前由 JVM 假服务端（真实 E2EE 帧）覆盖，其参数/字段依据 Orca v1.4.315 上游源码（`agent-session-wire.ts`、`structured-agent-session-*-params.ts`、`structured-agent-session-mutation.ts`、`mobile-structured-agent-session-*.ts`）实现。
- 真实 `agentSession.subscribe` 事件翻译仅覆盖 turn/message/tool/approval/question 的常见字段；对未知/新版本条目保守忽略，未覆盖 Orca 的全部卡片/队列/子 Agent/contextUsage 语义。
- `respondToQuestion` 只支持单问题/单选项+可选自由文本；多问题返回 `NotSupported`；`respondToApproval` 的 `CANCEL` 映射到 `reject_once`（若宿主选项无对应 intent 则返回 InvalidRequest），需在真实 Agent 上复核语义。
- `OrcaAccountCenterAdapter` 对账号切换/新增/删除/登录仍 `NotSupported`；真实服务端新 profile 返回的 3 个账号是未登录占位态（Codex system default、Antigravity active、OpenCode default），不应被 UI 当成已连接账号；额度字段/重置时间边界仅用真实结构样例测试，未用真实订阅账号验证。
- `OrcaRuntimeSupervisor` + `ProcessBuilderOrcaLauncher` 未接入 Android `LocalRuntimeService`/PRoot 真实启动器，也没有 ARM64 真机、FGS/Doze、低内存、升级回滚和进程树清理实测；真实 PRoot 停止延迟需主 Agent 在 Android 层实现带校验的强制回收。
- 下一轮建议优先级：① 主 Agent 在 app 层完成 PRoot/进程树/Keystore/pairing 与 `OrcaRuntimeBackend` 接线的 feature-gated 原型；② 在真机 ARM64 上复测 PSS/冷启动与安装/停止；③ 安装三 Agent 本体+测试凭据，跑真实 `agentSession.create/send/cancel/subscribe` 与 MCode MCP 桥兼容；④ 再决定 R1 通过或正式切回原生替代架构。
