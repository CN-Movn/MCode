# ADR-0006：正式终止 Orca Runtime 集成，MCode 仅保留原生 Runtime 架构

- 状态：**已接受（2026-12-20）**
- 日期：2026-12-20
- 决策者：MCode 维护者（用户）
- 取代：废止 [ADR-0002](0002-runtime-strategy.md)（门控的 Orca 优先混合 Runtime 路线）
- 修订：[ADR-0003](0003-ports-data-ownership-and-migration.md)、[ADR-0004](0004-account-usage-truthfulness.md)、[ADR-0005](0005-bots-local-first.md) 中与 Orca Runtime 集成相关的约定
- 调整前历史基线：`6fbab6021c7aab098e6a86d2058530608fc0cfa0`（`6fbab60`，2026-12-20）。Orca 研究与 R0/双 Runtime 实验的完整历史记录保留在 Git 历史（`6fbab60` 及之前）中，不在当前树中继续保留。

## 背景

1. 在 `6fbab60` 之前的研究阶段完成了 Orca/AndCode 源码审查、R0 PRoot 可行性实测、Orca Kotlin RPC/E2EE 客户端与双 Runtime 端口/适配器实验（原研究文档见 Git 历史中的 `docs/v1/02-orca-research-and-r0-feasibility.md` 与 `docs/v1/10-orca-integration-attack.md`）。
2. 实测与审查结论（历史证据）：Orca Headless Server 在 Android PRoot 下冷启动约 20–30 秒，空闲主要进程 PSS 约 517–525 MiB，高于原定 350 MB 工程预算；真实三 Agent E2E、ARM64 真机、生命周期/功耗与外联/许可证审计未通过 R1 门槛；上游协议迭代快，维护成本高。
3. 双 Runtime 模块与抽象（`:runtime:api`、`:runtime:orca`，以及 `:core:model` 中配套的 `RuntimeBackendKind.ORCA_LOCAL`、`RuntimeEngineMode.ORCA_PRIMARY`、`RuntimeBackendRef`、`ConversationModels` 等模型）经全量依赖检索确认没有被任何产品代码或有效测试引用，继续保留会形成无人使用的实验性抽象和虚假架构分支。
4. 因此决定正式终止 Orca Runtime 集成路线，不再推进 R1，不再保留 Orca 运行入口、配置、打包资源、兼容层或实验代码。

## 决策

1. **正式终止 Orca Runtime 集成路线**：不再推进 R1 验证，不启用 Orca 作为默认或可选 Runtime；ADR-0002 废止。
2. **MCode 原生 Runtime 是唯一正式产品运行架构**：本地 OpenCode ACP、Codex app-server、Antigravity CLI/PTY、远程 OpenCode，以及现有 PRoot/rootfs 安装、更新、回滚、诊断、Bots、多 Bot 群聊、定时任务、通知、账号/订阅真实性约束与 Android 集成能力全部保留为正式产品能力。
3. **Orca 的定位**：仅作为 Bots、群聊、多 Agent 协作及相关交互的源码研究与设计参考，不是构建依赖、运行时依赖、打包资源、配置项或兼容层来源。
4. **当前树清理**：
   - 删除 `runtime/api` 与 `runtime/orca` 模块、测试、构建配置及包含的第三方依赖；从 `settings.gradle.kts` 与 `app/build.gradle.kts` 移除对应模块与依赖。
   - 清理 `core:model` 中仅服务 Orca/双 Runtime 的模型：`RuntimeBackendKind`（含 `ORCA_LOCAL`）、`RuntimeEngineMode`（含 `ORCA_PRIMARY`）、`RuntimeBackendRef`、`ConversationRef`、`ConversationStatus`、`ConversationSummary`、`UserTurn`、`SessionOptionsPatch`、`ConversationEvent`、`ToolPhase`、`TurnOutcome`、`RuntimeLifecycleState`、`RuntimeHealth`、`RuntimeLeaseKind`、`AgentRuntimeCapabilities`、`CapabilitySupport`、`Capability`；保留产品仍在使用的 `ConversationId`、`AgentKind`、`BotModels`、`BotGroupModels` 及通用账号/用量模型。移除 `AccountModels.kt` 中 Orca 专属的 `UsageSource.ORCA_ACCOUNTS_RPC`。
   - 从 `core:common` 的 `SecretRedactor` 移除 Orca `orca://pair` 专项规则；保留并测试通用 Bearer/Basic、查询参数、JSON 字段与键值密钥脱敏能力。
   - 移除 Orca 专属文档与脚本规则，更新架构、迁移矩阵、风险台账、路线图、测试报告、验收标准与 ADR；保留原生功能的有效验收项。
5. **保留与不退化**：不得删除仍有效的测试或降低断言；原生三 Agent、Bots、群聊、远程连接、会话/事件/工具/Artifact/Memory/后台任务/持久化能力继续作为正式功能保留并验证。
6. **历史追溯**：当前树不再保留 Orca 专属研究/攻坚文档；其历史与研究成果由 Git `6fbab60` 及之前提交完整保留，本 ADR 是当前树中唯一现行决策记录（ADR-0002 仅保留历史废止记录）。

## 备选方案

| 方案 | 结论 | 理由 |
| --- | --- | --- |
| 继续推进 Orca 优先混合路线与 R1 | 否决 | 启动/内存等实测指标未达工程预算；Android 生命周期/功耗/外联/许可证未关闭；真实三 Agent 与 ARM64 真机门槛未验证；双 Runtime 无产品消费者、维护成本高 |
| 保留 `:runtime:api`/`:runtime:orca` 作为未启用实验模块 | 否决 | 产品代码零引用，持续携带死代码、额外依赖与文档/构建负担，违背“不保留无人使用的实验性抽象” |
| 仅删除 Orca 名称而保留双 Runtime 抽象 | 否决 | `RuntimeBackendRef`、`ConversationModels`、`RuntimeHealth`、`AgentRuntimeCapabilities` 等同样无产品消费者，应一并清理 |
| 以原生 Runtime 为唯一正式架构，Orca 仅作源码/设计参考 | **采纳** | 保留全部已验证的本地三 Agent、Bots、群聊、远程连接与 Android 能力；架构单一、测试与发布路径清晰 |

## 后果

- 正面：移除双 Runtime 死代码与 Orca 专属依赖/文档/资源；产品运行时入口、配置与打包内容只保留成熟的原生 Runtime；原生三 Agent、Bots、群聊、远程连接、会话/事件/工具/Artifact/Memory/后台任务与持久化继续交付。
- 代价：不再复用 Orca Headless Server / Bots / 账号 RPC 的实验实现；多账号等增强能力只能基于真实原生后端能力逐步实现；历史研究文档需通过 Git `6fbab60` 查阅。
- 风险控制：原生 Runtime 的完成度、后台执行可靠性、账号/额度真实性、数据迁移与测试基线按 [06-risk-register.md](../06-risk-register.md)、[07-roadmap-and-task-board.md](../07-roadmap-and-task-board.md)、[08-test-and-verification-report.md](../08-test-and-verification-report.md) 与既有验收项继续验证。

## 验证

- 清理后以相同命令复测工程指标并归档在清理报告；`scripts/verify_v1_module_boundaries.py` 覆盖剩余真实模块（`:app`、`:agentdisplay`、`:benchmark`、`:core:model`、`:core:common`、`:core:designsystem`、`:feature:shell`）并通过。
- 构建 `:app:assembleFdroidDebug -Pandcode.fdroidBuild=true` 成功；`:core:model:test`、`:core:common:test`、`:core:designsystem:test`、`:feature:shell:test` 与受影响的 app 单测通过；不删除有效测试、不跳过失败测试。最终 v4 APK `37,411,828` 字节（SHA-256 `BE6547...45EA`）通过签名/ZIP 对齐校验，并在隔离 AVD 与真实设备保留数据安装验证，详见 08 §10.5 与 14。
- 独立二次审计（清理提交 `ee80d2e`）结论 PASS WITH NOTES；两处 P3（ADR-0001 相对链接与 `SecretRedactor` Basic/键值显式测试）已由 `f51a848` 修复。
- 全仓库检索确认产品源码、脚本、资源与正式文档不再包含 Orca 运行入口、配置、依赖或兼容层；仅本 ADR 及明确标记历史/参考说明的内容可提及 Orca。
