# ADR-0004：账号与订阅数据的真实性约束

- 状态：**已接受（真实性原则）；领域模型/展示规则随设计确认**
- 日期：2026-12-20
- 相关文档：[03-v1-architecture.md](../03-v1-architecture.md) §5、[04-ui-ux-design-system.md](../04-ui-ux-design-system.md) §8、[06-risk-register.md](../06-risk-register.md)

## 背景

- MCode 基线只有单账号登录（每个 Agent 当前登录/凭据）与零散额度展示：Codex 解析 app-server 的 `account/rateLimits/*`；Antigravity 解析 `agy --print /usage` 的模型组/窗口 `remaining_fraction` 与 `reset_time`；OpenCode Go 用 API Key 请求 `https://opencode.ai/inference/go/v1/usage` 解析滚动/周/月窗口。没有统一账号中心、多账号切换、套餐标识与重置倒计时。
- 用户明确要求：所有数据必须来自真实、受支持的接口，不得伪造额度、订阅状态或重置时间；具体展示字段以各服务实际提供的数据为准，不强行统一不存在的额度口径。
- 不同平台语义差异很大：Codex 多账号可按隔离 home 并行，额度按账号/限额桶；Antigravity 是多账号保存但共享单一 CLI 登录，切换影响新会话/运行中会话；OpenCode 是聚合多家 Provider 的客户端，只有 OpenCode Go 有本方案已知的订阅额度接口，其他 Provider 通常只提供认证/模型；Orca 另有需要完整 console Cookie 的 OpenCode Go 来源与其他 Provider 轮询。

## 决策

1. **领域建模以“来源 + 快照 + 能力”为中心**：
   - `ProviderAccount` 包含 provider/backend、`displayName`、可选真实 `accountLabel`、可选真实 `planLabel`、`authState`、`authMethod`、`switchMode`、`isActive`、`lastVerifiedAt`、`issue` 等；没有真实来源的字段必须为 `null`。
   - `UsageSnapshot` 记录 `providerId/accountId/fetchedAt/source/status/groups/balance?`；`UsageGroup` 保留真实模型组/limitId 维度，`UsageWindow` 保留源返回的窗口类型、`usedPercent` 或 `remainingPercent`、`resetsAtEpochSeconds?`、`limitReached?` 与原始 scope 标签。不同模型组/窗口不强行合并，不计算不存在的总额度。
   - `UsageStatus` 至少区分：`OK`、`NOT_SUPPORTED`、`NOT_SIGNED_IN`、`STALE`、`ERROR`、`LOADING`；认证状态与“额度是否可用/运行时是否正常”分开展示。
2. **真实数据来源白名单（按平台适配器实现/契约测试）**：
   - Codex：`account/read`、`account/rateLimits/read`、`account/rateLimits/updated` 等受支持 app-server 协议字段；或 Orca `accounts.*` 对 Codex 账号的真实返回值（R1 冻结字段）。API Key 账号无订阅窗口时不展示窗口。
   - Antigravity：官方 `agy --output-format json --print /usage` 真实输出（或 Orca 对应真实账号/用量 RPC）；仅当返回值包含套餐信息才展示套餐名。
   - OpenCode：Provider 动态认证接口与 Go 用量接口（API Key 或经安全评审的受支持凭据）；其他 Provider 无额度接口时显示不支持说明，不伪造。
   - 不引入来源不明的抓取、逆向私有接口、本地估算或写死值作为额度显示。
3. **展示规则**：
   - 只展示源返回的字段；百分比按源口径显示（源为已用显示“已用 X%”，源仅给剩余显示“剩余 Y%”，用户切换口径时如实换算并保留精度）；未知显示“未提供”。
   - 仅当存在真实绝对 `resetsAtEpochSeconds` 时才显示倒计时；到点后不自动把已用重置为 0，而是提示“已到重置时间，请刷新”/标可能过期；无绝对重置时间不估算。
   - 每个快照展示“更新于 … · 来源 …”；刷新失败保留旧快照时明确标注失败与上次成功时间；从未成功则显示错误态与重试，不显示默认进度条。
   - 认证状态标签 `已连接` 仅表示认证成功；额度不可用、运行时异常、刷新失败各有独立状态与动作。
4. **多账号与切换能力如实声明**：
   - Codex：支持隔离 home 的多账号并存、每账号额度与选择（实现可复用 Orca 账号服务或原生实现）；切换影响由 `switchMode` 声明。
   - Antigravity：保存多个账号但共享当前 CLI 登录；切换提示“新会话生效；运行中会话可能保持原账号直到重启”；不展示“并行隔离/Pool 额度”。
   - OpenCode：按 Provider 凭据管理，不承诺多个 OpenCode 账号并行隔离；Go 用量凭据与 Provider 认证凭据区分说明。
   - 若采用 Orca 的 Cookie 型 OpenCode Go 用量来源，必须把 Cookie 存入 Keystore/加密存储 + 受控注入，不写日志/普通数据库，且 UI 说明其用途。
5. **刷新、性能与安全**：
   - 页面可见、手动刷新、账号切换/登录完成、后端额度更新事件时刷新；前台低频自动刷新（建议 ≥5 分钟可配置，CLI 型探测更克制）；后台不轮询；请求去重、超时、取消、局部失败隔离。
   - 认证与 token 只存在后端凭据存储或 Android Keystore 加密偏好；Room 仅缓存可重建的非敏感快照；UI 只读元数据；日志/崩溃脱敏；支持登出/移除彻底清理后端本地配置。
6. **测试与构建守卫**：
   - 每个平台有真实返回样例、空数据、401/过期、限流、格式变更、超时、多模型组、无重置时间、倒计时过期等契约/单元测试。
   - 产品构建禁止硬编码演示额度/套餐/重置时间/“已连接”默认；测试夹具仅限 test/preview 源码集且不被 release 引用；加入静态检查或构建测试防止回归。

## 备选方案

| 方案 | 结论 | 理由 |
| --- | --- | --- |
| 按截图统一展示所有平台“短周期/长周期额度 + 套餐名 + 倒计时” | 否决 | 会伪造不存在的数据/口径；违背用户明确约束 |
| 只展示已确定支持的 Codex/OpenCode Go，其他平台隐藏 | 否决 | 会隐藏 Antigravity 真实用量与账号管理价值；应展示真实字段并解释不支持项 |
| 用本地 token 计数或价格估算冒充订阅额度 | 否决 | 口径不同，误导用户；可在未来作为独立“用量统计（非额度）”功能并明确标注 |
| 来源+快照+能力驱动的统一领域模型与真实性守卫 | **采纳** | 兼顾统一体验与各平台真实差异，可扩展到 Orca 账号服务而不被其 DTO 绑定 |

## 后果

- 正面：用户看到的每个数字/状态都有来源和时间，不被假数据误导；新 Provider/后端可按能力渐进接入；UI 与 Orca 账号 RPC 解耦。
- 代价：UI 需要完整设计“未提供/不支持/过期/失败/需登录”等状态；不同平台展示形态不完全一致；多账号切换需要按后端实现并如实解释影响；测试夹具与契约维护工作量增加。
- 验证：真实账号测试 + 契约测试 + 发布构建静态/人工审计；任何字段与源不一致都按缺陷处理。
