# 霜穹 · Frostvault

用指尖画出冰蕨，双手托起一扇冰门，滑向极光下的城堡。

![霜穹宣传海报，冰门另一侧是极光与城堡](docs/Frostvault-Poster.jpg)

**PICO Space Pro** · 原生混合现实 · Kotlin · PICO Spatial SDK · 1.7.0

《霜穹》把房间和一座雪山城堡连在一起。捏合画出的冰蕨会沿着自己的笔迹生长。门上的雾会随双手的间距散开，停下时可以透过缝隙看城堡。回到房间后，还可以重新聚雪，把冰面换到另一个位置。

[操作与校准](docs/guide.md) · [最初的提示词图](docs/original-prompt.jpg) · [《霜穹》开发提示词](docs/design-prompt.md) · [报名图标](docs/Frostvault-Icon.png)

## 从指尖到雪谷

| 场景 | 操作 |
| --- | --- |
| 绘霜 | 点「唤醒霜穹」并允许手部追踪。捏合食指和拇指、移动落笔，双手可独立作画。松手后，冰蕨依然会分枝，每根分枝长成约 3 秒后消散。 |
| 聚雪 | 两只手在胸前围成圆，等雪团出现。双手同时向前轻推，让雪团落地结冰。 |
| 筑门 | 双掌朝上，先稳住，再缓缓托起。两侧冰拱的高度分别跟随左右手。 |
| 开门 | 双手靠近到相距约一掌，向两侧拉开。站在原地，让冰门掠过身边。 |
| 雪境 | 从坡顶俯瞰城堡。在安全的平地上移动可留下模拟脚印，指尖贴近雪面可画出凹痕。点「原地滑行」滑到城堡门前。 |
| 回家 | 在胸前合十，指尖向上。进度到 100% 立即返回。手势被遮挡时也可以点「合十返回」。 |

**首次体验建议使用「原地滑行」。** 应用不会检测家具和真实障碍。只有确认现实空间平坦、净空充足时，才使用向前行走约 3 米触发的滑行方式。滑行开始即可站定。

### 应用取景

下面是 1.7.0 取景模式的实际画面，加上了背景与操作说明。门外使用独立取景背景，正常体验中可看到真实房间。

![双手捏合画出冰蕨](docs/play/draw.jpg)

![雪谷与城堡](docs/play/overlook.jpg)

![滑行时边缘逐渐结霜](docs/play/glide.jpg)

## 构建与运行

- 应用 ID 为 `studio.evergreen.frostvault`，版本 `1.7.0`，版本号 `8`，ABI 为 `arm64-v8a`。
- Android SDK 35，Gradle Wrapper 8.13，Kotlin 2.1.20，PICO Spatial SDK BOM 6.3.4。本次使用 JDK 21 完成调试构建与 53 项单元测试。
- 设置 `ANDROID_HOME`，或在本机的 `local.properties` 中指定 SDK 目录，首次构建需取得依赖。模型、纹理和音效已放入工程，可以直接构建。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -S -n studio.evergreen.frostvault/.LaunchActivity
```

macOS 和 Linux 用户可使用 `./gradlew`。仓库不含签名密钥。若设备上的应用签名与新构建不同，请保留原安装，避免丢失本地数据。

调试版也支持合成手势回放，便于在头显上复现流程。

```sh
adb shell am start -S -n studio.evergreen.frostvault/.LaunchActivity --ez rehearsal true
```

取景编号、指尖校准、性能设置、模型与雪花生成方式详见[使用说明](docs/guide.md)。

## 设计与素材

最早的[提示词图片](docs/original-prompt.jpg)描述了一个透视房间里的圣诞树手势体验。它启发了「在真实房间里用手创造景物」的交互方式。《霜穹》从[独立的冰霜体验设计稿](docs/design-prompt.md)出发，经过多轮手势与视觉迭代，形成了冰蕨、雾门与雪道。设计稿保留早期构想，最终功能见本页与使用说明。

<details>
<summary>展开查看最初的提示词图</summary>

<img src="docs/original-prompt.jpg" width="432" alt="圣诞树混合现实应用的英文开发提示词">

</details>

- 冰蕨、雪花、雪道及城堡的绘制与模型生成代码见 [tools](tools) 和 [Kotlin 源码](app/src/main/java/studio/evergreen/frostvault)。风雪与冰裂声由 [foley.mjs](tools/foley.mjs) 合成。
- [远山图](tools/alpine-ridge.md)、报名图标及海报主视觉采用 AI 辅助创作。海报为宣传美术。普通和圆形[启动图标](app/src/main/res/drawable-nodpi/frostvault.png)与[报名图标](docs/Frostvault-Icon.png)使用同一张 1024 × 1024 像素的冰拱雪花 PNG。
