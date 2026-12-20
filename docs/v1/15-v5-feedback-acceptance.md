# 15 · v5 用户反馈 7 项整改验收报告

> 日期：2026-12-20（本机时区）；分支：`CN-Movn/develop/v1.0`（未修改 `master`）。
> 基线：`e502b7a`（v4 交付）。
> 最终交付 APK：`app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk`，`37,459,004` 字节，SHA-256 `D8132ABC0FFCC286A50A62A02EE9595597B131809E3CDB5CCE3203AD90A443CF`。
> 隔离模拟器 / 测试证据目录：`D:\Workspace\Orca\MCode\v1-evidence-20261220-v5\`。

## 0. 验收总览

| 项目 | 验收状态 | 关键证据 |
| --- | --- | --- |
| 1 默认对话写入手机 Download，不再静默写入内部 `/workspace` | **通过** | 首页权限提示 + 新建对话/Bot 权限门控；授权后自动重开新对话；`normalizeGuestCwd(requireDeviceStorage=true)` 不再静默回退 `/workspace`；本地工作区路径净化；`00`–`02`、`04` |
| 2 侧边栏 Download 筛选下新建对话后可见 | **通过** | 新会话目录为 `/sdcard/Download`，侧边栏 Download 项目筛选命中并显示 `Download · OpenCode`；`03`、`04` |
| 3 群聊 `@` 成员插入后光标到提及末尾 | **通过** | `MProgressiveComposer` 新增受控 `TextFieldValue` 重载；`BotGroupMentions.insertMention` 后设置 `TextRange(inserted.length)`；插入后再输入 `A` 得到 `@代码审查 A`；`08`、`09` |
| 4 群聊上下滑动 & 成员 1 `@` 成员 2 后继续回复 | **通过（滚动实测；跟进单测；真实凭据模型回合继续项）** | 群聊 `LazyColumn` 智能跟随（首次/自己发送/接近底部才自动滚动，不打断上滑阅读）；`06`、`07` 实测可滚动；提示词向每个 Bot 暴露精确成员名单 `@代码审查 (you)、@项目开发` 并禁止编造成员名，`BotGroupPromptComposerTest` 覆盖初始/跟进提示词；既有 `BotGroupOrchestrator` 跟进轮次测试通过。隔离 AVD 无模型凭据，真实模型回合未复测 |
| 5 群聊与 Bot 对话不出现在普通聊天侧边栏 | **通过** | 汇集 `BotRepository.conversations` 与 `BotGroupRepository.ownedSessionIds`（当前成员映射 + 历史消息 sessionId），从 `recentSessions`、聊天搜索、Inbox/消息搜索隐藏；`05` 使用用户数据副本验证仅保留普通会话；单测通过 |
| 6 交付卡片按文件类型显示不同图标/颜色 | **通过** | 从 `master` 移植 `FileTypeIcon.kt`（`classifyFileType`/`fileTypeVisual`：Word/PDF/表格/演示/Markdown/文本/代码/数据/配置/归档/图片/音视频/APK/电子书等）；接入聊天交付/更改卡片、文件附件卡片、交付记录库卡片与文件列表/搜索；`FileTypeIconTest` 3/3；`10`–`12` |
| 7 参考 FlClash 的克制动效 + 性能优化 | **通过** | 弹簧按压反馈（`mPressScale`，`graphicsLayer` 仅合成层）、底部导航/侧边栏/项目筛选 chip 颜色与缩放过渡、Shell Tab `AnimatedContent` 轻滑入淡入、抽屉弹簧滑入、Bots 行/卡片按压、Composer 动作颜色与缩放、群聊成员弹层展开、聊天回到底部按钮淡入滑入；避免流式消息列表逐项动画/模糊/重阴影；同条件冷启动与 PSS 实测无回退（见 §4） |

## 1. 默认工作区与 Download 筛选（反馈 1、2）

### 根因

- `WorkspaceFolders` 的默认工作区已改为 `/sdcard/Download`，但本地 PRoot 沙箱只有在获得「所有文件访问权限」后才把 `/sdcard` 绑定进 Linux 环境。
- 用户在未授权状态下发起默认对话时，`LocalOpenCodeAcpRuntime.normalizeGuestCwd` 会把设备存储路径 `/sdcard/Download` **静默回退**为内部 `/workspace`，因此：
  - 默认对话仍被创建在 `/workspace`，Agent 生成的文件也落到 `/workspace`；
  - 会话目录变成 `/workspace`，侧边栏 Download 项目筛选自然匹配不到该新对话。
- 仅靠工作区列表过滤无法阻止该创建路径；另外若当前选中的历史工作区是内部 `/workspace` 或无效路径，新建对话也可能沿用。

### 修复

- `MCodeV1App.kt`
  - 首页在本地运行时缺少共享存储授权且工作区为手机路径时显示提示条「默认对话使用手机 Download，但 MCode 尚未获得文件访问权限。请先授权，避免新对话写入内部 /workspace。」及「授予权限」按钮。
  - `startFreshChat` / `launchBot` 在本地运行时会解析并净化工作区：本地路径必须为手机存储路径，否则回退 `WorkspaceFolders.sanitizedDefaultWorkspacePath(...)`（默认 `/sdcard/Download`）；若尚未授权则弹出权限说明对话框并记住待执行动作（新建对话及 prompt / 打开 Bot）。
  - 授权通过生命周期 `ON_RESUME` 检测后更新状态、调用 `WorkspaceViewModel.onDeviceStorageAccessChanged()` 重启本地运行时，并在运行时重新连接后自动继续被拦截的新对话/Bot 动作；对话框「去授权」直接打开系统所有文件访问设置页，减少根组合期启动开销。
  - 空会话的 `LaunchedEffect` 会将本地运行时下非手机存储路径的 `selectedWorkspacePath` 纠正为默认 Download。
  - Bot 新建会话使用本地净化后的 Bot 工作目录。
- `LocalOpenCodeAcpRuntime.kt`、`CodexTarget.kt`、`AntigravityTarget.kt`
  - 新建会话调用 `normalizeGuestCwd(directory, requireDeviceStorage = true)`；设备存储路径在授权缺失时抛出可操作错误（`WorkspaceFolders.DEVICE_STORAGE_PERMISSION_MESSAGE`），不再静默落到 `/workspace`；保留非创建查询的兼容行为。
  - `RuntimeBotGroupTurnExecutor.kt` 对本地运行时的工作目录同样做 `sanitizedDefaultWorkspacePath` 净化。
- `WorkspaceFolders.kt` 新增统一的存储权限错误文案常量。

### 验证

- 隔离 AVD（`MCode_Test_API37`，端口 5556）全新安装最终 APK：
  - `00-home-storage-notice.png/.xml`：未授权时首页显示权限提示条与「授予权限」。
  - `01-storage-permission-dialog.png/.xml`：点击右上角新建对话弹出「需要手机文件访问权限」对话框，未直接启动新会话。
  - 点击「去授权」进入系统「所有文件访问」页并开启授权，返回后自动进入新对话页：`02-fresh-chat-after-grant.png/.xml`。
  - 发送消息后会话创建在 `/sdcard/Download`：侧边栏显示 `新对话 / Download · OpenCode`，勾选 Download 筛选仍显示该会话：`03-sidebar-download-filter.png/.xml`、`04-download-filter-session.png/.xml`。
  - 文件浏览器同时显示 OpenCode 已连接且当前位置 `/sdcard/Download`（不再是内部工作区）。
- 真实用户模拟器 `emulator-5554`：严格只执行 `adb install -r`，未授权、未清数据、未运行 connected test。安装后首页显示新的「授予权限」提示条（`real-device-v5-home.png/.xml`），等待用户点击一次即可启用 Download 工作区；旧历史会话（如原「对话测试」）保留原有历史目录，不会被破坏性迁移。

## 2. 群聊 `@` 光标、滚动与成员跟进（反馈 3、4）

### `@` 插入后光标到末尾

- **根因**：`MProgressiveComposer` 使用 `BasicTextField(String)`，外部把文本替换为 `@成员名 ` 后选区停留在原来的 `@` 之后；截图表现为 `@|代码审查`。
- **修复**：
  - `core/designsystem/.../MProgressiveComposer.kt` 抽取公共布局 `MProgressiveComposerCore`，新增受控 `TextFieldValue` 重载，同时保留原 `String` 重载供 Home/Chat 使用，不破坏既有输入法与组合态。
  - `V1BotGroupChatRoute.kt` 将群聊输入改为 `rememberSaveable(groupId, stateSaver = TextFieldValue.Saver)`；插入成员时写入 `TextFieldValue(text = inserted, selection = TextRange(inserted.length))`；超长截断时同步收敛选区并清理 composition。
- **验证**：`08-group-mention-picker.png/.xml` 输入 `@` 弹出成员列表；`09-group-mention-cursor-after.png/.xml` 点击「代码审查」后再输入 `A`，输入框文本为 `@代码审查 A`（若光标仍停在 `@` 后会变成 `@A代码审查 `），证明光标已位于提及末尾。

### 群聊无法上下滚动

- **根因/风险点**：原实现在 `LaunchedEffect(messages.size, isRunning)` 中无条件 `animateScrollToItem(lastIndex)`，运行状态/消息变化与用户手势冲突；列表也未显式 `fillMaxWidth`。
- **修复**：`V1BotGroupChatRoute` 改为 `rememberLazyListState` + `derivedStateOf` 计算 `atBottom`，仅首次进入用 `scrollToItem` 定位底部，之后只在用户发送消息或原本位于底部附近时才 `animateScrollToItem`，用户上滑阅读旧消息不会被自动滚动拽回；`LazyColumn` 使用 `Modifier.weight(1f).fillMaxWidth()`。
- **验证**：使用用户真实群聊数据副本（10 条历史消息）在隔离 AVD 打开群聊，`06-group-before-scroll` 停在底部；向上滑动后 `07-group-scrolled-up` 可见更早消息，滚动生效且不再被强制拉回。

### 成员 1 `@` 成员 2 后成员 2 不回复

- **根因**：从用户群聊记录可见成员 1（模型）生成的是 `@代码开发人`，而群成员真实名称是「项目开发」；`BotGroupOrchestrator` 按精确成员名匹配，因此无法路由。原群聊提示词只写「mention them by exact name as @Name」，**未把成员名单提供给模型**，模型只能猜测，首次消息尤其容易编造名字。
- **修复**：`BotGroupPromptComposer.composeTurnPrompt` 在初始回合与跟进回合都注入精确成员表：
  - `Group members (exact @names): @代码审查 (you)、@项目开发.`
  - 明确要求「write @ followed by their exact name from this list (for example @项目开发); never invent, translate or abbreviate a member name. Use a mention only when that member should follow up.」
  - 每个 Bot 自己的名字标注 `(you)`，避免自我提及；成员名截断上限 80 字符。
- **验证**：`BotGroupRuntimeResolverTest.kt` 的 `BotGroupPromptComposerTest` 断言初始与跟进提示词均包含 `Group members (exact @names)`、精确 `@项目开发`、`for example` 示例且不会泄露其他 Bot 私有记忆；`BotGroupOrchestratorTest` 既有精准 `@` 路由、跟进轮次、轮次上限、取消/失败隔离测试全部通过。
- **继续项**：隔离 AVD 没有 provider 凭据，无法在该 AVD 触发真实模型回复回合；真实凭据环境需复测「成员 1 主动 @ 成员 2 → 成员 2 自动回复」的端到端模型行为。代码与提示词已消除原「未告知成员名单导致编造 @名字」的确定根因。

## 3. 侧边栏隐藏 Bot/群聊会话（反馈 5）

- **根因**：Bot 独立对话与群聊每个 Bot 的运行时回合都会创建普通 OpenCode 会话并记录到运行时目录；侧边栏只按已删除/归档/子会话过滤，未排除这些内部归属会话，因此出现多条「群聊 开发小组 · …」。
- **修复**：
  - `BotGroupRepository.kt` 新增 `ownedSessionIds: StateFlow<Set<String>>`，汇总 `storedSessions` 中的当前成员会话与 `storedMessages` 中仍保留的历史 `sessionId`（旧回合的成员映射会前进，仅看最新映射不足以清理历史会话）；`BotGroupService` 暴露该流。
  - `V1RecentSessions.kt` 新增 `buildV1BotOwnedSessionIds` 纯函数。
  - `MCodeV1App.kt` 收集 `app.bots.conversations` 与 `botGroupService.ownedSessionIds`，与已删除/归档会话一起作为 `buildV1RecentSessions(excludedSessionIds=...)` 输入；同时过滤聊天消息搜索命中，并把集合传给消息搜索页与 Inbox 的隐藏 ID。
- **验证**：
  - `V1RecentSessionsTest` 新增 `bot conversations and group member sessions are excluded from home recent chats` 通过；`BotGroupRepositoryTest` 断言历史消息 sessionId 与当前成员 sessionId 均在 `ownedSessionIds` 中，删除群聊后清空。
  - 隔离 AVD 复制用户真实 `bots.json/groups.json/opencode.db/opencode-acp-messages.json` 数据后打开侧边栏：`05-sidebar-hides-bot-group.png/.xml` 只显示普通会话（对话测试、日常…、…、简单问题），无任何 `群聊 开发小组` 或 Bot 对话。
  - 真实设备 `emulator-5554` 安装后打开侧边栏（`real-device-v5-sidebar.png/.xml`）同样只显示普通会话，原 Bots/群聊仍保留在 Bots 页。

## 4. 交付卡片文件类型图标（反馈 6）

- **根因**：聊天时间线 `V1TurnArtifactsCard`、交付记录库 `DeliverableCard`、文件附件/文件浏览卡片统一使用 `Icons.Rounded.Description` 或 `Edit`，无法按文件类型区分。
- **修复**：
  - 新增 `app/src/main/java/com/movn/mcode/v1/components/FileTypeIcon.kt`，从 `master` `fea57f8` 移植 `FileTypeCategory`、`FileTypeVisual`、`classifyFileType(fileName, mimeType)`、`fileTypeVisual` 与 `FileTypeIcon`：
    - Word（蓝）、PDF（红）、表格/CSV（绿）、演示（橙）、Markdown（蓝灰）、文本（灰）、代码（紫）、数据 JSON/XML/YAML（青）、配置（灰蓝）、归档（棕黄）、图片（紫）、音频（粉）、视频（青蓝）、APK（绿）、电子书（棕）、未知通用文件（灰）；
    - 同时支持扩展名与 MIME 兜底（无扩展名或通用文件时按 MIME 判定）。
  - `V1Deliverables.kt`：交付记录卡片改为按文件名（交付项同时带 MIME）渲染对应图标与语义色。
  - `V1ChatTimeline.kt`：时间线「本轮更改」每行增加文件类型小图标，「已交付」文件行替换通用 Description 为文件类型图标；`V1FilePart` 文件附件卡片同步使用类型图标。
  - `V1WorkspaceFilesTab.kt`：工作区文件浏览/搜索文件/搜索内容行同步使用类型图标，目录仍用文件夹图标。
- **测试/证据**：`app/src/test/java/com/movn/mcode/v1/components/FileTypeIconTest.kt` 3 项（17 种扩展名分类、11 种 MIME 分类、常见交付格式图标/颜色互异）通过。隔离 AVD `10-turn-delivery-card-docx` 文档卡片采用 Word 图标；`11-turn-delivery-card-multi-icons` 的更改与交付卡片同时展示 docx/pdf/xlsx/pptx 与 Main.kt/config.json/README.md/archive.zip 等不同图标；`12-deliverables-library-multi-icons` 交付记录库显示多类型图标。

## 5. FlClash 参考动效与性能（反馈 7）

参考 `concord-net/FlClash` 的交互原则：关键操作给短促、有回弹但克制的弹簧反馈；按压用状态层/轻微缩放而不是重阴影；页面/抽屉用快速淡入与小幅滑入；动效只作用于少量稳定元素，不在长列表/流式内容上逐项叠加动画。

### 已落地动效

- `MCodeMotion`（`MCodeTypography.kt`）新增按压/回弹参数：`pressScale=0.96`、`pressDampingRatio=0.72`、`pressStiffness=520`、`settleDampingRatio=0.82`、`settleStiffness=380`、`slideDampingRatio=0.86`、`slideStiffness=360`；新增 `MCodeMotion.kt` 中 `Modifier.mPressScale(...)` 仅通过 `graphicsLayer` 做 GPU 缩放，不触发重新布局。
- `MCodeButtons.kt`：`MFloatingIconButton`、`MPrimaryButton`、`MPillButton` 加入弹簧按压缩放与背景/前景色过渡；`MCard` 可点击卡片加入轻微按压缩放与按压缩放色（仅在有 `onClick` 时收集按压状态，避免长列表卡片额外状态开销）。
- `MBottomNav.kt`：底部导航选中项背景/图标颜色平滑过渡，选中图标轻微弹性放大，按压缩放；`V1ShellScreen.kt`：三 Tab 内容用 `AnimatedContent` 做 18dp 轻滑入 + 淡入、底部胶囊显隐加纵向滑入、侧边栏抽屉使用弹簧滑入/平滑滑出，遮罩仍为轻淡入。
- `V1Sidebar.kt` / `V1BotsScreen.kt`：导航项、项目筛选 chip、会话行、Bot 行/群聊行加入按压背景与微缩放反馈；`V1MoreScreen.kt` 卡片按压缩放改为弹簧。
- `MProgressiveComposer.kt`：发送/附件/模型 chip 按压缩放与颜色过渡；`V1BotGroupChatRoute.kt` 成员选择弹层展开/收起动画。
- `V1ChatRoute.kt`：`回到底部` 浮动按钮用淡入/上滑显隐替代瞬时出现（抽为独立 composable 避免作用域冲突）。

### 性能保护

- 所有缩放使用 `graphicsLayer` 合成层，不触发测量/布局。
- 不在聊天流式消息/长交付列表上使用逐项 `animateItem`、模糊或重阴影；仅对交互控件本身做颜色/缩放。
- `MCard` 仅对可点击卡片收集按压状态；非点击卡片保持零交互状态收集。
- 群聊、聊天、侧边栏仍使用稳定 key 的懒列表/remember 缓存；`atBottom` 通过 `derivedStateOf` 计算，只在需要时滚动。
- 启动路径移除根级 `rememberDeviceStorageRequester` 注册，改为按需系统设置 Intent + 生命周期 `ON_RESUME` 检查授权，减少组合期 Launcher 开销。

## 6. 测试与真实性能/设备验证

### 自动化

| 项目 | 结果 |
| --- | --- |
| 模块边界 `scripts/verify_v1_module_boundaries.py` | **19 passed, 0 failed（PASS）** |
| `:core:common:test` | 7 / 0 |
| `:core:model:test` | NO-SOURCE |
| `:core:designsystem:testDebugUnitTest` / `testReleaseUnitTest` | 23 / 0；23 / 0 |
| `:feature:shell:testDebugUnitTest` / `testReleaseUnitTest` | 52 / 0；52 / 0 |
| `:app:testFdroidDebugUnitTest` 全量 | **2951 tests / 75 failed / 0 errors / 51 skipped**；75 项为既有 Windows 宿主环境失败（与 v4 75 项同类：终端/进程树误报/符号链接/文件权限/路径长度等），**0 新增失败**；新增 4 项（`FileTypeIconTest` 3 + `V1RecentSessionsTest` 1）全部通过 |
| app 定向（`com.movn.mcode.v1.*` + `feature.workspace.*`） | **268 tests / 0 failed / 0 errors** |
| 隔离 AVD `feature:shell:connectedDebugAndroidTest`（`ANDROID_SERIAL=emulator-5556`） | **17 / 17 通过** |
| 隔离 AVD `app:connectedFdroidDebugAndroidTest` | **1 / 1 通过** |
| 隔离 AVD 全新安装 | API 37 x86_64，完成 Onboarding，重装 OpenCode 1.19.6 真实运行时（利用本地缓存包 8 秒内安装），完成上述 00–12 手动/脚本验证 |

> 说明：全量 app 测试中 `V1ModuleBoundaryTest` 为既有 `@Ignore`/脚本跳过项；模块边界已由独立脚本验证 19 PASS。既有 75 项 Windows 宿主失败未清理、未删除、未降低断言标准。

### 同条件性能实测（隔离 AVD `MCode_Test_API37`，同数据状态：OpenCode 1.19.6 + Onboarding 完成 + 2 Bot + 1 群聊）

| 指标 | v4 基线 `e502b7a`（APK 重建，哈希与 v4 交付一致） | v5 最终 APK | 结果 |
| --- | --- | --- | --- |
| APK 大小 | 37,411,828 字节 | **37,459,004 字节** | +47,176 字节（+0.13%） |
| 冷启动 TotalTime（5 次） | 第 1 轮 `2953/2838/2847/2824/2775 ms`（中位 2838）；第 2 轮 `2951/2863/2895/2865/2698 ms`（中位 2865） | `2984/2952/2845/2851/2754 ms`（中位 **2851 ms**，均值 2877.2 ms） | 处于基线两轮中位区间（2838–2865 ms），基本持平 |
| 空闲 TOTAL PSS（idle 12s，3 次中位） | 第 1 轮 137,993 KB；第 2 轮 137,539 KB | **138,879 KB** | 较基线两轮中位高约 0.8%（约 1.1 MB），无内存回退风险；新增状态/图标资源开销很小 |
| 空闲 TOTAL RSS（3 次中位） | 第 1 轮 254,128 KB；第 2 轮 254,112 KB | 255,428 KB | +1,316 KB（+0.5%） |

原始记录：`perf-v4-base.txt`、`perf-v4-base-r2.txt`、`perf-v5-final.txt`；采集脚本沿用 v4 同条件（`force-stop` 后冷启动 5 次、启动静置 12s 后 3 次 `dumpsys meminfo`）。

### 真实用户模拟器 `emulator-5554` 保留数据验证

- **严格只执行最终 APK 的 `adb install -r`**；未卸载、未清数据、未运行任何 connected/仪器测试、未修改系统权限。
- 安装前后清单对比（`real-device-v5-before-listing.txt` / `real-device-v5-after-listing.txt`）**完全一致**：`files/bots/bots.json` 3994 B、`groups.json` 10577 B、`files/artifacts`（turns/snapshots）、`files/catalog-cache`、`files/runtime` 顶层文件、`shared_prefs`（Onboarding completed=true、secure settings、continuity、drafts、effort 等）均保留。
- 设备内 `/data/app/.../base.apk` SHA-256 = `d8132abc0ffcc286a50a62a02ee9595597b131809e3cdb5cce3203ad90a443cf`，与最终交付 APK 哈希一致。
- 启动后不重弹 Onboarding；首次打开出现的既有「上一次运行中断」提示已点「知道了」关闭，未改变会话数据；随后展示 Home、Bots（2 Bot + 开发小组群聊）与侧边栏（仅普通会话，无 Bot/群聊条目），证据：`real-device-v5-home.png/.xml`、`real-device-v5-sidebar.png/.xml`。
- 由于真实模拟器未授予 `MANAGE_EXTERNAL_STORAGE`，最终 APK 首页显示新的「默认对话使用手机 Download…授予权限」提示条；这是按新保护逻辑主动提示，未在用户设备上代替用户开启系统权限或创建新会话。

## 7. 证据文件索引

`D:\Workspace\Orca\MCode\v1-evidence-20261220-v5\`

- `00-home-storage-notice.png/.xml`：未授权时首页提示条与「授予权限」（隔离 AVD 全新安装）。
- `01-storage-permission-dialog.png/.xml`：新建对话被权限门控拦截并说明原因。
- `02-fresh-chat-after-grant.png/.xml`：授权返回后自动打开新对话。
- `03-sidebar-download-filter.png/.xml`：侧边栏新会话显示 `Download · OpenCode`。
- `04-download-filter-session.png/.xml`：Download 筛选下可见该新对话。
- `05-sidebar-hides-bot-group.png/.xml`：用户数据副本下侧边栏仅显示普通会话，无 Bot/群聊条目。
- `06-group-before-scroll.png/.xml` / `07-group-scrolled-up.png/.xml`：群聊初始在底部、向上滑动可见旧消息。
- `08-group-mention-picker.png/.xml` / `09-group-mention-cursor-after.png/.xml`：输入 `@` 弹出成员列表；插入后输入 `A` 得到 `@代码审查 A`。
- `10-turn-delivery-card-docx.png/.xml`：Word 交付卡片图标。
- `11-turn-delivery-card-multi-icons.png/.xml`：多类型更改/交付图标同屏。
- `12-deliverables-library-multi-icons.png/.xml`：交付记录库多类型图标。
- `real-device-v5-before-listing.txt` / `real-device-v5-after-listing.txt`：真实设备安装前后数据清单（一致）。
- `real-device-v5-home.png/.xml` / `real-device-v5-sidebar.png/.xml`：真实设备最终 Home 与侧边栏证据。
- `perf-v4-base.txt` / `perf-v4-base-r2.txt` / `perf-v5-final.txt`：同条件性能原始输出。
- `connected-shell.log`、`connected-app.log`、`app-full-unit-tests.log`、`app-targeted-v5.log`：隔离连接测试与单测原始日志。
- `final-metrics.json` / `final-state.txt`：最终指标与状态记录。

## 8. 已知未验证 / 继续项

1. **真实模型群聊跟进**：本轮修复了提示词不包含精确成员名单的根因，并用单测覆盖提示词与编排；隔离 AVD 无 provider 凭据，未实测真实模型「成员 1 输出 @精确成员名 → 成员 2 自动回复」的端到端回合，需在真实账号环境确认模型遵循成员名单。
2. **真实用户设备共享存储授权**：`emulator-5554` 仍保持未授权原状；用户点击首页「授予权限」并在系统页打开「所有文件访问」后，MCode 会重启本地运行时并让新对话使用 `/sdcard/Download`。旧历史会话（如 `对话测试`）保留原目录与历史，不做破坏性迁移。
3. **既有环境限制**：app 全量单测 75 项既有 Windows 宿主环境失败仍在（无新增失败、0 删除测试）；真实三 Agent 凭据闭环、真实跨 Runtime 发送、真实多 Bot 有凭据后台回合、ARM64 与多 Android 版本矩阵、Linux CI 归因继续作为外部环境继续项披露。
4. **性能测量**：仅以同一隔离 AVD 的冷启动/PSS/RSS 与代码级合成层/懒列表约束验证，未进行真实设备高刷新率下的逐帧 jank 仪器化采集；动效已避免流式列表逐项动画与模糊/重阴影。
