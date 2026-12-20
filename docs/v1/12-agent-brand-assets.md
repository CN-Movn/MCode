# 12 · Agent 品牌资产与 v3 设计系统统一

> 日期：2026-12-20；范围：`:core:designsystem` 颜色 Token/Material 映射、官方 Agent 品牌图标统一资源机制，以及 `V1AgentsRoute` / `V1SubscriptionsRoute` / `V1ProviderConnect` 的图标替换。
> 原则：**只使用真实官方来源资产，不 AI 生成、不手绘近似替代**；所有来源、版本/哈希、权利归属与使用限制均记录在本文与 `THIRD_PARTY_NOTICES.md` / `TRADEMARKS.md`。

## 1. 设计 Token 变更（黑 / 白 / 灰主强调系统）

`core/designsystem/.../theme/MCodeColors.kt` 将原来的亮蓝主强调色 `#0A84FF` / `#4DA3FF` 改为中性墨色/纸色系统，并保持语义成功/警告/错误与分类色有明确含义。所有对比度断言已在 `MCodeDesignTokensTest` 中自动化验证（关键文本/动作/状态对 ≥ 4.5:1，分类色在 `canvas` 与 `surfaceMuted` 上 ≥ 3:1）。

### 1.1 主强调与中性表面

| Token | 旧浅色 | 新浅色 | 旧深色 | 新深色 |
| --- | --- | --- | --- | --- |
| `accent` | `#0A84FF` | `#111114` | `#4DA3FF` | `#F5F5F7` |
| `accentPressed` | `#0070E0` | `#2C2C32` | `#78B8FF` | `#D8D8DE` |
| `onAccent` | `#FFFFFF` | `#FFFFFF` | `#06131F` | `#0B0B0D` |
| `accentSoft` | `#E7F2FF` | `#DEDEE3` | `#132B42` | `#32323A` |
| `userBubble` | `#D7E9F8` | `#EAEAEE` | `#17344C` | `#26262B` |
| `userBubbleText` | `#0D0D10` | `#0D0D10` | `#F1F7FF` | `#F5F5F7` |
| `focusRing` | `0x990A84FF` | `0x99111114` | `0xB34DA3FF` | `0xB3F5F5F7` |
| `textTertiary` | `#8E8E96` | `#6F6F77` | `#77777F` | `#8A8A93` |

未变的中性骨架：`canvas`、`surfaceMuted`、`surfaceRaised`、`surfaceStrong`、`cardBorder`、`divider`、`textPrimary`、`textSecondary`、`assistantBubble`、`codeSurface`、`scrim`。

### 1.2 语义状态色（保留色相，浅色提高对比度）

| Token | 旧浅色 | 新浅色 | 深色（不变） |
| --- | --- | --- | --- |
| `success` / `successSoft` | `#168A4A` / `#E7F6EE` | `#0E7A3F` / `#E7F6EE` | `#4CC38A` / `#132A20` |
| `warning` / `warningSoft` | `#B25E00` / `#FFF3E3` | `#9C5200` / `#FFF3E3` | `#F0A54A` / `#2F2415` |
| `error` / `errorSoft` | `#D13438` / `#FDECEC` | `#C0262B` / `#FDECEC` | `#FF6B6B` / `#331A1C` |

### 1.3 分类图标色（保留分类区分，浅色调深以满足可读性）

| Token | 旧浅色 | 新浅色 | 深色（不变） |
| --- | --- | --- | --- |
| `categoryProject` | `#2F8CFF` | `#2565C7` | `#5AA8FF` |
| `categoryFiles` | `#F0A020` | `#995C00` | `#F5B54A` |
| `categorySubscription` | `#6B5BD6` | `#5F4FD0` | `#9B8DFF` |
| `categoryTerminal` | `#34343A` | `#34343A` | `#D0D0D8` |
| `categoryGit` | `#F06A3A` | `#B5481C` | `#FF8A5C` |
| `categoryScheduled` | `#7B61FF` | `#6249D9` | `#A38FFF` |
| `categoryMcp` | `#1F9E8F` | `#0F766C` | `#4CC7B7` |

### 1.4 Material 3 映射

`MCodeTheme.kt` 新增并接入 `internal fun mcodeMaterialColorScheme(colors: MCodeColors): ColorScheme`，显式映射全部可用槽位（`primary/onPrimary/primaryContainer`、`secondary*`、`tertiary*`、`background/surface*`、`surfaceTint`、`inverse*`、`error*`、`outline*`、`scrim`、`surfaceBright/Container*/Dim`），避免对话框、开关、文本按钮、输入框聚焦边框、Sheet、Ripple 回退到 Material 默认紫/蓝。`surfaceTint` 设为当前表面色，避免高程蒙层产生染色。当前 Compose BOM `2024.12.01`（Material3 1.3.1）的 `lightColorScheme/darkColorScheme` 不接收 fixed color 参数，因此 fixed 槽位未映射（1.3.1 组件不使用它们；升级 Material3 后应补齐）。

### 1.5 组件审计

- `MCodeButtons.kt`：`MPrimaryButton` 增加真实按压态（`accentPressed`）；`MPillButton` 选中/未选中态使用 `accentSoft/accent` 与 `surfaceStrong/textPrimary`，在浅/深色下因 `accentSoft` 与 `surfaceStrong` 明确区分而可辨识；`MFloatingIconButton`、`MCard`、`MIconTile`、`MBadge` 均无硬编码蓝色。
- `MComposer.kt`：`MSearchCapsule` / `MSearchInput` 光标与图标走 Token，保持中性。
- `MProgressiveComposer.kt`：聚焦边框、模型胶囊、发送/停止/麦克风按钮均为中性 Token，无亮蓝描边。
- `MFeedback.kt`：INFO 横幅使用 `accentSoft/accent`（中性）；SUCCESS/WARNING/ERROR 保留语义色；`MEmptyState`、`MProgressBar`、`MActivityRow` 使用 Token。
- `MBottomNav.kt`：选中胶囊 `surfaceStrong` + `textPrimary`，未选中 `textSecondary`。
- `MCodeColors.kt` 中已无 `#0A84FF`、`#0070E0`、`#4DA3FF`、`#132B42`、`#17344C` 等旧蓝色。

## 2. 官方 Agent 品牌资产来源

所有文件于 2026-12-20 从官方站点/仓库直接下载，未使用 AI 生成或手绘近似图。

### 2.1 OpenCode

- **官方来源**：`anomalyco/opencode`（MIT）仓库文件 `packages/identity/mark.svg`。
  - URL：`https://github.com/anomalyco/opencode/blob/3f5bb21f163a95f5fe8f354875b1157d7f66137d/packages/identity/mark.svg`
  - 文件版本：commit `3f5bb21f163a95f5fe8f354875b1157d7f66137d`（2025-12-08，`packages/identity/mark.svg` 最近一次提交；2026-12-20 通过 GitHub API 核对）。
  - 源文件 SHA-256：`e29bbe33380ad1c1ada9134b52f229d30e9776d60481512c9d81f2bb6f37def9`（612 bytes）。
  - 许可：MIT，`Copyright (c) 2025 opencode`；完整文本见 `THIRD_PARTY_LICENSES/MIT-opencode.txt` 与 `app/src/main/assets/legal/licenses/MIT-opencode.txt`（SHA-256 `625f0f619133f89bbbb2abe37369613dfa1885eba1e50d02170deb62bb42cb6b`）。
  - 官方 `mark.svg` 为深色圆角方形底 + 灰色内嵌 + 白色方形 O 标记。MCode 的 `ic_agent_opencode.xml` **仅提取官方白色标记 path**，省略背景矩形与灰色内嵌，使标记可由主题着色为墨色/纸色；path 几何未改动。

### 2.2 Codex（OpenAI Codex）

- **官方来源**：OpenAI 官方 Brand Guidelines 页面 `https://openai.com/brand/` 的 Product logos 下载区。
  - 官方页面同时提供 `Codex-logos.zip`（Codex 完整横版锁定：OpenAI Blossom + `Codex` 字标）与 `OpenAI-logos.zip`（OpenAI Blossom 标记）。
  - `Codex-logos.zip` URL：`https://assets.ctfassets.net/kftzwdyauwt9/2AG56hwUrWBCUH2PaLrLSq/0f4346b572a7f17cf59eef4b2322572c/Codex-logos.zip`
    - ZIP SHA-256：`bcc5ae83a178a16f1a38e6f494bc53df98af9de629ea5c13f25a084a70be1f6e`（74096 bytes）。
    - 内含 `OAI_Codex_Lockup_Black.svg`（SHA-256 `0d15dceb9175fe9711583f81d3672c1e28f6f7ac2f65debdf07f46d357ad4395`）、`OAI_Codex_Lockup_White.svg` 与 PNG。
  - `OpenAI-logos.zip` URL：`https://assets.ctfassets.net/kftzwdyauwt9/1HZOG40P2AQ264b9J2jklX/c16adce3ceff2f2c98669a1c5e100dd9/OpenAI-logos.zip`
    - ZIP SHA-256：`d47eeb3df0690c346c865255ea8f254998b1eaad295b8dd37645001b2c29d521`（71352 bytes）。
    - 使用成员：`OpenAI-logos/SVGs/OAI_OpenAI-Blossom_Black.svg`，SHA-256 `75c1e9fffa5e8c437bec1d67197a73992bca45d166c6ff23215185dea8fae92a`（2415 bytes）。
  - 官方说明（页面原文）：Codex 主标志由 OpenAI Blossom 与产品字标组成；"Do not remove or crop it"、"Don't use unapproved logo variations"、"Don't alter the OpenAI trademarks in any manner"；使用即受 OpenAI Brand Guidelines 与 Trademark Usage Terms（`https://openai.com/brand/#usage-terms`）约束。OpenAI 标记为商标/版权资产，**不是开源许可**。
  - MCode 处理：OpenAI 未提供独立的方形 Codex 符号，仅有横版锁定。为避免 20–40dp 图标槽中完整锁定不可读，`ic_agent_codex.xml` 使用官方 `OAI_OpenAI-Blossom_Black.svg` 的**原始 path 几何**（viewBox 716×716），仅通过主题 tint 在墨色/纸色间切换；界面中始终与可见的 "Codex" 文本并列，不单独出现。**诚实局限**：这属于对官方 Codex 锁定中 Blossom 标记的紧凑化用法，不等同于 OpenAI 对完整锁定的批准；若 OpenAI 品牌规范要求完整锁定，应改为仅文字或取得许可。MCode 与 OpenAI 无关联、未获其背书。

### 2.3 Google Antigravity

- **官方来源**：Google Antigravity 官网 `https://antigravity.google/`。
  - 官方 PNG：`https://antigravity.google/assets/image/antigravity-logo.png`（276×276，32bpp ARGB 透明背景彩色渐变 arch 标记）；SHA-256 `193ba1805de11c23cd0c7a1df92aa0a886708e57350f6f7766100afe5befed73`（32382 bytes）。
  - 官方 favicon SVG：`https://antigravity.google/favicon.svg`（136×136，圆形底 + 彩色滤镜 + arch path）；SHA-256 `de7911c3d206a3d2fe3d5b4e76e84b185c581d7a259406f64db247b5b824f02e`（5037 bytes）。官网页头另有官方 "Copy logo as SVG" 同款 logo。
  - 许可/商标：Google LLC 商标与版权资产；`google-antigravity/antigravity-cli` 仓库未发布 LICENSE（GitHub API `license: null`），Google 官网未提供开放许可。MCode 仅在标识 Antigravity 运行时（安装/状态/账号卡片）的语境下名义性（nominative）使用，不暗示 Google 赞助或背书；MCode 与 Google 无关联。
  - MCode 处理：`core/designsystem/src/main/res/drawable-nodpi/ic_agent_antigravity.png` 为官方 PNG **原样复制**（SHA-256 与源一致）。`app/src/main/res/drawable/ic_agent_antigravity.xml` 为 24dp 单色可 tint 矢量，取自官方 favicon 的 arch path（保留 favicon 原始 `translate(12 10)` 居中），省略圆形底与彩色滤镜，仅用于 `LocalAgent.iconRes` 的小型单色行图标（Archive/Inbox/MessageSearch）。`AgentBrandIcon` 对 Antigravity 直接渲染官方彩色 PNG（不 tint，保持宽高比），`AgentBrandBadge` 提供中性底色容器保证浅/深色可读性。

### 2.4 文件与哈希映射

| 文件 | 说明 | SHA-256 |
| --- | --- | --- |
| `core/designsystem/src/main/res/drawable/ic_agent_opencode.xml` | OpenCode 单色矢量（官方 path 提取） | `cd1001bdc2ce49a753c3521dc3d5832342e46cf5afd3c79ceb6dc180a5ed670c` |
| `core/designsystem/src/main/res/drawable/ic_agent_codex.xml` | OpenAI Blossom 单色矢量（官方 path 提取） | `16ae6570a141179149a0063930650bcbfc38c9946c6efe64da3589b53d8ea1f4` |
| `core/designsystem/src/main/res/drawable-nodpi/ic_agent_antigravity.png` | 官方 Antigravity 彩色 PNG（未修改） | `193ba1805de11c23cd0c7a1df92aa0a886708e57350f6f7766100afe5befed73` |
| `app/src/main/res/drawable/ic_agent_opencode.xml` | app `LocalAgent.iconRes` 单色矢量（与 core 相同） | `cd1001bdc2ce49a753c3521dc3d5832342e46cf5afd3c79ceb6dc180a5ed670c` |
| `app/src/main/res/drawable/ic_agent_codex.xml` | app `LocalAgent.iconRes` 单色矢量（与 core 相同） | `16ae6570a141179149a0063930650bcbfc38c9946c6efe64da3589b53d8ea1f4` |
| `app/src/main/res/drawable/ic_agent_antigravity.xml` | app `LocalAgent.iconRes` 单色矢量（官方 favicon path） | `07e1ba8280c4c6e9510f42d9f6a41c60d7a73786d53e31513a2d59063528aec2` |
| `THIRD_PARTY_LICENSES/MIT-opencode.txt` / `app/src/main/assets/legal/licenses/MIT-opencode.txt` | OpenCode MIT 全文 | `625f0f619133f89bbbb2abe37369613dfa1885eba1e50d02170deb62bb42cb6b` |

## 3. 统一 API 与接入方式

### 3.1 `:core:designsystem`（可被 `:app` 与 `:feature:shell` 共同引用）

包：`com.movn.mcode.core.designsystem.component`，文件 `core/designsystem/src/main/kotlin/com/movn/mcode/core/designsystem/component/AgentBrandIcon.kt`。

```kotlin
enum class AgentBrand(val displayName: String) {
    OPEN_CODE("OpenCode"),
    CODEX("Codex"),
    ANTIGRAVITY("Antigravity"),
}

@Composable
fun AgentBrandIcon(
    brand: AgentBrand,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 20.dp,
)

@Composable
fun AgentBrandBadge(
    brand: AgentBrand,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 36.dp,
    containerColor: Color? = null,
)
```

- `AgentBrandIcon` 行为：`OPEN_CODE` / `CODEX` 用 `Icon` + `MCode.colors.textPrimary` tint 渲染单色矢量（浅色墨色、深色纸色）；`ANTIGRAVITY` 用 `Image` + `ContentScale.Fit` 渲染官方彩色 PNG（保持方形/原始宽高比，不改色）。
- `AgentBrandBadge` 行为：`size` 方形圆角容器（`MCode.radii.sm` = 12dp），`surfaceMuted` 底 + 1dp `cardBorder` 边框，内部图标为 `size * 0.58f`；`contentDescription` 设在语义容器上。
- 资源：`core/designsystem/src/main/res/drawable/ic_agent_opencode.xml`、`ic_agent_codex.xml`、`drawable-nodpi/ic_agent_antigravity.png`。

### 3.2 `:app` 包装层

包：`com.movn.mcode.v1.components`，文件 `app/src/main/java/com/movn/mcode/v1/components/AgentBrand.kt`。

```kotlin
import com.movn.mcode.core.designsystem.component.AgentBrand

fun LocalAgent.toAgentBrand(): AgentBrand

@Composable
fun AgentBrandIcon(
    agent: LocalAgent,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 20.dp,
)

@Composable
fun AgentBrandBadge(
    agent: LocalAgent,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 36.dp,
)
```

### 3.3 其他 Agent 并行文件的推荐接入（未在本分支修改）

以下文件由其他并行 Agent 负责，本分支未触碰；主集成分支可按需接入：

```kotlin
// :app 文件（onboarding / chat / bots 等）
import com.movn.mcode.v1.components.AgentBrandIcon
import com.movn.mcode.v1.components.AgentBrandBadge
import com.movn.mcode.v1.components.toAgentBrand

AgentBrandBadge(agent = agent, contentDescription = agent.displayName, size = 36.dp)
AgentBrandIcon(agent = agent, size = 16.dp)
```

```kotlin
// :feature:shell 文件（不能 import :app，因此使用 core API + LocalAgent/字符串映射）
import com.movn.mcode.core.designsystem.component.AgentBrand
import com.movn.mcode.core.designsystem.component.AgentBrandIcon
import com.movn.mcode.core.designsystem.component.AgentBrandBadge
import com.yugahashimoto.andcode.runtime.LocalAgent

fun LocalAgent.toBrand(): AgentBrand = when (this) {
    LocalAgent.OPEN_CODE -> AgentBrand.OPEN_CODE
    LocalAgent.CODEX -> AgentBrand.CODEX
    LocalAgent.ANTIGRAVITY -> AgentBrand.ANTIGRAVITY
}
```

> `:feature:shell` 依赖 `:core:designsystem`，因此可直接使用 `AgentBrand`/`AgentBrandIcon`/`AgentBrandBadge`；`LocalAgent.toAgentBrand()` 仅在 `:app` 模块内可用。

### 3.4 已替换的页面

- `app/src/main/java/com/movn/mcode/v1/more/agents/V1AgentsRoute.kt`
  - 运行时目标卡片：有 `LocalAgent` 时用 `AgentBrandBadge(agent, size = 40.dp)`；远程/无 Agent 时保留 `Dns` 图标。
  - 本地组件列表行：`AgentBrandBadge(agent, size = 36.dp)`。
  - 删除 `SmartToy/Terminal/Shield` 的 `agentIcon`/`agentTint` 映射；空态 `SmartToy` 保留为非 Agent 通用空态图标。
- `app/src/main/java/com/movn/mcode/v1/more/accounts/V1SubscriptionsRoute.kt`
  - Codex 账号卡 → `AgentBrandBadge(LocalAgent.CODEX, 40.dp)`。
  - Antigravity 账号卡 → `AgentBrandBadge(LocalAgent.ANTIGRAVITY, 40.dp)`。
  - Provider 运行时卡片：有 Agent 时用对应 `AgentBrandBadge`，无 Agent 时 `Dns`。
- `app/src/main/java/com/movn/mcode/v1/more/accounts/V1ProviderConnect.kt`
  - “连接 OpenCode 提供商”卡片头部增加 `AgentBrandBadge(LocalAgent.OPEN_CODE, 40.dp)`。

## 4. 使用限制与诚实披露

1. **非官方关联**：MCode 与 OpenAI、Google、OpenCode 均无关联或背书；图标仅用于标识对应运行时。若权利方要求调整/移除，按 `TRADEMARKS.md` 的 issue 入口处理。
2. **Codex 资产限制**：OpenAI 官方只发布横版 Codex 锁定（Blossom + 字标），没有独立方形 Codex 图标。MCode 使用官方 Blossom 标记作为紧凑图标并始终配合可见 "Codex" 文案；这不是 OpenAI 对修改/裁剪的授权，需在发布前由法务/品牌负责人复核 OpenAI Brand Guidelines。
3. **Antigravity 资产限制**：官方 PNG 与 favicon path 受 Google 商标/版权保护，无开放许可；`antigravity-cli` 仓库没有 LICENSE 文件。MCode 仅名义性使用，未修改彩色 PNG；单色矢量是为小尺寸行图标做的格式转换（保留官方 path 几何），不主张任何所有权。
4. **OpenCode 资产限制**：MIT 许可覆盖仓库代码/资产，仍需保留版权与许可声明（已加入 `THIRD_PARTY_LICENSES/MIT-opencode.txt` 与 `THIRD_PARTY_NOTICES.md`）。
5. **网络抓取**：所有来源通过 2026-12-20 当日网络直接下载并计算 SHA-256；仓库默认分支/官网资源今后可能变化，本文固定了可复现的 URL、commit 与哈希。OpenAI 页面资源为 Contentful 不可变资源 URL（含文件哈希段）；若上游下线，本仓库不内置 OpenAI/Antigravity 原始包。
6. **未在模拟器/真机截图验证**：本分支按要求未使用 adb 或 connected tests；仅通过编译、JVM 单测与静态资源校验，未对最终像素渲染做设备回归（尤其 Antigravity 彩色 PNG 在深色卡片中的观感由 `AgentBrandBadge` 中性底提供保障，建议主分支集成后做一次真机视觉检查）。
7. **Material 3 fixed colors**：当前 Material3 1.3.1 工厂方法不支持 fixed color 槽位，未映射；若未来升级 Material3 需补齐 `primaryFixed*` 等映射以避免默认紫色回退。

## 5. 验证记录

- `.\gradlew.bat :core:designsystem:testDebugUnitTest :app:compileFdroidDebugKotlin "-Pandcode.fdroidBuild=true" --console=plain` → **BUILD SUCCESSFUL**。
- `:core:designsystem:testDebugUnitTest`：14 tests / 0 failures（`MCodeDesignTokensTest` 7、`MProgressiveComposerStateTest` 4、`AgentBrandTest` 3）。
- `:app:testFdroidDebugUnitTest --tests "com.yugahashimoto.andcode.compliance.LegalDisclosureComplianceTest" --tests "com.movn.mcode.v1.V1ModuleBoundaryTest"`：`LegalDisclosureComplianceTest` 16 tests / 0 failures（含 `TRADEMARKS.md`/`oss_licenses.md` 与离线资产一致性、许可证文本同步检查）、`V1ModuleBoundaryTest` 1 test / 0 failures。

## 6. 主分支 v3 集成补全与设备验证（2026-12-20）

- 主分支合入品牌分支后补齐未接入页面（不改变资产、哈希与许可，仍以本文件 §2/§3 为准）：
  - `V1OnboardingSteps.kt` / `V1OnboardingAccountSteps.kt`：Agent 选择卡与认证卡头改用 `AgentBrandBadge`，删除旧 `agentIcon/agentTint` 映射。
  - `feature/shell/.../V1ModelPicker.kt`：`V1ModelPickerRuntime.agentBrand` 优先用 core `AgentBrandBadge`；`V1ChatPickers.kt` 填充 `target.agent?.toAgentBrand()`。
  - `V1BotEditorRoute.kt`：运行时目标行增加 `AgentBrandBadge`；`V1McpRoute.kt`：当前目标卡头部改为 `AgentBrandBadge`；`V1EnvironmentRoute.kt`：已安装组件每行增加 `AgentBrandIcon`；`V1ProjectsSupport/Screen.kt`：新增 `RuntimeTargetGlyph`，本地 Agent 用品牌徽章、远程/未知保留设备图标；`V1ChatRoute.kt`：空态“运行环境”行用 `AgentBrandIcon`；`V1BotGroupChatRoute.kt`：无 Bot 快照时按 `senderAgent` 回退品牌徽章。
- 验证：`core:designsystem` 23 单测（含 AgentBrandTest）全绿；`LegalDisclosureComplianceTest` 16 全绿；`verifyV1ModuleBoundaries` 清理后 19 PASS（覆盖 7 个真实模块）；测试 AVD 深色 Welcome（`27-dark-theme.png/.xml`）与 Onboarding Agents/Auth（`03`/`05`）、真实设备统一模型选择器（`36`/`37`）可见三 Agent 官方品牌图标与真实连接状态。资产来源/许可限制、OpenAI Codex 组合裁剪与 Antigravity 官方 PNG 使用约束仍按 §4 由发布前品牌/法务复核。
