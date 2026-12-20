# 09 · v1.0 产品重构记录（推翻预览壳层、重建正式产品）

> 日期：2026-12-20（本机时区）；分支：`CN-Movn/develop/v1.0`；基线：`662576a` / `723f3c9` 之上的本轮重构。
> 本文记录本轮“从预览壳层到真实产品”的架构决定、旧 UI 清理范围、功能实现位置与实测证据。**未验证项与外部阻塞单独列在 §5，不将未完成内容标记为通过。**

## 1. 问题核实（重构前实际代码）

- `MainActivity` 仍直接调用 `AndCodeApp(...)` 启动旧版 NavHost；新版 Shell 只是 `ROUTE_V1_SHELL` 的 debug/设置页预览入口。
- `V1PreviewRoute.kt` 中 `bots = emptyList()`、`onCreateBot = null`、`onOpenVoiceInput = null`，`V1ShellActions` 的 Bot 回调默认是空 lambda；Bots 页面仅有空态 UI。
- More 10 卡中 `FILES`、`SUBSCRIPTIONS`、`GIT` 被 `ENABLED_MORE_DESTINATIONS` 禁用并显示“后续里程碑接入”；其余 7 卡点击后跳到旧版页面（`ROUTE_WORKSPACES`、`ROUTE_SETTINGS_AGENTS`、旧终端、`ROUTE_SCHEDULES` 等）。
- 主页 Agent/Model chip `onClick = null`，无法选择；主页顶部常驻 M1 预览横幅；共享 `mcode_v1_shell_preview` 保存置顶。
- 旧版 `ChatViewModel`、`SettingsViewModel`、`WorkspaceViewModel` 等业务逻辑是真实实现，但 UI 层为 2800+ 行 `AndCodeApp`、3000+ 行 `ChatHomeScreen`、1000+ 行设置/工作区/抽屉页面，且大量使用旧 `AndCodeTheme`/`LocalThemeColors`。

## 2. 架构修正

### 2.1 唯一新 UI 根入口

- `MainActivity` 现在只调用 `com.movn.mcode.v1.MCodeV1App(...)`；移除 `AndCodeApp`、`V1PreviewRoute`、debug 直达 extra 与设置页“M1 预览”入口。
- `MCodeV1App` 是新的唯一 NavHost：
  - 根：`v1/home`（三 Tab 壳层：主页 / Bots / 更多，全局侧边栏、搜索覆盖层）。
  - 对话：`v1/chat`（新 `V1ChatRoute`，同时用于普通会话与 Bot 会话）。
  - Bot：`v1/bots/edit`（创建/编辑、记忆版本、定时任务、会话历史）。
  - 更多 10 个真实目的地：`projects`、`files`、`subscriptions`、`agents`、`terminal`、`git`、`environment`、`mcp`、`schedules`、`settings`，全部为新的 MCodeTheme 页面，不再跳转旧版 UI。
- `MCodeTheme` 为根主题：仅浅色/深色/跟随系统（旧主题键经 `mcodeDarkThemeForLegacyPreference` 映射），字体大小来自真实偏好。
- 通知深链：`MainActivity` 读取 `EXTRA_TARGET_SESSION_ID`/`EXTRA_RUNTIME_ID` 交给新根，在对应运行时的 ChatViewModel 就绪后打开新会话页面。

### 2.2 旧版 UI 清理

已删除旧版 Compose UI/导航/主题/抽屉/旧页面及旧 UI 测试（共 149 个文件：101 个主源码文件 + 18 个 instrumentation 测试 + 30 个旧 UI 单元测试），包括：

- `ui/AndCodeApp.kt`、`ui/V1PreviewRoute.kt`、`ui/AppDrawer*.kt`、`ui/DrawerModel.kt`、`ui/DrawerRemovals.kt`、`ui/navigation/*`、`ui/theme/*`、`ui/components/*`。
- 旧版 `feature/**` 页面与对话框：`ChatHomeScreen` 及聊天旧组件、`SettingsScreenV2` 及各设置子页、`WorkspacesScreen`/`WorkspaceExplorerScreen`/`TerminalScreen`/`CodeViewerScreen`、`Schedule*Screen`、`McpScreen`、`UsageScreen`、`ArchiveScreen`、`InboxScreen`、`MessageSearchScreen`、`OnboardingChoiceScreen`/`AndroidSetupScreen` 等。
- 删除旧版 UI 专用的 18 个 `app/src/androidTest` 与 30 个 `app/src/test` 页面/旧组件测试；同步保留/抽取纯业务符号（如 `ChatSubagentModels.kt`、`ChatImageSupport.kt`、`ChatUiSupport.kt`、`TerminalLayoutSupport.kt`、`V1RecentSessions.kt`），使剩余业务层与旧单测继续编译。新增 `V1ProductSmokeTest` 覆盖正式根 UI。
- 旧系统服务（通知/权限、调度 FGS、本地 Runtime 服务、语音/输入服务等）保留业务实现；语音助手浮层改用 `MCodeTheme` 与 `FontFamily.Monospace`。详见 §5 的剩余系统界面说明。

### 2.3 真实业务能力接线（保留并复用旧版经过验证的底层）

- **Runtime / Agent**：复用 `RuntimeRegistry`、`RuntimeTarget`、本地 OpenCode ACP、Codex app-server、Antigravity ACP/CLI、远程 OpenCode；新 UI 的 Agent 切换、模型/推理/fast mode、连接状态、安装/环境控制全部来自真实 `RuntimeState`、`RuntimeCatalogState`、`LocalRuntimeManager`、`LocalRuntimeInstall*` 和控制器状态。
- **对话**：`ChatViewModel` 继续负责真实会话/流式事件/工具/审批/提问/模型选择/草稿/附件；新 `V1ChatRoute` 通过它发送、停止、回答审批/提问、加载历史、切换模型/推理/Agent/工作区、附件导入。`ChatViewModel` 新增 `setBotContextProvider`：在发送给 Runtime 的 prompt 前注入隐藏的 Bot 身份/指令/长期记忆块，并在乐观气泡与历史 `toUiMessage`/流式回显中剥离，避免 UI 显示上下文块。
- **Bots（核心新功能）**：
  - `core:model.BotModels` 扩展角色、身份、模型/provider、最近会话等字段；`BotRepository`（`files/bots/bots.json`，临时文件 + 原子替换写入）持久化 Bot、记忆及版本历史、会话关联。
  - `V1BotEditorRoute`：真实创建/编辑（名称、角色、标签、头像预设、Agent/运行时、模型/推理/fast mode、工作目录、System Prompt、记忆开关）、记忆编辑 + 版本恢复、置顶/归档/删除（同时清理 Bot 定时任务）、Bot 会话历史打开、Bot 定时任务列表/新建/启停/立即运行/删除/精确闹钟权限提示。
  - Bot 交互对话：根路由解析 Bot 当前 Agent 对应运行时，恢复最近会话（或新建会话并应用 Bot 模型配置），把会话 ID 关联回 Bot；支持新建会话、历史恢复。
  - Bot 后台任务：统一 `Schedule` 新增 `botId`；`ScheduleExecutionService` 在执行时按 Bot 当前 Agent 解析运行时，注入 `BotPromptBuilder` 的完整身份/指令/记忆，使用 Bot 的工作目录和模型选择，链接运行会话回 Bot，并复用现有 AlarmManager + Foreground Service + RuntimeWorkTracker + 通知/恢复/看门狗链路。
- **更多 10 卡**：
  - Projects：真实运行时/工作区/默认工作区/文件夹选择器/移除/打开对话·文件·终端·Git。
  - Files：真实工作区文件浏览/读取/搜索与交付记录列表/预览。
  - Subscriptions：真实各运行时 `rateLimits` 刷新与展示、Codex（ChatGPT/API Key）与 Antigravity 登录流程、OpenCode 提供商目录/连接状态、真实 `UsageRepository` Token/费用报表；新增「连接 OpenCode 提供商」卡片与登录弹窗（`V1ProviderConnect.kt`，驱动 `SettingsViewModel` 的真实 `refreshProviderAuth`/`openProviderAuth`/`selectProviderAuthMethod`/`updateProviderAuthInput`/`updateProviderApiKey`/`submitProviderAuth`/`completeProviderOAuth`/`disconnectProvider`），支持选择运行时返回的提供商、API Key 或浏览器 OAuth/授权码方式、断开与刷新目录，使全新安装也可在应用内连接模型提供商。
  - Agents：真实运行时目标列表/状态/能力、默认运行时切换、本地环境组件与账号状态。
  - Terminal：真实 `TerminalViewModel` + PTY 会话，新终端 UI、按键、输入、复制、重连/关闭。
  - Git：真实 VCS 信息/状态/差异与本地 `git worktree list/add/remove` 管理（远程/不可用环境明确禁用并说明）。
  - Schedules：真实 `ScheduleRepository`/`ScheduleManager` 列表、启用、立即运行、编辑（单次日期时间或 Cron 校验）、删除、运行历史、精确闹钟授权入口；保留 Bot 关联。
  - MCP：真实 `McpViewModel` 按 Agent 管理服务器、连接/断开、增删改、OAuth、内置扩展状态。
  - Environment：真实 `LocalRuntimeManagementViewModel` 环境状态、诊断、安装/修复/开发工具/更新/回滚/重启/停止/删除。
  - Settings：主题（浅/深/跟随系统）、语言（重建生效）、UI/代码字号、触感、发送行为、回车发送、自动允许权限、推理展开、工具详情、额度显示、自动归档、分析开关、Agent 规则、System Prompt 预设 CRUD、内置法律/许可文档离线查看、版本信息。
- **侧边栏/首页**：侧边栏显示真实跨运行时最近会话（含运行中/未读状态）、置顶、新建、搜索、设置；首页 Agent/Model/项目 chip 均可点开真实选择器；运行时未连接时禁用发送并给出配置入口；More 卡片显示真实摘要且全部启用。

## 3. 验证记录

> 验证环境：`Pixel_8_API37`（`emulator-5554`，Android 17 / API 37，x86_64，1080×2400）；JDK 17 + Python 3.12。以下结果均来自本轮真实构建与运行，不以编译成功替代。

### 3.1 构建与测试结果

| 验证 | 结果 |
| --- | --- |
| `:app:assembleFdroidDebug -Pandcode.fdroidBuild=true`（含最终 OpenCode 提供商连接 UI） | **成功**；`app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk`，`37,975,047` 字节，SHA-256 `5D09FFC047B207E224052F4C493E5AF54A8B2E5AC092C41D0119B93B0DB343AA` |
| `verifyV1ModuleBoundaries` | **PASS**：`23 passed, 0 failed` |
| `:core:model:test` / `:core:common:test` / `:core:designsystem:testDebugUnitTest` / `:runtime:api:test` / `:runtime:orca:testDebugUnitTest` | 通过：SecretRedactor 5、设计 Token 3、RuntimeGateway 6 + Lifecycle 6、Orca 28（合计 48 项，0 失败） |
| `:app:testFdroidDebugUnitTest --tests "com.movn.mcode.v1.*"` | 通过：17 项（`BotRepositoryTest` 6、`V1ChatModelsTest` 9、`V1RecentSessionsTest` 1、`V1ModuleBoundaryTest` 1），0 失败 |
| `:feature:shell:connectedDebugAndroidTest` | **13 tests，0 failures，0 errors，0 skipped**（`Pixel_8_API37`） |
| `:app:connectedFdroidDebugAndroidTest` | **1 test，0 failures，0 errors，0 skipped**：`V1ProductSmokeTest` 验证 `MainActivity` 直接进入新 UI、三 Tab 与 10 卡均存在，且无旧预览/占位文本 |
| 旧 UI 删除 | `git status` 删除 149 个旧 UI/测试文件；`app/src/main/java` 中已不存在 `AndCodeApp`、`V1PreviewRoute`、`ui/theme`、`ui/navigation`、旧 `*Screen` 页面 |

### 3.2 真实模拟器运行验证（截图、UI 树文本与录像存于 `D:\Workspace\Orca\MCode\v1-evidence-20261220\`）

1. **正式 APK 启动即进入新 UI**：`adb install -r` 后在保留旧数据前提下冷启动 `MainActivity`，无任何调试 extra；`dumpsys activity` 前台为 `MainActivity`，UI 树显示新主页（问候语、“今天想开发什么？”、真实 OpenCode / Beam Contributor / 项目 chips、悬浮三 Tab）。无 M1 预览横幅或旧界面。
2. **首页真实对话**：OpenCode 运行时已连接（模型 `Beam Contributor`）；在首页输入 `hello` 并发送 → 进入新 `V1ChatRoute` → 真实 OpenCode 会话创建并返回 `Hello! What can I help you with?`（4 秒），UI 为思考过程折叠卡 + 新消息气泡。证据：`01-home.png`、`05-chat-open.png`、`06-chat-response.png`、`video-home-chat.mp4`。
3. **Bot 创建与持久化**：Bots 页空态 → 点击“创建新的 Bot” → 填写 `ReviewBot` / `Reviewer` → 保存；返回 Bots 列表显示 `ReviewBot · Reviewer · OpenCode`。`files/bots/bots.json` 真实落盘。证据：`02-bots-empty.png/.txt`、`03-bot-editor-new.png`、`03-bot-editor-filled.png`、`04-bot-editor-saved.png`。
4. **Bot 真实对话与隐藏上下文注入**：点击 `ReviewBot` 进入 Bot 会话（新 UI Bot 头部/头像/设置按钮/实时模型与工作区）；发送 `Reply with exactly BOT_OK` → 真实返回 `BOT_OK`（3 秒）；气泡只显示用户原文，未显示注入的身份/记忆上下文块。证据：`05-bot-chat-empty.png`、`06-bot-chat-running.png`、`07-bot-chat-response.png`、`video-bot-flow.mp4`。
5. **长期记忆与版本**：Bot 设置中编辑长期记忆保存为 `Kotlin`（`bots.json` 中 `memories[0].content = "Kotlin"`，版本历史 4 条含 CREATED/USER）；返回该 Bot 会话询问 “What is in your long term memory reply with one word” → 真实模型回答 `Kotlin`（6 秒）。证据：`10-bot-memory-kotlin.png`、`11-bot-memory-injected-response.png`。
6. **强制停止并重启后的恢复**：`am force-stop com.movn.mcode` 后重新启动；Bots 页仍显示 `ReviewBot`，点击后自动恢复上次会话并显示历史消息 `Reply with exactly BOT_OK` / `BOT_OK` 与其余会话记录；`bots.json` 保持 `lastConversationId` 与关联会话。证据：`08-bots-after-restart.png`、`09-bot-resumed-after-restart.png`、`14-bot-scheduled-session.png`。
7. **Bot 定时任务与后台执行**：在 Bot 设置创建单次任务 `bot-task`（提示词 `Reply with BOT_TASK_OK`，执行时间为 2026-12-21 09:00，绑定运行时 OpenCode 与 `/workspace`）；点击“立即运行” → 前台服务真实启动 OpenCode 会话，页面显示“上次运行：已完成 · 2026-12-20 09:58”，会话记录新增 `ReviewBot · bot-task`；打开该会话显示 `Reply with BOT_TASK_OK` 与真实回复 `BOT_TASK_OK`（任务一次性执行后自动停用，后续 `已安排` 页显示未启用及运行记录）。证据：`12-bot-schedule-created.png`、`13-bot-schedule-runnow-running.png`、`14-bot-scheduled-session.png`、`screen-schedules.png/.txt`。
8. **More 10 卡全部真实可用（逐项打开并记录 UI 树与截图）**：
   - 项目：3 个运行时（OpenCode 1.19.6 当前已连接、Antigravity 1.6.1、Codex 0.179.0）与 2 个真实工作区（Download/Documents），默认工作区 `/sdcard/Download`，支持对话/文件/终端入口。
   - 文件与交付：显示真实工作区 `/sdcard/Download` 的目录与真实文件（`MCode` 文件夹、`ChatGPT自我介绍.docx` 等）及交付记录 Tab。
   - 订阅：显示 OpenCode Go / Antigravity / Codex 真实账号连接状态与额度区（未读取到额度时明确提示点击刷新，不伪造数值）和账号连接区（Codex 已登录）。
   - Agent：3 个真实运行时目标及连接状态/版本/能力，可切换默认运行时。
   - 终端：真实 PTY 会话已启动，显示 `localhost:/sdcard/Download#` 提示符、运行状态与 Esc/Tab/Ctrl+C/方向键/回车/粘贴控件。
   - Git / Worktree：真实读取 `/sdcard/Download`，因该目录不是 Git 仓库明确显示“当前工作区不是 Git 仓库或当前运行时不支持”，未伪造状态。
   - 已安排：显示 `bot-task`、`Bot · ReviewBot`、运行目标 OpenCode 已连接、1 条运行记录（已完成）与操作按钮。
   - MCP / 技能：OpenCode 已连接，真实读出 5 个已配置服务器（`and-code-android`、`and-code-browser`、`and-code-present` 等）与内置标记。
   - 环境：Linux 环境已就绪（OpenCode 1.19.6），显示真实版本、安装状态与操作区。
   - 设置：外观（跟随系统/浅色/深色、语言、界面/代码字号、触感）、对话与输入等真实偏好项。
   - 证据：`15-more.png`、`screen-*.png`、`screen-*.txt`。
9. **首页选择器与全局侧边栏**：首页 Agent chip 打开真实运行时列表（OpenCode 当前/已连接、Antigravity、Codex）；模型 chip 打开真实模型列表（OpenCode Go 全部模型及 provider/model 标识）；侧边栏展示真实跨运行时最近会话（含 `ReviewBot · bot-task`、正常会话与时间）。证据：`16-agent-picker.png`、`17-model-picker.png`、`sheet-*.txt`、`18-sidebar.png/.txt`。

### 3.3 最终安装、全新设备状态与提供商连接 UI 验证

- 交付前运行 `:app:connectedFdroidDebugAndroidTest` 会卸载并清空 `com.movn.mcode` 的设备数据（包括之前实测时安装的三个本地运行时、provider 凭据、Bot 与历史会话）；§3.2 第 2–9 项的截图/录像/UI 树均在该清理前采集并保留在证据目录，数据不因清理而伪造或重建。
- 清理后已用最终 APK `adb install -r` 全新安装并启动到新主页。通过新 UI 的「更多 → 环境」真实点击「安装并启动 OpenCode」，运行时安装成功；`files/runtime/metadata.json` 为 `version=1.19.6`、`runtimeVersion=2026.11.21.1`、`abi=x86_64`、`components=["opencode"]`。More 页显示「Agent 1 个可用运行时」「环境 Linux 环境就绪 1.19.6」，Home 的 Agent chip 自动指向 OpenCode，模型为空态（无 provider 凭据）。
- 在全新安装状态打开「更多 → 订阅 → 连接 OpenCode 提供商」：卡片显示真实目录 `OpenCode Go / opencode-go · 0 个模型 · 未连接` 与“当前没有已连接的提供商”；点击「选择提供商」弹出真实提供商列表（`OpenCode Go` / `opencode-go`）；点击后弹出「连接 OpenCode Go」→「选择登录方式」显示运行时返回的 `API key` 方式；选择后显示 API Key 输入与「取消/继续」。全程无崩溃、无占位数据。证据：`final-home.png/.txt`、`final-environment-fresh.png`、`final-agents-fresh.png`、`final-model-picker-fresh.png`、`final-subscriptions-provider.png`、`final-provider-picker.png`、`final-provider-auth-dialog.png`、`final-provider-auth-apikey.png`。
- 限制：本轮未输入真实 API Key 或完成浏览器 OAuth，因此「真实凭据连接成功 → 模型目录刷新 → 发起对话」在最终设备上未实测；连接/断开逻辑沿用旧 SettingsViewModel 已有实现与单测/业务代码，UI 只验证到真实弹窗与输入步骤。
- 最终状态下模拟器仅 `emulator-5554` 在线，前台为 `com.movn.mcode/...MainActivity` 新主页，模拟器窗口可见（`Android Emulator - Pixel_8_API37:5554`），默认输入法已恢复 Gboard，旧 `.test` 测试包已卸载。

## 4. 可复现构建与验证步骤

```powershell
$env:JAVA_HOME='D:\Program\Android\jdk-17'
$env:Path="C:\Users\14500\AppData\Local\Temp\opencode\python312;$env:Path"
.\gradlew.bat verifyV1ModuleBoundaries :core:model:test :core:common:test `
  :core:designsystem:testDebugUnitTest :runtime:api:test :runtime:orca:testDebugUnitTest `
  :app:assembleFdroidDebug "-Pandcode.fdroidBuild=true" --console=plain
.\gradlew.bat :app:testFdroidDebugUnitTest "-Pandcode.fdroidBuild=true" --tests "com.movn.mcode.v1.*" --console=plain
.\gradlew.bat :feature:shell:connectedDebugAndroidTest --console=plain
.\gradlew.bat :app:connectedFdroidDebugAndroidTest "-Pandcode.fdroidBuild=true" --console=plain

adb install -r app\build\outputs\apk\fdroid\debug\app-fdroid-debug.apk
adb shell am start -W -n com.movn.mcode/com.yugahashimoto.andcode.MainActivity
```

- 说明：本轮实测时模拟器自带 Gboard 会拦截 `adb shell input text`，自动化验证中临时禁用了 Gboard 后输入；用户手动在模拟器窗口使用不受影响，交付前已恢复默认输入法。
- 注意：`:app:connectedFdroidDebugAndroidTest` 会卸载并清空模拟器中的 `com.movn.mcode` 数据；最终交付只使用 `adb install -r` 保留数据，因此不要在本轮交付后再跑 connected test，除非接受重新安装运行时/重新连接提供商。
- 证据目录：`D:\Workspace\Orca\MCode\v1-evidence-20261220\`（截图、UI 树文本、两段 mp4 录像与结果说明）。

## 5. 未完成与外部阻塞（诚实披露）

- **Orca 集成**：仍为独立的 `:runtime:orca` Kotlin RPC 客户端库（28 JVM 单测 + 设备 libsodium + loopback live 测试）；R1 未通过（真实三 Agent E2E、ARM64 真机、生命周期/功耗、Relay/AES-256-GCM/自动重连/二进制订阅未完成，空闲 PSS 约 525 MB 超预算）。本轮**没有**把 Orca 包装成已完成的产品 Runtime；产品使用经过验证的原生 Runtime 适配层。Orca 端口/适配器与产品接入仍为后续门槛。
- 订阅页已加入 OpenCode 提供商连接/断开 UI（API Key 或浏览器登录方式、刷新目录），但本轮最终设备未输入真实凭据完成一次真实连接成功 → 模型目录刷新 → 对话的端到端实测；该闭环需用户用自有 API Key 或浏览器 OAuth 验证。
- 旧版部分非核心设置/系统界面尚未在新 UI 提供对应入口：TTS/语音/唤醒词细项、ADB 调试设置、Android 设备控制/浏览器代理/悬浮待办开关、诊断报告，以及独立 Archive/Inbox/消息全文搜索页。相关底层服务/偏好仍保留；新侧边栏支持查看/打开真实会话及新建/搜索/设置，但尚未提供重命名/删除/归档/多选等会话管理动作。
- 新 UI 的语音输入按钮暂时隐藏（未提供伪按钮）；Chat 附件使用系统文档多选（无独立相机/相册快捷菜单）；MCP 页面暂不展示 Skills 列表（`McpViewModel` 无真实 Skills API）；Worktree 仅支持本地运行时真实 git 命令，远程运行时明确不支持；`git` 页在没有本地 Git 仓库时只显示真实错误状态。
- 订阅页对 Codex/Antigravity/OpenCode 额度在未配置或未拉取成功时显示真实刷新提示，而非估算数据；实际额度刷新依赖各账号网络与凭据有效。当前模拟器为 connected test 清理后的全新安装状态：仅通过新 UI 安装了 OpenCode 1.19.6 runtime，无 provider 凭据；真实对话前需先在「订阅 → 连接 OpenCode 提供商」连接模型提供商。
- 旧版完整功能迁移矩阵尚未逐项重新签核；本轮自动化验证覆盖新根 UI、Bot 持久化/记忆/定时任务逻辑与模块测试，真实模拟器流程为人工驱动并留存截图/录像/UI 树；未在 ARM64 真机或 Android 8/10/12/14/16 矩阵上验证。

## 6. v3 用户反馈整改后的根接线、品牌补全与最终验收（2026-12-20）

> 详细逐项验收记录见 [13-v3-feedback-acceptance.md](13-v3-feedback-acceptance.md)，证据目录 `D:\Workspace\Orca\MCode\v1-evidence-20261220-v3\`。

- 本轮在 8 条并行工作流合入后完成根接线：`MCodeV1App` 移除 `ROUTE_CHAT`，Home/Bots/群聊统一在持久 `V1ShellScreen` slot 内；双 ChatViewModel 上下文（home/bots）独立保存；`homeSessionController`/`botsSessionController` 交付跨 Runtime 会话连续性并注册 `SessionChainTracker.onDeleteSuperseded` 清理；Home 概览事务模型选择状态机（`previewRuntimeCatalogs`/`applying`/`applyError`/commit token/pending config）；群聊服务 `rememberBotGroupService(app)` 与 `activeBotGroupId` 互斥接管 Bots slot；`V1BotGroupChatContent` 无主题嵌入 Shell。
- 品牌图标在既有 `AgentBrandIcon/Badge` 基础上补齐残留页面：Onboarding 选择/认证卡、统一模型选择器、Bot 编辑、MCP、环境、项目、Chat 空态、群聊 senderAgent 回退；`feature:shell` 仅依赖 core 品牌 API。
- 真实模拟器验证发现并修复 `selectShellTab` 捕获旧 `selectedTab` 导致的 Home Tab 不响应/误退出 Home Chat bug，并将 Shell 回调由局部函数引用改为显式 lambda；在隔离 AVD 与真实设备均复测通过。
- 最终自动化：定向单测 415 / 0 failed（core:common 5、designsystem 23、runtime:api 12、runtime:orca 59、feature:shell 52、app 过滤 264）；模块边界 23 PASS；隔离 AVD Shell Connected 17 / 0 failed、App 冒烟 1 / 0 failed；编译与 APK 成功（`40,517,595` 字节，SHA-256 `71DD97AF9F66C812AA4A472B58F23647C341F4928CB67F767B2D0EBA3146710A`）。
- 真实设备 `emulator-5554` 仅做保留数据 `adb install -r`：Onboarding 不重弹、Home/Bots/More 持久底栏、原 `测试` Bot/侧边栏真实会话/运行目录/凭据文件均保留；模型选择器显示三 Agent 已连接与 OpenCode Go 真实模型目录，Codex 预览取消不改变配置；真实账号凭据内容未读取/泄露。未完成项（真实凭据闭环、真实多 Bot 回合、Orca R1、旧能力逐项签核）已在 13 §13 披露。
