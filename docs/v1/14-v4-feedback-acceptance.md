# 14 · v4 用户反馈 10 项整改与 Orca Runtime 终止清理验收报告

> 日期：2026-12-20（本机时区）；分支：`CN-Movn/develop/v1.0`（未修改 `master`）。
> 调整前历史基线：`6fbab60`（`6fbab6021c7aab098e6a86d2058530608fc0cfa0`，v3 交付）。
> 本轮提交：`058614e`（10 项 UI/Bot/群聊/聊天整改）、`ee80d2e`（P0 Orca Runtime 终止清理，基于 `6fbab60` 的独立 worktree 提交）、`321760b`（合并清理分支）、`f51a848`（独立审计 P3 修复）。
> 最终交付 APK：`app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk`，`37,411,828` 字节，SHA-256 `BE65479E64D174BB89A81763C6FA510CF1D9CE1603D91403DD024DCE212B45EA`。
> 真实/隔离模拟器证据目录：`D:\Workspace\Orca\MCode\v1-evidence-20261220-v4\`；清理报告与独立审计原始结果：`D:\Workspace\Orca\MCode\v4-baseline\`。

## 0. 验收总览

| 项目 | 验收状态 | 关键证据 |
| --- | --- | --- |
| 1 默认工作区 Download、删除 workspace、仅添加手机文件夹 | **通过** | `WorkspaceFolders`/`RuntimeFolderBrowser`/`WorkspaceViewModel`/Projects/Bot 编辑器/Git/日程过滤；隔离 AVD `01`–`03` |
| 2 删除新对话空白页运行环境/智能体/模型提示方框 | **通过** | `V1ChatRoute.V1ChatEmptyState` 移除信息卡与 `V1EmptyInfoRow`；`04` |
| 3 删除聊天顶栏右上角铅笔「新对话」按钮 | **通过** | `V1ChatRoute.V1ChatTopBar` 移除 `onNewChat`/铅笔按钮与 `startNewChat`；`04`、`05` XML 无该按钮 |
| 4 群聊输入框与普通 Chat Composer 统一 | **通过** | `V1BotGroupChatRoute` 复用 `MProgressiveComposer`、移除外层输入栏与旧按钮；`09` |
| 5 删除群聊底部红框说明文字 | **通过** | 移除 `v1_bot_group_chat_composer_hint`（values/zh-rCN）与调用；`09` XML 无该文案 |
| 6 Bot 默认权限设置为「完全访问」 | **通过（默认路径/UI/单测）** | Bot 对话/群聊/定时任务默认自动允许权限；Bot 编辑页显示「默认权限 / 完全访问」；`08`；真实提问仍诚实等待，不伪造回答 |
| 7 聊天页面及整体元素适当缩小 | **通过** | 默认 UI 字号 16→15；间距/圆角/尺寸 token、按钮/Composer/反馈/聊天时间线与气泡紧凑化；`04`、`05`、`09` + 全量既有测试 |
| 8 删除 @1/@2/广播全部成员/接收人卡片；输入 `@` 自动弹成员列表 | **通过** | `BotGroupMentions.mentionQueryAtEnd/filterMentionMembers/insertMention` + 群聊成员弹层；旧 chips/广播/接收人 UI 与文案删除；`09`–`11` + 单测 |
| 9 重新设计对话气泡并修复 Bot 气泡与头像对齐 | **通过** | 群聊 Bot 卡片改为头像与气泡同一顶部基线的 Row，标题/元信息/正文收敛进气泡；普通聊天用户气泡同步紧凑；`real-device-03-group-chat` + `09` |
| 10 Bot 9 个默认头像 + 1 个随机生成，5 列 2 行 | **通过** | 9 个 icon+color 预设 + 随机按钮，布局实测 5×2；`06`、`07` + `BotAvatarPresetsTest`；旧图标/颜色/自定义头像兼容 |
| P0 正式终止 Orca Runtime 并彻底清理 | **通过** | `runtime:api`/`runtime:orca`、双 Runtime 模型/依赖/文档/R1 验收项删除；ADR-0006；历史留在 Git `6fbab60`；指标见 §11 |
| 独立 SubAgent 二次审计 | **PASS WITH NOTES → 已修复闭环** | 审计确认无 Orca 运行残留/原生能力未回归；两处 P3（ADR-0001 链接、`SecretRedactor` Basic/键值显式测试）已由 `f51a848` 修复 |
| 保留数据真实验证 | **通过** | `emulator-5554` 仅 `adb install -r`，安装 APK 哈希一致，原 Bot 1/2(Codex)、群聊 `ql`、设置/会话/runtime 保留；`real-device-*` 截图/XML/清单 |

## 1. 工作区收敛为 Download + 手机文件夹

- **现象**：项目/工作区页会出现名为 `workspace` 的内部 Linux 挂载条目；「添加工作区」原来可浏览 Linux 根目录/`/workspace`；Bot 新建默认目录可能落到 `/workspace`。
- **根因**：`WorkspaceFolders.visibleWorkspaces` 只隐藏裸 `/workspace`，仍保留 `/workspace/...`、`/root/...` 与已注册旧路径；`RuntimeFolderBrowser` 以 rootfs 为可用前提并可列 `/`/`/workspace`；`WorkspaceViewModel` 文件夹选择器在无手机存储授权时回退到 `/`；`BotEditorState.defaultCreateWorkspace` 优先取 catalog `/workspace`。
- **源码调用链与修复**：
  - `app/src/main/java/com/yugahashimoto/andcode/feature/workspace/WorkspaceFolders.kt`：新增 `isPhoneStoragePath` / `sanitizedDefaultWorkspacePath`；`visibleWorkspaces(..., phoneStorageOnly)` 对本地运行时同时过滤 registered 与 runtime 的非 `/sdcard`、`/storage` 路径；默认路径无效时回退 `/sdcard/Download`。
  - `RuntimeFolderBrowser.kt`：仅列出 `/sdcard`（含 `/storage/emulated/0` 别名）与挂载卷；`/`、`/workspace`、`/root` 一律返回空；`isAvailable` 在仅有手机存储授权时也可用。
  - `WorkspaceViewModel.kt`：本地状态启用 `phoneStorageOnly = localSelected`；`addProject`/`setDefaultWorkspace`/`confirmFolderPicker` 拒绝非手机路径；选择器固定从 `/sdcard` 开始，`Up` 限制在手机存储根，无手机授权时显示授权卡片；`FolderPickerState` 默认路径改为 `/sdcard`。
  - `V1ProjectsSupport.kt`/`V1ProjectsScreen.kt`/`V1ProjectsRoute.kt`：移除根目录/`workspace`/存储卷标签分支；文案统一「工作区 / 其他工作区 / 添加工作区」；默认工作区不再在「其他工作区」重复显示；移除空项目卡片。
  - `V1BotEditorRoute.kt`/`BotEditorState.kt`：本地 Bot 工作区选项 phone-only；新建 Bot 默认目录改为设置默认工作区否则 Download；占位/提示改为 `/sdcard/Download`；`V1GitViewModel.kt`/`V1ScheduleEditor.kt` 同步 phone-only 过滤与默认路径净化。
- **测试**：`WorkspaceFoldersTest` 新增 phone-only 列表断言；`WorkspaceDefaultsTest` 新增手机路径/默认回退断言；`RuntimeFolderBrowserTest` 更新为 root/Linux 路径不可浏览、手机文件夹/别名/隐藏排序/越界路径断言（全部通过）。
- **真实证据**：隔离 AVD `01-workspace-default-download.png/.xml`（默认 Download，无 `workspace` 条目）；`02-workspace-picker-phone-folders.png/.xml`（标题「添加工作区」、路径 `/sdcard（手机存储）`、仅列 Android/DCIM/Documents/Download 等）；`03-workspace-other-documents.png/.xml`（选择 Documents 后显示 `/sdcard/Documents`，仍无 workspace）。
- **验收**：**通过**。

## 2. 删除新对话空白页提示方框

- **现象**：新对话空白页中间有包含「运行环境 / 智能体 / 模型」三行的 Surface 提示方框。
- **根因/修复**：`app/src/main/java/com/movn/mcode/v1/chat/V1ChatRoute.kt` 的 `V1ChatEmptyState` 直接渲染该 Surface 与 `V1EmptyInfoRow`。已删除整个提示方框与 `V1EmptyInfoRow`，保留头像/标题/引导文案和真实连接阻塞 Banner（仅在无法发送时出现），并把空态头像/间距按 §7 紧凑化。
- **测试/真实证据**：隔离 AVD `04-chat-empty-no-pencil.png/.xml` 无 `运行环境`、`智能体`、`模型` 字段；`05-chat-focused-composer` 聚焦态同样不再出现该信息框。
- **验收**：**通过**。

## 3. 删除聊天顶栏右上角铅笔「新对话」按钮

- **现象**：聊天顶栏右上角 Folder 与 Bot 设置之间有一个铅笔图标按钮（原 contentDescription「新对话」），语义不清且与新建会话入口重复。
- **修复**：`V1ChatRoute.kt` 的 `V1ChatTopBar` 删除该 `MFloatingIconButton(Icons.Rounded.Edit)`，移除 `onNewChat` 参数及仅服务它的 `startNewChat` 局部函数；保留工作区按钮、Bot 设置（仅 Bot 模式）与更多菜单。
- **真实证据**：`04-chat-empty-no-pencil.xml` 与 `05-chat-focused-composer.xml` 中顶栏 contentDescription 仅 `打开会话栏`、`Workspace and projects`、`更多操作` 等，无「新对话」按钮节点；页面标题文本「新对话」仍在但无按钮语义。
- **验收**：**通过**。

## 4. 群聊输入框与普通 Chat Composer 统一

- **现象**：群聊底部使用旧 `BotTextField` + `MPrimaryButton` 的独立输入栏，带独立背景、发送/停止按钮与额外区域，与普通聊天 `MProgressiveComposer` 视觉/交互不一致。
- **根因**：`V1BotGroupChatRoute` 的旧群聊 Composer 自绘布局，未复用共享组件。
- **修复**：`app/src/main/java/com/movn/mcode/v1/bots/group/ui/V1BotGroupChatRoute.kt` 移除旧输入栏、`MPrimaryButton`、`broadcastRequested`/`GroupComposerPreview`；改为与普通 Chat 相同的 `MProgressiveComposer`（折叠 48dp 胶囊、聚焦展开、模型/附件区按能力隐藏、统一发送/停止圆钮、同一 10dp 水平/2dp 垂直内边距与间距）；`BotGroupComponents.BotGroupTopBar` 标题/间距/图标尺寸同步紧凑。群聊仍不支持附件，因此不显示加号；运行中显示统一 Stop。
- **真实证据**：`09-group-composer-unified.png/.xml` 中 Composer 为统一胶囊形态（EditText 高度约 48dp 对应像素范围），无旧独立输入栏/发送按钮；`10`、`11` 展开聚焦态使用同一 Composer 展开布局。
- **验收**：**通过**。

## 5. 删除群聊底部说明文字

- **现象**：群聊输入区域底部固定显示「每个 Bot 在各自运行时上回复；群聊记录仅作为共享上下文。」。
- **修复**：删除 `V1BotGroupChatRoute` 中 `v1_bot_group_chat_composer_hint` 文本渲染，并从 `values/strings_v1_bot_group.xml` 与 `values-zh-rCN/strings_v1_bot_group.xml` 移除该字符串；同时更新群聊编辑器内 @ 说明为「输入 @ 自动弹出成员列表」。
- **真实证据**：`09-group-composer-unified.xml` 全文无「共享上下文 / 每个 Bot 在各自运行时」文案；群聊编辑器 `v1_bot_group_mention_hint_body` 已更新。
- **验收**：**通过**。

## 6. Bot 默认权限设置为「完全访问」

- **现象/需求**：Bot 在后台/群聊回合中遇到工具权限审批会被阻塞，用户明确要求 Bot 默认权限为「完全访问」。
- **根因**：原 Bot 无独立权限字段，Bot 对话、群聊执行器、Bot 定时任务都复用全局 `autoAcceptPermissions`（默认 false）；Bot 编辑页也没有权限状态说明。
- **修复**：
  - `app/src/main/java/com/movn/mcode/v1/MCodeV1App.kt`：`chatViewModelFactory(runtime, botMode)` 对 Bot 上下文设置 `shouldAutoAccept = { botMode || prefs.autoAcceptPermissions }`；Home 普通聊天仍遵循用户全局偏好。
  - `V1ChatRoute.kt`：Bot 会话隐藏模型选择器里的权限开关（`supportsPermissions = botId == null && ...`），Bot 配置事务的 `autoAcceptPermissions` 固定为 null，避免误改全局普通聊天的权限偏好。
  - `BotGroupService.kt`：生产 `RuntimeBotGroupTurnExecutor` 传入 `shouldAutoAccept = { true }`，群聊后台回合不再因权限审批停滞（人工取消仍可停止）。
  - `ScheduleExecutionService.kt`：Bot 定时任务默认 `autoAccept = true`；若用户在单个计划里显式选择「始终拒绝/始终允许」，仍尊重该显式覆写。
  - `V1BotEditorRoute.kt`：运行时区域显示「默认权限 / 完全访问 / Bot 对话、群聊与定时任务默认自动允许工具权限，无需逐次确认。」；`V1ScheduleEditor.kt` 对 Bot 计划把默认项显示为「跟随 Bot 默认」并更新说明；`V1ChatPickers.buildV1PreviewRuntimeCatalogs` 增加 `permissionsEnabled`，Bot 预览运行时也不暴露自动允许开关。
- **边界说明**：完全访问自动批准的是Runtime 权限请求（`PermissionAsked` 的 ONCE 自动响应）；当 Agent 主动向用户提出问题（`QuestionAsked`）时，后台仍无法替用户编造答案，群聊会诚实进入等待/失败并可重试，不伪造工具执行或回答。
- **测试/真实证据**：现有 `ChatViewModelTest` 自动批准路径与群聊/调度测试全部通过；隔离 AVD `08-bot-default-full-access.png/.xml` 显示「默认权限 / 完全访问 / Bot 对话、群聊与定时任务默认自动允许工具权限，无需逐次确认。」；Bot 新建默认工作目录同时为 `/sdcard/Download`。
- **验收**：**通过（默认路径/UI/单测）；真实凭据下的 Agent 工具/提问闭环仍受用户凭据环境限制（见 §14）**。

## 7. 聊天页面及整体元素缩小

- **现象**：用户反馈聊天页与 App 整体元素偏大、拥挤。
- **修复**：
  - 默认界面字号从 `16` 调整为 `15`：`AppPreferencesRepository.kt`、`SecureSettingsRepository.kt`；`mcodeTypography` 自身仍按偏好等比缩放，现有字号契约测试保持通过。
  - `core/designsystem/theme/MCodeTypography.kt`：`MCodeSpacing`（如 `screenHorizontal 20→16`、`cardPadding 16→14`、`cardGap 12→10`、`xs 8→6`等）、`MCodeRadii`、`MCodeSizes`（floatingButton `44→38`、chip `40→34`、composerMinHeight `56→48`、bottomNav `64→56`、moreCard `112→96`、botRow `76→64`、botAvatar `52→44`、botAvatarLarge `56→48` 等）整体适度收紧；保留 `touchTarget=48dp` 无障碍触控目标。
  - `MCodeButtons.kt`、`MFeedback.kt`、`MProgressiveComposer.kt`：按钮内边距/图标、Banner、空态图标、Composer 圆角/内边距/多行高度/模型胶囊高度/动作圆钮（40→36）收紧。
  - `V1ChatRoute.kt`/`V1ChatTimeline.kt`/`V1BotGroupChatRoute.kt`/`BotGroupComponents.kt`：顶栏 padding 与头像（34→30）、时间线 padding/间距（16/10→14/8）、用户气泡内边距/圆角、活动/工具/推理/子智能体卡内边距与图标、群聊顶栏/列表间距同步收紧；群聊 Bot 气泡内边距 12×9、正文行距随全局字体。
- **测试/真实证据**：`core:designsystem` 23 项（debug+release）、`feature:shell` 52 项、定向 app 403 项通过；全量 app 单测与既有基线同为 75 项宿主失败无新增。隔离 AVD `04`/`05`/`09` 截图与 XML 可见更紧凑顶栏、48dp Composer 胶囊与消息卡片；性能实测见 §11.4（冷启动中位数 2215→2080 ms，空闲 PSS 中位数 127,417→126,745 KB）。
- **验收**：**通过**。

## 8. 删除旧提及/广播 UI，输入 `@` 自动弹出成员列表

- **现象**：群聊原有 `@Alpha/@Beta` 横向成员 chips、接收人预览卡片、「广播全部成员」开关与默认广播说明；输入 `@` 不会辅助选择成员。
- **根因**：`V1BotGroupChatRoute` 维护 `broadcastRequested`、渲染 `GroupComposerPreview`/chips/旧提示，未实现输入触发态。
- **修复**：
  - `BotGroupMentions.kt` 新增纯函数 `mentionQueryAtEnd`（末尾未完成 `@query`，避免邮箱/空白后误触发）、`filterMentionMembers`（按名称忽略大小写过滤，保持发言顺序）、`insertMention`（用 `@名称 ` 替换末尾未完成提及）；原有 `resolveRecipients` 无 @ 默认全员、显式 @ 定向、@all 等路由逻辑保留。
  - `V1BotGroupChatRoute.kt` 移除 `broadcastRequested` 状态、`GroupComposerPreview`、成员 chips、接收人/广播 UI；`onValueChange` 监听 `mentionQueryAtEnd`，有未完成查询时在 Composer 上方自动显示 `GroupMentionPicker`（头像+名称+Agent），点击候选把 `@query` 替换为完整提及；发送调用 `service.sendUserMessage(groupId, text)`（无 @ 仍按原逻辑发给全部成员）。删除对应的旧字符串（接收者、广播全部、提及 chips、说明等）。
- **测试**：`BotGroupMentionsTest` 新增 1 项覆盖 `@` 触发查询、过滤、插入与解析；原有广播/定向/边界测试保留并全部通过（共 7 项）。真实 AVD `10-group-mention-picker` 输入 `@` 后自动显示 Alpha/Beta；`11-group-mention-inserted` 点击 Alpha 后 EditText 为 `@Alpha `；`09` 确认无 chips/接收人/广播/说明文案。
- **验收**：**通过**。

## 9. 对话气泡重做与 Bot 头像对齐

- **现象**：群聊 Bot 头像在消息顶部单独一行、气泡在其下方加 `padding(start=42.dp)`，视觉上头像与气泡脱离/错位；普通聊天用户气泡偏大。
- **修复**：
  - `V1BotGroupChatRoute.GroupBotMessageCard` 改为 `Row(verticalAlignment = Top)`：30dp 头像在左，气泡作为右侧 `Column` 直接紧邻头像；气泡 `RoundedCornerShape(topStart=6, topEnd=18, bottomStart=18, bottomEnd=18)`，内部统一容纳发送者名称、Agent/模型/时间、状态徽标、跟进轮次/提及、正文、工具 badges、错误 Banner 与重试按钮，头像顶边与气泡顶边对齐，不再使用额外 `padding(start=42.dp)`。
  - `GroupUserMessageCard` 改为右下角紧凑气泡（18dp 圆角、12×8 内边距、0.86 宽度上限、时间在气泡下方），不再重复渲染广播徽标/mention 行；普通聊天 `V1ChatTimeline.V1UserMessage` 同步为 18dp 圆角/12×8 内边距、0.84 宽度上限并收紧时间行。
- **真实证据**：真实用户模拟器 `real-device-03-group-chat.png/.xml`（最终 APK 安装后打开已有群聊 `ql`）展示多条历史 Bot/用户消息：Bot 气泡与 30dp 头像顶部同一基线，历史内容/工具/失败重试完整保留；隔离 AVD `09` 群聊空态/Composer 布局一致。
- **验收**：**通过**。

## 10. Bot 9 个默认头像 + 随机生成（10 个按钮，5 列 2 行）

- **现象**：新建 Bot 原界面把「图标」7 个 pill 与「颜色」6 个 chip 分成两组，缺少可直接点选的头像组合与随机生成。
- **修复**：
  - `BotEditorSupport.kt` 新增 `BotAvatarPreset(id, iconId, colorId, label)`、9 个预设 `BotAvatarPresets`（代码蓝、审查绿、研究紫、架构琥珀、终端青、检索橙、编辑绿、开发紫、安全蓝）与 `randomBotAvatar(currentIconId,currentColorId,Random)`（排除当前组合，保证点击随机明显变化）。
  - `V1BotEditorRoute.kt` 的 `BotIdentitySection` 用 `cells = BotAvatarPresets + null` 分块为 5 列 × 2 行：前 9 格为预设头像按钮（选中显示圆形描边），第 10 格为 Shuffle 图标「随机」按钮；点击预设或随机都会更新 icon/color 并清除旧自定义图片路径；保留自定义头像提示与旧 `BotAvatar(iconId,colorId,customImageRelativePath)` 兼容映射（`canonicalAvatarIconId/ColorId`）。
- **测试/真实证据**：新增 `BotAvatarPresetsTest` 3 项（9 个预设唯一/合法/标签非空；默认第一格 code-blue；随机返回合法且与当前不同/连续两次不同）；隔离 AVD `06-bot-avatar-grid` XML 实测 10 个按钮、两行各 5 个、坐标列宽一致；`07-bot-avatar-random` 点击随机后的截图；旧 Bot 列表/群聊仍正确显示原头像。
- **验收**：**通过**。

## 11. P0 正式终止 Orca Runtime 集成并彻底清理

### 11.1 历史与决策

- 以 `6fbab60` 为调整前基线，未改写 Git 历史；此前 Orca 源码研究、R0 可行性、RPC/E2EE/双 Runtime 实验全部保存在 `6fbab60` 及之前提交。
- 清理在独立 worktree（分支 `agent/v4-orca-cleanup`）完成并提交 `ee80d2e`，再由主分支合并（`321760b`）。
- 新增 `docs/v1/adr/0006-native-runtime-only.md`，修订 ADR-0002（废止）与 ADR-0003/0004/0005；README、01/03/04/05/06/07/08/09/11/12/13 删除失效的 Orca 集成/R1 验收表述，明确：**Orca Runtime 集成路线正式终止、不再推进 R1；MCode 原生 Runtime 是唯一正式运行架构；Orca 仅作为 Bots/群聊/多 Agent 协作的源码研究与设计参考，不是依赖**。当前树删除原 `02-orca-research-and-r0-feasibility.md`、`10-orca-integration-attack.md`（历史可由 Git 查阅）。

### 11.2 依赖分析与清理结果

- 全仓检索确认产品代码（`app/feature/core/agentdisplay/benchmark`）对 `com.movn.mcode.runtime.api.*` 与 `.runtime.orca.*` **零引用**；仅被 `runtime/orca`、自身测试、边界脚本、构建声明和文档引用。产品真实的原生 Runtime 抽象在 `app/src/main/java/com/yugahashimoto/andcode/runtime/**`，完整保留。
- 删除模块：`runtime:api`（9 文件，含 `RuntimeGateway`/`AgentRuntimePort`/`RuntimeSupervisorPort`/`RuntimeLifecycleCoordinator` 等无消费者双 Runtime 端口与测试）、`runtime:orca`（32 文件，全部 Orca RPC/Server/Relay/E2EE/适配器/监督器/连接/测试夹具与测试）；从 `settings.gradle.kts`、`app/build.gradle.kts` 移除 include/依赖；`scripts/verify_v1_module_boundaries.py` 删除双 Runtime 规则，保留 7 个真实模块校验。
- 依赖清理：`fdroidDebugRuntimeClasspath` 外部依赖 238→236，移除 `com.goterl:lazysodium-android:5.1.0`、`net.java.dev.jna:jna:5.17.0`（`jna:5.18.1` 仍由 Vosk 传递保留）；APK 不再包含 `libsodium.so`。
- `core:model` 逐符号清理：删除 `RuntimeBackendKind`（含 `ORCA_LOCAL`）、`RuntimeEngineMode`（含 `ORCA_PRIMARY`）、`RuntimeBackendRef`、`ConversationRef`、`ConversationStatus`、`ConversationSummary`、`UserTurn`、`SessionOptionsPatch`、`ConversationEvent`、`ToolPhase`、`TurnOutcome`、`RuntimeHealth`/`RuntimeLeaseKind`/`RuntimeLifecycleState`、`AgentRuntimeCapabilities`/`CapabilitySupport`/`Capability`；保留实际被 Bots 使用的 `ConversationId`（独立为 `ConversationId.kt`）、`AgentKind`、`BotModels`、`BotGroupModels`；`AccountModels.kt` 移除 `UsageSource.ORCA_ACCOUNTS_RPC`，其余通用账号/用量领域模型按 ADR-0004 保留（当前无产品直接消费者，清理报告已披露，不属 Orca 运行残留）。
- `core:common/SecretRedactor.kt`：移除 `orca://pair` 专项规则，保留通用 Bearer/Basic、query、JSON、key-value 脱敏与 `containsLikelySecret` 检测；测试移除 Orca 用例并按独立审计补强 Basic 与 key-value 显式断言（7/7 通过）。
- 原生能力保留：三 Agent（OpenCode/Codex/Antigravity）原生 Runtime、远程 OpenCode、Bots/群聊/记忆/调度/通知、Session/Event/Tool/Artifact/Memory/后台执行/持久化相关产品代码均未删除；`app/src/main/java/com/yugahashimoto/andcode/runtime/**` 在清理提交中 0 改动。
- 残留检索：当前树产品源码/构建/脚本/资源/测试无 Orca 运行入口/配置/兼容层/资源；仅 `errorCategory`、`WorkspaceSelectorCard`、`waitForUpOrCancellation` 等大小写不敏感子串误报，及 ADR/文档中的明确终止/历史说明。

### 11.3 独立二次审计

- **独立 SubAgent 审计**清理提交 `ee80d2e` 后给出 **PASS WITH NOTES**：确认模块/依赖/模型/文档/测试全部清理、无产品消费者遗漏、原生能力与有效测试未回归、指标独立重算一致、未触碰 UI 文件/master。
- 发现并修复两处 P3（提交 `f51a848`）：
  1. `docs/v1/adr/0001-compose-ui-and-design-system.md` 的相对链接 `adr/0006...` 修正为 `0006-native-runtime-only.md`。
  2. 为 `SecretRedactorTest` 增加 Basic Authorization 与 `api_key=/password:` 键值脱敏显式断言（`core:common` 5→7 项）。
- 审计同时确认 cleanup 报告对 APK 字节差 259 字节/压缩负载下降的说明方向真实；主树重新干净打包后最终 APK 为 `37,411,828` 字节；`ee80d2e` 的基线 APK 未单独归档为已知复现性备注，不夸大清理体积收益。

### 11.4 清理前后指标与性能实测

**源码/依赖/APK 指标（同口径：`git ls-files` `.kt/.kts/.java`、去空行/注释 `.kt` 有效行、`:app:dependencies --configuration fdroidDebugRuntimeClasspath` 唯一外部坐标、`assembleFdroidDebug` 产物）**

| 指标 | 清理前基线 `6fbab60` | 清理提交 `ee80d2e`（纯清理） | 最终交付 `f51a848`（清理+10 项整改） |
| --- | --- | --- | --- |
| Gradle 模块数 | 9 | 7（−2） | 7（−2） |
| Git 跟踪总文件数 | 1049 | 1005 | 1006 |
| 源码文件 `.kt/.kts/.java` | 847（.kt 814 / .kts 11 / .java 22） | 806（.kt 775 / .kts 9 / .java 22） | 807（.kt 776 / .kts 9 / .java 22） |
| `.kt` 有效代码行 | 175,869 | 163,913（−11,956） | 163,989（−11,880） |
| `app` 依赖块直接项目依赖 | 6（含 runtime 2 项） | 4（−2） | 4（−2） |
| `fdroidDebugRuntimeClasspath` 外部依赖 | 238 | 236（−2） | 236（−2） |
| APK 大小 | 40,517,595 字节（v3 交付产物，SHA `71DD97AF...6710A`；同 commit worktree fresh 构建参考 38,017,951） | 38,017,692 字节（同 worktree fresh） | **37,411,828 字节**（主树重新干净打包，SHA `BE65479E...45EA`；相对 v3 基线 −3,105,767 / −7.66%；相对同命令 fresh 基线 −606,123 / −1.59%） |

> 说明：主树初次增量打包曾出现 ZIP 旧条目填充导致 44.4MB 的异常体积，删除产物重新执行 `packageFdroidDebug` 后为 37,411,828 字节，并已通过 `apksigner verify` 与 `zipalign -c 4`。所有数字均为实际文件/命令输出，不作理论推测。

**同条件性能实测（隔离 AVD `MCode_Test_API37`，相同数据状态：已安装 OpenCode 1.19.6、已完成 Onboarding、2 Bot + 1 群聊；`force-stop` 后冷启动 5 次；启动后静置 12s 采集 `dumpsys meminfo` 3 次）**

| 指标 | 基线 APK（40,517,595 字节） | 最终 APK（37,411,828 字节） | 变化 |
| --- | --- | --- | --- |
| 冷启动 TotalTime（ms，5 次） | 2407, 2215, 2253, 2074, 1989；中位数 **2215**；均值 2187.6 | 2080, 2061, 2147, 2010, 2151；中位数 **2080**；均值 2089.8 | 中位数 −135 ms（−6.1%）；均值 −97.8 ms（−4.5%） |
| 空闲 TOTAL PSS（KB，3 次） | 132190, 127417, 127129；中位数 **127417**（124.4 MiB） | 131386, 126741, 126745；中位数 **126745**（123.8 MiB） | 中位数 −672 KB（−0.64 MiB / −0.5%） |
| 空闲 TOTAL RSS（KB） | 256584, 252400, 252132；中位数 252400 | 255940, 251812, 251840；中位数 251840 | −560 KB |

## 12. 真实设备数据保留与真实验证

- `emulator-5554`（`Pixel_8_API37`，Android 17/API 37，x86_64，`zh-Hans-CN`）全程**未卸载、未 `pm clear`、未运行 connected test**；仅执行 `adb -s emulator-5554 install -r app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk` → **Success**。
- 安装前后与最终清单：`real-device-baseline-listing.txt`、`real-device-post-install-listing.txt`、`real-device-final-listing.txt`；`files/bots/bots.json`（3847B，14:11）、`groups.json`（9641B，14:12）、`shared_prefs/mcode_v1_onboarding.xml`（597B）、`opencode_android_secure_settings.xml`（3908B）、`files/artifacts`、`files/catalog-cache`、`files/runtime` 保留；仅 `profileInstalled`/启动相关时间戳变化，未读取/打印凭据内容。
- 设备内 `base.apk` 拉取 SHA-256 与本地最终 APK 完全一致（`BE65479E...45EA`）。
- 真实 UI 证据：`real-device-01-home`（Home Shell，不重弹 Onboarding）、`real-device-02-bots`（保留 Bot `1`/`2` Codex 与群聊 `ql`）、`real-device-03-group-chat`（已有群聊历史加载、Composer/气泡重做实机显示）。
- 隔离 AVD `MCode_Test_API37`（5556）承担了全部全新安装、OpenCode 1.19.6 真实安装、反馈点 UI 操作、connected 仪器测试与性能实测；验证后可安全删除，不混入用户设备数据。

## 13. 最终测试与回归汇总

- **模块边界**：`python scripts/verify_v1_module_boundaries.py` → **19 passed, 0 failed (PASS)**，覆盖 7 个真实模块。
- **模块单测**：`core:model` NO-SOURCE；`core:common` **7/0**；`core:designsystem` **23/0**（debug+release）；`feature:shell` **52/0**（debug+release）。
- **全量 app 单测**：`2947 tests / 75 failed / 0 errors / 51 skipped`；75 项均为既有 Windows 宿主/符号链接/PTY/路径类失败（历史基线 76 项），本次清理与 v4 整改影响面 **0 新增失败**，未删除/弱化有效测试。
- **定向 app 回归**：`403 tests / 0 failed / 1 skipped`（`com.movn.mcode.v1.*`、Chat 配置/切换/交接、workspace、schedule、Legal、diagnostics、新头像/群聊/工作区测试全通过；1 skipped 为 `V1ModuleBoundaryTest` 的仪器环境标记，边界脚本已覆盖）。
- **隔离 AVD connected 仪器测试**（`ANDROID_SERIAL=emulator-5556`）：
  - `:feature:shell:connectedDebugAndroidTest`：**17 tests / 0 failed**（首次因手动验收残留输入法状态使底栏被 IME 隐藏导致 12 项环境失败；`force-stop` 清理输入状态后同一代码/APK 重跑 17/17 通过）。
  - `:app:connectedFdroidDebugAndroidTest`：**1 test / 0 failed**（`V1ProductSmokeTest`）。
- **编译/APK**：`:app:assembleFdroidDebug -Pandcode.fdroidBuild=true` 成功；`apksigner verify` 通过 v2 签名；`zipalign -c -v 4` 通过；`:app:compileFdroidDebugAndroidTestKotlin`、`:feature:shell:compileDebugAndroidTestKotlin` 通过。
- **独立审计**：PASS WITH NOTES；两处 P3 文档/测试问题已修复并复测通过。

## 14. 未完成/未验证与诚实披露

1. **真实凭据三 Agent 闭环**：未在最终设备输入真实 OpenCode API Key/OAuth、Codex ChatGPT/API Key、Antigravity Google 授权；真实跨 Runtime 发送、真实凭据多 Bot 群聊回合、工具/交付闭环仍需用户凭据环境验证。
2. **Bot 提问语义**：Bot 权限请求已默认完全访问自动批准；当 Agent 主动向用户提出澄清问题（`QuestionAsked`）时，后台不会替用户编造答案，仍以等待/失败状态诚实呈现并允许重试。
3. **平台矩阵**：仅验证 x86_64 API 37 模拟器（`MCode_Test_API37` 与 `Pixel_8_API37`），未覆盖 ARM64 真机与 Android 8/10/12/14/16 矩阵；未实机验证 ADB/无障碍/悬浮窗/唤醒词/GitHub 完整登录等非核心能力。
4. **Windows 全量单测**：仍有 75 项既有宿主环境失败（非本轮改动引入），需在干净 Linux CI 归因；本轮未删除/弱化有效测试。
5. **清理备注**：`AccountModels.kt` 通用账号/用量领域模型当前无产品直接消费者，已按 ADR-0004 保留并披露；边界脚本 `verify_v1_module_boundaries.py` 可后续补「未登记 include 必须拒绝」的加固检查（本轮清理验收脚本已通过）。
6. **历史研究**：Orca 研究/攻坚文档已从当前树移除，需通过 Git `6fbab60` 及之前提交查阅；当前树仅保留 ADR-0006 与明确标注终止/历史说明的引用。
