# ADR-0002：门控的 Orca 优先混合 Runtime 路线（已废止）

- 状态：**已废止（2026-12-20，由 [ADR-0006](0006-native-runtime-only.md) 取代）**。原路线不再推进，R1 不再作为开发门槛或验收项。
- 日期：2026-12-20
- 决策者：MCode 维护者（用户）
- 相关文档：[ADR-0006](0006-native-runtime-only.md)、[03-v1-architecture.md](../03-v1-architecture.md)、[06-risk-register.md](../06-risk-register.md)、[07-roadmap-and-task-board.md](../07-roadmap-and-task-board.md)、[08-test-and-verification-report.md](../08-test-and-verification-report.md)

## 历史记录

2026-12-20 曾批准“门控的 Orca 优先混合路线”：先执行 R1 真机/真实 Agent/协议/生命周期/外联门槛验证，通过后以 Orca Headless Server 作为主要 Agent 执行后端并保留原生 Runtime 回退，未通过则转为原生 Runtime 为主。

后续实测与审查显示：Orca Server 在 Android PRoot 下冷启动约 20–30 秒，空闲主要进程 PSS 约 517–525 MiB，超出原定工程预算；真实三 Agent E2E、ARM64 真机、Android 生命周期/功耗、外联与许可证审计均未关闭；同时双 Runtime 模块与配套模型没有任何产品消费者，继续保留会造成死代码、额外依赖与维护负担。

## 当前决定

1. 正式终止 Orca Runtime 集成路线，不再推进 R1；不把 Orca 作为默认或可选 Runtime，不保留其运行入口、配置、打包资源、兼容层或实验模块。
2. MCode 原生 Runtime 是唯一正式产品运行架构，保留本地 OpenCode ACP、Codex app-server、Antigravity、远程 OpenCode 以及 Bots、多 Bot 群聊、定时任务、通知与账号真实性等正式能力。
3. Orca 仅作为 Bots、群聊、多 Agent 协作及相关交互的源码研究与设计参考，不是构建/运行时依赖。
4. 调整前历史基线为 `6fbab6021c7aab098e6a86d2058530608fc0cfa0`（`6fbab60`）；原 Orca 研究与双 Runtime 实验的完整历史保存在 Git `6fbab60` 及之前提交中，当前树按 [ADR-0006](0006-native-runtime-only.md) 清理。

## 后续

- 架构、迁移矩阵、风险台账、路线图与测试/验收标准已按原生 Runtime 架构更新，原 R1-A…H 门槛与 Orca 集成验收项不再生效。
- 原生 Runtime 有效验收项（三 Agent 真实流程、数据迁移、Bots/群聊、后台任务、账号真实性与合规）继续保留并执行。
