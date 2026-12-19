# 02 · Orca / AndCode 上游研究与 R0 可行性验证

> 结论先行：**Orca Headless Server 在 Android PRoot 内“能启动并对外提供本地 WebSocket RPC”已从推断变为实测**；但“能作为 MCode v1.0 主 Runtime”仍受冷启动、内存占用、真实 Agent 会话与 Android 生命周期四类门槛约束，必须通过 R1 后再最终采用。  
> 研究版本：Orca 源码 `3fce57ab`（`package.json` 版本 1.4.214，2026-12-19）；实测发布物 `v1.4.315`（`orca-server-linux-x64/arm64`，2026-12-19 发布）。上游主干移动很快，因此结论绑定到明确版本与内容哈希，不绑定 “latest”。

## 1. 研究范围与方法

- 完整克隆并检索三个仓库：
  - 本地 MCode：`CN-Movn/develop/v1.0` @ `fea57f8`（v0.1.6）。
  - AndCode 上游：`e3c2f9c`（2026-12-20，depth-1 master），用于确认文档漂移与继承关系。
  - Orca 上游：`stablyai/orca` @ `3fce57ab`，重点阅读 `README.md`、`package.json`、`docs/site/content/docs/{remote-servers,mobile,bots/*,agents/*,ways-to-run}.mdx`、`src/main/orcad/**`、`src/main/runtime/rpc/**`、`src/main/daemon/**`、`src/main/{codex-accounts,rate-limits,bots,codex,sqlite}/**`、`src/shared/remote-runtime/**`、`config/scripts/orcad-distribution/**`，以及 `mobile/` 入口、依赖、`rpc-foundation/` 与 `src/{transport,accounts,bots,home}` 关键文件。
- 下载并校验 Orca 官方 Release 的 Linux ARM64/x64 独立服务端包，检查包内实际文件、ELF 架构/依赖、启动脚本、随包许可证与运行拓扑。
- 在 Android API 37 x86_64 模拟器上使用 **MCode 同源的 Termux PRoot 5.1.107.105 与固定版本 Debian Bookworm OCI rootfs** 实际运行 Orca x64 服务端，采集就绪 JSON、健康状态、进程与内存数据。完整测试记录见 [08-test-and-verification-report.md](08-test-and-verification-report.md)。

## 2. AndCode 上游审查要点

- AndCode 是 MCode 的直接上游（MIT，`Copyright (c) 2026 AndCode contributors`）。MCode 保留了大量包名/命名空间 `com.yugahashimoto.andcode` 与历史模块。
- 抓取时 AndCode `master` 已到 `e3c2f9c`，更新于 MCode 基线之后；MCode 并非简单落后，它有自己的功能（侧边栏项目筛选/置顶/手动拖拽排序、每轮交付卡片与文件快照等）与品牌/包名/flavor 配置。
- 上游文档同样存在滞后（例如 `docs/ACP.md` 的下一步计划已被 MCode 本地代码超越），因此 v1.0 迁移以 **MCode 源码 + 本审查** 为基线，不整包合并 AndCode。
- 对 v1 的启示：AndCode 的本地 PRoot/多 Agent 适配与 Android 权限处理是成熟资产；Orca 的能力密度更高但平台假设完全不同（桌面/服务器 Linux）。正确路线是“保留 MCode 的 Android 根基，按端口吸收 Orca 能力”，而不是把 MCode 改成 Orca 客户端。

## 3. Orca 技术架构研究

### 3.1 仓库与运行形态

- Orca 是大型 TypeScript monorepo（GitHub 检出约 4.9 万文件），包含 Electron 桌面应用、CLI、Headless Server（`orcad`）、后台终端守护进程、以及独立的 Expo/React Native 移动端（`mobile/`，版本 `0.0.1`，依赖 `expo ~58`、React Native `0.88`、WebView、xterm 等）。
- **Orca Mobile 不是可直接并入 MCode 的组件**：
  - 它是 React Native/Expo 应用，不是 Kotlin/Compose；
  - 它把由桌面/服务端下发的 Web UI bundle（`out/mobile-web`，包内约 10.5 MB 资源）作为会话页面主体，依赖宿主提供 UI 资源与版本协商；
  - 它面向“配对一个 Orca 主机（桌面或服务器）”的伴侣场景。
  - 因此本方案仅复用其 **协议/后端能力与产品语义**，不复用移动端 UI 代码；这也符合用户“前端继续 Kotlin + Jetpack Compose 全面重构”的要求。
- Orca 的 MIT 许可证（`Copyright (c) 2026 Lovecast Inc.`）允许复用与再分发，但必须保留版权/许可声明；产品界面与文档不得把 MCode 冒充为 Orca 官方产品，也不应直接沿用 Orca 品牌资产。

### 3.2 Headless Server（`orcad`）与发布物

从 `config/scripts/orcad-distribution/**` 与 Release 资产检查得到：

| 项目 | 事实 |
| --- | --- |
| 发布资产 | `orca-server-linux-x64.tar.gz`、`orca-server-linux-arm64.tar.gz`（约 67 MB 压缩）；配套 `orca-server-sha256sums.txt` |
| 实际校验 | x64 包 SHA-256 `6e6e4cb3...4397cb91a`、ARM64 包 `ab2ded7d...e544e70`，均与官方 sums 文件一致 |
| 解包体积 | x64 解包后约 **178 MB**（Node 运行时约 127 MB、`orcad-server.js` 25 MB、CLI 4.7 MB、ripgrep、worker、native 模块、`out/mobile-web` 10.5 MB 等）；ARM64 结构相同 |
| 内置运行时 | 固定 **Node 24.22.3**（`NODE_RUNTIME_PIN`，N-API 10；实测 readiness 报 `nodeAbi: 137`、`nodeVersion: 24.22.3`）；x64/arm64 Node 二进制最大依赖 **glibc 2.28**，解释器 `ld-linux-*.so.1` |
| 发布目标 | `pack-orcad-server-artifact.mjs` 明确只发布 glibc 服务端包（`linux-x64-glibc`、`linux-arm64-glibc`）；无 musl 服务端包。文档要求 glibc ≥ 2.28（Debian 10+/Ubuntu 20.04+） |
| 包内本地组件 | `node-pty`（`pty.node` + 同目录 `journal-file-lock`）、`@parcel/watcher`（`watcher.node`）、`bin/orca-provider-exec`、`bin/orca-terminal-host`、静态 `rg`、多份 worker 入口 JS；全部为对应架构 ELF |
| 启动入口 | `bin/orca-ide` shell 脚本 → 包内 Node → `orcad/out/cli/index.js`；`orca-ide serve` 默认选择 `orcad`，打印一行就绪 JSON（`type: "orca_server_ready"`） |
| 默认绑定 | `--bind` 默认 `127.0.0.1`；不传 `--allow-public` 时仅接受 localhost/LAN/Tailscale；`--port 0` 可自选端口；`--no-pairing` 可禁用初始配对链接 |
| 无窗口依赖 | 独立服务端不需要 GTK/X11/Xvfb 或 Electron；`orcad` 不导入 `electron`（构建期有静态校验） |
| 入口环境 | `ORCA_USER_DATA_PATH` 可指定私有持久化数据目录；未设置时使用默认 home 下 `.orca` 类路径；数据目录需支持 Unix Socket 与 SQLite 共享内存 |

**对 MCode 的直接含义**：

- MCode 现有主 rootfs 是 Alpine（musl），**不能直接运行官方 `orca-server-*-glibc`**；但 MCode 已为 Antigravity 维护一个 Debian Bookworm rootfs（glibc 2.36），满足 ≥2.28。Orca 服务端应安装在 Debian rootfs 或合并后的统一 glibc rootfs 中，而不是 Alpine。
- 包体积和解包体积均显著：下载 67 MB、常驻磁盘 178 MB + rootfs + Agent 本体（Codex 约 315 MB、Antigravity 约 300+ MB、OpenCode 另计）。按需下载、校验、展示容量、失败回滚和卸载清理必须延续 MCode 现有运行时管理标准。
- 包内已有自己的 CLI/守护进程/worker/native 二进制，升级不是替换一个可执行文件，而是整套 slot 的校验与切换。

### 3.3 进程拓扑与生命周期（实测）

在 MCode 同源 PRoot 中 `orca-ide serve` 就绪后的实际进程（`ps -A -o PID,RSS,NAME,ARGS`）：

| 进程 | 作用 | 实测 RSS |
| --- | --- | --- |
| `node .../orcad/out/cli/index.js serve ...` | CLI 监督/启动器 | 105,600 KB |
| `node .../orcad/orcad-server.js --bind 127.0.0.1 ...` | 主 RPC 服务端（`orcad`） | 389,732 KB |
| `node --max-semi-space-size=4 .../daemon-entry.js --socket ...` | 终端守护进程（PTY 会话、重连存活） | 79,732 KB |
| `orca-terminal-host --listen .../pty-host-v2.sock ...` | 原生终端 host（PTY 生命周期） | 584 KB |
| **合计** | 仅空闲启动完成，尚未运行 Agent 回合 | **575,648 KB（约 562 MiB，RSS 直接相加、未去重共享页，PSS 未取得）** |

- 终端守护进程自检：`state: "live"`、`ownsFreshSessions: true`、`protocolVersion: 75`、`selfTest: {ok: true, coverage: "pty-spawn", verdict: "healthy", durationMs: 377/524}`（两次运行）。
- 启动阶段还出现 `agent-state-rules download failed: fetch failed`（PoC rootfs 未带 CA 证书与/或网络访问失败），说明服务端启动会尝试外部状态规则下载；`[orcad-telemetry]` 为本地结构化日志事件名，但 v1 采用前必须审计其上报路径并默认禁用非必要外联（见风险 R-10）。
- 管理端（WSL/SSH/受监督 `serve`）存在空闲退出机制：`ORCAD_IDLE_TIMEOUT_ENV` 可把空闲退出缩短到 1–15 分钟，默认 15 分钟；WSL 5 分钟。Android 上不能依赖桌面更新监督器，需要 MCode 自己管理生命周期与空闲停止。
- Orca 的终端杀进程/进程组/守护重启逻辑假设 POSIX 语义与部分 Linux 特性（systemd cgroup/scope 的进程/内存上限默认关闭或不可用）；在 PRoot 嵌套下需要专项验证孤儿进程、SIGKILL/SIGTERM、`process.kill(-pgid)` 与重启恢复。

### 3.4 RPC 协议与认证（源码级）

Orca 服务端提供的是 **自定义 WebSocket JSON-RPC 风格协议**，不是标准 JSON-RPC 2.0，也不是 REST/SSE：

- 请求：`{ "id": "<string>", "method": "<method>", "params": ... }`（可选执行主机、能力证据等信封字段）。
- 响应：`{ "id", "ok": true, "result", "_meta": { "runtimeId" } }` 或 `{ "id", "ok": false, "error": { "code", "message", "data?" }, "_meta" }`；另有 `_keepalive` 帧。
- 流式事件：通过订阅方法（如 `agentSession.subscribe` / `nativeChat.subscribe` / `accounts.subscribe` / `session.tabs.subscribe` / `notifications.subscribe` / `terminal.subscribe`）建立订阅，服务端发送 snapshot/增量事件，客户端以对应 `*.unsubscribe` 停止；终端等大数据还有二进制通道与独立帧协议。
- 配对与认证：
  - 启动打印 `orca://pair?code=...`，其中 code 是 Base64URL 编码的 JSON，包含 `v: 2`、`endpoint`、`deviceToken`、`publicKeyB64`、`pairedDeviceId`、`scope`（`runtime` 或 `mobile`）与宿主描述信息；
  - 直连/配对连接在 WebSocket 之上有设备密钥与 E2EE 帧协商（源码含 legacy 与 v2 XSalsa20-Poly1305/AES-256-GCM 策略）；`scope: mobile` 只能调用 `MOBILE_RPC_METHOD_ROUTES` 白名单（路由表同时定义移动端允许的方法），`scope: runtime` 能力更大；
  - Relay、Orca Cloud 登录与跨机中继是可选路径；**本地回环直连不需要 Orca 账号或 Orca Cloud**，但 Bots 的 Slack/GitHub/Linear 等连接器需要 Orca Cloud/服务端登录。
- 方法面极大：移动白名单已包含 agent session、native chat、文件、Git/GitHub/GitLab、终端、Bots、Automations、Accounts、MCP、Skills、Projects、Worktrees 等数百个方法，且随上游快速演进。Kotlin 客户端不可能一次覆盖全部方法；必须按 MCode 功能切片生成/手写最小强类型子集，并做协议版本协商与“不支持能力”降级。
- 服务端 profile 数据使用 SQLite（`profile_state_authority_selected` 日志实测 `backend: sqlite`），含本轮终端/会话/Worktree/Bots 状态；`orcad` 数据目录是运行时事实源之一。

### 3.5 Agent 适配、Native Chat、账号与 Bots

- **Agent 能力**：Orca 原生结构化聊天（Native Chat）覆盖 Claude、Codex、OpenCode（含 2.x）、Antigravity 等众多 Agent；另有终端回退/终端聊天。其成熟点在于统一会话生命周期、模型/推理强度/Fast 选项、审批/提问、队列/steer、子 Agent、用量上限继续、工作树隔离等。
- **账号体系**：`accounts.list` / `accounts.subscribe` / `selectCodex` / `selectClaude` / `antigravityList` / `antigravitySelect` 等 RPC；`src/main/codex-accounts` 以隔离的 Codex home 管理多账号并支持选择与按目标选择；`src/main/rate-limits` 汇总多 Provider 用量、重置、Codex reset credits，支持自动切换（按 Provider 能力）；Antigravity 为共享单登录（源码与文档均说明保存多个账号但同一时刻只激活一个，不能并行隔离，新会话才生效）；OpenCode Go 用量文档明确需要完整 console Cookie 头，仅 `auth` Cookie 不够；不同 Provider 口径并不统一。
- **Bots**：Orca Bots 与 MCode 需求高度相似——名字/头像/职责、独立文件夹（soul/memory 为 Markdown 文件，如 `MEMORY.md`）、Home Chat、聊天、记忆编辑/忘记/历史/撤销、Automations（支持 cron/RRULE/事件）、后台运行、Needs you 审批、主动通知；通过 `bots.*` RPC 暴露，手机可调用。其连接器（Slack/GitHub/Linear/Discord、Google 等）依赖 Orca 账号/Cloud，而本地 Chat 与日程可不依赖 Orca Cloud（文档：Chat, schedules and Google work without it）。
- **Bots 的产品语义**：不只是“带提示词的聊天机器人”，而是有持久目标、记忆、自动化与工作目录的“长期同事”。MCode v1.0 的 Bots 需求与其高度一致，但 Orca Bots 深度绑定其自身 profile/Automations/连接器/Cloud 语义；v1.0 决定由 MCode App Core 自有 Bots 领域（文件化记忆、统一调度、通知、执行经 `AgentRuntimePort`），Orca Bots 仅作为设计参考，见 [ADR-0005](adr/0005-bots-local-first.md)。

## 4. 复用边界：直接复用 / 适配 / 不适用 / MCode 自研

| 能力 | 分类 | 说明 |
| --- | --- | --- |
| Orca Headless Server 进程与包（`orca-server-*` + `orcad` + CLI/daemon/PTY host） | **可直接复用（作为整体二进制包，版本锁定）** | MIT；需附带完整许可证/第三方声明；按 ABI 下载校验；只通过本地回环连接 |
| Native Chat 会话/RPC、事件订阅、权限/提问、模型/选项 | **复用并通过适配层暴露** | Kotlin 侧需实现 WebSocket 帧、E2EE 配对、订阅重连、快照/增量合并；只实现 MCode 需要的方法子集并冻结契约 |
| 账号/用量 RPC（Codex 多账号、Antigravity 列表、OpenCode Go 等） | **复用语义 + 适配筛选** | MCode 仅展示 Codex/OpenCode/Antigravity 三个 Agent 相关账号；必须按真实可用字段展示，不照搬 Orca 的全部 Provider；套餐名/额度以源返回为准 |
| Bots 数据模型/RPC/记忆/自动化 | **仅作产品与实现参考，v1.0 不采用 Orca Bots 作后端** | MCode 的 Bots 领域由 App Core 自有（[ADR-0005](adr/0005-bots-local-first.md)），执行经 `AgentRuntimePort`；避免双 Bots 事实源、Android 后台不可控与 Orca Cloud/自动化语义耦合 |
| 配置/凭据存储（Orca 自有凭据与 Agent auth） | **由 Orca 隔离管理 + MCode 审计** | Orca 密钥与凭据在应用私有目录；MCode 不复制 token；Android 侧额外用 Keystore 保存 RPC 设备令牌/pairing 信息；仍需审计日志脱敏 |
| WebSocket/E2EE/配对客户端 | **必须用 Kotlin 重写（适配）** | Orca Mobile 的 TypeScript 客户端可作参考测试向量/金样，不直接嵌入 RN 运行时 |
| 进程生命周期、端口、安装/更新/回滚、FGS/WakeLock/空闲停止、孤儿清理 | **必须适配 Android/MCode** | R1 核心验证项；不能依赖 systemd/launchd/WSL 监督器 |
| 项目/工作区路径映射 | **必须适配** | Orca 服务端看到的是 PRoot 内的 `/workspace` 与 guest 路径；Android 外部存储 `/sdcard` 受 FUSE 限制；MCode 已有工作区登记与绑定逻辑需映射为 Orca project/workspace 路径 |
| MCode 内置 guest MCP 桥（交付 `present`、设置桥、日程桥） | **必须适配保留** | Orca 启动的 Agent 是否读取同一份 `opencode.json`/Codex `config.toml`/`mcp_config.json` 或其自身注入覆盖，需在 R1 验证；否则 `present` 交付卡片、设置/日程桥会失效 |
| Orca 桌面 Electron UI、Orca Mobile RN/Web bundle | **不复用** | 与 Compose 目标冲突；仅借鉴信息架构与交互 |
| Orca Relay / Orca Cloud 账号 / Cloud 连接器 / 云端更新监督器 | **v1.0 不引入为依赖** | 本地优先原则；Bots 的 Slack/GitHub/Linear 连接器不属于 v1.0 范围；不要求用户登录 Orca 账号 |
| macOS/Windows/WSL/SSH/cloud VM/computer-use/browser sidecar 等平台模块 | **不适用** | 高平台耦合且超出 Android 本地 ADE 范围 |
| MCode 现有 Android 集成（PRoot 安装器、Alpine/Debian rootfs、设备控制、ADB、语音/唤醒词、小组件、悬浮 Todo、交付快照、定时执行服务、Flavor/Legal） | **MCode 自研保留并重新挂接** | 这是 MCode 相对 Orca 的差异资产，不能因引入 Orca 丢失 |

## 5. R0 可行性实测（阶段 0 已完成部分）

> 本节只总结结论与关键数字，环境、步骤、脱敏日志与未验证项见 [08-test-and-verification-report.md](08-test-and-verification-report.md)。

### 5.1 做了什么

1. 在 Windows 宿主准备 Android API 37 x86_64 模拟器（`Pixel_8_API37`，google_apis_playstore，8 vCPU/8 GB RAM）。
2. 从 Termux 官方仓库下载并解压与 MCode 锁文件完全同版本的 `proot 5.1.107.105` 及依赖（`libtalloc 2.5.0`、`libandroid-shmem 0.7`）；使用 MCode `DebianRootfsManifest` 固定的 Debian Bookworm x86_64 OCI 层（glibc 2.36）作为 rootfs。
3. 使用 Orca 官方 v1.4.315 `orca-server-linux-x64.tar.gz`（SHA-256 已核对），在 `run-as com.movn.mcode` 的应用私有目录中通过 PRoot 启动 `orca-ide serve --json --bind 127.0.0.1 --pairing-address 127.0.0.1 --port 6768`。
4. 采集 stdout 就绪 JSON、`/tmp/serve.log`、宿主侧 `ps` 的进程与 RSS。

### 5.2 实测结果

| 验证项 | 结果 | 判定 |
| --- | --- | --- |
| 同源 PRoot 启动 Debian Bookworm / bin/sh | 成功（`ldd` 2.36，fake root uid 0） | 通过 |
| 包内 Node 24.22.3 运行 | 成功（`node --version` → v24.22.3） | 通过 |
| 包内 CLI `orca-ide --version` / `--help` | 成功（`1.4.315`） | 通过 |
| `orca-ide serve` 完整启动 | 成功；输出 `orca_server_ready`，`boundEndpoint/advertisedEndpoint = ws://127.0.0.1:6768`，`scope: runtime`，`health.nodeVersion 24.22.3` | 通过 |
| 终端守护进程与原生 PTY | 成功；`terminalDaemon.state = live`，`ownsFreshSessions = true`，`pty-spawn` 自检 `verdict: healthy`（377 ms / 524 ms） | 通过 |
| 数据目录与 SQLite | 成功；`profile_state_authority_selected` `backend: sqlite`，数据落在应用私有目录 | 通过 |
| Unix Domain Socket 创建位置 | 在 `/data/local/tmp`（shell 域）全部 `EACCES`；在应用私有目录（`runas_app` 域）成功创建并用于 daemon/PTY/服务端 | **关键约束**：必须在应用域/私有目录运行，不能由 shell/其他域代跑 |
| 冷启动耗时 | 从进程启动到就绪 JSON 约 **20–21 秒**（首次 21.3 s；非严格 p50 基准） | **未达可用体验，需优化/门槛决策** |
| 空闲内存（4 进程 RSS 合计） | 575,648 KB（约 562 MiB）；未取得 PSS | **高风险，R1 必测 PSS 与真机** |
| 外联行为 | 日志出现 `agent-state-rules download failed: fetch failed`（PoC rootfs 无 CA 证书）；`relay offline` | 需在 R1/安全审计中确认并默认禁用非必要外联 |
| 真实 Agent 对话、Kotlin RPC 客户端、ARM64 真机 | 未在本轮执行 | R1 门槛，未验证 |

### 5.3 技术判断

1. **可行性成立的部分**：Orca 独立服务端不是必须依赖 Electron/桌面/X11 的程序；其官方 glibc 包内的 Node、native PTY、watcher、终端 host、SQLite 状态与 WebSocket 服务在 Android PRoot（Debian Bookworm rootfs、应用私有目录）中可以启动并完成终端 PTY 自检。MCode 已自带 Debian rootfs 管理经验，集成路径清晰。
2. **仍未回答的问题**：21 秒冷启动与约 562 MiB 空闲 RSS 是否能在真机/优化后达到可接受水平；Orca 服务端在 PRoot 内启动真实 OpenCode/Codex/Antigravity 并完成登录、流式对话、权限、附件、MCP、取消与恢复是否稳定；Kotlin 客户端实现 E2EE/RPC 子集的成本与兼容维护成本。
3. **因此不直接宣布“Orca Server 成为唯一 Runtime”**。推荐按 [ADR-0002](adr/0002-runtime-strategy.md) 采用门控混合路线：通过 R1 才让 Orca 成为默认主后端；未通过则保留现有原生 Runtime 并选择性移植 Orca 能力，不让 v1.0 被单一外部项目的平台风险锁死。

## 6. 风险与待验证清单（转入 R1）

- **真实 Agent**：在 Orca 管理的会话中分别运行 OpenCode / Codex / Antigravity；登录（含 OAuth 回调）、模型列表、工具调用、审批/提问、附件、取消、重启恢复。
- **RPC 客户端**：Kotlin/OkHttp WebSocket 完成 pairing/E2EE v2（或经确认的合法本地 runtime 会话路径）、TLS/loopback、订阅快照/增量/重连、二进制终端帧；使用 Orca 服务端自身测试向量或录制金样校验。
- **资源与寿命**：ARM64 真机与 API 37 模拟器 p50/p95 冷启动、温启动、空闲 PSS、运行 PSS、CPU、电量、温升、磁盘 IO；前后台 10 分钟以上、Doze、进程被杀/重启、升级中断、清理残留。
- **安装生命周期**：把 Orca 包纳入 MCode 校验下载/暂存切换/回滚/删除；与现有 Alpine、Debian Antigravity、Agent 组件升级共存；空间不足与校验失败处理。
- **MCode 资产兼容**：`present` 交付快照、设置桥、日程桥、MCP 配置、Android 路径绑定、Deep Link、授权弹窗在 Orca 会话内可用。
- **安全与合规**：关闭/审计遥测与自动下载；日志脱敏；配对码/设备令牌进 Keystore 且不打印；核对包内全部第三方许可证并更新 notices；避免 Orca 商标误导。
- **升级维护**：固定 Orca 版本与协议金样；记录每次升级的协议差异；只实现声明支持的方法；上游破坏性变更时能回退到上一套 Orca slot 或原生 Runtime。
