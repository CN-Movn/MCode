# ADR-0003：领域隔离、数据归属与兼容迁移

- 状态：**已接受（2026-12-20；按 [ADR-0006](0006-native-runtime-only.md) 修订：移除 Orca/双 Runtime 路线相关约定）**
- 日期：2026-12-20
- 相关文档：[01-baseline-and-code-audit.md](../01-baseline-and-code-audit.md)、[03-v1-architecture.md](../03-v1-architecture.md)、[05-feature-migration-matrix.md](../05-feature-migration-matrix.md)、[06-risk-register.md](../06-risk-register.md)

## 背景

- 当前 `RuntimeTarget` 直接继承 `OpenCodeBackend`，会话/事件/消息模型沿用 OpenCode 命名；大量 UI/Repository 直接依赖 `RuntimeRegistry`、`RuntimeTarget` 与 `OpenCodeEvent`。
- 应用状态大量堆在 667 行的 `SecureSettingsRepository`（87 个键）与多个 JSON 文件中，没有 Room/SQLite schema 版本；消息、定时任务、草稿、置顶/手动顺序、交付快照、rootfs 内 Agent 认证/会话分别由不同层持有。
- `allowBackup="false"`，升级时没有系统备份兜底；用户升级到 v1.0 不能丢置顶、排序、定时任务、交付快照、会话可达性或登录状态。

## 决策

1. **领域与传输隔离**：UI/用例通过领域模型与原生 Runtime 抽象访问后端（现有 `RuntimeRegistry`/`RuntimeTarget`/`OpenCodeBackend` 可经兼容门面逐步演进）；不得把 Agent 原始 DTO（如 `OpenCodeEvent`）泄漏到新 UI。不保留没有产品消费者的双 Runtime 实验端口模块；能力声明由现有 `RuntimeCapabilities`、模型目录与 Agent 类型等真实抽象承载并逐步增强。
2. **能力声明驱动 UI**：审批、提问、队列/Steer、附件、fork/edit、模型目录、账号切换模式、工作树、额度等能力由运行时/后端的结构化声明驱动，UI 不靠 Agent 名称硬编码猜测。
3. **会话归属与连续性**：会话由原生 Runtime target/Agent 会话拥有，MCode 维护不可变的 `ConversationId` 映射；运行中不静默切换运行时或重放提示；切换只作用于用户显式选择或新会话，并通过现有会话连续性机制显式交接。
4. **单一事实源 + 明确覆盖层**（详见文档 03 §7.1）：
   - 原生 Runtime 拥有执行态：会话/回合/工具/审批/提问/终端/Agent home 认证与用量状态；
   - MCode 自有：Bots/群聊定义、记忆、映射、定时任务、交付快照与 TurnArtifacts、置顶/手动排序/草稿等体验覆盖层、应用偏好、Android 通知/设备集成、统一调度唤醒；不双写权威端同名字段。
5. **数据迁移**：
   - 新建 `:core:database`（Room/SQLite，schema 版本化并导出 schema）；敏感凭据不进入 Room，继续使用 Keystore/加密偏好或留在 Agent 后端凭据存储。
   - 首次升级执行幂等、可重入的导入器：保留旧偏好键直到稳定版本；导入置顶、手动顺序、默认工作区、设置、草稿、交付/TurnArtifacts、Schedule/Runs；旧 `sessionId` 经映射表转换为新 ID；旧格式文件保留可读一个版本周期。
   - 升级前写迁移版本/回滚元数据（不复制密钥）；失败可重试/回滚；每个 schema 变更有自动化迁移测试与“v0.1.6 数据 → v1.0 → 回退”仪器测试。
6. **旧入口与旧代码渐进迁移**：保留真实模块 `:core:model`、`:core:common`、`:core:designsystem`、`:feature:shell`，旧功能留在 `:app` 并通过兼容层运行；每迁移一个功能补测试、更新迁移矩阵，禁止先复制再删导致两套实现。
7. **数据安全**：`allowBackup=false`、包名/签名/rootfs 路径保持不变；导出/诊断/崩溃日志统一脱敏；Room 不存 token/密码/连接口令。

## 备选方案

| 方案 | 结论 | 理由 |
| --- | --- | --- |
| 保留无消费者的双 Runtime 端口/适配器抽象 | 否决 | 没有产品调用方，持续携带死代码与额外依赖，违背单一架构与清理目标（ADR-0006） |
| 保留 `RuntimeTarget : OpenCodeBackend`，直接堆叠更多协议方法 | 否决 | 接口继续膨胀、UI 与后端耦合、多后端能力差异难以表达，违背模块化目标 |
| 新应用 + 新数据库 + 放弃旧数据 | 否决 | 现有功能与用户数据大量丢失，违反不退化约束与开源产品标准 |
| UI 直接调用传输协议 + 保留旧 MCode 数据两套 | 否决 | 双事实源/双写冲突、无法回退、旧功能割裂 |
| 纯 Kotlin 领域边界 + 渐进模块化/迁移/导入 + 单一事实源 | **采纳** | 满足并行开发、回退、数据安全与长期可维护性 |

## 后果

- 正面：UI/App Core 与具体 Agent 协议解耦；保留的模块与原生 Runtime 迁移路径清晰；旧能力/数据通过测试受控迁移；后续 Agent/Provider 扩展成本低。
- 代价：短期需要维护旧适配器包装与兼容路由；需要引入结构化数据库与迁移测试；需严格执行“不双写”代码审查，否则仍可能分裂。
- 验证：架构守护测试（依赖方向/无原始 DTO 泄漏）、迁移/回滚仪器测试、旧功能迁移矩阵逐项签核、账号/额度静态真实性守卫。
