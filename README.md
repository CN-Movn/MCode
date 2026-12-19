<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="MCode icon" />
</p>

<h1 align="center">MCode</h1>

<p align="center">
  <a href="https://github.com/CN-Movn/MCode/releases/latest"><img src="https://img.shields.io/github/v/release/CN-Movn/MCode" alt="Release" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/CN-Movn/MCode" alt="License: MIT" /></a>
  <a href="https://github.com/CN-Movn/MCode/releases/latest"><img src="https://img.shields.io/github/downloads/CN-Movn/MCode/total" alt="Downloads" /></a>
  <a href="https://github.com/CN-Movn/MCode/issues"><img src="https://img.shields.io/github/issues/CN-Movn/MCode" alt="Issues" /></a>
</p>

**MCode 是一个本地优先的 Android AI 编程 Agent 客户端：在手机上运行或连接编程智能体，用触屏原生界面完成对话、代码审查、终端操作与自动化任务。**

MCode 基于 [AndCode](https://github.com/yuga-hashimoto/and-code)（MIT License）修改而来，是一个独立维护的衍生项目，并非 AndCode 官方版本。

---

## 核心特性

- **本地运行 Agent**：通过应用内自动配置的 PRoot Linux 环境，在设备上运行 OpenCode、OpenAI Codex 与 Google Antigravity。
- **远程 OpenCode**：连接局域网、Tailscale 或反向代理后的 OpenCode 服务，并支持对话中途在本地/远程运行时之间切换。
- **原生 Compose 界面**：基于 Kotlin / Jetpack Compose，支持流式输出、工具调用时间线、文件 diff、PR 状态卡片与多语言 UI。
- **侧边栏（本仓库重点增强）**：
  - 点选顶部项目标签即可只查看该项目下的会话，支持“全部项目”与再次点击取消筛选；筛选后“新建聊天”会在所选项目内创建会话。
  - 置顶会话区与中文文案“置顶 / 已置顶 / 取消置顶”。
  - 排序支持“最近活跃”和“手动排序”，排序模式与手动顺序持久化保存。
  - 手动排序时可拖动右侧手柄，卡片跟随手指、其他行让位，松手后平滑落位；长按菜单也支持上移/下移。
  - 默认隐藏裸 `/workspace` 虚拟项目，仅保留 `Download` 与用户实际项目。
- **每轮改动与交付卡片**：自动汇总每轮对话产生的文件变更与交付产物，便于在聊天中直接查看和预览。
- **工作区与终端**：文件编辑、语法高亮、Diff 查看、内嵌终端与实时预览/访客浏览器。
- **效率功能**：定时任务、语音输入/唤醒词/朗读、桌面快捷小组件、通知与可选 Android 设备控制 MCP。
- **本地优先与凭据保护**：连接配置与 API Key 使用 Android Keystore 加密存储；MCode 没有收集提示词或凭据的后端服务。部分第三方能力与模型按需下载，不随 APK 捆绑。

## 支持的 Agent

| Agent | 本机 PRoot 运行 | 远程 PC | 说明 |
|------|:--------------:|:------:|------|
| [OpenCode](https://github.com/anomalyco/opencode) | 是 | 是（OpenCode HTTP Server） | 默认安装的本地 Agent |
| [OpenAI Codex](https://github.com/openai/codex) | 是 | 否 | 使用 Codex 官方 `app-server` |
| [Google Antigravity](https://github.com/google-antigravity/antigravity-cli) | 是 | 否 | 使用 Debian Bookworm rootfs 运行官方 CLI |

> 使用这些 Agent 需要你自己的对应账号或 API Key。MCode 不提供、转售或共享任何第三方账号、额度或模型访问权限。

## 下载安装

从 GitHub Releases 下载最新 APK：

- **最新版本**：https://github.com/CN-Movn/MCode/releases/latest
- **当前版本**：`0.1.6`
- **安装包命名**：`MCode-universal-<版本>.apk`，当前发布包为 `MCode-universal-0.1.6.apk`（同时包含 `arm64-v8a` 与 `x86_64` 原生库）
- **支持架构**：`arm64-v8a`、`x86_64`
- **系统要求**：Android 8.0（API 26）及以上
- **Android 包名**：`com.movn.mcode`

安装后打开应用，按引导安装本地运行时，或直接在“工作区”添加远程 OpenCode 连接。首次安装本地运行时需要联网下载 Alpine/Debian 基础环境和官方 Agent 二进制文件，下载源与许可证见第三方声明。

## 从源码构建

环境要求：

- JDK 17
- Android SDK（compileSdk 36）
- Python 3（首次构建会准备运行时资源）
- 首次构建需要网络下载 Termux 相关资源

F-Droid 开源构建（不依赖 Google 服务，推荐）：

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

运行测试：

```bash
./gradlew :app:testFdroidDebugUnitTest "-Pandcode.fdroidBuild=true"
```

### 可选的 Firebase / 签名配置

本仓库**不包含**任何签名密钥、`local.properties`、`app/google-services.json` 或真实 API Key：

- `app/google-services.json` 已加入 `.gitignore`。仅在需要自行构建 `github`/`play` flavor 的 Firebase 功能时，在本地放入你自己的配置文件（无需提交）。
- 发布签名通过环境变量或本地未跟踪配置提供：`AND_CODE_STORE_FILE`、`AND_CODE_STORE_PASSWORD`、`AND_CODE_KEY_ALIAS`、`AND_CODE_KEY_PASSWORD`。
- 如果未使用 `-Pandcode.fdroidBuild=true` 且没有本地 `google-services.json`，构建会自动跳过 Firebase/Crashlytics 插件；F-Droid 构建始终不包含 Firebase。

## 仓库结构

```text
app/                 Android 主应用源码、资源、单元测试与仪器测试
agentdisplay/        后台 Agent 显示辅助 APK 源码
benchmark/           Baseline Profile 基准模块
runtime_tools/       运行时资源锁文件与 Termux 资源脚本
scripts/             运行时资源准备与构建辅助脚本
docs/                架构、安全与开发文档
THIRD_PARTY_LICENSES/ 第三方许可证原文
```

本仓库只保留应用关键代码、构建脚本、运行时资源脚本与必要文档；不包含上游营销网站、商店截图、`fastlane` 元数据、签名密钥、Firebase 配置或本地环境文件。

更多文档：

- [本地运行时](docs/LOCAL_RUNTIME.md)
- [Codex 本地运行时](docs/CODEX.md)
- [Antigravity 本地运行时](docs/ANTIGRAVITY.md)
- [ACP 协议支持](docs/ACP.md)
- [Agent Display](docs/AGENT_DISPLAY.md)
- [内嵌预览](docs/INLINE_PREVIEW.md)
- [认证与数据流](docs/AUTHENTICATION_AND_DATA_FLOW.md)
- [v1.0 架构升级文档中心](docs/v1/README.md)（阶段 0：源码审查、Orca 可行性研究与总体设计）

## 隐私与安全

- 本仓库和应用均不要求你的私人账号信息；连接配置、API Key 与 GitHub Token 使用 Android Keystore 加密保存在本机。
- 不要将签名文件、`local.properties`、`google-services.json`、`.env` 或真实 Token 提交到仓库。
- 本地 PRoot 运行时是兼容性环境，不是完整安全沙箱。全权限模式、设备控制 MCP、访客浏览器控制等能力默认关闭，请只在可信仓库与提示词下开启。
- 远程 OpenCode 服务请仅在局域网、Tailscale 或 HTTPS 反向代理后使用，不要把 `4096` 端口直接暴露到公网。
- 发现安全问题请按 [SECURITY.md](SECURITY.md) 私下报告，不要直接公开漏洞细节。

## 与 AndCode 的关系及许可证

- **上游项目**：[AndCode](https://github.com/yuga-hashimoto/and-code)
- **许可证**：MIT License，原始版权声明保留在 [LICENSE](LICENSE)（`Copyright (c) 2026 AndCode contributors`）
- **衍生说明**：MCode 在上游代码基础上修改了应用名称、包名（`com.movn.mcode`）、图标与功能；MCode 的自身源代码采用 MIT licensed 许可，详见 [LICENSE](LICENSE) 与 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- **非关联声明**：MCode is not affiliated with OpenCode, Anthropic, Google, OpenAI, or the AndCode maintainers.
- 第三方 CLI、运行时及其下载组件适用各自许可证与条款，详见 [THIRD_PARTY_LICENSES](THIRD_PARTY_LICENSES)、[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)、[THIRD_PARTY_SERVICES.md](THIRD_PARTY_SERVICES.md)、[TRADEMARKS.md](TRADEMARKS.md)、[PRIVACY.md](PRIVACY.md) 与 [TERMS.md](TERMS.md)。

## 反馈与贡献

- 问题反馈：https://github.com/CN-Movn/MCode/issues
- 贡献指南：[CONTRIBUTING.md](CONTRIBUTING.md)
- 行为准则：[CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)

欢迎提交问题、兼容性反馈与改进代码。
