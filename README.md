<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="104" alt="MCode icon" />
</p>

# MCode

**本地优先的 Android AI 编程 Agent 客户端**

MCode 将完整的本地编程 Agent 工作流带到 Android 手机与平板：在设备内的 PRoot Linux 环境中运行 OpenCode、OpenAI Codex 与 Google Antigravity，并通过原生 Jetpack Compose 界面完成对话、任务编排、代码审阅、文件交付与终端操作。

> Android 8.0+ · arm64-v8a · Kotlin / Jetpack Compose · 本地运行

---

## 功能概览

### Agent 与对话

- **本地运行 Agent**：在设备内安装并运行 OpenCode（ACP）、OpenAI Codex（`app-server`）与 Google Antigravity（官方 CLI），提供 Onboarding 安装引导、环境修复与更新管理。
- **完整对话体验**：流式回复、工具调用时间线、权限审批、问题卡片与上下文用量展示。
- **统一模型配置**：集中切换 Provider、模型、Agent、思考强度、Fast 模式与自动接受权限，并按运行时记忆上次选择。
- **快捷命令面板**：输入 `/` 快速访问模型、工作区、MCP、历史会话、最近改动与技能等入口。

### 工作区与交付

- **本地工作区**：直接使用手机文件夹或应用工作区，支持文件浏览、搜索、编辑与 Git / Worktree 管理。
- **每轮改动卡片**：自动汇总一轮对话中的写入、修改与删除文件，展示状态和增删行数，点击即可查看 unified diff。
- **交付卡片与不可变快照**：Agent 通过内置 `present` 工具交付文件时立即保存快照与 SHA-256 校验值，之后原文件被修改或删除也不影响预览、另存、分享与定位。
- **独立终端**：从“更多”页面直接启动交互式 Shell，支持 PTY、窗口尺寸同步、快捷按键与本地服务端口发现。

### Bots 与自动化

- **Bots 与群聊**：持久化 Bot 角色、指令、记忆版本与独立会话；支持 Orca 风格吉祥物头像、背景色、装扮与自定义相册图片；群聊采用总管 Bot 统筹模式——总管拆解任务、派发给成员、检查汇报并按需进行多轮跟进，完成后交付结果，轮次由 Agent 自行决定。
- **定时任务**：为会话或 Bot 配置计划任务，在后台按设定时间自动执行。
- **MCP 扩展**：管理自定义 MCP 服务，内置浏览器、定时任务、设置、交付与 Android 设备控制等 MCP 能力。

### 移动端体验

- **三 Tab 应用外壳**：主页 / Bots / 更多，配合全局侧边栏会话管理、置顶、归档与手动排序。
- **原生界面与主题**：支持浅色、深色与跟随系统主题，提供悬浮待办、快捷输入小组件、应用内文件预览与内嵌浏览器。
- **语音能力**：支持语音输入、唤醒词与朗读（语音模型按需下载，不随 APK 打包）。

### 本地优先与隐私

- 连接配置、API Key 与 GitHub Token 使用 Android Keystore 加密保存在本机。
- MCode 不运营收集提示词、代码或凭据的后端服务；分析与崩溃上报默认关闭，需用户主动开启。

---

## 支持的 Agent

| Agent | 本机 PRoot 运行 | 说明 |
|------|:--------------:|------|
| [OpenCode](https://github.com/anomalyco/opencode) | 是 | 默认安装的本地 Agent，支持 ACP 协议 |
| [OpenAI Codex](https://github.com/openai/codex) | 是 | 使用 Codex 官方 `app-server` |
| [Google Antigravity](https://github.com/google-antigravity/antigravity-cli) | 是 | 使用 Debian Bookworm rootfs 运行官方 CLI |

> 使用这些 Agent 需要你自己的对应账号或 API Key。MCode 不提供、转售或共享任何第三方账号、额度或模型访问权限。

---

## 下载安装

从 GitHub Releases 获取最新 APK：

- **最新版本**：https://github.com/CN-Movn/MCode/releases/latest
- **当前版本**：`1.0.23`
- **下载**：[MCode-1.0.23-arm64-v8a.apk](https://github.com/CN-Movn/MCode/releases/download/v1.0.23/MCode-1.0.23-arm64-v8a.apk)（versionCode `118`）
- **发布架构**：仅提供 `arm64-v8a`，适用于支持 64 位 ARM 的 Android 手机和平板
- **系统要求**：Android 8.0（API 26）及以上
- **Android 包名**：`com.movn.mcode`

安装包命名采用 `MCode-<版本>-<变体>.apk`，便于 Komi Store 等客户端识别版本与 ABI 变体。

### 首次使用

1. 安装 APK 并打开 MCode。
2. 按引导完成本地运行时安装（首次安装需要联网下载 Alpine / Debian 基础环境与官方 Agent 组件）。
3. 登录或配置自己的模型 Provider / API Key。
4. 选择工作区后即可开始对话，或从“更多”页面直接打开终端等工具。

---

## 从源码构建

环境要求：

- JDK 17
- Android SDK（compileSdk 36）
- Python 3（首次构建会准备运行时资源）
- 首次构建需要网络下载 Termux 相关资源

F-Droid 风味构建（不依赖 Google 服务）：

```bash
./gradlew :app:assembleFdroidDebug "-Pandcode.fdroidBuild=true"
```

Windows（PowerShell / CMD）：

```bat
gradlew.bat :app:assembleFdroidDebug "-Pandcode.fdroidBuild=true"
```

产物路径：

```text
app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk
```

运行单元测试：

```bash
./gradlew :app:testFdroidDebugUnitTest "-Pandcode.fdroidBuild=true"
```

### 签名与 Firebase 配置

本仓库**不包含**任何签名密钥、`local.properties`、`app/google-services.json` 或真实 API Key：

- `app/google-services.json`、`local.properties`、`*.keystore`、`*.jks`、构建产物与本地压缩包均已加入 `.gitignore`，无需也不应提交。
- 发布签名通过环境变量或本地未跟踪配置提供：`AND_CODE_STORE_FILE`、`AND_CODE_STORE_PASSWORD`、`AND_CODE_KEY_ALIAS`、`AND_CODE_KEY_PASSWORD`。
- 未使用 `-Pandcode.fdroidBuild=true` 且没有本地 `google-services.json` 时，构建会自动跳过 Firebase / Crashlytics 插件；F-Droid 构建始终不包含 Firebase。

---

## 项目结构

| 路径 | 内容 |
|------|------|
| `app/` | Android 主应用：入口、业务页面、设计系统、模型、资源、单元测试与仪器测试 |
| `agentdisplay/` | 后台 Agent 显示辅助 APK 源码 |
| `benchmark/` | Baseline Profile 基准模块 |
| `runtime_tools/` | 运行时资源锁文件与 Termux 构建配方 |
| `scripts/` | 运行时资源准备与报告脚本 |
| `docs/` | 架构、运行时、认证数据流与安全文档 |
| `THIRD_PARTY_LICENSES/` | 第三方许可证原文与 NOTICE 汇总 |

本仓库只保留应用源码、构建脚本、必要的运行时资源脚本与文档，不包含上游营销网站、商店截图、签名密钥、Firebase 配置或本地环境文件。

---

## 文档

- [架构说明](docs/ARCHITECTURE.md)
- [本地运行时](docs/LOCAL_RUNTIME.md)
- [Codex 本地运行时](docs/CODEX.md)
- [Antigravity 本地运行时](docs/ANTIGRAVITY.md)
- [ACP 协议支持](docs/ACP.md)
- [Agent Display](docs/AGENT_DISPLAY.md)
- [内嵌预览](docs/INLINE_PREVIEW.md)
- [认证与数据流](docs/AUTHENTICATION_AND_DATA_FLOW.md)

---

## 隐私与安全

- 本仓库和应用均不要求你的私人账号信息；连接配置、API Key 与 GitHub Token 使用 Android Keystore 加密保存在本机。
- 不要将签名文件、`local.properties`、`google-services.json`、`.env` 或真实 Token 提交到仓库。
- 本地 PRoot 运行时是兼容性环境，不是完整安全沙箱。全权限模式、设备控制 MCP 等能力默认关闭，请只在可信仓库与提示词下开启。
- 远程 OpenCode 服务请仅在局域网、Tailscale 或 HTTPS 反向代理后使用，不要把 `4096` 端口直接暴露到公网。
- 发现安全问题请按 [SECURITY.md](SECURITY.md) 私下报告，不要直接公开漏洞细节。

相关文档：[PRIVACY.md](PRIVACY.md) · [TERMS.md](TERMS.md) · [THIRD_PARTY_SERVICES.md](THIRD_PARTY_SERVICES.md)

---

## 许可证与上游关系

- **上游项目**：[AndCode](https://github.com/yuga-hashimoto/and-code)
- **上游许可**：AndCode 为 MIT licensed，原始版权声明保留在 [LICENSE](LICENSE)（`Copyright (c) 2026 AndCode contributors`）。
- **衍生说明**：MCode 在上游代码基础上修改了应用名称、包名（`com.movn.mcode`）、图标与功能。当前分支中，CN-Movn 有权授权的原创部分采用 MIT + NO CLAUDE（MITNC-1.0），允许符合条款的商业使用，并排除协议第 2 条规定的 Anthropic 等主体；历史版本已授予的许可仍然有效。详见 [LICENSE](LICENSE) 与 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- **非关联声明**：MCode is not affiliated with OpenCode, Anthropic, Google, OpenAI, or the AndCode maintainers.
- **第三方组件**：第三方 CLI、运行时及其下载组件适用各自许可证与条款，详见 [THIRD_PARTY_LICENSES](THIRD_PARTY_LICENSES)、[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)、[THIRD_PARTY_SERVICES.md](THIRD_PARTY_SERVICES.md)、[TRADEMARKS.md](TRADEMARKS.md)、[PRIVACY.md](PRIVACY.md) 与 [TERMS.md](TERMS.md)。

---

## 反馈与贡献

- 问题反馈：https://github.com/CN-Movn/MCode/issues
- 贡献指南：[CONTRIBUTING.md](CONTRIBUTING.md)
- 行为准则：[CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)

欢迎提交问题、兼容性反馈与改进代码。
