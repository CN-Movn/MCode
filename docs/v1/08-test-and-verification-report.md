# 08 · 测试与验证报告（阶段 0 / R0）

> 日期：2026-12-20（本机时区）；基线：MCode `v0.1.6` @ `fea57f8`。  
> 本报告只记录本轮实际执行的验证与客观结果。**R0 是服务端级可行性验证，不等于 MCode 已集成 Orca，也不等于真实 Agent 对话已验证。**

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
