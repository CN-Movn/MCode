# ADR-0001：Compose 原生前端与 MCode 自有设计系统

- 状态：**已接受（2026-12-20，含三 Tab 壳、10 个更多卡片、仅浅色/深色/跟随系统）**
- 日期：2026-12-20
- 决策者：MCode 维护者（用户）
- 相关文档：[04-ui-ux-design-system.md](../04-ui-ux-design-system.md)、[06-risk-register.md](../06-risk-register.md)

## 背景

- MCode 当前是 Kotlin + Jetpack Compose 原生应用（单 Activity、Material3、Navigation Compose），已有大量 Compose UI 测试、仪器测试、无障碍/多语言/主题/字体缩放基础与 Baseline/Startup Profile 工程。
- 目标是参考 ChatGPT Mobile 的极简视觉与交互，并参考 Orca 的多 Agent 产品能力，而不是做一个 Orca 的移动端皮肤。
- Orca 官方移动端是 Expo/React Native 应用，并大量依赖由宿主下发的 Web UI bundle；它不是 Kotlin/Compose 实现，与现有 MCode 的 Android 集成、测试与构建体系不兼容。
- 当前 UI 为 Mist Glass 多主题、单页长设置、首页承载所有入口，缺少底部三 Tab、Bots、更多网格和统一账号中心；现有文件存在千行级 Composable 与状态耦合，继续局部换肤无法达到 v1.0 目标。

## 决策

1. v1.0 前端**继续采用 Kotlin + Jetpack Compose 原生实现**，不引入 React Native、Flutter、WebView 作为主 UI 容器，也不移植 Orca Mobile UI。
2. 建立 MCode 自有设计系统模块 `:core:designsystem`：
   - 语义 Token（颜色、字体、间距、圆角、动效、尺寸）与浅色/深色/跟随系统三态；
   - 黑/白/灰为主、少量强调色（MCode Blue + 分类图标小面积色 + 状态语义色）；
   - 统一组件：悬浮圆形按钮、胶囊输入框/底部导航、圆角卡片、半透明模糊侧边栏、Bots 行、订阅额度卡、活动行、交付卡、弹层/空错过期态等；
   - 完整浅色/深色、动态字号、TalkBack、RTL、折叠屏/平板适配从组件层提供。
3. 信息架构改为三个根入口（主页 / Bots / 更多）+ 全局侧边栏；各 Tab 拥有独立返回栈；具体页面与交互见文档 04。
4. 页面按 `:feature:*` 拆分并渐进迁移：先新壳与核心组件，再逐项替换旧页面，旧路由在过渡期由新壳桥接；不同时维护两套 UI 实现。
5. 旧的 7 套配色/动态取色不再作为 v1.0 产品主题（用户已确认仅保留浅色/深色/跟随系统）；旧主题偏好按文档 03 的映射迁移，不提供经典主题可选外观。
6. Orca 品牌资产不复用；MCode 自有名称、图标、占位文案与品牌标识。

## 备选方案

| 方案 | 结论 | 理由 |
| --- | --- | --- |
| 继续现有 Compose UI 做局部换肤 | 否决 | 无法解决信息架构、组件不一致、千行 Composable 与状态耦合问题 |
| 移植 Orca Mobile（RN + WebView/Web bundle） | 否决 | 技术栈冲突、包体/生命周期复杂、Android 原生集成与测试资产断裂、无法满足原生体验目标 |
| 新建独立 Compose 应用并一次性替换 | 否决 | 破坏现有稳定功能、数据迁移与发布连续性，风险不可控 |
| Compose 原生 + 自有设计系统 + 渐进模块化迁移 | **采纳** | 保留 Android 资产，达成 UI 2.0 目标，可并行开发与逐阶段回滚 |

## 后果

- 正面：复用现有 Compose 测试/主题/无障碍基础；UI 与 Runtime 路线解耦，可在 R1 进行时并行开发；设计系统统一后可快速扩展 Bots/订阅/更多页。
- 代价：需要完成一轮真实的重构（组件库、Shell、页面拆分、旧主题迁移、截图/无障碍/性能测试），不是换主题；必须严格按迁移矩阵验收避免功能退化。
- 风险与缓解：见 R-13、R-16；以组件规范、自动测试、旧功能逐项对照与性能基准控制。

## 验证

- 新 Shell/抽屉/主页/Bots/订阅/更多页满足文档 04 第 11 节验收清单；旧功能迁移矩阵全部有可达入口与回归结果。
- 浅/深/大字号/RTL/TalkBack/折叠屏与性能基准确认通过后，才允许移除旧 UI 兼容路由。
