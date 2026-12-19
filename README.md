# 音乐锁屏 · Music Lock Screen

面向 PixelOS 17 的 LSPosed 音乐锁屏模块。基于 [HyperMusicCover](https://github.com/zyl6932/HyperMusicCover) 修改。

## 功能

- 锁屏专辑封面、媒体控制、时钟取色和通知胶囊
- 歌词与翻译、逐字高亮、行距和字号调节
- 可调歌词页亮屏时长
- MD3 Expressive 设置界面与自适应图标

## 使用

需要支持的 PixelOS 17 设备、Root 和 LSPosed。安装模块后，在 LSPosed 中仅勾选系统界面（com.android.systemui），重启系统界面。打开应用配置锁屏效果。

在锁屏播放卡点击「封面」展开，轻点封面切换歌词，点击「收起」返回壁纸。歌词不完整时可启用对应播放器的歌词提供器。网易云音乐可使用词幕的 163-music 插件，插件作用域仅勾选网易云音乐。联网补词默认关闭。

## 构建

使用 JDK 21、Android SDK 37.2。

```bash
./gradlew :app:assembleDebug -PmcVersionName=0.1.0-pixel -PpixelSourceUrl=https://github.com/leyodr9000/music-lock-screen
```

Windows 使用 `gradlew.bat`。APK 位于 `app/build/outputs/apk/debug/`。更多适配与发布说明见 [MD3E.md](MD3E.md)。

当前构建沿用上游包名，安装前注意与原版的包名及签名兼容性。模块代码更新后需重启系统界面。锁屏实现依赖 PixelOS 的 SystemUI 结构，其他系统的兼容性尚未验证。

## 许可与致谢

本项目按 [GNU AGPL v3](LICENSE) 分发。保留上游 [NOTICE](NOTICE) 和第三方许可。感谢 [zyl6932](https://github.com/zyl6932) 及原项目贡献者。修改说明见 [MD3E.md](MD3E.md)。
