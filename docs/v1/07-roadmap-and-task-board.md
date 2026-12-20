# 07 · v1.0 开发计划、里程碑与任务清单

> 当前状态：**M0 已完成；M1 迭代 1 已完成，迭代 2（正式产品重构）与 v2 体验重构进行中**。正式 `MainActivity` 已直接运行新 `MCodeV1App`，旧 `AndCodeApp`/预览路由/旧 UI 与旧 UI 测试共 149 个文件已删除；Bots 持久化、记忆版本/注入、独立会话、定时任务后台执行已通过真实模拟器闭环验证（`09`、`08` §7）；v2 体验重构已落地新 Onboarding、渐进式 Composer/统一模型选择、一屏 More、侧边栏管理、旧版设置/归档/搜索迁移、Bot 多实例修复与 Orca 产品化适配器（`11`、`10`）；Orca 的 **R1 仍未通过**（真实三 Agent E2E、ARM64 真机、生命周期/功耗、Relay/AES-GCM 后续项/压缩帧等未完成，`ORCA_PRIMARY` 未启用）。  
> 计划原则：分阶段、可回滚、每阶段产物可运行；UI 2.0、Runtime、Bots、订阅中心四条工作流在接口冻结后并行，但不跳过 R1 门槛。  
> 版本节奏：在 `develop/v1.0` 分支小步提交；发布前版本升至 `1.0.0`（`versionCode` 单调递增），`v0.1.6` 保留为稳定回退 tag。

## 1. 里程碑总览

| 里程碑 | 目标 | 关键产出 | 退出条件 | 状态 |
| --- | --- | --- | --- | --- |
| **M0 审查与设计** | 看清现状与可行性，确定路线 | 本目录 8 份文档 + 5 份 ADR；R0 服务端级 PRoot 实测；基线构建记录 | 用户确认路线与设计选项（2026-12-20 已完成） | **已完成** |
| **M1 基础与 R1 门槛** | 冻结接口、搭好设计系统基础；完成 Orca 真实门槛验证；决定 Runtime 默认策略 | `:core:model`/`:runtime:api`/`:core:designsystem` 骨架；Kotlin Orca 客户端最小验证；R1 报告与数据（真机/真实 Agent/内存/启动/功耗）；ADR-0002 状态更新 | R1 G1–G5 全部有数据与结论；若不通过则记录并切换原生优先 | **进行中（迭代 1 完成；迭代 2 已落地正式新 UI/真实 Bots/More 10 目的地并实测；Orca 28 单测 + 4 真机 libsodium + live loopback 通过；真实三 Agent E2E 与 ARM64 门槛待完成，R1 未通过）** |
| **M2 App Core 与数据迁移** | 领域端口落地、Room/加密边界、迁移器；账号中心后端与 UI；Bots 数据/记忆/调度核心 | 迁移 schema/导入器/回滚；AccountCenterPort 三平台真实数据；Bot 领域 + 记忆版本 + 统一 Schedule v2 核心 + 单元测试 | 旧数据升级/降级仪器测试通过；账号中心真实接口契约测试；Bots/调度领域测试 | **部分提前落地（迭代 2：Bot JSON 持久化/记忆版本/真实会话关联/统一 Schedule `botId` 后台执行；Room 与旧数据迁移器尚未开始）** |
| **M3 UI 2.0 壳与主页** | 设计系统组件库、三 Tab Shell、侧边栏、主页、订阅页首版、更多页入口；聊天迁移 | `core:designsystem` 组件；`feature:shell`/`chat`/`accounts`/`more`/`bots` UI；抽屉旧功能全部可达；浅/深色/大字号/无障碍测试 | 主页→流式→审批→交付→停止→恢复 E2E；抽屉项目筛选/置顶/手动排序/拖拽回归；无功能缺失 | **进行中（迭代 2：正式 `MCodeV1App` 根、新 Chat、Home/三 Tab/侧边栏/搜索、More 10 个新页已落地并删除旧 UI；剩余：侧边栏完整管理动作/无障碍与全量回归）** |
| **M4 Bots 完整化与工具中心** | Bots 全能力上线；逐项迁移更多页目的地；Worktree/多 Agent 并行（依路线能力）；交付库 | Bot CRUD/会话/记忆/定时/后台/通知；项目/文件/Agent/Git/终端/MCP/环境/设置新入口；WorktreePort/并行任务（如范围确认） | 迁移矩阵所有“现有能力”为通过；Bots 全流程真机/后台测试；Worktree/并行按路线验收 | **进行中（迭代 2 提前落地 Bots 核心、项目/文件/订阅/Agent/终端/Git/MCP/环境/设置新页面；旧非核心设置项、后台通知真机矩阵与完整迁移验收待完成）** |
| **M5 回归、性能、发布** | 全量回归、迁移验证、性能与功耗、发布 1.0.0 | 真机矩阵报告、性能基准、F-Droid/Play/GitHub 构建、许可证/隐私/文档更新、Release Notes 与 APK | 发布检查表全部通过；无 P0/P1 缺陷；用户验收 | 待开始 |

> 时间估算不在本轮承诺；路线已确认，待 M1 启动后结合可用人力与 R1 实测速度在任务看板细化。

## 2. 关键决策门：R1（M1 内）

R1 仅在 **ADR-0002 门控 Orca 优先路线** 被批准后执行；目标是取得足以决定 default 的实测数据。R1 不是 Demo，必须产出可复现报告与原始数据（脱敏）。

### 2.1 R1 验证内容

| 编号 | 验证项 | 方法 | 通过标准（建议预算，可校准不可取消） |
| --- | --- | --- | --- |
| R1-A | 真机安装与版本兼容 | ARM64 参考真机（≥8 GB RAM 一台；若可得 6 GB/4 GB 一台）+ API 37 模拟器；Debian Bookworm rootfs；Orca 固定 v1.4.315 包 SHA 校验 | 安装/更新/回滚/删除全通过，无残留进程/socket，磁盘占用与界面估算一致 |
| R1-B | 启动性能 | 冷启动（杀进程/清缓存）与温启动各 ≥10 次，记录就绪时间分布、启动阶段分解 | 冷启动 p50 目标 ≤8 s；8–12 s 需证明预热/温启动覆盖 ≥90% 且提供 UX 方案；>12 s 不建议默认 Orca |
| R1-C | 内存/CPU/电量 | `dumpsys meminfo`/`smaps_rollup` PSS、空闲/活跃/后台/长会话，Battery Historian/系统电量统计、温升；对比原生 Runtime | 空闲 Orca 组 PSS 目标 ≤350 MB，无 LMK/明显卡顿；空闲不持 WakeLock；R1 报告给出与阈值对比 |
| R1-D | 真实 Agent E2E | 在 Orca 会话内分别运行 OpenCode、Codex、Antigravity：账号登录/模型列表/流式回合/工具调用/审批/提问/取消/附件/重启恢复；验证 MCode `present` 交付与设置/日程桥（至少 `present` 真实可用） | 三个 Agent 均完成一次真实回合与至少一项工具动作；无静默失败；MCode 交付卡片链路可用（或在采用前给出适配方案并验证） |
| R1-E | Kotlin 客户端协议 | Kotlin WebSocket 客户端完成配对/E2EE/订阅/重连/取消；与 Orca 官方录制金样/测试向量对齐；只调用白名单方法；日志脱敏检查 | 真实连接、断线重连、取消、快照+增量一致；日志无 token/pairing URL；敏感字段脱敏测试通过 |
| R1-F | 生命周期与恢复 | 前后台切换 ≥10 分钟、锁屏、Doze、杀应用/杀服务端、网络切换、更新中断、开机/空闲停止 | 活跃回合中断后状态准确可恢复/继续；无重复工具执行/重复发送；无孤儿进程；空闲按策略停止 |
| R1-G | 安全/隐私/外联/许可证 | 网络流量/日志审计 Orca 启动与运行；核对遥测与自动下载开关；检查包内 LICENSE/NODE-LICENSE/第三方声明；确认默认不连接 Orca Cloud/Relay、不监听非回环 | 非必要外联默认关闭或经同意；隐私声明与实际一致；许可证清单/聚合通过；本地服务仅 127.0.0.1 |
| R1-H | 原生基线对比 | 同设备同场景测现有原生 Runtime 的启动、内存、关键对话体验 | 输出对比表，支撑 ADR-0002 最终状态（Accepted 采用 Orca 默认 / Accepted 改为原生为主） |

### 2.2 R1 决策输出

- **通过**：ADR-0002 变为 Accepted（Orca 默认主后端 + 原生回退；若仅部分设备达标，按 RAM/设备能力决定默认或设为可选）；进入 M2–M4 的 Orca 适配任务。
- **不通过/部分通过**：记录失败根因与证据；按 ADR-0002 回退到“原生 Runtime 为主 + 选择性移植 Orca 能力”；`OrcaRuntimeAdapter` 不进入默认路径；UI/App Core/账号/Bots 计划不受影响继续。
- 任何情况下都**不删除**已验证的原生 Runtime 代码与用户数据，不用占位实现补洞。

## 3. 四条并行工作流（M1 起）

### 3.1 工作流 A：Runtime 与基础架构（负责人待定；依赖路线确认）

- [ ] A-01 建立 `:core:model`、`:runtime:api`、`:core:common` 模块；定义 `ConversationRef`、领域事件、能力模型、错误分类、端口接口（含契约测试）。
- [ ] A-02 设计并实现旧 Runtime 兼容门面：`RuntimeRegistry`/`OpenCodeEvent` 翻译为新领域模型，旧 UI 不改即可编译运行。
- [ ] A-03 建立 `RuntimeGateway` 与会话后端绑定（`backendId`/`backendInstanceId`/`nativeSessionId`）；无静默切换；模式设置与能力查询。
- [ ] A-04 定义 `RuntimeLifecycleCoordinator`（租约/WakeLock/FGS/空闲停止/恢复策略）并接入现有 `RuntimeWorkTracker`、`LocalRuntimeService`、`CodexKeepAliveService`、`ScheduleExecutionService`；补单元/仪器测试。
- [ ] A-05 `:runtime:orca` 安装与校验器、版本/slot/回滚/删除（R1 通过后）；共享 `RuntimeSupervisorPort` 实现。
- [ ] A-06 Kotlin Orca 客户端：配对/E2EE、WebSocket 帧、订阅/重连、领域事件翻译、方法白名单、日志脱敏、金样测试（R1 验证代码产品化）。
- [ ] A-07 Orca 生命周期：端口分配、就绪解析、启动/停止/空闲、陈旧锁/孤儿清理、FGS/WakeLock 集成、诊断页数据源。
- [ ] A-08 原生 Runtime 适配器迁移到 `:runtime:agents`（OpenCode ACP / Codex / Antigravity / 远程 OpenCode），保留既有全部测试。
- [ ] A-09 `WorktreePort` 与 Git 操作端口：先保留现有只读解析，按路线接入 Orca 或原生 Git 实现（列表/创建/切换/删除/状态/diff/提交推送能力声明）。
- [ ] A-10 架构守护测试：feature 不依赖后端实现、不泄漏原始 DTO、不双写；依赖/许可证清单更新。

### 3.2 工作流 B：设计系统与 UI 2.0（可先于 R1 结论启动）

- [ ] B-01 `:core:designsystem`：Token（颜色/字阶/间距/圆角/动效）、主题（浅/深/跟随系统，动态取色关闭为默认）、字体缩放、现有主题偏好映射。
- [ ] B-02 基础组件与预览：按钮/圆钮/chip/card/头像/气泡/composer/底部导航/抽屉组件/进度/行/卡片/弹层/空错加载态/骨架/搜索栏；浅深色+大字号预览与组件测试。
- [ ] B-03 `feature:shell`：App Shell、三 Tab 底部导航与独立返回栈、预测式返回、Deep Link 新路由映射、平板/折叠屏适配、旧路由桥。
- [ ] B-04 `MSidebar`：主导航、聊天区、项目筛选、置顶区、最近/手动排序、拖拽与长按菜单、多选、搜索、底部新建/搜索/设置；迁移 `DrawerModel` 纯逻辑与测试；模糊/降级方案验证。
- [ ] B-05 主页空态：问候语、Agent/模型推理/项目选择器与 sheet、胶囊输入框、附件/语音、运行时未就绪状态；复用真实模型/能力数据。
- [ ] B-06 对话页：消息组件、工具活动、子 Agent、审批/提问、交付卡片、队列/Steer、停止、错误/恢复、滚动性能；逐项对齐迁移矩阵 CH 区。
- [ ] B-07 更多页：2 列卡片、真实摘要、长按置顶/拖拽、底部搜索胶囊、统一搜索页与语音入口。
- [ ] B-08 订阅与账号中心 UI：Provider 卡片、窗口/分组/倒计时/空错过期态、账号管理页/弹层、登录流程承载、刷新动画；见工作流 C 数据契约。
- [ ] B-09 Bots UI：列表/空态/长按菜单/拖拽、创建编辑页、Bot 会话页、Bot 设置（记忆/定时/通知/会话/危险区）；见工作流 D。
- [ ] B-10 工作区迁移：项目、文件与交付库页面、Agent 管理、Git/Worktree、终端、MCP/技能、已安排、环境、设置；逐项替换旧入口，保留旧功能可达。
- [ ] B-11 性能与无障碍验证：Baseline/Startup Profile 更新、流式/长会话/抽屉基准、TalkBack/大字号/RTL/浅深色逐页检查、截图基线。

### 3.3 工作流 C：账号与订阅中心（依赖 A 端口，可与 B/C 并行）

- [ ] C-01 定义 `AccountCenterPort`、领域模型、`UsageSource`、能力/错误/新鲜度语义与契约测试；实现真实性守卫（禁止硬编码值进产品构建的静态检查/测试）。
- [ ] C-02 原生 AccountProvider 适配：封装现有 Codex 登录/额度、Antigravity 登录/`/usage`、OpenCode Provider 认证/Go 用量；保持现有向导与凭据路径兼容。
- [ ] C-03 多账号能力（按路线）：Codex 隔离 home 账号添加/切换/移除/每账号额度；Antigravity 保存/共享登录切换/影响提示；OpenCode 按 Provider 凭据管理；Orca 路线下映射 Orca `accounts.*` 能力并过滤只展示三平台。
- [ ] C-04 归一化缓存/刷新调度：Room 快照（`fetchedAt`/`source`/`resetsAt`/groups），前台可见刷新、手动刷新、去重/超时/局部失败，不存 secret。
- [ ] C-05 UI 联调：三平台真实账号测试（至少一个订阅账号 + 一个 API Key/无额度账号 + 未登录/失败态）；倒计时/过期/口径切换；账号切换确认与实际影响验证。
- [ ] C-06 文档/隐私：说明各平台数据来源、限制与凭据存储；不伪造字段的测试用例与用户帮助文案。

### 3.4 工作流 D：Bots、调度与通知（依赖 A/C 端口）

- [ ] D-01 领域与 Room：`Bot`、`BotConversationMeta`、`BotMemoryRevision`、`BotSchedule` 关联、序列化/DAO/迁移；Bot 私有目录文件模型（`SOUL.md`/`MEMORY.md`/`meta.json`）。
- [ ] D-02 Bot 仓库与执行用例：CRUD/置顶/排序/校验/头像存储；创建/继续 Bot 会话、上下文注入、配置变更生效规则、删除确认与运行中保护、会话保留策略。
- [ ] D-03 记忆子系统：原子读写、版本历史/恢复/来源记录、大小/数量限制、内置 guest 记忆工具/文件桥（若需 MCP 注册则纳入统一 MCP 管理）、安全约束与测试。
- [ ] D-04 统一调度 v2：扩展现有 Schedule 模型/仓库支持 Bot/会话目标；旧 JSON 幂等导入+停用旧调度；Alarm/FGS/Doze/精确闹钟权限/开机重排/重试/看门狗/运行记录与延迟跳过原因。
- [ ] D-05 通知子系统：统一渠道与 Bot 通知（完成/失败/等待输入/审批）、Deep Link 直达、动作回调、权限与关闭开关、去重/取消；Inbox 归属明确。
- [ ] D-06 UI 联调：Bot 列表/详情/设置/会话/记忆/定时/通知全流程真实设备测试；多 Bot 同 Agent 不同配置、后台/杀进程/重启/低电量场景。
- [ ] D-07 迁移与回归：旧 Schedules/运行记录升级兼容；桌面小组件/悬浮 Todo/Deep Link 与新路由联动。

## 4. 详细任务清单（按阶段）

### M0 · 本轮（已完成）

- [x] T-0001 冻结基线（`v0.1.6` / `fea57f8`）并对比 v0.1.5。
- [x] T-0002 审查 MCode 主源码、manifest、构建、测试、文档、数据存储与既有功能。
- [x] T-0003 审查 AndCode 上游与 Orca 源码/文档/发布物（服务端、协议、账号、Bots、移动端）。
- [x] T-0004 校验 Orca 服务端 v1.4.315 发布包 SHA-256、体积、ELF/glibc 依赖与包内许可证结构。
- [x] T-0005 在 Android API 37 x86_64 模拟器以同源 PRoot + Debian Bookworm rootfs + 应用私有目录启动 Orca Server，采集就绪/PTY/RSS/启动耗时结果。
- [x] T-0006 输出现状审查、可行性、架构、UI 规范、迁移矩阵、风险、路线图、测试报告与 ADR（本目录）。
- [x] T-0007 基线 `assembleFdroidDebug` 构建成功并记录宿主单测结果与限制（见 08）。
- [x] T-0008 用户确认：门控 Orca 优先路线（ADR-0002）、更多页 10 个卡片、仅浅色/深色/跟随系统主题；R1 预算作为初始工程目标可在首轮实测后校准。
- [x] T-0009 将确认结果写回文档中心、ADR 状态与任务板（commit 记录于 Git 历史）。

### M1 · 基础与门槛（进行中）

- [x] T-1001 建立新 Gradle 模块骨架与依赖方向守护；保持 `:app` 可构建、旧功能可用。已完成 `:core:model`/`:core:common`/`:core:designsystem`/`:runtime:api`/`:runtime:orca`/`:feature:shell` 模块骨架；`scripts/verify_v1_module_boundaries.py` + `V1ModuleBoundaryTest` + `verifyV1ModuleBoundaries` 任务通过（23 项 PASS）。
- [~] T-1002 冻结 `AgentRuntimePort`/`AccountCenterPort`/`BotExecutionPort`/`WorktreePort`/`RuntimeSupervisorPort` v1 契约与领域事件；旧适配器包装通过编译与测试。**已完成**：领域模型/能力/账号真实性模型/Bots/Worktree/端口契约、`RuntimeGateway` 与测试、旧实现保持编译；**待完成**：旧 `RuntimeRegistry` 到新端口的完整适配器包装与迁移测试。
- [~] T-1003 `RuntimeLifecycleCoordinator` + 租约/FGS/WakeLock 重构方案落地；现有 OpenCode/Codex/Antigravity 行为不退化。**已完成**：纯 Kotlin 协调器（活跃租约/前台服务与 WakeLock 需求、后台空闲宽限期、重复释放幂等）及单元测试；**待完成**：接入现有 `RuntimeWorkTracker`/`LocalRuntimeService`/`CodexKeepAliveService`/`ScheduleExecutionService` 的 Android 适配与回归。
- [~] T-1004 建立 Linux CI（或等价干净 POSIX 环境）测试基线，记录 v0.1.6 的单元/仪器测试真实结果，修复/隔离宿主相关基线差异并记录原因。**已完成**：新模块单测、边界测试、`Pixel_8_API37` 上 13 项 Shell 仪器测试通过；修复 API 37 下 Espresso 3.6.1 `InputManager.getInstance` 反射崩溃（测试依赖升到 runner 1.7.0 / espresso 3.7.0 / ext:junit 1.3.0）。**待完成**：旧 78 个 Windows 单测失败的 Linux CI 洁净基线归因与归档。
- [x] T-1005 设计系统基础 Token/主题/核心组件 + 预览/测试骨架（B-01/B-02 起步）。已完成 `:core:designsystem` 颜色/字阶/间距/圆角/动效 Token、浅深主题、旧主题映射、悬浮圆钮/胶囊按钮/卡片/底部导航/Composer/搜索/头像/空错态/进度/活动行等组件；`V1ShellScreen` 三 Tab、侧边栏、搜索覆盖层、主页面/更多 10 卡长按置顶/项目选择弹层/Bots 空态已接入 debug 预览入口；`Pixel_8_API37` 13 项 Compose 仪器测试通过。
- [~] T-1006 按确认路线执行 R1：ARM64 真机/模拟器、真实三 Agent、Kotlin RPC 客户端、内存/启动/生命周期/外联/许可证；产出 R1 报告与原始数据。**已完成**：R0 启动/PTY、空闲 RSS 575,648 KB 与 PSS 采样（Orca 进程组约 525 MB）；Kotlin 直连客户端（`runtime/orca`）28 项 JVM 单测、4 项真实 libsodium 仪器测试、真实 Orca Server loopback RPC 联调（E2EE v2/白名单/订阅/手动重连/日志脱敏，见 08 §6.4）；迭代 2 在正式新 UI 上完成真实 OpenCode 对话与 Bots 持久化/记忆/定时任务闭环（09、08 §7）。**待完成**：真实三 Agent E2E（G3）、ARM64 真机与安装/更新/回滚（G1/G2）、生命周期/后台/功耗/外联/许可证（G2/G5）、R1-E 剩余项（Relay、AES-256-GCM、自动重连与订阅重放、二进制订阅、设备密钥认证/真实网络）；R1 尚未通过。
- [ ] T-1007 更新 ADR-0002 状态与默认 Runtime 策略；冻结 Orca 版本/协议金样/方法白名单（若通过）。待 R1 结论。
- [ ] T-1008 旧数据清单与迁移设计评审（字段级映射、ID 规则、备份/回滚测试计划）。
- [x] T-1009 推翻旧 UI/预览壳层，落地正式 `MCodeV1App`（新 Chat、真实 Bots：持久化/记忆/独立会话/统一调度后台执行、More 10 个真实页面、订阅页 OpenCode 提供商连接/断开 UI），删除旧 UI 与旧 UI 测试，并在 `Pixel_8_API37` 完成真实运行验证（09、08 §7、证据目录 `v1-evidence-20261220`）；最终 APK 已全新安装并通过新「环境」页安装 OpenCode 1.19.6，提供商连接入口验证到登录方式/API Key 对话框（未输入真实凭据）。剩余旧非核心设置入口、侧边栏管理动作与迁移矩阵签核在后续任务继续。
- [~] T-1010 v2 首次启动 Onboarding（新 UI 8 步：欢迎/设备与 ABI/权限/PRoot/多 Agent 选择与真实安装/可跳过认证/真实模型目录/完成确认），进度持久化、中断恢复、升级继承与环境页设置向导重入。**已完成**：`v1/onboarding/*`、`RuntimeAutoStartInitializer` 同步修正、根路由接线、30 项单测与模拟器真实 OpenCode 1.19.6 安装/完成/重启恢复/设置向导重入证据（`final-*`/`v1-evidence-20261220-v2`）；**待完成**：Codex/Antigravity 在最终设备完整安装与真实账号闭环（需用户凭据/真机矩阵）。
- [~] T-1011 渐进式 Composer 与统一 Agent/Provider/模型选择入口（Home/Chat/Bots 共用，聚焦展开、键盘联动、隐藏底栏、中性视觉、工作目录/附件渐进披露、能力门控）。**已完成**：`MProgressiveComposer`、`V1ModelPicker`、Home/Chat/Bots 接线、13 项 Shell 仪器测试 + 模拟器未聚焦/聚焦/键盘/模型 Sheet 截图；**待完成**：多账号切换（后端暂无 API）与 Chat 麦克风语音输入接线。
- [~] T-1012 More 一屏 2×5 10 卡 + 侧边栏项目筛选/置顶/手动排序与拖拽/重命名/批量删除归档/消息全文搜索 + 归档/收件箱/搜索新路由。**已完成**：布局纯计算与侧边栏模型单测、Shell 仪器测试、模拟器 1080×2400 一屏坐标实测与侧边栏/归档入口截图；**待完成**：带真实多会话数据的设备级筛选/拖拽/批量操作回归（需真实运行时账号会话）。
- [~] T-1013 旧版设置与系统能力迁移（语音/TTS/唤醒词、ADB、Android 控制/浏览器/悬浮待办、诊断、GitHub、模型可见性、项目 actions、Archive/Inbox/消息搜索）。**已完成**：新 UI 页面与真实偏好/服务/仓库接线、编译与 11 项新单测、模拟器设置分组/环境重入/归档空态验证；**待完成**：真实设备上的 ADB 配对重连、无障碍/悬浮窗权限、唤醒词模型下载/识别、GitHub 完整登录与旧迁移矩阵逐项签核。
- [~] T-1014 Bots 多实例健壮性与通知深链：并发持久化/损坏备份恢复/记忆与会话隔离/调度运行时解析/实时模型权威/失败关联/通知携带 BotId 与上下文提供者生命周期。**已完成**：`BotRepository`/`BotPromptBuilder`/`ScheduleExecutionService` 根因修复与定向测试、根深链接线；**待完成**：多 Bot 同时后台执行的设备级计时/通知/Alarm/FGS 真机矩阵。
- [~] T-1015 Orca 产品化攻坚：R1 根因复测、AES-256-GCM/自动重连/订阅重放/二进制帧/能力声明、`AgentRuntimePort`/`AccountCenterPort`/`RuntimeSupervisorPort`/`RuntimeGateway` 适配器与真实 loopback 验证。**已完成**：`:runtime:orca` 59 项单测与真实 1.4.315 loopback 仪器测试（`10-orca-integration-attack.md`）；**待完成 / R1 未通过**：启动 30s、空闲 PSS ~517.5 MiB 超预算、真实三 Agent E2E、ARM64 真机、Relay/legacy/device-key/压缩帧/真实会话恢复；`ORCA_PRIMARY` 保持关闭。

### M2 · App Core 与数据迁移

- [ ] T-2001 `:core:database` Room schema v1、加密边界、schema 导出/迁移测试；`SecureSettingsRepository` 旧键读取适配器。
- [ ] T-2002 旧数据幂等导入器 + 备份/回滚：偏好（置顶/手动排序/主题/设置）、会话索引、草稿、交付/TurnArtifacts、Schedules/Runs；会话 ID 映射。
- [ ] T-2003 `AccountCenterPort` 真实实现（C-01–C-04）与契约/安全测试；三平台账号/额度原生适配完成。
- [ ] T-2004 Bot 领域/Room/文件模型与 CRUD 用例、记忆版本核心（D-01–D-03 数据部分）。
- [ ] T-2005 统一 Schedule v2 领域/迁移/调度服务适配（D-04 核心）及旧调度停用防双触发。
- [ ] T-2006 交付库索引/TurnArtifacts 新模型迁移、快照兼容与重建测试。
- [ ] T-2007 升级/降级仪器测试（v0.1.6 数据夹具 → v1.0 → 回退）通过；无数据丢失。

### M3 · UI 2.0 壳与主页

- [ ] T-3001 设计系统全部组件与浅深色/大字号/RTL 预览与测试完成（B-02）。
- [ ] T-3002 App Shell + 三 Tab + 抽屉完成并替换旧 `ModalNavigationDrawer`（B-03/B-04）；旧抽屉功能逐项回归通过。
- [ ] T-3003 主页空态/对话页迁移完成（B-05/B-06）；CH 区迁移矩阵全项通过；流式/长会话性能达标。
- [ ] T-3004 订阅与账号中心 UI 联调完成（B-08/C-05）；真实账号测试与空错过期态走查。
- [ ] T-3005 更多页网格/置顶/搜索 + 统一搜索首版（B-07/UI-05）；其余目的地入口先桥接旧页面但新壳统一。
- [ ] T-3006 深链/小组件/语音/TTS/唤醒词/悬浮 Todo 与新壳联调；现有仪器测试迁移/通过。
- [ ] T-3007 M3 演示脚本验收：新建→切 Agent/模型→发送→工具→审批→交付→停止/恢复→切 Bot→订阅→抽屉排序全链路真实数据通过。

### M4 · Bots 完整化与工具中心

- [ ] T-4001 Bots UI 全量 + Bot 执行/记忆/调度/通知闭环（B-09/D-02–D-06），真机后台/前台/权限/失败测试通过。
- [ ] T-4002 更多页目的地逐项迁移：项目、文件与交付库、Agent 管理、Git/Worktree、终端、MCP/技能、已安排、环境、设置；旧入口去重且旧功能全可达。
- [ ] T-4003 Worktree/Git 能力与多 Agent 并行执行（v1.0 范围；按 ADR-0002 路线能力实现，R1 通过用 Orca 能力，未通过则原生实现）：按 `WorktreePort` 实现/接入，状态/冲突/删除/孤儿清理/取消与失败处理；UI 真实可用。
- [ ] T-4004 通知与 Inbox 统一，Bot 主动通知/Deep Link/动作回传真实测试。
- [ ] T-4005 升级迁移二次覆盖（含 M2–M4 新表），迁移矩阵全部现有能力标记“通过”。

### M5 · 回归、性能与发布

- [ ] T-5001 全量单元/仪器/UI 测试在干净 CI 与真机矩阵执行并归档报告（Android 8/10/12/14/16，x86_64 模拟器，ARM64 真机；github/fdroid/play flavor）。
- [ ] T-5002 性能/功耗/存储/长会话/大输出/后台/恢复基准，与 v0.1.6 对比无不可接受回退；Orca 资源数据更新。
- [ ] T-5003 安全/隐私/许可证/合规审计：日志脱敏、导出组件、本地服务绑定、遥测/外联、`THIRD_PARTY_*`/法律页、F-Droid 构建无 GMS、Play 权限合规。
- [ ] T-5004 版本升级到 `1.0.0`（版本码、发布说明、README、迁移/已知限制/致谢）；生成 `MCode-universal-1.0.0.apk` 并校验签名/安装升级。
- [ ] T-5005 发布后回滚演练：确认 `v0.1.6` 可重新安装/数据可读（按迁移回退策略）；保留 issue 反馈与诊断入口。
- [ ] T-5006 完成本目录所有文档的版本号、状态、风险与技术决策记录更新，关闭任务板。

## 5. 发布检查表（1.0.0）

- [ ] 用户确认的 ADR-0002 状态与实际默认 Runtime 行为一致；R1 报告可追溯；Orca 版本/哈希/第三方声明与包一致。
- [ ] 迁移矩阵中所有“现有能力”行状态为通过；没有未说明的功能删除；范围外项目在文档中明确。
- [ ] 无占位/模拟数据进入产品构建：账号中心、Bots、交付、Worktree、Agent 管理均为真实实现/真实错误态。
- [ ] 包名 `com.movn.mcode`、签名、flavor、minSdk/ABI、`allowBackup=false`、无密钥/无 `google-services.json` 入库。
- [ ] 关键真实流程通过：本地三 Agent 登录/对话/工具/审批/取消/恢复；交付卡片预览/快照；Bots 定时/后台/通知；订阅三平台真实数据显示/切换；抽屉筛选/置顶/手动拖拽；终端/文件/MCP/环境。
- [ ] 性能/功耗/内存/存储达标；空闲不持 WakeLock；Orca 空闲停止与残留清理验证；无 P0/P1 缺陷。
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
- [~] T-1020 多 Bot 群聊完整闭环：Bots 单 `+` 菜单、群聊持久化/编排/真实执行器/编辑器/Shell 内群聊 UI、@/广播/顺序并行/轮次/超时/取消/重试/重启恢复；59 项 Bots/群聊单测 + 测试 AVD 真实创建 Alpha/Beta 与 Team 群聊/底栏/草稿/返回列表验证；真实凭据多 Bot 运行与交互审批待用户环境（13 §9）。
- [x] T-1021 More 一屏重做与可信回归验收：一屏 10 卡/视觉层级；定向 415 项单测、23 边界、17 Shell 仪器、1 App 冒烟、Legal 16 全绿；真实设备保留数据 `adb install -r` 验证旧数据完好/Onboarding 不重弹/真实模型目录可读；未在 5554 运行 connected test（13 §10–14）。
- [ ] T-1022 外部凭据与真机矩阵继续项：真实三 Agent OAuth/API Key 跨 Runtime 发送与工具交付闭环、真实多 Bot 群聊回合、Orca R1（启动/PSS/三 Agent E2E/ARM64/Relay 等）、旧非核心设置能力逐项设备签核与 ARM64/多 Android 版本矩阵；`ORCA_PRIMARY` 保持关闭。
