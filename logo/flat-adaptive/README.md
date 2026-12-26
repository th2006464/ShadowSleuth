# 双影密探 · 扁平自适应图标

![圆形、圆角方形、连续圆角以及浅色和深色主题图标预览](./preview.png)

两张错开的照片代表重复图片。放大镜里再现了同一座山峰，呼应以图找图。最后两枚是主题配色示意，实际颜色由系统决定。

[矢量原图](./ShadowSleuth.svg) · [512 × 512 PNG](./ShadowSleuth-512.png) · [Android 资源](./res/)

## 如何启用

这个目录独立于 App 的构建目录。要启用新版图标，将这里的 `res/` 内容合并到 `app/src/main/res/`，保留现有五档 PNG。项目的 `android:icon` 和 `android:roundIcon` 已经指向 `@mipmap/ic_launcher`，无需修改清单或 Kotlin 代码。

- **Android 8.0 起**，`mipmap-anydpi-v26/ic_launcher.xml` 组合纯色背景与矢量前景，桌面启动器决定图标外形。
- **Android 13 起**，`mipmap-anydpi-v33/ic_launcher.xml` 额外提供单色图层，供支持主题图标的启动器使用。
- **设计预览**使用 SVG 和 PNG。它们已经包含背景，请勿把整张图再用作自适应前景。

## 裁切检查

按 [Android 自适应图标规范](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive) 使用 108 × 108 dp 画布。背景铺满画布，照片和镜柄都位于中心直径 66 dp 的安全圆内。彩色与单色前景距中心最远约 32.1 dp，未超过 33 dp 安全半径。

已用 Android SDK 34 的 AAPT2 将这套资源与仓库原有五档 PNG 一起编译、链接，并核对了两个版本的图层引用。上图是模拟蒙版预览。
