# Windows 宿主单测诊断

## v6 回归

使用 Gradle 项目指定的 JDK 17 运行全量测试，记录具体失败用例。不要依据宿主操作系统直接判定所有失败都可忽略。基线报告的 75 项失败包括实际失效的测试样本。

- `SubagentCardTest` 将间隔符 U+00B7 存成了“路”。`ToolOutputBoundTest` 将一个非 BMP 字符存成两个独立的 BMP 字符，失去了代理对边界覆盖。两个测试改用 Unicode 转义，保留精确字符串断言。
- `AgentSettingsBridgeTest` 曾以深色作为重置默认值。持久层 `SecureSettingsRepository` 和 `AppPreferences` 都以 `auto` 表示跟随系统。现在同时断言初始默认、单次写入和重置后的结果。
- 主机参数使用宿主文件路径，Android 客体参数仍为 POSIX 路径。测试对 PRoot 挂载参数的两侧分别核对，避免错误地将整个字符串替换分隔符。
- 在 Windows 上，`HostShell.kt` 从 PATH 中寻找真实的 sh 或 Git for Windows 附带的 usr/bin/sh.exe。只在创建的测试子进程中增加命令目录，不更改 Gradle、宿主全局环境或 Android 运行时。未找到 shell 时测试继续显式失败。

## 已确认的宿主差异

- 首轮 XML 中，20 个用例在创建符号链接时报告 Windows 权限不足。测试仍须验证目标文件不被改写或删除，不能以普通文件代替链接。
- 本机 JDK 17 的 `File.renameTo` 首次写入成功，但更名到已存在目标返回 false，读取仍为旧值。JBR 25 在同一文件系统上两次均返回 true，读取为新值。此差异可影响 MCP 配置、消息历史、用量台账和终端配置等覆盖写入。不要在产品代码中为通过单测而预先删除目标文件，这会削弱失败时的数据保护。
- Windows 中执行 sh 不会使宿主 JVM 打开 Linux 的 `/dev/null`，也无法使 Windows 的 `File.setExecutable` 等同于 POSIX 权限位。仍需在有真实 POSIX 权限、符号链接和空设备的 Linux 文件系统重跑全量测试。

原始日志、JDK 对照探针与失败明细分别见 v6 验收证据目录的 `tests.log`、`RenameProbe.java`、`rename-probe*.log` 与 `windows-before-tests.txt`。
