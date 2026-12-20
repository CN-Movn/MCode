# 01 · 基线冻结与现有源码审查

> 审查对象：本地仓库 `CN-Movn/develop/v1.0`，HEAD `fea57f85d5cfc3c801b6f760559336200fa3afd6`（tag `v0.1.6`，2026-12-20）。  
> 对照上游：AndCode `e3c2f9c`（2026-12-20 抓取）；Orca Runtime 集成路线已按 [ADR-0006](adr/0006-native-runtime-only.md) 正式终止，相关研究只保留在 Git 历史（调整前基线 `6fbab60`）中，不再作为当前架构前提。  
> 方法：逐目录阅读 `app/` 源码、构建脚本、manifest、测试与现有文档，并实际执行基线构建/单测（结果见文档 08）。

## 1. 基线事实

| 项目 | 基线值 | 证据 |
| --- | --- | --- |
| 分支 / 提交 | `CN-Movn/develop/v1.0` / `fea57f8` | `git log -1` |
| 版本 | `versionName = "0.1.6"`，`versionCode = 95`，tag `v0.1.6` | `app/build.gradle.kts` |
| 与 v0.1.5 差异 | `v0.1.5`（`148daed`）→ `v0.1.6`：13 个文件、+524/−77；会话级模型/推理强度/Fast 模式持久化（`SessionEffortRepository`、`ChatViewModel`）、文件类型交付图标（`FileTypeIcon`）及测试 | `git diff --stat v0.1.5..HEAD` |
| 包名 / 签名 | `applicationId = "com.movn.mcode"`；namespace 仍为 `com.yugahashimoto.andcode`，源码包名沿用上游 | `app/build.gradle.kts` |
| SDK / ABI | `minSdk 26`，`compileSdk 36`，`targetSdk 35`（`play` flavor 36）；`arm64-v8a`、`x86_64` | `app/build.gradle.kts` |
| 分发 flavor | `github`、`fdroid`、`play`；`fdroid` 排除 Firebase；`play` 剥离受限权限/服务 | `app/build.gradle.kts`、`app/src/play/AndroidManifest.xml` |
| Gradle 模块 | 仅 `:app`、`:agentdisplay`、`:benchmark` 三个模块；主体全部在 `:app` | `settings.gradle.kts` |
| 主源码规模 | 主代码 Kotlin 文件 440 个、约 100,117 行 | 统计 `app/src/main/java/**/*.kt` |
| 测试规模 | 单元测试源文件 318 个（`core` 25、`data` 28、`feature` 137、`runtime` 113、`ui` 9、`compliance` 3、`live` 1 等）；仪器测试源文件 18 个 | 统计 `app/src/test`、`app/src/androidTest` |
| 技术栈 | Kotlin 2.0.21、AGP 8.5.2、Compose BOM 2024.12.01、Material3、Navigation Compose 2.8.5、OkHttp 4.12、kotlinx.serialization 1.7.3、Coroutines 1.9、zxing、security-crypto、Vosk | `app/build.gradle.kts` |
| 私有存储与备份 | `allowBackup="false"`、`fullBackupContent="false"`；凭据/偏好使用 `EncryptedSharedPreferences`（Keystore） | `AndroidManifest.xml`、`SecureSettingsRepository` |
| 本轮基线构建 | `:app:assembleFdroidDebug` 成功，APK 34.6 MB（使用 JDK 17 + Python 3.12，宿主默认 Java 25 不被 Gradle 8.9 支持） | 文档 08 |
| 本轮基线单测 | Windows 宿主：2995 tests completed，78 failed，51 skipped；失败包含明显宿主/模拟环境因素，未逐项归因，不视为稳定基线 | 文档 08 |

**版本口径**：任务说明写“当前版本 v0.1.5”，但仓库已包含 v0.1.6 改动；后续设计与迁移矩阵均以 v0.1.6 为起点，v0.1.6 新增能力全部在迁移清单中保留。

## 2. 当前总体架构

### 2.1 形态

- 单 Activity（`MainActivity`）+ Compose；`ui/AndCodeApp.kt` 约 2,774 行，持有 `NavHost`、`ModalNavigationDrawer`、应用级状态与大部分路由装配。
- 主要页面：
  - 首页/聊天：`feature/chat/ChatHomeScreen.kt` 约 3,000+ 行，顶部标题 + 消息列表 + 底部输入框；没有底部三 Tab 导航。
  - 侧边栏：`ui/AppDrawerContent.kt`（约 703 行）+ `ui/AppDrawerRows.kt`（约 1,076 行）+ `ui/DrawerModel.kt`（约 385 行），项目筛选、置顶、最近/手动排序、拖拽、搜索、归档等。
  - 设置：`feature/settings/SettingsScreenV2.kt`（约 1,200 行）为单页长滚动 + 子路由（`ui/navigation/SettingsNavGraph.kt` 约 596 行）；无“更多”工具网格。
- 主题：`ui/theme/Color.kt` 定义 7 套配色（Dark/Light/Zinc/Midnight/Claude/Ghostty + Dynamic），Material3 映射，主题并非“黑白灰 + 少量强调色”的目标视觉。

### 2.2 Runtime 层（Android 本地优先）

| 能力 | 当前实现位置 | 机制 |
| --- | --- | --- |
| PRoot 运行基础 | `runtime/local/EmbeddedCommandSuite.kt`、`GuestProotCommand.kt` | APK 打包 Termux 派生 PRoot/loader 原生库；`--kill-on-exit --link2symlink -0 -r rootfs -b /dev -b /proc -b /sys`，按需 bind `/workspace` 与设备存储 |
| 本地环境安装/更新/回滚 | `LocalRuntimeManager`、`LocalRuntimeInstaller`、`LocalRuntimeService`、`LocalRuntimeUpdateEngine`、`VerifiedRuntimeDownloader`、`RuntimeArchive` | 主 rootfs 为 Alpine 3.24.1（`files/runtime/environment/rootfs`），另为 Antigravity 准备 Debian Bookworm rootfs（`antigravity-rootfs`，glibc 2.36）；下载校验 SHA-256、暂存切换、原子更新与上一版回滚；前台服务 + WakeLock/WiFiLock 续期 |
| OpenCode（本地） | `LocalOpenCodeAcpRuntime`、`LocalRuntimeProcessLauncher`、`LocalOpenCodeBackend`、`LocalRuntimeTarget` | 当前代码为 **ACP over stdio**（`opencode acp`），不是旧文档所写常驻 HTTP `4097` 服务；历史消息持久化在 `opencode-acp-messages.json` |
| Codex（本地） | `CodexRuntime`、`CodexTarget`、`CodexSandboxLauncher`、`CodexJsonRpcClient`、`CodexItemParser`、`CodexRateLimits`、`CodexReleaseClient` | 官方 `codex app-server` NDJSON JSON-RPC（共享常驻进程多 thread）；内置 `danger-full-access` 关闭 bwrap 内层沙箱，依赖外层 PRoot；ChatGPT 浏览器 OAuth/设备码/API Key；支持 rate limit 解析 |
| Antigravity（本地） | `AntigravityRuntime`、`AntigravityTarget`、`AntigravitySandboxLauncher`、`AntigravityAuthCoordinator`、`AntigravityRateLimits` | Debian rootfs + PTY（`script`/`stty`）驱动官方 `agy`；OAuth 走 CLI TUI；按会话消息存储；`agy --output-format json --print /usage` 解析额度 |
| 远程 OpenCode | `RemoteOpenCodeBackend`、`RemoteRuntimeTarget`、`core/api/OpenCodeV2*`、`ProtocolDetectingOpenCodeApi` | 连接用户自有的局域网/Tailscale/反向代理 OpenCode Server（V1/V2 自动探测，REST/SSE） |
| 端口抽象 | `runtime/RuntimeTarget.kt`、`RuntimeCapabilities.kt`、`RuntimeRegistry.kt`、`OpenCodeBackend.kt` | `RuntimeTarget : OpenCodeBackend`；能力用布尔字段声明；事件模型沿用 `OpenCodeEvent` 词汇。UI 与大量 Repository 直接依赖这组类型 |

补充事实：

- `LocalAgent` 仅注册 `OPEN_CODE`、`ANTIGRAVITY`、`CODEX` 三个本地 Agent（`codex-local`、`antigravity-local`、`local-android`）。仓库仍残留上游 Claude 相关文件/注释（如 `ClaudeMessageStore` 为 Codex/OpenCode 共用），但未注册为可用 Agent；v1.0 不把未注册的残留代码视为现有功能。
- 多 Agent 通过 `RuntimeRegistry` 的附加 target 注册；没有并行编排器、任务 DAG、Agent 角色或 Git Worktree 管理器。
- 文件绑定：`/workspace` 指向应用空间工作目录；用户授予全文件访问时额外 bind `/sdcard`、`/storage`；共享存储受 FUSE 限制（可执行位、符号链接、Git 行为），README 与 `LOCAL_RUNTIME.md` 均建议持久项目放 `/workspace`。

### 2.3 数据与凭据

| 数据 | 当前存储/归属 | 说明 |
| --- | --- | --- |
| 应用偏好 | `EncryptedSharedPreferences`（`SecureSettingsRepository`，约 667 行，检索到 87 个 `KEY_`/序列化键） | 模型/Agent 选择、主题、置顶、手动顺序、自动归档、语音、TTS、安全开关、GitHub 等；无 Room 数据库 |
| 聊天记录 | Agent 自身会话 + 应用侧 JSON/Markdown 投影 | 本地 OpenCode：`opencode-acp-messages.json`；Codex：`codex-messages.json` + `codex-usage/`；Antigravity：按会话文件；远程会话由 OpenCode 持有 |
| 草稿/连续性/偏好片段 | `DraftRepository`、`SessionContinuityRepository`、`SessionEffortRepository`、`SessionTitleStore` 等 JSON/偏好 | v0.1.6 新增会话级模型/effort/fast 持久化 |
| 凭据 | Android Keystore 加密偏好 + guest 内 Agent 自身认证文件（如 `root/.local/share/opencode/auth.json`、`/root/.codex`、`/root/.gemini`） | 远程连接配置加密保存；API Key 可同步进本地 OpenCode auth.json；OAuth token 由 Agent CLI 自己写 rootfs；`allowBackup=false` |
| Turn Artifacts | `data/artifacts/TurnArtifactsRepository`、`ArtifactSnapshotStore`、`PresentBridge` | 交付文件由 guest 的 `present` MCP 写入 pending JSON，宿主读取并保存不可变快照（SHA-256、MIME、大小），事件解释器归属到具体 turn |
| 定时任务 | `data/schedule/ScheduleRepository`、`ScheduleCodec` | 加密偏好内 JSON（`schedules`/`schedule_runs`），含一次性/5 段 cron、运行记录、重试/看门狗/防陈旧；会话执行由 `ScheduleExecutionService` + Alarm/Receiver 驱动 |
| 项目动作/指令/系统提示 | `SystemPromptStore`、`AgentSettingsBridge`、`ProjectActionRunner` 等 | 通过 guest MCP 文件桥往返，宿主校验后执行 |
| 设备控制状态 | `AdbConnectionStore`、`GuestHomeCarryOver` 等 | ADB 端口加密保存，配对密钥保留在 rootfs `/root/.android` |

**关键结论**：v1.0 不能简单替换这些数据层。现有用户数据分散在 87 个加密偏好键、若干 JSON 文件、rootfs 内 Agent 目录和快照目录中；必须提供幂等导入与回滚，保持包名、签名与 rootfs 路径不变。

### 2.4 Android 进程、后台与权限

Manifest 声明的主要系统组件：

- `LocalRuntimeService`（`specialUse` 前台服务）：运行时安装/更新/删除等维护，以及运行中任务的工作租约；`CodexKeepAliveService` 保持 Codex 登录/回合期间联网；`ScheduleExecutionService` 执行定时任务。
- `AndCodeAccessibilityService`、`AndCodeNotificationListenerService`、`floatingTodoOverlay`、`WakeWordService`、语音交互/识别/TTS 服务、桌面小组件、QuickInputActivity。
- 权限包括 `MANAGE_EXTERNAL_STORAGE`（仅 github/fdroid 构建，用于 bind 真实文件夹）、麦克风、相机、`POST_NOTIFICATIONS`、精确闹钟、`SYSTEM_ALERT_WINDOW`、WakeLock 等；`play` flavor 按商店要求剥离受限权限/服务。
- 当前**没有常驻的 Agent 运行时守护进程**：OpenCode ACP 按需启动；Codex app-server 常驻于应用进程生命周期内；Antigravity 按回合/会话启停。后台任务通过 `RuntimeWorkTracker` 租约 + WakeLock 保持，会话结束释放。
- 这对 v1.0 是重要基线：官方已确认仅保留原生 Runtime 的按需进程与租约模型，不引入外部常驻服务端/守护进程拓扑（相关集成路线已按 ADR-0006 终止）。

## 3. 现有功能清单（源码级）

> 迁移去向与回归用例见 [05-feature-migration-matrix.md](05-feature-migration-matrix.md)。下表只陈述基线已经存在的能力及主要代码位置。

### 3.1 会话与聊天

- 多 Runtime 对话、流式输出、Markdown/代码块/复制（`ChatHomeScreen`、`ChatMessageComponents`、`MarkdownLite`、`DisplayMath`）、图片查看与链接（`ChatImageViewer`、`ChatImageLinks`）、代码块复制测试。
- 工具调用时间线与折叠、推理展示、子 Agent 归属（`SubagentCard`、`SubagentsTrack`、`AssistantActivityGroup`、`SubagentPartState`）、后台任务状态。
- 权限审批与异步提问卡片（`QuestionCard`、`AsyncQuestionCard`、`PermissionActionReceiver` 通知动作）、MCP elicitation（`AcpElicitationMapper`、`McpApprovalInstrumentedTest`）。
- 发送行为：排队/打断/steer（`SendBehavior`、`SendBehavior` 偏好、能力位 `forcesQueue`/`supportsSteering`/`abortsBeforeInterrupt`）、队列持久化；中断运行恢复 `InterruptedRun*`。
- 会话管理：置顶、手动排序/拖拽、项目折叠、搜索、重命名/删除/归档、自动归档（陈旧/最大数量）、分叉、编辑消息（OpenCode 能力位）、标题摘要、导出/切换。
- 附件：图片/文件/视频附件（`AttachmentSupport`、`VideoAttachmentHelper`、`ChatAttachmentPreviewIndex`），粘贴图片，附件 size 处理。
- 语音：系统语音识别、连续对话、TTS（Android 引擎 / OpenAI / ElevenLabs，`feature/assistant`）、唤醒词（Vosk，`feature/wakeword`）、语音交互服务、会话内语音输入测试。
- 入口：Deep Link（`ChatDeepLink`）、快捷输入小组件（`QuickInput*`）、助手服务（`AndCodeSessionService`）。
- 状态与错误：连接质量、卡顿诊断（`core/diagnostics`、`StallMessages`）、错误展示、离线队列、轮换草稿保存（`ChatRotationDraftInstrumentedTest`）、Bidi 支持。
- PR 链接卡片/状态（`PullRequestLinkBar`、`PullRequestStatusRepository`、`SessionPullRequestDiscovery`）、Turn 使用量/限额展示（`SessionUsage`、`RateLimitIndicator`）。

### 3.2 侧边栏、项目与会话目录

- 项目筛选：点选顶部项目标签只显示该项目会话；再次点击取消；筛选后新建聊天进入所选项目；默认隐藏裸 `/workspace` 等虚拟项目（`DrawerModel`、README、`DrawerModelTest`）。
- 置顶会话区（独立于 25 条未置顶上限）；最近活跃 / 手动排序两种模式并持久化；手动排序可拖拽右侧手柄、行让位、松手落位，长按菜单支持上移/下移（`AppDrawerRows`、`DrawerGestures`、`DrawerGestureInstrumentedTest`）。
- 聊天搜索、会话内消息搜索（`MessageSearchRepository`、`MessageSearchScreen`）、批量选择/删除/归档、删除失败回显、抽屉边缘手势、项目最近会话折叠、归档页、Inbox（权限/提问/完成/错误聚合）。
- 项目登记：`settings.projectPaths` + `defaultWorkspacePath`；工作区选择/文件夹浏览/导入（`WorkspaceFolders`、`WorkspaceFolderPickerDialog`、`SafWorkspaceImporter`）、默认工作区、新建会话归属。

### 3.3 工作区、文件、终端与浏览器

- 文件浏览/搜索/新建/重命名/删除/复制/分享/定位（`WorkspaceExplorer*`、`DeviceWorkspaceFileActions`、`WorkspaceFileExport`）；本地可编辑代码查看器（`CodeViewerScreen/ViewModel`、语法高亮主题），远程 OpenCode 只读由能力位控制。
- 内嵌终端（`feature/workspace/TerminalScreen`、`TerminalViewModel`、`feature/terminal/*`）：PTY 经 `script` 启动，ANSI 仿真、10,000 行滚动、特殊键、开发服务器端口探测与浏览器跳转（`DevServerDetector`、`DevServerTracker`）、进程树清理；没有完整全屏 TUI（vim/htop）支持。
- 访客浏览器/预览（`feature/browser/*`、`GuestBrowserScreen`、`PreviewUrls`、`StaticAssetInterceptor`）：WebView，受控本地 URL/开发端口，可选 Agent 控制开关（默认关闭）。
- Git 只读辅助：`WorkspaceGit` 解析 status/diff/numstat/info；分支/提交/推拉/Worktree 管理不是现有完整功能，主要依赖 Agent 或终端完成。
- 工作区顶部工具栏、标签管理（`WorkspaceTabManager`）、终端命令入口（项目动作可向终端注入命令，带一次性消费保护）。

### 3.4 产物交付与 Turn Artifacts

- `TurnArtifactEventInterpreter`（约 889 行）与 `TurnArtifactsRepository`：从工具事件/文件变更聚合每轮修改文件（新增/修改/删除、增删行数、patch），关联到具体 turn；对 `completedAt` 缺失场景有 v0.1.5 修复。
- 交付卡片（`TurnArtifactsCards`）：`present` 工具生成的 DeliveredFile 文件快照与产物卡片；v0.1.6 加入文件类型图标（`FileTypeIcon`）。
- 文件预览、保存、分享、定位；图片/PDF/文本等预览与不可变快照（`ArtifactSnapshotStore`）。
- 快照位于应用私有存储，能在工作区后续变化后保留原始交付内容。

### 3.5 MCP、Skills、指令与扩展

- MCP 注册/修复/工具调用：OpenCode（`opencode.json`）、Antigravity（`mcp_config.json`）、Codex（`codex mcp list/add/remove`，`config/mcpServer/reload`）；`McpScreen/ViewModel`、`AgentMcpConfig`、`BuiltInMcpOptInCatalog`。
- 内置 guest MCP 文件桥：`andcode-schedule-mcp`（定时任务 CRUD/立即执行）、`andcode-settings-mcp`（应用设置读取/写入白名单，自扩权项只读）、`present`（交付快照）、Android 设备控制 MCP（默认关闭）、浏览器/显示辅助。
- Skills：OpenCode skills/命令发现（`OpenCodeSkill`、斜杠命令注册）；未形成跨 Agent 统一 Skills 管理/市场。
- 系统提示预设（`SystemPromptStore`、`SystemPromptPresets`）、共享 Agent 指令（`agentInstructions` + `and-code-agent-context.md`）、项目动作（`.and-code/actions.json` 全局/项目级，`ProjectActionRunner`、`ProjectActionsSettingsScreen`）。
- 自定义 Provider（`CustomProviderStore`、`CustomProviderModelFetcher`）与 OpenCode 配置。

### 3.6 定时任务与后台

- `feature/schedule` + `data/schedule`：一次性/5 段 cron、启停、立即运行、执行记录（PENDING/RUNNING/COMPLETED/FAILED/SKIPPED）、重试策略（`ScheduleRetryPolicy`）、超时看门狗（`ScheduleRunWatchdog`）、启动失败分类（`ScheduleStartFailure`）、重启后重排闹钟、陈旧运行标记（`reconcileStaleRuns`）。
- `ScheduleExecutionService` 前台服务执行、`ScheduleAlarmReceiver` 触发；`ScheduleBridge` 仅应用前台或持有运行租约时轮询 guest MCP 请求（防止空转耗电）。
- 通知：任务完成/错误/权限/提问/卡顿、带动作的权限通知（`RuntimeNotificationHelper`、`PermissionActionReceiver`）。

### 3.7 账号认证与用量（现状）

| Agent / Provider | 登录方式（现状） | 真实用量/额度来源（现状） | 多账号 |
| --- | --- | --- | --- |
| OpenCode（含其 Providers） | 由 OpenCode `GET /provider/auth` 返回认证方法；API Key `PUT /auth/{providerID}` 或 OAuth 流程；本地 API Key 可同步 `auth.json`；远程 OpenCode 凭据留在远端 | `OpenCodeGoUsage` 用 OpenCode Go API Key 请求 `https://opencode.ai/inference/go/v1/usage`，解析 rolling/weekly/monthly 已用百分比与重置时间（`RateLimitIndicator` 展示）；其他 OpenCode provider 无统一额度接口时目标返回 null | 无多账号切换；单套 Provider 凭据 |
| Codex | `codex app-server`：ChatGPT 浏览器 OAuth（localhost:1455 回调，需 `CodexKeepAliveService` 保证浏览器前台时网络可用）、API Key（`codex login --with-api-key`）；provider 对话框复用；登录等待跟踪 `CodexLoginTracker` | `account/rateLimits/read` 与 `account/rateLimits/updated` 通知，解析 `rateLimitsByLimitId` 或多组 primary/secondary 窗口（5 小时/周），`usedPercent`、`resetsAt`；`CodexUsageStore` 本地 token/缓存统计 | 无多账号；仅当前登录账号；不管理重置 credits |
| Antigravity | 官方 `agy` CLI 无参首启，PTY 捕获 OAuth URL，浏览器登录后回填 code；token 写 guest `/root/.gemini/antigravity-cli/antigravity-oauth-token` | `agy --output-format json --print /usage`；解析 `groups[].buckets[]` 的 `remaining_fraction` 转为已用百分比，按 5h/weekly 与模型组（如 Gemini/Claude and GPT）解析 `reset_time` | 无多账号保存/切换；登出删除 guest token 文件 |
| GitHub（辅助） | OAuth Device Flow（`GitHubAuthRepository`，可配置 client id；也可无 OAuth 使用） | 仅 PR 状态查询，无订阅额度 | 单账号 |

**现状缺口**：没有统一账号中心、没有多账号添加/切换、没有跨 Agent 的套餐/连接/重置倒计时聚合 UI；额度数据模型 `SubscriptionRateLimit` 只有 `groups`/`updatedAtMs`，没有“数据来源、认证方式、可获得字段、错误状态、套餐标识（仅真实返回时）、刷新状态”等账户语义；额度展示主要是聊天输入框附近的小指示器，而不是核心管理页面。

### 3.8 Android 扩展能力

- Android 设备控制 MCP（`feature/androidcontrol`，默认关闭，需 ADB 无线调试/无障碍/通知监听等）：屏幕截图、UI 树、打开 App、通知、ADB 连接/配对；`android-screenshot`/`android-vision`/`android-app`/`android-instrument` 脚本。
- Agent Display 辅助 APK（`:agentdisplay`）：后台/悬浮显示 Agent 界面与截图（`feature/androidcontrol/agentdisplay`）。
- 语音输入、TTS、唤醒词、助手角色、桌面小组件与快捷输入、悬浮 Todo（`feature/todooverlay`，需悬浮窗权限，默认关闭）。
- 法律/隐私/第三方声明界面与合规测试（`feature/settings/Legal*`、`app/src/test/.../compliance`、`THIRD_PARTY_*`）。

## 4. 与 v1.0 目标的差距

| 目标 | 基线状态 | 差距性质 |
| --- | --- | --- |
| ChatGPT Mobile 风格三 Tab + 侧边栏 | 无底部导航；聊天页承载几乎所有入口；设置单页长滚动；Mist Glass 多主题 | 前端信息架构与设计系统级重构 |
| Bots（Dots 形态） | **完全不存在**（`rg -i "\bbots?\b"` 在 `app/src/main` 无命中） | 全新领域、存储、调度、UI |
| 统一账号与订阅中心 | 仅单账号登录 + 零散限额指示器；无账户资料/切换/重置时间汇总 | 新领域 + 多后端适配 + 真实性约束 |
| Git / Worktree 管理 | 仅工作区 Git 只读解析、PR 状态卡片；无 Worktree 列表/创建/切换/删除，无提交/推送 UI | 新能力，基于原生 Git/Worktree 实现 |
| 多 Agent 并行/任务调度 | 单会话手动切换 Agent；无并行编排、无角色/DAG/Handoff 调度 | 新能力 |
| 项目/文件/交付/工具集中管理 | 能力散落在抽屉、工作区、设置与聊天卡片中 | 重组入口 + 交付库聚合 |
| Skills / Plugins | 仅 MCP 与 OpenCode 技能/命令发现 | 统一管理与能力声明 |
| 模块化架构 | 单 `:app` 巨型文件；Runtime 接口绑定 OpenCode 词汇；UI、业务、传输、存储高度耦合 | 渐进模块化，禁止一次性大爆炸重写 |
| 性能与回归基线 | 有 318 个单测源文件、18 个仪器测试、Baseline/Startup Profile 工程；Windows 单测基线未净 | 先建立 Linux CI 净基线，再重构 |

## 5. 审查发现的结构性问题（v1.0 必须处理）

1. **巨型 Composable 与状态耦合**：`AndCodeApp.kt`、`ChatHomeScreen.kt`、`SettingsScreenV2.kt`、`AppDrawerRows.kt` 均为千行级文件；流式输出时屏幕级状态变化容易导致大范围重组，新 UI 必须按状态持有者与稳定 key 拆层，并保留/扩展性能测试。
2. **Runtime 抽象泄漏**：`RuntimeTarget` 继承 `OpenCodeBackend`，事件与消息模型以 OpenCode 命名；添加多后端、账号、Worktree、事件流会被迫修改 UI 与 Repository。v1 需要能力驱动的独立端口和领域事件模型，现有适配器可用包装层过渡。
3. **文档与代码漂移**：仓库根 `docs/LOCAL_RUNTIME.md` 仍描述常驻 `opencode serve --port 4097` 与早期更新流程；`docs/ACP.md` 仍把“添加 ACP RuntimeTarget、自定义 ACP Agent 配置”列为下一步；实际 `LocalOpenCodeAcpRuntime` 已使用 `opencode acp` 且本地安装以 GitHub 官方 musl release 为准。`docs/CODEX.md`、`docs/ANTIGRAVITY.md` 也有“待实机验证”项。v1 文档必须标注适用版本并以源码为准，避免后续会话误判。
4. **代码继承残留**：本地包内保留 Claude 命名文件与注释，但 `LocalAgent` 不注册 Claude；v1.0 不把未注册残留视为现有功能，Agent 范围保持 OpenCode/Codex/Antigravity 三个已实测可用的原生 Agent，不新增“菜单有、功能无”的入口。
5. **偏好膨胀与无数据库**：单一 `SecureSettingsRepository` 承载 87 个键并继续增长；Bots、账号快照、交付库、Worktree 索引、迁移版本需要结构化持久化。引入 Room/SQLite 时必须保留加密偏好中的密钥职责（敏感凭据仍用 Keystore/加密存储），不要把密钥迁入普通数据库。
6. **常驻服务拓扑已否决**：当前电量/生命周期策略围绕“按需进程 + 工作租约”设计；外部常驻服务端/监督进程拓扑已被评估并正式终止（ADR-0006）。v1 继续把 Runtime 生命周期作为一等设计，通过租约、前台服务与 WakeLock 控制后台工作，不在 `AndCodeApplication` 里简单 `startProcess`。
7. **上游基线差异**：AndCode 上游在 2026-12-20 已到 `e3c2f9c`（含更多后续提交与文档修复），MCode 是独立衍生分支，不能整包合并上游；代码复用需按文件核对许可证与 MCode 包名/权限/flavor 差异。

## 6. 不可回退约束（从基线与发布形态提取）

- 保持 `applicationId = com.movn.mcode`、发布签名路径、`versionCode` 单调递增；保留 `github`/`fdroid`/`play` 三个 flavor 及其 Firebase/权限差异（F-Droid 不引入 GMS/Firebase）。
- `minSdk 26`、ABI `arm64-v8a` + `x86_64`；不新增未评估的 ABI 依赖；不把大型运行时二进制/Agent 本体直接塞进 APK（延续按需下载 + 校验 + 许可证声明模式）。
- 不破坏现有用户数据：加密偏好键名、rootfs 相对路径（`files/runtime/environment/rootfs`、`antigravity-rootfs`、`workspace`、`opencode-acp-messages.json`、`codex-*`、快照与定时任务等）在迁移期保持可读；`allowBackup=false` 必须保留。
- 所有第三方代码/二进制遵守许可证并更新 `THIRD_PARTY_NOTICES.md`、`THIRD_PARTY_LICENSES/` 与法律文档；不使用外部产品品牌标识作为 MCode 产品标识。
- 不降低现有安全默认值：全权限模式、设备控制 MCP、访客浏览器 Agent 控制、悬浮窗、无障碍等保持默认关闭/显式授权；本地服务只绑定回环地址；日志不输出令牌/授权码/配对口令。
- 不把演示/模拟数据带入产品构建；真实接口不提供的数据显示“未提供/不支持”，不得伪造额度、套餐、重置时间或成功状态。
