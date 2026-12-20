# 03 · MCode v1.0 总体架构设计

> 状态：**已确认（2026-12-20）**；已按 [ADR-0006](adr/0006-native-runtime-only.md) 修订为**原生 Runtime 唯一正式架构**（Orca Runtime 集成路线正式终止、不再推进 R1，相关模块/模型/文档已清理）。更多页 10 个卡片、仅浅色/深色/跟随系统主题保持不变。  
> 设计目标：在不牺牲 Android 本地运行能力、稳定性与性能的前提下，建立可独立演进的 **Compose 原生前端 / MCode App Core / 原生 Runtime 适配器 / Android PRoot 运行环境** 四层架构；所有正式能力由原生三 Agent（OpenCode、Codex、Antigravity）与远程 OpenCode 承载。

## 1. 设计原则

1. **本地优先、离线可用**：MCode 不依赖自建后端、VPS 或外部电脑即可使用本地 Agent、Bots、群聊、交付、日程与终端；需要用户自有 AI 账号的网络调用仅由本机或 Agent 直接发起。
2. **领域与传输隔离**：UI 只依赖领域模型与用例；原生 Runtime 适配器把 OpenCode ACP、Codex app-server、Antigravity CLI/PTY 与远程 OpenCode 统一为能力驱动的操作与领域事件。禁止新 UI 直接泄漏 `OpenCodeEvent` 或后端原始 DTO；不保留没有产品消费者的双 Runtime 实验抽象。
3. **单一事实源 + 明确覆盖层**：每个业务概念只有一个写入所有者；缓存与 MCode 体验覆盖层（置顶、手动排序、草稿、交付快照）以稳定 ID 关联，不复制可漂移的权威状态。
4. **渐进式模块化**：从单 `:app` 逐步抽出高内聚边界；每个阶段合并后都能编译、测试、安装、回滚。禁止一次性“大爆炸”重写。
5. **能力声明而非猜测**：每个 Runtime/Provider 返回结构化能力与数据可得性；不支持的入口要么隐藏，要么显示真实原因，不做假功能。
6. **真实数据与显式失败**：额度、套餐、重置时间、Bots、Worktree、后台任务都必须来自真实后端或本地真实执行；失败可见、可重试、可诊断。
7. **安全默认值**：本地服务仅回环、凭据不进日志/普通数据库、危险 Android 能力保持默认关闭与显式授权。
8. **性能是功能**：启动、内存、流式渲染、长会话、后台功耗与存储占用均有预算与回归测试；Android 进程/服务按真实工作租约按需启停。

## 2. 目标架构

```mermaid
flowchart TB
  subgraph UI["MCode UI 2.0 · :app + :core:designsystem + :feature:*"]
    Shell["App Shell：底部导航（主页/Bots/更多）+ 全局侧边栏 + 预测式返回"]
    Home["主页 / 会话 / 输入与产物"]
    BotsUI["Bots 列表 / 群聊 / 会话 / 记忆 / 自动化"]
    More["更多工具网格（项目/文件/订阅/Agent/终端/Git/已安排/MCP/环境/设置）"]
    AccountsUI["订阅与账号中心"]
  end
  subgraph Core["MCode App Core · 领域与用例（纯 Kotlin 模型）"]
    Models["AgentKind · ConversationId · Bot* · BotGroup* · Account/Usage 模型"]
    Projects["会话/项目/置顶/排序/草稿/搜索/交付"]
    BotsCore["Bots 领域：身份/记忆/会话/群聊/定时/通知"]
    AccountsCore["账号与订阅领域：账户视图/额度快照/真实性规则"]
    Compat["现有 RuntimeRegistry / ChatViewModel / Repository 兼容复用层"]
  end
  subgraph Android["Android 集成层"]
    Life["LocalRuntimeService（FGS/租约/WakeLock）"]
    Alarm["Alarm/Doze/Boot/通知/Deep Link/小组件"]
    Store["Keystore/加密偏好/Room/SQLite/快照文件"]
    Device["PRoot 环境管理/设备存储/ADB/设备控制/语音/唤醒词"]
  end
  subgraph Adapters["原生 Runtime Adapters"]
    LocalA["OpenCode ACP（本地 stdio）"]
    CodexA["Codex app-server（NDJSON JSON-RPC）"]
    AntiA["Antigravity CLI / PTY"]
    RemoteA["Remote OpenCode（V1/V2 REST+SSE）"]
  end
  subgraph Linux["Android PRoot Linux（应用私有目录 + 用户授权工作区）"]
    Rootfs["Alpine 主 rootfs + Debian Bookworm rootfs（Antigravity）"]
    Agents["OpenCode · Codex · Antigravity CLI"]
  end

  UI --> Core
  Core --> Adapters
  Core --> Android
  Android --> Linux
  LocalA --> Agents
  CodexA --> Agents
  AntiA --> Agents
  RemoteA -.网络.-> RemoteOC["用户自有远程 OpenCode Server"]
```

### 2.1 分层职责

| 层 | 负责 | 禁止 |
| --- | --- | --- |
| UI 层（Compose） | 渲染 `UiState`、发送用户意图、导航、动画、无障碍、设计系统组件 | 直接访问文件/SharedPreferences/进程/WebSocket/后端原始 DTO；包含业务规则 |
| App Core（领域/用例） | 领域模型、状态机、能力判断、数据归属与合并、Bots/群聊/账号/日程/交付规则、迁移 | 依赖 Android View 或具体传输实现 |
| Runtime Adapters | 协议编解码、事件翻译、会话/模型/限额命令、进程与连接生命周期 | 直接绘制 UI；把后端原始 DTO 泄漏到 UI |
| Android 集成层 | 生命周期服务、Alarm/通知、Keystore、Room、文件快照、PRoot 环境、权限开关 | 决定产品业务语义 |
| PRoot Linux 环境 | 受管理的 rootfs 与 Agent 进程 | 直接访问应用私有加密偏好（仅通过受控文件桥或认证 socket） |

## 3. 原生 Runtime 与 Adapter 设计

### 3.1 唯一正式运行架构

- **本地 OpenCode**：`LocalOpenCodeAcpRuntime` 通过 `opencode acp`（ACP over stdio）运行，不使用旧文档所述常驻 HTTP `4097` 服务；等价能力由本地进程与 ACP 事件流承载。
- **本地 Codex**：`CodexRuntime` / `CodexJsonRpcClient` 连接官方 `codex app-server`（NDJSON JSON-RPC，共享常驻进程多 thread），沿用现有认证与额度解析。
- **本地 Antigravity**：`AntigravityRuntime` / `AntigravitySandboxLauncher` 在 Debian Bookworm rootfs（`antigravity-rootfs`）中以 PTY 驱动官方 `agy` CLI，沿用自己的认证与 `/usage` 解析。
- **远程 OpenCode**：`RemoteOpenCodeBackend` / `RemoteRuntimeTarget` / `ProtocolDetectingOpenCodeApi` 连接用户自有的局域网/Tailscale/反向代理 OpenCode Server，支持 V1/V2 探测与 REST/SSE。
- **运行时环境**：主环境 Alpine 3.24.1（`files/runtime/environment/rootfs`）与 Antigravity Debian rootfs 并存；`LocalRuntimeManager`/`LocalRuntimeInstaller`/`LocalRuntimeUpdateEngine`/`RuntimeArchive` 负责下载校验 SHA-256、暂存切换、更新与回滚。现有用户 rootfs 路径与 metadata/journal 保持不变。
- **不保留双 Runtime 实验抽象**：无产品消费者的 `:runtime:api`、`:runtime:orca` 及其模型/依赖已按 [ADR-0006](adr/0006-native-runtime-only.md) 移除；后续扩展直接基于真实原生 Runtime 抽象与测试演进，不新增无人使用的端口层。

### 3.2 能力与领域边界

- 能力声明应驱动 UI 入口：结构化能力应覆盖审批、提问、队列/Steer、附件、fork/edit、模型目录、账号切换模式、Worktree、额度等；UI 不按 Agent 名称硬编码猜测。
- 客户消费的领域模型集中在 `:core:model`（`AgentKind`、`ConversationId`、`ModelSelection`、`Bot*`、`BotGroup*` 及通用 Account/Usage 模型），不引用任何传输层 DTO。
- 旧 `RuntimeRegistry`/`RuntimeTarget`/`OpenCodeBackend`/`OpenCodeEvent`/`ChatViewModel`/Repository 在迁移期继续提供真实业务能力；新功能通过领域模型与兼容门面渐进解耦，禁止先复制一套实现再删除旧实现造成双实现漂移。

### 3.3 会话、事件与生命周期

- 会话由对应原生 Runtime/Agent 拥有，MCode 维护不可变 `ConversationId` 映射；运行中不静默切换 Runtime 或重放提示。跨 Runtime 切换通过显式的会话连续性交接完成，旧会话在首次成功发送后按策略清理。
- 事件（流式文本、工具调用/更新、审批、提问、子 Agent、完成/失败/中断）来自真实后端事件并映射到领域层；去重键为 `(conversationId, turnId, itemId)`，前端不自行拼接不可信状态。
- **按需进程与租约**：不在 `Application` 中无条件启动常驻 Agent 进程；安装/更新、活动回合、终端、登录等待、定时任务由现有 `RuntimeWorkTracker`/租约驱动 `LocalRuntimeService`/`CodexKeepAliveService` FGS + WakeLock。空闲超过宽限期后停止可停进程并释放锁；应用切后台、锁屏、Doze 时停止主动轮询。
- **进程清理与恢复**：记录 PID/退出原因，停止时通过 `ProcessTree` 回收子进程，清理陈旧锁/socket/孤儿进程；进程被杀/重启后保留会话历史并提示可恢复入口，不伪造完成。
- **启动与错误透明**：首次安装/启动显示真实阶段与进度，禁止在等待期间伪造“已发送/思考中”；失败显示真实原因与重试/诊断/环境页入口。

### 3.4 性能预算（原生）

| 指标 | 目标 | 验证方式 |
| --- | --- | --- |
| App 冷启动到首帧可交互 | 中端机 p50 ≤ 2.0 s，p95 ≤ 3.0 s；相比 v0.1.6 不回退 | Macrobenchmark StartupTimingMetric + Baseline Profile |
| 本地 Agent 安装/就绪 | 显示真实进度与字节/阶段；失败可重试；不阻塞首屏 | 真实安装/模拟器与日志计时 |
| 聊天滚动/流式帧率 | 长会话（≥500 条、含工具/代码）滚动 jank < 3%，流式输出不导致整屏重组/掉帧；卡片稳定 key | Macrobenchmark + FrameTiming + 人工 profile |
| 会话切换/抽屉打开 | 冷/热切换无明显卡顿（目标以不丢帧为主） | 仪器测试/基准与 Trace |
| 内存与进程 | 无长会话泄漏；大工具输出按现有 bound 策略裁剪；应用空闲不保留无租约的常驻 Agent 进程；无孤儿进程 | 内存泄漏回归、长时间会话、`dumpsys meminfo`/进程检查 |
| 包体积 | 不把 Agent 本体/大型 rootfs 塞进 APK；按需下载并在下载前显示容量 | APK size 检查 + 存储页面测试 |
| 电量 | 空闲无 Agent 工作时不持有 WakeLock；屏幕关闭无轮询；后台执行受租约约束 | Battery Historian/电量实测 |

## 4. 模块划分（当前与目标 Gradle 结构）

当前仓库（真实存在，边界由 `scripts/verify_v1_module_boundaries.py` 校验）：

```text
:app                         应用入口 MainActivity、v1 根导航/接线、旧底层业务与系统集成
:agentdisplay                后台 Agent 显示辅助 APK（Java，嵌入 app assets）
:benchmark                   Baseline Profile 基准模块
:core:model                  纯 Kotlin 领域模型（AgentKind/ConversationId/Bot*/BotGroup*/Account 模型）
:core:common                 纯 Kotlin 通用能力（含 SecretRedactor 通用凭据脱敏）
:core:designsystem           MCode 主题 Token/字体/图标/基础组件/动效
:feature:shell               持久 App Shell、三 Tab、侧边栏、搜索、模型选择器与 Bots/群聊 UI
```

目标演进结构（按需逐步落地，不预先保留无消费者的模块）：

```text
:core:database               Room/SQLite：Bots/群聊、会话索引、账号缓存、日程、交付索引、迁移表
:core:datastore              加密偏好/Keystore 封装、非敏感偏好、旧偏好迁移适配
:runtime:local               PRoot、rootfs、进程树、终端 PTY、运行时安装器、通用命令执行
:runtime:agents              OpenCode ACP / Codex app-server / Antigravity / 远程 OpenCode 原生适配器
:feature:chat                Home 会话、消息/工具/审批/提问、输入框、模型选择
:feature:bots                Bots 列表/编辑/会话/群聊/记忆/自动化/通知入口
:feature:more                更多网格、项目、文件与交付库、Agent 管理、Git/Worktree、终端、MCP、已安排、环境、设置入口
:feature:accounts            订阅与账号中心
:feature:workspace           文件浏览器/代码查看器/终端/浏览器
:feature:settings            应用设置/语音/外观/法律
:feature:device              Android 设备控制/Agent Display/悬浮 Todo/小组件
```

- 依赖方向严格单向：feature 可依赖 `:core:model`、`:core:common`、`:core:designsystem`；`app` 负责绑定与组装；禁止 feature 之间互相依赖实现；跨功能跳转走导航约定/Deep Link 或领域用例。
- 续沿用现有手工构造/服务定位风格（应用类中组装）还是引入轻量 DI 框架，实施前以依赖评审决定；不为“架构好看”引入重型框架。Room 若引入，固定与 Kotlin 2.0.21 兼容的版本并加入 schema 导出与迁移测试。
- 旧页面过渡：`MCodeV1App` 已替换旧 `AndCodeApp`，尚未迁移的旧底层能力保留在 `:app`，每个旧入口被替换时同步更新迁移矩阵状态。

## 5. 统一账号与订阅领域设计

### 5.1 领域模型（真实数据驱动）

```kotlin
enum class AccountProvider { CODEX, ANTIGRAVITY, OPENCODE }
enum class AuthState { CONNECTED, SIGNED_OUT, NEEDS_REAUTH, UNKNOWN, ERROR }
enum class AccountSwitchMode { ISOLATED_PARALLEL, SHARED_LOGIN_NEW_SESSIONS, RESTART_REQUIRED, UNAVAILABLE }

data class ProviderAccount(
  val id: String, val providerId: String,
  val backendId: String,
  val displayName: String, val accountLabel: String?,
  val planLabel: String?,
  val authState: AuthState, val authMethod: String?,
  val switchMode: AccountSwitchMode, val isActive: Boolean, val canAdd: Boolean, val canRemove: Boolean,
  val lastVerifiedAt: Long?, val issue: AccountIssue?
)

data class UsageWindow(
  val id: String, val label: String,
  val kind: UsageWindowKind,
  val usedPercent: Float?, val remainingPercent: Float?,
  val resetsAtEpochSeconds: Long?,
  val limitReached: Boolean?, val scopeLabel: String?
)

data class UsageSnapshot(
  val providerId: String, val accountId: String?, val fetchedAt: Long,
  val source: UsageSource, val groups: List<UsageGroup>,
  val balance: MoneyBalance?, val status: UsageStatus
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
| Codex | `codex app-server`：ChatGPT OAuth（浏览器回调）、设备码、API Key；登录态 `account/read` | 仅当 `account/read`/rate-limit 快照真实返回 `planType` 等才展示 | `account/rateLimits/read` + `account/rateLimits/updated`；按 `limitId` 展示 5 小时/周等窗口、`usedPercent`、`resetsAt`、`limitReached`；API Key 账号通常无订阅窗口额度，不伪造 | 后续如提供多账号，通过隔离 `CODEX_HOME` 原生实现（每账号独立额度，切换新会话账号）；共享/隔离由 `switchMode` 声明 | 共享/隔离由能力声明；进行中的会话切换账号是否需要重启由后端返回 |
| Antigravity | 官方 `agy` OAuth（PTY 流程）；token 在 guest `$HOME/.gemini` | 仅当 CLI/接口返回套餐信息才展示；`/usage` 通常不返回套餐名，默认不写“Google AI Pro” | `agy --output-format json --print /usage`：解析真实 `groups[].buckets[]` 的 `remaining_fraction`、`reset_time`、窗口（5h/weekly 等）；按模型组展示 | **共享登录**：保存多个账号，切换写入当前登录；已运行会话可能保持旧账号直到重启；不支持并行隔离/Pool 额度，不承诺“同时跑两个账号” | 切换前提示“新会话生效；运行中会话可能保持原账号”；不显示伪造的套餐名 |
| OpenCode | OpenCode 自己的 provider 认证：`GET /provider/auth` 返回方法；API Key/OAuth 由 OpenCode 或远程 Server 管理；本地 API key 可同步 `auth.json` | 仅 OpenCode Go 订阅（`opencode-go` provider）已知；其他 Provider 的套餐取决于 Provider，OpenCode 不统一提供 | 使用 OpenCode Go API Key 请求 `https://opencode.ai/inference/go/v1/usage` 解析 rolling/weekly/monthly 百分比与重置时间（现有 `OpenCodeGoUsage`）；其他 Provider 无统一额度接口 | 账号即各 Provider 凭据；切换 Provider/账号可能影响当前 OpenCode 进程配置；v1 按 Provider 维度管理而非承诺隔离并行 | 对没有额度接口的 Provider/API Key 账号，明确显示“该服务商未提供额度接口/仅 API Key”，不绘制假进度条；不与 OpenCode Go 订阅额度混为一谈 |
| 通用 API Key 服务商（OpenCode 内） | Provider 认证对话框动态生成字段 | 无统一订阅概念 | 无统一额度；用量可按 token 统计（若有真实返回） | 单凭据切换 | 以“凭据已连接/未连接”呈现，不伪造额度 |

### 5.3 刷新策略与性能

- 仅在相关页面可见、用户下拉/点刷新、账号切换、登录完成、Agent 回合收到额度更新事件时刷新；前台可见时低频自动刷新（建议 ≥5 分钟可配置，Antigravity 等需要启动 CLI 的探测不得频繁调用），退到后台停止主动轮询，避免耗电与后台网络限制。
- 单次刷新并发去重、超时与取消；局部失败只影响单个 Provider/账号，保留其余数据，不阻塞页面首屏。
- 账号认证材料只在后端（Agent home/OAuth store）与 Keystore 中，不进 Room、普通日志或崩溃上报；UI 只读元数据与额度快照。

## 6. Bots 与群聊领域设计（MCode 自有）

> [ADR-0005](adr/0005-bots-local-first.md)：Bots 与多 Bot 群聊是 MCode App Core 的一等领域，不依赖外部 Bots 后端/云服务。执行由原生 Runtime 适配器完成；Bot 身份、记忆、群聊编排、定时与通知归 MCode 所有。

### 6.1 领域模型

```kotlin
data class Bot(
  val id: String, val name: String, val role: String = "", val avatar: BotAvatar,
  val agent: AgentKind, val modelSelection: ModelSelection?,
  val systemPrompt: String, val workingDirectory: String,
  val memoryEnabled: Boolean, val pinned: Boolean, val sortOrder: Int,
  val lastConversationId: ConversationId?, val archived: Boolean,
  val createdAtMillis: Long, val updatedAtMillis: Long
)
data class BotConversationMeta(val botId: String, val conversationId: ConversationId, val title: String, val runtimeId: String = "", val workspacePath: String = "", ...)
data class BotMemoryRevision(val id: String, val botId: String, val content: String, val source: BotMemorySource, val createdAtMillis: Long, val parentId: String?)
data class BotSchedule(val id: String, val botId: String, val prompt: String, val cron: String?, val oneTimeAtMillis: Long?, val enabled: Boolean)
```

群聊领域模型（`BotGroupModels.kt`）：`BotGroup`、`BotGroupOrchestration`、`BotGroupExecutionMode`、`BotGroupMessage`、`BotGroupMemberSession`、`BotGroupMessageRole`/`Status`、`BotGroupToolSummary`、`BotGroupAttachment`。

### 6.2 核心语义与实现

- **独立 Bot 身份**：名称、头像（内置图标+颜色或用户选择的本地图片，复制到应用私有目录）、职责标签、Agent、模型、系统提示词、工作目录、置顶/排序。多个 Bot 可共用同一 Agent/模型，仅配置、目录、会话、记忆隔离。
- **会话**：每个 Bot 拥有独立会话历史；新会话绑定 Bot 配置与当前 Runtime/Agent，恢复已有会话时显式提示配置变更影响。Bot 会话与普通会话都可在持久 App Shell 的侧边栏/历史中打开，并携带真实 Bot 归属。
- **上下文组装与记忆**：`BotPromptBuilder` 注入 `SOUL.md`/身份/职责/当前 `MEMORY.md`；`files/bots/bots.json` 与备份恢复持久化 Bot、版本历史与会话关联；记忆版本包含来源（用户/Agent 整理/创建/恢复）并支持恢复；写入有大小/路径安全校验，提示注入内容不可信，不在记忆中保存密钥。
- **多 Bot 群聊**：`BotGroupRepository` 原子持久化 `files/bots/groups.json`（备份/损坏恢复/并发锁/重启恢复）；`BotGroupOrchestrator` 支持顺序/并行、@ 提及、广播、自动后续轮次上限、超时/取消/重试与状态持久化；`RuntimeBotGroupTurnExecutor` 按各 Bot 当前 Agent 匹配原生 Runtime 执行真实回合与工具/审批事件；群聊上下文仅作会话附加上下文，不写入任一 Bot 的私有记忆；无交互式 headless 审批时返回 `PENDING_APPROVAL` 供重试，不伪造成完成。
- **定时任务与后台执行**：复用现有 `ScheduleModels`/`ScheduleRepository`/`ScheduleExecutionService`，支持 `target = Bot(botId)`，一次性/5 段 cron、时区、启用/停用、立即运行、重试、超时看门狗、跳过原因、运行历史与开机重排。触发链：AlarmManager（精确闹钟不可用时降级并说明）→ `ScheduleExecutionService`（FGS + WakeLock + 租约）→ 确保目标 Runtime 就绪 → 按 Bot 配置创建/继续会话 → 记录 run 与关联会话 → 通知。Android 不保证 OEM 强制停止后执行，UI 显示真实结果/跳过原因，不宣称“永远准时”。
- **通知与 Deep Link**：完成/失败/等待输入/审批通知携带 `botId`/`conversationId` 直达对应会话；遵循 `POST_NOTIFICATIONS` 权限与用户开关；不滥用前台服务空转。
- **删除与归档**：删除 Bot 需确认，清理记忆/版本/头像/定时任务并处理群成员关系；运行中先停止；会话历史按用户选择保留或删除；无孤儿定时任务。
- **UI**：Bots 列表/编辑/会话/设置/群聊见 [04-ui-ux-design-system.md](04-ui-ux-design-system.md) §6。

## 7. 数据架构、事实源与兼容迁移

### 7.1 事实源矩阵（原生 Runtime 唯一模式）

| 领域 | 权威来源 | MCode 侧存储 |
| --- | --- | --- |
| 会话/回合/工具/审批/提问/模型选项 | 原生 Agent 会话（OpenCode/Codex/Antigravity/远程 OpenCode） | 消息投影/索引缓存（`opencode-acp-messages.json`、`codex-messages.json`、Antigravity 会话文件等），用于快速侧栏/离线展示；以权威端为准 |
| Agent 账号认证与原始额度快照 | Agent home（`/root/.codex`、`/.gemini`、OpenCode `auth.json`）与 Keystore 中应用管理的 Key/连接配置 | 仅缓存非敏感展示快照与可用账户列表（可重建），不存 secret |
| Bots 定义/记忆/群聊/会话映射/定时任务 | **MCode App Core** | Room 表 + `files/bots/` 文件（`bots.json`、`groups.json` 及备份）；记忆版本在 Room/文件，原子写入与损坏恢复 |
| 项目/工作区注册、默认工作区、设备绑定 | **MCode** 管理本地 guest 路径 | Room + 原有加密偏好友好迁移 |
| Worktree/Git 状态、终端会话 | 原生 Git/PTY 实现；Agent 只读/命令能力按声明 | 索引缓存；不双写工作树本体 |
| 逐轮文件变更/Turn Artifacts、交付快照 | **MCode** | `TurnArtifactsRepository`/`ArtifactSnapshotStore` 演进为 Room 索引 + 文件快照 |
| 置顶会话、手动排序、草稿、会话标签 | **MCode 覆盖层** | Room `ConversationOverlay`/`Draft` 以稳定 ID 关联；旧 ID 通过迁移映射 |
| 定时任务（含 Bot 定时） | **MCode 调度器**触发，执行委托原生 Runtime | Room `schedules`/`runs`（由加密偏好 JSON 一次性导入并保留旧数据备份） |
| 应用偏好/Android 权限/语音/外观 | **MCode** | 加密偏好（保留键名）+ 非敏感 DataStore/Room；旧主题/设置迁移 |
| 通知/未读/Inbox | 设备级通知状态 MCode；会话状态来自原生 Agent | Room 通知映射 + 现有偏好；不伪造完成状态 |

**反双写规则**：MCode 的索引/缓存只由对应适配器的事件/查询结果更新；UI 上的置顶/排序/重命名等若权威端也提供同名字段，只调用权威端能力，不在本地另写一份。覆盖层只保存权威端没有的“本设备产品概念”，并在对象删除/归档事件中清理孤儿覆盖记录。

### 7.2 迁移策略

1. **Schema 版本化**：新建 `:core:database` 时首版 `user_version=1` 同时定义 Room 实体与 migration 表；每次 schema 变更有导出 schema 与迁移测试。
2. **旧数据导入器**（首次启动或升级后一次性、幂等、可重入）：
   - 读取 `SecureSettingsRepository` 既有键（不删除旧值，保留 `migration_v1` 标记与原值副本直到稳定版本）；导入置顶、手动顺序、默认工作区、投影设置、主题映射等。
   - 解析 `opencode-acp-messages.json`、`codex-messages.json`、Antigravity 会话/标题、`TurnArtifacts` 记录、Schedule JSON 等，生成会话索引与覆盖层；保留原文件名与格式可读，旧原生会话继续通过原生适配器直接读取。
   - 会话稳定 ID：MCode 生成不可变 `ConversationId` 映射并持久化；旧置顶/手动排序/草稿键从旧 `sessionId` 转换为映射后的 ID；对未命中映射的旧键保留待重试，不丢弃。
   - 定时任务：导入为统一 Schedule v2，保留旧 ID、运行记录与目标；旧调度停止重复触发，由新统一调度器接管。
   - 主题映射（仅保留浅色/深色/跟随系统，不提供旧主题可选）：`auto/dynamic → system`，`light → light`，`dark/zinc/midnight/claude/ghostty → dark`。
3. **Room 与加密边界**：Room 不存放 API Key/OAuth token/密码/设备令牌；敏感值继续加密偏好/Keystore；Room 数据库位于应用私有存储，不参与系统备份（`allowBackup=false`），敏感字段最小化。
4. **回滚与降级**：升级前写 `migration-backup.json`（仅非敏感元数据/版本号/指针）与导出旧偏好快照到应用私有目录；迁移失败时停留在可重试界面或回滚到旧代码（旧代码仍能读取未删除的旧数据）。发布前做自动化升级/降级仪器测试。
5. **ID 生命周期**：账号/项目/Bot 等 MCode 自有 ID 使用 UUID/ULID；会话/运行时实例标识稳定，不复用到新会话；删除/归档按策略清理关联索引。

## 8. Android 生命周期、后台与性能

### 8.1 运行时生命周期与电源

- 统一租约模型（`RuntimeWorkTracker`）汇总“真实工作”：进行中的回合、流式输出的会话、活跃终端、运行时安装/更新、定时任务执行、登录等待。租约驱动 FGS 通知与 WakeLock/WiFiLock 续期；无租约时按策略停止可停进程并释放锁。
- 退到后台：有活跃回合/登录时保持服务与 WakeLock（沿用 `CodexKeepAliveService` 经验）；空闲时尽快释放；屏幕关闭后不运行轮询/额度刷新。
- 低内存/省电模式：监听 `ComponentCallbacks2`/`onTrimMemory` 与省电模式，停止空闲进程并释放缓存；避免占用超预算导致 LMK。
- 前台服务类型与商店合规：继续使用 `specialUse` 并声明准确的 subtype；不新增被 `play` flavor 禁止的无用服务/权限；`fdroid` 构建不引入 GMS。
- 启动路径：`Application` 只构造必要对象；首页先呈现，不阻塞在运行时安装/启动；重活放后台调度器；Baseline/Startup Profile 覆盖新 UI 首屏与关键点击路径。

### 8.2 流式 UI 与长会话

- 领域层按会话维护结构化快照（消息、工具、审批、产物），增量事件带单调序号；UI 层把流式段隔离到各自稳定 key item，避免整个 `LazyColumn`/屏幕状态读取每个 delta。现有 `ChatScrollState`、Markdown 缓存、`derivedStateOf` 等经验保留并在新 `feature:chat` 中重建测试。
- 工具输出、图片、代码块、Diff 按需解码/分页；超过阈值折叠为“显示全部”；`TurnArtifacts` 计算与 UI 渲染分离。
- Compose 稳定性：`@Immutable`/稳定集合、`remember` 昂贵派生值、`LazyColumn` keys/contentType、避免重组期间创建对象；新增 UI 必须提供 `@Preview` 与组件测试，关键页面有截图/语义测试。

## 9. 安全、隐私与合规架构

- **本地服务边界**：任何本机 HTTP/WebSocket 服务默认仅监听 `127.0.0.1`，端口由系统随机分配并在停止后释放；不暴露公网监听选项；本地认证凭据仅用于回环调用。远程 OpenCode 仅由用户显式配置局域网/Tailscale/HTTPS 反代地址。
- **凭据与日志**：Android 侧认证/连接凭据存 Keystore 加密偏好；日志/崩溃报告/诊断导出统一经过 `SecretRedactor` 脱敏（Bearer/Basic、查询参数 token/code、JSON token 字段、键值密钥），不记录完整令牌/prompt 原文到崩溃上报；诊断页只展示脱敏尾部并支持清理/导出。
- **凭据存储审计**：保持 `allowBackup=false`、应用私有目录权限与设备加密；如实告知本地 rootfs 内 Agent 凭据的安全边界；评估把敏感目录排除出用户可浏览文件树/分享路径（保留显式导出路径）。
- **外联与遥测**：产品的分析/崩溃上报保持 opt-in 且文案准确；F-Droid 构建不包含 Firebase；任何新增第三方服务都必须更新隐私政策/第三方服务声明并征得用户明示同意，v1.0 默认不接入。
- **权限与沙箱**：PRoot 不是安全沙箱，继续在 README/引导中说明；全文件访问、设备控制 MCP、无障碍、悬浮窗、默认关闭与二次确认保持不变；不放宽导出组件或绑定非回环地址。
- **供应链与许可证**：新增依赖/下载组件固定版本并校验 SHA-256，遵守各自许可证并入 `THIRD_PARTY_NOTICES.md`/`THIRD_PARTY_LICENSES/` 与法律页面；Android APK 继续无签名密钥/无 `google-services.json`；新增依赖必须记录许可证与体积/性能理由。

## 10. 架构验收标准

1. **原生三 Agent 安装与运行**：本地 OpenCode ACP、Codex app-server、Antigravity CLI/PTY 的安装、更新、回滚、删除、认证、模型目录、流式对话、工具/审批/提问/取消、重启恢复全流程回归通过；失败可诊断、不重复执行工具；停止后无残留进程/socket；空闲无 WakeLock。
2. **远程 OpenCode**：连接用户自有的 V1/V2 OpenCode Server 协议探测、REST/SSE、握手与对话中途本地/远程切换回归通过；凭据加密保存、日志脱敏。
3. **架构边界**：UI 层不存在对 `io.ktor`/OkHttp/后端原始 DTO/`RuntimeTarget` 的直接依赖（通过架构测试/依赖检查验证）；`core:model`/`core:common` 保持纯 JVM；`feature:shell` 不依赖 app 或具体 runtime 实现；边界脚本覆盖剩余真实模块并通过。
4. **Bots 与群聊**：创建/编辑/删除/置顶/排序、独立会话、记忆版本/回滚、定时执行与通知、后台恢复与失败提示、群聊成员/顺序并行/@/广播/轮次/超时/取消/重试全部真实可用，无演示数据。
5. **账号中心**：三平台登录/切换/额度/重置/错误/未知态均有真实接口测试与契约测试；无任何硬编码模拟额度或套餐名；平台差异如实展示。
6. **数据迁移与安全**：v0.1.6 用户数据升级到 v1.0 并可回退，置顶/排序/草稿/日程/交付/会话可达性不丢；Room 不存 secret；`allowBackup=false`；合规/法律/许可测试通过。
7. **交付物与产物**：交付卡片/不可变快照、终端、文件预览、MCP/技能、设置与 Workspace 能力迁移矩阵逐项有可达入口与真实回归结果。

## 11. v4 用户反馈与最终交付补充（2026-12-20，详见 14）

- **工作区边界**：本地工作区/默认工作区/添加工作区只接受手机文件夹（`/sdcard/...` 或 `/storage` 卷，默认 `/sdcard/Download`）；Linux 内部 `/workspace`、`/root` 路径在本地选择器与工作区列表隐藏，默认路径净化回退 Download；远程 OpenCode 工作区仍按远程报告路径展示。
- **Bot 执行权限**：Bot 对话、Bot 群聊回合、Bot 定时任务默认「完全访问」（自动响应权限请求）；Home 普通聊天仍遵循全局权限偏好；Bot 编辑页明确展示默认权限，单个 Bot 计划保留显式始终拒绝/允许覆写；Agent 主动提问不伪造回答，仍诚实等待并可重试。
- **群聊与聊天 UI**：群聊 Composer 复用 `MProgressiveComposer`；移除接收者/广播全部/chips/共享上下文说明；输入 `@` 自动弹出成员列表并插入提及；群聊 Bot 气泡与头像顶部同一基线，标题/元信息/正文统一进气泡；用户气泡紧凑化。
- **尺寸体系**：默认 UI 字号 16→15，收紧 spacing/radii/sizes token、按钮/Composer/反馈/聊天时间线与气泡内边距；保留 48dp 触控目标；同条件实测冷启动与空闲 PSS 未回退（14 §11.4）。
- **Orca Runtime**：已按 ADR-0006 正式终止并清理 `:runtime:api`/`:runtime:orca`、双 Runtime 模型/依赖/R1 文档与验收项；历史研究保留在 Git `6fbab60`；MCode 原生 Runtime 是唯一正式运行架构，Orca 仅作设计参考。

## 12. v5 用户反馈整改补充（2026-12-20，详见 15）

- **手机工作区权限与路径保护**：本地运行时选择默认 `/sdcard/Download` 或手机工作区但缺少 `MANAGE_EXTERNAL_STORAGE` 时，首页显示授权提示；新建 Home 对话/Bot 会话先弹出权限说明并暂存待执行动作，授权通过 `ON_RESUME` 检测并重启本地运行时后自动继续，避免静默创建在内部 `/workspace`。`normalizeGuestCwd(requireDeviceStorage=true)` 对未授权的设备存储路径抛出可操作错误而不是回退 `/workspace`；本地新会话工作区统一 `WorkspaceFolders.sanitizedDefaultWorkspacePath` 净化，Bot 群聊执行器同步净化。
- **会话归属边界**：`BotRepository.conversations` 与 `BotGroupRepository.ownedSessionIds`（当前成员会话映射 + 历史群聊消息 `sessionId`）用于从 `recentSessions`、聊天消息搜索与 Inbox 中排除 Bot/群聊内部运行时会话；历史旧会话 ID 不会因成员映射前进而重新泄漏到侧边栏。
- **Composer 受控选区**：`MProgressiveComposer` 保留 String 重载并新增 `TextFieldValue` 受控重载，群聊 Composer 在 `@` 成员插入后显式设置选区到插入文本末尾，修复光标停留在 `@` 后的问题，同时保留 IME 组合输入能力。
- **群聊滚动与协作提示词**：群聊列表仅在首次进入、用户发送消息或接近底部时自动跟随，用户上滑阅读不被强制拉回；`BotGroupPromptComposer` 在所有回合向模型暴露精确群成员名单（`@成员名`，自身标 `(you)`）并禁止编造/翻译成员名，配合既有 `@` 精确路由与轮次上限实现成员跟进。
- **交付文件类型图标**：移植 `master` `fea57f8` 的 `FileTypeIcon.kt`（`classifyFileType`/`fileTypeVisual`），按文档、PDF、表格、演示、Markdown、文本、代码、数据、配置、归档、图片、音视频、APK、电子书等显示不同图标与语义色；聊天时间线交付/更改卡片、文件附件卡片、交付记录库与文件列表/搜索统一接入。
- **克制动效与性能**：`MCodeMotion` 新增加速度/阻尼 token，`Modifier.mPressScale` 仅通过 `graphicsLayer` 做合成层缩放；按钮、卡片、底部导航、侧边栏/项目筛选、Bots 行、More 卡片、Composer 控件使用弹簧按压/颜色过渡，Shell Tab 使用 `AnimatedContent` 轻滑入淡入，抽屉使用弹簧滑入，群聊成员弹层与聊天“回到底部”按钮使用展开/淡入动画。避免流式消息与长列表逐项动画、模糊和重阴影；按压状态仅对可点击控件收集；根级移除组合期 Launcher 注册改为按需启动系统设置 Intent + 生命周期检查。
