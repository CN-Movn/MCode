# MCode v1.0 架构升级文档中心

> 阶段状态：**M0 设计、M1 基础与正式产品重构、v2/v3/v4 体验整改与 Native Runtime 清理已落地；Orca Runtime 集成路线已按 [ADR-0006](adr/0006-native-runtime-only.md) 正式终止并完成当前树清理。** 调整前历史基线为 `6fbab60`（`6fbab6021c7aab098e6a86d2058530608fc0cfa0`，2026-12-20）；原始 Orca 研究/攻坚文档（原 02、10）与双 Runtime 实验保留在 Git `6fbab60` 及之前的历史中，不在当前树中保留。当前代码库以 **MCode 原生 Runtime 为唯一正式产品运行架构**；Orca 仅作为 Bots、群聊、多 Agent 协作的源码研究与设计参考，不是构建/运行时依赖。
>
> 当前实现：正式 `MainActivity` 运行 `MCodeV1App`（Home / Bots / More 三 Tab、8 个 More 目的地、新 Chat 与 Bot/群聊编辑），旧版 UI/预览壳层与旧 UI 测试已删除（149 个文件）；保留并复用旧版底层 ViewModel/Runtime/Repository 业务能力。v2 已落地 Onboarding、渐进式 Composer/统一模型选择、一屏 2×5 More、侧边栏会话管理、旧版设置/归档/搜索迁移与 Bot 多实例健壮性修复；v3 完成 6 步 Onboarding 与旧键迁移、官方品牌图标统一、附件专用加号、Composer 状态机、事务模型选择器、跨 Runtime 会话连续性、持久化 Application Shell、多 Bot 群聊、单色 Design System 与可信回归验收；v4 完成 10 项反馈整改（工作区仅手机文件/默认 Download、空态/顶栏精简、群聊 Composer 统一与 @ 自动成员弹层、气泡与头像对齐、整体尺寸收敛、Bot 默认完全访问、9+1 头像 5×2 网格）与 Orca Runtime 彻底清理（历史保留在 Git `6fbab60`）；v5 完成 7 项反馈整改（默认 Download 权限门控与禁止静默 `/workspace`、Download 筛选可见新会话、`@` 成员插入后光标置尾、群聊滚动与精确成员名单跟进、侧边栏隐藏 Bot/群聊会话、文件类型交付图标、FlClash 风格克制动效与性能优化）。
>
> 基线说明：初始迁移基线为 `CN-Movn/develop/v1.0` @ `fea57f8`（tag `v0.1.6`）；`6fbab60` 为 Orca 清理前历史基线。最新进度与未完成项见 [07-roadmap-and-task-board.md](07-roadmap-and-task-board.md)、[08-test-and-verification-report.md](08-test-and-verification-report.md)、[09-v1-product-rebuild.md](09-v1-product-rebuild.md)、[11-v2-experience-overhaul.md](11-v2-experience-overhaul.md)、[12-agent-brand-assets.md](12-agent-brand-assets.md)、[13-v3-feedback-acceptance.md](13-v3-feedback-acceptance.md)、[14-v4-feedback-acceptance.md](14-v4-feedback-acceptance.md)、[15-v5-feedback-acceptance.md](15-v5-feedback-acceptance.md)。

## v6 产品精修

当前入口与实测见 [验收报告](16-v6-refinement.md)、[动效规范](motion-v6.md) 和 [Windows 单测诊断](windows-host-tests.md)。历史文档中 2×5 卡片描述仅适用于旧版。

## 1. 基线说明

任务描述中的“当前版本 v0.1.5”与仓库实际状态存在一处差异：本地 `develop/v1.0` 分支已包含 `v0.1.6` 提交 `fea57f8`（在 `v0.1.5` `148daed` 之上增加会话级模型/推理强度/Fast 模式记忆与文件类型交付图标）。架构设计以 `v0.1.6` 为功能基线，`v0.1.5` 到 `v0.1.6` 的增量全部纳入现状审查与迁移矩阵，不做回退。Orca 清理以 `6fbab60` 为调整前历史基线，清理后的实测指标见 [08-test-and-verification-report.md](08-test-and-verification-report.md) §10。

## 2. 结论摘要

| 议题 | 本阶段结论 | 状态 |
| --- | --- | --- |
| 前端技术栈 | 继续 Kotlin + Jetpack Compose 原生实现；不移植其他平台的 RN/Web UI，仅参考产品能力与交互逻辑 | **已确认** |
| UI 2.0 | 以 ChatGPT Mobile 截图为参考，建立 MCode 自有设计系统；三 Tab（主页 / Bots / 更多）+ 全局侧边栏，完整浅色/深色；更多页采用 10 个卡片（2 列 5 行）；仅保留浅色/深色/跟随系统 | **已确认** |
| Runtime 路线 | **MCode 原生 Runtime 为唯一正式产品运行架构**：本地 OpenCode ACP、Codex app-server、Antigravity、远程 OpenCode；Orca Runtime 集成路线正式终止、不再推进 R1，相关模块/依赖/模型/文档已清理（ADR-0006） | **已确认并完成清理** |
| M1 迭代 1 进展 | 模块骨架与边界守护；DesignSystem Token/组件与三 Tab 壳层（主页、更多 10 卡长按置顶、侧边栏、搜索、项目弹层、Bots、浅/深色）；`Pixel_8_API37` 13 项 Shell Compose 仪器测试通过 | **已完成（历史基线保留，双 Runtime 模块已清理）** |
| M1 迭代 2 进展（正式产品重构） | 正式根 `MCodeV1App` 替换旧 `AndCodeApp` 与预览路由；删除 149 个旧 UI/测试文件；新 Chat 屏幕、真实 Bots（`files/bots/bots.json` 持久化、记忆版本/恢复、独立会话、统一 Schedule `botId` 后台执行、真实 OpenCode 对话/记忆注入/重启恢复/立即运行任务关联会话）；More 10 卡全部为真实新页（项目/文件与交付/订阅与用量/Agent/终端/Git Worktree/已安排/MCP/环境/设置）；真实模拟器验证截图/录像/UI 树见 `09` 与证据目录 | **进行中（核心闭环已实测；部分旧能力设备回归/迁移矩阵签核待补）** |
| v2 体验重构进展 | 全新 Onboarding（真实安装/认证/模型/进度持久化）、ChatGPT Mobile 式渐进式 Composer + 统一模型选择 Sheet、More 2×5 一屏 10 卡、侧边栏项目筛选/置顶/手动排序与拖拽/重命名/批量删除归档/消息全文搜索；设置迁移语音/TTS/唤醒词、ADB、Android/浏览器/悬浮待办、诊断、模型可见性、GitHub、项目 actions；Bots 多实例并发持久化/隔离/定时/通知修复 | **进行中（核心已验证；真实凭据认证/对话与多项设备能力回归待用户凭据与真机矩阵）** |
| v4 反馈整改与原生清理进展 | 10 项反馈（工作区手机文件夹/默认 Download、空态与顶栏精简、群聊 Composer 统一/@ 自动成员弹层、气泡与头像对齐、整体收紧、Bot 默认完全访问、9+1 头像 5×2）、Orca Runtime 全量清理与独立审计、同条件启动/内存实测、真实设备保留数据 `install -r` | **已完成（最终 APK 37,411,828 字节；真实凭据 E2E/真机矩阵继续项见 07/14）** |
| v5 反馈整改与动效性能 | 7 项反馈（默认 Download 权限门控/禁止静默 workspace、Download 筛选新会话、@ 光标置尾、群聊滚动与精确成员名单跟进、侧边栏隐藏 Bot/群聊会话、文件类型交付图标、FlClash 风格弹簧按压/Tab 轻滑淡入/抽屉弹簧等克制动效）与同条件性能实测 | **已完成（最终 APK 37,459,004 字节；真实凭据模型群聊回合/真实设备共享存储授权继续项见 15）** |
| 已完成的关键验证 | 原生三 Agent（OpenCode/Codex/Antigravity）在本地 PRoot 环境安装/连接/模型目录/真实对话/工具与后台任务；`Pixel_8_API37` 实测新 UI、Home 真实 OpenCode 对话、Bot 创建/记忆/重启恢复/定时任务；v3 最新定向验收（原生能力）全绿，详见文档 08/13 | **已实测（x86_64 API 37 模拟器；非 ARM64/真机矩阵）** |
| 实测暴露的主要风险 | 冷启动/内存/后台生命周期与功耗、真实三 Agent 凭据闭环、多 Bot 后台矩阵、旧版部分非核心设置入口与迁移矩阵签核、Windows 全量单测 76 项既有失败 | 已登记，持续验证 |
| 账号与订阅 | 作为一级功能（“更多 → 订阅”+ 账号管理）；按服务商真实能力建模，只展示真实返回值，不用模拟百分比/套餐名/重置时间 | **新 UI 已接入真实账号状态/Codex·Antigravity 登录/真实用量与额度刷新入口/OpenCode 提供商连接与断开（API Key 或浏览器登录方式）；真实凭据连接成功闭环未在本轮实测** |
| Bots 与群聊 | 迭代 2 落地独立 Bot 领域/持久化/记忆版本/真实对话/定时任务与后台执行；v3 完成多 Bot 群聊领域/持久化/编排/执行器/编辑器/聊天 UI | **核心已落地并验证；真实凭据多 Bot 运行与交互审批待补** |
| 工程架构 | 正式根 `MCodeV1App` + `:core:model` + `:core:common` + `:core:designsystem` + `:feature:shell` + 新 `com.movn.mcode.v1.*` 页面；保留旧底层 Runtime/ViewModel/Repository 作为业务能力；删除旧 UI/导航/主题/页面与旧 UI 测试及 Orca/双 Runtime 模块 | **已落地；后续继续下沉模块化与数据迁移** |

## 3. 文档导航

| 文档 | 内容 |
| --- | --- |
| [01-baseline-and-code-audit.md](01-baseline-and-code-audit.md) | 当前仓库源码审查、功能清单、架构分析与差距 |
| [03-v1-architecture.md](03-v1-architecture.md) | v1.0 总体架构、模块划分、原生 Runtime、数据归属、安全与性能 |
| [04-ui-ux-design-system.md](04-ui-ux-design-system.md) | UI 2.0 设计体系、组件规范、主页/Bots/更多/侧边栏/订阅交互 |
| [05-feature-migration-matrix.md](05-feature-migration-matrix.md) | 现有功能到 v1.0 的逐项迁移矩阵与不退化保障 |
| [06-risk-register.md](06-risk-register.md) | 技术风险清单、证据、缓解措施与触发门槛 |
| [07-roadmap-and-task-board.md](07-roadmap-and-task-board.md) | 分阶段开发计划、任务清单、里程碑与发布检查表 |
| [08-test-and-verification-report.md](08-test-and-verification-report.md) | 构建/测试记录、原生功能验证与清理后指标 |
| [09-v1-product-rebuild.md](09-v1-product-rebuild.md) | 迭代 2：推翻预览壳层、正式新 UI 根、真实 Bots 与 More 10 目的地落地的记录与实测证据 |
| [11-v2-experience-overhaul.md](11-v2-experience-overhaul.md) | v2 体验重构：Onboarding、渐进式 Composer/统一模型选择、一屏 More/侧边栏、旧版能力迁移、Bot 健壮性与验证证据 |
| [12-agent-brand-assets.md](12-agent-brand-assets.md) | 官方 Agent 品牌资产来源、SHA-256、许可/商标说明与组件接入约定 |
| [13-v3-feedback-acceptance.md](13-v3-feedback-acceptance.md) | v3 用户反馈 13 项整改逐项根因/修复/测试/真实模拟器证据/验收状态与最终交付记录 |
| [14-v4-feedback-acceptance.md](14-v4-feedback-acceptance.md) | v4 用户反馈 10 项整改、Orca Runtime 终止清理、独立审计、清理指标/性能实测与真实设备数据保留验收记录 |
| [adr/0001-compose-ui-and-design-system.md](adr/0001-compose-ui-and-design-system.md) | ADR：Compose 原生前端与自有设计系统 |
| [adr/0002-runtime-strategy.md](adr/0002-runtime-strategy.md) | ADR：原门控 Orca 路线（已废止，由 ADR-0006 取代） |
| [adr/0003-ports-data-ownership-and-migration.md](adr/0003-ports-data-ownership-and-migration.md) | ADR：领域隔离、数据归属与兼容迁移 |
| [adr/0004-account-usage-truthfulness.md](adr/0004-account-usage-truthfulness.md) | ADR：账号与订阅数据的真实性约束 |
| [adr/0005-bots-local-first.md](adr/0005-bots-local-first.md) | ADR：Bots 作为本地优先的一等实体 |
| [adr/0006-native-runtime-only.md](adr/0006-native-runtime-only.md) | ADR：正式终止 Orca Runtime 集成，仅保留原生 Runtime 架构（历史基线 `6fbab60`） |

## 4. 文档约定

- **已核实**：直接来自当前仓库/上游源码或发布物检查。
- **已实测**：在本阶段实际运行并取得日志/数据（见测试报告），但不外推到未测环境。
- **推断**：基于源码与结构判断，仍需验证。
- **未验证**：尚无证据，必须进入对应阶段的验证门槛。
- 术语：MCode 原生 Runtime 指基于内嵌 Termux 派生 `PRoot`、本机 OpenCode ACP/Codex app-server/Antigravity CLI 与远程 OpenCode 的运行时管理体系；Orca 仅作为 Bots/群聊/多 Agent 协作的源码研究与设计参考，当前树不含其运行依赖（详见 ADR-0006）。
- 任何涉及外部账号额度的界面文案与测试夹具，必须区分“真实返回值”与“测试夹具”；产品构建不得包含演示额度数据。

## 5. 已确认决策

1. **Runtime 路线**：原生 Runtime 为唯一正式产品运行架构；Orca Runtime 集成路线正式终止，不再推进 R1（[ADR-0006](adr/0006-native-runtime-only.md)）；相关双 Runtime 模块、模型、依赖与文档已清理，原生功能验收项完整保留。
2. **“更多”页卡片集合**：采用 **10 个卡片**（项目、文件、订阅、Agent、终端、Git、已安排、MCP/技能、环境、设置），2 列 5 行；底部保留搜索胶囊。
3. **经典主题去留**：v1.0 仅保留 **浅色 / 深色 / 跟随系统**；现有 Zinc/Midnight/Claude/Ghostty/Dynamic 主题偏好按文档 03 的映射迁移（`auto/dynamic → system`，`light → light`，其余深色系 → `dark`），不提供旧主题可选外观。
4. **原生验收口径**：路线图、风险与测试报告中的原生 Runtime 功能验收项（三 Agent 真实流程、Bots/群聊、后台任务、账号真实性、数据迁移与合规）继续保留并执行；已失效的 Orca 集成/R1 验收项已移除。
5. **当前进度**：正式新 UI、真实 Bots/群聊、More 10 个目的地、v2/v3/v4 体验整改已落地并完成模拟器/真实设备保留数据实测；Orca Runtime 集成模块与文档已彻底清理，历史由 Git `6fbab60` 保留。真实三 Agent 凭据闭环、ARM64/多 Android 版本真机矩阵、部分旧非核心设置入口与迁移矩阵逐项签核仍待完成，最新状态以 [07-roadmap-and-task-board.md](07-roadmap-and-task-board.md)、[08-test-and-verification-report.md](08-test-and-verification-report.md)、[13-v3-feedback-acceptance.md](13-v3-feedback-acceptance.md) 与 [14-v4-feedback-acceptance.md](14-v4-feedback-acceptance.md) 为准。
