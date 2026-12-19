# MCode v1.0 架构升级文档中心

> 阶段状态：**阶段 0（源码审查、技术可行性研究、总体设计）已完成，等待技术路线确认**。  
> 产品代码：本轮未修改，仅新增本目录下的设计与验证文档。  
> 基线：`CN-Movn/develop/v1.0` @ `fea57f8`（tag `v0.1.6`，2026-12-20）。

## 1. 基线说明

任务描述中的“当前版本 v0.1.5”与仓库实际状态存在一处差异：本地 `develop/v1.0` 分支已包含 `v0.1.6` 提交 `fea57f8`（在 `v0.1.5` `148daed` 之上增加会话级模型/推理强度/Fast 模式记忆与文件类型交付图标）。本设计以 **当前 HEAD（v0.1.6）** 为基线，`v0.1.5` 到 `v0.1.6` 的增量全部纳入现状审查与迁移矩阵，不做回退。

## 2. 结论摘要

| 议题 | 本阶段结论 | 状态 |
| --- | --- | --- |
| 前端技术栈 | 继续 Kotlin + Jetpack Compose 原生实现；不移植 Orca Mobile（Expo/React Native + 下载式 Web Bundle），仅参考其产品能力与交互逻辑 | 建议确认 |
| UI 2.0 | 以 ChatGPT Mobile 截图为参考，建立 MCode 自有设计系统；三 Tab（主页 / Bots / 更多）+ 全局侧边栏，完整浅色/深色 | 设计完成，待确认 |
| Runtime 路线 | **推荐“门控的 Orca 优先混合路线”**：先完成 R1 真机/真实 Agent 门槛验证；通过后以 Orca Headless Server 作为主要 Agent 执行后端，保留现有原生 Runtime 作为回退；未通过则退回“原生 Runtime 为主 + 选择性移植 Orca 能力” | **待用户确认** |
| 已完成的关键验证 | Orca Server `1.4.315` 已在 Android API 37 x86_64 模拟器上，以 MCode 同源 Termux PRoot + Debian Bookworm rootfs + 应用私有目录成功启动：`ws://127.0.0.1:6768` 就绪，终端守护进程 live，`pty-spawn` 自检健康 | 已实测（仅服务端启动级） |
| 实测暴露的主要风险 | 冷启动约 20–21 秒；空闲时 4 个进程 RSS 合计约 562 MiB（未去重，PSS 未取得）；真实 Agent 对话、Kotlin RPC 客户端、ARM64 真机、后台保活/功耗尚未验证 | 已登记，进入 R1 门槛 |
| 账号与订阅 | 作为一级功能（“更多 → 订阅”+ 账号管理）；按服务商真实能力建模，只展示真实返回值，不用模拟百分比/套餐名/重置时间 | 设计完成 |
| Bots | 当前基线 **没有任何 Bot 功能**（源码无相关实现）；v1.0 需新建完整领域模型、存储、会话、记忆、定时任务、后台执行与通知 | 新增开发 |
| 工程架构 | 从单 `:app` 巨型模块渐进拆分为设计系统、Runtime 端口/适配器、App Core 领域层与 feature 边界；保留现有稳定能力与数据 | 设计完成 |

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
| [adr/0001-compose-ui-and-design-system.md](adr/0001-compose-ui-and-design-system.md) | ADR：Compose 原生前端与自有设计系统 |
| [adr/0002-runtime-strategy.md](adr/0002-runtime-strategy.md) | ADR：门控的 Orca 优先混合 Runtime 路线（Proposed） |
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

## 5. 待确认事项（进入大规模重构前）

1. **Runtime 路线**：是否批准 [ADR-0002](adr/0002-runtime-strategy.md) 的“门控 Orca 优先混合路线”（R1 通过后采用 Orca Server 为主、原生 Runtime 回退），还是直接选择“原生 Runtime 为主、选择性移植 Orca 能力”。
2. **“更多”页卡片集合**：设计文档按需求列出的 10 个入口（项目、文件、订阅、Agent、终端、Git、已安排、MCP、环境、设置）采用 2 列 5 行；如希望严格保持截图中的 8 个卡片，可将 Agent 合并入环境/设置、把 Git 放项目内，需要确认。
3. **经典主题去留**：v1.0 视觉规范为黑/白/灰 + 少量强调色，仅浅色/深色/跟随系统；现有 Zinc/Midnight/Claude/Ghostty/Dynamic 主题迁入映射为浅/深或系统。若需保留旧主题作为可选外观，需要追加设计范围。
4. **Orca 实测门槛阈值**：R1 建议预算见路线图（冷启动、内存、功耗、稳定性）；这些是工程目标，最终数值可在 R1 首轮测量后由双方校准，但不得取消门槛本身。
