# 06 · 技术风险清单（v1.0）

> 评分：概率/影响 高/中/低；风险状态随阶段更新。证据列区分“已实测”“源码/文档核实”“推断/未验证”。  
> 最高优先级风险与路线门槛见 [ADR-0002](adr/0002-runtime-strategy.md) 与 [07-roadmap-and-task-board.md](07-roadmap-and-task-board.md)。

## 1. 风险总表

| ID | 风险 | 证据与影响 | 概率 | 影响 | 缓解措施 | 触发/阶段 |
| --- | --- | --- | --- | --- | --- | --- |
| R-01 | **Orca 冷启动过慢，首轮对话体验不可接受** | 已实测（API 37 x86_64 模拟器）：`orca-ide serve` 到就绪约 20–21 秒；2026-12-20 攻坚轮同一 POC 负载下复测约 **30.0 秒**（03:16:31→03:17:01 UTC）。期间须经历 CLI→orcad→daemon→PTY 自检。手机端若发消息后干等 20–30 秒，会显著劣于 v0.1.6 原生 Runtime | 高 | 高 | 首页立即渲染并显示真实启动阶段；应用前台预热（安装且资源允许时）；支持温启动/保持服务策略；优化启动参数与 preflight（R1 逐项 profile）；R1 设置冷/温启动门槛；若仍不达标则触发 ADR-0002 回退原生 Runtime 为新会话默认 | R1 / M1；门槛未过即回退 |
| R-02 | **Orca 空闲内存占用高，低内存设备 OOM / LMK** | 已实测：就绪空闲、无任何 Agent 回合时 4 个进程 RSS 合计 575,648 KB（约 562 MiB）；后续采样用 app UID 读取 `smaps_rollup` 得到前三进程 PSS 合计约 **525 MB**（CLI 77,719 + orcad 396,785 + daemon 50,685 KB，终端 host 584 KB 未计入）。2026-12-20 攻坚轮复测（应用私有 PRoot，Orca 1.4.315）：RSS 约 617,852 KB（≈603 MiB），PSS 79,931 + 396,941 + 53,043 = **529,915 KB（≈517.5 MiB，终端 host 未计入）**。已超过 R1 建议预算 ≤350 MB。Android 8 时代 4 GB 设备或后台多应用场景风险高 | 高 | 高 | R1 在参考 ARM64 真机测 `dumpsys meminfo` PSS、前后台、运行 Agent 时峰值；空闲自动停止并释放服务；按设备内存/低内存回调降级；设置中显示占用并允许切原生 Runtime；只有达到 R1 预算的设备才默认启用 Orca（或全部默认原生，Orca 作为可选）；M1 迭代 1 已取得模拟器 PSS 负向证据；R1 仍待真机复核与最终决策 |
| R-03 | **Android 生命周期/PRoot 进程语义导致保活失败、孤儿进程或任务重复** | 推断+部分实测：R0 中终端守护/PTY host 在 PRoot 内正常；但 Orca 的监督器、信号、`process.kill(-pgid)`、systemd cgroup 假设面向普通 Linux；Android 后台网络 EPERM、FGS 限制、OEM 清理会中断回合；PRoot 下 `--kill-on-exit` 对孙进程不足（MCode 现有文档已记录） | 高 | 高 | 统一 `RuntimeLifecycleCoordinator` 管理租约/WakeLock/FGS；启动时检查陈旧锁/端口/残留并清理；杀进程/重启/升级中断专项测试；Orca 崩溃后保留会话并明确“被系统中断”，不重放已执行工具；禁用依赖 systemd 的选项；按 Android 版本/Flavor 审核 FGS 类型 | R1 / M1–M2 |
| R-04 | **Orca 在 PRoot 中运行真实 Agent（OpenCode/Codex/Antigravity）不稳定或配置冲突** | 未验证：R0 仅启动服务端与 PTY 自检，未在 Orca 管理的会话里启动真实 Agent、完成 OAuth、运行工具/MCP/审批。2026-12-20 攻坚轮真实服务端可达且 `agentSession.agents` 返回 13 个注册 Agent（MCode 过滤为 CODEX/OPENCODE/ANTIGRAVITY），但 POC rootfs 无 Agent 本体/真实凭据，三 Agent E2E 与 MCode MCP 桥仍未执行。Orca 会注入自身环境、Agent hooks、配置与 `orca-provider-exec`；可能覆盖 MCode 的 `auth.json`、MCP 配置（含 `present`/设置/日程桥）、PATH、HOME、工作目录与外部存储绑定 | 高 | 高 | R1 对 3 个 Agent 逐一跑通登录/模型/流式/工具/审批/取消/重启/附件/MCP；验证 MCode 的 `present`/设置/日程桥在 Orca 会话中可用；明确 rootfs 与 Agent home 由谁写入；冲突项通过适配器/配置隔离解决；不可解决则回退原生 Runtime | R1 门槛（G3） |
| R-05 | **Orca RPC/E2EE 协议复杂且上游快速演进，Kotlin 客户端维护成本高** | 源码核实：协议为自定义 WebSocket 信封 + subscribe 流 + 二进制帧 + pairing/E2EE（legacy/v2 XSalsa20/AES-GCM）；方法数百；研究期间源码 `3fce57ab` 与发布 `v1.4.315` 标识已不同（`1.4.214` vs `orcad 0.1.0+976371d86273`）。M1 迭代 1 落地 `:runtime:orca` 直连 v2 子集（28 项 JVM）；2026-12-20 攻坚轮补齐 AES-256-GCM、自动重连+订阅重放、二进制帧收发、v2 auth `clientCapabilities` 声明与产品适配器（`AgentRuntimePort`/`AccountCenterPort`/`RuntimeSupervisorPort`/`RuntimeGateway` 组合），JVM 59 项通过，并在真实 1.4.315 服务端 loopback 上实测 AES-GCM、能力认证、health/agents/accounts 与网关注册；但仍未实现 Relay、legacy/device-key、压缩帧，未在真实服务端跑自动重连/二进制终端/真实 Agent 会话 | 高 | 中–高 | 固定版本+SHA、协议金样跨语言测试、只实现经审查的最小方法子集并用能力协商处理缺失；适配器层隔离；升级必须过 R1 回归；保留上一版 slot 与原生 Runtime 回退；不跟随 `latest` 自动升级；补齐 Relay/legacy/device-key/压缩帧与真实服务端会话恢复后再关闭 R1-E | R1 / M2 起持续 |
| R-06 | **双事实源/双写导致状态分裂（MCode App Core vs Orca）** | 推断：Orca 自己也拥有会话、Bots、Accounts、Automations、Projects、Worktrees、Settings；若 MCode 同时写同名字段会造成置顶/重命名/账号/定时任务漂移。设计已定 Orca 仅作执行/账号后端、Bots 归 MCode，但实现易误用 | 中 | 高 | 按 [03-v1-architecture.md](03-v1-architecture.md) 事实源矩阵与代码评审清单；禁止双写；适配器提供权威命令；MCode 缓存只读可重建；集成测试模拟后端数据变化验证无幽灵行/冲突；Orca 独有能力（如 bot automations）不暴露绕行入口 | M1 架构测试起持续 |
| R-07 | **v1.0 升级迁移丢失/破坏现有用户数据** | 源码核实：数据分散在 87 个键的加密偏好（`SecureSettingsRepository` 约 667 行）、多个 JSON 消息/标题/草稿/快照存储、rootfs 内 Agent 状态、Schedule JSON、TurnArtifacts；`allowBackup=false` 无系统备份兜底；新 Room 引入 schema 演进 | 中 | 高 | 迁移前只读备份/版本标记；幂等导入器 + 事务 + 失败可重试/回滚；保留旧文件至少一个版本周期；旧 `sessionId`→新 ID 映射表；升级/降级仪器测试与真实旧数据夹具；置顶/排序/日程/交付/草稿逐项断言；不移动 rootfs 内路径 | M2 起；M5 发布门槛 |
| R-08 | **账号/额度数据源不稳定或口径不一，导致展示错误/误导** | 源码/文档核实：Codex 额度来自 app-server payload（字段/分组多）；Antigravity `/usage` 模型组与 `remaining_fraction`、无套餐名；OpenCode Go 需专用 key/Cookie，其他 Provider 无统一额度；Orca 各 Provider 口径、Cookie/轮询规则不同；第三方接口可能变更/限流。基线单账号无切换 | 高 | 中–高 | 采用 [ADR-0004](adr/0004-account-usage-truthfulness.md) 能力模型与空/错/过期态；绝不写死套餐/额度/重置；解析失败标错误保留旧时间戳；契约测试固定真实样例与错误样例；节流刷新、可见才轮询；R1 核对 Orca accounts 字段与 Cookie/权限安全 | M2 / 发布前真账号测试 |
| R-09 | **凭据/配对令牌泄漏或本地服务被越权访问** | 源码/实测：Orca 启动日志包含 `orca://pair?...`（含 deviceToken、公钥）；Orca 日志自述凭据用同目录密钥封存（非 Android Keystore 硬件保护）；rootfs 内 Agent token 明文文件（现有架构同样如此）；本地服务若绑定 0.0.0.0 或 token 进日志会扩大影响。M1 迭代 1 已通过 `SecretRedactor` 单测且 `OrcaR1LiveClientTest` 9 条客户端日志不含 pairing URL/deviceToken（08 §6.4）；但 pairing token 的 Keystore 存储、启动日志脱敏与全链路审计仍未完成 | 中 | 高 | 仅 `127.0.0.1`、禁用 `--allow-public`/Relay；pairing token 存 Keystore、日志/诊断/崩溃严格脱敏（过滤 `orca://pair` 与 token 字段）；RPC 方法白名单（默认只读/基础集合已在客户端本地强制）；`allowBackup=false` 与私有目录权限；应用切后台/退出停止服务策略；安全测试扫描日志/备份/Intent 导出组件；评估限制 UI 文件浏览访问 rootfs 凭据目录 | R1 / M2–M5 |
| R-10 | **隐私/外联与 F-Droid/商店合规风险（Orca 遥测、自动下载、预编译二进制）** | 已实测：启动日志出现 `[orcad-telemetry]` 结构化事件与 `agent-state-rules download failed`（明显启动期外联尝试）；Orca 包内含 Node、ripgrep、native 二进制与 mobile-web 资源；MCode 隐私声明称无后端收集提示词/凭据；F-Droid 禁 GMS/跟踪；`play` flavor 限制权限 | 中 | 高 | R1 用抓包/日志审计 Orca 所有网络调用与配置开关，默认关闭非必要外联/遥测并在隐私文档如实说明；不把 Orca Cloud/Relay 设为依赖；新第三方组件汇总许可证并纳入 `THIRD_PARTY_*` 与法务合规测试；F-Droid 构建不引入 Firebase/GMS；确认按需下载可执行包的发布政策与可复现性；产品文案不得声称“绝不联网”而实际有遥测 | R1 + M5 发布门槛 |
| R-11 | **许可证/商标合规** | 源码核实：Orca 为 MIT（Lovecast Inc.），包内含 Node（MIT 等）、node-pty（MIT）、ripgrep（MIT/Unlicense 等）、@parcel/watcher、mobile-web 资源等各自许可；MCode 为 AndCode MIT 衍生；直接打包第三方二进制需保留 notices，不得用 Orca 商标冒充 | 低–中 | 中–高 | 固定版本时生成依赖/许可证清单并人工复核；保留包内 LICENSE 与 NODE-LICENSE 等文件，更新 `THIRD_PARTY_NOTICES.md`/`THIRD_PARTY_LICENSES/`/法律页；不使用 Orca 名称/Logo 作为产品标识；发布前法务/合规单测 | R1 后、M5 发布门槛 |
| R-12 | **Bots 后台执行在 Android 上不可靠，用户预期落空** | 推断+现有经验：Android 精确闹钟需权限、Doze/OEM 会延迟或杀 FGS、开机重排与通知权限受限；Bot 回合可能等待审批数小时；长时运行耗电/额度；现有 Schedule 已有重试/看门狗/跳过记录，但 Bot 需要会话/通知闭环 | 中 | 中–高 | 复用并强化现有 Alarm+FGS+租约+看门狗；记录真实跳过/延迟/失败原因并在 UI 呈现；通知权限与电池优化引导；Bot 运行单并发/超时/审批等待策略可配置；明确文档不承诺“永不准时”；真机矩阵覆盖 Android 8/10/12/14/16 与 OEM | M4 / M5 |
| R-13 | **UI 2.0 重构造成现有功能退化或性能下降** | 迭代 2 已以正式 `MCodeV1App` 替换旧 `AndCodeApp`/预览壳层并删除 149 个旧 UI/测试文件；v2 已落地新 8 步 Onboarding（真实 OpenCode 安装/完成/重启恢复/设置向导重入实测）、渐进式 Composer/统一模型选择、一屏 2×5 More、侧边栏项目筛选/置顶/手动排序与拖拽/重命名/批量删除归档/消息搜索、旧版设置（语音/TTS/唤醒词、ADB、Android 控制/浏览器/悬浮待办、诊断、GitHub、模型可见性、项目 actions）与 Archive/Inbox/消息全文搜索新 UI 路由、Bot 多实例持久化/隔离/调度修复（11、08 §8）。但真实凭据认证/对话闭环（OpenCode/Codex/Antigravity）未测；多项设备能力（实机 ADB/无障碍/悬浮窗/唤醒词/GitHub 完整登录）与多会话侧边栏交互仅编译/单测/空态 UI；Chat 语音输入按钮未接线；旧版完整迁移矩阵未逐项签核；仅 x86_64 API 37 模拟器验证；Windows 全量单测仍有 76 项既有基线失败 | 中 | 高 | 迁移矩阵逐项对照与功能所有者验收；先建立 Linux CI 净基线；新 UI 截图/无障碍/性能与真机矩阵测试；继续用真实凭据与真机回归补齐未验证项，禁止未验证宣称完成；保留旧底层业务测试 | M1–M5 持续 |
| R-14 | **Orca 升级快、范围蔓延或 UI 范围膨胀导致 v1.0 延期** | 源码核实：Orca 主干研究期间版本从 1.4.214 到 release 1.4.315，仓库巨大；MCode 需求同时包含 UI 全重构、Bots、账号中心、Runtime 重构、Worktree 等；若同时追 Orca 全功能/Bot 连接器/Relay/桌面能力会失控 | 高 | 高 | 严格范围表（迁移矩阵第 9 节）；版本锁定，不追 latest；里程碑门控（R1 失败即切换更小路线）；并行工作流但接口先行；每个阶段只交付可运行版本；对外需求变更走 ADR/任务清单 | 全程（PM/架构） |
| R-15 | **存储/下载/升级成本与失败处理** | 实测：Orca 压缩 67 MB、解包 178 MB；MCode rootfs 约 98 MB（x64 PoC 解包）仍需叠加 Agent 本体（Codex 约 315 MB、Antigravity 约 300+ MB、OpenCode 等）与快照/工作区；下载失败、空间不足、更新中断在手机常见 | 中 | 中 | 安装前显示真实容量并检查余量；流式/断点下载（若现有能力支持）、SHA 校验、暂存原子切换、回滚、清理缓存；存储占用明细与清理入口；不把大型 payload 塞 APK；低存储阻止安装并说明；R1 测最终总占用与增量更新大小 | R1 / M2 |
| R-16 | **无障碍/国际化/折叠屏/深浅色回归** | 推断：全面重写后易遗漏 TalkBack、200% 字号、RTL、折叠屏/平板、深色对比度；现有中/日/英等多语言资源需要新 key 完整翻译；倒计时/百分比格式本地化 | 中 | 中 | 设计 Token 与组件自带无障碍属性；每页浅/深/大字号预览与仪器测试；多语言 key lint/缺失回退；倒计时用 locale 格式；在 M3/M5 设专门验收清单与真机检查 | M3 / M5 |
| R-17 | **Bots 记忆/上下文产生安全或额度风险** | 推断：`MEMORY.md` 会被注入每个 Bot 会话，若被恶意仓库内容/提示注入写入指令、密钥或超大内容，会持续影响后续会话并增加 token 消耗；用户可能误以为记忆私有 | 低–中 | 中–高 | 记忆仅本地存储但会发给模型（UI 明示）；限制单条/总大小，写入需显式工具/用户编辑或可审阅版本；版本历史/一键回滚；不在记忆中保存 secret 的提示与过滤；从不可信文件内容到记忆的写入提示确认；Bot 默认权限模式不自动升级 | M4 |

## 2. 风险门槛映射（R1 与发布）

| 门槛 | 覆盖风险 | 通过条件（R1 建议预算，数值可校准但不可取消） |
| --- | --- | --- |
| G1 启动与可用性 | R-01、R-15 | ARM64 参考真机：冷启动到就绪 p50 有明显记录并达标（建议 ≤8 s；若 8–12 s 需证明温启动/预热可覆盖 90% 使用；>12 s 默认不采用 Orca 作主 Runtime）；安装/更新/回滚/卸载无残留且空间提示准确 |
| G2 资源与功耗 | R-02、R-03 | 就绪空闲 Orca 进程组 PSS 建议 ≤350 MB；前台活跃回合/后台 10 分钟/Doze/杀进程恢复通过；空闲无 WakeLock，电量/温升在预算内；低内存不触发 LMK 丢任务（或可自动降级） |
| G3 真实 Agent 端到端 | R-04、R-08 | OpenCode、Codex、Antigravity 在 Orca 会话中各完成：登录/模型/真实流式回合/工具/审批/取消/重启恢复/附件；MCode `present` 交付与设置/日程桥至少 `present` 可用；三平台真实账号/额度读取符合预期 |
| G4 客户端与协议 | R-05、R-06、R-09 | Kotlin 客户端完成真实配对/E2EE、订阅重连、二进制/终端（如启用）与会话恢复；协议金样测试通过；日志无 token/pairing URL；重命名/置顶等无双重写入冲突。（**当前未关闭**：2026-12-20 攻坚轮已补齐 direct/pairing token/E2EE v2 + AES-256-GCM、自动重连+订阅重放、二进制帧收发、v2 auth 能力声明与产品适配器（09/10）；仍缺 Relay、legacy/device-key、压缩帧、真实服务端上的自动重连与二进制终端/真实 Agent 会话恢复） |
| G5 合规与安全 | R-09、R-10、R-11 | 外联/遥测审计完成并默认最小化；隐私/第三方声明/许可证聚合通过合规测试；Orca 不以产品品牌出现；本地服务仅回环且权限/方法白名单生效 |
| 发布门槛 | 全部 + R-07、R-12、R-13、R-16、R-17 | 迁移/回滚仪器测试通过；Linux CI 净基线测试全绿；真机/Android 版本矩阵核心场景通过；性能/内存/功耗无回退；全功能真实可用（无占位/模拟数据） |

## 3. 已关闭/已澄清项

| 项 | 结论 | 证据 |
| --- | --- | --- |
| Orca 是否必须 Electron/桌面环境才能无头运行 | 否；官方独立服务端包可无窗口启动 | 文档 02、R0 实测 |
| Orca 是否可在 Alpine/musl 直接运行官方服务端包 | 否（官方 server-only 发布仅 glibc slot，内置 Node 依赖 glibc）；需 Debian Bookworm/glibc≥2.28 | `pack-orcad-server-artifact.mjs`、ELF/strings 检查 |
| Shell/`/data/local/tmp` 能否作为 Orca 数据根 | 否；Unix Socket listen `EACCES`；必须应用私有目录/应用域 | R0 实测 |
| Orca 是否可复用其移动端 UI 作为 MCode 前端 | 不采用；RN/Expo + 下载式 Web UI，不符合 Kotlin/Compose 目标 | 源码/包结构核实 |
| MCode 是否已有 Bots/多账号/Worktree 管理 | 否；Bots 完全缺失，账号单账号，无 Worktree 管理 | 源码检索与文件审查 |

## 4. v3 用户反馈整改风险更新（2026-12-20，详见 13）

| 风险/项 | 本轮证据与变化 | 剩余缓解/门槛 |
| --- | --- | --- |
| R-13 UI 重构退化 | v3 完成 6 步 Onboarding 与旧键迁移、附件专用加号/Composer 状态机、事务模型选择与跨 Runtime 连续性、持久化 Shell、多 Bot 群聊、一屏 More 视觉重做、单色 Design System 与官方品牌统一；定向 415 项单测 + 23 边界 + 17 Shell 仪器 + 1 App 冒烟全绿；修复真实模拟器发现的 `selectShellTab` 陈旧捕获 bug（从 Bots/More 点 Home 不切换且误退出 Home 聊天） | 旧 app Windows 全量基线 76 项失败仍未清理；ARM64 真机/多 Android 版本矩阵未跑；旧非核心设置能力逐项设备签核继续；禁止用未验证宣称通过 |
| 模型切换/跨 Runtime 交接 | 同 Runtime 原子应用与失败回滚、跨 Runtime 会话/草稿/附件/标题/目录交接与首次发送后旧会话清理均有控制器/ChatViewModel 测试；真实设备验证 Codex 预览不切换、取消不改配置；测试 AVD 验证同 Runtime 确认不新建会话 | 真实凭据下跨 Runtime 首次发送与旧会话物理删除需在用户账号环境验证；运行中切换已按模型拒绝且不动任务 |
| 多 Bot 群聊执行与审批 | 持久化/损坏恢复/成员清理/顺序并行/@/广播/轮次上限/超时/取消/重试/重启中断恢复有 59 项单测与真实 UI 创建/壳内切换验证；`RuntimeBotGroupTurnExecutor` 按 Bot 当前 Agent 匹配 Runtime 并支持 auto-accept `ONCE` | 测试 AVD 无真实凭据未跑真实多 Bot 回合计时；无交互式 headless 审批 UI，auto-accept 关闭时返回 `PENDING_APPROVAL` 可重试；需在真实账号环境补测并观察通知/耗电 |
| 品牌资产许可/商标 | 官方资产来源/哈希/许可记录在 12，OpenCode MIT 全文与 THIRD_PARTY_NOTICES/TRADEMARKS/legal 资源同步，LegalDisclosureComplianceTest 16 项通过；三 Agent 官方品牌在真实设备模型选择器已验证 | OpenAI Codex Blossom 组合/裁剪与 Antigravity 官方彩色 PNG 无开放许可，发布前需品牌/法务复核；若权利方要求调整按文档入口处理 |
| R-07 升级迁移与真实设备数据保护 | 最终在保留用户真实数据的 `emulator-5554` 上仅执行 `adb install -r`，安装前后 `files/artifacts`、`files/bots`（测试 Bot）、`files/catalog-cache`、`files/runtime`、`shared_prefs`/凭据文件清单保持一致；Onboarding 不重弹、侧边栏真实会话保留、模型选择器真实账号/三运行时目录可读；隔离测试 AVD 承担所有 fresh/connected 测试 | 继续禁止在真实用户模拟器运行 connected/清数据测试；旧版完整迁移矩阵逐项设备签核与真实凭据跨 Agent 发送仍待用户环境 |
| 品牌/测试基础设施 | `V1ShellScreenTest` 修正 Espresso 返回键对 API 37 系统对话框窗口焦点的脆弱依赖（改用 Activity `onBackPressedDispatcher`，保持真实返回断言）；`SessionHandoffTest` 陈旧 `AndCode` 头期望修正为当前 `MCode`；新增 `V1ChatPickerMappingTest` 5 项 | 旧全量 Windows 基线仍以既有失败披露；后续继续避免删测/降断言 |
