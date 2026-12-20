# MCode v1.0 架构升级文档中心

> 阶段状态：**M0（源码审查、技术可行性研究、总体设计）已完成；M1（基础与 R1 门槛）迭代 1 已完成、迭代 2（正式产品重构）与 v2 体验重构进行中**。迭代 2 已推翻旧版 UI 与 M1 预览壳层：`MainActivity` 直接运行新的 `MCodeV1App`（Home / Bots / More 三 Tab、10 个真实目的地、新 Chat 与 Bot 编辑器），删除 149 个旧 UI/测试文件；v2 体验重构新增全新 8 步首次引导（真实安装/认证/模型/进度持久化）、渐进式 Composer 与统一模型选择器、一屏 2×5 More、侧边栏完整会话管理、旧版设置/归档/搜索迁移、Bot 多实例健壮性修复与 Orca 产品化适配。旧版底层 ViewModel/Runtime/数据层继续作为真实业务能力复用。Orca 产品化适配已通过 59 项 JVM 单测与真实服务端 loopback 联调，但真实三 Agent E2E、ARM64 真机、生命周期/功耗与 R1 其余门槛仍未完成，**R1 未通过**。v3 用户反馈 13 项整改已完成 6 步 Onboarding 与迁移、官方品牌图标全局统一、OpenCode 两按钮认证卡、附件专用加号、Composer 状态机、事务模型选择器与跨 Runtime 会话连续性、持久化 Application Shell、多 Bot 群聊、一屏 10 卡 More、单色 Design System 与可信回归验收；真实模拟器定向 415 项单测、17 项 Shell 仪器测试与 1 项 App 冒烟测试全绿，最终 APK 以保留数据方式安装到真实模拟器，未完成的凭据闭环/Orca R1/旧能力逐项签核见 [13-v3-feedback-acceptance.md](13-v3-feedback-acceptance.md)。  
> 基线：`CN-Movn/develop/v1.0` @ `fea57f8`（tag `v0.1.6`，2026-12-20）；最新进展见 [07-roadmap-and-task-board.md](07-roadmap-and-task-board.md)、[08-test-and-verification-report.md](08-test-and-verification-report.md) §6–§8、[09-v1-product-rebuild.md](09-v1-product-rebuild.md)、[10-orca-integration-attack.md](10-orca-integration-attack.md)、[11-v2-experience-overhaul.md](11-v2-experience-overhaul.md)、[12-agent-brand-assets.md](12-agent-brand-assets.md) 与 [13-v3-feedback-acceptance.md](13-v3-feedback-acceptance.md)。

## 1. 基线说明

任务描述中的“当前版本 v0.1.5”与仓库实际状态存在一处差异：本地 `develop/v1.0` 分支已包含 `v0.1.6` 提交 `fea57f8`（在 `v0.1.5` `148daed` 之上增加会话级模型/推理强度/Fast 模式记忆与文件类型交付图标）。本设计以 **当前 HEAD（v0.1.6）** 为基线，`v0.1.5` 到 `v0.1.6` 的增量全部纳入现状审查与迁移矩阵，不做回退。

## 2. 结论摘要

| 议题 | 本阶段结论 | 状态 |
| --- | --- | --- |
| 前端技术栈 | 继续 Kotlin + Jetpack Compose 原生实现；不移植 Orca Mobile（Expo/React Native + 下载式 Web Bundle），仅参考其产品能力与交互逻辑 | **已确认** |
| UI 2.0 | 以 ChatGPT Mobile 截图为参考，建立 MCode 自有设计系统；三 Tab（主页 / Bots / 更多）+ 全局侧边栏，完整浅色/深色；更多页采用 10 个卡片（2 列 5 行）；仅保留浅色/深色/跟随系统，不保留旧经典主题为可选 | **已确认** |
| Runtime 路线 | **“门控的 Orca 优先混合路线”**：先完成 R1 真机/真实 Agent 门槛验证；通过后以 Orca Headless Server 作为主要 Agent 执行后端，保留现有原生 Runtime 作为显式回退；未通过则退回“原生 Runtime 为主 + 选择性移植 Orca 能力” | **已确认（2026-12-20 批准路线；Orca 作为默认主后端仍需 R1 通过）** |
| M1 迭代 1 进展 | 6 个模块骨架与边界守护（23 项 PASS）；Runtime 端口/网关/生命周期协调器及测试（12 项）；DesignSystem Token/组件与三 Tab 壳层（主页、更多 10 卡长按置顶、侧边栏、搜索、项目弹层、Bots、浅/深色）；`Pixel_8_API37` 13 项 Shell Compose 仪器测试通过；Orca Kotlin 直连客户端 28 项 JVM 单测 + 4 项真实 libsodium 仪器测试 + 真实 Orca Server loopback 联调通过（仅 direct/pairing token/E2EE v2）；空闲 PSS 采样约 525 MB（超 R1 预算，风险上升） | **已完成（作为迭代 1 基线保留）** |
| M1 迭代 2 进展（正式产品重构） | 正式根 `MCodeV1App` 替换旧 `AndCodeApp` 与预览路由；删除 149 个旧 UI/测试文件；新 Chat 屏幕、真实 Bots（`files/bots/bots.json` 持久化、记忆版本/恢复、独立会话、统一 Schedule `botId` 后台执行、真实 OpenCode 对话/记忆注入/重启恢复/立即运行任务关联会话）；More 10 卡全部为真实新页（项目/文件与交付/订阅与用量/Agent/终端/Git Worktree/已安排/MCP/环境/设置）；真实模拟器验证截图/录像/UI 树见 `09` 与证据目录 | **进行中（核心闭环已实测；Orca 产品化后端候选已落地但 R1 未通过、未启用默认；部分旧能力设备回归/迁移矩阵签核待补）** |
| v2 体验重构进展（本轮） | 全新 8 步 Onboarding（欢迎/设备与 ABI/权限/PRoot/多 Agent 真实安装与进度/可跳过认证/真实模型目录/结果确认/中断恢复/旧安装继承；环境页可重新打开设置向导）；ChatGPT Mobile 式渐进式 Composer + 统一模型选择 Sheet（Home/Chat/Bots 共用，无常驻胶囊/蓝描边/大警告）；More 2×5 一屏完整 10 卡；侧边栏项目筛选/置顶/手动排序与拖拽/重命名/批量删除归档/消息全文搜索/归档与收件箱路由；设置迁移语音/TTS/唤醒词、ADB、Android/浏览器/悬浮待办、诊断、模型可见性、GitHub、项目 actions；Bots 多实例并发持久化/隔离/定时/通知修复；Orca AES-GCM/自动重连/二进制帧/能力声明与三个产品端口适配器 | **进行中（Onboarding 真实安装 OpenCode 1.19.6、Composer 聚焦/键盘/模型 Sheet、More 一屏、侧边栏/设置/归档入口已在 API 37 模拟器验证；真实凭据认证/对话与多项设备能力回归仍待用户凭据与真机矩阵；R1 未通过）** |
| 已完成的关键验证 | Orca Server `1.4.315` PRoot 启动与 R0 就绪；Kotlin 客户端 loopback E2EE v2/AES-GCM、工具适配器与真实服务端 loopback 联调（59 项 JVM 单测）；迭代 2 在 `Pixel_8_API37` 实测：新 UI 直启、Home 真实 OpenCode 对话（`hello`→真实回复 4s）、Bot `ReviewBot` 创建/保存、真实 `BOT_OK` 对话（3s）、长期记忆 `Kotlin` 保存并可被模型回忆（6s）、force-stop 重启后 Bot 列表与会话恢复、Bot 定时任务 `bot-task` 立即运行完成并关联 `ReviewBot · bot-task` 会话返回 `BOT_TASK_OK`；v2 最终 APK `40,484,440` 字节（SHA-256 `08C6370853F4054E9A7B4D92A25AAFB61CDF0CC97876AB57E5C143FDA7A42307`），272 项定向单测 + 23 项边界 + 13 项 Shell 仪器 + 1 项 App 冒烟测试通过，模拟器验证 Onboarding 引导/OpenCode 安装/Composer 聚焦与键盘/统一模型 Sheet/一屏 More/设置与归档入口 | 已实测（x86_64 API 37 模拟器；非 ARM64/真机矩阵） |
| 实测暴露的主要风险 | 冷启动约 20–21 秒；空闲 PSS 约 525 MB（前三进程，终端 host 未计入），已超 R1 建议预算；真实三 Agent E2E、ARM64 真机、生命周期恢复/后台保活/功耗、Orca Relay/AES-GCM/自动重连/二进制订阅尚未验证；旧版部分非核心设置入口与侧边栏会话管理动作未迁移 | 已登记，R1 未通过 |
| 账号与订阅 | 作为一级功能（“更多 → 订阅”+ 账号管理）；按服务商真实能力建模，只展示真实返回值，不用模拟百分比/套餐名/重置时间 | **新 UI 已接入真实账号状态/Codex·Antigravity 登录/真实用量与额度刷新入口/OpenCode 提供商连接与断开（API Key 或浏览器登录方式）；真实凭据连接成功闭环未在本轮实测** |
| Bots | 当前基线 **没有任何 Bot 功能**；迭代 2 已落地独立 Bot 领域/持久化/记忆版本/真实对话/定时任务与后台执行，并在模拟器完成创建→配置→真实任务→重启恢复闭环 | **核心已落地并实测；旧版全量 Bot 设置项/通知深度定制与 M4 验收待完成** |
| 工程架构 | 正式根 `MCodeV1App` + `:core:designsystem` + `:feature:shell` + 新 `com.movn.mcode.v1.*` 页面；保留旧底层 Runtime/ViewModel/Repository 作为业务能力；删除旧 UI/导航/主题/页面与旧 UI 测试 | **M1 迭代 2 已落地；后续继续下沉端口/模块化与数据迁移** |

## 3. 文档导航

| 文档 | 内容 |
| --- | --- |
| [01-baseline-and-code-audit.md](01-baseline-and-code-audit.md) | 当前仓库源码审查、功能清单、架构分析与差距 |
| [02-orca-research-and-r0-feasibility.md](02-orca-research-and-r0-feasibility.md) | Orca / AndCode 上游研究、复用边界、R0 PRoot 可行性实测 |
| [03-v1-architecture.md](03-v1-architecture.md) | v1.0 总体架构、模块划分、Runtime Adapter、数据归属、安全与性能 |
| [04-ui-ux-design-system.md](04-ui-ux-design-system.md) | UI 2.0 设计体系、组件规范、主页/Bots/更多/侧边栏/订阅交互 |
| [05-feature-migration-matrix.md](05-feature-migration-matrix.md) | 现有功能到 v1.0 的逐项迁移矩阵与不退化保障 |
| [06-risk-register.md](06-risk-register.md) | 技术风险清单、证据、缓解措施与触发门槛 |
| [07-roadmap-and-task-board.md](07-roadmap-and-task-board.md) | 分阶段开发计划、任务清单、里程碑与发布检查表 |
| [08-test-and-verification-report.md](08-test-and-verification-report.md) | 本阶段构建/测试记录、R0 实测报告与后续测试计划 |
| [09-v1-product-rebuild.md](09-v1-product-rebuild.md) | 迭代 2：推翻预览壳层、正式新 UI 根、真实 Bots 与 More 10 目的地落地的记录与实测证据 |
| [10-orca-integration-attack.md](10-orca-integration-attack.md) | Orca 产品化攻坚：R1 根因复测、AES-GCM/重连/二进制帧/能力声明、三个产品端口适配器、loopback 证据与替代架构 |
| [11-v2-experience-overhaul.md](11-v2-experience-overhaul.md) | v2 体验重构：Onboarding、渐进式 Composer/统一模型选择、一屏 More/侧边栏、旧版能力迁移、Bot 健壮性与最终验证证据 |
| [12-agent-brand-assets.md](12-agent-brand-assets.md) | 官方 Agent 品牌资产来源、SHA-256、许可/商标说明与组件接入约定 |
| [13-v3-feedback-acceptance.md](13-v3-feedback-acceptance.md) | v3 用户反馈 13 项整改逐项根因/修复/测试/真实模拟器证据/验收状态与最终交付记录 |
| [adr/0001-compose-ui-and-design-system.md](adr/0001-compose-ui-and-design-system.md) | ADR：Compose 原生前端与自有设计系统 |
| [adr/0002-runtime-strategy.md](adr/0002-runtime-strategy.md) | ADR：门控的 Orca 优先混合 Runtime 路线（路线已接受，默认主后端以 R1 通过为条件） |
| [adr/0003-ports-data-ownership-and-migration.md](adr/0003-ports-data-ownership-and-migration.md) | ADR：领域端口、数据归属与兼容迁移 |
| [adr/0004-account-usage-truthfulness.md](adr/0004-account-usage-truthfulness.md) | ADR：账号与订阅数据的真实性约束 |
| [adr/0005-bots-local-first.md](adr/0005-bots-local-first.md) | ADR：Bots 作为本地优先的一等实体 |

## 4. 文档约定

- **已核实**：直接来自当前仓库/上游源码或发布物检查。
- **已实测**：在本阶段实际运行并取得日志/数据（见测试报告），但不外推到未测环境。
- **推断**：基于源码与结构判断，仍需验证。
- **未验证**：尚无证据，必须进入对应阶段的验证门槛。
- 术语：Orca Headless Server / `orcad` 指 `stablyai/orca` 的无头服务端；MCode 自己的运行时管理代码称“MCode 原生 Runtime”；`PRoot` 指 MCode 当前内嵌的 Termux 派生 PRoot。
- 任何涉及外部账号额度的界面文案与测试夹具，必须区分“真实返回值”与“测试夹具”；产品构建不得包含演示额度数据。

## 5. 已确认决策（2026-12-20）

1. **Runtime 路线**：用户已批准 [ADR-0002](adr/0002-runtime-strategy.md) 的“门控 Orca 优先混合路线”。M1 先执行 R1 真机/真实 Agent 门槛验证；通过后 Orca Server 成为主要 Agent 后端并保留原生 Runtime 显式回退；未通过则转为“原生 Runtime 为主 + 选择性移植 Orca 能力”。UI、App Core、Bots、账号中心与回退设计不因 R1 结果而推倒重来。
2. **“更多”页卡片集合**：采用 **10 个卡片**（项目、文件、订阅、Agent、终端、Git、已安排、MCP/技能、环境、设置），2 列 5 行；底部保留搜索胶囊。
3. **经典主题去留**：v1.0 仅保留 **浅色 / 深色 / 跟随系统**；现有 Zinc/Midnight/Claude/Ghostty/Dynamic 主题偏好按文档 03 的映射迁移（`auto/dynamic → system`，`light → light`，其余深色系 → `dark`），不提供旧主题可选外观。
4. **R1 预算口径**：路线图与风险文档中的 R1 建议预算作为初始工程目标；首轮实测后可由双方校准数值，但不得取消门槛本身。Orca 作为默认主后端仍以 R1 通过为前置条件。
5. **当前进度**：M1 迭代 2 已把正式新 UI 根、新 Chat、真实 Bots（持久化/记忆/独立会话/定时任务后台执行）与 More 10 个真实目的地落地并完成模拟器实测，旧 UI 与预览壳层已删除；Orca 仍为独立客户端且 R1 未通过；真实三 Agent E2E、ARM64 真机、生命周期/外联/许可证门槛与部分旧非核心设置入口/迁移矩阵签核待完成。最新状态以 [07-roadmap-and-task-board.md](07-roadmap-and-task-board.md)、[08-test-and-verification-report.md](08-test-and-verification-report.md) §6–§7 与 [09-v1-product-rebuild.md](09-v1-product-rebuild.md) 为准。
