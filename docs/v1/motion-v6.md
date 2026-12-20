# MCode v1.0 动效规范与源码依据

基线为 264dbf2。参考 [FlClash 75e06da](https://github.com/chen08209/FlClash/tree/75e06dad8d33cb9967868e1c9e45e313b7fc7b99/lib)，只研究行为和时间关系。MCode 保持 Kotlin / Compose，不引入 Flutter 或第三方动画依赖。

## 源码观察

- `lib/pages/home.dart` 的页面容器通过 TickerMode、ExcludeFocus 和 KeyboardInsetHold 隔离非活动页。跨页时临时调整索引避免中间页绘制，滑动序号用于忽略已失效的结束回调。MCode 直接选择目标槽，维持 SaveableStateProvider 的固定键，移除跨 Tab 的 AnimatedContent 双页面重叠期。聊天状态仍由原来的 ViewModel 和仓库持有。
- `lib/ui/scaffold/scaffold_search_motion.dart` 的 _SearchMotion.moveTo 采样上一个运动的位置和速度，以同一时钟驱动字段尺寸与多个透明度通道。展开、关闭的刚度分别为 390、600，阻尼比 0.75；反向时跳过起始延迟。MCode 的抽屉使用一个受限进度驱动位移和遮罩，拖动时跟手，松手时继承速度。导航胶囊由单一弹簧位置控制。
- `lib/views/dashboard/widgets/live_status.dart` 使用按状态与图标类型区分的 KeyedSubtree 和局部 AnimatedSwitcher。高频文本和状态标识应分开处理。禁止把消息增量作为整个列表或气泡的动画键。
- `lib/widgets/active_polling.dart` 和 `lib/views/dashboard/dashboard.dart` 将可见性与刷新、动画活动关联。MCode 仅对可见槽执行界面过渡，任务生命周期独立于可见性。

## 参数与使用范围

| 场景 | 规则 |
| --- | --- |
| 主 Tab | 单活动槽，最大横移 4.5% 屏宽，最低不透明度 0.78，临界阻尼，刚度 610。方向随布局镜像。 |
| 底栏 | 单胶囊按触控区等宽分布，位置在 drawBehind 中读取，阻尼比 0.84，刚度 490。选中图标放至 1.05 倍。 |
| 抽屉 | 起始侧 44 dp 范围可拖入，遵循系统返回手势与子项抢占。打开后可横拖关闭。静止分界为半宽，速度达到 540 dp/s 时以方向为准。阻尼比 1，刚度 470。 |
| 层级导航 | 进入距离 10%，退出 5%，返回镜像；位移 220 ms，透明度 120 ms。进入曲线 (0.16, 0.72, 0.25, 1)，退出淡化 (0.35, 0, 0.8, 0.55)。 |
| Composer | 操作行展开 220 ms、关闭 120 ms。移除外层重复尺寸动画。底部保留系统导航栏加浮动栏净空、键盘加 8 dp 两者较大值，避免键盘刚出现时跳落。 |

过渡参数集中在 `MCodeMotion.kt` 的 MTransitions 和 `MCode.motion`。Compose 按系统动画比例推进。比例为零时手势仍可直接操控，抽屉和 Tab 直接定位。禁止在动画完成回调中创建会话、修改选中模型或发送请求。

## 验收方法

1. 在有草稿的 Home 与 Bots 聊天之间经 More 连续切换，检查输入焦点、返回键、草稿和会话身份。跨两栏时确认中间页没有短暂出现。
2. 从系统手势区内侧向右拖出抽屉，未达半程松手、过半松手、反向甩动各一次。检查遮罩、纵滚、筛选条和手动排序。
3. 反复聚焦空输入框、收起键盘、输入多行并切换模型。检查键盘升降和导航栏净空，确认未生成额外会话。
4. 动画比例 0 和 1 分别复测。按构建类型和设备记录录像、帧统计、冷启动和内存。本规范不代表设备测试结果。
