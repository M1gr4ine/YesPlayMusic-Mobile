# YesPlayMusic Mobile v0.2.16

经典播放器换上了新图标和波形进度条。现在也可以一边听歌一边玩游戏，来电和通话时音乐仍会暂停。

## 播放器与收藏

- 经典风格的全屏播放器将音源入口移到右上角，并在歌名旁加入收藏按钮。拖动波形进度条即可跳转。波形由曲目 ID 生成，用于区分歌曲，不代表实际音量。
- 全屏和迷你播放器在收藏操作成功后同步更新爱心。切歌后，上首歌迟到的收藏结果不会点亮当前歌曲的爱心。
- 调整 Material 3 风格下的收藏动画和菜单背景效果。

## 与其他应用同时播放

设置里的“允许与其他应用同时播放”默认开启。想让其他应用播放音频时打断音乐，可以关闭这个开关。

## 下载与验证

- Android 版本为 **0.2.16**（versionCode 18）。沿用 v0.2.15 的发布签名，可直接覆盖安装上一版正式包。
- [下载 YesPlayMusic-Mobile-v0.2.16.apk](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/download/v0.2.16/YesPlayMusic-Mobile-v0.2.16.apk) · [SHA256SUMS.txt](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/download/v0.2.16/SHA256SUMS.txt)
- APK SHA-256 为 `d8ec820ffae741d41bd48996192908ecf849fe9baebdbcac38d03477a40607b5`。
- 42 项 JavaScript 测试和 406 项 Java 检查通过。详见[验证记录](https://github.com/M1gr4ine/YesPlayMusic-Mobile/blob/v0.2.16/docs/VERIFICATION-v0.2.16.md)和[完整改动](https://github.com/M1gr4ine/YesPlayMusic-Mobile/compare/v0.2.15...v0.2.16)。

本项目是基于 [qier222/YesPlayMusic](https://github.com/qier222/YesPlayMusic) 的非官方 Android 客户端，采用 MIT 许可证。
