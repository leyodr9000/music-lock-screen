![音乐锁屏 · Music Lock Screen](docs/images/banner.png)

**音乐锁屏（Music Lock Screen）** 是基于 [HyperMusicCover](https://github.com/zyl6932/HyperMusicCover) 修改的 LSPosed 模块。在锁屏上轻点专辑封面即可切换滚动歌词，保留系统播放器的控制按钮和手势。

[下载 RC.32 测试版](https://github.com/leyodr9000/music-lock-screen/releases/tag/v0.2.0-pixel-rc.32) · [安装与更新](#安装与更新) · [歌词与提供器](#歌词与提供器) · [问题反馈](#反馈)

**English** · Open **⋮ → Language → English** in Music Lock Screen. On a Chinese interface, choose **⋮ → 语言 → English**. After updating the APK, restart System UI once from **⋮ → Restart scope**. The module translates its own controls and diagnostics. Song titles and lyrics stay in their original language.

## 锁屏效果

以下为 PixelOS 17 实机截图。展开大封面时，播放卡隐藏重复的封面图。切到歌词页后，播放卡恢复封面背景。

| 专辑封面与逐字歌词 | 八款系统时钟跟随封面取色 |
| :---: | :---: |
| ![同一首歌的封面页和歌词页](docs/images/cover-lyrics.jpg) | ![八款锁屏时钟分别呈现封面的蓝色和粉色](docs/images/clocks.png) |

## 设备支持

**从 RC.29 起，同一个 APK 也可在原生 Pixel Android 16 上试用。** 模块根据系统界面（SystemUI）自动选择适配方式。

| 系统 | 适配情况 | 收起音乐后 |
| --- | --- | --- |
| 原生 Pixel Android 16（View） | RC.29 起实验性支持。已核对一份 API 36 的 SystemUI，尚待真机验证 | 尝试显示迷你播放胶囊 |
| PixelOS 17（View） | 已在真机测试封面、歌词、时钟与快捷方式取色、通知动画 | 默认显示迷你播放胶囊，可在设置中关闭 |
| 原生 Pixel Android 17（Scene） | 测试性支持。Pixel 10 Pro 已收到封面显示和再次亮屏恢复的真机反馈，其他机型及系统版本仍需验证 | 返回系统锁屏，保留原生播放卡 |

Scene 布局的播放卡会根据可用空间和指纹位置调整布局。空间不足时保留原位。时钟取色和通知胶囊能否显示取决于系统布局。**迷你播放胶囊与两侧快捷方式取色仅在 View 布局启用。**

## 安装与更新

需要上表中的系统版本、Root 和支持 API 102 的 LSPosed。当前构建沿用上游包名，若已安装原版，请先确认签名兼容性。

1. 安装音乐锁屏，在 LSPosed 中启用模块，作用域仅勾选「系统界面」（`com.android.systemui`）。
2. 打开音乐锁屏，确认首页显示「已开启」，点右上角「⋮ → 重启作用域」。更新 APK 后也需要重启一次系统界面。
3. 播放音乐并锁屏，在系统播放卡上点「封面」。轻点大封面切换歌词，点「收起」返回壁纸。

普通设置改动无需重启。「⋮ → 语言」可选择跟随系统、简体中文或 English，设置页和模块绘制的锁屏控件共用此选项。若想下次锁屏直接显示封面，在「专辑封面」里重新点选「全屏」或「方形」。

## 迷你播放胶囊与通知

在 View 布局下，收起音乐只折叠播放器。通知卡和折叠图标会移到原播放器的位置，仍遵循系统的锁屏通知设置。点胶囊左侧的封面或歌名可重新展开，点右侧按钮播放或暂停。有通知时，**从胶囊内起滑**可在音乐和通知之间切换。

「查看通知」有两种模式，音乐页和迷你胶囊共用这个设置。

- **半屏（默认）**　在音乐页点「查看通知」展开，再点「收起通知」返回。使用迷你胶囊时可单独收放通知，播放器保持收起。
- **完整通知栏**　打开系统锁屏通知栏，上滑返回。若系统接口不可用，模块会回退到半屏模式。

<details>
<summary>查看早期版本动图 · 滑动迷你胶囊切换通知操作</summary>

<p align="center">
  <img src="docs/images/capsule.gif" width="360" alt="在迷你胶囊内滑动到通知页，轻点查看通知，再收起并返回音乐页">
</p>

</details>

## 歌词与提供器

首页「锁屏歌词 → 歌词提供器」可查看已安装的提供器、版本及其声明的逐字和翻译支持情况。列表只反映安装情况，无法确认插件是否启用或正在传词。

需要额外插件时，可前往 [LyricProvider](https://github.com/tomakino/LyricProvider) 获取。歌词插件和音乐锁屏的作用域不同。

| 播放器 | 歌词插件 | 插件作用域 |
| --- | --- | --- |
| 网易云音乐 | `163-music` | 仅网易云音乐 |
| Apple Music | `apple-music` | 仅 Apple Music |

启用插件后重启对应播放器。联网补词默认关闭。逐字高亮优先使用逐字时间轴，只有行时间时按行内时长估算。当前句字号、前后句字号、行间距和歌词页亮屏时长均可单独调整。

**对唱歌词（实验性）**　在「歌词样式」中默认开启。Apple Music 通过词幕传来左右声部标记时，原文与翻译按声部分边显示，两人同时演唱时各自高亮。关闭此选项或缺少声部标记时，沿用原来的对齐方式。

<details>
<summary>查看设置截图 · 歌词样式、亮屏时长、封面、通知和歌词提供器</summary>

### 设置首页、歌词样式与亮屏时长

<img src="docs/images/settings.png" width="620" alt="MD3 Expressive 设置首页及歌词对齐、字号、行距和亮屏时长选项">

### 专辑封面、查看通知与歌词提供器

<img src="docs/images/providers.png" width="620" alt="封面模式、通知展开方式和已安装的歌词提供器列表">

</details>

## 反馈

首页标题下方会显示当前安装的版本号，反馈截图请保留这一行。出现问题后，在重启作用域前点首页右上角「⋮ → 诊断信息 → 复制诊断信息」。附上刚才的操作步骤即可。诊断保留最近 256 条状态变化，不包含曲名、歌词内容或文件路径。排查歌词来源时查看 `lyrics` 和 `bridge`，检查对唱声部标记时查看 `duet` 和 `rightRows`，排查封面清晰度时查看 `cover` 和分辨率。

原生 Pixel 若在解锁后再锁屏时丢失封面，请保持音乐播放，再次亮屏后停留在锁屏 5 秒。解锁后立即复制报告。Android 16 请保留报告开头的 `View / API 36` 和 `native-card/` 记录。Scene 布局还会分析最近一次亮屏，最多保留 96 条窗口和亮灭屏记录及最近 24 条布局记录。重启系统界面会清空记录。

## 构建

使用 JDK 21、Android SDK 37.2。

```bash
./gradlew :app:assembleDebug -PmcVersionName=0.2.0-pixel-rc.32 -PmcVersionCode=34 -PpixelSourceUrl=https://github.com/leyodr9000/music-lock-screen
```

Windows 使用 `gradlew.bat`。APK 位于 `app/build/outputs/apk/debug/`。更多适配与发布说明见 [MD3E.md](MD3E.md)。

## 许可与致谢

本项目按 [GNU AGPL v3](LICENSE) 分发。保留上游 [NOTICE](NOTICE) 和第三方许可。感谢 [zyl6932](https://github.com/zyl6932) 及原项目贡献者。修改说明见 [MD3E.md](MD3E.md)。
