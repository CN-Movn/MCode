# 11 · v1.0 第二轮体验重构（Onboarding / Composer / More / 迁移与 Orca 攻坚）

> 日期：2026-12-20；分支：`CN-Movn/develop/v1.0`；基线：上一轮 `e639b11`。
> 本轮在正式 `MCodeV1App` 上继续推进首次引导、渐进式输入框、一屏 More、侧边栏会话管理、旧版设置/归档迁移、Bot 多实例健壮性与 Orca 产品化适配。**未验证项与外部阻塞单独列在 §6，不将未完成内容标记为通过；R1 仍未通过。**

## 1. 首次启动 Onboarding（新 UI，真实业务）

- 新包：`app/src/main/java/com/movn/mcode/v1/onboarding/`（`V1OnboardingRoute`、`V1OnboardingViewModel`、`V1OnboardingSteps`、`V1OnboardingAccountSteps`、`V1OnboardingComponents`、`V1OnboardingState`、`V1OnboardingStore`、`V1OnboardingGate`、`V1OnboardingSync`），新增本地化资源 `values/v1_onboarding_strings.xml` 与 `values-zh-rCN/v1_onboarding_strings.xml`。
- 流程共 8 步：欢迎 → 设备/ABI 兼容性检测（真实 `Build.SUPPORTED_ABIS`、设备型号与 `LocalRuntimeStatus.UnsupportedAbi`）→ 系统权限（`POST_NOTIFICATIONS`，可跳过并给出去系统设置入口）→ PRoot Linux 环境 → Agent 选择与真实安装（OpenCode 默认；Codex、Antigravity 可任意组合，显示真实下载字节/速度、安装日志/失败原因/重试）→ 各 Agent 账号认证（OpenCode 复用 `SettingsViewModel` 动态提供商目录与 API Key/OAuth/授权码；Codex 复用 `CodexSignInViewModel`/`CodexController`；Antigravity 复用 `AntigravityController`；全部可跳过）→ 真实模型目录刷新与默认模型选择（`RuntimeCatalogRepository` + `preferences.selectModel`）→ 初始化结果确认并进入 Home。
- 持久化与恢复：`V1OnboardingStore`（`mcode_v1_onboarding` SharedPreferences）持久化当前步骤、已选 Agent、权限结果、认证跳过集合、安装中断标记与完成状态，force-stop/重启后从原步骤恢复；`RuntimeAutoStartInitializer.syncOnboardingCompleted` 已调整，活动中的 v1 草稿不会被旧标志抢先标为完成，已有的旧版/已配置安装会继承完成状态而不重复引导。
- 根接线：`MCodeV1App` 在首次启动时先显示 `V1OnboardingRoute`（不再在根层抢先弹出通知权限弹窗）；完成后进入 Home。`V1Shell` 不再直接暴露未安装/ABI 兼容警告作为首次入口。
- 重新进入：`V1EnvironmentRoute` 新增「重新运行设置引导」按钮，带领用户重新打开同一引导（设置向导模式：`startInSetupMode = true`，显示已有配置复用提示与步骤跳转，不覆盖首次完成记录）。
- 实测中修复：`MPillButton` 在横向无限约束/滚动容器内因 `weight(1f, fill=false)` 导致文字宽度塌缩为不可见；已移除该权重并让认证步骤按钮使用 `FlowRow`，重新安装后「选择提供商 / 刷新提供商 / 稍后设置」均可真实显示与点击。

## 2. Chat Composer 与统一模型选择入口

- 新增 `core/designsystem/.../MProgressiveComposer.kt`：未聚焦为紧凑单行胶囊（左侧扩展按钮、中间占位、右侧发送/语音/停止按需出现），聚焦或有内容时平滑展开为多行卡片（文本区在上方，扩展、统一模型胶囊与发送/停止在卡片底部内部）；边框为中性 hairline，聚焦为深灰细边，无亮蓝描边、无重阴影；键盘弹出时通过 `imePadding` 上移并由 Shell 隐藏底部导航。
- `V1HomeScreen` 移除长期堆叠的 Agent / Model / 工作目录胶囊和大面积警告横幅；主页只保留顶部按钮、居中问候语和底部 Composer。工作目录/项目管理与真实附件选择收进 Composer 扩展 Sheet（项目选择、管理项目、选择附件、模型与智能体）；阻断性运行时错误改为紧凑中性 inline 提示并提供「配置 Agent」修复入口；工作目录/项目能力未删除。
- 统一模型选择：新增共享 `V1ModelPickerState` / `V1ModelPickerActions` / `V1ModelPickerSheet`（`feature/shell/.../V1ModelPicker.kt`），Home 与 Chat/Bots 共用同一 Bottom Sheet：
  - Agent 切换：OpenCode / Codex / Antigravity（真实状态与不可用禁用原因）。
  - Provider 切换与真实模型列表（仅已连接 Provider 可选，保留模型可见性与能力门控）。
  - 智能体预设、推理等级 variant、Codex Fast mode、自动允许权限开关，仅在后端真实支持时显示/可操作。
  - 刷新真实模型/智能体目录；管理 Agent / 管理提供方入口。
  - 当前后端没有多账号切换 API，因此未伪造「已登录账号切换」；Provider 连接状态来自真实目录，多账号能力仍为后续 AccountCenter 工作。
- Chat 与 Bots 页面移除顶部 Model/Workspace 胶囊，Composer 与统一 Sheet 与 Home 共用；Chat/Bots 扩展菜单保留模型、工作区与真实附件入口。会话级模型/推理/Fast 持久化逻辑由现有 `ChatViewModel` / `SessionEffortRepository` 保留。
- 根接线：`MCodeV1App` 通过 `buildV1HomeModelPickerState(...)` 构造 Home 统一选择器状态，并接通切换运行时、模型、预设、variant、Fast、自动允许权限、刷新目录与真实附件导入（Home 选附件后新建对话并在 Chat 中加载附件）。

## 3. More 一屏 10 卡与侧边栏会话管理

- `V1MoreScreen` 重做：紧凑 48dp 头部（菜单 + 搜索 + 可选语音 + 设置），10 张卡片以 2 列 × 5 行非懒加载网格渲染，按可用高度计算统一行高，正常手机竖屏一屏完整显示；保留图标、标题与真实简洁状态，删除冗余描述段落（`MCodeV1App` 只传项目数、可用运行时数、已安排数、环境版本状态）；支持紧凑/舒适/大字号滚动降级，不隐藏卡片或过度缩小字体。`V1MoreLayout.kt` 抽出纯布局计算并附单测。
- 侧边栏（`V1Sidebar.kt`、`V1SidebarModel.kt`、`V1ShellScreen.kt`）：
  - 项目筛选 chips（真实 `projectOptions`，支持全部/取消筛选、系统路径过滤、worktree 折叠）。
  - 最近/手动排序切换持久化到 `AppPreferencesRepository.setDrawerSortMode`；手动顺序持久化到 `setDrawerManualOrder`；行拖拽手柄 + 可访问的上移/下移菜单项（只读纯算法 `moveSessionInManualOrder`/`reorderSessionInManualOrder` 附单测；拖拽不支持边缘自动滚动）。
  - 行菜单/多选：置顶/取消置顶（`setSessionsPinned`）、重命名（调用拥有运行时的 `renameSession` 并同步 `ChatViewModel.onSessionRenamed`）、删除/归档（真实运行时 `deleteSession`/`archiveSession`，失败恢复显示并提示）、批量操作确认。
  - 搜索覆盖层：本地会话/项目/工具匹配 + 真实 `MessageSearchRepository` 消息全文搜索（流式进度、高亮摘要、点击直达会话）；侧边栏底部新增归档、收件箱入口。
  - 根接线：`MCodeV1App` 接通所有会话操作、排序/插件持久化、消息搜索状态、归档/收件箱路由；新增 `onSearchMessages` 防抖/取消旧任务处理。

## 4. 旧版设置/系统能力与归档/搜索迁移

新增 `v1/more/settings/` 页面并接入真实业务状态/偏好：
- 语音与唤醒词（`V1VoiceSettingsPage`）：TTS 开关/提供方（Android/OpenAI/ElevenLabs）/真实引擎列表/语速音调/试听状态、连续对话、唤醒词开启与真实麦克风权限、短语/灵敏度/词典校验、英文/日文 Vosk 模型下载/取消/解压/删除真实进度与错误、Barge-in、云提供商回退提示。
- 无线 ADB（`V1AdbSettingsPage`）：真实 `AdbConnectionManager` 状态、发现启停、配对（含过期码提示与错误清理）、连接/断开/手动端口；Android 11+ 与本地运行时依赖提示。
- Android 设备控制 / 客浏览器 / 悬浮 Todo：真实偏好开关、权限状态检测、设置跳转与悬浮窗 rationale/权限请求；Play 构建限制如实展示；Agent Display 真实状态与不可用原因。
- 诊断报告（`V1DiagnosticsPage`）：真实 `LocalRuntimeDiagnosticsCollector`（状态、版本、ABI、占用、空间、PID、RSS、运行时长、重启/退出码、工具、日志尾部、采集时间）+ 设备/应用/StatFs/CrashLog；支持刷新、复制、系统分享。
- GitHub 设备流登录/断开、模型可见性开关、项目 actions JSON 编辑与校验、语法高亮主题偏好。
- 新路由：`V1ArchiveRoute`（真实 runtime 归档会话列举、搜索、多选恢复/永久删除、确认与结果提示）、`V1MessageSearchRoute`（全文搜索 + 包含归档开关）、`V1InboxRoute`（真实待审批/运行中/已完成未读聚合、允许/始终允许/拒绝、停止、打开回复、全部已读）。根 `MCodeV1App` 已接入三条路由及 `V1SettingsRoute` 会话打开/归档回调，侧边栏提供入口。

## 5. Bots 多实例健壮性与 Orca 产品化攻坚

### 5.1 Bots 持久化/隔离/定时执行修复

- `BotRepository`：按路径共享锁 + 磁盘指纹同步、事务回滚、原子 staging 写 `bots.json` 与 `bots.json.bak`；主文件损坏/缺失自动从最近有效备份恢复并隔离损坏文件；规范化重复 Bot/记忆/会话、清理孤儿与悬空 `lastConversationId`；`update` 保留仓库拥有的会话关联/置顶/归档/排序字段；记忆版本父链校验在 Bot 自身历史内，拒绝跨 Bot 父版本；`linkConversation` 拒绝把同一 runtime 会话关联给多个 Bot；删除 Bot 时清理记忆/会话并取消全部关联调度。
- `ScheduleExecutionService` / `BotScheduleExecution`：Bot 当前 Agent 变化后不再回退旧 `schedule.runtimeId`（否则可能在错误 Agent 上运行）；Bot 实时模型选择优先于调度快照；启动后 Bot 被删除也不会丢失已捕获上下文；会话创建即关联，失败/中止也记录；完成/错误/审批/提问/定时错过通知携带 Bot 与调度名并生成 Bot 深链。
- 根接线：`RuntimeNotificationHelper` 增加可选 `botId` 与 `EXTRA_BOT_ID`；`MainActivity`/`ChatDeepLink` 读取并消费 Bot 深链；`MCodeV1App` 优先路由到 `openBotConversation`，并将 Bot 上下文提供者生命周期绑定到 `chatViewModel + botId + selectedRuntime`，避免切换运行环境后丢失或残留隐藏上下文；`AndCodeApplication` 普通运行时通知也会解析会话归属 Bot。

### 5.2 Orca 核心能力产品化攻坚（R1 仍未通过）

详见 [10-orca-integration-attack.md](10-orca-integration-attack.md)。本轮新增 `OrcaRuntimeProfile`、`OrcaRuntimeSupervisor`（`RuntimeSupervisorPort` + 租约）、`OrcaAccountCenterAdapter`（真实 `accounts.list` 归一化三平台额度/未登录态）、`OrcaAgentRuntimeAdapter`（`AgentRuntimePort`、真实 `agentSession.agents`/会话/发送/取消/审批/提问/事件翻译/fingerprint）、`OrcaConnectionManager`（退避重连/订阅重放/能力声明）、`OrcaRuntimeBackend`（组合根 + 产品 `RuntimeGateway` 注册）；协议层补齐 AES-256-GCM、二进制帧、v2 auth `clientCapabilities` 与最小方法集。`runtime:orca` JVM 测试增至 59 项并全部通过，真实 Orca 1.4.315 loopback 仪器测试验证了 AES-GCM、health/agents/accounts 与网关注册。
- 仍未关闭：真实服务端复测启动约 30s（R0 曾 20–21s）、空闲 PSS 约 517.5 MiB（超 ≤350 MB 预算）、真实三 Agent 本体/凭据 E2E 缺失、MCode MCP 桥冲突未验证、Relay/legacy/device-key/压缩帧/真实服务端自动重连与二进制终端未完成。**`ORCA_PRIMARY` 未启用，默认仍为原生 Runtime 适配器；本轮只把 Orca 变成可显式启用的产品化后端候选，不宣称 Orca 已完成默认集成。**

## 6. 验证记录

> 环境：`Pixel_8_API37`（`emulator-5554`，Android 17 / API 37，x86_64，1080×2400）；JDK 17 + Python 3.12。证据目录：`D:\Workspace\Orca\MCode\v1-evidence-20261220-v2\`（截图、UI 树文本、测试记录）。

### 6.1 构建与自动化测试

| 验证 | 结果 |
| --- | --- |
| `:app:assembleFdroidDebug "-Pandcode.fdroidBuild=true"` | **BUILD SUCCESSFUL**；最终 APK `40,484,440` 字节，SHA-256 `08C6370853F4054E9A7B4D92A25AAFB61CDF0CC97876AB57E5C143FDA7A42307` |
| `verifyV1ModuleBoundaries` | **23 passed, 0 failed（PASS）** |
| 单测（定向过滤） | 共 **272 passed, 0 failed**：`core:common` 5、`core:designsystem` 7、`runtime:api` 12、`runtime:orca` 59、`feature:shell` 30、`app`（`com.movn.mcode.v1.*` + 调度 + `OnboardingGateTest`）159 |
| `:feature:shell:connectedDebugAndroidTest` | **13 tests, 0 failed**（Pixel_8_API37） |
| `:app:connectedFdroidDebugAndroidTest` | **1 test, 0 failed**（更新后的 `V1ProductSmokeTest`：新安装首先进入新 Onboarding 或已完成时进入新 Shell，三 Tab/10 卡存在，无旧预览/占位文本） |
| `:app:compileFdroidDebugAndroidTestKotlin`、`:runtime:orca:compileDebugAndroidTestKotlin` | 均通过（Orca 真机/模拟器 live 测试由子流程在重建 POC 上实际执行：`OrcaProductLiveLoopbackTest` 2 项/`OrcaR1LiveClientTest` 1 项通过；Orca 设备实验文件已清理） |
| 全量旧 app 单测基线 | 运行 `:app:testFdroidDebugUnitTest` 全量：2809 项，76 失败、51 跳过；失败集中于 Windows 下符号链接/权限、PTY/进程、路径分隔符与少量既有时间敏感测试（与既有文档“Windows 单测基线不净”一致），未通过删测试/降断言掩盖；本轮新增测试全部通过 |

### 6.2 真实模拟器运行证据（截图/UI 树见 `v1-evidence-20261220-v2\`）

1. **全新安装首次启动**：清除旧数据后启动直接进入新 Onboarding 欢迎页（无旧 UI、无抢先通知权限弹窗），中文文案与 8 步进度显示正常。`01-onboarding-welcome.png`、`ui-texts`。
2. **设备/ABI 检测**：显示真实设备 `Google sdk_gphone64_x86_64`、`Android 17 (API 37)`、`x86_64, arm64-v8a`、兼容状态与「未安装」本地环境状态。`02-onboarding-device.png`。
3. **权限步骤**：通知权限状态与说明，允许/已允许状态真实反映系统权限。`03-...`。
4. **PRoot 环境与 Agent 选择**：第 4/5 步展示真实 PRoot 说明与 OpenCode（默认）/Codex/Antigravity 可多选；点击「安装所选 Agent」后显示真实下载进度 `25.3 MB / 79.9 MB`、速度、安装中状态，完成后显示「已安装 · 版本 1.19.6」。`04-onboarding-agent-pick.png`、`05-onboarding-agent-pick.png`、`06-onboarding-install.png`、`07-onboarding-install-result.png`。
5. **账号认证步骤**：OpenCode 卡片显示真实「未连接」状态；点击「选择提供商」弹出真实目录 `OpenCode Go / opencode-go`→「连接 OpenCode Go」→「API key」登录方式；可取消/跳过。实测发现并修复了 `MPillButton` 在滚动容器宽度塌缩问题。`08-onboarding-auth.png`、`09-onboarding-provider-picker.png`、`10-onboarding-provider-auth.png`。
6. **模型与完成检查**：模型步骤显示真实当前运行时 OpenCode、刷新模型目录、空连接态与「跳过并继续」；完成检查汇总就绪 `1.19.6`、通知已允许、运行时 OpenCode、账号已跳过等真实状态；点击「完成并进入 MCode」进入新 Home。`11-onboarding-model-step.png`、`12-onboarding-summary.png`。
7. **完成状态持久化**：force-stop 重启并 `adb install -r` 升级后直接进入 Home，不重复出现 Onboarding；`RuntimeAutoStartInitializer` 未再覆盖完成状态。
8. **Home Composer（未聚焦/聚焦/键盘/统一模型）**：未聚焦仅显示问候语与单行胶囊（无 Agent/Model/工作目录胶囊、无大面积警告）；点击输入框后平滑展开为卡片，底部导航隐藏、键盘弹出（`mInputShown=true`），卡片内显示模型胶囊「默认模型」、扩展与操作；点击模型胶囊弹出统一「模型与智能体」Sheet，含真实 OpenCode 已连接状态、不可用 Antigravity/Codex 禁用原因、模型空态/刷新/管理入口、智能体预设与自动权限开关。`13-home-unfocused.png`、`14-home-focused-keyboard.png`、`15-home-model-picker.png`。
9. **More 一屏 10 卡**：实测 1080×2400 屏幕中 10 张卡片（2 列 × 5 行）全部位于首屏，无滚动；UI 树坐标显示最后一行 y≈2058、底部导航 y≈2228，卡片标题/简洁真实状态/图标完整。`16-more-one-screen.png`。
10. **侧边栏与归档/收件箱入口**：打开侧边栏显示项目筛选 chips（全部项目 / Download）、最近会话、排序入口、归档/收件箱/新建/搜索/设置；点击归档进入新归档路由（空态 + 自动归档设置入口）。`17-sidebar-upgraded.png`、`22-sidebar-archive-links.png`、`23-archive-route.png`。
11. **设置迁移入口与环境重入**：设置页滚动可见「设备与集成」分组（语音与唤醒词、GitHub、Android 设备控制、浏览器控制、悬浮待办、无线调试 ADB、诊断报告）；环境页显示真实 OpenCode 1.19.6、ABI x86_64、运行环境占用 847.9 MB、PID/RSS/运行时长、真实工具版本与「重新运行设置引导」；点击后进入设置向导模式（设备检测、检测到已有配置、步骤跳转）。`20-settings-top.png`、`21-settings-migrated.png`、`18-environment-reentry.png`、`19-setup-guide-reentry.png`。

### 6.3 最终交付设备状态

- 完成全部测试后已卸载残留测试包、恢复默认输入法 Gboard，并用最终 APK 全新安装到 `emulator-5554`，启动至新 Onboarding 欢迎页；模拟器窗口保持可见（`Android Emulator - Pixel_8_API37:5554`），仅一台设备在线。证据 `final-onboarding-welcome.png/.txt`、`final-state.txt`。

## 7. 可复现构建与验证步骤

```powershell
$env:JAVA_HOME='D:\Program\Android\jdk-17'
$env:Path="C:\Users\14500\AppData\Local\Temp\opencode\python312;$env:Path"
.\gradlew.bat verifyV1ModuleBoundaries :core:common:test :core:designsystem:testDebugUnitTest `
  :runtime:api:test :runtime:orca:testDebugUnitTest :feature:shell:testDebugUnitTest `
  :app:testFdroidDebugUnitTest --tests "com.movn.mcode.v1.*" `
  --tests "com.yugahashimoto.andcode.feature.schedule.*" `
  --tests "com.yugahashimoto.andcode.data.schedule.*" `
  --tests "com.yugahashimoto.andcode.OnboardingGateTest" `
  :app:compileFdroidDebugAndroidTestKotlin :runtime:orca:compileDebugAndroidTestKotlin `
  :app:assembleFdroidDebug "-Pandcode.fdroidBuild=true" --console=plain
.\gradlew.bat :feature:shell:connectedDebugAndroidTest --console=plain
.\gradlew.bat :app:connectedFdroidDebugAndroidTest "-Pandcode.fdroidBuild=true" --console=plain
adb install -r app\build\outputs\apk\fdroid\debug\app-fdroid-debug.apk
adb shell am start -W -n com.movn.mcode/com.yugahashimoto.andcode.MainActivity
```

> 注意：`:app:connectedFdroidDebugAndroidTest` 会清理/重装 `com.movn.mcode` 数据；最终交付前如需保留模拟器里的运行时/Bot 数据，只使用 `adb install -r`。

## 8. 未完成、阻塞与诚实披露

- **需要用户提供的凭据/操作才能完成的真实闭环**（不阻塞其余开发，但以下验证尚未由本轮实测覆盖）：
  1. OpenCode：在「更多 → 订阅 → 连接 OpenCode 提供商」或 Onboarding 中连接一个真实提供商（OpenCode Go API Key 或浏览器 OAuth/授权码），用于验证「真实凭据连接成功 → 模型目录刷新 → 建会话 → 流式响应 → 工具调用 → 交付/持久化/重启恢复」。
  2. Codex：在订阅/Onboarding 中完成 ChatGPT 账号浏览器 OAuth 或 OpenAI API Key 登录，验证 Codex 安装、登录、模型选择、快速模式与真实回合。
  3. Antigravity：在订阅/Onboarding 中完成 Google 账号授权码登录，验证 Antigravity 安装、认证、会话与额度。
  - 当前最终设备为全新安装且未连接任何提供商，因此本轮未声称任何真实模型对话/工具调用闭环在最终设备通过；上一轮在旧数据上的 OpenCode/Bot 真实对话证据保留在 `v1-evidence-20261220\`（该数据已被旧 connected test 清理）。
- **R1 仍未通过**：Orca 启动约 30s、空闲 PSS 约 517.5 MiB，超过 R1 预算；真实三 Agent E2E（缺 Agent 本体与凭据）、ARM64 真机、Relay/legacy/device-key/压缩帧、生命周期/功耗/外联审计未完成。`OrcaRuntimeBackend` 已存在并可显式注册 Gateway，但 `ORCA_PRIMARY` 未启用，产品默认仍为原生 Runtime。详见 `10-orca-integration-attack.md` 与 `06-risk-register.md`。
- **Onboarding 限制**：真实设备验证覆盖了 OpenCode 安装/完成引导/重启恢复/设置向导重入与认证弹窗；Codex/Antigravity 选择与安装进度 UI 仅通过编译/单测与既有控制器逻辑验证，未在最终设备完整下载安装并登录；未输入真实 API Key/浏览器 OAuth；Onboarding 的真安装测试为人工/UIAutomator 驱动，尚无独立 Compose 仪器测试文件。
- **Composer/UI 限制**：多账号切换无真实后端 API，统一模型选择器只呈现真实 Provider 连接与当前账号状态，不伪造多账号；Home/Chat 麦克风语音输入按钮未接线（旧语音设置与 TTS/唤醒词页面已迁移但 Chat 语音输入仍隐藏）；扩展菜单附件入口在 Home 通过系统文件选择器实测未覆盖所有 MIME/失败分支。
- **旧能力迁移剩余**：语音助手 runtime/model/workspace 覆盖项未做成可编辑选择器（已存值保留并沿用）；ADB 实机配对/断线自动重连、Android 无障碍/通知监听/悬浮窗权限、唤醒词真实模型下载与麦克风识别、GitHub 设备流完整登录、Codex/Antigravity 真实账号流程仅完成新 UI 接线与编译/单测，未在当前最终设备逐项实测；旧版完整迁移矩阵的每项设备回归仍需继续签核。
- **测试基线**：旧 app 全量单测存在 76 项 Windows 环境/既有失败（见 §6.1）；仅 x86_64 API 37 模拟器完成真机场景验证，未在 ARM64 真机与 Android 8/10/12/14/16 矩阵验证。

> 注（2026-12-20 v3）：本轮用户反馈整改已将 Onboarding 精简为 6 步并迁移旧 `environment/runtime` 进度键、统一官方品牌图标/OpenCode 认证卡、Composer 加号仅附件/状态机、事务模型选择/会话连续性、持久 Application Shell、多 Bot 群聊、More 视觉与单色 Design System；最新逐项验收见 [13-v3-feedback-acceptance.md](13-v3-feedback-acceptance.md) 与 `v1-evidence-20261220-v3`，本文的 v2 8 步记录保留为历史。
