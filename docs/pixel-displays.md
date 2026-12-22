# Pixel 锁屏布局验证范围

RC.38 的尺寸测试覆盖 25 款设备。四款折叠屏的内外屏分别测试，共 29 组。机型范围参考 [Android 16 支持设备](https://developer.android.com/about/versions/16/get?hl=en)、[Android 16 发布说明](https://developer.android.com/about/versions/16/release-notes?hl=en) 和 [Android 17 支持设备](https://developer.android.com/about/versions/17/get?hl=en)，并纳入出厂搭载相应系统的机型。

下表采用 Google 的 [Pixel 手机硬件规格](https://support.google.com/pixelphone/answer/7158570?hl=en) 和 [Pixel Tablet 硬件规格](https://support.google.com/googlepixeltablet/answer/13555146?hl=en)。英寸为标称屏幕对角线，分辨率为面板像素。折叠屏按外屏、内屏排列。系统缩放和分辨率设置可能改变锁屏窗口的实际尺寸。

| Pixel 机型 | 屏幕（英寸） | 分辨率 | 本项目涉及的系统 |
| --- | --- | --- | --- |
| 6 | 6.4 | 1080 × 2400 | 16、17 |
| 6 Pro | 6.7 | 1440 × 3120 | 16、17 |
| 6a | 6.134 | 1080 × 2400 | 16、17 |
| 7 | 6.3 | 1080 × 2400 | 16、17 |
| 7 Pro | 6.7 | 1440 × 3120 | 16、17 |
| 7a | 6.1 | 1080 × 2400 | 16、17 |
| Fold | 5.8 / 7.6 | 1080 × 2092 / 2208 × 1840 | 16、17 |
| Tablet | 10.95 | 2560 × 1600 | 16、17 |
| 8 | 6.2 | 1080 × 2400 | 16、17 |
| 8 Pro | 6.7 | 1344 × 2992 | 16、17 |
| 8a | 6.1 | 1080 × 2400 | 16、17 |
| 9、9a、10、10a | 6.3 | 1080 × 2424 | 16、17 |
| 9 Pro、10 Pro | 6.3 | 1280 × 2856 | 16、17 |
| 9 Pro XL、10 Pro XL | 6.8 | 1344 × 2992 | 16、17 |
| 9 Pro Fold | 6.3 / 8 | 1080 × 2424 / 2076 × 2152 | 16、17 |
| 10 Pro Fold | 6.4 / 8 | 1080 × 2364 / 2076 × 2152 | 16、17 |
| 11 | 6.3 | 1080 × 2424 | 17 |
| 11 Pro | 6.3 | 1280 × 2856 | 17 |
| 11 Pro XL | 6.8 | 1344 × 2992 | 17 |
| 11 Pro Fold | 6.5 / 8 | 1080 × 2342 / 2076 × 2152 | 17 |

## 如何理解测试结果

- [屏幕尺寸测试](../app/src/test/java/com/os4/musiccover/pixel/PixelDisplayTest.java) 使用面板规格和模拟的密度、指纹范围及手势区，检查裁剪、避让、大屏分栏和触摸区域。运行时直接读取当前窗口和控件的坐标。
- [封面布局测试](../app/src/test/java/com/os4/musiccover/pixel/PixelCoverTest.java) 另用 Pixel 7 Pro、9 Pro XL、10 Pro 的日志坐标复核。以 10 Pro 的 1280 × 2856 窗口为例，无通知胶囊和快捷方式、底部保留 72 像素手势区时，可用高度从 637 增至 1201 像素。
- 在同一台 10 Pro 上，天气预报展开时，系统播放卡的原始上沿从 744 移到 1116 像素。RC.39 的 Scene 布局以这个上沿为界，给日期和天气留出空间。按上述手势区模拟，封面和歌词可用范围为 1116 至 1945 像素。底部有控件时，播放卡改到指纹上方，可用范围缩至 1116 至 1381 像素。空间不足时，优先保留系统播放卡和收起功能。
- Android 16 使用 View，Android 17 按系统界面实际结构选择 Scene 或 View。大屏横向布局要求窗口高度至少 600 dp。若缺少可靠的指纹坐标，模块会保留原有布局策略。
- 尺寸测试无法验证各机型的 SystemUI 挂钩、触控和动画。折叠屏和平板仍需真机验证。若出现遮挡，请保留诊断报告中的 root、stage、fp、artColumn、footerInset 和 coverHeight，以及同一页面的截图。
