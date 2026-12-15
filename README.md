# 空间跳一跳

一款基于 **PICO Spatial SDK 6.3.4**（Android / Kotlin + Spatial ECS + SpatialUI）打造的原生空间桌面跳跃游戏，支持 **透视 MR** 与 **360° 沉浸 VR** 一键无缝切换。

## 核心特性

- **双模式空间体验**：默认混合现实（MR 透视）桌面玩法，顶部栏一键切换 **沉浸 VR** 360° 虚拟穹顶圣殿，背景氛围随棋盘主题自动联动，局内切换不中断游戏。
- **自然交互操作**：支持裸手射线捏合 / 直接点击棋子或前方悬浮蓄力球、手柄握持键（Grip）/ A / X 键蓄力起跳，B 键快速重开，摇杆调节桌面舒适高度。
- **9 种特色平台与平滑难度曲线**：
  - 常规台、金色奖励台、移动浮岛（全周期防穿模间距校验）、弹簧自动弹射台、限时塌陷方块
  - 冰霜滑行台（惯性前滑）、升降浮台（3D 垂直起伏）、迷你狙击台（高精度高分）、极速蓄力台（1.55x 蓄力节奏）
  - 连续 3 次完美中心触发 **FEVER x2** 双倍得分，空中偶遇悬浮金币
- **金币成长商店 & 本地排行榜**：
  - 空中吃金币累计入账并永久本地保存
  - 6 款 3D 主题棋盘（极简建筑、禅意木石、清新萌趣、大漠砂岩、冰川琉璃、黑金殿堂）
  - 7 款内置 3D 棋子（黑曜石棋子、迷你机器人、星际小火箭、水晶皇冠、东方宝塔、黄金战棋、太空漫步者）+ 支持通过系统文件选择器导入自定义 `.glb` / `.usdz` 3D 模型
  - 8 款 GPU 合批 3D 流光拖尾
- **原生 3D 分层应用图标**：已通过 PICO 3D/SDF 图标工具生成分层视差图标资源。

## 技术栈与构建要求

- **SDK**：PICO Spatial SDK `6.3.4`（`com.pico.spatial:bom:6.3.4`）
- **构建工具**：Gradle Wrapper `8.13` / Android Gradle Plugin `8.13.2` / Kotlin `2.1.20`
- **Android 目标**：`compileSdk = 35` / `targetSdk = 35` / `minSdk = 35` / JVM Target `11` / ABI `arm64-v8a`
- **依赖源**：公开 HTTPS Maven 仓库（Google、Maven Central、Volcengine）

## 构建命令

```bash
# 单元测试
./gradlew testDebugUnitTest

# 构建 Release 包（VibeLab 云端打包标准命令）
./gradlew assembleRelease
```
