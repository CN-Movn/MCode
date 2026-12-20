# 13 · v3 用户反馈 13 项整改验收报告

> 日期：2026-12-20；分支：`CN-Movn/develop/v1.0`；基线：`3191af5`（8 条并行工作流已合入）之上完成根接线、品牌补全与最终验收提交。
> 本报告逐项记录 13 项反馈的**现象、根因、源码调用链、修复方案、自动化测试、真实运行证据、最终验收状态**；未完成/受外部凭据或真机矩阵阻塞的部分在每项及 §15 明确披露，不把未验证内容写成通过。
> 最终交付 APK（清理前历史基线 `6fbab60`）：`app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk`，`40,517,595` 字节，SHA-256 `71DD97AF9F66C812AA4A472B58F23647C341F4928CB67F767B2D0EBA3146710A`；Orca 清理后的构建与验证见 [08-test-and-verification-report.md](08-test-and-verification-report.md) §10。
> 真实运行证据目录：`D:\Workspace\Orca\MCode\v1-evidence-20261220-v3\`（截图、UI 树 XML、测试结果摘要、真实设备保留数据清单；不含凭据内容）。

## 0. 验收总览

| # | 反馈项 | 验收状态 | 关键真实证据 |
| --- | --- | --- | --- |
| 1 | Onboarding 删除设备检测/Linux 独立页，6 步并迁移旧进度 | **通过**（真实 6 步 + 旧键迁移实测；外部账号登录闭环见 #3） | `01`–`08`、`25`、`26` |
| 2 | OpenCode/Codex/Antigravity 官方品牌图标全局统一 | **通过**（资源/许可/浅深色/主要页面实测；品牌法务限制按 12 披露） | `13`、`17`、`21`、`27`、`36`、`37` |
| 3 | OpenCode 引导卡仅「登录 OpenCode / 稍后设置」，统一三 Agent 登录并复用 OpenCode Go 能力 | **通过（UI/接线）**；Codex/Antigravity 真实 OAuth 登录待用户凭据 | `05`、`06` |
| 4 | Composer 加号只能添加附件，移除模型/工作区/项目混合面板 | **通过** | `11`、`12`、`15`、`16` |
| 5 | 修复未聚焦强制展开，建立明确 Composer 状态机 | **通过** | `09`、`11`、`15`、`16`、`18` |
| 6 | 统一模型选择器右下角固定「确认」，事务提交/取消/失败保留 | **通过** | `13`、`17`、`36`、`37`、`38`、`39` |
| 7 | 切换模型不新建会话，同/跨 Agent 保留会话/历史/草稿/附件/成果 | **通过（核心/根接线/真实单 Runtime 确认与预览取消）**；真实跨 Runtime 发送待凭据/避免改动用户配置，未在真机确认跨 Runtime | `18`、`19`、`37`–`39` + 控制器/模型配置测试 |
| 8 | Application Shell 持久化：Home/Bots/More 与聊天/群聊统一底栏、切 Tab 不重建 | **通过**（含实测发现并修复根回调陈旧捕获 bug） | `15`–`19`、`22`、`23`、`30`、`31`、`40`、`41` |
| 9 | Bots 删除重复创建入口、真正实现多 Bot 群聊 | **部分通过**：入口/UI/持久化/编排/群聊壳内实测通过；真实凭据下多 Bot 运行未实测 | `20`–`24`、`31`、`32` |
| 10 | More 保持一屏 10 卡并重做视觉层级 | **通过** | `10`、`24`、`34`、`36` |
| 11 | 全局 Design System 统一 | **通过**（单色 Token/Material 槽位/字体/按钮/品牌；固定色槽位限制见 12） | 23 项 designsystem 测试 + `27` 深色 UI |
| 12 | 建立可信回归测试与验收体系 | **通过**（原生定向 344 项单测全绿；清理原双 Runtime 71 项后边界 19 项 PASS；Shell 仪器 17、App 冒烟 1、证据目录；旧 Windows 全量基线失败仍披露） | 自动化测试结果摘要 + 证据目录 |
| 13 | 三 Agent 完整闭环、旧功能无损迁移与架构收口 | **部分/持续**：真实设备三 Agent 均显示已连接且 OpenCode Go 真实模型目录可读；Orca Runtime 集成路线已按 ADR-0006 正式终止并清理；真实凭据跨 Agent 发送/ADB/诊断等旧能力逐项签核未完成 | `36`、`37`、真实设备保留数据清单 + 05/06/07/08 文档 |

## 1. Onboarding 精简为 6 步并迁移旧进度

- **现象**：上一版首次引导 8 步，包含单独的“设备检测 / Linux 环境”页；用户升级/恢复旧进度时旧 `environment` / `runtime` 步骤键失效或被重置。
- **根因**：`V1OnboardingStep` 仍保留 `ENVIRONMENT`/`RUNTIME` 枚举；设备 ABI/环境检测与安装拆成独立页面；`V1OnboardingStore.read()` 直接 `fromKey` 未定义旧键迁移。
- **源码调用链**：`MCodeV1App`（`shouldShowV1Onboarding(app)` → `V1OnboardingRoute`）→ `V1OnboardingViewModel` + `V1OnboardingStore`（`mcode_v1_onboarding`）→ `V1OnboardingStep.fromKey/canonicalKey` → `V1OnboardingSteps.kt` / `V1OnboardingAccountSteps.kt` / `V1OnboardingRoute.kt`。
- **修复方案**：
  - `V1OnboardingStep` 收敛为 6 步：`WELCOME → PERMISSIONS → AGENTS → AUTH → MODEL → SUMMARY`；删除独立 `ENVIRONMENT`/`RUNTIME` 页，把 ABI 不支持提示/环境状态/Agent 安装合并进现有必要步骤；设置向导模式从 `AGENTS` 开始。
  - 旧键迁移：`environment → PERMISSIONS`、`runtime → AGENTS`；`V1OnboardingStore.write()` 持久化规范化后的键。
  - 保留真实 `LocalRuntimeManager`/安装器/`Build.SUPPORTED_ABIS` 检测与中断恢复，不伪造状态。
- **自动化测试**：`V1OnboardingGateTest`、`V1OnboardingStateTest`、`V1OnboardingStoreTest`、`V1OnboardingSyncTest`、`OnboardingGateTest` 全部通过（本轮 app 筛选共 264 项中的一部分）。
- **真实运行证据**（隔离测试 AVD `MCode_Test_API37`，Android 17 / API 37，x86_64，端口 5556，不影响 `emulator-5554`）：
  - 全新安装进入「Step 1 of 6」Welcome（`01-onboarding-welcome.png/.xml`）→ Permissions「Step 2 of 6」（`02`）→ Agents「Step 3 of 6」（`03`、`04` 安装进度）→ Accounts「Step 4 of 6」（`05`）→ Default model「Step 5 of 6」（`07`）→ Summary「Step 6 of 6」（`08`）→ Home Shell（`09`）。
  - 真实安装 OpenCode 1.19.6 并显示 Ready（`04-onboarding-install-progress-2.png`）。
  - 直接写入真实 `shared_prefs/mcode_v1_onboarding.xml` 旧键 `current_step=runtime` 后 force-stop/重启，恢复至「Step 3 of 6 Agents」并显示已安装 OpenCode 1.19.6（`25-onboarding-migration-legacy-runtime.png/.xml`）；旧键 `environment` 恢复至「Step 2 of 6 Permissions」（`26-...`）。
- **最终验收状态**：**通过**。旧进度迁移与 6 步流程已在真实模拟器 UI 验证；Codex/Antigravity 完整安装/登录仍受外部凭据限制（见 #3/#13）。

## 2. 官方 OpenCode / Codex / Antigravity 品牌图标全局统一

- **现象**：模型/Agent 选择器、Agents、订阅、Onboarding、Bot 编辑、MCP、环境、项目、Chat 空态、群聊等处分别用 `SmartToy`/`Terminal`/`AutoAwesome` 或自绘近似图标，品牌不统一。
- **根因**：旧 UI 与新 v1 页面存在多套 Agent 图标映射；`:core:designsystem` 没有共享品牌资产组件；主分支集成时 Onboarding/ModelPicker 仍用通用图标，且 Bot 编辑、MCP/项目/环境/群聊等页面未接入新资产。
- **源码调用链**：`core/designsystem/.../AgentBrandIcon.kt`（`AgentBrand`、`AgentBrandIcon`、`AgentBrandBadge`、官方 drawable/PNG）→ `app/.../v1/components/AgentBrand.kt`（`LocalAgent.toAgentBrand()` 包装）→ `V1OnboardingSteps.kt`、`V1OnboardingAccountSteps.kt`、`V1ModelPicker.kt`、`V1ChatPickers.kt`、`V1AgentsRoute.kt`、`V1SubscriptionsRoute.kt`、`V1ProviderConnect.kt`、`V1BotEditorRoute.kt`、`V1McpRoute.kt`、`V1EnvironmentRoute.kt`、`V1ProjectsScreen.kt`、`V1ChatRoute.kt`、`V1BotGroupChatRoute.kt`。`:feature:shell` 直接依赖 core API，不依赖 app 包装。
- **修复方案**：
  - 品牌资产与许可固定记录在 `docs/v1/12-agent-brand-assets.md`；OpenCode 使用 MIT 官方 mark（补 license/THIRD_PARTY_NOTICES/TRADEMARKS/legal 资源），Codex 使用 OpenAI 官方 Blossom 标记并始终配可见文字，Antigravity 使用官方 PNG/favicon path 不改色。
  - 统一 `AgentBrandBadge/Icon` 放在中性 `surfaceMuted + hairline cardBorder` 底上，浅/深色一致。
  - 主分支补齐剩余页面：Onboarding 选择卡/认证卡头、统一模型选择器运行时行、Bot 编辑运行时目标行、MCP 当前目标卡、环境“已安装组件”行、项目运行目标卡片、Chat 空态“运行环境”行、群聊无 Bot 快照时的 senderAgent 分组回退。
- **自动化测试**：`AgentBrandTest`（`core:designsystem` 23 项之一）、`LegalDisclosureComplianceTest` 16 项通过、`V1ModuleBoundaryTest` 通过；模块边界 19 项 PASS（覆盖 7 个真实模块；feature:shell 不依赖 app/具体 runtime）。
- **真实运行证据**：真实设备 `emulator-5554` 的模型选择器显示 OpenCode / Antigravity / Codex 三行官方品牌图标与真实连接版本（`36-real-device-transactional-picker.png/.xml`）；Codex 预览行（`37`）；测试 AVD Agents 步骤选择卡（`03`）、认证卡头（`05`）、Bots 菜单/列表（`21`）、深色主题 Welcome（`27-dark-theme.png/.xml`）。
- **最终验收状态**：**通过**。OpenAI/Antigravity 商标/许可限制按 `12` 与 `TRADEMARKS.md` 诚实披露，不主张所有权。

## 3. OpenCode 引导卡仅「登录 OpenCode / 稍后设置」，统一三个 Agent 登录体验并复用 OpenCode Go 真实能力

- **现象**：旧 Onboarding 认证步骤 OpenCode 卡片有“选择提供商 / 刷新提供商 / 稍后设置”等多个入口；Codex/Antigravity 与 OpenCode 登录交互不统一。
- **根因**：OpenCode 卡片直接暴露 `SettingsViewModel` 多提供商列表选择流程；未提供一键直达 `opencode-go` 并先选方法的复用入口。
- **源码调用链**：`V1OnboardingRoute`（`settingsViewModel.onProviderAuthCompleted` 刷新真实 provider/model/catalog + `refreshRateLimits()`）→ `V1OnboardingAccountSteps.kt`（`AuthCardHeader` + OpenCode 两按钮 `Sign in to OpenCode` / `Set up later`）→ `SettingsViewModel.openProviderAuth("opencode-go")`（复用真实 OpenCode Go 能力）→ `V1ProviderConnect.kt` 登录弹窗；Codex/Antigravity 分别复用既有 `CodexSignInViewModel`/`Antigravity` 控制器路径。
- **修复方案**：
  - OpenCode 认证卡仅保留「登录 OpenCode / 稍后设置」两按钮；删除中间提供商选择/刷新入口；`preferredOpenCodeGoAuthMethodIndex` 在有方法目录时按浏览器 OAuth > OAuth > API key 选择首选方法，无目录时使用 `openProviderAuth` 的 api-key 回退。
  - 三 Agent 共享 `AuthCardHeader`/状态徽章/两按钮交互形态；仍全部可跳过且可稍后重连；成功回调只刷新真实 provider/model 目录与真实限额。
- **自动化测试**：Onboarding Store/State/Gate/Sync 测试覆盖旧键迁移与完成态；`V1OnboardingAccountSteps` 接线通过编译与模拟器真实弹窗验证。
- **真实运行证据**：测试 AVD `05-onboarding-auth.png/.xml` 显示 OpenCode 卡片仅 `Sign in to OpenCode` + `Set up later`；`06-onboarding-opencode-signin.png/.xml` 点击后直接弹出「Sign in to OpenCode / API key / Continue / Cancel」真实弹窗（无提供商中间选择页）；`08-onboarding-summary.png` 汇总账号跳过与真实运行时就绪。
- **最终验收状态**：**通过（UI/接线）**。Codex/Antigravity 的真实 OAuth/授权码登录与 OpenCode Go 真实凭据连接成功闭环仍需用户凭据；未在最终设备输入真实 key 或完成外部 OAuth。

## 4. Composer 加号只能添加附件，移除模型/工作区/项目

- **现象**：Home 与 Chat 的加号会打开包含附件/模型/工作区的混合扩展面板；用户要求加号只做附件选择。
- **根因**：旧 Composer 扩展菜单把 `onAttach`/模型/工作区入口混在同一个 plus ACTION；Workspace/Model 被收进扩展 Sheet。
- **源码调用链**：`core/designsystem/.../MProgressiveComposer.kt`（`MComposerUiState` 状态机与 plus 按钮仅 `onAttach`）→ `V1HomeScreen`（`onAttach = actions.onAttachFiles` → root `homeAttachmentPicker.launch("*/*")`）→ `V1ChatRoute`（`onAttach = { attachmentPicker.launch("*/*") }`，Model 使用独立 composer 胶囊 `onOpenModelChip`，Workspace 使用顶栏独立 `Folder` 按钮/Sheet）；Bots 聊天复用 `V1ChatRoute`。
- **修复方案**：删除 Home/Chat/Bots 加号混合扩展面板；加号只调真实系统文件选择器；模型/工作区保留独立明确入口（模型胶囊 + 顶栏 Folder 按钮/工作区 Sheet），不牺牲旧能力。
- **自动化测试**：`core:designsystem` 23 项（含量 Composer 状态机/交互测试）；`feature:shell:testDebugUnitTest` 52 项含 Home 发送/空输入/10 卡/侧边栏；`feature:shell:connectedDebugAndroidTest` 17 tests / 0 failed。
- **真实运行证据**：测试 AVD `11-home-composer-focused.png/.xml` 聚焦后只显示 `Add attachment` 加号、模型胶囊、发送按钮，无混合扩展面板；点击加号直接打开系统 `com.google.android.documentsui/.picker.PickActivity`（`12-plus-opens-attachment-picker.png`，随后返回 `MainActivity`）；Chat 聚焦态 `16-chat-focused-draft.png/.xml` 同样只有 `Add attachment` + 模型胶囊 + 发送；真实设备 `30-real-device-home-shell.png/.xml` 折叠 Composer 只暴露 `添加附件` 加号。
- **最终验收状态**：**通过**。

## 5. 修复未聚焦强制展开，建立明确 Composer 状态机

- **现象**：Composer 在未聚焦或空闲时会被强制展开/露出多行与多余控件；状态与点击/键盘行为依赖零散布尔值。
- **根因**：旧 Composer 只有 `focused` 粗粒度判断，发送/运行/附件/模型点击/键盘切换时强制 `focus` 或在非聚焦时仍按展开布局绘制，缺少可测状态转换。
- **源码调用链**：`MProgressiveComposer.kt`（纯 `MComposerUiState` / reducer：collapsed-unfocused、focused-expanded、content-preserved states；`canSend`/`isRunning`/`hasAttachments`/focus 事件）→ `V1HomeScreen`/`V1ChatRoute`（发送、点击模型芯片、切换模型/选工作区前 `focusManager.clearFocus()`；空闲不再强制展开；运行中 Stop 保留 Composer 而不跳模型选择器）。
- **修复方案**：
  - 明确状态机与纯 reducer；未聚焦且无内容为紧凑单行胶囊；点击输入框聚焦展开，顶部/发送区平滑展开；有未发送内容时保留内容并保持可编辑，不强制自动聚焦。
  - 点击模型/发送/附件/工作区等非输入动作时清理焦点；运行中 Stop 不弹出模型选择器。
- **自动化测试**：`core:designsystem` 23 项（含 `MProgressiveComposerStateTest` 等）；Shell 52 项与 17 项 Compose 仪器测试通过（Home 空/空白不可发送、输入发送清理、侧边栏/抽屉 back 顺序等）。
- **真实运行证据**：测试 AVD `09-home-shell.png/.xml` 未聚焦 Home 仅问候语 + 单行胶囊（无模型/常驻标签）；`11-home-composer-focused.png/.xml` 聚焦后展开且 `mInputShown=true`、底部导航隐藏；`16-chat-focused-draft.png/.xml` Chat 聚焦展开；`18-chat-after-tab-switch.png/.xml` 键盘关闭后内容保留、底部导航恢复；`15`/`16` 显示模型点击不强制切换会话。
- **最终验收状态**：**通过**。

## 6. 统一模型选择器增加右下角固定「确认」并事务提交/取消/失败保留

- **现象**：选择模型/预设/运行时即时生效，误触会立即改当前会话；缺少统一确认按钮与失败保留草稿。
- **根因**：旧 `V1ModelPickerSheet` 每个选项直接回调 `onSelectRuntime/onSelectModel/...`；Home 概览仍走即时回调；没有提交事务、应用错误态或目标 Runtime 预览。
- **源码调用链**：`feature/shell/.../V1ModelPicker.kt`（`V1ModelPickerSheet` → `V1TransactionalModelPickerSheet`：本地 `V1ModelPickerDraft`、`remember(state.runtimeId)`、`V1PickerConfirmButton` 固定右下角、`applying/applyError`、预览运行时刷新走 `onPreviewRuntime`）→ `V1ModelPickerTransaction.kt`（`v1EvaluateModelPickerDraft`/`v1ConfirmModelPickerDraft`/`v1InitialModelPickerDraft`）→ `V1HomeScreen`（`home.modelPickerCommitToken` 成功后关 Sheet，dismiss 调 `onCancelModelPicker`）→ `MCodeV1App`（Home 事务状态机 `homeOverviewApplyInFlight/Error/CommitToken/pendingHomeOverviewConfig`，预览 `catalogRepository.previewCatalog`，跨 Runtime 等新 Home ViewModel 应用）→ `V1ChatRoute`（`sessionController.syncCommitted/beginPicker/confirm/cancelPicker`，`buildV1PreviewRuntimeCatalogs`、`v1ModelPickerDraftToChatConfig`，Applied/Switched 更新 prefs 关 Sheet，Failed 保留 Sheet+草稿+applyError）。
- **修复方案**：
  - 所有草稿编辑仅改本地 draft，不触发旧即时回调；运行时切换只加载目标 Runtime 真实目录预览，不调用 `app.selectRuntime`。
  - 右下角固定「确认」胶囊（随导航栏/IME padding 悬浮），`applying` 时禁用并显示进度；校验/预览错误给出原因；失败保留草稿与 Sheet；取消清理 draft/error 不改会话。
  - 事务模式通过 `V1ModelPickerActions.onConfirm != null` 启用；Home/Chat 根均已接线；旧即时路径仅保留兼容未接调用者。
- **自动化测试**：`V1ModelPickerTransactionTest` 16 项、`V1ModelPickerLogicTest` 7 项、`V1ChatPickerMappingTest` 5 项、`V1ChatSessionControllerTest` 8 项全部通过；`feature:shell:connectedDebugAndroidTest` 17 tests/0 failed。
- **真实运行证据**：
  - 测试 AVD Home 事务 Sheet（`13-home-transactional-picker.png/.xml`）与 Chat 事务 Sheet（`17-chat-transactional-picker.png/.xml`）均显示右下角固定 `Confirm` 文本/胶囊；按返回取消后 Home 保持原状（`14`），Chat 草稿 `draftkeep` 保留且未新建会话（`17` 取消后与 `19` 确认后对比）；点击 Confirm 后 Sheet 关闭、仍停留在原会话/草稿保留（`19-chat-picker-confirm-keeps-draft.png/.xml`）。
  - 真实设备 `emulator-5554` 打开统一 Sheet：OpenCode Go 真实模型目录 + `确认` 固定右下角 [902,2216][974,2268]（`36`）；点击 Codex 行后 Sheet 变为 `Codex · 已连接 · 0.179.0` 与真实 Codex 模型预览，未切换活动 Runtime（`37`）；按返回取消后回到 Home 且模型仍为 `DeepSeek V4.1 Flash 1214 / 低`，未提交（`38`、`39`）。
- **最终验收状态**：**通过**。失败保留草稿/错误由事务单测与根状态机覆盖；真实设备验证了预览+取消，提交成功在测试 AVD 验证。

## 7. 切换模型不意外创建新对话；同 Agent/跨 Agent 保留会话、历史、草稿、附件、成果

- **现象**：旧版切换模型/Agent 改变 Runtime 时 `ChatViewModel` 按 Runtime 重建，当前会话消失、历史/草稿/附件/成果丢失或进入新对话；跨 Agent 缺少显式连续性交接。
- **根因**：v1 根按 Runtime 创建独立 `ChatViewModel`，未迁移旧版 `pendingContinuation/continueFrom` 交接；模型选择器即时触发 `app.selectRuntime` 与各配置回调；缺少原子配置应用与运行中拒绝切换。
- **源码调用链**：`V1ChatModelConfig` + `ChatViewModel.validateModelConfiguration/applyModelConfiguration`（原子校验并回滚，运行中拒绝）→ `V1ChatSessionController`（`syncCommitted/beginPicker/chooseRuntime/chooseConfig/confirm/consumeAndApply/captureContinuation`）→ `MCodeV1App`（`homeSessionController`/`botsSessionController` 稳定 remember；`onAutoAcceptPermissionsChanged` 回调；`SessionChainTracker.onDeleteSuperseded` 物理清理 hook；`LaunchedEffect(homeChatViewModel/botsChatViewModel)` 调 `consumeAndApply` 同步 prefs/`homeContextConfigured`；`homeChatActive`/双上下文）→ `V1ChatRoute`（`restoredDraft` 恢复输入、`findV1ModelForDraft`、`applyV1ModelConfigToPreferences`、切 Runtime 后新 VM 交接）→ `SessionContinuityRepository`/`DraftRepository`。
- **修复方案**：
  - 同 Runtime 确认走 `applyModelConfiguration` 原子应用；失败回滚不改状态、不新建会话；运行中确认返回 `当前回复生成中，请完成后切换模型` 且不动任务。
  - 跨 Runtime 确认捕获会话消息/标题/目录/草稿/附件/图片预览/待替换会话链，排队 `PendingChatContinuation` 后调用 `selectRuntime`；目标 Runtime 新 VM 就绪后 `consumeAndApply` 调 `continueFrom` 并把可见对话与配置带入；首次发送时才将旧会话标记 superseded 并物理删除，清理 effort/continuity/draft/message-search cache 后刷新目录。
  - `restoredDraft` 恢复被交接草稿；`applyV1ModelConfigToPreferences` 同步全局默认；`SessionChainTracker` hook 注册在根。
- **自动化测试**：`V1ChatSessionControllerTest` 8 项（跨 Runtime 交接/链式切换/取消无变化/运行中拒绝/失败不改状态/预览失败隔离/重启恢复/草稿附件）、`ChatViewModelModelConfigTest` 7 项、`ChatSessionSwitchTest` 15 项、`SessionHandoffTest` 10 项（修正陈旧 `AndCode` 期望为当前 `MCode` 头）、`RuntimeCatalogPreviewTest` 4 项、`V1ChatPickerMappingTest` 5 项全部通过。
- **真实运行证据**：测试 AVD `19-chat-picker-confirm-keeps-draft.png/.xml` 在 Chat 确认模型配置后仍停留原 Chat、草稿 `draftkeep` 保留、未新建会话；`17` 取消后亦保留；真实设备预览 Codex 后取消未改变活动 Runtime/默认模型（`37`–`39`）。
- **最终验收状态**：**通过（核心与根接线）**。跨 Runtime 的真实发送/旧会话物理删除未在真实设备执行（为保护 `emulator-5554` 用户真实配置与会话，且测试 AVD 无真实模型凭据）；由 8 项控制器 + 7 项 ChatViewModel 事务测试与 15 项会话切换测试覆盖。

## 8. Application Shell 持久化（底部导航 + 统一聊天上下文 + Tab 状态保留）

- **现象**：旧版聊天/引导/设置切换会离开底部导航；切 Tab 重建 ChatViewModel 导致历史、草稿、附件、运行任务或配置丢失；滚动位置重置。
- **根因**：v1 根曾把 Chat 作为独立 NavHost 路由 `ROUTE_CHAT`；底部导航由每个页面各自绘制；聊天 ViewModel 与 Tab 状态未 hoist；根导航回调存在被 Compose 记忆化/捕获的陈旧状态。
- **源码调用链**：`V1ShellScreen.kt`（持久 `MBottomNav`、`V1ShellTab`、`homeChatContent`/`botsChatContent` slot、`SaveableStateHolder` + `HOME_OVERVIEW/HOME_CHAT/BOTS_LIST/BOTS_CHAT/MORE` 稳定 key、`V1ShellLayout.bottomInset/bottomNavVisible`、IME 时隐藏底栏并减小 inset）→ `MCodeV1App.kt`（移除 `ROUTE_CHAT`；`homeChatViewModel` `v1-chat-home-*` 与延迟创建的 `botsChatViewModel` `v1-chat-bots-*` 存 Activity ViewModelStore；`selectedTabKey` 状态提升；双上下文 runtime 恢复；`selectShellTab` 读实时 `selectedTabKey` 并同步 `app.runtimeRegistry.selected`；`V1ChatRoute` 滚动 `lastTotalItems/scrollSession` 用 `rememberSaveable` 保存）→ `V1ChatRoute.kt`（slot 包装 `padding(bottom=bottomInset)` 避免底部导航遮挡；Shell 已消费 nav/IME inset）。
- **修复方案**：
  - 底部导航只由 `V1ShellScreen` 绘制一次，Home/Bots/群聊/普通聊天都在 slot 内；Tab 选中状态由根持有并传入；各 Tab slot 用 `SaveableStateProvider` 保存；关闭聊天时清理该聊天 slot 状态。
  - 两个独立聊天上下文分别保存历史/任务/配置/草稿，不因切 Tab 重建；切 Tab 只恢复该 Tab 的 runtime，不覆盖另一上下文。
  - **真机实测发现并修复**：`selectShellTab` 捕获旧 `selectedTab` 导致从 Bots/More 点 Home 总被当作重选 Home 而返回并误 `exitHomeChat`；改为读取实时 `selectedTabKey`/`app.runtimeRegistry.selected.value`，并把传向 Shell 的局部函数引用改为显式 lambda，避免陈旧回调捕获。另修正 Espresso 返回键测试对系统对话框窗口焦点的依赖（通过 Activity `onBackPressedDispatcher` 派发同一返回事件，不弱化断言）。
- **自动化测试**：`feature:shell:testDebugUnitTest` 52 项通过（`V1ShellLayoutTest` 5、`V1ModelPickerTransactionTest` 16、`V1ModelPickerLogicTest` 7、`V1MoreLayoutTest` 11、`V1SidebarModelTest` 13）；`:feature:shell:connectedDebugAndroidTest` **17 tests / 0 failed**（含 `chatSlotDraftSurvivesTabSwitchAndClearsWhenChatCloses`、`chatSlotsReplaceTabContentAndKeepBottomNavVisible`、`shellTabSelectionIsHoistedAndControllable`、`drawerConsumesBackBeforeActiveChatSlot` 等；隔离 AVD `MCode_Test_API37` 上执行）。
- **真实运行证据**：
  - 测试 AVD：Chat 中已有草稿 `draftkeep`（`16`）→ 切 More → 切回 Home 仍为同一 Chat、`draftkeep` 保留、底部 Home/Bots/More 可见（`18-chat-after-tab-switch.png/.xml`）；退出 Chat 后再点 Home 回概览；群聊中 `teamdraft` 切 More→Bots 仍为同一群聊且草稿保留、底部导航可见（`23`）。
  - 真实设备 `emulator-5554`：最终 APK 启动 Home Shell 显示 Home/Bots/More（`40-final-real-device-home.png/.xml`），点 Bots 显示保留的 `测试` Bot（`41-final-real-device-bots-ui.xml`），再点 Home 正常回概览；`31-real-device-bots` 保留数据；`30` 底部导航不遮挡 Composer。
- **最终验收状态**：**通过**。

## 9. Bots 删除重复创建入口、真正实现多 Bot 群聊

- **现象**：Bots 列表内部还有“创建新的 Bot”行/空态按钮，和顶部 `+` 重复；基线无多 Bot 群聊能力。
- **根因**：早期 `V1BotsScreen` 为占位/单 Bot 流程放了多个创建入口；群聊领域模型、持久化、编排执行与 UI 缺失。
- **源码调用链**：
  - 入口：`V1BotsScreen.kt`（仅保留顶部 `+` 菜单：Create Bot / Create group chat；删除列表内创建行与空态按钮；空态文案指向 `+`；新增 Group chats 列表）→ `V1ShellModels.kt`（`V1BotGroupSummary`、`botGroups`、`onOpenBotGroup/onCreateBotGroup`）→ `MCodeV1App.kt`（`rememberBotGroupService(app)`、收集 `groups/runStates` 构造摘要、`onCreateBotGroup` 打开编辑器路由、`onOpenBotGroup` 打开 Bots slot 内群聊）。
  - 群聊：`core/model/BotGroupModels.kt`；`app/v1/bots/group/` 的 `BotGroupRepository`（`files/bots/groups.json` 原子写+`.bak` 恢复+损坏隔离+锁+校验清理+重启中断转 FAILED）、`BotGroupMentions`、`BotGroupPromptComposer`（组上下文只作附加会话上下文，不写私有记忆）、`BotGroupOrchestrator`（顺序/并行、@/广播/后续轮次上限/超时/取消/重试/状态持久化）、`BotGroupService`、`RuntimeBotGroupTurnExecutor`（按 Bot 当前 Agent 匹配 Runtime，真实会话/流式/工具/审批/取消）、`V1BotGroupEditorRoute`、`V1BotGroupChatContent`（嵌入 Bots Tab slot，不自带主题/全屏路由）、`V1BotGroupChatRoute`。
  - 根路由：新增 `ROUTE_BOT_GROUP_EDIT` 编辑器；群聊在 `botsChatContent` 内由 `activeBotGroupId` 互斥接管 Bots slot（与 `activeBotBotId` 互斥）；`onBack` 回 Bots 列表；顶部 `+` 与群聊编辑器 `onOpenCreatedChat` 回 Shell 群聊。
- **修复方案**：单一顶部 `+` 创建菜单与群聊列表；完整群聊领域/持久化/编排/执行器/编辑器/聊天 UI；群聊嵌入持久 Shell，底部导航保持可见、运行状态在跨 Tab 保留、退出返回 Bots 列表；删除 Bot 时自动移除群成员并丢弃不足 2 人群组；重启将 QUEUED/RUNNING/PENDING_APPROVAL 消息标记为可重试 FAILED。
- **自动化测试**：Bots/群聊定向 59 项全部通过（`BotPromptBuilderTest` 8、`BotRepositoryTest` 16、`BotGroupMentionsTest` 6、`BotGroupOrchestratorTest` 14、`BotGroupPromptComposerTest` 2、`BotGroupRepositoryTest` 10、`BotGroupRuntimeResolverTest` 3；另 `BotScheduleExecutionTest` 等 61 项调度测试通过）；Shell 17 项仪器测试含 Bots 空态/菜单/群聊入口；模块边界 PASS。
- **真实运行证据**：
  - 测试 AVD `20-bots-empty.png/.xml`：空态仅提示点右上角 `+`，无重复创建行/按钮；`21-bots-plus-menu.png/.xml`：顶部 `+` 菜单两项 `Create Bot` / `Create group chat`。
  - 真实创建 Alpha/Beta 两个 Bot（列表显示 2 Bots）；`Create group chat` 打开编辑器（名称、成员、顺序、顺序/并行、轮次/超时、@ 提示），保存后打开 `Team · 2 Bots · Alpha · Beta` 群聊，**位于 Bots Tab Shell slot 内、底部 Home/Bots/More 完整可见**（`22-group-chat-in-shell.png/.xml`），有 @Alpha/@Beta 提及、广播切换、接收人预览与 Send；输入 `teamdraft` 切 More→Bots 后草稿与群聊保留（`23`）；退出返回 Bots 列表显示 `Group chats / Team / Alpha · Beta`（`24`）。
  - 真实设备 `emulator-5554` 保留数据：Bots 显示原 `测试 · OpenCode`（`31`），顶部 `+` 菜单含 `创建 Bot/创建群聊`（`32`），未改动原 Bot。
- **最终验收状态**：**部分通过**。入口、群聊完整实现、持久化/编排单测、Shell 内群聊与多 Bot 创建/草稿保留/退出返回已实测；`RuntimeBotGroupTurnExecutor` 的真实 Runtime 多 Bot 回合未在带真实凭据/Agent 环境完成端到端发送（测试 AVD 无凭据，真实设备用户数据保护未新建群聊）；无交互式 headless 审批 UI：auto-accept 关闭时明确返回 `PENDING_APPROVAL` 并允许重试。

## 10. More 保持一屏 10 卡并重做精致视觉与层级

- **现象**：More 卡片依赖大间距/机械 `Spacer(weight)` 留白，层级粗糙，但需保持一屏 10 卡。
- **根因**：旧卡片布局用固定大间距和剩余高度均分，缺少统一卡片高度计算与紧凑视觉层级。
- **源码调用链**：`V1MoreScreen.kt`（紧凑头部、10 卡网格、长按置顶、滚动降级）→ `V1MoreLayout.kt`（纯 `metrics/orderCards` 计算，2×5 行高/间距/字号缩放处理）→ `MCodeV1App.kt`（真实摘要：项目数、可用运行时数、已安排数、环境版本；`morePinned` 持久化）。
- **修复方案**：移除机械弹性留白，卡片改为 44dp 图标色块 + 标题 + 单行状态、24dp 圆角、柔和边框与按压反馈、精简搜索头部；保留一屏 10 卡与紧凑/大字号滚动降级；长按置顶/取消持久化。
- **自动化测试**：`V1MoreLayoutTest` 11 项 + `feature:shell` 52 项含 More 10 卡/禁用/长按置顶重排点击；Compose 仪器测试 17 项含 `moreTabShowsAllTenCardsWithoutScrolling` / `moreTabLongPressTogglesPinAndPinnedCardMovesFirst` 通过。
- **真实运行证据**：测试 AVD `10-more-one-screen.png/.xml` 1080×2400 首屏 10 卡全部可见；真实设备 `34-real-device-more-one-screen.png/.xml` 同一屏显示 Agent(3 个可用)、项目(1 个项目)、文件、订阅、终端、Git、已安排(0)、MCP/技能、环境(Linux 就绪 1.19.6)、设置，底部导航可见无滚动；`24` 为带群聊数据的 Bots 列表。
- **最终验收状态**：**通过**。

## 11. 全局 Design System 统一

- **现象**：v1 页面仍有旧蓝紫强调色/Material 默认色回退、按钮无按压反馈、品牌图标不统一、浅深色密度不一致。
- **根因**：`MCodeColors/MCodeTheme` 沿用旧强调色且 Material `lightColorScheme/darkColorScheme` 未映射全部槽位；按钮缺 interactionSource/ripple；Agent 图标未入设计系统。
- **源码调用链**：`core/designsystem/.../theme/MCodeColors.kt` + `MCodeTheme.kt`（单色 light accent `#111114` / dark accent `#F5F5F7`，语义/分类色保留；Material 全槽位映射去掉默认蓝紫）→ `MCodeButtons.kt`（按压态/统一圆角/尺寸）→ `MProgressiveComposer.kt`/`AgentBrandIcon.kt` → 全部 v1 屏幕通过 `MCode.colors/typography/spacing/radii/sizes` 取 token；`docs/v1/04-ui-ux-design-system.md` 同步更新。
- **修复方案**：单色黑白灰强调体系、Material 全槽位映射、统一按钮按压反馈、品牌组件入 core、设计 tokens/组件测试、所有新页面（More/模型选择器/品牌/Onboarding/群聊/Bot 编辑等）改用 token。
- **自动化测试**：`core:designsystem:testDebugUnitTest` **23 tests / 0 failed**（Token/主题/Composer 状态机/AgentBrand 等）；`LegalDisclosureComplianceTest` 16 项；Compose Shell 17 项含 `darkThemeRendersShell`。
- **真实运行证据**：测试 AVD 深色系统模式启动新 APK 进入 Welcome 6 步（`27-dark-theme.png/.xml`）；浅色全套 01–24 与真实设备 30–41 页面显示统一中性表面/边框/底栏/卡片；模型选择器三 Agent 品牌图标（`36`）。
- **最终验收状态**：**通过**。Material3 固定色槽位因当前 1.3.1 工厂不支持未映射，已在 `04`/`12` 登记，后续升级 Material3 需补齐；不将默认蓝紫回退带入当前页面。

## 12. 建立可信回归测试与验收体系

- **现象**：并行工作流各自只跑过局部测试；合入主分支后根接线未统一编译/回归，真实设备曾存在未发现的根回调 bug；部分旧测试期望陈旧。
- **根因**：缺少集成后的统一验收命令、证据目录与逐项验收记录；部分 Compose 仪器测试依赖 Espresso 窗口焦点而非业务断言。
- **源码/测试调用链**：新增/更新测试位于 `app/src/test/java/com/movn/mcode/v1/{onboarding,chat,bots,bots/group,more}/`、`feature/shell/src/test/...`、`feature/shell/src/androidTest/.../V1ShellScreenTest.kt`、`app/src/androidTest/.../V1ProductSmokeTest.kt`、`core/designsystem/src/test/...`；根修复 `selectShellTab` 实时状态读取 + Shell 回调 lambda 化；`V1ShellScreenTest.drawerConsumesBackBeforeActiveChatSlot` 改为 Activity `onBackPressedDispatcher` 派发返回，保持“抽屉先消费返回、聊天 slot 后消费”的相同断言；`SessionHandoffTest` 旧 `AndCode` header 期望修正为当前 `MCode`。
- **修复方案**：主分支统一编译 + 模块边界 + 定向单测 + 隔离 AVD 仪器测试 + 真实设备保留数据验证 + 证据目录 + 本报告逐项验收表；不删除测试、不降低断言、不用静态分析替代真机操作；明确披露旧 Windows 全量基线失败与外部凭据阻塞。
- **自动化测试结果（最终代码）**：
  - 模块边界 `verifyV1ModuleBoundaries`：**19 passed / 0 failed（PASS；覆盖 7 个真实模块）**。
  - 模块单测：`core:model` **NO-SOURCE**、`core:common` **5**、`core:designsystem` **23**、`feature:shell` **52**，全部 0 failed（原 `runtime:api` 12 / `runtime:orca` 59 项随 ADR-0006 清理移除）。
  - `:app:testFdroidDebugUnitTest` 定向过滤（`com.movn.mcode.v1.*` + `ChatViewModelModelConfigTest` + `ChatSessionSwitchTest` + `SessionHandoffTest` + `RuntimeCatalogPreviewTest` + schedule + `OnboardingGateTest` + `LegalDisclosureComplianceTest`）：**264 tests / 0 failed / 0 errors / 0 skipped**。
  - 合计原生定向单测 **344 passed / 0 failed**（原双 Runtime 71 项已移除）。
  - 隔离 AVD `MCode_Test_API37`（端口 5556，`ANDROID_SERIAL=emulator-5556`）：`:feature:shell:connectedDebugAndroidTest` **17 tests / 0 failed**；`:app:connectedFdroidDebugAndroidTest` **1 test / 0 failed**（`V1ProductSmokeTest`）。全程未在 `emulator-5554` 运行 connected test。
  - 编译：`:app:assembleFdroidDebug "-Pandcode.fdroidBuild=true"` 成功；`:app:compileFdroidDebugKotlin`、`:app:compileFdroidDebugAndroidTestKotlin`、`:feature:shell:compileDebugAndroidTestKotlin` 均通过。
  - 旧 app 全量 Windows 单测基线（上一轮记录）仍有 76 项环境/既有失败；本轮未删除/弱化测试、未宣称其通过，报告仅将本轮原生定向 344 项作为回归结论。
- **真实证据目录**：`v1-evidence-20261220-v3\` 下含 01–41 截图、对应 UI 树 XML、`automated-test-summary.txt`、测试结果 XML 摘要、真实设备安装前后/最终数据清单（仅文件名/大小/时间，无凭据内容）、`final-state.txt`；真实设备安装日志/UI 证据均由实际设备操作生成。
- **最终验收状态**：**通过**（含旧基线失败与外部凭据限制披露）。

## 13. 三 Agent 完整闭环、旧功能无损迁移与架构收口

- **现象/差距**：真实三 Agent 凭据端到端与旧版全部设备能力签核尚未完成；原 Orca Runtime 集成路线已按 ADR-0006 正式终止。
- **已有推进与源码调用链**：
  - 按 [ADR-0006](adr/0006-native-runtime-only.md) 完成 Orca Runtime 路线清理：删除 `runtime:api`、`runtime:orca` 模块/测试/依赖，清理 `core:model` 中仅供双 Runtime/Orca 使用的模型与 `SecretRedactor` 的 Orca 专属规则，移除 Orca 专属文档与验收项；历史研究保留在 Git `6fbab60` 及之前提交；MCode 原生三 Agent、Bots/群聊、远程连接、定时任务与持久化能力完整保留。
  - 原生 Runtime 为唯一正式架构：真实设备 `emulator-5554` 的统一模型选择器显示 **OpenCode 1.19.6 / Antigravity 1.6.1 / Codex 0.179.0 三个运行时均为 Connected**，OpenCode Go 真实提供商/模型目录可读且当前模型为真实 `DeepSeek V4.1 Flash 1214`（`36`）；Codex 真实模型目录预览可读（`37`）。
  - 旧版底层 `RuntimeRegistry`/`ChatViewModel`/`SettingsViewModel`/`BotRepository`/`Schedule*`/`Session*`/`DraftRepository`/`TurnArtifacts` 等全部继续复用；旧数据 `files/artifacts`、`files/bots/bots.json`（测试 Bot）、`files/catalog-cache`、`files/runtime`、`shared_prefs`（含真实账号与会话状态）在最终 `adb install -r` 后保持完好（`real-device-baseline-listing.txt`、`real-device-final-listing.txt`）；旧 Onboarding 完成态继承不重弹；侧边栏保留真实会话 `打招呼问候` / `打招呼` / `你好`（`33-real-device-sidebar-preserved-ui.xml`）。
- **未完成/阻塞（诚实披露）**：
  1. **真实凭据闭环**：未在最终设备输入真实 OpenCode API Key/OAuth、Codex ChatGPT/API Key、Antigravity Google 授权码；跨 Runtime 真实发送、真实凭据多 Bot 群聊回合、三 Agent 工具/交付/重启完整闭环待用户凭据环境验证。
  2. **旧能力逐项设备签核**：TTS/唤醒词真机、ADB 实机配对、Android 控制/无障碍/悬浮窗、GitHub 完整登录、Chat 麦克风语音输入、旧迁移矩阵逐项设备签核仍待继续；仅 x86_64 API 37 模拟器验证，未覆盖 ARM64 真机与 Android 8/10/12/14/16 矩阵。
  3. **品牌法务**：Codex Blossom 组合/裁剪与 Antigravity 官方 PNG 使用限制按 `12`/`TRADEMARKS.md` 由发布前品牌/法务复核。
- **最终验收状态**：**部分/持续**；本轮产品体验 12 项已完成可验证闭环并保留真实用户数据，Orca 路线清理已完成，外部凭据完整闭环不宣称通过。

## 14. 最终交付设备状态与复现

- `emulator-5554` 保留用户真实数据完成最终 `adb install -r`：**Success**；安装前后 `files/artifacts`、`files/bots`、`files/catalog-cache`、`files/runtime`、`shared_prefs` 清单一致（除 `profileInstalled` 更新时间），前台 `com.movn.mcode/com.yugahashimoto.andcode.MainActivity`，Home Shell 正常、未重新弹出 Onboarding；最终包 `versionName=0.1.6`。
- 独立测试 AVD `MCode_Test_API37` 仅用于本轮全新安装 Onboarding/旧键迁移/UI/群聊/深色/connected 测试；其数据未混入真实设备。
- 可复现命令：
```powershell
$env:JAVA_HOME='D:\Program\Android\jdk-17'
$env:PATH="C:\Users\14500\AppData\Local\Temp\opencode\python312;$env:PATH"
.\gradlew.bat verifyV1ModuleBoundaries :core:model:test :core:common:test :core:designsystem:test `
  :feature:shell:test `
  "-Pandcode.fdroidBuild=true" --console=plain
.\gradlew.bat :app:testFdroidDebugUnitTest --tests "com.movn.mcode.v1.*" `
  --tests "com.yugahashimoto.andcode.feature.chat.ChatViewModelModelConfigTest" `
  --tests "com.yugahashimoto.andcode.feature.chat.ChatSessionSwitchTest" `
  --tests "com.yugahashimoto.andcode.feature.chat.SessionHandoffTest" `
  --tests "com.yugahashimoto.andcode.data.repository.RuntimeCatalogPreviewTest" `
  --tests "com.yugahashimoto.andcode.feature.schedule.*" `
  --tests "com.yugahashimoto.andcode.data.schedule.*" `
  --tests "com.yugahashimoto.andcode.OnboardingGateTest" `
  --tests "com.yugahashimoto.andcode.compliance.LegalDisclosureComplianceTest" `
  :app:compileFdroidDebugAndroidTestKotlin :feature:shell:compileDebugAndroidTestKotlin `
  "-Pandcode.fdroidBuild=true" --console=plain
.\gradlew.bat :app:assembleFdroidDebug "-Pandcode.fdroidBuild=true" --console=plain
# 仅隔离测试 AVD 可运行 connected tests（避免触碰 emulator-5554 用户数据）：
$env:ANDROID_SERIAL='emulator-5556'
.\gradlew.bat :feature:shell:connectedDebugAndroidTest --console=plain
.\gradlew.bat :app:connectedFdroidDebugAndroidTest "-Pandcode.fdroidBuild=true" --console=plain
# 真实设备最终交付只做保留数据安装：
adb -s emulator-5554 install -r app\build\outputs\apk\fdroid\debug\app-fdroid-debug.apk
```
