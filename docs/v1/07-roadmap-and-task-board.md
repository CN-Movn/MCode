# 07 · v1.0 开发计划、里程碑与任务清单

> 当前状态：**M0 已完成；M1 基础/正式产品重构、v2/v3 体验整改已落地并持续验收**。正式 `MainActivity` 直接运行新 `MCodeV1App`，旧 `AndCodeApp`/预览路由/旧 UI 与旧 UI 测试共 149 个文件已删除；Bots 持久化、记忆版本/注入、独立会话、多 Bot 群聊、定时任务后台执行已通过真实模拟器闭环验证（`09`、`11`、`13`）。**Orca Runtime 集成路线已按 [ADR-0006](adr/0006-native-runtime-only.md) 正式终止，不再推进 R1；双 Runtime 模块/模型/依赖/文档已清理，MCode 原生 Runtime 为唯一正式产品架构。** 调整前历史基线为 `6fbab60`，原始研究保留在 Git 历史；原生三 Agent 的真实凭据 E2E、ARM64 真机、完整迁移矩阵签核等仍在进行。  
> 计划原则：分阶段、可回滚、每阶段产物可运行；UI 2.0、原生 Runtime、Bots/群聊、账号中心四条工作流并行，但不跳过原生验收门。  
> 版本节奏：在 `develop/v1.0` 分支小步提交；发布前版本升至 `1.0.0`（`versionCode` 单调递增），`v0.1.6` 保留为稳定回退 tag。

## 1. 里程碑总览

| 里程碑 | 目标 | 关键产出 | 退出条件 | 状态 |
| --- | --- | --- | --- | --- |
| **M0 审查与设计** | 看清现状与可行性，确定原生架构 | 本目录架构/UI/迁移/风险/路线文档与 ADR；原生 Runtime 基线核验；清理前历史基线 `6fbab60` | 用户确认原生 Runtime 唯一架构与清理决策（ADR-0006，2026-12-20） | **已完成** |
| **M1 基础与原生 Runtime 门槛** | 建立模块边界与设计系统基础；验证原生三 Agent 与产品 UI | `:core:model`/`:core:common`/`:core:designsystem`/`:feature:shell` 模块与边界守护；原生 Runtime 真实安装/对话/后台任务验证；正式新 UI 与 Bots/群聊落地；清理双 Runtime 遗留 | 原生 Runtime 验收门 G1–G6 证据持续补齐；迁移矩阵逐项签核；无无效双 Runtime 抽象 | **进行中（核心完成；真实凭据/真机矩阵与部分旧能力回归待补）** |
| **M2 App Core 与数据迁移** | 领域模型/数据归属、Room/加密边界、迁移器；账号中心与 Bots/群聊核心数据 | 迁移 schema/导入器/回滚；三平台真实账号与额度契约；Bot/群聊持久化与统一调度核心 + 单元测试 | 旧数据升级/降级仪器测试通过；账号中心真实接口契约测试；Bots/调度领域测试 | **部分提前落地（迭代 2/3 已落地 `files/bots` 持久化/记忆版本/群聊；Room 与旧数据迁移器尚未开始）** |
| **M3 UI 2.0 壳与主页** | 设计系统组件库、三 Tab Shell、侧边栏、主页、订阅页首版、更多页入口；聊天迁移 | `core:designsystem` 组件；`feature:shell`/chat/accounts/more/bots UI；抽屉旧功能全部可达；浅/深色/大字号/无障碍测试 | 主页→流式→审批→交付→停止→恢复 E2E；抽屉项目筛选/置顶/手动排序/拖拽回归；无功能缺失 | **进行中（正式 `MCodeV1App` 根、新 Chat、三 Tab/侧边栏/搜索、More 10 个新页已落地并删除旧 UI；剩余：完整迁移矩阵与无障碍/真机回归）** |
| **M4 Bots 完整化与工具中心** | Bots/群聊全能力上线；逐项迁移更多页目的地；Worktree/多 Agent 并行；交付库 | Bot/群聊 CRUD/会话/记忆/定时/后台/通知；项目/文件/Agent/Git/终端/MCP/环境/设置新入口；Worktree 能力；交付库 | 迁移矩阵所有“现有能力”为通过；Bots/群聊全流程真机/后台测试；Worktree/并行验收 | **进行中（已提前落地 Bots/群聊核心、项目/文件/订阅/Agent/终端/Git/MCP/环境/设置新页面；旧非核心设置项、后台通知真机矩阵与完整迁移验收待完成）** |
| **M5 回归、性能、发布** | 全量回归、迁移验证、性能与功耗、发布 1.0.0 | 真机矩阵报告、性能基准、F-Droid/Play/GitHub 构建、许可证/隐私/文档更新、Release Notes 与 APK | 发布检查表全部通过；无 P0/P1 缺陷；用户验收 | 待开始 |

> 时间估算不在本轮承诺；按可用人力与真机验证结果细化任务看板。

## 2. 关键验收门（原生 Runtime）

> 原 Orca R1 门槛已随 [ADR-0006](adr/0006-native-runtime-only.md) 废止。以下验收门只针对正式原生 Runtime 与产品能力，不因清理或简化而取消。

### 2.1 验收内容

| 编号 | 验证项 | 方法 | 通过标准 |
| --- | --- | --- | --- |
| G1 | 本地环境安装、更新、回滚、删除 | 参考设备/模拟器执行 OpenCode/Codex/Antigravity 安装/更新/回滚/删除，检查磁盘、ABI、SHA-256 与重启恢复 | 全流程可恢复且无残留进程/socket；空间提示准确；`github`/`fdroid`/`play` 构建合规（F-Droid 无 GMS/Firebase，Play 权限受限） |
| G2 | 生命周期、资源与功耗 | 前后台切换、锁屏、Doze、杀应用/杀 Agent、网络切换、更新中断、空闲停止；记录启动/内存/电量 | 活跃回合租约/FGS/WakeLock 正确、空闲释放；无孤儿进程；中断后状态准确可恢复/继续且不重复执行工具；资源指标符合预算趋势 |
| G3 | 原生三 Agent 真实 E2E | 在 OpenCode、Codex、Antigravity 原生 Runtime 中各完成真实登录/模型目录/流式回合/工具/审批/提问/取消/附件/重启恢复；验证 MCode `present` 交付与设置/日程桥；验证远程 OpenCode 连接 | 三个 Agent 均完成真实回合与至少一项工具动作；无静默失败；交付卡片链路可用；远程 OpenCode V1/V2 连接与切换通过；授权/凭据不泄漏 |
| G4 | 数据、状态与 UI 迁移 | 使用 v0.1.6 真实数据夹具执行升级→验证→回退→旧代码读取；逐项核对迁移矩阵与 UI 入口 | 置顶/排序/草稿/日程/交付/会话可达性不丢；单一事实源无双写；迁移矩阵所有原生现有能力标记通过；无功能缺失 |
| G5 | 安全、隐私与合规 | 日志/诊断/崩溃脱敏测试；导出组件/Intent/网络配置检查；许可证/第三方声明/法律文档审计；F-Droid/Play 扫描项 | 本地服务仅回环；无 token/凭据出现在日志/数据库/崩溃；分析/崩溃上报 opt-in；许可证与文档完整；隐私文案与真实行为一致 |
| G6 | Bots/群聊与后台执行 | 真机创建/编辑/删除 Bot 与群聊、记忆版本/恢复、定时到点/立即运行/失败/重启恢复/通知深链/审批等待 | 全流程真实可用；后台失败/跳过原因如实呈现；无演示数据；无孤儿定时任务 |

### 2.2 决策输出

- 任一验收门失败/部分通过：记录根因与证据，进入风险台账（`06`）并持续修复；不得删除有效测试、降低断言或把原生功能静默降级；不得重开外部常驻服务端/双 Runtime 路线（如确需变更须新 ADR 与用户确认）。
- 任何情况下都**不删除**已验证的原生 Runtime 代码与用户数据，不用占位实现补洞。

## 3. 四条并行工作流（M1 起）

### 3.1 工作流 A：原生 Runtime 与基础架构

- [x] A-01 建立并维护 `:core:model`、`:core:common`、`:core:designsystem`、`:feature:shell` 与真实模块边界（`:app`、`:agentdisplay`、`:benchmark`）；不保留无产品消费者的双 Runtime 模块/抽象。
- [ ] A-02 继续完善现有原生 Runtime 能力与领域模型：`RuntimeRegistry`/`RuntimeTarget`/`OpenCodeBackend` 兼容门面逐步解耦，新 UI 不泄漏原始 DTO；保持旧底层业务测试。
- [ ] A-03 原生会话绑定与连续性：以不可变 `ConversationId` 关联 Agent 会话；跨 Runtime 仅通过显式交接；不静默切换/重放；完善状态与失败回滚测试。
- [ ] A-04 生命周期协调：将工作租约/FGS/WakeLock/空闲停止/恢复策略接入现有 `RuntimeWorkTracker`、`LocalRuntimeService`、`CodexKeepAliveService`、`ScheduleExecutionService`，补单元/仪器测试。
- [ ] A-05 原生环境管理：`LocalRuntimeManager`/`LocalRuntimeInstaller`/`LocalRuntimeUpdateEngine`/`LocalRuntimeService` 的安装、校验、更新、回滚、删除与空间/ABI 检查。
- [ ] A-06 原生三 Agent 与远程 OpenCode 协议适配：OpenCode ACP、Codex app-server、Antigravity PTY、Remote OpenCode V1/V2 契约与真实回归；能力声明驱动 UI。
- [ ] A-07 原生进程管理：PID/退出原因记录、`ProcessTree` 清理、陈旧锁/socket/孤儿进程处理、诊断数据源与脱敏。
- [ ] A-08 后续按需抽取 `:runtime:local`、`:runtime:agents` 模块，保留既有测试；当前未抽取前不保留空壳模块。
- [ ] A-09 Worktree/Git 原生能力：先保留现有只读解析，原生实现窗口/创建/切换/删除/状态/diff/提交推送能力声明与测试。
- [ ] A-10 架构守护测试：feature 不依赖 app 或具体 runtime 实现、不泄漏原始 DTO、不双写；边界脚本覆盖 7 个真实模块；依赖/许可证清单同步。

### 3.2 工作流 B：设计系统与 UI 2.0

- [x] B-01 `:core:designsystem`：Token（颜色/字阶/间距/圆角/动效）、主题（浅/深/跟随系统，动态取色关闭为默认）、字体缩放、现有主题偏好映射。
- [x] B-02 基础组件与预览：按钮/圆钮/chip/card/头像/气泡/composer/底部导航/抽屉组件/进度/行/卡片/弹层/空错加载态/骨架/搜索栏；浅深色+大字号预览与组件测试。
- [~] B-03 `:feature:shell`：App Shell、三 Tab 底部导航与独立返回栈、预测式返回、Deep Link 新路由映射、平板/折叠屏适配、旧路由桥。
- [~] B-04 `MSidebar`：主导航、聊天区、项目筛选、置顶区、最近/手动排序、拖拽与长按菜单、多选、搜索、底部新建/搜索/设置；迁移 `DrawerModel` 纯逻辑与测试；模糊/降级方案验证。
- [x] B-05 主页空态：问候语、渐进式 Composer、统一模型/智能体/项目选择器与 sheet、附件/语音入口、运行时未就绪状态；真实模型/能力数据。
- [~] B-06 对话页：消息组件、工具活动、子 Agent、审批/提问、交付卡片、队列/Steer、停止、错误/恢复、滚动性能；逐项对齐迁移矩阵 CH 区。
- [x] B-07 更多页：2 列 5 行卡片、真实摘要、长按置顶/拖拽、底部搜索胶囊、统一搜索页与语音入口。
- [~] B-08 订阅与账号中心 UI：Provider 卡片、窗口/分组/倒计时/空错过期态、账号管理页/弹层、登录流程承载、刷新动画。
- [x] B-09 Bots/群聊 UI：列表/空态/单一 `+` 菜单/拖拽、创建编辑页、Bot 会话页、群聊聊天/编辑器、Bot 设置（记忆/定时/通知/会话/危险区）。
- [~] B-10 工作区迁移：项目、文件与交付库页面、Agent 管理、Git/Worktree、终端、MCP/技能、已安排、环境、设置；逐项替换旧入口，保留旧功能可达。
- [ ] B-11 性能与无障碍验证：Baseline/Startup Profile 更新、流式/长会话/抽屉基准、TalkBack/大字号/RTL/浅深色逐页检查、截图基线。

### 3.3 工作流 C：账号与订阅中心（原生实现）

- [ ] C-01 维护通用 `AccountModels` 与真实性规则：`ProviderAccount`/`UsageSnapshot`/`UsageSource`/`UsageStatus`，实现真实性守卫（禁止硬编码值进产品构建的静态检查/测试）。
- [ ] C-02 原生账号适配：封装现有 Codex 登录/额度（app-server）、Antigravity 登录/`/usage`、OpenCode Provider 认证/OpenCode Go 用量；保持现有向导与凭据路径兼容。
- [ ] C-03 多账号能力（按原生后端真实支持）：Codex 隔离 home 账号添加/切换/移除/每账号额度；Antigravity 保存/共享登录切换/影响提示；OpenCode 按 Provider 凭据管理。
- [ ] C-04 归一化缓存/刷新调度：Room 快照（`fetchedAt`/`source`/`resetsAt`/groups），前台可见刷新、手动刷新、去重/超时/局部失败，不存 secret。
- [ ] C-05 UI 联调：三平台真实账号测试（至少一个订阅账号 + 一个 API Key/无额度账号 + 未登录/失败态）；倒计时/过期/口径切换；账号切换确认与实际影响验证。
- [ ] C-06 文档/隐私：说明各平台数据来源、限制与凭据存储；不伪造字段的测试用例与用户帮助文案。

### 3.4 工作流 D：Bots、群聊、调度与通知

- [x] D-01 领域与持久化：`Bot`、`BotConversationMeta`、`BotMemoryRevision`、`BotSchedule`、多 Bot 群聊 `BotGroup*` 模型与 `files/bots/` 原子存储/备份恢复。
- [~] D-02 Bot/群聊仓库与执行用例：CRUD/置顶/排序/校验/头像存储；创建/继续 Bot 会话、上下文注入、配置变更生效规则、删除确认与运行中保护、会话保留策略；群聊顺序/并行/@/广播/轮次编排与真实 Runtime 执行器。
- [~] D-03 记忆子系统：原子读写、版本历史/恢复/来源记录、大小/数量限制、guest 记忆文件桥、路径安全与测试。
- [~] D-04 统一调度 v2：扩展现有 Schedule 模型/仓库支持 Bot/会话目标；Alarm/FGS/Doze/精确闹钟权限/开机重排/重试/看门狗/运行记录与延迟跳过原因。
- [~] D-05 通知子系统：统一渠道与 Bot 通知（完成/失败/等待输入/审批）、Deep Link 直达、动作回调、权限与关闭开关、去重/取消；Inbox 归属明确。
- [ ] D-06 UI 联调：Bot 列表/详情/设置/会话/记忆/定时/通知全流程真实设备测试；多 Bot 同 Agent 不同配置、后台/杀进程/重启/低电量场景。
- [~] D-07 迁移与回归：旧 Schedules/运行记录升级兼容；桌面小组件/悬浮 Todo/Deep Link 与新路由联动。

## 4. 详细任务清单（按阶段）

### M0 · 设计与历史基线（已完成）

- [x] T-0001 冻结基线（`v0.1.6` / `fea57f8`）并对比 v0.1.5。
- [x] T-0002 审查 MCode 主源码、manifest、构建、测试、文档、数据存储与既有功能。
- [x] T-0003 审查 AndCode 上游与原生三 Agent（OpenCode/Codex/Antigravity）现有实现与文档。
- [x] T-0004 核验原生三 Agent 发布/下载来源、体积、许可证与 PRoot/Termux 运行基线。
- [x] T-0005 在模拟器验证原生 Runtime 安装、PRoot 进程、Agent 运行与后台任务链路。
- [x] T-0006 输出现状审查、总体架构、UI 规范、迁移矩阵、风险、路线图、测试报告与 ADR（本目录）；Orca 研究历史保留在 Git 历史（`6fbab60`）。
- [x] T-0007 基线 `assembleFdroidDebug` 构建成功并记录宿主单测结果与限制（见 08）。
- [x] T-0008 用户确认：原生 Runtime 唯一正式架构（ADR-0006）、更多页 10 个卡片、仅浅色/深色/跟随系统主题。
- [x] T-0009 将确认结果写回文档中心、ADR 状态与任务板（commit 记录于 Git 历史）。

### M1 · 基础与原生 Runtime（进行中）

- [x] T-1001 建立/维护 Gradle 模块骨架与依赖方向守护；保持 `:app` 可构建、旧功能可用。当前真实模块为 `:app`、`:agentdisplay`、`:benchmark`、`:core:model`、`:core:common`、`:core:designsystem`、`:feature:shell`；`scripts/verify_v1_module_boundaries.py` 覆盖 7 个模块并 PASS；已按 ADR-0006 移除 `:runtime:api`/`:runtime:orca` 等无消费者实验模块。
- [~] T-1002 领域模型与原生 Runtime 边界：`core:model` 保留 `AgentKind`/`ConversationId`/`Bot*`/`BotGroup*`/通用 Account 模型；旧原生 Runtime 适配器与业务层继续通过测试；后续按真实使用逐步解耦，不保留无人使用的端口抽象。
- [~] T-1003 生命周期协调：原生工作租约/FGS/WakeLock/后台宽限期/重复释放幂等已接入现有 `RuntimeWorkTracker`/`LocalRuntimeService`/`CodexKeepAliveService`/`ScheduleExecutionService` 的基础与单测；真机前后台/Doze 矩阵继续。
- [~] T-1004 建立 Linux CI（或等价干净 POSIX 环境）测试基线，记录 v0.1.6 与当前模块测试真实结果，修复/隔离宿主相关差异并记录原因。已通过新增模块单测、边界测试、Shell 仪器测试；修复 API 37 Espresso `InputManager` 反射崩溃；**待完成**：旧 76–78 个 Windows 单测失败的 Linux CI 归因与归档。
- [x] T-1005 设计系统基础 Token/主题/核心组件 + 预览/测试：浅深主题、旧主题映射、悬浮圆钮/胶囊按钮/卡片/底部导航/Composer/搜索/头像/空错态/进度/活动行等；品牌图标统一；`V1ShellScreen` 三 Tab、侧边栏、搜索覆盖层、More 10 卡、主页/Bots/群聊已接入。
- [~] T-1006 原生 Runtime 真实验证：本地 OpenCode 1.19.6 真实安装/真实对话、Bot 记忆/定时后台执行、App Shell/More/侧边栏等已实测；OpenCode 提供商连接/断开 UI 已接真实控制器。**待完成**：真实三 Agent 凭据 E2E（G3）、ARM64 真机与安装/更新/回滚（G1/G2）、后台/功耗/外联合规（G2/G5）。
- [x] T-1007 按 ADR-0006 正式终止 Orca Runtime 路线并清理：移除 `runtime:api`/`runtime:orca` 模块、双 Runtime 模型、Orca 专属脱敏规则与文档/验收项；历史保留在 Git `6fbab60`；当前树仅保留原生 Runtime 架构（清理指标见 08 §10）。
- [ ] T-1008 旧数据清单与迁移设计评审（字段级映射、ID 规则、备份/回滚测试计划）。
- [x] T-1009 推翻旧 UI/预览壳层，落地正式 `MCodeV1App`（新 Chat、真实 Bots：持久化/记忆/独立会话/统一调度后台执行、More 10 个真实页面、订阅页 OpenCode 提供商连接/断开 UI），删除旧 UI 与旧 UI 测试，并在 `Pixel_8_API37` 完成真实运行验证（09、08、证据目录 `v1-evidence-20261220`）。
- [~] T-1010 Onboarding（6 步：欢迎/权限/Agent 真实安装/可跳过认证/真实模型目录/完成确认），进度持久化、中断恢复、升级继承与环境页设置向导重入；30 项单测与模拟器真实 OpenCode 1.19.6 安装/完成/重启恢复/旧键迁移验证；**待完成**：Codex/Antigravity 在最终设备完整安装与真实账号闭环（需用户凭据/真机矩阵）。
- [~] T-1011 渐进式 Composer 与统一 Agent/Provider/模型选择入口（Home/Chat/Bots 共用，聚焦展开、键盘联动、隐藏底栏、事务确认/取消/失败回滚、工作目录/附件渐进披露、能力门控）；已完成状态机/事务/根接线与模拟器验证；**待完成**：多账号切换（后端暂无 API）与 Chat 麦克风语音输入接线。
- [~] T-1012 More 一屏 2×5 10 卡 + 侧边栏项目筛选/置顶/手动排序与拖拽/重命名/批量删除归档/消息全文搜索 + 归档/收件箱/搜索新路由；已完成布局/模型单测、Shell 仪器测试、模拟器与真实设备验证；**待完成**：跨 Runtime 真实多会话数据回归与完整迁移矩阵签核。
- [~] T-1013 旧版设置与系统能力迁移（语音/TTS/唤醒词、ADB、Android 控制/浏览器/悬浮待办、诊断、GitHub、模型可见性、项目 actions、Archive/Inbox/消息搜索）；已完成新 UI 页面与真实偏好/服务/仓库接线、编译与单测；**待完成**：真实设备上的 ADB 配对重连、无障碍/悬浮窗权限、唤醒词模型下载/识别、GitHub 完整登录与逐项签核。
- [~] T-1014 Bots 多实例健壮性与通知深链：并发持久化/损坏备份恢复/记忆与会话隔离/调度运行时解析/实时模型权威/失败关联/通知携带 BotId 与上下文提供者生命周期；已完成根因修复与定向测试、根接线；**待完成**：多 Bot 同时后台执行的设备级计时/通知/Alarm/FGS 真机矩阵。
- [x] T-1015 多 Bot 群聊与体验整改落地：`BotGroup*` 领域/持久化/编排/真实 Runtime 执行器/编辑器/Shell 内群聊 UI、Composer 状态机/事务模型选择/会话连续性、6 步 Onboarding 与品牌统一；定向 344 项原生单测 + 模块边界 + Shell 仪器 + App 冒烟通过（13、08）。

### M2 · App Core 与数据迁移

- [ ] T-2001 `:core:database` Room schema v1、加密边界、schema 导出/迁移测试；`SecureSettingsRepository` 旧键读取适配器。
- [ ] T-2002 旧数据幂等导入器 + 备份/回滚：偏好（置顶/手动排序/主题/设置）、会话索引、草稿、交付/TurnArtifacts、Schedules/Runs、Bots/群聊；会话 ID 映射。
- [ ] T-2003 原生账号管理实现（C-01–C-04）与契约/安全测试；三平台账号/额度原生适配完成。
- [ ] T-2004 Bot/群聊领域/Room/文件模型与 CRUD 用例、记忆版本核心（D-01–D-03 数据部分）。
- [ ] T-2005 统一 Schedule v2 领域/迁移/调度服务适配（D-04 核心）及旧调度停用防双触发。
- [ ] T-2006 交付库索引/TurnArtifacts 新模型迁移、快照兼容与重建测试。
- [ ] T-2007 升级/降级仪器测试（v0.1.6 数据夹具 → v1.0 → 回退）通过；无数据丢失。

### M3 · UI 2.0 壳与主页

- [x] T-3001 设计系统全部组件与浅深色/大字号/RTL/预览与测试（B-01/B-02）。
- [~] T-3002 App Shell + 三 Tab + 侧边栏与持久状态（B-03/B-04）；旧抽屉功能回归通过；无障碍/折叠屏回归继续。
- [~] T-3003 主页空态/对话页迁移（B-05/B-06）；CH 区迁移矩阵逐项通过；流式/长会话性能达标待签核。
- [~] T-3004 订阅与账号中心 UI 联调（B-08/C-05）；真实账号测试与空错过期态走查。
- [x] T-3005 更多页网格/置顶/搜索 + 统一搜索首版（B-07/UI-05）；新壳统一入口。
- [~] T-3006 深链/小组件/语音/TTS/唤醒词/悬浮 Todo 与新壳联调；现有仪器测试迁移/通过。
- [ ] T-3007 M3 演示脚本验收：新建→切 Agent/模型→发送→工具→审批→交付→停止/恢复→切 Bot/群聊→订阅→抽屉排序全链路真实数据通过。

### M4 · Bots 完整化与工具中心

- [~] T-4001 Bots/群聊 UI 与领域核心 + Bot 执行/记忆/调度/通知闭环（B-09/D-02–D-06），真机后台/前台/权限/失败测试通过。
- [~] T-4002 更多页目的地逐项迁移：项目、文件与交付库、Agent 管理、Git/Worktree、终端、MCP/技能、已安排、环境、设置；旧入口去重且旧功能全可达。
- [ ] T-4003 Worktree/Git 原生能力与多 Agent 并行执行（v1.0 范围）：按原生 `WorkspaceGit`/`Runtime` 实现/接入，状态/冲突/删除/孤儿清理/取消与失败处理；UI 真实可用。
- [~] T-4004 通知与 Inbox 统一，Bot 主动通知/Deep Link/动作回传真实测试。
- [ ] T-4005 升级迁移二次覆盖（含 M2–M4 新表），迁移矩阵全部现有能力标记“通过”。

### M5 · 回归、性能与发布

- [ ] T-5001 全量单元/仪器/UI 测试在干净 CI 与真机矩阵执行并归档报告（Android 8/10/12/14/16，x86_64 模拟器，ARM64 真机；github/fdroid/play flavor）。
- [ ] T-5002 性能/功耗/存储/长会话/大输出/后台/恢复基准，与 v0.1.6 对比无不可接受回退；记录原生三 Agent 资源画像。
- [ ] T-5003 安全/隐私/许可证/合规审计：日志脱敏、导出组件、本地服务绑定、分析开关、`THIRD_PARTY_*`/法律页、F-Droid 构建无 GMS、Play 权限合规。
- [ ] T-5004 版本升级到 `1.0.0`（版本码、发布说明、README、迁移/已知限制/致谢）；生成 `MCode-universal-1.0.0.apk` 并校验签名/安装升级。
- [ ] T-5005 发布后回滚演练：确认 `v0.1.6` 可重新安装/数据可读（按迁移回退策略）；保留 issue 反馈与诊断入口。
- [ ] T-5006 完成本目录所有文档的版本号、状态、风险与技术决策记录更新，关闭任务板。

## 5. 发布检查表（1.0.0）

- [ ] 原生 Runtime 验收门 G1–G6 证据完整；原 Orca 路线清理保持完成（当前树无 `runtime:api`/`runtime:orca`、Orca 运行入口/配置/打包资源/实验代码；历史仅在 Git `6fbab60` 与 ADR-0006 中说明）。
- [ ] 迁移矩阵中所有“现有能力”行状态为通过；没有未说明的功能删除；范围外项目在文档中明确。
- [ ] 无占位/模拟数据进入产品构建：账号中心、Bots/群聊、交付、Worktree、Agent 管理均为真实实现/真实错误态。
- [ ] 包名 `com.movn.mcode`、签名、flavor、minSdk/ABI、`allowBackup=false`、无密钥/无 `google-services.json` 入库。
- [ ] 关键真实流程通过：本地三 Agent 登录/对话/工具/审批/取消/恢复；交付卡片预览/快照；Bots/群聊定时/后台/通知；订阅三平台真实数据显示/切换；抽屉筛选/置顶/手动拖拽；终端/文件/MCP/环境。
- [ ] 性能/功耗/内存/存储达标；空闲不持 WakeLock；原生 Runtime 空闲停止与残留进程清理验证；无 P0/P1 缺陷。
- [ ] 文档：README 版本/功能/构建/已知限制、隐私/安全/第三方声明/法律、`docs/v1` 更新、Release Notes。
- [ ] 发布产物归档与回滚路径（tag `v0.1.6` 保留，新 tag `v1.0.0`，APK + 校验和）。

## 6. 开发协作约定（跨会话连续性）

- 每个会话开始先读 `docs/v1/README.md`、`07-roadmap-and-task-board.md` 与相关 ADR/风险/迁移矩阵；结束时更新任务状态、风险与验证记录，不把未验证写成通过。
- 任何改变关键路线、数据归属、协议/版本、安全默认值的决定，新增/更新 ADR；任何新实测数字进测试报告，不散落在聊天记录。
- 提交粒度：每个任务可独立构建/测试；提交信息说明任务 ID（如 `feat(runtime): ... (T-1002)`）；不提交构建产物、密钥、临时 PoC 日志中的敏感 token。
- 禁止“只做展示”的假实现；未完成功能通过能力声明隐藏或显示明确未实现原因，不以演示数据过验收。

## 7. M1 迭代 3 · v3 用户反馈 13 项整改（2026-12-20，详见 13 与 `v1-evidence-20261220-v3`）

- [x] T-1016 Onboarding 6 步收敛与旧进度迁移：删除设备/Linux 独立页，`environment`/`runtime` 键迁移至 Permissions/Agents；测试 AVD 真实 6 步 + 真实 OpenCode 1.19.6 安装 + 真实旧键注入恢复验证（13 §1）。
- [x] T-1017 官方品牌图标全局统一与认证卡统一：单色 Design System/Material 槽位/品牌组件；Onboarding/ModelPicker/Agents/订阅/ProviderConnect/Bot 编辑/MCP/环境/项目/Chat 空态/群聊回退接入；OpenCode 认证卡仅两按钮并直连真实 OpenCode Go，测试 AVD 真实弹窗验证；真实设备三 Agent 品牌/连接目录可见，真实 OAuth 登录待凭据（13 §2–3、11）。
- [x] T-1018 附件专用加号 + Composer 状态机 + 事务模型选择器：删除混合扩展面板；纯状态机/未聚焦不强制展开；右下角固定确认/本地 draft/预览不切换/取消无变化/失败保留草稿；Home/Chat 根 `onConfirm` 已接线（13 §4–6）。
- [x] T-1019 会话连续性与持久 Application Shell：`V1ChatSessionController` 跨 Runtime 交接/`consumeAndApply`/superseded 清理 hook；双聊天 ViewModel 上下文、slot/SaveableStateHolder、底栏持久；测试 AVD 验证 Chat/群聊草稿跨 Tab 保留与底栏常驻，修复真实模拟器发现的 `selectShellTab` 陈旧捕获 bug（13 §7–8）。
- [~] T-1020 多 Bot 群聊完整闭环：Bots 单 `+` 菜单、群聊持久化/编排/真实执行器/编辑器/Shell 内群聊 UI、@/广播/顺序并行/轮次/超时/取消/重试/重启恢复；Bots/群聊 59 项单测 + 测试 AVD 真实创建 Alpha/Beta 与 Team 群聊/底栏/草稿/返回列表验证；真实凭据多 Bot 运行与交互审批待用户环境（13 §9）。
- [x] T-1021 More 一屏重做与可信回归验收：一屏 10 卡/视觉层级；原生定向 344 项单测、模块边界 19 项、Shell 仪器 17 项、App 冒烟 1 项、Legal 16 项全绿；真实设备保留数据 `adb install -r` 验证旧数据完好/Onboarding 不重弹/真实模型目录可读；未在 5554 运行 connected test（13 §10–14、08 §10）。
- [ ] T-1022 外部凭据与真机矩阵继续项：真实三 Agent 凭据登录与跨 Runtime 发送/工具交付闭环、真实多 Bot 群聊回合、旧非核心设置能力逐项设备签核与 ARM64/多 Android 版本矩阵；Orca 路线清理项已完成（ADR-0006）。

## 8. M1 迭代 4 · v4 用户反馈 10 项整改与 Orca 最终清理（2026-12-20，详见 14 与 `v1-evidence-20261220-v4`）

- [x] T-1023 工作区收敛为默认 Download 与手机文件夹：删除 `workspace` Linux 内部条目，添加工作区选择器仅浏览 `/sdcard`（含存储授权提示）；Bot 编辑/项目/Git/日程默认同步；测试与隔离 AVD `01`–`03` 通过。
- [x] T-1024 聊天/群聊 UI 整改：删除空态运行环境/智能体/模型提示框与顶栏铅笔按钮；群聊复用 `MProgressiveComposer`、移除接收者/广播全部/chips/共享上下文说明；输入 `@` 自动弹成员列表并插入提及；群聊 Bot 气泡与头像顶部对齐、用户气泡紧凑化；默认 UI 字号 15 与 token/组件尺寸整体收紧；测试与 `04`–`05`、`09`–`11` 证据通过。
- [x] T-1025 Bot 默认完全访问与 9+1 头像：Bot 对话/群聊/Bot 计划默认自动允许权限（显式计划覆写保留）、Bot 编辑页展示完全访问；9 个 icon+color 预设 + 随机按钮 5 列 2 行；`BotAvatarPresetsTest` 与隔离 AVD `06`–`08` 通过。
- [x] T-1026 Orca Runtime 终止清理与独立审计：清理提交 `ee80d2e` 合并 `321760b`，ADR-0006/README/05/06/07/08/09/11/12/13 更新，历史保留 Git `6fbab60`；独立二次审计 PASS WITH NOTES 两处 P3 在 `f51a848` 修复；边界 19 PASS、最终 APK `37,411,828` 字节、同条件启动/内存实测与 `emulator-5554` 保留数据 `install -r` 验证完成。
- [ ] T-1027 外部凭据与平台矩阵继续项（延续 T-1022）：真实凭据三 Agent 登录/工具/交付 E2E、跨 Runtime 真实发送、真实多 Bot 群聊后台回合、ARM64 与多 Android 版本矩阵、Linux CI 归因、旧非核心设置能力逐项设备签核。

## 9. M1 迭代 5 · v5 用户反馈 7 项整改（2026-12-20，详见 15 与 `v1-evidence-20261220-v5`）

- [x] T-1028 默认对话不再静默写入 `/workspace`：首页存储权限提示、新建对话/Bot 权限门控与授权后自动继续、`normalizeGuestCwd(requireDeviceStorage=true)` 拒绝静默回退、本地会话路径净化；隔离 AVD 授权流程、Download 会话与真实设备 `install -r` 验证通过。
- [x] T-1029 Download 筛选下新建对话可见：新会话目录实际为 `/sdcard/Download`，侧边栏 Download 筛选命中 `Download · OpenCode`；证据 `03`/`04`。
- [x] T-1030 群聊 `@` 成员插入后光标置尾：`MProgressiveComposer` 新增 `TextFieldValue` 受控重载，插入后设置 `TextRange(inserted.length)`；证据 `08`/`09` 文本 `@代码审查 A`。
- [x] T-1031 群聊滚动与成员 @ 后跟进：`LazyColumn` 智能底部跟随 + `BotGroupPromptComposer` 精确成员名单；隔离 AVD `06`/`07` 滚动实测、提示词/编排单测通过；真实凭据模型回合列继续项。
- [x] T-1032 侧边栏隐藏 Bot 与群聊会话：`BotGroupRepository.ownedSessionIds`（当前成员映射 + 历史消息 sessionId）+ `BotRepository.conversations` 排除 recentSessions/搜索/Inbox；用户数据副本与真实设备侧边栏证据 `05`、`real-device-v5-sidebar`。
- [x] T-1033 交付卡片文件类型图标：移植 `master` `fea57f8` `FileTypeIcon.kt` 并接入时间线交付/更改行、交付记录库、文件附件与文件列表/搜索；`FileTypeIconTest` 3/3、证据 `10`–`12`。
- [x] T-1034 FlClash 参考克制动效与性能：弹簧按压 `mPressScale`（`graphicsLayer`）、按钮/卡片/底部导航/侧边栏/Bots 行/More/Composer 过渡、Shell Tab `AnimatedContent` 轻滑淡入、抽屉弹簧、群聊弹层与回到底部动画；同条件冷启动/PSS 实测与测试通过。
- [ ] T-1035 外部凭据与平台矩阵继续项（延续 T-1027）：真实模型群聊「成员 @ 后自动跟进」端到端回合、真实三 Agent 凭据 E2E、真实跨 Runtime 发送、ARM64 与多 Android 版本矩阵、Linux CI 归因、真实设备用户授予共享存储权限后的 UI 回归。
