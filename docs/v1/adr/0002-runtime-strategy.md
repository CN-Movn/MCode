# ADR-0002：门控的 Orca 优先混合 Runtime 路线

- 状态：**已接受（路线批准，2026-12-20）——Orca 作为默认主后端仍以 R1 门槛通过为生效条件**
- 日期：2026-12-20
- 决策者：MCode 维护者（用户）
- 相关文档：[02-orca-research-and-r0-feasibility.md](../02-orca-research-and-r0-feasibility.md)、[03-v1-architecture.md](../03-v1-architecture.md)、[06-risk-register.md](../06-risk-register.md)、[07-roadmap-and-task-board.md](../07-roadmap-and-task-board.md)、[08-test-and-verification-report.md](../08-test-and-verification-report.md)

## 背景

1. MCode 已有成熟且深度绑定 Android 的原生 Runtime：内嵌 PRoot、Alpine/Debian rootfs 安装更新回滚、OpenCode ACP、Codex app-server、Antigravity PTY、远程 OpenCode、MCP/交付/日程/语音/设备控制等；但缺少 Bots、统一多账号订阅中心、Worktree 管理、并行编排。
2. Orca 是 MIT 开源的多 Agent 开发环境，拥有 Headless Server（`orcad`）、自定义 WebSocket RPC/事件流、结构化 Native Chat、终端守护/PTY host、多账号与额度服务、Worktree、Bots 等成熟实现；它面向桌面/服务器 Linux，移动端是独立的 RN/Web 客户端。
3. 本阶段 R0 已实测：Orca 官方 `orca-server-linux-x64` v1.4.315 在 Android API 37 x86_64 模拟器上，以 MCode 同源 Termux PRoot 5.1.107.105 + Debian Bookworm rootfs（glibc 2.36）+ 应用私有目录成功启动；`ws://127.0.0.1:6768` 就绪，终端守护 live，`pty-spawn` 自检健康。由此确认客户端侧静态可行，但发现冷启动约 20–21 秒、空闲 4 进程 RSS 合计约 562 MiB，并存在 Android 生命周期、真实 Agent 兼容、Kotlin RPC 互操作、遥测/合规等未验证项。
4. 因此，“完整采用 Orca 为唯一 Runtime”证据不足；直接放弃 Orca 又放弃大量可复用能力。需要一个带硬门槛、可回退、不让前端/App Core 被单一后端绑定的方案。

## 决策（2026-12-20 用户批准）

采用**门控的 Orca 优先混合路线**：

1. **前端与 App Core 先行解耦**：UI 2.0 只依赖 App Core 的领域模型与端口；`AgentRuntimePort`、`AccountCenterPort`、`RuntimeSupervisorPort`、`WorktreePort` 等作为后端边界。四条工作流（Runtime、UI、Bots、订阅）在接口冻结后并行。
2. **R1 先验证，再定默认**：批准本 ADR 后，M1 内执行 R1（真机/模拟器、真实三 Agent、Kotlin 客户端配对/E2EE/订阅、启动/内存/功耗/后台/恢复、外联/许可证审计）。R1 门槛与建议预算见文档 07 §2 与风险文档 §2。
3. **R1 通过后**：
   - Orca Headless Server 作为主要 Agent 执行后端（会话、模型/选项、审批/提问、Agent 账号与用量、Worktree/终端等），固定版本、SHA 校验、仅本地回环、Kotlin 适配器 + 方法白名单；
   - MCode 原生 Runtime（OpenCode ACP / Codex / Antigravity / 远程 OpenCode）保留为**受支持的显式回退路径**，并继续支持远程 OpenCode 与 Android 特定能力；
   - 会话在创建时绑定后端，**不允许在运行中静默切换后端或重放提示**；回退只作用于用户显式选择或新会话；
   - MCode App Core 保留 Bots 领域、交付快照、统一调度/通知、账号真实性展示规则与全部 Android 集成（见 ADR-0003/0004/0005）。
4. **R1 不通过/部分通过时**：
   - 不把 Orca 放入默认产品路径；转为“原生 Runtime 为主 + 选择性移植 Orca 能力/协议/设计”（可复用 MIT 代码/设计，但自行 Kotlin 实现缺失能力）；
   - UI 2.0、App Core、Bots、账号中心、迁移计划照常推进，不因 Orca 失败而重做架构；
   - 已写的 Orca 适配代码保留为实验分支/可选模块，不对外暴露未验证入口。
5. **Orca 范围限制**：v1.0 不引入 Orca Cloud/Relay、桌面 UI/移动 UI、macOS/Windows/WSL/SSH/cloud VM/computer-use、Bot 云连接器；不使用 Orca 品牌标识；不依赖上游 `latest` 自动升级。

## 备选方案

| 方案 | 优点 | 缺点/否决理由 |
| --- | --- | --- |
| A. 门控 Orca 优先混合（本 ADR） | 先取得实测证据再承诺；若成功可最快复用 Native Chat/账号/Worktree/终端能力；保留原生回退与 UI 独立性 | R1 有成本；需要适配协议/生命周期；双后端维护一段时间；必须控制双事实源 |
| B. 原生 Runtime 为主 + 选择性移植 Orca | 无 Orca 进程/协议风险，启动快、内存低、单一架构；完全掌控 Android 行为 | 多账号订阅、Native Chat 增强、Worktree/编排/终端持久化等需自行实现较多，周期更长；复用 Orca 成熟实现的程度低 |
| C. 直接以 Orca 为唯一 Runtime（Orca-only 薄客户端） | 复用最彻底，理论上最快接近 Orca 能力 | 实测启动/内存已高风险；真实 Agent 与 Kotlin 客户端未验证；Android 专项资产与旧数据迁移风险大；Orca Bots 依赖其领域/云语义；上游快变；被单一项目锁死。**否决** |
| D. 移植 Orca Mobile GUI | — | 与用户明确要求的 Compose 重写和 Orca Server 优先研究冲突。**否决** |

## 后果

- 若 R1 通过：v1.0 的 Agent 执行能力可较快与 Orca 对齐，但 MCode 需长期承担固定版本 Orca 包（67 MB 下载/178 MB 解包）、协议兼容测试、安全/遥测审计、许可证聚合与升级回归；冷启动/内存需要产品级缓解（预热、空闲停止、设备分级/切原生）。
- 若 R1 失败：M1 及时止损，避免把整个 v1.0 绑在未通过门槛的后端上；原生路线需要补更多自研模块，但 UI/核心/Bots/账号设计仍可复用。
- 无论哪种结果：原生 Runtime 资产不删除，现有用户数据路径不破坏；`v0.1.6` 保持可回退。

## 验证与复审

- R1 报告（文档 08 更新）必须包含 R1-A…H 全部原始数据、失败与未验证项；ADR-0002 状态由用户/维护者根据报告正式更新。
- 若采用 Orca，后续每次大版本升级（如从 1.4.x 到新 minor/major）都重新执行关键门槛与协议金样回归，通过后才替换默认 slot。
