![音乐锁屏 · Music Lock Screen](docs/images/banner.png)

# 音乐锁屏 · Music Lock Screen

[反馈问题](https://github.com/leyodr9000/music-lock-screen/issues) · [锁屏效果](#锁屏效果) · [设备支持](#设备支持) · [诊断说明](#诊断与隐私) · [贡献者](#贡献者)

**为 Pixel 和类原生 Android 设计的 LSPosed 模块。** 轻点锁屏上的专辑封面，就能在大封面和滚动歌词之间切换。时钟和播放控件随封面换色，系统原有的播放按钮和手势照常可用。

- **锁屏布局**　拖动预览调整媒体卡片和胶囊，平板横屏时为通知保留另一列。
- **播放器管理**　将视频或其他应用加入排除列表，保留系统播放卡。
- **配色与歌词**　分别选择跟随封面取色的控件，支持逐字歌词、翻译和对唱。

## 版本与下载

主分支正在开发 **0.3.0**。下列版本已经发布，安装包和对应源码见各版本发布页。

| 版本 | 下载 |
| --- | --- |
| 0.2.0 正式版 | [GitHub](https://github.com/leyodr9000/music-lock-screen/releases/tag/v0.2.0) |
| 0.2.1 RC.11 测试版 | [GitHub](https://github.com/leyodr9000/music-lock-screen/releases/tag/v0.2.1-rc.11) · [蓝奏云](https://wwbsd.lanzouu.com/i7Wsf4ku0k6b)（提取码 erqx） |

**English** · Open **⋮ → Language → English** in Music Lock Screen. On a Chinese interface, choose **⋮ → 语言 → English**. After updating the APK, restart System UI once from **⋮ → Restart scope**. The module translates its own controls and diagnostics. Song titles and lyrics stay in their original language.

## 锁屏效果

以下为 PixelOS 17 实机截图。展开大封面时，播放卡隐藏重复的封面图。切到歌词页后，播放卡恢复封面背景。

| 专辑封面与逐字歌词 | 八款系统时钟跟随封面取色 |
| :---: | :---: |
| ![同一首歌的封面页和歌词页](docs/images/cover-lyrics.jpg) | ![八款锁屏时钟分别呈现封面的蓝色和粉色](docs/images/clocks.png) |

## 设备支持

同一个 APK 会根据系统界面（SystemUI）自动选择适配方式。不同机型和系统版本的效果可能有所差异。

| 系统 | 适配情况 | 收起音乐后 |
| --- | --- | --- |
| 原生 Pixel Android 16（View） | RC.29 起实验性支持。已核对一份 API 36 的 SystemUI，尚待真机验证 | 尝试显示迷你播放胶囊 |
| PixelOS 17（View） | 已在真机测试封面、歌词、时钟与快捷方式取色、通知动画 | 默认显示迷你播放胶囊，可在设置中关闭 |
| 原生 Pixel Android 17（Scene） | 测试性支持。Pixel 10 Pro 已收到封面显示和再次亮屏恢复的真机反馈，其他机型及系统版本仍需验证 | RC.33 起尝试显示迷你播放胶囊，无法移动卡片时保留原生播放卡 |
| LineageOS 24.0（Android 17，View） | 开发版已在一台真机测试卡片位置、半屏通知取色和多播放器切换 | 支持迷你播放胶囊 |
| 原生 Pixel Android 18 Beta（Scene） | 开发版实验适配，尚待真机验证 | 仅在确认锁屏播放器且可移动时启用胶囊 |

RC.38 起，Android 16 和 17 会根据指纹、导航栏和底部控件的位置判断能否将播放器下移，给封面留出更多空间。没有足够空间时沿用原来的布局。折叠屏和平板会根据系统播放卡所在的列安排封面和歌词。参见 [Pixel 机型、内外屏尺寸和验证范围](docs/pixel-displays.md)。

原生 Pixel Android 17 的快捷方式取色和播放卡封面隐藏仍在测试，实际效果取决于 SystemUI 版本。

## 安装与更新

需要上表中的系统版本、Root 和支持 API 102 的 LSPosed。当前构建沿用上游包名，若已安装原版，请先确认签名兼容性。

1. 安装音乐锁屏，在 LSPosed 中启用模块，作用域仅勾选「系统界面」（`com.android.systemui`）。
2. 打开音乐锁屏，确认首页显示「已开启」，点右上角「⋮ → 重启作用域」。更新 APK 后也需要重启一次系统界面。
3. 播放音乐并锁屏，在系统播放卡上点「封面」。轻点大封面切换歌词，点「收起」返回壁纸。

普通设置改动无需重启。「⋮ → 语言」可选择跟随系统、简体中文或 English，设置页和模块绘制的锁屏控件共用此选项。若想下次锁屏直接显示封面，在「专辑封面」里重新点选「全屏」或「方形」。

「专辑封面」中的「封面高度」可调节全屏封面的可见高度，100% 表示用满当前可用区域。「封面纵向位置」用于调整裁剪位置。方形模式下，滑块按比例调整封面大小。两个模式共用大小设置，范围为 50%–100%，不影响歌词排版。

0.2.0 支持分别调整「媒体卡片位置」和「底部胶囊位置」。打开设置首页的对应卡片，拖动预览或滑块即可调整。选择「自动」可恢复指纹和导航区域避让。长歌名默认滚动，可在「封面与播放」中关闭。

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

音理音理可在「悬浮与外部歌词」中开启「第三方歌词 API 适配」。使用词幕或 SuperLyric 时，对应服务也需要正常运行。RC.33 起，播放器已经向媒体会话输出可识别的单句歌词时，音乐锁屏可在缺少整首歌词时显示当前句。

**Apple Music 歌词来源**　开启联网补词后，锁屏可能先显示按歌名搜索到的歌词。RC.36 起，同一首歌收到按歌曲 ID 匹配的歌词或词幕提供的歌词后，会优先显示匹配结果。词幕服务连接超时后，播放期间仍会有限重试。若诊断显示 `no service/no-provider`，请检查词幕服务及 `apple-music` 插件的作用域。关闭联网补词后，播放器和提供器都没有可用歌词时，歌词页会显示为空。

**对唱歌词（实验性）**　在「歌词样式」中默认开启。Apple Music 通过词幕传来左右声部标记时，原文与翻译按声部分边显示，两人同时演唱时各自高亮。关闭此选项或缺少声部标记时，沿用原来的对齐方式。

<details>
<summary>查看设置截图 · 歌词样式、亮屏时长、封面、通知和歌词提供器</summary>

### 设置首页、歌词样式与亮屏时长

<img src="docs/images/settings.png" width="620" alt="MD3 Expressive 设置首页及歌词对齐、字号、行距和亮屏时长选项">

### 专辑封面、查看通知与歌词提供器

<img src="docs/images/providers.png" width="620" alt="封面模式、通知展开方式和已安装的歌词提供器列表">

</details>

## 诊断与隐私

模块随 SystemUI 加载，平时根据播放、亮屏和界面变化在本地保留近期状态。布局检查复用系统绘制回调。模块没有单独的日志服务，不自动上传诊断报告。

| 场景 | 限制 |
| --- | --- |
| 亮屏 | 在 450、1650 和 3750 毫秒后采样，息屏或解锁时取消余下的采样。 |
| 播放变化 | 最近 192 条播放记录。异常或切歌时可开启 5 秒的详细记录，连续事件可延长。媒体状态查询最少间隔 5 秒，同时最多一项。 |
| 进程重启 | 关键变化合并后写入一份最多 16 KiB 的 SystemUI 缓存。超过 24 小时的旧文件在下次加载时会被忽略。 |
| 设置与导出 | 最近 16 条设置操作，报告只读取 24 小时内的记录。诊断弹窗处于前台时约每 5 秒刷新，关闭或离开前台后停止刷新。 |

解锁后仍可能记录播放器变化。0.3.0 开发版的媒体查询和快照写入线程空闲 30 秒后退出。联网补词属于独立的歌词功能。

## 反馈

首页标题下方会显示当前安装的版本号，反馈截图请保留这一行。出现问题后，在重启作用域前点首页右上角「⋮ → 诊断信息」，选择「复制诊断信息」或「保存为 TXT」。聊天软件可能截断长消息，建议发送 TXT 并附上操作步骤。诊断保留最近 256 条显示状态变化，不包含曲名、歌词正文、通知内容或文件路径。排查歌词来源时查看 `lyrics` 和 `bridge`，检查对唱声部标记时查看 `duet` 和 `rightRows`，排查封面清晰度时查看 `cover` 和分辨率。

原生 Pixel 若在解锁后再锁屏时丢失封面，请保持音乐播放，再次亮屏后停留在锁屏 5 秒。解锁后立即复制报告。Android 16 请保留报告开头的 `View / API 36` 和 `native-card/` 记录。Scene 布局还会分析最近一次亮屏，最多保留 96 条窗口和亮灭屏记录及最近 24 条布局记录。重启系统界面会清空记录。

RC.34 的 Scene 布局记录会分别标注音乐胶囊（`mini`）和通知按钮（`notifyPill`）的位置。`stackLift` 是通知上移距离，`fpOverlap` 是播放器与指纹区域的垂直重叠高度，单位均为像素。反馈亮屏闪烁时请保留 `entry` 和 `layout#` 记录。反馈歌词中断时请附上 `lyrics timeline` 中的 `bind` 和 `live-gap` 记录。

### 诊断字段

复现后停留 5 秒再导出。排查音理音理时，先从无词曲目切到有词曲目，点开锁屏歌词页。报告只反映 SystemUI 收到的信号，无法直接确认播放器内部选了哪个平台、是否尝试发送歌词。无需扩大模块作用域。

| 字段 | 可以核对的内容 |
| --- | --- |
| `current`、`lastNeri` | 当前曲目和切换播放器前最近一次音理记录。曲目编号只在本次锁屏窗口内有效。`mirror` 是媒体字段能否按单句歌词格式解析，`liveAccepted` 是实际接入结果。 |
| `Lyricon`、`SuperLyric` | 服务、提供方、回调计数、最近回调距今多久、歌曲匹配结果。计数可以跨曲目，需对照 `before` 和时间线。 |
| `path`、`sources` | 实际尝试过的来源和返回行数、占位或时间轴过滤、查询阶段耗时。并行查询显示完成顺序和相邻结果的间隔。 |
| `page`、`render` | 歌词页是否打开、是否绘制出行、换行时的绘制间隔和播放进度变化。间隔也会受暂停、界面切换和重绘频率影响。 |
| `selection`、`transitions` | 播放器选择、封面来源、卡片位置、通知和胶囊、取色、指纹遮罩、亮屏及解锁过渡。时间相对本次 SystemUI 模块加载。 |
| `alerts` | 绘制前的疑似异常，数值可相加。1 表示胶囊不可见，2 表示原生卡片可能露出或尚未移出屏幕，4 表示背景不可见，8 和 16 分别表示胶囊、背景的透明度突降。需用录屏确认实际闪帧。 |

RC.36 起，原生 Pixel 的 `cardFilter` 和 `keyFilter` 分别记录播放卡背景和锁屏快捷方式的适配状态。`p` 和 `c` 表示已接入的父、子方法数量，`hits` 表示进入对应锁屏绘制路径的次数。若取色或封面隐藏无效，请附上这两个字段。排查指纹样式时，保留 `lastZ`、`scaleBg`、`scaleFg` 和 `lastLayers`。

RC.37 起，原生 Pixel 的过渡记录包含 `scene`。如果人脸识别通过后仍停在锁屏，上滑又松手时音乐页消失，请保留 `going-away`、`fading-away` 和 `cancelled-exit` 附近的记录。胶囊下方仍有自定义文字时，请附上截图和对应的 `bottomLabels`（当前隐藏的提示容器数量）、`labelHits`（累计匹配次数）。模块只记录数量，不读取锁屏文字。

诊断在内存中循环保留最近 128 条界面事件、32 次歌词绑定和 256 条歌词事件。报告各节限制长度，超出时会提示省略。保存 TXT 使用系统文件选择器，模块不会自动上传报告。

## 构建

使用 JDK 21、Android SDK 37.2。

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Windows 使用 `gradlew.bat`。APK 位于 `app/build/outputs/apk/debug/`。更多适配与发布说明见 [MD3E.md](MD3E.md)。

## 贡献者

| 贡献者 | 主要贡献 |
| --- | --- |
| <a href="https://github.com/leyodr9000"><img src="https://avatars.githubusercontent.com/u/231487410?v=4&amp;s=64" width="32" height="32" alt="@leyodr9000" title="leyodr9000"></a> [leyodr9000](https://github.com/leyodr9000) | 音乐锁屏维护、Pixel 和类原生系统适配 |
| <a href="https://github.com/bqj6666"><img src="https://avatars.githubusercontent.com/u/104493813?v=4&amp;s=64" width="32" height="32" alt="@bqj6666" title="bqj6666"></a> [bqj6666](https://github.com/bqj6666) | [uwuAOSP 锁屏适配与 SystemUI 检查工具改进](https://github.com/leyodr9000/music-lock-screen/pull/1) |
| <a href="https://github.com/zyl6932"><img src="https://avatars.githubusercontent.com/u/161262739?v=4&amp;s=64" width="32" height="32" alt="@zyl6932" title="zyl6932"></a> [zyl6932](https://github.com/zyl6932) | 上游项目 [HyperMusicCover](https://github.com/zyl6932/HyperMusicCover) 作者 |

感谢参与上游和本项目开发的其他贡献者。

<a href="https://github.com/TakeKazeX"><img src="https://avatars.githubusercontent.com/u/22057194?v=4&amp;s=64" width="32" height="32" alt="@TakeKazeX" title="TakeKazeX"></a>
<a href="https://github.com/AritxOnly"><img src="https://avatars.githubusercontent.com/u/139556367?v=4&amp;s=64" width="32" height="32" alt="@AritxOnly" title="AritxOnly"></a>
<a href="https://github.com/claude"><img src="https://avatars.githubusercontent.com/u/81847?v=4&amp;s=64" width="32" height="32" alt="@claude" title="claude"></a>
<a href="https://github.com/Leaf-tk"><img src="https://avatars.githubusercontent.com/u/180035439?v=4&amp;s=64" width="32" height="32" alt="@Leaf-tk" title="Leaf-tk"></a>
<a href="https://github.com/hosizoraru"><img src="https://avatars.githubusercontent.com/u/63982994?v=4&amp;s=64" width="32" height="32" alt="@hosizoraru" title="hosizoraru"></a>
<a href="https://github.com/TIMENEXSakura"><img src="https://avatars.githubusercontent.com/u/187074788?v=4&amp;s=64" width="32" height="32" alt="@TIMENEXSakura" title="TIMENEXSakura"></a>
<a href="https://github.com/DaguDuiyuan"><img src="https://avatars.githubusercontent.com/u/19969616?v=4&amp;s=64" width="32" height="32" alt="@DaguDuiyuan" title="DaguDuiyuan"></a>
<a href="https://github.com/KotoriInSky"><img src="https://avatars.githubusercontent.com/u/59511589?v=4&amp;s=64" width="32" height="32" alt="@KotoriInSky" title="KotoriInSky"></a>
<a href="https://github.com/Amadeusssssss"><img src="https://avatars.githubusercontent.com/u/45653884?v=4&amp;s=64" width="32" height="32" alt="@Amadeusssssss" title="Amadeusssssss"></a>
<a href="https://github.com/Higanoneko"><img src="https://avatars.githubusercontent.com/u/50688679?v=4&amp;s=64" width="32" height="32" alt="@Higanoneko" title="Higanoneko"></a>
<a href="https://github.com/OyUvaa"><img src="https://avatars.githubusercontent.com/u/334864729?v=4&amp;s=64" width="32" height="32" alt="@OyUvaa" title="OyUvaa"></a>

[查看 GitHub 贡献统计](https://github.com/leyodr9000/music-lock-screen/graphs/contributors) · [查看完整提交历史](https://github.com/leyodr9000/music-lock-screen/commits/main/)

## 许可与致谢

本项目基于 [HyperMusicCover](https://github.com/zyl6932/HyperMusicCover) 修改，按 [GNU AGPL v3](LICENSE) 分发。保留上游 [NOTICE](NOTICE) 和第三方许可。感谢 [zyl6932](https://github.com/zyl6932) 及原项目贡献者。修改说明见 [MD3E.md](MD3E.md)。
