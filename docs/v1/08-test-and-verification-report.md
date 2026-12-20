# 08 · 测试与验证报告（原生 Runtime）

> 日期：2026-12-20（本机时区）；功能基线：MCode `v0.1.6` @ `fea57f8`；Orca 清理调整前历史基线：`6fbab60`（`6fbab6021c7aab098e6a86d2058530608fc0cfa0`）；最终 v4 交付：`f51a848`。
> **Orca Runtime 集成路线已按 [ADR-0006](adr/0006-native-runtime-only.md) 正式终止并清理；当前树以原生 Runtime 为唯一正式架构。原 Orca R0/客户端实测记录不再作为当前验收内容，历史保存在 Git `6fbab60` 及之前提交中。** 本报告只记录实际执行的验证与客观结果；未验证项与既有 Windows 宿主失败明确披露，不把未完成内容标为通过。

## 1. 当前验证总览（清理与 v4 整改后）

| 编号 | 验证 | 结果 | 证据 |
| --- | --- | --- | --- |
| V-01 | 仓库与基线确认 | 调整前历史基线 `6fbab60`；清理独立提交 `ee80d2e`，合并 `321760b`，最终 `f51a848`；历史未改写 | `git log`、清理报告、14 |
| V-02 | `:app:assembleFdroidDebug -Pandcode.fdroidBuild=true` | **BUILD SUCCESSFUL**；主树干净重打包最终 APK `37,411,828` 字节，SHA-256 `BE65479E64D174BB89A81763C6FA510CF1D9CE1603D91403DD024DCE212B45EA`；`apksigner v2` 与 `zipalign -c 4` 通过 | 最终构建日志、14 §11.4 |
| V-03 | `scripts/verify_v1_module_boundaries.py` / `verifyV1ModuleBoundaries` | **PASS：19 passed, 0 failed**；覆盖 7 个真实模块 `:app`、`:agentdisplay`、`:benchmark`、`:core:model`、`:core:common`、`:core:designsystem`、`:feature:shell` | 本报告 §10、`final-boundary.log` |
| V-04 | `:core:model:test` / `:core:common:test` / `:core:designsystem:test` / `:feature:shell:test` | **BUILD SUCCESSFUL**：`core:model` NO-SOURCE；`core:common` 7 tests / 0 failed；`core:designsystem` 23 tests / 0 failed（debug+release）；`feature:shell` 52 tests / 0 failed（debug+release） | Gradle 输出与 XML 结果 |
| V-05 | `:app:testFdroidDebugUnitTest -Pandcode.fdroidBuild=true` | **2947 tests，75 failed，0 errors，51 skipped**；75 项均落在既有 Windows 宿主/符号链接/PTY/路径相关测试类（历史基线记录 76 项既有失败），受影响面（`com.movn.mcode.v1.*`、Legal、diagnostics、Bots/群聊、workspace、模块边界等）**0 失败**；定向过滤 403 tests / 0 failed / 1 skipped；不将全量 Windows 结果宣称通过 | 本报告 §1.1、`final-tests.log`、`final-app-targeted.log` |
| V-06 | 受影响 app 单测（全量中包含并核对） | `CrashReportSanitizerTest` 4/0；`SecretRedactorTest` 7/0（core:common）；`BotRepositoryTest` 16/0、`BotPromptBuilderTest` 8/0、Bot 群聊 36/0（含 mention picker 新增用例）；`RuntimeActivityRepositoryTest` 62/0；`LegalDisclosureComplianceTest` 16/0；`V1ModuleBoundaryTest` 1/0；`BotAvatarPresetsTest` 3/0 | `app/build/test-results` XML、`final-app-targeted.log` |
| V-07 | 清理全仓检索 | 产品源码/构建/脚本/资源/测试/正式文档无 Orca 运行入口、依赖、配置、兼容层与实验代码残留；仅 ADR-0006/ADR-0002 等明确历史与终止说明保留引用 | §10.4、清理报告 |
| V-08 | 真机/模拟器与真实凭据回归 | 已运行隔离 AVD `MCode_Test_API37`（5556）与真实设备 `emulator-5554`；真实设备仅 `adb install -r` 保留数据，未卸载/未清数据/未 connected test；最终 APK 设备哈希复核一致；保留用户 2 个 Codex Bot、群聊 `ql`、会话/设置/runtime | 14 §12、`v1-evidence-20261220-v4`、`real-device-*` |
| V-09 | Orca 清理与最终交付工程指标 | 基线→最终：模块 `9→7`；源码文件（`.kt/.kts/.java`）`847→807`；`.kt` 有效代码行 `175,869→163,989`；外部依赖 `238→236`；APK `40,517,595→37,411,828` 字节（−7.66%；同命令 fresh 基线 `38,017,951→37,411,828`，−1.59%）；纯清理提交 `ee80d2e` 为 806 文件 / 163,913 行 / 38,017,692 字节 | §10、14 §11.4 |
| V-10 | 隔离 AVD connected 仪器测试 | `:feature:shell:connectedDebugAndroidTest` **17 tests / 0 failed**；`:app:connectedFdroidDebugAndroidTest` **1 test / 0 failed**（`V1ProductSmokeTest`）；最终清理/同 APK 重跑通过 | `final-shell-connected.log`、`final-app-connected.log` |
| V-11 | 同条件冷启动/内存与独立审计 | 冷启动中位数 2215→2080 ms；空闲 PSS 中位数 127,417→126,745 KB；独立清理审计 PASS WITH NOTES，两处 P3 已修复 | 14 §11.3/11.4、`perf-*.txt` |

### 1.1 全量 app 单测失败说明

- 当前 `:app:testFdroidDebugUnitTest` 运行 **2947 tests / 75 failed / 0 errors / 51 skipped**（耗时约 1m37s，Windows 11 宿主，JDK 17 + Python 3.12）。
- 75 项失败集中于既有原生运行时宿主机语义测试：`LocalRuntimeProcessLauncherTest`（7）、`LocalTerminalLauncherTest`（8）、`ProjectActionRunnerTest`（6）、`CodexUsageStoreTest`（5）、`LocalRuntimeEnvironmentActivationTest`（5）、`AntigravitySandboxLauncherTest`（4）、`AntigravityProcessGateTest`（4）、`AgentDisplayWiringTest`（4）、其余路径/符号链接/PTY/工具输出截断类 29 项；与 Android 设备真实行为/Windows 路径差异相关。
- 历史记录：v0.1.6 初始基线 Windows 全量 2995 tests / 78 failed / 51 skipped；v2 记录 2809 tests / 76 failed / 51 skipped；清理提交 ee80d2e 全量 2942 tests / 75 failed / 51 skipped；本轮清理与 v4 整改未删除/弱化任何有效测试，最终 2947 tests / 75 failed / 51 skipped（新增测试 0 失败，既有宿主失败数量保持 75），受影响面测试（上表 V-06）全部通过。按 [07](07-roadmap-and-task-board.md) 与 [06](06-risk-register.md)，仍需在干净 Linux CI 建立归因基线。

## 2. 基线构建与单测（历史记录）

- 初始功能基线（`fea57f8` / `v0.1.6`）：`:app:assembleFdroidDebug -Pandcode.fdroidBuild=true` 成功（约 34.6 MB）；Windows 全量单测 `2995 completed / 78 failed / 51 skipped`，失败包含明显宿主/模拟环境因素，不视为干净基线。
- v2/v3 历史记录：正式新 UI 根替换旧 UI 并删除 149 个旧 UI/测试文件；模拟器/隔离 AVD 上 6 步 Onboarding、Bots/群聊、Composer/模型事务、Shell 持久化、一屏 More、真实设备保留数据安装等验证通过；详见 [09](09-v1-product-rebuild.md)、[11](11-v2-experience-overhaul.md)、[13](13-v3-feedback-acceptance.md) 与证据目录。
- 清理前历史基线（`6fbab60`）：`Gradle 模块 9`；`app` 依赖 `:core:model`、`:core:common`、`:core:designsystem`、`:runtime:api`、`:runtime:orca`、`:feature:shell` 等；`verifyV1ModuleBoundaries` 23 PASS（含已移除双 Runtime 模块规则）；`fdroidDebugRuntimeClasspath` 外部依赖 238 项；工作树内同命令构建 APK `38,017,951` 字节（SHA-256 `FB2DF7E60CD02D5C9A450A4B4A8D2AFFC1BC763EAF47760E6E2F28196F5A69F6`），v4 历史基线 APK `40,517,595` 字节（SHA-256 `71DD97AF...6710A`）。两份清理前 APK 条目压缩负载一致（666 项，压缩后 37,897,928 字节），差异来自 ZIP 打包/对齐元数据。

## 3. 原生功能验证记录（前序轮次证据汇总）

> 以下来自 2026-12-20 前序轮次真机/模拟器与自动化验证（本次清理未运行 adb/模拟器，也未改写这些原生功能证据）；Orca 集成相关实验不计入原生验收。

- **原生三 Agent 本地 Runtime**：`Pixel_8_API37` 模拟器上真实安装 OpenCode 1.19.6（`files/runtime/metadata.json`），Home 真实对话（`hello` → 真实回复）、Bot `ReviewBot` 创建/落盘/记忆注入/重启恢复/定时任务立即运行；Codex/Antigravity 安装与登录入口、真实状态/模型目录进入统一选择器。
- **Bots 与多 Bot 群聊**：`BotRepository` 原子持久化/备份恢复/并发锁/记忆版本；`BotGroupRepository`/`BotGroupOrchestrator`/`RuntimeBotGroupTurnExecutor` 实现多 Bot 顺序/并行、@/广播、轮次/超时、真实 Runtime 会话执行；Bots/群聊 59 项原生单测通过；隔离 AVD 真实验证 Shell 内群聊、草稿跨 Tab 保留、底栏常驻与状态恢复。
- **新 UI / 设计系统 / 会话连续性**：`MCodeV1App` 正式根、149 个旧 UI/测试删除；`core:designsystem` 23 单测；`feature:shell` 52 单测与 17 项 Compose 仪器测试；`V1ProductSmokeTest` 1 项通过；6 步 Onboarding、旧键迁移、渐进式 Composer、事务模型选择器、跨 Runtime 交接与持久 Shell 均验证。
- **账号/订阅与法律合规**：真实 Provider 目录/认证流程、额度真实性规则与 `LegalDisclosureComplianceTest` 16 项通过；真实凭据成功闭环（OpenCode API Key/OAuth、Codex 登录、Antigravity OAuth）仍待用户环境。
- **真实设备数据保护**：`emulator-5554` 仅做 `adb install -r` 保留数据验证；`files/artifacts`、`files/bots`、`files/catalog-cache`、`files/runtime`、`shared_prefs` 前后清单一致，Onboarding 不重弹。
- **原生 v3 定向回归**：`core:common` 5 + `core:designsystem` 23 + `feature:shell` 52 + `app` 定向 264 = **344 passed / 0 failed**；隔离 AVD Shell Connected 17/0、App 冒烟 1/0；模块边界清理后 19 PASS。

## 4. 后续测试计划（M1–M5 原生）

| 阶段 | 测试类别 | 关键内容与通过标准 |
| --- | --- | --- |
| M1 | 清洁基线 CI | Linux/POSIX + Android SDK 运行 `:app:testFdroidDebugUnitTest` 与关键仪器测试，记录 v0.1.6/当前结果；失败逐项归因/修复/登记，不静默跳过 |
| M1–M4 | 原生 Runtime 契约/验收门 G1–G6 | 三 Agent 安装/更新/回滚/删除、真实登录/模型/流式/工具/审批/取消/恢复、远程 OpenCode V1/V2、生命周期/后台/功耗、Bots/群聊后台；按 `07 §2` 归档证据 |
| M2 | 迁移/回滚 | 使用 v0.1.6 真实数据夹具（偏好、置顶、手动顺序、草稿、模型/effort、日程/runs、交付/TurnArtifacts、消息投影、Bots/群聊、rootfs 指针）执行升级→验证→降级→旧代码读取；Room schema 迁移全路径测试 |
| M2 | 账号契约测试 | Codex/Antigravity/OpenCode 真实返回值样例 + 未提供/错误/过期/401/解析失败；静态守卫确保 release 源码无演示额度/套餐；倒计时边界（无时间/已过期/时区） |
| M2 | Bots/群聊/调度领域测试 | CRUD/校验/置顶/级联删除；记忆注入/版本/恢复/大小限制；群聊 @/广播/顺序并行/轮次/超时/取消；Schedule v2 旧数据导入、cron/DST/时区、Doze/精确闹钟权限降级、重试/看门狗/跳过原因 |
| M3 | Compose UI/无障碍 | 组件浅深色/大字号/RTL 测试；Tab 返回栈、抽屉拖拽/筛选/手势、模型 sheet、消息/工具/审批/交付/队列/群聊状态；TalkBack 标签/焦点顺序；关键页面截图基线 |
| M3 | 聊天 E2E/性能 | 新建→流式→工具→审批→交付→停止→恢复；500+ 条长会话与流式帧率、内存、重组次数基准；Baseline/Startup Profile |
| M4 | 工具中心回归 | 项目筛选与新建归属、文件/交付库（跨会话/快照/预览/分享/定位）、Agent 管理登录/更新/回滚、Git/Worktree（真实仓库/未提交保护/运行中 Agent/冲突）、终端（PTY/特殊键/端口 chip/进程清理）、MCP（添加/检查/认证/移除/内置不可删）、环境安装/回滚/诊断、设置逐项可到达且生效 |
| M5 | 真机矩阵/Flavor | Android 8/10/12/14/16 至少覆盖代表性真机+模拟器（arm64 真机、x86_64 模拟器）；`github`/`fdroid`/`play` 构建安装；权限差异/无 GMS/Firebase 合规；APK 升级安装与数据保留 |
| M5 | 性能/功耗/存储 | 启动 p50/p95、内存 PSS、长会话、低内存、后台耗电、原生 Runtime 空闲停止/残留进程、下载安装更新耗时与空间、电量/温升对比 v0.1.6 |
| M5 | 安全/隐私/合规 | 日志/崩溃/诊断脱敏扫描；导出组件/Intent/网络配置；本地服务仅回环、无 token 泄漏；分析/遥测开关审计；法律/第三方声明/许可证合规测试；F-Droid/Play 扫描项 |
| M5 | 发布验收 | 迁移矩阵“通过”签核；已知限制文档；原生验收门 G1–G6 证据完整；Release Notes 与回滚演练 |

## 5. 结论、未验证与限制

1. 当前树已按 ADR-0006 完成 Orca Runtime 集成路线清理：删除双 Runtime 模块/模型/依赖/专属文档与验收项；原生三 Agent、Bots、群聊、远程连接、会话/事件/工具/Artifact/Memory/后台任务/持久化全部保留；模块边界、构建与受影响测试验证通过。
2. 未验证/待继续：真实三 Agent 凭据端到端闭环（OpenCode API Key/OAuth、Codex OAuth/API Key、Antigravity 授权码）、ARM64 真机与多 Android 版本矩阵、真实多 Bot 后台计时/通知/审批、ADB/无障碍/悬浮窗/唤醒词真机、GitHub 完整登录、旧非核心设置逐项签核；Windows 全量单测既有宿主失败仍需 Linux CI 归因。
3. 本次清理未运行 adb/模拟器，未修改产品 UI/v1 页面/designsystem 源码与资源；无新增第三方依赖，移除双 Runtime 专属依赖 `com.goterl:lazysodium-android:5.1.0` 与 `net.java.dev.jna:jna:5.17.0`（`jna:5.18.1` 仍由 Vosk 传递保留）。

## 10. Orca 清理验证与工程指标（2026-12-20）

> 本节 10.1–10.4 记录清理提交 `ee80d2e` 相对 `6fbab60` 的纯清理结果；最终 v4 交付（含 10 项 UI/Bot/群聊整改与独立审计测试补强提交 `f51a848`）的 APK/指标/性能/真实设备验证见 §10.5 与 [14](14-v4-feedback-acceptance.md)。

### 10.1 指标口径与对比

口径：
- **Gradle 模块**：`settings.gradle.kts` 中 `include(...)` 的模块数量。
- **Git 跟踪源码文件**：`git ls-files` 中 `.kt` + `.kts` + `.java` 文件数（另列总跟踪文件数）。
- **`.kt` 有效代码行**：所有 Git 跟踪 `.kt` 文件中去除空行、`//`/`/* */`（含嵌套块注释）注释后的代码行（词法扫描，脚本见清理报告 `metrics.py`）。
- **外部依赖**：`:app:dependencies --configuration fdroidDebugRuntimeClasspath -Pandcode.fdroidBuild=true --console=plain` 输出中唯一 `group:artifact:version` 坐标数。
- **APK 大小**：`.\gradlew.bat :app:assembleFdroidDebug "-Pandcode.fdroidBuild=true" --console=plain` 产物字节数。

| 指标 | 清理前（`6fbab60`） | 清理后 | 变化 |
| --- | --- | --- | --- |
| Gradle 模块数 | 9（含 `:runtime:api`、`:runtime:orca`） | 7（`:app`、`:agentdisplay`、`:benchmark`、`:core:model`、`:core:common`、`:core:designsystem`、`:feature:shell`） | −2 |
| Git 跟踪文件总数 | 1049 | 1005 | −44 |
| 源码文件（`.kt/.kts/.java`） | 847（`.kt` 814 / `.kts` 11 / `.java` 22） | 806（`.kt` 775 / `.kts` 9 / `.java` 22） | −41 |
| `.kt` 文件数 / 有效代码行 | 814 / 175,869 | 775 / 163,913 | −39 / −11,956 |
| `app` 依赖块直接项目依赖 | 6（含 `:runtime:api`、`:runtime:orca`） | 4（`:core:model`、`:core:common`、`:core:designsystem`、`:feature:shell`） | −2 |
| `fdroidDebugRuntimeClasspath` 外部依赖坐标 | 238 | 236 | −2（`com.goterl:lazysodium-android:5.1.0`、`net.java.dev.jna:jna:5.17.0`） |
| APK 大小（同命令 worktree 构建） | 38,017,951 字节 | 38,017,692 字节 | −259 字节（压缩条目负载 37,897,928 → 37,294,250，−603,678；条目 666 → 662，移除 `libsodium.so` 2 项；ZIP 对齐元数据差异抵消部分体积） |
| 清理前 v4 历史基线 APK（参考） | 40,517,595 字节（SHA-256 `71DD97AF...6710A`，与 worktree 构建条目压缩负载一致，打包元数据不同） | — | — |

### 10.2 可复现命令

```powershell
$env:JAVA_HOME='D:\Program\Android\jdk-17'
$env:Path="C:\Users\14500\AppData\Local\Temp\opencode\python312;$env:Path"

# 构建与单元测试
.\gradlew.bat verifyV1ModuleBoundaries :core:model:test :core:common:test `
  :core:designsystem:test :feature:shell:test `
  :app:assembleFdroidDebug "-Pandcode.fdroidBuild=true" --console=plain
.\gradlew.bat :app:testFdroidDebugUnitTest "-Pandcode.fdroidBuild=true" --console=plain
python scripts/verify_v1_module_boundaries.py

# 依赖统计输入
.\gradlew.bat :app:dependencies --configuration fdroidDebugRuntimeClasspath `
  "-Pandcode.fdroidBuild=true" --console=plain > deps.txt

# 指标脚本（见清理报告 D:\Workspace\Orca\MCode\v4-baseline\metrics.py）
python metrics.py --repo <worktree> --deps-file deps.txt `
  --apk app\build\outputs\apk\fdroid\debug\app-fdroid-debug.apk --label after
```

### 10.3 清理内容与验证结果

- 删除 `runtime/api`、`runtime/orca` 全部源码/测试/构建脚本；从 `settings.gradle.kts`、`app/build.gradle.kts` 移除声明与依赖。
- `core:model`：移除仅服务双 Runtime/Orca 的模型（`RuntimeBackendKind`/`RuntimeEngineMode`/`RuntimeBackendRef`/`ConversationRef`/`ConversationStatus`/`ConversationSummary`/`UserTurn`/`SessionOptionsPatch`/`ConversationEvent`/`ToolPhase`/`TurnOutcome`/`RuntimeLifecycleState`/`RuntimeHealth`/`RuntimeLeaseKind`/`AgentRuntimeCapabilities`/`CapabilitySupport`/`Capability`），删除 `RuntimeHealth.kt`、`AgentRuntimeCapabilities.kt`、`ConversationModels.kt`；保留产品使用的 `ConversationId`（移至 `ConversationId.kt`）、`AgentKind`、`Bot*`、`BotGroup*`；`AccountModels.kt` 移除 `UsageSource.ORCA_ACCOUNTS_RPC`，保留通用账号/用量模型。
- `core:common`：`SecretRedactor` 移除 `orca://pair` 专项规则；保留并通过通用 Bearer/Basic、查询参数、JSON 字段、键值密钥脱敏测试（清理时 5 项；v4 独立审计补强 Basic 与键值显式断言后 7 项）。
- `scripts/verify_v1_module_boundaries.py`：移除双 Runtime 规则，扩展校验剩余 7 个真实模块的项目依赖白名单、纯 JVM 边界与 feature 源码边界；**19 passed, 0 failed**。
- 文档：删除原 `docs/v1/02`、`docs/v1/10` Orca 专属文档；新增 `docs/v1/adr/0006-native-runtime-only.md`；更新 `docs/v1/README`、01/03/04/05/06/07/08/09/11/12/13、ADR-0001…0005、根 README 中的 Orca 路线/R1 目标/验收项；保留有效原生验收项。
- 构建与测试结果（清理提交时点）：`:app:assembleFdroidDebug` 成功；模块边界 19/0；`core:common` 5/0、`core:designsystem` 23/0、`feature:shell` 52/0、`core:model` NO-SOURCE；`:app:testFdroidDebugUnitTest` 2942 tests / 75 failed / 51 skipped（全部既有 Windows 宿主失败类别，受影响面 0 失败，无新增失败）。最终 v4 交付复测见 §10.5。

### 10.4 残留引用检索

全仓（排除 `.git`、构建产物）检索 Orca 相关引用后，产品源码/构建脚本/资源/测试中只存在 `errorCategory`、`SelectorCard`、`waitForUpOrCancellation` 等大小写不敏感子串误报；`SecretRedactorTest` 已移除 Orca 示例文案。Orca 仅保留在 ADR-0006、ADR-0002（已废止历史记录）及文档中明确标记的“路线已终止/历史由 Git `6fbab60` 保留”说明处，不构成运行入口、依赖、配置或打包资源。

### 10.5 v4 最终交付复测与同条件性能（2026-12-20）

- **最终代码/APK**：`f51a848`；主树重新干净打包（避免增量 ZIP 旧填充）得到 `37,411,828` 字节，SHA-256 `BE65479E64D174BB89A81763C6FA510CF1D9CE1603D91403DD024DCE212B45EA`；`apksigner verify` v2 通过、`zipalign -c -v 4` 通过。
- **最终源码/依赖指标**（同 §10.1 口径）：模块 7；Git 跟踪总文件 1006；源码文件 `.kt/.kts/.java` 807（.kt 776 / .kts 9 / .java 22）；`.kt` 有效 LOC 163,989；`app` 依赖块直接项目依赖 4（全部 `project(...)` 引用 6）；`fdroidDebugRuntimeClasspath` 外部依赖 236；APK 37,411,828 字节（相对调整前 v3 交付 APK 40,517,595 字节减少 3,105,767 / −7.66%；相对同命令 fresh 基线 38,017,951 减少 606,123 / −1.59%）。
- **最终自动化**：边界 19 PASS；`core:model` NO-SOURCE、`core:common` 7/0、`core:designsystem` 23/0（debug+release）、`feature:shell` 52/0（debug+release）；app 全量 2947 tests / 75 failed / 0 errors / 51 skipped（75 项均为既有 Windows 宿主失败，无新增失败）；app 定向过滤 403 tests / 0 failed / 1 skipped；隔离 AVD `MCode_Test_API37` Shell connected 17/17、App 冒烟 1/1 通过。
- **同条件性能**（隔离 AVD `MCode_Test_API37`，相同数据状态：OpenCode 1.19.6、Onboarding 完成、2 Bot + 1 群聊；force-stop 冷启动 5 次，Home idle 12s 后 `meminfo` 3 次）：基线 APK（40,517,595 字节）冷启动 TotalTime `2407/2215/2253/2074/1989 ms`（中位 2215 ms，均值 2187.6 ms）→ 最终 APK `2080/2061/2147/2010/2151 ms`（中位 2080 ms，均值 2089.8 ms，均值 −4.5%，中位 −6.1%）；空闲 TOTAL PSS 中位 `127,417 → 126,745 KB`（−672 KB / −0.5%），TOTAL RSS 中位 `252,400 → 251,840 KB`（−560 KB）。原始输出见 `v4-baseline/perf-*.txt` 与证据目录。
- **真实设备数据保留**：`emulator-5554` 仅 `adb install -r`；设备内 APK 哈希与最终 APK 一致；`files/bots/bots.json`（3847B）、`groups.json`（9641B）、`shared_prefs`、artifacts/catalog-cache/runtime 保留；Home 不重弹 Onboarding，保留 Bot 1/2(Codex) 与群聊 `ql`；详见 [14](14-v4-feedback-acceptance.md) §12 与证据目录 `v1-evidence-20261220-v4`。
- **独立二次审计**：清理提交 `ee80d2e` 获 **PASS WITH NOTES**；两处 P3（ADR-0001 相对链接、`SecretRedactorTest` Basic/键值显式断言）已在 `f51a848` 修复并复测通过。未验证项（真实凭据三 Agent E2E、真实多 Bot 有凭据回合、ARM64/多 Android 版本矩阵等）继续在 06/07/14 §14 披露。

## 11. v5 最终验收与测试、性能、真实设备记录（2026-12-20）

> 本轮反馈 7 项逐项验收、根因、实现与证据索引见 [15-v5-feedback-acceptance.md](15-v5-feedback-acceptance.md)；证据目录 `D:\Workspace\Orca\MCode\v1-evidence-20261220-v5\`。

### 11.1 最终构建与测试

- **最终 APK**：`app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk`，`37,459,004` 字节，SHA-256 `D8132ABC0FFCC286A50A62A02EE9595597B131809E3CDB5CCE3203AD90A443CF`；`apksigner verify` v2 通过。
- **模块边界**：`python scripts/verify_v1_module_boundaries.py` 19 passed / 0 failed（PASS）。
- **模块单测**：`:core:common:test` 7/0；`:core:model:test` NO-SOURCE；`:core:designsystem` testDebugUnitTest 23/0、testReleaseUnitTest 23/0；`:feature:shell` testDebugUnitTest 52/0、testReleaseUnitTest 52/0。
- **app 全量单测**：`:app:testFdroidDebugUnitTest` **2951 tests / 75 failed / 0 errors / 51 skipped**。75 项为既有 Windows 宿主环境失败（终端/进程树误报、符号链接/文件权限、路径长度等，与 v4 基线同类且 0 新增失败）；较 v4 2947 增加 4 项（`FileTypeIconTest` 3 + `V1RecentSessionsTest` 1），新增测试全部通过；未删除或降低有效测试标准。
- **app 定向单测**：`--tests "com.movn.mcode.v1.*" --tests "com.yugahashimoto.andcode.feature.workspace.*"` **268 tests / 0 failed / 0 errors**。
- **隔离 AVD connected**（`MCode_Test_API37`，5556）：`:feature:shell:connectedDebugAndroidTest` **17/17 通过**；`:app:connectedFdroidDebugAndroidTest` **1/1 通过**。
- **隔离 AVD 真实流程**：API 37 x86_64 全新安装最终 APK，完成 Onboarding 并安装 OpenCode 1.19.6；验证未授权首页提示与新建对话权限拦截 → 系统授权 → 自动新对话 → Download 会话可见 → 侧边栏隐藏 Bot/群聊 → 群聊上下滑动 → 群聊 `@` 成员插入后光标置尾（`@代码审查 A`）→ 多类型交付图标同屏/交付记录库。

### 11.2 同条件性能实测（隔离 AVD `MCode_Test_API37`，OpenCode 1.19.6 + Onboarding 完成 + 2 Bot + 1 群聊）

| 指标 | v4 基线 `e502b7a` APK（与 v4 交付同哈希） | v5 最终 APK | 变化 |
| --- | --- | --- | --- |
| APK 大小 | 37,411,828 字节 | 37,459,004 字节 | +47,176 字节（+0.13%） |
| 冷启动 TotalTime（5 次中位） | 第 1 轮 2838 ms；第 2 轮 2865 ms | 2851 ms（`2984/2952/2845/2851/2754 ms`，均值 2877.2 ms） | 处于基线两轮区间，基本持平 |
| 空闲 TOTAL PSS（idle 12s，3 次中位） | 第 1 轮 137,993 KB；第 2 轮 137,539 KB | 138,879 KB（135.6 MiB） | +约 0.8%（约 1.1 MB） |
| 空闲 TOTAL RSS（3 次中位） | 第 1 轮 254,128 KB；第 2 轮 254,112 KB | 255,428 KB（249.4 MiB） | +1,316 KB（+0.5%） |

原始输出：`perf-v4-base.txt`、`perf-v4-base-r2.txt`、`perf-v5-final.txt`。动效实现说明与代码级性能约束见 15 §5。

### 11.3 真实用户模拟器 `emulator-5554` 保留数据验证

- 仅执行最终 APK 的 `adb install -r`；安装前后 `files/bots`（bots.json 3994 B / groups.json 10577 B）、`files/artifacts`、`files/catalog-cache`、`files/runtime` 顶层、`shared_prefs`（Onboarding completed=true、secure settings、continuity、drafts、effort 等）清单完全一致（`real-device-v5-before-listing.txt` / `real-device-v5-after-listing.txt`）。
- 设备内 `base.apk` SHA-256 = `d8132abc0ffcc286a50a62a02ee9595597b131809e3cdb5cce3203ad90a443cf`，与最终交付 APK 一致。
- 启动不重弹 Onboarding；Home/Bots（2 Bot + 开发小组群聊）/侧边栏（仅普通会话，无 Bot/群聊条目）已截图/XML 验证：`real-device-v5-home.png/.xml`、`real-device-v5-sidebar.png/.xml`。
- 真实设备保持未开启 `MANAGE_EXTERNAL_STORAGE`；最终 APK 首页显示新的共享存储权限提示条，用户点击「授予权限」一次后即可启用 `/sdcard/Download` 工作区（未在真实设备上代替用户授权或创建新会话）。
