# 06 · 技术风险清单（v1.0）

> 评分：概率/影响 高/中/低；风险状态随阶段更新。证据列区分“已实测”“源码/文档核实”“推断/未验证”。  
> 本清单按 [ADR-0006](adr/0006-native-runtime-only.md) 以原生 Runtime 为唯一正式架构维护；原 Orca 集成路线风险与 R1 门槛已移除。验收门见 [07-roadmap-and-task-board.md](07-roadmap-and-task-board.md) 与 [08-test-and-verification-report.md](08-test-and-verification-report.md)。

## 1. 风险总表

| ID | 风险 | 证据与影响 | 概率 | 影响 | 缓解措施 | 触发/阶段 |
| --- | --- | --- | --- | --- | --- | --- |
| R-01 | **原生 Runtime 安装/更新/启动与资源占用偏高，低内存设备 OOM/LMK** | 源码核实：主 Alpine rootfs 解包约 98 MB，Codex/Antigravity/OpenCode 本体需按需下载；PRoot + Agent 进程可能占用数百 MB 内存；更新下载/解包失败与空间不足在手机常见 | 中 | 中–高 | 安装前显示真实容量并检查余量；SHA-256/ABI 校验、暂存原子切换、回滚、清理缓存；存储占用明细与清理入口；按需启动 + 租约 + 空闲停止；不把大型 payload 塞 APK；真机测内存/功耗 | 全程 |
| R-02 | **Android 生命周期/PRoot 进程语义导致保活失败、孤儿进程或任务重复** | 推断+实测：受 Android 后台网络 EPERM、FGS 限制、Doze、OEM 清理影响；`--kill-on-exit` 对孙进程保护不足；进程被杀/重启后可能残留锁/socket/PID | 高 | 高 | 统一租约/FGS/WakeLock 管理；启动时检查陈旧锁/端口/残留并清理；用 `ProcessTree` 回收子进程；杀进程/重启/升级中断专项测试；保留会话并明确“被系统中断”，不重放已执行工具 | 全程 |
| R-03 | **三 Agent 协议差异与上游版本变化导致适配器回归** | 源码核实：OpenCode ACP（stdio）、Codex app-server（NDJSON JSON-RPC 多 thread）、Antigravity（Debian rootfs + PTY CLI）与远程 OpenCode（V1/V2 REST+SSE）协议/认证/事件模型各不相同；上游更新可能改变字段与行为 | 高 | 中–高 | 固定已验证版本与校验哈希；按能力声明隔离差异；协议夹具/契约测试与真实 Agent 回归；升级需过完整验收；失败保留明确错误与诊断，不静默降级重放 | 全程 |
| R-04 | **真实三 Agent 登录/工具/审批/取消/恢复未在用户凭据与真机矩阵完成闭环** | 已实测：OpenCode 1.19.6 在模拟器真实安装并可对话；Codex/Antigravity 安装登录入口与控制器状态有单测/部分设备证据；OpenCode API Key/OAuth、Codex OAuth/API Key、Antigravity 授权码的真实凭据闭环尚未在最终设备逐项完成 | 高 | 高 | 在用户自有凭据/参考设备环境执行三 Agent 真实登录→模型→流式→工具/审批→取消→重启恢复矩阵；保留真实凭据不入库；持续补集成/仪器测试与诊断；不把未验证标为通过 | M2–M5 |
| R-05 | **MCode 覆盖层与 Agent 会话状态不一致（双写/漂移）** | 推断：会话/工具/额度/认证由各 Agent 持有，MCode 维护会话 ID 映射、置顶/排序/草稿、Bots/记忆、交付快照与通知；若同名字段同时写入本地与后端会造成状态分裂 | 中 | 高 | 按 [03-v1-architecture.md](03-v1-architecture.md) 事实源矩阵与评审清单；禁止双写；MCode 缓存只读可重建；切换/交接显式且带失败回滚；测试模拟后端变化验证无幽灵行/冲突 | M1 起持续 |
| R-06 | **旧功能/兼容层与新 UI 双实现漂移或迁移遗漏** | 源码核实：旧底层 ViewModel/Runtime/Repository 保留在 `:app` 与旧 UI 删除后的新 `:feature:shell`/v1 页面共存；部分旧非核心设置入口、侧边栏管理动作、语音/TTS 细项仍依赖既有逻辑，迁移矩阵未逐项设备签核 | 中 | 中–高 | 迁移矩阵逐项对照与功能所有者验收；禁止“先复制再删”造成两套实现；每迁移一项补单测/仪器测试；旧入口可达性检查；禁止用编译通过替代真实操作 | M1–M5 |
| R-07 | **v1.0 升级迁移丢失/破坏现有用户数据** | 源码核实：数据分散在 87 个键的加密偏好（`SecureSettingsRepository` 约 667 行）、多个 JSON 消息/标题/草稿/快照存储、rootfs 内 Agent 状态、Schedule JSON、TurnArtifacts；`allowBackup=false` 无系统备份兜底；新 Room 引入 schema 演进 | 中 | 高 | 迁移前只读备份/版本标记；幂等导入器 + 事务 + 失败可重试/回滚；保留旧文件至少一个版本周期；旧 `sessionId`→新 ID 映射表；升级/降级仪器测试与真实旧数据夹具；置顶/排序/日程/交付/草稿逐项断言；不移动 rootfs 内路径 | M2 起；M5 发布门槛 |
| R-08 | **账号/额度数据源不稳定或口径不一，导致展示错误/误导** | 源码/文档核实：Codex 额度来自 app-server payload（字段/分组多）；Antigravity `/usage` 模型组与 `remaining_fraction`、无套餐名；OpenCode Go 需专用 API Key/Cookie 语义，其他 Provider 无统一额度；第三方接口可能变更/限流。基线单账号无切换 | 高 | 中–高 | 采用 [ADR-0004](adr/0004-account-usage-truthfulness.md) 能力模型与空/错/过期态；绝不写死套餐/额度/重置；解析失败标错误保留旧时间戳；契约测试固定真实样例与错误样例；节流刷新、可见才轮询；真实凭据验收 | M2 / 发布前真账号测试 |
| R-09 | **凭据/令牌泄漏或本地服务被越权访问** | 源码/实测：rootfs 内 Agent token 为明文文件；连接配置/Key 使用 Keystore 加密偏好但本地 HTTP/PTY/连接口令若进入日志/诊断/崩溃会扩大影响；`SecretRedactor` 通用脱敏测试已覆盖 Bearer/Basic/查询参数/JSON/键值，但需持续审计新入口 | 中 | 高 | 本地服务仅绑定 `127.0.0.1`；凭据存 Keystore/加密偏好且不写普通日志/数据库；诊断/崩溃/导出统一脱敏；`allowBackup=false` 与私有目录权限；后台/退出停止服务与清理临时文件；安全测试扫描日志/备份/导出组件 | M2–M5 |
| R-10 | **隐私/外联与 F-Droid/商店合规风险** | 源码/实测：部分第三方 CLI/模型下载、分析/崩溃上报（仅 opt-in）、F-Droid 禁 GMS/跟踪、Play 权限政策与 `allowBackup=false`；需保证产品文案与实际网络行为一致 | 中 | 高 | 分析/崩溃上报默认关闭并显式 opt-in；F-Droid 构建不引入 Firebase/GMS；下载组件显示来源/校验哈希/容量；新第三方组件同步更新隐私/第三方声明与许可证测试；产品文案不夸大“绝不联网” | M5 发布门槛 |
| R-11 | **许可证/商标合规** | 源码核实：MCode 为 AndCode MIT 衍生；第三方 CLI、运行时与下载组件（OpenCode、Codex、Antigravity、Termux PRoot 等）各自许可；官方品牌图标使用需遵守商标/许可限制（见 12 与 `TRADEMARKS.md`） | 低–中 | 中–高 | 固定版本并保留第三方 LICENSE/NOTICE；更新 `THIRD_PARTY_NOTICES.md`/`THIRD_PARTY_LICENSES/`/法律页；不使用外部产品名称/Logo 作为 MCode 产品标识；发布前合规单测与品牌/法务复核 | M5 发布门槛 |
| R-12 | **Bots/群聊团队后台执行在 Android 上不可靠，用户预期落空** | 推断+现有经验：Android 精确闹钟需权限、Doze/OEM 会延迟或杀 FGS、开机重排与通知权限受限；Bot/群聊回合可能等待审批；长时运行耗电/额度；现有 Schedule 已有重试/看门狗/跳过记录，但 Bot/群聊需要会话/通知闭环 | 中 | 中–高 | 复用并强化现有 Alarm+FGS+租约+看门狗；记录真实跳过/延迟/失败原因并在 UI 呈现；通知权限与电池优化引导；运行超时策略可配置；v4 起 Bot 对话/群聊/Bot 计划默认完全访问（自动接受权限请求 `ONCE`，显式计划拒绝仍生效），Agent 主动提问仍以 `PENDING_APPROVAL` 可重试而不是伪造回答；真机矩阵覆盖 Android 8/10/12/14/16 与 OEM | M4 / M5 |
| R-13 | **UI 2.0 重构造成现有功能退化或性能下降** | 迭代 2 已以正式 `MCodeV1App` 替换旧 `AndCodeApp`/预览壳层并删除 149 个旧 UI/测试文件；v2/v3 已落地 Onboarding、渐进式 Composer/统一模型选择、一屏 2×5 More、侧边栏管理、旧设置路由迁移、Bots 持久化/群聊等；但真实凭据认证/对话闭环、多项设备能力（ADB/无障碍/悬浮窗/唤醒词/GitHub 完整登录）与多会话侧边栏交互仍待真机回归；Windows 全量单测仍有 76 项既有基线失败 | 中 | 高 | 迁移矩阵逐项对照与功能所有者验收；先建立干净 CI 基线；新 UI 截图/无障碍/性能与真机矩阵测试；继续用真实凭据与真机回归补齐未验证项，禁止未验证宣称完成；保留旧底层业务测试 | M1–M5 持续 |
| R-14 | **需求/范围蔓延或工期膨胀** | 源码核实：MCode v1.0 需求同时包含 UI 全重构、Bots/群聊、账号中心、Runtime 模块化、Worktree 等；既有外部 Bots/代理实现历史已证明引入额外协议/生命周期/审计成本高 | 高 | 高 | 严格范围表（迁移矩阵第 9 节）；以原生三 Agent 与本地优先能力为边界；每个阶段只交付可运行版本；对外需求变更走 ADR/任务清单；不再引入外部常驻服务端路线 | 全程（PM/架构） |
| R-15 | **存储/下载/升级成本与失败处理** | 实测：rootfs 约 98 MB（x64 解包）叠加 OpenCode/Codex/Antigravity 本体、快照、工作区与缓存；下载失败、空间不足、更新中断在手机常见 | 中 | 中 | 安装前显示真实容量并检查余量；下载校验 SHA、暂存原子切换、回滚、清理缓存；存储占用明细与清理入口；不把大型 payload 塞 APK；低存储阻止安装并说明 | 发版/M5 |
| R-16 | **无障碍/国际化/折叠屏/深浅色回归** | 推断：全面重写后易遗漏 TalkBack、200% 字号、RTL、折叠屏/平板、深色对比度；现有中/日/英等多语言资源需要新 key 完整翻译；倒计时/百分比格式本地化 | 中 | 中 | 设计 Token 与组件自带无障碍属性；每页浅/深/大字号预览与仪器测试；多语言 key lint/缺失回退；倒计时用 locale 格式；在 M3/M5 设专门验收清单与真机检查 | M3 / M5 |
| R-17 | **Bots/群聊记忆与上下文产生安全或额度风险** | 推断：`MEMORY.md` 与群聊上下文会被注入会话，若被恶意仓库内容/提示注入写入指令、密钥或超大内容，会持续影响后续会话并增加 token 消耗；用户可能误以为记忆私有；v4 按用户要求将 Bot 默认权限设为「完全访问」，自动批准工具权限扩大了后台/群聊自动化执行面 | 低–中 | 中–高 | 记忆仅本地存储但会发给模型（UI 明示）；限制单条/总大小，写入需显式工具/用户编辑或可审阅版本；版本历史/一键回滚；不在记忆中保存 secret 的提示与过滤；不可信文件内容写入确认；Bot 对话/群聊/Bot 计划默认完全访问，但保留显式单计划「始终拒绝」覆写并在 Bot 编辑页明示权限状态；群聊上下文不写入私有记忆；真实凭据环境持续审计工具执行边界与日志脱敏 | M4 |

## 2. 验收门映射（原生 Runtime 与发布）

| 门槛 | 覆盖风险 | 通过条件 |
| --- | --- | --- |
| G1 安装/更新/回滚与兼容 | R-01、R-15 | 三 Agent 本地运行时安装、更新、回滚、删除全流程可恢复且无残留进程/socket；SHA/ABI/空间检查准确；`github`/`fdroid`/`play` flavor 构建成功，F-Droid 无 GMS、Play 权限合规 |
| G2 生命周期/资源/功耗 | R-01、R-02、R-12 | 前后台切换/锁屏/Doze/杀进程/重启恢复通过；活跃回合租约/FGS/WakeLock 正确、空闲释放；无孤儿进程；在参考真机记录启动/内存/功耗并符合预算趋势 |
| G3 三 Agent 真实 E2E | R-03、R-04、R-08 | OpenCode、Codex、Antigravity 在原生 Runtime 中各完成登录/模型/真实流式回合/工具/审批/取消/重启恢复/附件；远程 OpenCode 连接与切换通过；账号/额度读取符合真实性规则 |
| G4 数据/状态一致性与 UI 回归 | R-05、R-06、R-07、R-13 | v0.1.6 数据升级/回退测试通过；单一事实源无双写；迁移矩阵现有能力逐项可达；新 UI/侧边栏/模型事务/群聊等回归通过，无静默功能缺失 |
| G5 安全/隐私/合规 | R-09、R-10、R-11、R-17 | 本地服务仅回环、日志/诊断/崩溃脱敏测试通过、Keystore/无 secret 入 Room 或日志；分析/崩溃上报 opt-in；许可证/第三方声明/法律文档与依赖一致；品牌/法务复核通过 |
| 发布门槛 | 全部 + R-12、R-16、R-17 | 迁移/回滚仪器测试通过；干净 CI 基线测试通过（Windows 既有 76 项失败已归因且无新增失败）；真机/Android 版本矩阵核心场景通过；性能/内存/功耗无不可接受回退；全功能真实可用（无占位/模拟数据） |

## 3. 已关闭/已澄清项

| 项 | 结论 | 证据 |
| --- | --- | --- |
| 是否继续 Orca Runtime 集成或保留双 Runtime 架构 | 否；按 [ADR-0006](adr/0006-native-runtime-only.md) 正式终止并清理，当前树仅保留原生 Runtime；历史研究保留在 Git `6fbab60` | ADR-0006、Git 历史 |
| 当前原生 Runtime 是否需要常驻服务端守护进程 | 否；按需进程 + 工作租约/FGS/WakeLock，空闲停止并释放锁 | 03、09 |
| MCode 是否已有 Bots/群聊/多账号/Worktree 管理 | Bots 与多 Bot 群聊已落地并单测/模拟器验证；多账号与 Worktree 管理按原生能力后续实现，不承诺不存在能力 | 09、11、13 |
| 现有 rootfs 是否合并为统一环境 | 保持 Alpine 主环境与 Antigravity Debian rootfs；统一合并非本轮必须项，避免破坏现有用户环境 | 03 |
| 外部 Bots/账号/UI 实现是否作为依赖 | 否；仅作为设计参考（ADR-0006），不作为构建/运行时依赖或数据后端 | ADR-0006 |

## 4. v3 用户反馈整改风险更新（2026-12-20，详见 13）

| 风险/项 | 本轮证据与变化 | 剩余缓解/门槛 |
| --- | --- | --- |
| R-13 UI 重构退化 | v3 完成 6 步 Onboarding 与旧键迁移、附件专用加号/Composer 状态机、事务模型选择与跨 Runtime 连续性、持久化 Shell、多 Bot 群聊、一屏 More 视觉重做、单色 Design System 与官方品牌统一；原生定向单测、模块边界、Shell 仪器测试与 App 冒烟测试全绿；修复真实模拟器发现的 `selectShellTab` 陈旧捕获 bug | 旧 app Windows 全量基线 76 项失败仍未清理；ARM64 真机/多 Android 版本矩阵未跑；旧非核心设置能力逐项设备签核继续；禁止用未验证宣称通过 |
| 模型切换/跨 Runtime 交接 | 同 Runtime 原子应用与失败回滚、跨 Runtime 会话/草稿/附件/标题/目录交接与首次发送后旧会话清理均有控制器/ChatViewModel 测试；真实设备验证 Codex 预览不切换、取消不改配置；测试 AVD 验证同 Runtime 确认不新建会话 | 真实凭据下跨 Runtime 首次发送与旧会话物理删除需在用户账号环境验证；运行中切换已按模型拒绝且不动任务 |
| 多 Bot 群聊执行与审批 | 持久化/损坏恢复/成员清理/顺序并行/@/广播/轮次上限/超时/取消/重试/重启中断恢复有单测与真实 UI 创建/壳内切换验证；`RuntimeBotGroupTurnExecutor` 按 Bot 当前 Agent 匹配 Runtime 并支持 auto-accept `ONCE` | 测试 AVD 无真实凭据未跑真实多 Bot 回合计时；无交互式 headless 审批 UI，auto-accept 关闭时返回 `PENDING_APPROVAL` 可重试；需在真实账号环境补测并观察通知/耗电 |
| 品牌资产许可/商标 | 官方资产来源/哈希/许可记录在 12，OpenCode MIT 全文与 THIRD_PARTY_NOTICES/TRADEMARKS/legal 资源同步，LegalDisclosureComplianceTest 通过；三 Agent 官方品牌在真实设备模型选择器已验证 | OpenAI Codex Blossom 组合/裁剪与 Antigravity 官方彩色 PNG 无开放许可，发布前需品牌/法务复核；若权利方要求调整按文档入口处理 |
| R-07 升级迁移与真实设备数据保护 | 最终在保留用户真实数据的 `emulator-5554` 上仅执行 `adb install -r`，安装前后 `files/artifacts`、`files/bots`（测试 Bot）、`files/catalog-cache`、`files/runtime`、`shared_prefs`/凭据文件清单保持一致；Onboarding 不重弹、侧边栏真实会话保留、模型选择器真实账号/三运行时目录可读；隔离测试 AVD 承担所有 fresh/connected 测试 | 继续禁止在真实用户模拟器运行 connected/清数据测试；旧版完整迁移矩阵逐项设备签核与真实凭据跨 Agent 发送仍待用户环境 |
| 品牌/测试基础设施 | `V1ShellScreenTest` 修正 Espresso 返回键对 API 37 系统对话框窗口焦点的脆弱依赖（改用 Activity `onBackPressedDispatcher`，保持真实返回断言）；`SessionHandoffTest` 陈旧 `AndCode` 头期望修正为当前 `MCode`；新增 `V1ChatPickerMappingTest` 5 项 | 旧全量 Windows 基线仍以既有失败披露；后续继续避免删测/降断言 |

## 5. v4 用户反馈与 Orca 清理风险更新（2026-12-20，详见 14）

| 风险/项 | 本轮证据与变化 | 剩余缓解/门槛 |
| --- | --- | --- |
| R-17 Bot 默认完全访问 | Bot 对话/群聊/Bot 计划默认自动允许工具权限（ONCE），Bot 编辑页明确显示「默认权限 / 完全访问」；单计划显式拒绝仍生效；Agent 主动提问不伪造回答；全量既有 ChatViewModel/群聊/调度测试通过 | 真实凭据环境继续观察工具执行、日志脱敏与提示注入风险；Bot 默认权限与单计划覆盖的设备级回归随真实凭据矩阵补充 |
| R-07/R-13 数据保留与 UI 回归 | 真实设备 `emulator-5554` 仅 `adb install -r` 最终 APK（设备 APK 哈希一致），Bot 1/2、群聊 `ql`、会话/设置/runtime 清单保留、不重弹 Onboarding；隔离 AVD 验证 10 项反馈、OpenCode 1.19.6 安装、Shell 17/17 与 App 冒烟 1/1；模块边界 19 PASS；全量 app 75 项既有 Windows 宿主失败无新增 | 真实凭据三 Agent E2E、跨 Runtime 真实发送、真实多 Bot 有凭据回合、ARM64/多 Android 矩阵、Linux CI 归因继续 |
| Orca 清理残余 | 独立二次审计 PASS WITH NOTES，`runtime:api`/`:runtime:orca`、双 Runtime 模型/依赖/文档/R1 验收项已移除；两处 P3（ADR-0001 链接、SecretRedactor 显式测试）已修复；仅保留通用 AccountModels（当前无产品直接消费者，已披露）与设计参考定位 | 不得重新引入 Orca Runtime 依赖；如需改变 Runtime 路线须新 ADR 与用户确认 |

## 6. v5 用户反馈与动效风险更新（2026-12-20，详见 15）

| 风险/项 | 本轮证据与变化 | 剩余缓解/门槛 |
| --- | --- | --- |
| R-07 手机工作区授权与旧会话迁移 | 本地运行时未获「所有文件访问权限」时不再静默把新会话/文件写入 `/workspace`：首页提示、新建对话/Bot 权限门控、授权后自动重启运行时继续待执行动作；`normalizeGuestCwd(requireDeviceStorage=true)` 显式报错；隔离 AVD 全新安装授权流程、Download 会话与真实 `adb install -r` 前后清单一致已验证 | 真实用户模拟器 `emulator-5554` 保持未授权原状（仅最终 `install -r`），用户首次需在首页点「授予权限」一次；历史旧会话（原 `/workspace` 目录）不做破坏性迁移，仅新会话使用 Download |
| R-13 群聊滚动/跟进与真实模型行为 | 群聊改用智能底部跟随，隔离 AVD 真实历史消息副本实测可上下滚动；提示词向模型暴露精确成员名单并禁止编造名字，单测覆盖初始/跟进名单，既有 `@` 精确路由与跟进轮次测试全绿；用户旧数据中成员 1 生成 `@代码开发人` 的根因（不知道真实成员名）已消除 | 隔离 AVD 无 provider 凭据，真实模型「成员 1 精确 @成员 2 → 成员 2 自动回复」端到端回合仍需在真实账号环境复测；模型偶发不遵循名单时仍会无跟进，属模型服从性风险 |
| R-13/R-18 UI 过滤与动效性能 | `ownedSessionIds` 覆盖当前成员映射与历史消息 sessionId；侧边栏/搜索/Inbox 排除 Bot 与群聊内部会话，用户真实数据副本与真实设备侧边栏仅显示普通会话；动效改用 `graphicsLayer` 弹簧缩放/低开销颜色过渡/Tab 轻滑淡入与抽屉弹簧，不在流式消息长列表逐项动画；同条件冷启动中位 2851 ms 处于 v4 基线 2838–2865 ms 区间，空闲 PSS 138,879 KB（较基线中位约 +0.8%），模块/定向/既有测试与 Shell 17/17、App 冒烟 1/1 通过 | 未做高刷新率真机逐帧 jank 仪器化采集；后续若增加更复杂动效需继续以 `graphicsLayer`/稳定 key 约束并复测启动/内存/帧率；全量 app 既有 75 项 Windows 宿主失败继续在 Linux CI 归因 |
