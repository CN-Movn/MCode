# 08 · 测试与验证报告（阶段 0 / R0 / M1 迭代 1）

> 日期：2026-12-20（本机时区）；基线：MCode `v0.1.6` @ `fea57f8`。  
> 本报告只记录本轮实际执行的验证与客观结果。**R0 是服务端级可行性验证，不等于 MCode 已集成 Orca，也不等于真实 Agent 对话已验证。M1 迭代 1 的增量记录见 §6；R1 门槛尚未通过。**

## 1. 本轮验证清单

| 编号 | 验证 | 结果 | 证据/位置 |
| --- | --- | --- | --- |
| V-01 | 本地仓库与上游基线核对 | 完成 | 文档 01、02 |
| V-02 | Orca v1.4.315 服务端包 SHA-256 核对（x64/ARM64） | 通过（与官方 `orca-server-sha256sums.txt` 一致） | 见 2.1 |
| V-03 | Orca 服务端包结构/ELF 架构/glibc 下限检查 | 完成 | 文档 02 |
| V-04 | 基线 `:app:assembleFdroidDebug` 构建 | **成功**（1m47s，34.6 MB APK） | 见 2.2 |
| V-05 | 基线 `:app:testFdroidDebugUnitTest`（Windows 宿主） | **未通过**：2995 tests，78 failed，51 skipped；未逐项归因，不作为干净基线 | 见 2.3 |
| V-06 | PRoot + Debian Bookworm 中运行 Orca Server（API 37 x86_64 模拟器） | **通过**：就绪、绑定 `ws://127.0.0.1:6768`、终端守护 live、PTY 自检健康 | 见 3 |
| V-07 | Kotlin RPC 客户端/真实 Agent 会话/ARM64 真机/长时间后台/功耗 | **未验证** | 进入 R1（文档 07） |

## 2. 基线构建与单测

### 2.1 Orca 发布物校验

```text
v1.4.315 orca-server-sha256sums.txt:
6e6e4cb367986dd319c2d15b2cd1f9254b6a5f83b6ff2742e40da4a2397cb91a  orca-server-linux-x64.tar.gz
ab2ded7d2421406cc707dca639fd3c71e9d41310139e19540fd345debe544e70  orca-server-linux-arm64.tar.gz

实测 Get-FileHash SHA256:
orca-server-linux-x64.tar.gz   = 6e6e4cb3...4397cb91a  （一致）
orca-server-linux-arm64.tar.gz = ab2ded7d...e544e70    （一致）
```

包内 `VERSION`：`orca 1.4.315`、`orcad 0.1.0+913a6411c676`、`node 24.22.3`、`target linux-arm64-glibc`（ARM64 包；x64 包对应 x64）。研究源码 HEAD `3fce57ab` 的 `package.json` 为 `1.4.214`，与 Release 包内 `orcad` 构建标识 `0.1.0+976371d86273` 不完全同提交，说明上游迭代很快；必须锁定发布版本与哈希。

### 2.2 基线 APK 构建

- 命令：`gradlew.bat :app:assembleFdroidDebug -Pandcode.fdroidBuild=true --console=plain`
- 宿主环境：Windows，JDK 17.0.21.1（Temurin 17，作为 `JAVA_HOME`）、Python 3.12.10（仅 embeddable 标准库，加入 `PATH` 供 `prepareOpenCodeRuntimeAssets` 调用 `python3`）、Android SDK（platforms 35/36/37，build-tools 34–37）。
- 说明：宿主默认 `JAVA_HOME`（Android Studio JBR）为 OpenJDK 25.0.4.1，Gradle 8.9 拒绝运行（`What went wrong: 25.0.4.1`），需按项目 README 要求使用 JDK 17。
- 结果：`BUILD SUCCESSFUL in 1m 47s`，生成 `app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk`（约 34.6 MB）。
- 此 APK 随后安装到模拟器（`adb install -r` 成功），用于取得可调试应用私有目录（`run-as com.movn.mcode`）执行 R0 服务端验证；**R0 未通过 MCode UI 安装 Orca，也未调用 MCode 的 Orca 安装器**。

### 2.3 基线单元测试（Windows 宿主）

- 命令：`gradlew.bat :app:testFdroidDebugUnitTest -Pandcode.fdroidBuild=true --console=plain`（JDK 17 + Python 3.12）
- 结果：`2995 tests completed, 78 failed, 51 skipped`，任务 `FAILED`，耗时 1m04s。
- 观察到的失败类型示例（非完整列表）：
  - `ProjectActionRunnerTest`：超时/断言失败（`stopping kills the command`、`runs in the project folder with the workspace bound`）；
  - `StartupCommandsRunnerTest`、`CodexSandboxLauncherTest`、`EmbeddedCommandSuiteTest` 等涉及脚本/POSIX 启动/路径语义；
  - `AntigravitySandboxLauncherTest`、`AntigravityMcpTest`、`ClaudeMessageStoreTest` 等涉及文件系统/符号链接/路径映射；
  - `CodexUsageStoreTest`、`ChatImagePartTest`、`CodexUsageSwitchTest`、`ToolOutputBoundTest` 等。
- **结论与限制**：测试在 Windows 宿主运行，项目大量测试按 Linux/POSIX 路径、shell、符号链接与 Android 行为假设编写；同时不排除存在真实基线失败。本轮没有足够证据把这 78 个失败全部归因于宿主，也没有把它们当作“已通过”。**M1 T-1004 必须在干净的 Linux/POSIX 环境（或 CI）重新执行 v0.1.6 基线并逐类核对，建立 v1.0 回归的净基线；不得用跳过/删除测试掩盖。**
- 本轮未执行 `androidTest` 仪器测试（需要安装测试 APK 与模拟器编排；R0 优先级为 Orca 可行性）。

## 3. R0：Orca Server 在 Android PRoot 中启动的实测报告

### 3.1 环境与材料

| 项 | 值 |
| --- | --- |
| 设备/模拟器 | `Pixel_8_API37`，Android API 37，`google_apis_playstore` x86_64 镜像，8 vCPU，8 GB RAM，1080×2400 |
| 宿主 | Windows 11，Android SDK Platform-Tools/Emulator |
| 测试包 | `com.movn.mcode` fdroid debug APK（34.6 MB，`debuggable`，用于 `run-as` 进入应用私有目录） |
| PRoot | Termux `proot_5.1.107.105_x86_64.deb`（与 `runtime_tools/termux_assets.lock.json` 同版本）+ `libtalloc 2.5.0` + `libandroid-shmem 0.7`；loader/lib 位于同一测试目录 |
| rootfs | Debian Bookworm x86_64 OCI 层，`sha256:597c6c618d36213af657a6a8444a5d87801f9a219682b206ad21ccb8f3e57bbd`（与 `DebianRootfsManifest` 中 x86_64 资产一致），解包约 98 MB（PoC 最小化，未装额外工具/CA 包） |
| Orca | `orca-server-linux-x64.tar.gz` v1.4.315，SHA-256 已核对；解包约 178 MB，内置 Node 24.22.3 |
| 数据目录 | 最终位于应用私有目录 `/data/user/0/com.movn.mcode/files/poc/...`（ROOTFS 外绑定为 `/poc`）；先期在 `/data/local/tmp` 的尝试作为对照 |

> PoC 文件位于本机临时目录，不提交到仓库；原始启动日志包含 Orca 生成的 `orca://pair?code=...`（含 deviceToken），因此本报告只保留脱敏片段，不提交原始 pairing 凭证。

### 3.2 执行步骤（可复现）

1. 从 Termux 官方仓库下载 PRoot/依赖 `.deb`（与 MCode 锁定版本一致），解出 `proot`、`loader` 与库。
2. 从 Docker Registry（按 `DebianRootfsManifest` 的 token + blob 流程）下载固定 digest 的 Debian Bookworm OCI 层；在应用私有目录解包出 `rootfs`（保留 `/bin -> usr/bin` 等符号链接；PoC 中出现过 `tar: can't link ... Permission denied` 的 rsync/perl 硬链接告警，不影响 shell/Node/Orca 启动，生产安装器走其自有解包校验逻辑）。
3. 下载并校验 `orca-server-linux-x64.tar.gz`，在应用私有目录解包到 `orca/`。
4. 使用脚本在 `run-as com.movn.mcode` 的应用域内启动：
   ```sh
   export PROOT_LOADER=$PWD/lib/loader PROOT_TMP_DIR=$PWD/tmp \
          LD_LIBRARY_PATH=$PWD/lib PROOT_NO_SECCOMP=1 \
          PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
          HOME=/root TERM=xterm-256color TMPDIR=/tmp TMP=/tmp TEMP=/tmp
   export ORCA_USER_DATA_PATH=/poc/data
   exec ./bin/proot --kill-on-exit --link2symlink -0 -r $PWD/rootfs \
        -b /dev -b /proc -b /sys -b $PWD:/poc -w /root \
        /bin/sh /tmp/inner.sh
   ```
   在 guest 内执行：
   ```sh
   /poc/orca/bin/orca-ide serve --json --bind 127.0.0.1 --pairing-address 127.0.0.1 --port 6768
   ```
5. 采集 stdout 就绪 JSON、`/tmp/serve.log`、宿主侧 `adb shell ps -A -o PID,RSS,NAME,ARGS`。

### 3.3 实测结果

#### 3.3.1 基础环境与启动

| 检查 | 结果 |
| --- | --- |
| PRoot 进入 Debian rootfs | 成功；`ldd (Debian GLIBC 2.36-9+deb12u14) 2.36`；fake root `uid=0`；`/usr/bin/script` 可执行存在 |
| 包内 Node | `v24.22.3`；路径 `runtimes/node-.../bin/node`；x64 包哈希目录为 `node-a7ec1b37...`（ARM64 包为 `node-8f9c2a55...`） |
| `orca-ide --version` / `--help` / `serve --help` | 成功；`1.4.315`，帮助完整输出 |
| 首次在 `/data/local/tmp`（`run-as` 之前）以 shell 域运行 | 启动到 preflight/daemon 阶段失败：Node `mkdtemp('/data/local/tmp/orca-profile-preflight-...')` ENOENT（未设 guest `TMPDIR`），修正后 daemon/socket 全部 `EACCES`；**不是 Orca 逻辑错误，是 Android shell 域不允许在 `/data/local/tmp` 创建/监听 Unix Socket** |
| 在应用私有目录以 `run-as`（`runas_app` 域）运行 | 全部启动步骤成功；自检 Unix Socket 在 `/tmp/a.sock`、`/poc/b.sock` 通过（`/dev/socket` 等仍被 SELinux 拒绝，属预期） |
| `orca-ide serve` 就绪 | 成功，stdout 单行 JSON：`type: "orca_server_ready"`，`schemaVersion: 1`，`endpoint/boundEndpoint/advertisedEndpoint: "ws://127.0.0.1:6768"`，`scope: "runtime"`，`pairing.available: true` |
| 健康信息 | `health.nodeVersion: "24.22.3"`，`nodeAbi: "137"`，`platform: "linux"`，`arch: "x64"`；`terminalDaemon.state: "live"`，`ownsFreshSessions: true`，`protocolVersion: 75`；`selfTest: {ok: true, coverage: "pty-spawn", verdict: "healthy", durationMs: 377 / 524}`（两次运行）；`profileStateAuthority.backend: "sqlite"`；`processCeiling.state: "off"`（`reason: "disabled"`） |
| 启动耗时 | 首次成功运行 `START 23:12:51 UTC` → 就绪日志 `23:13:12.323Z` ≈ **21.3 秒**；第二次运行同样观察到约 20 秒量级（非严格 p50 基准，仅 2 次观测） |
| 外联观察 | 日志出现 `[agent-state-rules] download failed: fetch failed`（PoC rootfs 无 `/etc/ssl/certs`，也表明启动期有外部下载尝试）；`relay offline`；`[orcad-telemetry]` 为本地结构化日志事件，上报行为未审计 |

#### 3.3.2 脱敏就绪日志片段

```json
{"type":"orca_server_ready","schemaVersion":1,"endpoint":"ws://127.0.0.1:6768","boundEndpoint":"ws://127.0.0.1:6768","advertisedEndpoint":"ws://127.0.0.1:6768","pairing":{"available":true,"url":"<redacted: orca://pair?code=...>","endpoint":"ws://127.0.0.1:6768","scope":"runtime"},"health":{"buildVersion":"0.1.0+976371d86273","nodeVersion":"24.22.3","nodeAbi":"137","platform":"linux","arch":"x64","terminalDaemon":{"state":"live","ownsFreshSessions":true,"protocolVersion":75,"selfTest":{"ok":true,"coverage":"pty-spawn","verdict":"healthy","durationMs":524}},"profileStateAuthority":{"backend":"sqlite","classification":"neither","authority_mode":"sqlite-established","runtime":"orcad","migrated":false},"processCeiling":{"state":"off","reason":"disabled"}}}
```

#### 3.3.3 进程与空闲内存（就绪后、未运行任何 Agent 回合）

| PID（一次采样） | 进程 | RSS |
| --- | --- | --- |
| 5572 | `node .../orcad/out/cli/index.js serve --json --bind 127.0.0.1 --pairing-address 127.0.0.1 --port 6768` | 105,600 KB |
| 5593 | `node .../orcad/orcad-server.js --bind 127.0.0.1 --json --port 6768 --pairing-address 127.0.0.1` | 389,732 KB |
| 5621 | `node --max-semi-space-size=4 .../daemon-entry.js --socket .../data-mem/daemon/daemon-v75.sock ...` | 79,732 KB |
| 5650 | `orca-terminal-host --listen .../daemon/pty-host-v2.sock ...` | 584 KB |
| **合计** | 4 个进程 | **575,648 KB（约 562 MiB）** |

- 说明：RSS 直接相加，未扣除共享库/共享页；`/proc/<pid>/smaps_rollup` 在本模拟器 shell 下不可读，PSS 未取得。这不是完整内存结论，但足以把“低内存占用”列为高风险（R-02），R1 必须在真机测 PSS/运行峰值。
- 解包体积参考：Orca x64 178.0 MB（其中 `out/mobile-web` 10.5 MB、其余 Orca 49.6 MB、自带 Node 117.7 MB；不同包压缩后 66.7–67.1 MB）；Debian rootfs 解包约 98 MB；尚未含真实 Agent 本体与用户工作区。

### 3.4 R0 发现与处置

| 编号 | 发现 | 影响 | 处置 |
| --- | --- | --- | --- |
| D-01 | Android shell 域（`/data/local/tmp`）不能监听 Unix Socket（`EACCES`）；应用私有目录（`runas_app`）可以 | 所有 Orca daemon/PTY/服务端数据必须由 MCode 应用进程在私有目录运行；不能依赖外部 shell/脚本代跑 | 写入架构约束与 R-03/R-09；生命周期服务负责在应用域启动 |
| D-02 | 未设置 guest `TMPDIR=/tmp` 时，Node 继承 Android 环境，preflight 尝试在 `/data/local/tmp` 建临时目录而 ENOENT | 套件启动环境需显式设置 HOME/TMPDIR/PATH 等 | 适配器环境白名单（文档 03 §3.3） |
| D-03 | PoC 最小 rootfs 未安装 CA 证书，出现 `Cannot open directory /etc/ssl/certs` 与下载失败 | 真实 Agent 登录/HTTPS 与 Orca 联网功能需要 CA；MCode 生产 rootfs 安装流程会复制/配置 CA，但须在 R1 用真实 rootfs 验证 | 写入 R1 检查清单 |
| D-04 | 启动期观察 `agent-state-rules download failed` 外联尝试与 `[orcad-telemetry]` 日志事件 | 与 MCode 本地优先/隐私承诺存在潜在冲突 | R1-G 网络/遥测审计并关闭非必要外联；更新隐私声明（R-10） |
| D-05 | 宿主默认 JDK 25 无法运行 Gradle 8.9；需 JDK 17 | 开发环境说明差异 | 文档注明，构建脚本无需改动；CI 固定 JDK 17 |
| D-06 | Windows 宿主单元测试 78 失败，不能直接作为干净基线 | 迁移回归缺少可信起点 | M1 T-1004 在干净 Linux CI 复跑并记录；后续保护/修复 |

### 3.5 明确未验证事项

- 真实 OpenCode / Codex / Antigravity 在 Orca 会话内的登录、模型、流式回答、工具、审批/提问、取消、附件、重启恢复、MCP 与 MCode 文件桥（`present` 等）。
- Kotlin/OkHttp 客户端对 Orca WebSocket pairing/E2EE、订阅、重连、二进制帧的实现与互操作。
- ARM64 真机与更多 Android 版本/OEM；Android 8/10 兼容；低内存/后台/Doze/断电/升级中断。
- Orca 包/Node/native 在真实生产 rootfs（含 CA、`/workspace` bind、外部存储、定时/保活服务）下的完整运行与最终存储/内存/功耗。
- Orca 遥测/网络行为完整审计、包内全部第三方许可证逐项核对。

## 4. 后续阶段测试计划（M1–M5）

| 阶段 | 测试类别 | 关键内容与通过标准 |
| --- | --- | --- |
| M1 | 清洁基线 CI | Linux/POSIX + Android SDK 运行 `testFdroidDebugUnitTest` 与关键仪器测试，记录 v0.1.6 结果；失败逐项归因/修复/登记，不静默跳过 |
| M1 | 协议金样与契约测试 | Kotlin Orca 客户端对官方录制金样/测试向量：握手、E2EE、请求/响应、订阅快照/增量、错误、重连、取消、幂等；方法白名单与日志脱敏单测 |
| M1 | R1 真机门槛 | 按文档 07 §2 的 R1-A…H 执行并归档原始数据；不通过则触发路线回退决策 |
| M2 | 迁移/回滚 | 使用 v0.1.6 真实数据夹具（偏好、置顶、手动顺序、草稿、模型/effort、日程/runs、交付/TurnArtifacts、消息投影、rootfs 指针）执行升级→验证→降级→旧代码读取；Room schema 迁移全路径测试 |
| M2 | 账号契约测试 | Codex/Antigravity/OpenCode 真实返回值样例 + 未提供/错误/过期/401/解析失败；静态守卫确保 release 源码无演示额度/套餐；倒计时边界（无时间/已过期/时区） |
| M2 | Bots/调度领域测试 | CRUD/校验/置顶/级联删除；记忆注入/版本/恢复/大小限制；Schedule v2 旧数据导入、cron/DST/时区、Doze/精确闹钟权限降级、重试/看门狗/跳过原因 |
| M3 | Compose UI/无障碍 | 组件浅深色/大字号/RTL 测试；Tab 返回栈、抽屉拖拽/筛选/手势、模型 sheet、消息/工具/审批/交付/队列状态；TalkBack 标签/焦点顺序；关键页面截图基线 |
| M3 | 聊天 E2E/性能 | 现有 `ChatFlowE2ETest` 等迁移/扩展；新建→流式→工具→审批→交付→停止→恢复；500+ 条长会话与流式帧率、内存、重组次数基准；Baseline/Startup Profile |
| M4 | Bots 真实闭环 | 真机创建/编辑/删除/置顶/排序；多 Bot 同 Agent 不同配置；定时到点/后台 FGS/等待审批/失败/通知点击直达/杀应用/重启/低电量；记忆文件与版本恢复 |
| M4 | 工具中心回归 | 项目筛选与新建归属、文件/交付库（跨会话/快照/预览/分享/定位）、Agent 管理各类登录/更新/回滚、Git/Worktree（真实仓库/未提交保护/运行中 Agent/冲突）、终端（PTY/特殊键/端口 chip/进程清理）、MCP（添加/检查/认证/移除/内置不可删）、环境安装/回滚/诊断、设置逐项可到达且生效 |
| M5 | 真机矩阵/Flavor | Android 8/10/12/14/16 至少覆盖代表性真机+模拟器（arm64 真机、x86_64 模拟器）；`github`/`fdroid`/`play` 构建安装；权限差异/无 GMS/Firebase 合规；APK 升级安装与数据保留 |
| M5 | 性能/功耗/存储 | 启动 p50/p95、内存 PSS、长会话、低内存、后台耗电、Orca 空闲自动停止/残留、下载安装更新耗时与空间、电量/温升对比 v0.1.6 |
| M5 | 安全/隐私/合规 | 日志/崩溃/诊断脱敏扫描；导出组件/Intent/网络配置；本地服务仅回环、RPC 白名单、无 token 泄漏；外联/遥测审计；法律/第三方声明/许可证合规测试；F-Droid/Play 扫描项 |
| M5 | 发布验收 | 迁移矩阵“通过”签核；已知限制文档；R1 决策与版本/哈希/许可证一致；Release Notes 与回滚演练 |

## 5. 结论

1. 本轮完成了源码级现状审查、Orca/AndCode 研究、Kotlin/Compose 总体设计与 UI 规范、迁移矩阵、风险与路线计划，并在 Android PRoot 上实测跑通 Orca Server 的启动、WebSocket 回环就绪与原生 PTY 自检。
2. R0 验证了技术路线的“服务端可行性”，但 20–21 秒冷启动与约 562 MiB 空闲 RSS，以及真实 Agent、Kotlin 客户端、ARM64 真机/后台/功耗尚未验证，决定了**不能在本轮直接把 Orca 定为唯一默认 Runtime**；应按门控方案先完成 R1。
3. 基线 APK 可成功构建；Windows 单测 78 个失败未净，必须在 M1 建立干净 Linux CI 基线，不能把不可信测试基线带入重构。
4. 2026-12-20 用户已确认：批准门控 Orca 优先混合路线（ADR-0002）、更多页采用 10 个卡片、仅保留浅色/深色/跟随系统主题；R1 建议预算作为初始目标可校准。下一步按任务板从 M1 开始，并持续更新本目录的 ADR、风险、任务状态与测试报告。

## 6. M1 迭代 1 验证记录（进行中）

> 环境：`Pixel_8_API37`（`emulator-5554`，Android 17 / API 37，x86_64，1080×2400）；JDK 17；Python 3.12。仅复用该 AVD，未启动第二台模拟器。

### 6.1 新模块与结构守护

| 验证 | 结果 |
| --- | --- |
| 新模块注册与编译（`core:model`/`core:common`/`core:designsystem`/`runtime:api`/`runtime:orca`/`feature:shell`） | 通过；`:app:compileFdroidDebugKotlin` 与 `:app:assembleFdroidDebug` 成功 |
| `core:common:test`（SecretRedactor） | 5 项测试通过（pairing URL / JSON token / Authorization / 普通日志不误伤 / 泄漏检测） |
| `runtime:api:test`（RuntimeGateway / RuntimeLifecycleCoordinator） | 12 项测试通过：`RuntimeGatewayTest` 6 + `RuntimeLifecycleCoordinatorTest` 6（路由模式、原生/Orca 选择、会话绑定不漂移、旧实例不解析、租约/FGS/WakeLock/空闲宽限期/幂等释放） |
| `core:designsystem:testDebugUnitTest`（设计 Token） | 3 项测试通过（旧主题映射到浅/深/系统、浅深色语义表面、字阶随偏好缩放且有上下界） |
| `verifyV1ModuleBoundaries` / `V1ModuleBoundaryTest` | 通过：`SUMMARY: 23 passed, 0 failed`，`RESULT: PASS`；覆盖模块依赖白名单、纯 JVM 模块无 Android/AndroidX 依赖、无旧包泄漏、feature:shell 不依赖具体 Runtime 实现 |
| `:runtime:orca:testDebugUnitTest` | 28 项 JVM 测试通过（0 失败/0 跳过）：`OrcaE2eeV2Test` 8、`OrcaMethodAllowlistTest` 3、`OrcaPairingCodeTest` 6、`OrcaRpcClientTest` 11；覆盖 E2EE v2 金样/transcript/HKDF/帧向量与篡改拒绝、配对解析与脱敏、白名单策略、FakeOrcaServer 请求/超时/订阅/重连/日志脱敏 |
| 本轮收尾回归 | `verifyV1ModuleBoundaries` 23 项 PASS；`:core:common:test` 5、`:core:designsystem:testDebugUnitTest` 3、`:runtime:api:test` 12、`:runtime:orca:testDebugUnitTest` 28 全部通过；`:feature:shell:connectedDebugAndroidTest` 在 `Pixel_8_API37` 重跑 13 tests / 0 failures / 0 skipped；`:app:assembleFdroidDebug` 成功 |

### 6.2 Shell UI 2.0 预览与 Compose 仪器测试

- 入口：设置页“MCode v1.0 预览 / 打开 v1.0 新界面开发预览”；debug 构建可通过 `am start ... --es mcode_start_route v1-shell` 直接启动预览（release 忽略该 extra）。
- 已在模拟器上手工验证并截图：主页空态（真实 Agent/模型/项目 chips、胶囊输入框、悬浮底部导航）、10 卡片更多页（2 列圆角卡片、长按置顶/已置顶排序与持久化、底部搜索胶囊）、半透明侧边栏（真实最近会话、底部新建/搜索/设置）、项目选择底部弹层（真实工作区列表与选中标记）、搜索覆盖层（空态）、Bots 空态、浅色与深色主题切换、应用重启后恢复。
- `feature:shell:connectedDebugAndroidTest` 在 `Pixel_8_API37` 上运行：**13 tests，0 failures，0 errors，0 skipped**（23.276s）。覆盖主页发送/空输入、侧边栏操作与遮罩关闭、Bots 空态/列表、更多页 10 卡/禁用态/长按置顶重排/点击、搜索回调/无结果/返回、深色主题 smoke。
- **测试环境修复**：首次运行 13 项全部因 `java.lang.NoSuchMethodException: android.hardware.input.InputManager.getInstance []` 失败（Espresso 3.6.1 的 `InputManagerEventInjectionStrategy` 在 API 37 上反射已移除的隐藏 API）。已将 v1 测试依赖升至稳定线 `androidx.test:runner:1.7.0`、`androidx.test.espresso:espresso-core:3.7.0`、`androidx.test.ext:junit:1.3.0`（并同步到 `:app` 与 `:core:designsystem` 的 androidTest 依赖）；重跑 13 项全部通过。这是 **API 37 测试栈兼容性问题**，不是 UI 业务缺陷。
- 既有旧单测在 Windows 宿主的 78 个失败仍待 Linux CI 归因；本轮未把其当作通过基线。

### 6.3 R1 资源补充采样（空闲、无 Agent 回合）

| 进程（一次采样） | RSS | PSS |
| --- | --- | --- |
| `node .../orcad/out/cli/index.js serve ...` | 105,980 KB | 77,719 KB |
| `node .../orcad/orcad-server.js ...` | 426,000 KB | 396,785 KB |
| `node .../daemon-entry.js ...` | 79,732 KB | 50,685 KB |
| `orca-terminal-host ...` | 584 KB | 未计入（远小于其余进程） |
| **合计（约）** | 约 612 MB（RSS） | **约 525 MB（PSS，前三进程；终端 host 未计入）** |

- 结论：空闲 PSS 已超过 R1 建议预算（≤350 MB），R1-C 结论目前偏负；需要在 R1 报告中评估预热/按需停止/仅高端设备默认/原生优先等策略。该数据来自 x86_64 模拟器，仍不能替代 ARM64 真机测量。
- 冷启动仍为约 20–21 秒（见 3.3）；真实 Agent 回合、ARM64 真机与生命周期恢复验证仍待完成。Kotlin 客户端已完成 R1-E 的直连 loopback 子集验证（见 §6.4），但尚未集成进产品 Runtime 生命周期，也不代表 R1-E 已全部通过。

### 6.4 Orca Kotlin 客户端与真实 RPC 联调（R1-E 部分进展，未关闭 R1-E）

**实现范围（`runtime/orca`，7 个主源码文件）**：`OrcaPairingCode`（`orca://pair?code=...`/裸 code 严格解析、endpoint 校验、`toString` 脱敏）、`LazySodiumOrcaCrypto`（真实 libsodium X25519 + XSalsa20-Poly1305 与 CSPRNG）、`OrcaE2eeV2`（hello/ready 校验、transcript/HKDF 密钥调度、42 字节头与方向/计数器帧、认证帧与文本/二进制帧封装）、`OrcaMethodAllowlist`（默认只读/基础白名单）、`OrcaRpcErrors`（映射到 `:runtime:api` 错误与稳定分类）、`OrcaRpcClient`（OkHttp WebSocket，配对设备 token 认证，`request`/`subscribe`/`close`，手动再连接，日志经 `SecretRedactor` 脱敏）、`SubscriptionHandle`。

**仪器测试（`Pixel_8_API37` / Android 17 API 37 x86_64，`emulator-5554`）**：

| 验证 | 结果 |
| --- | --- |
| `LazySodiumOrcaCryptoTest`（设备真实 libsodium，4 项） | **4/4 通过**：secretbox 与 tweetnacl 向量一致；sharedKey 与完整 v2 会话 hello/transcript/auth/request/ack 向量一致；host key mismatch 被拒；生成密钥对与随机数可用 |
| `OrcaR1LiveClientTest`（连接运行中的真实 Orca Headless Server，1 项） | **1/1 通过**（与上一项合并执行：5 tests，0 failures，0 skipped，0.677s）：E2EE v2 握手+设备 token 认证成功；`status.get` 返回对象含 `appVersion`/`protocolVersion` 等字段且重连后一致；`accounts.removeCodex` 被本地白名单以 `NotSupported` 拒绝；`accounts.list` 返回 `[claude, codex, devin, opencode, rateLimits]`；`worktree.list` 含 `worktrees` 数组；`accounts.subscribe` 收到 1 个初始事件且关闭句柄；手动重连后新 transcript hash 不同且认证/请求保持可用；客户端 9 条日志均不含 pairing URL 与 device token |
| 测试 APK 说明 | 仪器测试位于独立测试包 `com.movn.mcode.runtime.orca.test`，本轮新增 `src/androidTest/AndroidManifest.xml` 仅声明测试包 `INTERNET` 权限（不进入产品 APK）；配对 URL 仅通过运行时的 instrumentation 参数传入，不写入仓库、文档或测试源码；联调后 Orca POC 服务已停止并清理残留进程 |

**已知限制与待关闭项（因此 R1-E 仍未通过）**：

- 仅实现 E2EE v2（X25519 + XSalsa20-Poly1305）与 `direct` 传输 + pairing `deviceToken` 认证；未实现 legacy 帧/自动降级、AES-256-GCM、Relay 握手/relayHostId 票据交换、Ed25519 设备密钥认证。
- 未实现自动重连/退避、订阅重放/恢复；本轮只验证了显式再次 `connect()` 的新会话。
- `subscribe` 仅处理文本 RPC 事件流，未实现二进制订阅/压缩帧；认证后收到意外的 WebSocket 二进制帧会按协议错误关闭连接（帧层原语已支持 binary payload）。
- 严格错误策略：认证后首个无法解密或非法帧即关闭连接并报协议错误，未实现上游的少量坏帧容忍；未知但合法的 response id 被忽略；`agentSession.subscribeStatus` 无服务端 unsubscribe 映射（关闭句柄不发送取消请求，依赖 socket 关闭清理）。
- 客户端仍是 `:runtime:orca` 库与独立测试，尚未接入产品 Runtime 生命周期、安装器、UI 或真实 Agent 会话；真实服务端联调仅在模拟器 loopback 上完成，未覆盖 ARM64 真机、真实网络/Tailscale、长时断线或真实三 Agent 回合；R1 其余门槛 G1–G5 仍未关闭。

## 7. v1.0 产品重构迭代 2 验证记录（旧 UI 移除 / 正式新根 / 真实 Bots）

> 环境：`Pixel_8_API37`（`emulator-5554`，Android 17 / API 37，x86_64）；JDK 17 + Python 3.12。详细说明、截图/录像索引与限制见 [09-v1-product-rebuild.md](09-v1-product-rebuild.md)；原始证据目录 `D:\Workspace\Orca\MCode\v1-evidence-20261220\`。**R1 仍未通过，Orca 未被包装为已完成的产品 Runtime。**

### 7.1 结构与构建验证

- 正式 `MainActivity` 仅调用 `com.movn.mcode.v1.MCodeV1App`；旧 `AndCodeApp`、`V1PreviewRoute`、debug 直达 extra、设置页预览入口、旧导航/主题/抽屉/旧页面已删除。共删除 149 个旧 UI/测试文件（101 主源码 + 18 `androidTest` + 30 旧 UI 单测），保留并复用旧底层 Runtime/ViewModel/Repository 业务能力。
- `:app:assembleFdroidDebug "-Pandcode.fdroidBuild=true"`（含最终 OpenCode 提供商连接 UI）：**BUILD SUCCESSFUL**；`app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk` `37,975,047` 字节，SHA-256 `5D09FFC047B207E224052F4C493E5AF54A8B2E5AC092C41D0119B93B0DB343AA`。
- `verifyV1ModuleBoundaries`：**23 passed, 0 failed（PASS）**。
- 模块单测：`core:common` 5、`core:designsystem` 3、`runtime:api` 12、`runtime:orca` 28 全部通过（48 项，0 失败）。
- 新 app 单测过滤 `com.movn.mcode.v1.*`：**17 项通过，0 失败**（`BotRepositoryTest` 6、`V1ChatModelsTest` 9、`V1RecentSessionsTest` 1、`V1ModuleBoundaryTest` 1）。
- 仪器测试：`feature:shell:connectedDebugAndroidTest` **13 tests / 0 failed / 0 skipped**；`app:connectedFdroidDebugAndroidTest` **1 test / 0 failed**（`V1ProductSmokeTest`：正式 `MainActivity` 直启新 UI、三 Tab、10 卡均存在且无旧预览/占位文本）。

### 7.2 真实模拟器运行结果（均来自实际 APK 操作与 UI 树/截图/录像）

- 正式 APK 启动即新主页，无旧 UI 或预览横幅；首页 Agent/Model 选择器展示真实 OpenCode/Antigravity/Codex 状态与 OpenCode Go 模型目录；侧边栏展示真实最近会话。
- Home 真实 Agent 对话：选择 `OpenCode` / `Beam Contributor`，发送 `hello` → 新 Chat 界面真实返回 `Hello! What can I help you with?`（4 秒）。
- Bots 真实闭环：UI 创建 `ReviewBot`（角色 `Reviewer`）→ 保存落盘 `files/bots/bots.json`；进入 Bot 会话发送 `Reply with exactly BOT_OK` → 真实返回 `BOT_OK`（3 秒，UI 不显示隐藏身份上下文）；Bot 设置保存长期记忆 `Kotlin`（4 条记忆版本）→ 在会话中询问记忆 → 模型回答 `Kotlin`（6 秒）；`am force-stop` 后重启 → Bots 列表仍在，打开 `ReviewBot` 自动恢复上次会话与历史消息。
- Bot 定时任务后台执行：在 Bot 设置创建单次任务 `bot-task`（`Reply with BOT_TASK_OK`，2026-12-21 09:00，运行时 OpenCode）→ 点击“立即运行”→ 真实 `ScheduleExecutionService` 启动会话并完成（“上次运行：已完成 · 2026-12-20 09:58”）；会话记录新增 `ReviewBot · bot-task`，打开后显示 `Reply with BOT_TASK_OK` 与 `BOT_TASK_OK`；任务一次性执行后自动停用，`已安排` 页显示运行记录。
- More 10 卡逐项打开实测（截图/UI 树）：项目（3 运行时、2 真实工作区）、文件与交付（真实 `/sdcard/Download` 文件与交付 Tab）、订阅与用量（三账号真实连接状态、额度未拉取时明确刷新提示）、Agent（3 运行时真实状态/能力）、终端（真实 PTY 提示符 `localhost:/sdcard/Download#`）、Git / Worktree（非 Git 仓库真实错误态）、已安排（`bot-task` 与运行记录）、MCP（5 个真实已配置服务器）、环境（Linux 已就绪 OpenCode 1.19.6）、设置（主题/语言/字号/触感/对话偏好真实持久化项）。
- 测试环境说明：模拟器自带 Gboard 会拦截 `adb shell input text`，自动化期间临时禁用后完成输入；交付前已恢复默认输入法。
- 最终安装状态（在 connected test 清理数据之后）：用最终 APK `adb install -r` 全新安装，新主页正常；通过「环境」页真实点击「安装并启动 OpenCode」成功安装 OpenCode 1.19.6（`files/runtime/metadata.json`：`runtimeVersion=2026.11.21.1`、`abi=x86_64`、`components=["opencode"]`）；Home 自动指向 OpenCode、模型为空态（无 provider 凭据）。「订阅 → 连接 OpenCode 提供商」显示真实目录 `OpenCode Go / opencode-go · 0 个模型 · 未连接`，点击「选择提供商」弹出 `OpenCode Go`，选择后显示「连接 OpenCode Go → API key」登录方式及 API Key 输入对话框，无崩溃/占位数据（证据 `final-*.png/.txt`）。因 connected test 卸载会清空设备数据，§7.2 的旧三运行时/Bot/会话数据不再存在于最终设备，其证据保留在证据目录。未输入真实 API Key/OAuth，故连接成功→模型刷新→对话未在本轮最终设备实测；当前真实对话前需先连接提供商。
- 最终状态下模拟器仅 `emulator-5554` 在线，前台为 `com.movn.mcode` 新主页，模拟器窗口可见，旧 `.test` 包已卸载。

### 7.3 未关闭/未验证项

- Orca 仍为独立客户端库（见 §6.4），未接入产品 Runtime/安装器/生命周期；R1 门槛（真实三 Agent E2E、ARM64 真机、生命周期/功耗、资源预算、Relay/AES-GCM/自动重连/二进制订阅等）未通过。
- OpenCode 提供商连接 UI 已接入（提供商选择、API Key/OAuth/授权码方式、断开、刷新目录），但未输入真实凭据完成连接成功→模型目录刷新→对话的端到端实测。
- 新 UI 未覆盖旧版全部非核心设置/系统入口（TTS/语音/唤醒词细项、ADB、Android 控制/浏览器控制/悬浮待办开关、诊断报告、独立 Archive/Inbox/消息全文搜索）；侧边栏暂无重命名/删除/归档等完整会话管理动作；Chat 语音按钮隐藏。
- 真实运行验证仅在 x86_64 API 37 模拟器完成，未在 ARM64 真机或 Android 8/10/12/14/16 矩阵上执行；旧版完整迁移矩阵仍待逐项重新签核。

## 8. v2 体验重构验证记录（Onboarding / Composer / More / 迁移 / Orca 攻坚）

> 环境：`Pixel_8_API37`（`emulator-5554`，Android 17 / API 37，x86_64，1080×2400）；JDK 17 + Python 3.12。详细说明、截图/UI 树索引与限制见 [11-v2-experience-overhaul.md](11-v2-experience-overhaul.md) 与 [10-orca-integration-attack.md](10-orca-integration-attack.md)；原始证据目录 `D:\Workspace\Orca\MCode\v1-evidence-20261220-v2\`。**R1 仍未通过；Orca 未被启用为默认 Runtime。**

### 8.1 构建与自动化测试

- `:app:assembleFdroidDebug "-Pandcode.fdroidBuild=true"`：**BUILD SUCCESSFUL**；最终 APK `40,484,440` 字节，SHA-256 `08C6370853F4054E9A7B4D92A25AAFB61CDF0CC97876AB57E5C143FDA7A42307`。
- `verifyV1ModuleBoundaries`：**23 passed, 0 failed（PASS）**。
- 定向单测：**272 passed, 0 failed**（`core:common` 5、`core:designsystem` 7、`runtime:api` 12、`runtime:orca` 59、`feature:shell` 30、`app` 过滤 `com.movn.mcode.v1.*` + 调度 + `OnboardingGateTest` 159）。
- `:feature:shell:connectedDebugAndroidTest`：**13 tests, 0 failed**（Pixel_8_API37）。
- `:app:connectedFdroidDebugAndroidTest`：**1 test, 0 failed**（`V1ProductSmokeTest` 已更新：全新安装进入新 Onboarding 或已完成安装进入新 Shell，三 Tab/10 卡存在、无旧预览/占位文本）。
- `:app:compileFdroidDebugAndroidTestKotlin`、`:runtime:orca:compileDebugAndroidTestKotlin`：编译通过；Orca 子流程在重建 POC PRoot 上实际运行 `OrcaProductLiveLoopbackTest`（2 项）与 `OrcaR1LiveClientTest`（1 项）通过，实验后已清理 POC 资产。
- 全量旧 app 单测基线（`:app:testFdroidDebugUnitTest`）：2809 项，76 失败、51 跳过，失败集中在 Windows 符号链接/权限/PTY/路径分隔符与既有时间敏感测试；未删除/弱化既有测试、未将基线失败宣称通过。

### 8.2 真实模拟器运行证据（`v1-evidence-20261220-v2\`）

- 全新安装直接进入新 8 步 Onboarding 欢迎页；设备/ABI 检测显示真实设备与 `x86_64`/`arm64-v8a`；步骤完整可前进；点击「安装所选 Agent」真实下载 OpenCode 并显示 `25.3 MB / 79.9 MB` 进度至「已安装 · 版本 1.19.6」；认证步骤真实弹出 `OpenCode Go` 提供商目录与「API key」选择；模型步骤显示当前运行时/空连接态并可跳过；完成检查汇总真实状态并进入 Home。截图/UI 树见 `01-onboarding-welcome.png` … `12-onboarding-summary.png`。
- 完成 Onboarding 后 force-stop 重启及 `adb install -r` 升级均直接进入 Home，不重复引导；环境页显示真实 OpenCode 1.19.6/ABI/占用/PID/RSS/工具版本，并可点击「重新运行设置引导」进入携带已有配置提示的设置向导模式。
- Home 未聚焦仅呈现问候语与单行胶囊（无 Agent/Model/项目常驻胶囊或无大面积警告）；点击后 Composer 展开、底部导航隐藏、键盘弹出（`mInputShown=true`）、卡片内显示统一模型胶囊；点击后弹出统一「模型与智能体」Sheet（真实 OpenCode 已连接/不可用运行环境原因/模型空态/刷新/预设/自动权限）。截图 `13-home-unfocused.png`、`14-home-focused-keyboard.png`、`15-home-model-picker.png`。
- More 实测 1080×2400 首屏 2 列×5 行 10 卡全部可见无滚动（末行 y≈2058，底部导航 y≈2228）；侧边栏显示项目筛选/排序/归档/收件箱入口，归档路由空态正常；设置页显示「设备与集成」新分组；证据 `16-more-one-screen.png`、`17-sidebar-upgraded.png`、`18-environment-reentry.png`、`19-setup-guide-reentry.png`、`20-settings-top.png`、`21-settings-migrated.png`、`22-sidebar-archive-links.png`、`23-archive-route.png`。
- Bot 持久化/隔离/调度、Onboarding 状态/门控、Composer 状态、模型选择器分组/门控、More 布局/侧边栏算法、设置/归档辅助逻辑均有新增定向单测；Orca 产品化适配器与真实 loopback 结果见 `10-orca-integration-attack.md`。

### 8.3 未关闭/未验证项

- 用户凭据类真实闭环未测：OpenCode 真实 API Key/OAuth、Codex ChatGPT/API Key 登录、Antigravity Google 授权码登录均未输入真实凭据，因此「真实认证 → 模型目录 → 流式响应 → 工具调用 → 成果交付 → 重启恢复」尚未在当前最终设备实测；所需操作见 `11-v2-experience-overhaul.md` §8。
- R1 未通过：Orca 复测启动约 30s、空闲 PSS 约 517.5 MiB 超 ≤350 MB 预算；真实三 Agent E2E、ARM64 真机、Relay/legacy/device-key/压缩帧、生命周期/功耗/外联审计未完成；`ORCA_PRIMARY` 未启用。
- Onboarding 的 Codex/Antigravity 完整安装与登录、Composer 麦克风语音、真实多会话侧边栏拖拽/筛选/归档批量操作、ADB 实机配对、无障碍/通知监听/悬浮窗、唤醒词下载/识别、GitHub 完整登录等仍需真机/用户凭据逐项验证。
- 真实验证仅覆盖 x86_64 API 37 模拟器，未覆盖 ARM64 真机与 Android 8/10/12/14/16 矩阵。

## 9. v3 用户反馈整改验证记录（2026-12-20）

> 详细逐项验收见 [13-v3-feedback-acceptance.md](13-v3-feedback-acceptance.md)；证据目录：`D:\Workspace\Orca\MCode\v1-evidence-20261220-v3\`。隔离测试 AVD 为 `MCode_Test_API37`（端口 5556，`ANDROID_SERIAL=emulator-5556`，无窗口），真实用户模拟器 `emulator-5554` 全程未运行 connected test、未卸载/清数据，最终仅 `adb install -r`。

### 9.1 最终构建与自动化测试
- `:app:assembleFdroidDebug "-Pandcode.fdroidBuild=true"`：**BUILD SUCCESSFUL**；最终 APK `app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk`，`40,517,595` 字节，SHA-256 `71DD97AF9F66C812AA4A472B58F23647C341F4928CB67F767B2D0EBA3146710A`；`:app:compileFdroidDebugAndroidTestKotlin`、`:feature:shell:compileDebugAndroidTestKotlin` 通过。
- `verifyV1ModuleBoundaries`：**23 passed / 0 failed（PASS）**。
- 模块单测：`core:common` **5**、`core:designsystem` **23**、`runtime:api` **12**、`runtime:orca` **59**、`feature:shell` **52**，全部 0 failed。
- `:app:testFdroidDebugUnitTest` 定向过滤：**264 tests / 0 failed / 0 errors / 0 skipped**（含 `com.movn.mcode.v1.*`、`ChatViewModelModelConfigTest` 7、`ChatSessionSwitchTest` 15、`SessionHandoffTest` 10、`RuntimeCatalogPreviewTest` 4、schedule 61、`OnboardingGateTest` 6、`LegalDisclosureComplianceTest` 16 等）；合计本轮定向单测 **415 passed / 0 failed**。
- 隔离 AVD 仪器测试：`:feature:shell:connectedDebugAndroidTest` **17 tests / 0 failed**（修正 `drawerConsumesBackBeforeActiveChatSlot` 的 Espresso 窗口焦点依赖为 `onBackPressedDispatcher` 派发真实返回事件，保持抽屉先消费/聊天后消费断言）；`:app:connectedFdroidDebugAndroidTest` **1 test / 0 failed**（`V1ProductSmokeTest`）。
- 旧 app 全量 Windows 基线仍有 76 项环境/既有失败记录（2809 tests），本轮未删除/弱化测试、未把其宣称通过。
- 全量测试结果摘要与 connected XML 已复制到证据目录 `automated-test-summary.txt` / test-results 子目录。

### 9.2 隔离 AVD 真实 UI 证据（`01`–`27`）
- 全新安装 6 步 Onboarding：`Step 1..6 of 6`、真实下载安装 OpenCode 1.19.6、认证卡仅两按钮并弹真实 OpenCode Go/API key 弹窗、跳过模型到 Summary 进入 Home Shell（`01`–`09`）。
- 旧进度迁移：向测试 AVD 真实 `shared_prefs/mcode_v1_onboarding.xml` 注入旧键 `runtime` / `environment` 并 force-stop 重启，分别恢复第 3 步 Agents（显示已安装 1.19.6）与第 2 步 Permissions（`25`、`26`）。
- Home 未聚焦/聚焦/键盘/事务模型 Sheet：`11` 聚焦展开、底部导航隐藏、`mInputShown=true`；`12` 加号直接打开 DocumentsUI PickActivity；`13`/`17` 事务 Sheet 右下角固定 `Confirm`；`14` 取消保持 Home；`17` 取消后 Chat 草稿保留；`19` 确认后 Sheet 关闭且同一 Chat/草稿保留未新建会话。
- Shell 持续：Chat 草稿 `draftkeep` 切 More→Home 仍保留、底栏可见（`16`→`18`）；群聊 `teamdraft` 切 More→Bots 仍保留、底栏可见（`22`→`23`）；再次点 Home 从 Chat 回概览；More 一屏 10 卡（`10`）。
- Bots 群聊：空态仅右上角 `+`（`20`）、`+` 菜单 `Create Bot`/`Create group chat`（`21`）；真实创建 Alpha/Beta 两 Bot 与 `Team` 群聊，Shell 内显示成员/接收人/@ 提及/广播/Send/底栏；退出回 Bots 列表 Group chats 区（`22`–`24`）。
- 深色主题：测试 AVD 切系统深色后全新安装启动 Welcome（`27`），Shell 深色渲染由 Connected Compose 测试覆盖。
- 真实发现的根 bug 修复后复测：`selectShellTab` 读取实时 `selectedTabKey`/`runtimeRegistry.selected`，Bots/More 点 Home 正常切换且不再误退 Home 聊天；测试 AVD 与真实设备分别验证。

### 9.3 真实设备 `emulator-5554` 保留数据验收（`30`–`41`）
- 最终 APK `adb -s emulator-5554 install -r`：**Success**；安装前/后与最终清单（`real-device-baseline-listing.txt`、`real-device-prebefore-install-listing.txt`、`real-device-post-install-listing.txt`、`real-device-final-listing.txt`）显示 `files/artifacts`、`files/bots`（`bots.json`）、`files/catalog-cache`、`files/runtime`、`shared_prefs`（含 `opencode_android_secure_settings.xml`、`mcode_v1_onboarding.xml`、`opencode_android_drafts.xml` 等）均保留；仅 `profileInstalled` 更新时间变化；未卸载/清数据/跑 connected test。
- 启动直接进入新 Home Shell（`40`），未重新弹出 Onboarding；底部 Home/Bots/More 常驻；Home 折叠 Composer 仅“添加附件”（`30`）；聚焦展开显示真实模型胶囊（`35`）。
- Bots 保留真实 Bot `测试 · OpenCode`（`31`），顶部 `+` 菜单含 `创建 Bot`/`创建群聊`（`32`）；侧边栏保留真实最近会话 `打招呼问候` / `打招呼` / `你好`（OpenCode/Codex）及项目筛选/归档/收件箱入口（`33`）。
- More 一屏 10 卡与真实摘要（Agent 3 个可用、项目 1 个、已安排 0、Linux 环境就绪 1.19.6 等）（`34`）。
- 统一模型选择器（`36`）：真实 `OpenCode · 已连接 · 1.19.6`、`Antigravity · 已连接 · 1.6.1`、`Codex · 已连接 · 0.179.0`，OpenCode Go 真实模型列表与当前 `DeepSeek V4.1 Flash 1214`，右下角固定 `确认` [902,2216][974,2268]；点击 Codex 行仅预览目标目录 `Codex · 已连接 · 0.179.0`/`OpenAI (Codex)` 模型（`37`），未切换活动 Runtime；按返回取消后 Home 模型仍为 `DeepSeek V4.1 Flash 1214 · 低`、未提交（`38`、`39`）。
- 真实设备当前前台 `com.movn.mcode/com.yugahashimoto.andcode.MainActivity`、`versionName=0.1.6`；真实账号/API 凭据内容未读取、未打印、未写入证据。

### 9.4 仍未关闭/未验证项
- 真实凭据闭环：未输入 OpenCode API Key/OAuth、Codex ChatGPT/API Key、Antigravity Google 授权码；真实跨 Runtime 首次发送/旧会话物理删除、真实多 Bot 群聊回复与真实工具/交付完整闭环未在本轮实测（需用户凭据环境）。
- Orca R1 仍未通过：启动约 30s、空闲 PSS 约 517.5 MiB 超预算；真实三 Agent E2E 缺 Agent 本体/凭据、ARM64/Relay/legacy/device-key/压缩帧/真实会话恢复等未完成；`ORCA_PRIMARY` 未启用。
- 旧非核心设置能力逐项设备签核（语音/TTS/唤醒词真机、ADB 实机配对、Android 控制/无障碍/悬浮窗、GitHub 完整登录、Chat 麦克风输入等）与 ARM64/多 Android 版本矩阵仍待继续；仅 x86_64 API 37 模拟器验证。
- 多 Bot 群聊无交互式 headless 审批 UI：auto-accept 关闭时返回 `PENDING_APPROVAL` 并允许重试（诚实能力边界）。
