# 03 · MCode v1.0 总体架构设计

> 状态：**已确认（2026-12-20）**：门控 Orca 优先路线、更多页 10 个卡片、仅浅色/深色/跟随系统主题；由 M1 起按阶段实现与验证。  
> 设计目标：在不牺牲 Android 本地运行能力、稳定性与性能的前提下，建立可独立演进的 **Compose 原生前端 / MCode App Core / Runtime Adapter / Android PRoot 运行环境** 四层架构；让 Orca Server 成为可插拔的候选 Agent 后端，而不是前端或全部业务域的前提。

## 1. 设计原则

1. **本地优先、离线可用**：MCode 不依赖自建后端、VPS、Orca Cloud 或外部电脑即可使用本地 Agent、Bots、交付、日程与终端；需要用户自有 AI 账号的网络调用仅由本机或 Agent 直接发起。
2. **端口隔离后端差异**：UI 只依赖领域模型与用例；Runtime Adapter 把 Orca RPC、OpenCode ACP、Codex app-server、Antigravity CLI 统一为能力驱动的事件与命令。禁止新 UI 直接调用 `OpenCodeEvent` 或 Orca 原始方法名。
3. **单一事实源 + 明确覆盖层**：每个业务概念只有一个写入所有者；缓存与 MCode 体验覆盖层（置顶、手动排序、草稿、交付快照）以稳定 ID 关联，不复制可漂移的权威状态。
4. **渐进式模块化**：从单 `:app` 逐步抽出高内聚边界；每个阶段合并后都能编译、测试、安装、回滚。禁止一次性“大爆炸”重写。
5. **能力声明而非布尔猜测**：每个 Runtime/Provider 返回结构化能力与数据可得性；不支持的入口要么隐藏，要么显示真实原因，不做假功能。
6. **真实数据与显式失败**：额度、套餐、重置时间、Bots、Worktree、后台任务都必须来自真实后端或本地真实执行；失败可见、可重试、可诊断。
7. **安全默认值**：本地服务仅回环、每次安装随机凭证、最小 RPC 方法集、凭据不进日志/普通数据库、危险 Android 能力保持默认关闭与显式授权。
8. **性能是功能**：启动、内存、流式渲染、长会话、后台功耗与存储占用均有预算与回归测试。

## 2. 目标架构

```mermaid
flowchart TB
  subgraph UI["MCode UI 2.0 · :app + :core:designsystem + :feature:*"]
    Shell["App Shell：底部导航（主页/Bots/更多）+ 全局侧边栏 + 预测式返回"]
    Home["主页 / 会话 / 输入与产物"]
    BotsUI["Bots 列表 / 会话 / 记忆 / 自动化"]
    More["更多工具网格（项目/文件/订阅/Agent/终端/Git/已安排/MCP/环境/设置）"]
    AccountsUI["订阅与账号中心"]
  end
  subgraph Core["MCode App Core · 领域与用例（纯 Kotlin 端口）"]
    Ports["AgentRuntimePort · AccountCenterPort · BotRepository · WorktreePort · ArtifactPort · SchedulePort"]
    Projects["会话/项目/置顶/排序/草稿/搜索/交付"]
    BotsCore["Bots 领域：身份/记忆/会话/定时/通知"]
    AccountsCore["账号与订阅领域：账户视图/额度快照/真实性规则"]
    RuntimeGateway["RuntimeGateway：后端路由/绑定/回退策略"]
  end
  subgraph Android["Android 集成层"]
    Life["RuntimeLifecycleService（FGS/租约/WakeLock/空闲停止/恢复）"]
    Alarm["Alarm/Doze/Boot/通知/Deep Link/小组件"]
    Store["Keystore/加密偏好/Room/SQLite/快照文件"]
    Device["PRoot 环境管理/设备存储/ADB/设备控制/语音/唤醒词"]
  end
  subgraph Adapters["Runtime Adapters"]
    OrcaA["OrcaRuntimeAdapter（Kotlin RPC + 服务端监督）"]
    NativeA["NativeAgentAdapter（OpenCode ACP / Codex app-server / Antigravity）"]
    RemoteA["RemoteOpenCodeAdapter"]
  end
  subgraph Linux["Android PRoot Linux（应用私有目录 + 用户授权工作区）"]
    Rootfs["统一 Debian Bookworm rootfs（glibc 2.36，Orca 路线）或现有 Alpine + Debian 双 rootfs（原生路线）"]
    OrcaSrv["Orca Headless Server 1.4.x（候选主后端）"]
    Agents["OpenCode · Codex · Antigravity CLI"]
  end

  UI --> Core
  Core --> Adapters
  Core --> Android
  Android --> Linux
  OrcaA --> OrcaSrv
  NativeA --> Agents
  RemoteA -.网络.-> RemoteOC["用户自有远程 OpenCode Server"]
  OrcaSrv --> Agents
```

### 2.1 分层职责

| 层 | 负责 | 禁止 |
| --- | --- | --- |
| UI 层（Compose） | 渲染 `UiState`、发送用户意图、导航、动画、无障碍、设计系统组件 | 直接访问文件/SharedPreferences/进程/WebSocket/Orca 方法名；包含业务规则 |
| App Core（领域/用例） | 领域模型、状态机、能力判断、数据归属与合并、Bots/账号/日程/交付规则、迁移 | 依赖 Android View 或具体传输实现 |
| Runtime Adapters | 协议编解码、事件翻译、会话/账号/Worktree/模型/限额命令、进程与连接生命周期 | 直接绘制 UI；把后端原始 DTO 泄漏到 UI |
| Android 集成层 | 生命周期服务、Alarm/通知、Keystore、Room、文件快照、PRoot 环境、权限开关 | 决定产品业务语义 |
| PRoot Linux 环境 | 受管理的 rootfs 与 Agent/Orca 进程 | 直接访问应用私有加密偏好（仅通过受控文件桥或认证 socket） |

## 3. Runtime 路线与 Adapter 设计

### 3.1 门控的 Orca 优先混合路线（推荐，[ADR-0002](adr/0002-runtime-strategy.md)）

- **R1 通过后的默认形态**：Orca Headless Server 作为主要 Agent 执行后端，提供 Native Chat 会话、模型/选项、审批/提问、Agent 账号与用量、Worktree/终端等；MCode App Core 在其上提供 Bots、统一账号 UI 规则、交付快照、日程/后台执行、Android 集成与全部 UI。
- **原生 Runtime 保留**：现有 OpenCode ACP、Codex app-server、Antigravity CLI 适配器继续维护并抽象为 `NativeAgentAdapter`；至少承担以下职责：
  1. 用户在设置中选择“原生运行时”时的完整可用路径；
  2. 远程 OpenCode 连接（非 Orca 范围）；
  3. Orca 不满足门槛/设备资源不足/升级回滚时的可用回退；
  4. Android 特定能力所需的本地环境/文件访问/诊断能力。
- **不是自动静默切换**：会话创建时绑定 `backendId` 与 `nativeSessionId`。正在运行的 Orca 会话失败时显示错误与重试，不自动改用原生后端重放提示（会重复执行工具/改动文件）。回退只作用于“新建会话/用户显式切换运行引擎”。旧的原生会话继续由原生适配器打开，不需要迁移历史。
- **R1 失败时**：按 [ADR-0002](adr/0002-runtime-strategy.md) 自动转为“原生 Runtime 为主 + 选择性移植 Orca 设计与协议规则”，UI 与 App Core 设计不变，`OrcaRuntimeAdapter` 不进入默认产品路径。

### 3.2 领域端口（概念契约）

```kotlin
// 领域模型不引用 OpenCode/Orca 原始类型
enum class RuntimeBackend { ORCA_LOCAL, OPENCODE_LOCAL, CODEX_LOCAL, ANTIGRAVITY_LOCAL, OPENCODE_REMOTE }
enum class AgentKind { OPENCODE, CODEX, ANTIGRAVITY }
data class ConversationRef(val backend: RuntimeBackend, val backendInstanceId: String, val nativeSessionId: String)

interface AgentRuntimePort {
    val backend: RuntimeBackend
    val capabilities: AgentRuntimeCapabilities
    fun observeRuntime(): Flow<RuntimeHealth>
    fun observeAgents(): Flow<List<AgentDescriptor>>
    fun observeModels(agent: AgentKind, accountId: String?): Flow<ModelCatalog>
    fun observeConversations(query: ConversationQuery): Flow<ConversationPage>
    fun observeConversation(ref: ConversationRef): Flow<ConversationSnapshot> // 快照 + 流式增量
    suspend fun createConversation(spec: NewConversationSpec): ConversationRef
    suspend fun send(ref: ConversationRef, turn: UserTurn): TurnHandle
    suspend fun respondToApproval(ref: ConversationRef, requestId: String, decision: ApprovalDecision)
    suspend fun respondToQuestion(ref: ConversationRef, requestId: String, answer: QuestionAnswer)
    suspend fun cancel(ref: ConversationRef, turnId: String?)
    suspend fun setOptions(ref: ConversationRef, options: SessionOptionsPatch)
    suspend fun close(ref: ConversationRef)
    // 可选能力由 capabilities 声明：steer/queue、fork、rewind、attachments、subagents、diff、handoff 等
}

interface RuntimeSupervisorPort {
    fun observeState(backend: RuntimeBackend): StateFlow<RuntimeInstallState>
    suspend fun installOrRepair(backend: RuntimeBackend)
    suspend fun update(backend: RuntimeBackend)
    suspend fun rollback(backend: RuntimeBackend)
    suspend fun start(backend: RuntimeBackend, reason: StartReason): Result<RuntimeHealth>
    suspend fun stop(backend: RuntimeBackend, reason: StopReason)
    suspend fun deleteData(backend: RuntimeBackend)
}
```

配套端口：`AccountCenterPort`（见第 5 节）、`BotExecutionPort`（由 App Core 的 Bots 用例调用 `AgentRuntimePort` 实现）、`WorktreePort`（git worktree 列表/创建/切换/删除/diff/状态；Orca 或原生 Git 实现）、`ArtifactPort`、`ScheduleExecutionPort`、`TerminalPort`（Orca terminal RPC 或现有 PTY）。

**能力模型取代布尔猜谜**：`AgentRuntimeCapabilities` 是结构化数据（每项含 `supported` 与可选约束，如 `attachments: SUPPORTED(maxBytes=...)`、`steering: QUEUE_OR_STEER`、`accounts: MULTI_ACCOUNT_ISOLATED/SHARED_LOGIN/SINGLE`、`worktreeIsolation: true`、`models: DYNAMIC_FROM_PROVIDER`）。UI 的按钮/入口由能力驱动，不按 `agent == "codex"` 硬编码，Agent 特例仅出现在明确的产品规则（如 Codex Fast 模式、Antigravity 共享登录提示）中。

### 3.3 `OrcaRuntimeAdapter` 设计要点

**安装与环境（如 R1 通过）**

- 目标 rootfs：Debian Bookworm（glibc 2.36）满足 Orca 服务端 glibc ≥ 2.28。v1 初期在现有 `antigravity-rootfs` 同级的独立 Debian rootfs/Orca 专用目录运行，或评估合并为统一 Debian rootfs；**合并 rootfs 是独立基础设施任务，不在第一阶段强行迁移**，避免破坏 Alpine 上的 OpenCode/Codex。
- Orca 包固定版本（R0 验证版本 `1.4.315`，后续升级须走完整 R1 回归），按 ABI 下载、校验 SHA-256、校验包内关键文件与 ELF 架构、解包到暂存目录后原子切换；保留上一 slot 供回滚；磁盘空间前置检查（压缩包 + 解包 + 旧 slot + 工作数据余量）。
- 在包内与发布物中保留 `LICENSE` 及第三方声明，更新 MCode 的 `THIRD_PARTY_NOTICES.md`/`THIRD_PARTY_LICENSES/` 与法律页面；不使用 Orca 名称/图标作为 MCode 产品或页面品牌。
- 环境变量与目录：
  - `ORCA_USER_DATA_PATH=<app files>/runtime/orca/profile/<instanceId>`（位于 guest 可见的应用私有目录，支持 Unix Socket 与 SQLite）；
  - `HOME=/root`（rootfs 内）、`TMPDIR=/tmp`、`PROOT_TMP_DIR` 指向显式目录（R0 已验证不设置 TMPDIR 会错误使用宿主 `/data/local/tmp`）；
  - `ORCA_INSTANCE_ID` 每安装唯一；`NODE_USE_SYSTEM_CA=0`/CA 配置按 R1 审计结果决定，默认不访问不必要的外部服务；
  - 不启用 `--allow-public`，不启用 Orca Relay/Cloud 登录作为本地运行前提；只绑定 `127.0.0.1`。
- 配对与 RPC 凭证：启动 `orca-ide serve --json --bind 127.0.0.1 --pairing-address 127.0.0.1 --port <runtime-port>`，从保留的 stdout 就绪 JSON 解析 `pairing`；`deviceToken`/配对材料存 Android Keystore 加密偏好，不写普通日志/不落 UI，日志对 `orca://pair?...` 与 token 字段做脱敏。RPC 使用 `runtime` scope 以覆盖所需桌面级方法，但适配器内部仍维护 **方法白名单**（只允许 `status.get`、`agentSession.*`、`nativeChat.*`、`accounts.*`、`worktree.*`、`session.tabs.*`、`terminal.*`、`files.*`、`git.*`、`settings.*` 等经审查的方法；具体清单由 R1 生成并冻结）。
- 客户端连接：Kotlin/OkHttp WebSocket；实现与固定 Orca 版本对应的握手/E2EE 帧（使用 Orca 仓库的协议金样/测试向量做跨语言验证），请求关联、订阅管理、重连退避、`_keepalive`、错误码分类、取消传播。若 R1 发现 E2EE 跨语言成本过高，**不得**通过关闭认证/放宽到公网规避；评估由本机回环受控代理做协议转译（仍只监听 loopback、仍校验 token）作为备选，但需单独 ADR 与安全评审。
- 会话事件：`agentSession.subscribe` / `nativeChat.*` 的快照 + 增量转换为 MCode 领域事件（`TurnStarted`、`TextDelta`、`ToolCallStarted/Updated`、`PlanUpdated`、`SubagentEvent`、`ApprovalRequested`、`QuestionAsked`、`TurnCompleted/Failed/Interrupted` 等）。断线重连后先重取快照再应用增量，去重键为 `(conversationRef, eventSeq/turnId, itemId)`；前端不自行拼接不可信状态。
- Orca 自身 terminal/worker/agent hooks 等进程产生的输出与日志需定位到实例目录，防止污染 MCode 日志；复用 MCode `ProcessTree` 清理能力，停止时先优雅关闭再回收残留。

**生命周期状态机**

```text
NotInstalled → Installing → Stopped → Starting → Ready → Stopping → Stopped
                                  ↘ Failed/Broken（保留原因与日志入口）
Ready → Degraded（PTY daemon 不可用/健康检查失败，服务端可降级或需重启）
任意状态 → Updating → (Ready | 回滚到上一版 Ready)
```

- 触发按需启动：Orca 为主后端时，应用前台可预热（可配置：仅在已安装且内存预算允许时）；首次需要会话/账号/Worktree/终端时若未启动则启动并展示真实启动进度（“正在启动本地运行时…”）。**不允许**在 20 秒冷启动期间伪造“已发送/思考中”。
- 前台运行期间保持；有活动回合/终端/定时任务时由运行时前台服务 + WakeLock 租约保活；所有工作结束并超过空闲宽限期后优雅停止（初始建议 3 分钟，R1 实测后校准；同时尊重用户“保持运行时”开关与电量/低内存状态）。Orca 自带 idle exit 可作为第二道保险。
- 后台回合/登录必须依赖前台服务（`specialUse` 类型说明与现有 `LocalRuntimeService`/`CodexKeepAliveService` 合并或新增 Orca 专用服务，需符合 Android 14+ FGS 政策与 `play` flavor 限制）；网络在后台的 EPERM 风险由现有 Codex 登录经验覆盖。
- 进程被杀/重启恢复：记录实例 PID 身份、端口、启动时间、上次退出码；启动时检查陈旧锁/socket/孤儿进程并清理或复用（优先 Orca 自带的 stale-lock/daemon reattach 能力，但由 MCode 外层确认）。通知用户“任务被系统中断”并给出可恢复入口，不伪装完成。

### 3.4 原生 Runtime 适配器（保留）

- 把现有 `RuntimeRegistry`、`LocalRuntimeTarget`、`CodexTarget`、`AntigravityTarget`、`RemoteRuntimeTarget` 逐步包装进 `NativeAgentAdapter`，把现有 `OpenCodeEvent` 翻译为领域事件；原 UI 与 Repository 在迁移期通过兼容门面继续工作。
- 现有 OpenCode ACP / Codex app-server / Antigravity PTY 实现、安装校验、更新回滚、日志诊断全部保留；不在 UI 重构时重写它们。
- 原生 Runtime 模式下 MCode 使用现有 Alpine + Debian 双 rootfs 与无驻留守护策略；若 Orca 路线通过 R1，是否合并 rootfs 由单独基础设施 ADR 决定（收益是减少一份 rootfs 与重复 Agent 安装，风险是迁移现有用户环境）。

## 4. 模块划分（目标 Gradle 结构，渐进迁移）

```text
:app                         组装根、MainActivity、导航壳、DI 图、旧页面兼容桥
:core:designsystem           MCode 主题 Token/字体/图标/基础组件/动效/预览
:core:model                  纯 Kotlin 领域模型、ID、能力、错误、事件（零 Android 依赖）
:core:common                 Result、Dispatcher、时间、日志脱敏、格式化
:core:database               Room/SQLite：Bots、会话索引、账号缓存、日程、交付索引、迁移表
:core:datastore              加密偏好/Keystore 封装、DataStore 非敏感偏好、旧偏好迁移适配
:runtime:api                 AgentRuntimePort、AccountCenterPort、WorktreePort、RuntimeSupervisorPort、领域事件
:runtime:orca                Orca 安装与生命周期、WebSocket RPC/握手、订阅、协议 DTO、适配器（可独立测试/开关）
:runtime:local               PRoot、rootfs、进程树、终端 PTY、运行时安装器、通用命令执行
:runtime:agents              OpenCode ACP / Codex app-server / Antigravity / 远程 OpenCode 原生适配器
:feature:shell               App Shell、底部导航、侧边栏、搜索、Deep Link 路由
:feature:chat                Home 会话、消息/工具/审批/提问、输入框、模型选择（迁移并拆分现有 chat）
:feature:bots                Bots 列表/编辑/会话/记忆/自动化/通知入口
:feature:more                更多网格、项目、文件与交付库、Agent 管理、Git/Worktree、终端、MCP、已安排、环境、设置入口
:feature:accounts            订阅与账号中心
:feature:workspace           文件浏览器/代码查看器/终端/浏览器（迁移现有 workspace/browser/terminal）
:feature:settings            应用设置/语音/外观/法律（迁移现有 settings 中非 Agent 部分）
:feature:device               Android 设备控制/Agent Display/悬浮 Todo/小组件（保留，低耦合）
```

- **迁移方式**：先建 `:core:designsystem`、`:core:model`、`:runtime:api`，旧代码仍留在 `:app` 并逐步依赖新模块；每迁移一个功能就补对应单元/UI 测试，禁止“先复制一份再删旧代码”造成两套实现。
- 依赖方向严格单向：`feature → core:model + runtime:api + core:*`；`runtime:* → runtime:api + core:model/common`；`app` 负责绑定实现。禁止 feature 之间互相依赖实现；跨功能跳转走导航约定/Deep Link 或领域用例。
- DI 沿用现有手工构造/服务定位风格（应用类中组装）还是引入轻量 DI 框架，实施前以依赖评审决定；不为“架构好看”引入重型框架。Room 若引入，固定与 Kotlin 2.0.21 兼容的版本并加入 schema 导出与迁移测试。
- 旧页面过渡：`AndCodeApp.kt` 的 `NavHost` 在迁移期由 `AppShell` 接管三个根 Tab；尚未迁移的页面通过桥接路由打开，页面内部可先保留旧实现，但入口与返回栈归新壳管理。每个旧入口被替换时同步更新迁移矩阵状态。

## 5. 统一账号与订阅领域设计

### 5.1 领域模型（真实数据驱动）

```kotlin
enum class AccountProvider { CODEX, ANTIGRAVITY, OPENCODE_PROVIDER_UNKNOWN } // OpenCode 内部再按 providerId 细分
enum class AuthState { CONNECTED, SIGNED_OUT, NEEDS_REAUTH, UNKNOWN, ERROR }
enum class AccountSwitchMode { ISOLATED_PARALLEL, SHARED_LOGIN_NEW_SESSIONS, RESTART_REQUIRED, UNAVAILABLE }

data class ProviderAccount(
  val id: String, val providerId: String,           // 如 codex / antigravity / opencode-go / anthropic
  val backendId: String,                              // 账号属于哪个运行后端（orca-local / 本地原生/远程）
  val displayName: String, val accountLabel: String?, // 仅真实返回的邮箱/掩码标识；没有则用用户命名
  val planLabel: String?,                             // 仅后端真实返回时非空，如 codex planType；否则 null
  val authState: AuthState, val authMethod: String?,  // chatgpt-oauth / api-key / oauth...
  val switchMode: AccountSwitchMode, val isActive: Boolean, val canAdd: Boolean, val canRemove: Boolean,
  val lastVerifiedAt: Long?, val issue: AccountIssue?
)

data class UsageWindow(
  val id: String, val label: String,                 // 如“5 小时窗口”“每周窗口”“Gemini · 5h”，来自真实 bucket
  val kind: UsageWindowKind,                         // FIVE_HOUR / WEEKLY / MONTHLY / ROLLING / CUSTOM / UNKNOWN
  val usedPercent: Float?, val remainingPercent: Float?, // 按原始值换算，保留精度；至少一个源字段有效
  val resetsAtEpochSeconds: Long?,                   // 源给绝对重置时间才展示倒计时
  val limitReached: Boolean?, val scopeLabel: String? // 模型组/limitId 等
)

data class UsageSnapshot(
  val providerId: String, val accountId: String?, val fetchedAt: Long,
  val source: UsageSource,                            // CODEX_APP_SERVER / AGY_USAGE / OPENCODE_GO_API / ORCA_ACCOUNTS_RPC
  val groups: List<UsageGroup>,                       // 不同模型组/limitId 不强行合并
  val balance: MoneyBalance?, val status: UsageStatus // OK / NOT_SUPPORTED / NOT_SIGNED_IN / STALE / ERROR
)
```

**真实性规则（[ADR-0004](adr/0004-account-usage-truthfulness.md)）**：

- `planLabel`、`accountLabel`、`balance`、`resetsAtEpochSeconds`、`usedPercent/remainingPercent` 没有真实来源就必须为 `null`；UI 显示“未提供/不支持/需刷新/已过期”，不填充演示值或猜测套餐。
- 不把“已用”和“剩余”互相伪造换算当权威：源返回 `usedPercent` 就显示“已用 X%”，源返回 `remaining`（如 Antigravity `remaining_fraction`）则显示“剩余 X% → 已用 (100−X)%”并记录原始字段/来源；UI 的百分比口径设置只改变呈现，不改变源数据。
- 倒计时只在 `resetsAtEpochSeconds != null` 时显示；本地时钟超过重置时间后不自动“重置为 0%”，而是触发刷新/标为“数据可能已过期，更新时间…”。没有绝对重置时间不显示倒计时。
- 每个快照带 `fetchedAt` 与 `source`，界面显示“更新于 x 分钟前 · 来源”；刷新失败保留带时间戳的旧值并标“刷新失败”或按产品规则转为不可用，不冒充最新。
- 不同模型组/限额桶（Codex `limitId`、Antigravity “Gemini Models”/“Claude and GPT models”、OpenCode Go rolling/weekly/monthly）分别展示，不汇总成不存在的单一额度。

### 5.2 各 Agent/Provider 的真实能力矩阵（设计约束）

| 平台 | 账号与登录 | 套餐/身份 | 额度/用量来源 | 多账号与切换 | UI 必须表达的边界 |
| --- | --- | --- | --- | --- | --- |
| Codex | `codex app-server`：ChatGPT OAuth（浏览器回调）、设备码、API Key；登录态 `account/read` | 仅当 `account/read`/rate-limit 快照真实返回 `planType` 等才展示 | `account/rateLimits/read` + `account/rateLimits/updated`；按 `limitId` 展示 5 小时/周等窗口、`usedPercent`、`resetsAt`、`limitReached`；API Key 账号通常无订阅窗口额度，不伪造 | 建议通过隔离 `CODEX_HOME` 支持多账号并存、每账号独立额度、选择新会话账号；来源可为 Orca `accounts.*`（codex 多账号）或原生实现 | 共享/隔离由能力声明；进行中的会话切换账号是否需要重启由后端返回 |
| Antigravity | 官方 `agy` OAuth（PTY 流程）；token 在 guest `$HOME/.gemini`；Orca 支持保存多个账号但同一时刻仅一个激活登录 | 仅当 CLI/接口返回套餐信息才展示；`/usage` 通常不返回套餐名，默认不写“Google AI Pro” | `agy --output-format json --print /usage`：解析真实 `groups[].buckets[]` 的 `remaining_fraction`、`reset_time`、窗口（5h/weekly 等）；按模型组展示 | **共享登录**：保存多个账号，切换写入当前登录；已运行会话可能保持旧账号直到重启；不支持并行隔离/Pool 额度，不承诺“同时跑两个账号” | 切换前提示“新会话生效；运行中会话可能保持原账号”；不显示伪造的套餐名 |
| OpenCode | OpenCode 自己的 provider 认证：`GET /provider/auth` 返回方法；API Key/OAuth 由 OpenCode 或远程 Server 管理；本地 API key 可同步 `auth.json` | 仅 OpenCode Go 订阅（`opencode-go` provider）已知；其他 Provider 的套餐取决于 Provider，OpenCode 不统一提供 | 使用 OpenCode Go API Key 请求 `https://opencode.ai/inference/go/v1/usage` 解析 rolling/weekly/monthly 百分比与重置时间（现有 `OpenCodeGoUsage`）；Orca 另有需要完整 console Cookie 的 `opencode-go` 来源，若采用需安全存储 Cookie 并提供独立“用量凭据”入口；其他 Provider 无统一额度接口 | 账号即各 Provider 凭据；切换 Provider/账号可能影响当前 OpenCode 进程配置；多套 OpenCode 隔离方案需重启/独立 home，v1 先按 Provider 维度管理而非承诺隔离并行 | 对没有额度接口的 Provider/API Key 账号，明确显示“该服务商未提供额度接口/仅 API Key”，不绘制假进度条；不与 OpenCode Go 订阅额度混为一谈 |
| 通用 API Key 服务商（OpenCode 内） | Provider 认证对话框动态生成字段 | 无统一订阅概念 | 无统一额度；用量可按 token 统计（若有真实返回） | 单凭据切换 | 以“凭据已连接/未连接”呈现，不伪造额度 |

> Orca 账号 RPC（如 `accounts.list`/`accounts.subscribe`）可作为 Codex 多账号、Antigravity 列表与额度的实现来源之一，但必须经 `AccountCenterPort` 归一化、只映射到上述真实字段与限制说明；具体 RPC 字段集在 R1 中冻结，不在 UI 直接消费 Orca DTO。

### 5.3 刷新策略与性能

- 仅在相关页面可见、用户下拉/点刷新、账号切换、登录完成、Agent 回合收到额度更新事件时刷新；前台可见时低频自动刷新（建议 ≥5 分钟可配置，Antigravity 等需要启动 CLI 的探测不得频繁调用），退到后台停止主动轮询，避免耗电与后台网络限制。
- 单次刷新并发去重、超时与取消；局部失败只影响单个 Provider/账号，保留其余数据，不阻塞页面首屏。
- 账号认证材料只在后端（Agent home/Orca 凭据/OAuth store）与 Keystore 中，不进 Room、普通日志或崩溃上报；UI 只读元数据与额度快照。

## 6. Bots 领域设计（MCode 自有）

> [ADR-0005](adr/0005-bots-local-first.md)：Bots 是 MCode App Core 的一等领域，不把 Orca Bots 当作后端依赖（Orca Bots 仅作为产品形态与记忆文件化等实现参考）。执行由 `AgentRuntimePort` 完成；Orca 路线通过时 Bot 会话也是 Orca 会话，但 Bot 的身份/记忆/定时/通知归 MCode 所有，避免两个 Bot 系统与 Orca Cloud 语义冲突。

### 6.1 领域模型

```kotlin
data class Bot(
  val id: String, val name: String, val avatar: BotAvatar, val tagline: String?,
  val agent: AgentKind, val modelSelection: ModelSelection?, // 可为空=跟随账号默认/用户每次选择
  val systemPrompt: String,                          // 角色与职责（可编辑，保存为 bot home 的 SOUL.md）
  val workingDirectory: String,                      // guest 路径，真实工作区；默认用户选择或 /workspace
  val memoryEnabled: Boolean, val pinned: Boolean,
  val createdAt: Long, val updatedAt: Long,
  val lastConversationId: String?, val archived: Boolean = false
)
data class BotConversationMeta(val botId: String, val conversationId: String, val title: String, val pinned: Boolean, val createdAt: Long, val updatedAt: Long)
data class BotMemoryRevision(val id: String, val botId: String, val content: String, val createdAt: Long, val source: BotMemorySource, val parentId: String?)
data class BotSchedule(val id: String, val botId: String, val prompt: String, val cron: String?, val oneTimeAt: Long?, val enabled: Boolean, val nextRunAt: Long?, val lastRunAt: Long?)
```

### 6.2 核心语义与实现

- **独立 Bot 身份**：名称、头像（内置图标+颜色或用户选择的本地图片，复制到应用私有目录）、简介/职责、Agent、模型、系统提示词、工作目录、置顶状态。多个 Bot 可以选同一 Agent/模型，只是配置与会话/记忆隔离。
- **会话**：每个 Bot 拥有独立会话列表；点击 Bot 默认进入其最近会话或创建新会话（记录 `lastConversationId`）；新建会话绑定 `BotConversationMeta` 与 `ConversationRef`。Bot 会话在主页“聊天”历史中以 Bot 标记展示，或在侧边栏单独分组，二者不混淆。
- **上下文组装**：创建/继续 Bot 会话时，MCode 将 `SOUL.md`（系统提示/职责）与当前 `MEMORY.md` 作为系统上下文注入；恢复已有会话时优先复用会话已有上下文，仅当 Bot 定义变更时显式提示“对后续新会话生效”。工作目录是真实的会话 cwd，文件操作/终端/交付都在其中发生。
- **持久化记忆**：
  - Bot 私有目录位于 guest 可访问的 `MCode` 系统目录（如 `/workspace/.mcode/bots/<botId>/`，需加入系统路径排除列表，不投影为用户项目；通过 host 映射读写）：`SOUL.md`、`MEMORY.md`、`meta.json`。
  - `MEMORY.md` 是真实 Markdown 文件；用户可在 Bot 设置 → 记忆 中查看/编辑；提供内置 guest 记忆工具/文件桥，允许 Agent 显式追加/整理记忆，宿主在每次写入时原子保存并在 Room 记录版本历史（`BotMemoryRevision`），支持查看/恢复历史版本。禁止把凭据或整段敏感数据默认写进记忆；提示词明确约束，并在 UI 标注内容会发送给模型。
  - 若 Orca/Agent 会话环境无法访问该 host 目录，则由适配器通过受控附件/上下文注入并在会话结束回收记忆更新；R1 验证路径。
- **定时任务与后台执行**：
  - 复用并扩展现有 `ScheduleModels`/`ScheduleRepository`/`ScheduleExecutionService`：新增 `target = Bot(botId)`（旧 `runtimeId/workspacePath` 数据通过迁移保留），支持一次性/5 段 cron、时区、启用/禁用、立即运行、重试/超时/看门狗、跳过原因与运行记录 `BotScheduleRun`（关联产生/复用的会话）。
  - 触发链：AlarmManager（`SCHEDULE_EXACT_ALARM` 可用时精确；不可用时降级为系统允许的调度并提前通知/记录实际延迟）→ `ScheduleExecutionService`（FGS + WakeLock）→ 确保目标 Runtime 就绪 → 按 Bot 配置创建/继续会话并发送 prompt → 将结果链接到 Bot 会话并记录状态 → 通知（完成/失败/需要审批/提问）。
  - Android 不能保证 OEM 强制停止后的执行；UI 显示真实下次触发/上次结果/跳过原因，不宣称“永远准时”。任务在运行中需要审批时，通知用户并保持会话状态可继续；超时按现有策略终止并标失败/中断。
- **主动通知与后台**：`BotNotifier` 通过统一通知渠道发送完成/失败/等待输入通知；通知带 `botId`/`conversationId` Deep Link 直达 Bot 会话；遵循 `POST_NOTIFICATIONS` 权限与用户按 Bot 或全局的通知开关；不滥用前台服务空转。应用被系统停止时定时任务通过 Alarm 拉起 FGS 执行（遵循 Android 限制）。
- **删除与归档**：删除 Bot 需要二次确认，默认保留会话历史或让用户选择“同时删除会话与记忆”；当前会话运行中要求先停止；删除记忆文件/版本与头像资源；不留下孤儿定时任务。置顶使用持久化字段与拖拽/长按排序。
- **Bots 列表 UI**：按 [04-ui-ux-design-system.md](04-ui-ux-design-system.md) 的“我的 Bots”卡片实现。

## 7. 数据架构、事实源与兼容迁移

### 7.1 事实源矩阵（按运行模式）

| 领域 | Orca 主 Runtime 模式 | 原生 Runtime 模式 | MCode 侧存储 |
| --- | --- | --- | --- |
| 会话/回合/工具/审批/提问/模型选项 | Orca profile（SQLite/文件） | Agent 自身会话 + MCode 消息 JSON 投影 | 只读索引/缓存表（`ConversationIndex`、`ConversationOverlay`），用于快速侧栏/离线展示；刷新以权威端为准 |
| Agent 账号认证与原始额度快照 | 账号后端（Orca 或 Agent home） | Agent home（`/root/.codex`、`/.gemini`、OpenCode `auth.json`）与 Keystore 中应用管理的 Key | 仅缓存非敏感展示快照与可用账户列表（可重建），不存 secret |
| Bots 定义/记忆/会话映射/定时任务 | **MCode App Core**（Bot 执行经 Orca 会话） | **MCode App Core**（Bot 执行经原生会话） | Room 表 + `files/runtime/workspace/.mcode/bots/<id>/` 文件；记忆版本在 Room/文件 |
| 项目/工作区注册、默认工作区、设备绑定 | MCode 管理本地 guest 路径，同步/映射到 Orca project/worktree | MCode 管理 | Room + 原有加密偏好友好迁移 |
| Worktree/Git 状态、终端会话 | Orca（若用 Orca Worktree/Terminal RPC） | 原生 Git/PTY 实现 | 索引缓存；不双写工作树本体 |
| 逐轮文件变更/Turn Artifacts、交付快照 | **MCode**（无论会话来自哪个后端） | **MCode** | `TurnArtifactsRepository`/`ArtifactSnapshotStore` 演进为 Room 索引 + 文件快照 |
| 置顶会话、手动排序、草稿、会话标签 | **MCode 覆盖层** | **MCode 覆盖层** | Room `ConversationOverlay`/`Draft` 以稳定 ID 关联；旧 ID 通过迁移映射 |
| 定时任务（含 Bot 定时） | **MCode 调度器**触发，执行委托 Bot/Agent Runtime | **MCode 调度器** | Room `schedules`/`runs`（由加密偏好 JSON 一次性导入并保留旧数据备份） |
| 应用偏好/Android 权限/语音/外观 | **MCode** | **MCode** | 加密偏好（保留键名）+ 非敏感 DataStore；旧主题/设置迁移 |
| 通知/未读/Inbox | 设备级通知状态 MCode；会话状态来自权威后端 | 同左 | Room 通知映射 + 现有偏好；不伪造完成状态 |

**反双写规则**：MCode 的索引/缓存只由对应 Adapter 的事件/查询结果更新；UI 上的置顶/排序/重命名等若权威端也提供同名字段，只调用权威端能力，不在本地另写一份“重命名”。覆盖层只保存权威端没有的“本设备产品概念”（如 MCode 的手动排序/置顶规则），并在对象删除/归档事件中清理孤儿覆盖记录。若 Orca 自身已有 project groups/置顶，优先使用其能力或明确选择其一，迁移阶段必须写清归属。

### 7.2 迁移策略

1. **Schema 版本化**：新建 `:core:database`，首版 `user_version=1` 同时定义 Room 实体与 migration 表；每次 schema 变更有导出 schema 与迁移测试。
2. **旧数据导入器**（首次启动或升级后一次性、幂等、可重入）：
   - 读取 `SecureSettingsRepository` 既有键（不删除旧值，保留 `migration_v1` 标记与原值副本直到稳定版本）；导入置顶、手动顺序、默认工作区、投影设置、主题映射等。
   - 解析 `opencode-acp-messages.json`、`codex-messages.json`、Antigravity 会话/标题、`TurnArtifacts` 记录、Schedule JSON 等，生成会话索引与覆盖层；保留原文件名与格式可读，旧原生会话继续通过原生适配器直接读取。
   - 会话稳定 ID：`ConversationKey = backend + backendInstanceId + nativeSessionId`，MCode 生成不可变 `conversationId` 映射并在数据库中持久化；旧置顶/手动排序/草稿键从 `sessionId` 转换为映射后的 ID；对未命中映射的旧键保留待重试，不丢弃。
   - 定时任务：导入为 `Schedule v2`，保留旧 ID、运行记录与 `target = runtime(native)`；旧调度器停止重复触发，由新统一调度器接管。
   - 主题映射（已确认仅保留浅色/深色/跟随系统，不提供旧主题可选）：`auto/dynamic → system`，`light → light`，`dark/zinc/midnight/claude/ghostty → dark`。
3. **Room 与加密边界**：Room 不存放 API Key/OAuth token/密码/设备令牌；敏感值继续加密偏好/Keystore；Room 数据库本身位于应用私有存储，不参与系统备份（`allowBackup=false`），敏感字段做最小化。
4. **回滚与降级**：升级前写 `migration-backup.json`（仅非敏感元数据/版本号/指针）与导出旧偏好快照到应用私有目录；迁移失败时停留在可重试界面或回滚到旧代码（旧代码仍能读取未删除的旧数据）。发布前做自动化升级/降级仪器测试。
5. **ID 生命周期**：后端实例重置/重装（例如 Orca 数据目录被清空）会生成新 `backendInstanceId`；旧 `ConversationKey` 不得复用指向新会话。账号/项目/Bot 等 MCode 自有 ID 使用 UUID/ULID。

## 8. 生命周期、后台与性能设计

### 8.1 运行时生命周期与电源

- 统一 `RuntimeLifecycleCoordinator` 汇总“真实工作租约”：进行中的回合、正在流式输出的会话、活跃终端、运行时安装/更新、定时任务执行、登录等待。租约驱动 FGS 通知与 WakeLock/WiFiLock 续期；无租约时按策略停止 Orca 服务并释放锁。
- 退到后台：有活跃回合/登录时保持服务与 WakeLock（沿用 `CodexKeepAliveService` 经验与 `RuntimeWorkTracker`）；仅空闲时尽快释放；屏幕关闭后不运行轮询/额度刷新。
- 低内存/省电模式：监听 `ComponentCallbacks2`/`onTrimMemory` 与省电模式，停止空闲 Orca 服务并释放缓存；如果 Orca 模式内存预算不达标，在设置中提示用户切换原生运行时，而不是冒险 OOM。
- 前台服务类型与商店合规：继续使用 `specialUse` 并声明准确的 subtype；不新增被 `play` flavor 禁止的无用服务/权限；`fdroid` 构建不引入 GMS。
- 启动路径：`Application` 只构造必要对象；首页先呈现，不阻塞在 Orca 安装/启动；重活放后台调度器；Baseline/Startup Profile 覆盖新 UI 首屏与关键点击路径。

### 8.2 性能预算（目标，R1/基准实测后校准）

| 指标 | 目标 | 验证方式 |
| --- | --- | --- |
| App 冷启动到首帧可交互（不含 Orca 启动） | 中端机 p50 ≤ 2.0 s，p95 ≤ 3.0 s；相比 v0.1.6 不回退 | Macrobenchmark StartupTimingMetric + Baseline Profile |
| Orca 就绪（若采用） | 真机冷启动 p50 ≤ 8 s 且首轮交互有明确进度；温启动显著更低；若无法达标则触发路线回退评估 | 插桩/日志计时，R1 固定设备 |
| Orca 空闲占用 | PSS 目标 ≤ 350 MB（R1 实测后经双方校准；以不触发中端 8 GB 设备 LMK/卡顿为准） | `dumpsys meminfo`/`smaps_rollup`、多设备 |
| 聊天滚动/流式帧率 | 长会话（≥500 条、含工具/代码）滚动 jank < 3%，流式输出不导致整屏重组/掉帧；卡片稳定 key | Macrobenchmark + FrameTiming + 人工 profile |
| 会话切换/抽屉打开 | 冷/热切换无明显卡顿（目标 < 1 帧丢帧为主） | 仪器测试/基准与 Trace |
| 内存 | 无长会话泄漏；大工具输出按现有 bound 策略裁剪；快照与图片按需解码/分页 | 内存泄漏回归、长时间会话测试 |
| 包体积 | 不把 Orca/Agent/rootfs 塞进 APK；按需下载并在下载前显示容量 | APK size 检查 + 存储页面测试 |
| 电量 | 空闲无 Agent 工作时不持有 WakeLock；Orca 空闲自动停止；屏幕关闭无轮询 | Battery Historian/电量实测 |

### 8.3 流式 UI 与长会话

- 领域层按会话维护结构化 `ConversationSnapshot`（消息、工具、审批、产物），增量事件带单调序号；UI 层把流式段隔离到各自的稳定 key item，避免整个 `LazyColumn`/屏幕状态读取每个 delta。现有 `ChatScrollState`、Markdown 缓存、`derivedStateOf` 等经验保留并在新 `feature:chat` 中重建测试。
- 工具输出、图片、代码块、Diff 按需解码/分页；超过阈值折叠为“显示全部”；`TurnArtifacts` 计算与 UI 渲染分离。
- Compose 稳定性：`@Immutable`/稳定集合、`remember` 昂贵派生值、`LazyColumn` keys/contentType、避免重组期间创建对象；新增 UI 必须提供 `@Preview` 与组件测试，关键页面有截图/语义测试。

## 9. 安全、隐私与合规架构

- **本地服务边界**：Orca 仅监听 `127.0.0.1`，不传 `--allow-public`，不加入 Orca Relay/Cloud 依赖；随机端口由 MCode 分配并在 stop 后释放；每个安装唯一的设备令牌与实例身份；RPC 方法白名单由 Adapter 强制。
- **凭据与日志**：Android 侧 pairing/token 存 Keystore 加密偏好；日志/崩溃报告/诊断导出统一经过脱敏器（token、Authorization、pairing URL、OAuth code、Cookie）；不记录完整配对链接与 prompt 原文到崩溃上报。Orca 服务端自身日志写入实例目录，诊断页只展示脱敏尾部并支持清理/导出。
- **Orca 凭据封存审计**：Orca 日志明确提示“headless server 用与凭据同目录的密钥封存凭据，任何能读该账户文件/备份者可解封”。MCode 需保持 `allowBackup=false`、应用私有目录权限与设备加密；在文档中如实告知本地 rootfs 内 Agent 凭据的安全边界；评估未来把敏感目录排除出用户可浏览文件树/分享路径（保留显式导出路径）。
- **外联与遥测**：R1 对 Orca 做网络行为审计（启动、空闲、会话、账号、错误上报），关闭非必要下载/遥测；产品的分析/崩溃上报继续保持 opt-in 且文案准确；F-Droid 构建不包含 Firebase。任何新增第三方服务（含 Orca Cloud）都必须更新隐私政策/第三方服务声明并征得用户明示同意，v1.0 默认不接入。
- **权限与沙箱**：PRoot 不是安全沙箱，继续在 README/引导中说明；全文件访问、设备控制 MCP、无障碍、悬浮窗、默认关闭与二次确认保持不变；不接受“为了 Orca 方便”放宽导出组件或绑定 `0.0.0.0`。
- **供应链与许可证**：Orca 服务端包固定版本+SHA-256+关键文件/ELF 校验；保留包内 `LICENSE`、Node LICENSE、第三方 notices，聚合到 MCode `THIRD_PARTY_*`；Android APK 继续无签名密钥/无 `google-services.json`；新增依赖必须记录许可证与体积/性能理由。

## 10. 架构验收标准

1. 任一 Runtime 后端可被关闭/缺失，App Shell、Bots 领域测试、账号中心（真实源不可用时的错误态）、项目/交付/日程核心仍可编译并运行对应降级测试。
2. UI 层不存在对 `io.ktor`/OkHttp/Orca 方法名/OpenCode 原始 DTO/`RuntimeTarget` 的直接依赖（通过架构测试/依赖检查验证）。
3. Orca 路线通过 R1 后：单会话从冷启动（真实进度）→ 发送 → 流式 → 工具/审批 → 取消 → 杀进程恢复的 E2E 通过；失败不重复执行工具；停止后无残留进程/socket；空闲自动停止且不持 WakeLock。
4. 原生路线保留：OpenCode ACP、Codex app-server、Antigravity 全流程回归通过；旧用户数据升级/回滚测试通过。
5. Bots：创建/编辑/删除/置顶/切换、独立会话、记忆版本/回滚、定时执行与通知、后台恢复与失败提示全部真实可用，无演示数据。
6. 账号中心：三平台登录/切换/额度/重置/错误/未知态均有真实接口测试与契约测试；无任何硬编码模拟额度或套餐名。
