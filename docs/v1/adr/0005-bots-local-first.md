# ADR-0005：Bots 作为 MCode App Core 的本地优先一等实体

- 状态：**已接受（2026-12-20 随总体架构与门控 Orca 路线确认；实现按 M2/M4 验证）**
- 日期：2026-12-20
- 相关文档：[03-v1-architecture.md](../03-v1-architecture.md) §6、[04-ui-ux-design-system.md](../04-ui-ux-design-system.md) §6、[05-feature-migration-matrix.md](../05-feature-migration-matrix.md)、[06-risk-register.md](../06-risk-register.md)

## 背景

- MCode v0.1.6 **完全没有 Bot 功能**（源码无 Bots 相关实现）。v1.0 要求参考 ChatGPT Dots 产品形态建设 Bots：独立身份/头像/名称、独立 Agent/模型/系统提示词/工作目录、独立会话/持久记忆/上下文、定时任务/后台执行/主动通知、多个 Bot 可共用同一 Agent 承担不同职责、创建/编辑/删除/置顶/切换。
- Orca 已有成熟的 Bots 实现：每个 Bot 有名字/头像/职责/Markdown 记忆文件（`MEMORY.md`）/Home Chat/会话/Automations/Needs you/通知；但它同时深度绑定 Orca 自己的 profile 数据库、Automations、连接器与部分 Cloud 登录语义，且其 Bot RPC 多达上百个方法。
- MCode 若直接以 Orca Bots 为后端，会出现两个 Bots 系统并存、MCode 无法完全掌控 Android 后台执行/通知/账号切换语义、Orca 失败时 Bots 功能整体失效、以及未来无法脱离 Orca 等问题；若完全自研执行层又会重复已有 Runtime 适配工作。

## 决策

1. **Bots 领域由 MCode App Core 自有并作为一等实体**：`Bot`、`BotConversationMeta`、`BotMemoryRevision`、`BotSchedule`/运行记录、通知映射与 UI 状态由 MCode 定义与持久化（Room + 应用私有 Bot 目录），不依赖 Orca Bots 后端，也不在 v1.0 暴露 Orca `bots.*` 入口。Orca Bots 仅作为产品形态、Markdown 文件化记忆与自动化体验的参考。
2. **执行通过统一 `AgentRuntimePort` 复用已有/未来的 Agent 后端**：Bot 会话本质上是绑定 `botId` 的普通 Agent 会话（Orca 路线下由 Orca 提供 Native Chat 会话，原生路线下由 OpenCode/Codex/Antigravity 适配器提供）；不新建第二套 Agent 传输/会话引擎。多个 Bot 可选用相同 Agent/模型，仅配置、目录、会话、记忆与定时任务隔离。
3. **身份与配置真实持久化**：
   - `Bot` 保存名称、头像（预设图标+色彩或复制到应用私有的本地图片）、职责标签、Agent、模型/推理/Fast 选择（允许“跟随默认/会话选择”）、系统提示词、工作目录、置顶/排序、通知开关、创建/更新时间。
   - Bot 私有目录放在 guest 可访问的 MCode 系统目录（如 `/workspace/.mcode/bots/<botId>/`，不投影为用户项目）：`SOUL.md`（系统提示/职责）、`MEMORY.md`（记忆）、`meta.json`；通过 host 映射读写并做路径安全校验。
4. **持久记忆真实文件化、可审阅、可回滚**：
   - `MEMORY.md` 是真实 Markdown；用户可在 Bot 设置编辑；内置 guest 记忆工具/文件桥允许 Agent 追加/整理，宿主原子写入并在 Room 记录版本（来源：用户/Agent 整理、时间、内容、可恢复历史）；新会话上下文注入当前 `SOUL.md` + `MEMORY.md`（已有会话不静默重写历史；配置/记忆更新注明对后续新会话生效，或由用户显式应用到当前会话）。
   - 限制大小/版本数量并在 UI 明示“记忆会随提示发送给模型”；不默认保存密钥/敏感数据；对来自不可信仓库内容写入记忆提供提示/可审阅回滚，避免提示注入长期化。
5. **统一调度 v2 与 Android 后台执行**：
   - 扩展现有 `ScheduleModels`/`ScheduleRepository`/`ScheduleExecutionService`，增加 `target = Bot(botId)`（旧会话目标保留并迁移），复用 cron/一次性、时区、启停、立即运行、重试、看门狗、运行记录、开机重排、精确闹钟权限降级、跳过/延迟原因。
   - 触发链：AlarmManager（精确不可用时按系统允许方式降级并说明）→ FGS + WakeLock → 确保目标 Runtime 就绪 → 创建/恢复 Bot 会话并发送 prompt → 记录 run 状态/关联会话 → 通知。Android 不保证 OEM 强制停止后执行，UI 显示真实下次触发/上次结果/跳过原因，不做“永不准时”承诺。
6. **主动通知与 Deep Link**：通过统一通知渠道发送 Bot 完成/失败/等待输入/审批通知，带 `botId`/`conversationId` 直达 Bot 会话；遵循系统通知权限与用户按 Bot/全局开关；不通过常驻空转服务刷存在感。
7. **完整生命周期**：创建校验（名称、真实工作目录、目录创建/`SOUL.md`/`MEMORY.md` 初始化失败回滚）、编辑（配置变更对旧会话/新会话的影响说明）、置顶与拖拽排序、删除（运行中先停止；二次确认；会话保留或一并删除让用户选择；记忆版本/头像/定时任务/通知清理，无孤儿）；从“已安排”页与 Bot 设置两处都可管理 Bot 定时任务。
8. **与 Orca 路线解耦**：R1 通过时 Bot 执行底层使用 Orca 会话，但 Bot 定义/记忆/调度/通知/UI 仍由 MCode 提供，不依赖 Orca Cloud 或 Orca Bot 的自动化/连接器；R1 不通过时同一 Bots 模块直接驱动原生 Runtime，无需重写。

## 备选方案

| 方案 | 结论 | 理由 |
| --- | --- | --- |
| 直接复用 Orca Bots（RPC + 数据）作为 v1.0 Bots 后端 | 否决 | 双 Bots 事实源；MCode 无法完全掌控 Android 后台/通知/账号切换；Orca 失败则 Bots 失效；Orca Bot/自动化/连接器/Cloud 语义超出需求且增加方法与协议维护量 |
| 新建独立于 AgentRuntimePort 的 Bot 执行引擎 | 否决 | 重复会话/工具/审批/附件/流式能力，无法复用 Orca/原生后端 |
| 只做“带系统提示词的聊天快捷方式”，无真实记忆版本/调度/通知 | 否决 | 不满足独立记忆/上下文、定时任务、后台执行、主动通知的真实实现要求 |
| MCode 自有 Bots 领域 + 文件化记忆 + 统一调度/通知 + 通过 AgentRuntimePort 执行 | **采纳** | 完全掌控产品语义与 Android 集成，复用执行后端，Orca 成败均不阻塞 Bots |

## 后果

- 正面：Bots 与 Runtime 路线解耦；记忆是用户可读/可回滚的真实文件；定时/通知复用并强化现有 Android 调度资产；多个 Bot 共用 Agent 仅配置隔离。
- 代价：MCode 需要自行实现 Bot 领域、记忆版本、调度扩展、通知闭环与 UI（M2/M4 工作量）；需验证 Orca 会话是否允许稳定注入每个 Bot 的上下文与工作目录、以及 guest 目录可访问。
- 风险与验证：记忆安全/额度风险（R-17）、Android 后台可靠性（R-12）；以 M4 真机闭环测试与迁移矩阵 BT-01…BT-04 验收。
