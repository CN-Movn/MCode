# 05 · 功能迁移矩阵与不退化保障

> 基线：MCode `v0.1.6`（`fea57f8`）。目标：MCode `v1.0.0`。  
> 迁移方式图例：**保留**＝现有实现基本复用（可能换入口/封装）；**适配**＝包一层端口/新 UI 或新数据映射，核心逻辑保留；**重做 UI**＝功能逻辑保留、界面按 UI 2.0 重建；**新开发**＝基线没有的能力；**替换**＝按新架构替换实现且旧能力/数据须迁移验证。  
> 状态：`[x]` 本轮设计已覆盖；`[ ]` 待开发/待验证；`[~]` 部分实现、待真实凭据/真机矩阵验证。

## 1. 本地 Runtime 与 Agent 管理

| ID | 能力 | 基线实现/证据 | v1.0 目标归宿 | 方式 | 数据兼容 | 回归验证 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| RT-01 | 内嵌 PRoot 启动与进程清理 | `EmbeddedCommandSuite`、`GuestProotCommand`、`ProcessTree`、`--kill-on-exit` | `:runtime:local` | 保留/适配 | 不改 rootfs 路径 | 仪器测试启动/退出/孤儿进程；真实 PRoot 运行与清理验证 | [x] 设计 |
| RT-02 | Alpine 主环境安装/修复/删除、空间/ABI 校验 | `LocalRuntimeInstaller`、`LocalRuntimeManager`、`DebianRootfsInstaller`、`VerifiedRuntimeDownloader`、`RuntimeArchive` | `:runtime:local` + 环境页 | 保留 + 重做 UI | 保留 `files/runtime` 布局与 metadata/回滚 journal | 安装失败/断网/SHA 不符/空间不足/回滚/删除残留测试 | [ ] |
| RT-03 | OpenCode 本地（ACP stdio） | `LocalOpenCodeAcpRuntime`、`LocalRuntimeProcessLauncher`、`LocalOpenCodeBackend` | 原生 Runtime 适配器 | 适配为端口 | 保留 `opencode-acp-messages.json` 与 auth.json 同步 | 安装/登录/流式/工具/取消/重连/安装更新 E2E | [ ] |
| RT-04 | Codex 本地（app-server JSON-RPC） | `CodexRuntime`、`CodexTarget`、`CodexJsonRpcClient`、`CodexItemParser`、`CodexSandboxLauncher` | 原生 Runtime 适配器 | 适配为端口 | 保留 `codex-messages.json`、`codex-usage/`、`/root/.codex` | 安装/登录（OAuth 后台网络）/线程/事件/审批/恢复 | [ ] |
| RT-05 | Antigravity 本地（Debian PTY + CLI） | `AntigravityRuntime`、`AntigravitySandboxLauncher`、`AntigravityAuthCoordinator`、`AntigravityMcp` | 原生 Runtime 适配器 | 适配为端口 | 保留 `antigravity-rootfs`、guest `/.gemini` 与消息存储 | 安装/登录/回合/问题/权限/恢复/额度 | [ ] |
| RT-06 | 远程 OpenCode 连接（局域网/Tailscale/反代） | `RemoteOpenCodeBackend`、`RemoteRuntimeTarget`、`OpenCodeV2*`、`OpenCodeUrl` | 原生适配器 + 连接管理 | 保留/适配 + 重做 UI | 加密偏好中连接配置继续可读 | V1/V2 协议探测、REST/SSE、握手、对话中途切换本地/远程 | [ ] |
| RT-07 | 运行时更新/回滚/诊断日志/指标 | `LocalRuntimeUpdateEngine`、`LocalRuntimeUpdater`、`LocalRuntimeDiagnostics`、`LocalRuntimeService` | 环境页 + 原生运行时生命周期管理 | 保留 + 重做 UI | 保留 journal/metadata.rollback | 中断恢复、回滚、日志脱敏、进程 RSS/PID 诊断 | [ ] |
| RT-08 | ADB 无线调试/配对持久化/自动重连 | `AdbConnectionManager`、`AdbConnectionStore`、`AdbSettingsScreen` | 环境页/Android 控制设置 | 保留 + 重做 UI | 端口加密偏好与 `/root/.android` 保留 | 配对/连接/断线自动重连/30s 健康检查 | [ ] |
| RT-09 | 设备存储全文件绑定/SAF 导入/FUSE 约束提示 | `DeviceStorage`、`SafWorkspaceImporter`、`WorkspaceFolders` | 环境页/项目选择 | 保留 | 授权状态与路径不变 | 权限前后重启 runtime、`/sdcard` 与 `/workspace` 路径行为 | [ ] |

## 2. 主页会话与消息

| ID | 能力 | 基线实现/证据 | v1.0 目标归宿 | 方式 | 数据兼容 | 回归验证 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| CH-01 | 流式对话、Markdown/代码块/复制/数学公式 | `ChatHomeScreen`、`MarkdownLite`、`DisplayMath`、`MessageActions` | `feature:chat` | 重做 UI | 领域事件翻译；历史消息模型映射 | 流式渲染/代码复制/长会话滚动/公式/链接 | [ ] |
| CH-02 | 工具调用时间线与折叠详情 | `AssistantActivityGroup`、`AssistantActivityRow`、`ToolOutputBound` | `feature:chat` | 重做 UI + 适配事件 | 领域事件保留 raw 详情 | 工具开始/更新/完成/失败/大输出截断 | [ ] |
| CH-03 | 权限审批卡片 + 通知动作 | `QuestionCard`、`PermissionActionReceiver`、`RuntimeNotificationHelper` | `feature:chat` + 通知 | 重做 UI + 保留通知桥 | 审批状态以权威后端为准 | 允许/拒绝/取消/通知栏操作/重复提交防护/过期 | [ ] |
| CH-04 | 异步提问/回答问题 | `AsyncQuestionCard`、`QuestionRequest`、`QuestionCard` | `feature:chat` | 重做 UI | 同 CH-03 | 多问题/选项/自由输入/拒绝/取消 | [ ] |
| CH-05 | 子 Agent 归属与后台任务持久化 | `SubagentCard`、`SubagentsTrack`、`SubagentPartState`、`AssistantActivityGroup` | `feature:chat` | 适配 + 重做 UI | 事件归属键 `(conversation, parentTurn, subagentId)` | 父子事件归属、并行子任务、重启后状态、点击进入/返回 | [ ] |
| CH-06 | 排队/Steer/打断与发送行为 | `SendBehavior`、能力位 `supportsSteering/forcesQueue/abortsBeforeInterrupt`、队列卡片 | `feature:chat` + 领域层 | 适配 + 重做 UI | 队列持久化映射到新模型 | 各后端能力分支、队列重排/编辑/删除/全部发送、Steer 失败不重发 | [ ] |
| CH-07 | 中断恢复与“继续” | `InterruptedRun`、`InterruptedRunDialog`、`InterruptedRunTracker`、`ProcessExitReasons` | `feature:chat` | 适配 + 重做 UI | 旧中断记录兼容 | 进程死亡/服务重启/应用被杀后恢复提示与幂等 | [ ] |
| CH-08 | 会话 fork / 编辑消息 / 回退 | `RuntimeCapabilities.forkSessions/editMessages`、`ChatForkPrompt`、`ChatViewModel` | `feature:chat` | 适配 | 能力后端不同保持声明 | 支持/不支持入口正确；fork 历史与工作树行为 | [ ] |
| CH-09 | 附件：图片/文件/视频/相机/粘贴 | `AttachmentSupport`、`AttachmentImporter`、`VideoAttachmentHelper`、`ClipboardImagePaste`、`ChatAttachmentPreviewIndex` | `feature:chat` + 领域附件端口 | 保留核心 + 重做 UI | 附件投影/旧消息兼容 | 类型/大小限制、多附件、图片-only 发送、失败重试、旋转保留 | [ ] |
| CH-10 | 语音输入/TTS/连续对话/唤醒词 | `feature/assistant`、`feature/wakeword`、`TtsPreview`、`VoiceSettingsScreen` | `feature:device`/设置 | 保留 + 重做 UI 入口 | 偏好键保持不变并迁移 | 录音波形/权限拒绝/取消、TTS 选择与播放、唤醒词服务 | [ ] |
| CH-11 | 斜杠命令/Skills 建议 | `SlashCommandRegistry`、`SlashHelpDialog`、OpenCode 命令 | `feature:chat` | 适配 + 重做 UI | 命令来自真实后端目录 | `/` 过滤、插入、不可用说明、键盘操作 | [ ] |
| CH-12 | PR 状态卡片/链接/会话发现 | `PullRequestLinkBar`、`PullRequestLinks`、`PullRequestStatusRepository`、`SessionPullRequestDiscovery` | `feature:chat` | 保留核心 + 重做 UI | 旧 PR 映射可重建 | 无 PR/加载/状态/失败、后台发现、GitHub 认证 | [ ] |
| CH-13 | 限流提示、tokens/用量指示、使用报告 | `RateLimitIndicator`、`SessionUsage`、`UsageRepository`、`UsageScreen` | 订阅页 + 会话内次级入口 | 重做 UI + 扩展数据模型 | 旧用量记录可保留 | 真实额度展示、阈值 warning、tokens 折叠、空/错态 | [ ] |
| CH-14 | 会话级模型/推理/Fast 记忆（v0.1.6） | `SessionEffortRepository`、`ChatViewModel`、`SessionTitleStore` | 领域 `SessionOptions` | 保留逻辑 + 重做 UI | 旧偏好/会话级模型 effort 键迁移 | 切换会话恢复模型/effort/fast、新会话默认与能力约束 | [ ] |
| CH-15 | 草稿/旋转保存/深链/快捷输入小组件 | `DraftRepository`、`SessionContinuityRepository`、`ChatDeepLink`、`QuickInput*`、`ChatRotationDraftInstrumentedTest` | 领域草稿 + Deep Link 路由 | 保留核心 + 改路由 | 旧草稿键通过 ID 映射保留 | 旋转不丢、进程重建恢复、深链直达会话、Widget 发送 | [ ] |
| CH-16 | 长会话/滚动/流式性能 | `ChatScrollState`、`ChatSelectionReset`、baseline profile | `feature:chat` + 性能测试 | 重建并保留经验 | 不涉及 | ≥500 条对话、长代码/工具、流式帧率与内存基准 | [ ] |
| CH-17 | 离线队列/错误诊断/重连 | 离线队列、`ConnectionQualityMonitor`、`StallMessages`、`ChatErrorPresentation`、`SessionStallDiagnosis` | 领域错误模型 + UI | 适配 + 重做 UI | 旧错误文案 key 迁移 | 断网发送未送达、重试不重复、卡顿/权限/过期/解析错误分类 | [ ] |

## 3. 侧边栏、项目与会话管理

| ID | 能力 | 基线实现/证据 | v1.0 目标归宿 | 方式 | 数据兼容 | 回归验证 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| DR-01 | 项目筛选/取消筛选/筛选后新建归属 | `DrawerModel.filterSessionsByProject`、`AppDrawerContent`、`DrawerModelTest` | `feature:shell` `MSidebar` | 重做 UI + 保留逻辑 | 会话→项目映射经新索引 | 选中/再点取消/全部项目/新建归属/空项目 | [ ] |
| DR-02 | 隐藏裸 `/workspace` 等系统/虚拟项目 | `isSystemWorkspacePath`、`NON_PROJECT_PATHS`、`usableProjectPath` | 领域项目规则 | 保留 | 旧项目路径识别一致 | 系统路径不出现；真实 dotfiles 项目不误伤（区分本地/远程） | [ ] |
| DR-03 | 置顶会话区（不受上限约束） | `pinnedSessionIds`、`drawerRecentSessions`、`MAX_UNPINNED_SESSIONS` | 覆盖层 Repository | 保留语义 + 迁移 | 旧 `sessionId` → 新 `conversationId` 映射 | 置顶/取消/多选置顶/上限外仍显示/持久化 | [ ] |
| DR-04 | 最近活跃/手动排序切换与持久化 | `DrawerSortMode`、`drawerManualOrder`、`sortDrawerSessions`、`drawerInitialManualOrder` | 覆盖层 Repository | 保留语义 + 迁移 | 旧 `drawerSortMode`/`drawerManualOrder` 一次性导入 | 切换模式、无顺序首次手动、未排序新会话置顶逻辑、重启保留 | [ ] |
| DR-05 | 手动拖拽排序（行跟随/让位/落位、长按菜单上移下移） | `AppDrawerRows`、`DrawerGestures`、`DrawerGestureInstrumentedTest` | `MSidebar` 新组件 | 重做 UI + 保留算法 | 新顺序写回同一 overlay 语义 | 拖拽/边缘滚动/取消/TalkBack 上移下移/多项目分组不串 | [ ] |
| DR-06 | 聊天搜索、消息内搜索、取消/空态 | `DrawerModel.filterDrawerSessions`、`MessageSearchRepository`、`MessageSearchScreen` | 统一搜索 + 抽屉搜索 | 保留核心 + 重做 UI | 搜索索引可重建 | 多关键词/目录/项目匹配、消息搜索、结果跳转定位 | [ ] |
| DR-07 | 多选批量删除/归档、删除失败回显、归档页 | `DrawerRemovals`、`SelectionActionBar`、`ArchiveScreen`、`PendingRemoval` | `feature:shell` + 归档 | 重做 UI | 旧归档记录按会话映射 | 多选、删除中/失败回显不丢行、归档/恢复、并发刷新防护 | [ ] |
| DR-08 | 自动归档（陈旧/最大数量） | `SessionAutoArchiver`、相关偏好 | 领域任务 | 保留 | 偏好键迁移 | 阈值/上限/恢复后不被再次自动归档/开关 | [ ] |
| DR-09 | 侧边栏边缘手势/旋转/系统返回 | `DrawerGestures`、`DrawerGestureInstrumentedTest` | `MSidebar` 手势层 | 重做 UI + 回归 | — | 打开/关闭阈值、遮罩点击、返回键、预测式返回冲突、RTL | [ ] |
| DR-10 | 抽屉底部新建/搜索/设置 + 置顶/拖拽提示 | 基线底部 New/Search/Settings 概念散落；新设计见 04 | `MSidebar` 底部操作区 | 重做 UI | 新建项目归属规则保留 | 新建/筛选上下文/搜索/设置跳转/TalkBack | [ ] |

## 4. 工作区、文件、终端、浏览器

| ID | 能力 | 基线实现/证据 | v1.0 目标归宿 | 方式 | 数据兼容 | 回归验证 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| WS-01 | 工作区文件浏览/搜索/新建/重命名/删除/复制/分享/定位 | `WorkspaceExplorerScreen`、`WorkspaceExplorerViewModel`、`DeviceWorkspaceFileActions`、`WorkspaceFileExport` | `feature:workspace` + 文件卡 | 保留核心 + 重做 UI | 访问路径/权限不变 | 本地 guest 路径与设备路径、删除确认、符号链接安全、搜索 | [ ] |
| WS-02 | 代码查看器/编辑/语法高亮/保存冲突 | `CodeViewerScreen/ViewModel`、`CodeViewerEditingInstrumentedTest`、语法主题 | `feature:workspace` | 保留核心 + 重做 UI | 文件路径不变 | 只读/可编辑能力位、保存失败/大文件/旋转/主题 | [ ] |
| WS-03 | 内嵌 Linux Terminal（ANSI/特殊键/开发端口/进程清理） | `TerminalScreen`、`TerminalViewModel`、`AnsiTerminalEmulator`、`DevServer*`、`ProcessTree` | 终端卡 + `feature:workspace` | 保留核心 + 重做 UI | 终端工作目录/偏好保留 | PTY 输入输出/Ctrl+C/缩放/滚动/端口 chip/退出清理 | [ ] |
| WS-04 | 访客浏览器/本地预览/可选 Agent 控制 | `GuestBrowserScreen`、`PreviewUrl*`、`WorkspaceChangeWatcher`、`StaticAssetInterceptor` | 工作区/文件预览 | 保留 + 重做 UI 入口 | 开关偏好迁移（默认仍关闭） | URL 白名单/本地端口/预览刷新/权限开关/无控制权 | [ ] |
| WS-05 | Git 只读状态/diff/numstat（现有） | `WorkspaceGit`、`SessionPullRequestDiscovery`、工作区工具栏 | 原生 Git/Worktree 能力 + Git 中心 | 适配/保留解析 | 无独立数据 | 解析夹具、renames、多仓库、无仓库空态 | [ ] |
| WS-06 | 项目动作（.and-code/actions.json 全局/项目级） | `ProjectActions*`、`ProjectActionRunner`、`ProjectActionRunnerTest` | 项目详情 + 设置 | 保留核心 + 重做 UI | 动作文件/偏好格式保持兼容 | 命令注入一次性保护、确认/信任、超时/停止/输出 | [ ] |

## 5. 交付成果与 Turn Artifacts

| ID | 能力 | 基线实现/证据 | v1.0 目标归宿 | 方式 | 数据兼容 | 回归验证 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| AR-01 | 每轮文件变更追踪（新增/修改/删除/行数/patch） | `TurnArtifactEventInterpreter`、`TurnArtifactsRepository`、v0.1.5 `completedAt` 修复 | MCode 交付领域 + 会话摘要 | 适配 + 重做 UI | 旧 TurnArtifacts 记录导入新索引，快照文件保留 | 事件归属具体 turn、无 completedAt、无变更不显示、跨后端 | [ ] |
| AR-02 | 成果交付卡片与不可变文件快照 | `PresentBridge`、`ArtifactSnapshotStore`、`TurnArtifactsCards`、v0.1.6 `FileTypeIcon` | `MDeliveryCard` + 文件/交付库 | 保留核心 + 重做 UI | 快照目录/snapshotId/sha256 原样可读 | `present` 工具→快照→卡片→预览、路径安全、超限、部分失败回滚快照 | [ ] |
| AR-03 | 文件预览/保存/分享/定位 | `ChatFilePreviewDialog`、`CodeViewerScreen`、`WorkspaceFileExport`、`ChatImageViewer` | 全屏预览 + 交付库 | 保留核心 + 重做 UI | 快照、MIME、原路径映射 | 图片/PDF/文本/代码/视频、分享 Intent、保存到设备、文件已删除提示 | [ ] |
| AR-04 | 跨会话/跨 Bot 的交付库聚合 | 基线仅聊天内卡片 | 文件卡“交付成果”页 | 新开发 | 以既有快照与 TurnArtifacts 为数据源，不复制文件 | 列表/搜索/筛选/预览/分享/定位/空态/重建索引幂等 | [ ] |

## 6. 权限/通知/调度/设备能力

| ID | 能力 | 基线实现/证据 | v1.0 目标归宿 | 方式 | 数据兼容 | 回归验证 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| SC-01 | 定时任务（一次性/cron/启停/立即运行/重试/看门狗/防陈旧） | `feature/schedule`、`ScheduleRepository`、`ScheduleRetryPolicy`、`ScheduleRunWatchdog` | 统一 Schedule v2（会话/Bot 目标）+ 已安排页 | 适配 + 重做 UI | 旧 JSON 导入 Room，保留 ID/运行记录；旧调度停用防双触发 | 时区/DST/cron 边界、精确闹钟不可用降级、失败/跳过记录 | [ ] |
| SC-02 | 定时任务后台执行（Alarm + FGS + 重启重排） | `ScheduleAlarmReceiver`、`ScheduleExecutionService`、`ScheduleManager`、`BOOT_COMPLETED` | 统一调度服务（支持 Bot/会话） | 适配 | 现有闹钟请求码/记录迁移 | 漏触发/重复触发防护、开机重排、Doze/OEM、前台服务通知 | [ ] |
| SC-03 | 内置 MCP 桥（日程/设置/present） | `ScheduleBridge`、`AgentSettingsBridge`、`PresentBridge`、`AgentSettingsCatalog` | 文件桥保留 + 适配原生 Runtime 环境 | 适配 | guest 内桥目录/配置路径保持或无损迁移 | 前台/租约门控轮询、90s 过期、写入校验、只读自扩权项、原生 Runtime 会话可用性 | [ ] |
| SC-04 | MCP 注册/修复/认证/移除（OpenCode/Antigravity/Codex） | `McpScreen/ViewModel`、`AgentMcpConfig`、`CodexMcp`、`AntigravityMcp` | MCP/技能页 + Agent 详情 | 保留核心 + 重做 UI | 现有 JSON/TOML 配置兼容 | 各 Agent 添加/移除/保留已有、Codex reload、OAuth、内置不可删、错误 | [ ] |
| SC-05 | 通知（完成/错误/权限/提问/卡顿）与通知动作 | `RuntimeNotificationHelper`、`PermissionActionReceiver` | 统一通知中心 + Bot 通知 | 适配 + 重做 UI | 渠道 ID 迁移策略、Deep Link 新路由 | 各类型通知、权限拒绝、动作回传、点击直达、取消/去重 | [ ] |
| SC-06 | Inbox（待处理事项聚合） | `feature/inbox` | 可并入通知/主页待处理入口或保留二级页 | 保留或重做 UI | 由真实事件重建 | 权限/提问/完成/错误分类、已读/清除、Deep Link | [ ] |
| SC-07 | Android 设备控制 MCP（ADB/无障碍/通知/截图/UI 树） | `feature/androidcontrol`、`AndroidControlBridge`、脚本工具 | `feature:device` + 环境页开关 | 保留核心 | 开关默认关闭；ADB 偏好保留 | 默认关闭/显式授权、工具调用审计、权限缺失提示、Play flavor 限制 | [ ] |
| SC-08 | Agent Display 辅助 APK/后台显示 | `:agentdisplay`、`feature/androidcontrol/agentdisplay` | `feature:device` | 保留核心 | helper.apk 打包逻辑 | 生成/安装/权限/截图流程（保持现有测试） | [ ] |
| SC-09 | 语音助手/唤醒词/TTS/连续对话/语音交互服务 | `feature/assistant`、`feature/wakeword`、TTS 设置页 | `feature:device` + 语音设置 | 保留核心 + 重做 UI | 偏好/唤醒词模型目录保留 | 服务绑定、权限、TTS 引擎、唤醒词模型下载校验/误触发策略 | [ ] |
| SC-10 | 快捷输入小组件/桌面快捷入口 | `feature/widget/QuickInput*` | 新路由兼容 | 保留核心 | PendingIntent/Deep Link 兼容 | 添加 Widget、点击输入、发送/打开会话 | [ ] |
| SC-11 | 悬浮 Todo Overlay | `feature/todooverlay` | 设置/权限引导 | 保留核心 + 重做 UI 入口 | 偏好键迁移 | 权限 rationale、显示/隐藏、任务状态同步、退出清理 | [ ] |

## 7. 账号、订阅与用量

| ID | 能力 | 基线实现/证据 | v1.0 目标归宿 | 方式 | 数据兼容 | 回归验证 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| AC-01 | OpenCode Provider 动态认证/API Key/OAuth/断开/模型刷新 | `ProviderAuthDialog`、`ProviderAuthUiModels`、`LocalProviderCredentialStore`、`OpenCodeApi`、`RemoteOpenCodeBackend` | 订阅账号管理 + Agent 详情 | 保留流程 + 重做 UI + 归一化 | 现有加密凭据与 `auth.json` 同步兼容 | 动态字段/OAuth auto/code/取消/失败/断开/刷新模型；远程凭据不落地 | [ ] |
| AC-02 | Codex 登录（ChatGPT OAuth 回调、设备码、API Key）与后台联网 | `CodexAuthCoordinator`/`CodexSignInViewModel`、`CodexKeepAliveService`、`ProviderAuthDialog` | 订阅账号管理 + Agent 详情 | 保留流程 + 重做 UI | `/root/.codex` 与 Keystore 账号配置兼容 | OAuth 浏览器回调、取消释放端口、后台网络、API Key、登出 | [ ] |
| AC-03 | Antigravity OAuth（PTY URL 解析/回填 code/脱敏） | `AntigravityAuthCoordinator`、`AntigravityAuthParser`、`AntigravityGuestSettings` | 订阅账号管理 + Agent 详情 | 保留流程 + 重做 UI | `/.gemini` token 与设置修复保持 | 登录成功/取消/超时/code 不泄漏/登出校验 | [ ] |
| AC-04 | 统一订阅中心（真实源归一化展示） | 基线无；设计见 03/04 与 ADR-0004 | `feature:accounts` | 新开发 | 账号与额度快照可重建缓存；不存 secret | 三平台真实接口契约测试、未提供/过期/错误/未登录态无假数据 | [ ] |
| AC-05 | Codex 多账号（隔离 home、额度、切换影响提示） | 基线无（单账号）；可基于现有 Codex app-server 能力扩展 | 原生订阅账号管理 | 新开发 | 新账号元数据 Room；token 留在后端 home | 添加/切换/重命名/移除/额度按账号/运行中会话影响/API Key 账号无订阅窗口 | [ ] 待原生实现 |
| AC-06 | Antigravity 账号保存/共享登录切换与影响提示 | 基线无（单账号）；共享登录语义由 Antigravity CLI 决定 | 原生订阅账号管理 | 新开发/适配 | 账号配置与 token 文件由适配器管理 | 保存当前/切换/移除/新会话生效提示/不宣称并行/额度对应激活账号 | [ ] 待原生实现 |
| AC-07 | OpenCode Go 额度与多 Provider 凭据管理 | `OpenCodeGoUsage`、`OpenCodeGoAuth`、`LocalRuntimeTarget.refreshRateLimits` | 原生订阅账号管理 | 适配 + 扩展 | 现有 OpenCode Go key 读取兼容 | 真实 usage 接口解析 rolling/weekly/monthly、401/格式变更→错误、其他 Provider 显示不支持 | [ ] |
| AC-08 | 额度重置倒计时/过期刷新/手动刷新与可见时刷新 | `RateLimitTimestamps`、`RateLimitIndicator` | `feature:accounts` | 重做 + 新逻辑 | 快照 `fetchedAt`/`resetsAt` | 有/无重置时间、倒计时更新、过期不自动清零、刷新失败保留旧值标注 | [ ] |
| AC-09 | 运行时状态独立展示与异常引导 | `RuntimeState`/诊断界面 | 订阅页运行状态横幅 + 环境页 | 新开发 | 由真实 RuntimeState/健康状态实时驱动 | 未安装/启动中/损坏/守护异常/网络异常提示与动作 | [~] |
| AC-10 | Codex reset credits / 自动切换账号（如官方接口真实支持） | 基线无 | 账号管理增强 | 原生实现可选 | — | 若实现需幂等/真实结果；否则 UI 不展示入口 | [ ] 可选 |

## 8. 产品外壳、新能力与设置

| ID | 能力 | 基线实现/证据 | v1.0 目标归宿 | 方式 | 数据兼容 | 回归验证 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| UI-01 | 三 Tab App Shell（主页/Bots/更多）+ 各 Tab 独立返回栈 + 预测式返回 | 基线单聊天页/设置/日程 | `feature:shell` + `:app` | 新开发（UI 2.0） | 旧路由 Deep Link 映射兼容 | Tab 切换状态保留、返回栈、深链、平板/折叠屏布局 | [ ] |
| UI-02 | 设计体系/Tokens/浅深色/组件库/预览 | 基线 Mist Glass 多主题 | `:core:designsystem` | 新开发 | 旧主题偏好映射（见 03 迁移） | 对比度/浅深色逐页/大字号/RTL/TalkBack/组件截图 | [ ] |
| UI-03 | 主页空态/对话态/模型与项目选择/胶囊输入框/附件/语音/任务控制 | 基线旧聊天页/模型选择 sheet | `feature:chat` | 重做 UI | 草稿/会话选项/模型选择偏好迁移 | 空态→发送→流式→工具→审批→交付→停止→重启全流程 | [ ] |
| UI-04 | 更多页 2 列卡片/长按置顶/拖拽排序/底部搜索与语音 | 基线无 | `feature:more` | 新开发 | 卡片顺序/置顶 Room/DataStore | 各入口可达、置顶/排序持久化、统一搜索分组/空态/语音权限 | [ ] |
| UI-05 | 统一搜索（会话/Bot/项目/文件/交付/工具） | 基线仅有抽屉聊天搜索/消息搜索 | `feature:shell` 搜索用例 | 新开发并复用旧索引 | 旧会话搜索能力不降级 | 多类型查询、结果直达、输入法搜索键、语音输入 | [ ] |
| BT-01 | Bots 领域模型/CRUD/置顶/排序/头像/校验 | 基线无 Bot 实现 | 领域 + `:core:database` + `feature:bots` | 新开发 | 新表；不影响旧数据 | 创建/编辑/删除/置顶/拖拽/头像回退/重名/校验/运行中保护 | [ ] |
| BT-02 | Bot 独立会话/上下文组装与切换 | 基线无 | 原生 Runtime 会话 + MCode 覆盖层 | 新开发 | ConversationId 映射 | 多 Bot 同 Agent 不同配置、会话隔离、配置变更生效提示、历史列表 | [ ] |
| BT-03 | Bot 持久化记忆（MEMORY.md/版本历史/恢复/注入上下文） | 基线无 | Bot 目录文件桥 + Room revisions | 新开发 | 文件+版本表；备份/迁移 | 编辑保存、版本恢复、Agent 写入、新会话注入、隔离/路径安全 | [ ] |
| BT-04 | Bot 定时任务/后台运行/主动通知 | 基线仅会话级 Schedule | 统一 Schedule v2 + 通知 + Deep Link | 新开发（复用调度核心） | 旧 Schedule 迁移后兼容 | 到点执行/后台 FGS/审批等待/失败通知/点击直达/Doze/权限拒绝 | [ ] |
| ST-01 | 应用设置/外观/聊天行为/语言/通知/隐私开关 | `SettingsScreenV2`、`AppPreferencesRepository` | 设置页（新分组） | 重做 UI + 迁移 | 旧偏好键全部可读，主题映射 | 每个旧设置项仍可到达并生效；外观/字号/语言/隐私开关 | [ ] |
| ST-02 | Agent 指令/系统提示预设/模型可见性/自定义 Provider/GitHub 设置 | `SystemPromptScreen`、`AgentSettings*`、`ModelVisibilityScreen`、`GitHubSettingsScreen` | Agent 详情 + 设置子页 | 重做 UI + 保留核心 | 旧 JSON/偏好兼容 | 保存/应用/从 Agent 管理可达/不丢功能 | [ ] |
| ST-03 | 法务/隐私/开源许可/支持/诊断 | `LegalScreen`、`LegalDocumentScreen`、`DiagnosticsSheet`、`compliance` 测试 | 设置 + 环境页 | 重做 UI + 更新内容 | 文档资产合规测试 | 许可清单与第三方声明覆盖现有依赖与新增依赖；隐私文案与真实行为一致 | [ ] |
| ST-04 | 分发 flavor（github/fdroid/play）与发布合规 | `app/build.gradle.kts`、`src/play`、`src/fdroid/firebase` | 保持 | 保留 | 签名/包名/版本码 | 三 flavor 构建、权限差异、F-Droid 无 GMS、APK 命名/安装升级 | [ ] |

## 9. 明确不做 / 后续版本（避免误期与范围蔓延）

| 项目 | 处理 | 理由 |
| --- | --- | --- |
| 外部 RN/Web UI 移植 | 不做 | 与 Compose 目标冲突；仅参考产品语义与交互设计 |
| 外部云连接器（Slack/GitHub/Linear/Discord/Google 等） | v1.0 不接入 | 本地优先；需单独隐私/账号/后端论证；Bot 连接器不属于本轮需求 |
| 云端 VM、SSH 主机、WSL、桌面 computer-use/browser sidecar | 不做 | 桌面平台能力，Android 本地 ADE 不需要 |
| 新增 Claude 等其他本地 Agent 为正式支持 | 不在 v1.0 范围 | 基线仅支持 OpenCode/Codex/Antigravity；避免“菜单有、实未验证” |
| 未注册的 Claude 残留代码 | 迁移时清理或明确标为内部共享存储工具，不暴露入口 | 减少混淆；清理前确认无现存引用 |
| 主题商店/动态取色/旧 7 套主题 | v1.0 不保留为产品主题（已确认） | 统一为浅/深/跟随系统；旧偏好按文档 03 映射 |
| “自动记忆整理/主动建议”等额外智能行为 | 非 v1.0 必需，可后续评估 | 需求只要求持久记忆、定时任务与主动通知；避免额外消耗额度 |
| 账号额度估算/价格估算/伪造套餐 | 禁止 | 违背真实数据约束 |

## 10. 迭代 2 · v2 体验重构补丁状态（2026-12-20，详见 11 与证据目录 `v1-evidence-20261220-v2`）

> 说明：本表只更新本轮实际实现并取得编译/单测/模拟器证据的条目；`[~]` 表示已有真实实现与部分验证，但仍缺用户凭据、真机能力或完整设备回归，不计为最终通过。

| ID | 本轮实现 | 验证证据 | 状态 |
| --- | --- | --- | --- |
| RT-02 | 新 Onboarding 真实 PRoot Linux 安装/进度/中断恢复/ABI 检测；环境页重入设置向导 | 模拟器真实安装 OpenCode 1.19.6、ABI x86_64 检测、进度 UI、单测 | [~] 缺失败注入/ARM64 真机 |
| RT-03 | OpenCode 运行时安装与提供商认证新 UI（Subscriptions + Onboarding） | 设备真实安装 1.19.6；提供商目录/API key 对话框实测；未输入真实 key | [~] 待真实凭据对话闭环 |
| RT-04 | Codex 安装/登录入口在新 Onboarding 与 Subscriptions 接入既有控制器 | 编译/状态机测试/UI 呈现，未在最终设备完成安装与 OAuth | [~] |
| RT-05 | Antigravity 安装/登录入口在新 Onboarding 与 Subscriptions 接入既有控制器 | 编译/状态机测试/UI 呈现，未在最终设备完成安装与 OAuth | [~] |
| RT-07 | 环境页真实诊断/更新/回滚入口；新增诊断报告页 | 模拟器环境页真实版本/占用/PID/RSS/工具显示；诊断页编译与单测 | [~] 未做 destructive 更新回滚实测 |
| RT-08 | 新无线 ADB 设置页（发现/配对/连接/断开/手动端口）接入 `AdbConnectionManager` | 编译/单测；未在实机完成配对与自动重连 | [~] |
| CH-09 | Home/Chat/Bots Composer 扩展菜单接入真实附件入口，Home 选择后进入 Chat 加载附件 | 编译/单测；Chat 原有附件链路保留；未逐 MIME 设备回归 | [~] |
| CH-10 | 新语音/TTS/连续对话/唤醒词/Barge-in/模型下载设置页接入真实服务与偏好 | 编译/新增设置/归档单测；未见设备级录音/唤醒测试 | [~] Chat 麦克风输入未接线、助手覆盖选择器未迁移 |
| CH-14 | 统一模型选择器保留并接通会话级 provider/model/agent/reasoning/Fast 持久化 | 模型选择器 7 项逻辑单测 + 模拟器 Sheet 展示 | [~] 无真实凭据切换回归 |
| DR-01 | 侧边栏项目筛选 chips，支持全部/取消/真实 projectOptions 与路径规范化 | `feature:shell` 13 项侧边栏模型单测；模拟器侧边栏显示 | [~] 无多项目真实会话数据回归 |
| DR-03 | 单个/批量置顶持久化到 `AppPreferencesRepository.setSessionsPinned`，置顶区优先 | 侧边栏模型单测 + Shell 仪器测试 + 编译接线 | [~] |
| DR-04 | 最近/手动排序切换持久化 `setDrawerSortMode`/`setDrawerManualOrder` | 侧边栏模型单测 + 根接线 | [~] |
| DR-05 | 手动拖拽手柄 + 上移/下移可访问菜单；纯算法排序 | 侧边栏模型单测；未用多会话在设备实际拖拽 | [~] |
| DR-06 | 侧边栏/搜索覆盖层本地匹配 + 真实 `MessageSearchRepository` 流式消息全文搜索；独立消息搜索路由 | 单测 + 模拟器搜索入口；独立路由编译 | [~] 无真实多消息设备回归 |
| DR-07 | 行菜单/多选批量重命名/删除/归档接线真实 Runtime；Archive 新路由支持恢复/永久删除 | 单测 + 模拟器归档空态；编译接线 | [~] 无真实会话设备回归 |
| AR-04 | 文件与交付库页面沿用既有；Archive/Inbox 新路由完成 | 编译/归档辅助单测/设备空态 | [~] |
| SC-04 | MCP 页面沿用；Settings 新增 GitHub/项目 actions/模型可见性 | 编译/单测 | [~] |
| SC-06 | 新 Inbox 路由接入真实权限/运行/完成未读聚合与停止/回复动作 | 编译/单测；未在当前设备构造待处理事件回归 | [~] |
| SC-07 | Settings Android 设备控制/APK 安装/Agent Display 开关与权限引导接入真实偏好/状态 | 编译/设置单测 + 模拟器设置页显示 | [~] 未做无障碍/通知监听实机授权回归 |
| SC-09 | 语音/TTS/唤醒词设置页接入真实 `SettingsViewModel`/VoskModelStore/TtsPreview 状态 | 编译/单测 + 模拟器设置页显示 | [~] 未实机下载唤醒模型/语音交互 |
| SC-11 | 悬浮 Todo 开关 rationale/权限请求/偏好持久化 | 编译/设置页显示 | [~] 未实机权限流程回归 |
| AC-01 | OpenCode 提供商连接/断开 UI 同时接入 Subscriptions 与 Onboarding，已修 MPillButton 可见性 bug | 模拟器真实弹出 OpenCode Go/API key 对话框 | [~] 未输真实 key |
| AC-02 | Codex 登录入口复用既有控制器，进入 Onboarding 与 Subscriptions | 编译/单测 | [~] 未实机 OAuth |
| AC-03 | Antigravity OAuth 授权码入口复用既有控制器，进入 Onboarding 与 Subscriptions | 编译/单测 | [~] 未实机 Google 登录 |
| UI-02 | 新增 MProgressiveComposer/统一模型 Sheet 组件与状态单测；修复 MPillButton 无界宽度问题 | `core:designsystem` 7 单测；模拟器视觉/交互 | [~] 全量无障碍/多语言/RTL 未签核 |
| UI-03 | Home/Chat/Bots Composer 渐进式披露、聚焦展开、键盘联动、隐藏底栏、中性异常提示、统一模型入口 | 7 项模型选择器单测 + 模拟器截图/UI 树（未聚焦/聚焦/键盘/Sheet） | [~] 语音按钮与真实凭据模型切换未验证 |
| UI-04 | More 紧凑头部 + 2×5 一屏 10 卡（响应式降级），侧边栏升级；长按置顶保留 | 10 项布局单测 + 13 项 Shell 仪器测试 + 模拟器 1080×2400 坐标实测 | [x] 正常屏幕一屏显示已实测 |
| ST-01 | 设置补充语法主题、设备与集成分组等真实偏好项 | 编译/单测 + 模拟器设置页 | [~] 全量旧设置逐项设备回归未完成 |
| ST-02 | 新 GitHub 设备流、模型可见性、项目 actions JSON 编辑页 | 编译/单测 + 设置页显示 | [~] GitHub 完整登录未实测 |
| BT-01 | BotRepository 并发锁/磁盘同步/原子备份/损坏恢复/规范化/删除清理；UI 使用 deleteForBot | 定向单测（并发/备份/损坏/隔离）+ 编译 | [~] |
| BT-02 | 会话归属防跨 Bot 串扰、上下文提供者绑定 runtime、Bot 深链与普通通知 Bot 解析 | 单测 + 根接线 + 编译 | [~] 无多 Bot 真实设备并行回归 |
| BT-03 | 记忆父链跨 Bot 校验、确定性截断/分隔符注入防护、stripContext 保留用户内容 | 新增 `BotPromptBuilderTest` 等单测 | [~] |
| BT-04 | Bot 调度运行时按当前 Agent 解析、实时模型权威、失败也关联会话、Bot 通知/深链、启动损坏安全解码 | `BotScheduleExecutionTest`/schedule 单测 + 编译 | [~] 真机 Alarm/FGS 矩阵未跑 |
| New | Onboarding 持久化/门控/旧安装继承/重入 | 30 项 onboarding 单测（Gate 10/State 9/Store 5/Sync 6）+ 模拟器全流程/重启/环境重入 | [~] 未含真实 Codex/Antigravity 安装与凭据登录 |

## 11. v3 用户反馈整改补丁状态（2026-12-20，详见 13 与证据目录 `v1-evidence-20261220-v3`）

> 仅记录本轮实际实现并取得编译/定向单测/隔离模拟器或真实设备保留数据证据的条目；`[~]` 表示 UI/核心测试通过但仍受外部凭据、真机矩阵或真实 Agent 闭环限制。

| ID / 反馈项 | 本轮实现与根接线 | 验证证据 | 状态 |
| --- | --- | --- | --- |
| New-01 / Onboarding 6 步 | `V1OnboardingStep` 收敛 6 步并迁移 `environment→PERMISSIONS`、`runtime→AGENTS`；删除独立设备/Linux 页并保留真实检测安装 | Onboarding 4 组单测 + 定向 415 项；测试 AVD 真实 6 步、真实 OpenCode 1.19.6 安装、旧键 `runtime/environment` 注入后恢复第 3/2 步（`01`–`08`、`25`、`26`） | [x] 6 步/迁移已实测；真实账号闭环见 AC-01 |
| AC-01 / OpenCode 认证卡 | 认证卡仅「Sign in to OpenCode / Set up later」两按钮；`preferredOpenCodeGoAuthMethodIndex` 直连 `SettingsViewModel.openProviderAuth("opencode-go")`，成功刷新真实 provider/model 与限额 | 测试 AVD 点击后直接出现真实「Sign in to OpenCode / API key / Continue / Cancel」弹窗（`05`、`06`）；真实设备保留 OpenCode Go 已连接与真实模型目录（`36`） | [x] UI/能力复用；未输入真实 key/OAuth |
| AC-02 / AC-03 / 三 Agent 统一登录 | Codex/Antigravity 认证卡复用统一 `AuthCardHeader` 与两按钮交互、既有控制器流程 | 编译 + Onboarding/品牌 UI；测试 AVD 只选 OpenCode 故未实际进入 Codex/Antigravity 安装登录；真实设备三 Agent 均 Connected（`36`） | [~] 真实 OAuth/授权码登录待用户凭据 |
| UI-01 / Application Shell 持久化 | 移除 `ROUTE_CHAT`，Home/Bots/群聊在 `V1ShellScreen` slot 内；双聊天上下文由 Activity VMStore 持有；`SaveableStateHolder` 保留 Tab/草稿/滚动；修复 `selectShellTab` 陈旧捕获 bug | Shell 52 单测 + 17 Connected Compose 测试；测试 AVD Chat 草稿跨 Tab 保留（`16`→`18`）、群聊草稿跨 Tab 保留（`22`→`23`）、底栏常驻；真实设备 Home/Bots/More 与数据保留（`30`、`31`、`40`、`41`） | [x] |
| UI-02 / 设计系统与品牌 | 单色 Token/Material 全槽位映射、按钮按压态；官方品牌 `AgentBrandIcon/Badge` 全页面统一（Onboarding/ModelPicker/Agents/Subscriptions/ProviderConnect/Bot 编辑/MCP/环境/项目/Chat 空态/群聊回退） | designsystem 23 单测 + Legal 16 + 边界 19（清理后 7 个真实模块）；测试 AVD 深色 Welcome（`27`）；真实设备三 Agent 品牌行（`36`、`37`）；商标/许可限制见 12 | [x] 固定色槽位限制已登记 |
| UI-03 / CH-09 / Composer | 加号仅真实附件选择，删除混合扩展面板；`MProgressiveComposer` 纯状态机、未聚焦不强制展开、有内容保留、运行中 Stop 不跳模型；模型/工作区入口独立 | designsystem 23 + Shell 52/17；测试 AVD 加号直开 DocumentsUI（`12`）、聚焦展开/键盘/底栏隐藏（`11`、`16`）、草稿保留（`18`）；真实设备折叠仅“添加附件”（`30`、`35`） | [x] |
| CH-14 / UI 模型选择器 | 事务本地 draft + 右下角固定确认、`onPreviewRuntime` 只预览不切换、`applying/applyError`、失败保留草稿；Home/Chat 根均接 `onConfirm`；运行中拒绝切换 | `V1ModelPickerTransactionTest` 16 + Logic 7 + Mapping 5 + ChatSessionController 8；测试 AVD Home/Chat 事务 Sheet 与确认/取消（`13`、`14`、`17`、`19`）；真实设备真实 OpenCode Go 模型目录、Codex 预览不切换、取消不改配置（`36`–`39`） | [x] |
| CH-15 / 会话连续性 | `V1ChatModelConfig` 原子应用/回滚；`V1ChatSessionController` 交接消息/标题/目录/草稿/附件/图片/待替换链；根 `consumeAndApply` 同步 prefs；`SessionChainTracker.onDeleteSuperseded` 清理旧 session/effort/continuity/draft/search/cache | `V1ChatSessionControllerTest` 8 + `ChatViewModelModelConfigTest` 7 + `ChatSessionSwitchTest` 15 + `SessionHandoffTest` 10 全部通过；测试 AVD 同 Runtime 确认不新建会话且保留草稿（`19`）；真实设备仅预览+取消（`37`–`39`） | [x] 核心/根接线；跨 Runtime 真实发送待凭据环境 |
| BT-01 / BT-02 / BT-04 / 群聊 | Bots 单按钮 `+` 菜单（创建 Bot/创建群聊），列表内重复入口删除；新增完整多 Bot 群聊领域/`groups.json` 原子持久化与备份/`@` 提及/广播/顺序并行编排/真实 Runtime 执行器/编辑器/聊天 UI；群聊嵌入 Bots Shell slot，退出回列表 | Bots/群聊 59 单测 + 调度 61 测试；测试 AVD 单 `+` 菜单（`20`、`21`）、创建 Alpha/Beta 与 `Team` 群聊、Shell 内群聊/底栏/草稿跨 Tab/返回列表（`22`–`24`）；真实设备保留 `测试` Bot 与菜单（`31`、`32`） | [~] 功能/UI/编排/持久化通过；真实凭据多 Bot 运行与交互审批未实测 |
| UI-04 / More | 保持一屏 10 卡并重做 44dp 图标色块/单行状态/24dp 圆角/按压反馈/精简头部 | `V1MoreLayoutTest` 11 + Shell 52/17；测试 AVD 1080×2400 一屏 10 卡（`10`）；真实设备 10 卡与真实摘要全部可见（`34`） | [x] |
| ST-01 / 回归体系 | 原生定向 344 项单测全绿；边界 19（覆盖 7 个真实模块）；Shell 仪器 17、App 冒烟 1；修正陈旧 SessionHandoff 期望与 Espresso 窗口焦点测试依赖；最终保留数据 `adb install -r` 验证旧数据完好 | 证据目录 `v1-evidence-20261220-v3`（截图/UI 树/测试摘要/真实设备前后清单）；`31`、`33`、`40`、`41`；未在 5554 运行 connected test | [x] 旧 Windows 全量基线 76 项既有失败继续披露（清理后全量 75 failed，未新增受影响面失败） |

## 12. v4 用户反馈整改补丁状态（2026-12-20，详见 14 与证据目录 `v1-evidence-20261220-v4`）

| ID / 反馈项 | 本轮实现与根接线 | 验证证据 | 状态 |
| --- | --- | --- | --- |
| WS-07 / 工作区手机文件夹 | `WorkspaceFolders` phone-only 过滤与默认路径净化；`RuntimeFolderBrowser`/`WorkspaceViewModel`/Projects 选择器仅浏览 `/sdcard` 手机文件夹并显示默认 Download；Bot 编辑/Git/日程同步 phone-only 默认目录 | `Workspace*Test` 新增断言；隔离 AVD `01`–`03` 截图/XML：无 `workspace` 条目、选择器仅手机目录、添加 Documents 成功 | [x] |
| UI-05 / 空态与顶栏精简 | `V1ChatEmptyState` 删除运行环境/智能体/模型提示方框；`V1ChatTopBar` 删除铅笔「新对话」按钮与 `onNewChat`/`startNewChat` | 隔离 AVD `04`/`05` XML 无三字段提示框与按钮节点 | [x] |
| UI-06 / 群聊 Composer 统一、精简与 @ 自动弹窗 | 群聊复用 `MProgressiveComposer`；移除接收者/广播全部/chips/底部说明与旧字符串；`BotGroupMentions.mentionQueryAtEnd/filterMentionMembers/insertMention` + 成员弹层；无 @ 默认全员/显式 @ 定向路由保留 | `BotGroupMentionsTest` 7/7；隔离 AVD `09`–`11`：无旧 UI/文案、输入 `@` 弹 Alpha/Beta、点击插入 `@Alpha ` | [x] |
| CH-18 / 气泡与整体尺寸 | 群聊 Bot 气泡改头像/气泡顶部对齐并统一承载名称/元信息/正文/工具/错误；用户气泡紧凑化；默认 UI 字号 16→15、token/按钮/Composer/时间线整体收紧，保留 48dp 触控目标 | 隔离 AVD `04`/`05`/`09`；真实设备 `real-device-03-group-chat` 已有群聊历史气泡；同条件性能与全量既有测试无回退（14 §11.4） | [x] |
| BT-05 / Bot 默认完全访问 | `MCodeV1App` Bot 上下文、`BotGroupService`、`ScheduleExecutionService` 默认自动允许权限（显式计划设置可覆写）；Bot 对话隐藏权限开关且不写全局偏好；Bot 编辑页展示「默认权限 / 完全访问」 | 既有 ChatViewModel/群聊/调度测试全绿；隔离 AVD `08` 显示默认权限完全访问；真实凭据 E2E 仍待环境（14 §14） | [x] 默认路径/UI/单测；真实凭据继续项 |
| BT-06 / 9+1 头像 5×2 | `BotAvatarPresets` 9 预设 + `randomBotAvatar`；`V1BotEditorRoute` 5 列×2 行网格含 Shuffle 随机按钮；旧 icon/color/customImage 兼容 | `BotAvatarPresetsTest` 3/3；隔离 AVD `06` XML 10 按钮两行各 5、`07` 随机截图 | [x] |
| AR-05 / Orca 清理与独立审计 | `runtime:api`/`:runtime:orca`、双 Runtime 模型/依赖/专属文档/R1 验收项移除；ADR-0006；独立审计 PASS WITH NOTES 两处 P3 已修复 | 边界 19 PASS；模块与 app 全量/定向测试；真实设备保留数据；指标/性能见 08 §10、14 §11 | [x] |

## 13. v5 用户反馈整改补丁状态（2026-12-20，详见 15 与证据目录 `v1-evidence-20261220-v5`）

| ID / 反馈项 | 本轮实现与根接线 | 验证证据 | 状态 |
| --- | --- | --- | --- |
| WS-08 / 默认对话手机 Download，不静默写入 `/workspace` | 首页存储权限提示 + 新建对话/Bot 会话权限门控与授权后自动继续；`normalizeGuestCwd(requireDeviceStorage=true)` 拒绝静默回退 `/workspace`；本地会话路径净化（Home/Bot/群聊执行器）；Codex/Antigravity 创建同样受保护 | 隔离 AVD `00`–`02`、`04`：未授权拦截 → 系统授权 → 自动新对话 → 会话目录显示 `Download · OpenCode`；模块与定向单测 | [x] |
| WS-09 / Download 项目筛选下新建对话可见 | 新会话实际目录为 `/sdcard/Download`；侧边栏项目筛选匹配目录路径，不再因会话落到 `/workspace` 而丢失 | 隔离 AVD `03`/`04` XML：Download 筛选下显示新建会话及 `Download · OpenCode` | [x] |
| CH-19 / 群聊 `@` 成员后光标置尾 | `MProgressiveComposer` 新增 `TextFieldValue` 受控重载；群聊输入改用 `TextFieldValue.Saver`，`insertMention` 后设置 `TextRange(inserted.length)`，截断同步收敛选区 | 隔离 AVD `08`/`09`：选成员后再输入 `A` 得 `@代码审查 A` | [x] |
| UI-07 / 群聊上下滚动 & 成员 @ 后继续回复 | `LazyColumn` 智能底部跟随（首次/自己发送/近底部才滚，不打断上滑）；`BotGroupPromptComposer` 注入精确成员名单 `@代码审查 (you)、@项目开发` 并禁止编造名字；既有编排精确 `@` 路由/跟进轮次保留 | 隔离 AVD 用户数据副本 `06`/`07` 实测可滚动；`BotGroupPromptComposerTest` 断言初始/跟进名单；`BotGroupOrchestrator*Test` 全绿；真实凭据模型回合继续项 | [x] 滚动/根因/单测；真实凭据继续项 |
| UI-08 / 侧边栏隐藏 Bot 与群聊对话 | `BotGroupRepository.ownedSessionIds` 汇总当前成员映射与历史消息 sessionId；`MCodeV1App` 收集 `bots.conversations` + 群聊 owned IDs 传入 recentSessions/聊天搜索/Inbox/消息搜索排除；纯函数 `buildV1BotOwnedSessionIds` | `V1RecentSessionsTest`、`BotGroupRepositoryTest`；隔离 AVD 用户数据副本 `05` 与真实设备 `real-device-v5-sidebar` 仅普通会话 | [x] |
| UI-09 / 交付卡片按文件类型显示图标 | 移植 `master` `fea57f8` `FileTypeIcon.kt`（分类/图标/语义色，扩展名+MIME）；接入 `V1TurnArtifactsCard` 更改/交付行、`V1Deliverables` 卡片、`V1FilePart`、`V1WorkspaceFilesTab` 文件/搜索行 | `FileTypeIconTest` 3/3；隔离 AVD `10`（docx）、`11`（docx/pdf/xlsx/pptx/kt/json/md/zip 同屏）、`12`（交付记录库多类型图标） | [x] |
| UI-10 / FlClash 参考克制动效与性能 | `MCodeMotion` 弹簧 token + `mPressScale` GPU 合成层按压；按钮/卡片/底部导航/侧边栏/Bots 行/More 卡片/Composer 按压与颜色过渡；Shell Tab `AnimatedContent` 轻滑淡入；抽屉弹簧滑入；群聊弹层/回到底部按钮展开淡入；避免流式列表逐项动画/模糊/重阴影；根级移除组合期 Launcher 注册 | 模块/定向/全量既有测试与 Shell 17/17、App 冒烟 1/1 通过；同条件冷启动中位 2851 ms（v4 基线 2838/2865 ms 两轮），空闲 PSS 138,879 KB（基线两轮 137,993/137,539 KB，+约0.8%）；`perf-*.txt` | [x] |
