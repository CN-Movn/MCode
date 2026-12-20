# MCode 架构说明

MCode 是单 Activity 的 Jetpack Compose Android 应用（`applicationId = com.movn.mcode`，`minSdk = 26`，`compileSdk = 36`）。应用采用本地优先设计：对话与会话状态来自本机或用户自建的运行时服务，凭据保存在 Android Keystore 保护的本机存储中。

## 模块划分

| 模块 | 说明 |
|---|---|
| `:app` | 应用入口、依赖装配、业务逻辑、页面（`com.movn.mcode.v1.*` 与既有 `com.yugahashimoto.andcode.*` 代码）、资源与测试 |
| `:core:model` | 纯 Kotlin 领域模型（无 Android 依赖） |
| `:core:common` | 纯 Kotlin 通用工具，如日志/文本脱敏 |
| `:core:designsystem` | Compose 设计系统：颜色 Token、字体、主题、通用组件与 Agent 品牌图标 |
| `:feature:shell` | 应用外壳：Home / Bots / More 三 Tab、侧边栏、统一模型选择器 |
| `:agentdisplay` | 后台 Agent 显示辅助 APK（由应用按需推送到设备） |
| `:benchmark` | Baseline / Startup Profile 生成模块 |
| `runtime_tools` / `scripts` | 运行时资源锁文件、Termux 构建配方、资源准备与模块边界校验脚本 |

模块依赖方向由 `scripts/verify_v1_module_boundaries.py`（Gradle 任务 `verifyV1ModuleBoundaries`）约束：`core:model` 与 `core:common` 保持纯 JVM，`core:designsystem` 和 `feature:shell` 不直接引用应用实现。

## 应用入口与装配

- `AndCodeApplication`：创建并装配运行时注册表、目录/活动/用量仓库、本地运行时管理器、通知、定时任务、Bot 存储、MCP 桥与可选诊断服务。
- `MainActivity`：单一 launcher Activity，处理通知 Deep Link 并托管 `MCodeV1App`。
- `MCodeV1App`：导航根，负责 Onboarding 门控、三 Tab 外壳、Home 与 Bot 两套独立聊天上下文、模型选择事务及各子页面路由。

## 运行时与数据层

- **运行时目标**：`RuntimeTarget` 抽象本机 PRoot 运行时（OpenCode ACP、Codex `app-server`、Antigravity CLI）与远程 OpenCode 后端；`RuntimeRegistry` 维护目标注册与当前选择。
- **会话与活动状态**：`RuntimeCatalogRepository` 管理模型/Agent 目录与分页会话；`RuntimeActivityRepository` 聚合流事件、权限请求、问题与运行状态；`ChatViewModel` 承载单个聊天上下文的会话、流式消息、草稿与交付卡片状态。
- **交付物**：`TurnArtifactEventInterpreter` 解析每轮工具事件，`TurnArtifactsRepository` 与会话时间线关联并保存交付快照。
- **Bots**：`BotRepository` 与 `BotGroupRepository` 将 Bot、群聊和消息以 JSON 原子写入应用私有目录 `files/bots/`，保留备份与损坏隔离。
- **定时任务**：`ScheduleRepository` 持久化计划与运行记录，`ScheduleManager` / `ScheduleExecutionService` 通过 Alarm 与前台服务执行，并支持绑定 Bot。
- **设置与凭据**：`SecureSettingsRepository` / `EncryptedPreferences` 使用 Android Keystore 加密敏感配置；普通偏好、草稿、会话续接与模型记忆保存在应用私有 `SharedPreferences`。

## 设备集成

- 内置 MCP 桥（设置、日程、交付、浏览器、Android 设备控制）通过工作区私有目录文件与 guest 运行时通信，受前台状态与工作租约门控。
- 语音输入/唤醒词/TTS、悬浮待办、快捷输入小组件、通知与无障碍/通知监听服务均为显式开启的可选能力。

## 构建变体

- `fdroid`：开源构建，不包含 Google 服务/Firebase；使用 `-Pandcode.fdroidBuild=true` 构建。
- `github`：GitHub Release 分发构建，包含可选的 Firebase 分析/崩溃上报（默认关闭）。
- `play`：Google Play 合规构建，`targetSdk = 36`，通过 flavor manifest 移除受限权限与服务。

公开文档索引见 [README.md](../README.md)。
