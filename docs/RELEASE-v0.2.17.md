# YesPlayMusic Mobile v0.2.17

新增「映像」和「声刊」两种界面。自动选源会比较网易云音乐和 QQ 音乐的可用音质，支持 QQ 音乐 FLAC 无损播放。现在也可以在应用内检查更新。

## 界面与手势

- 在「账号与设置」的「界面风格」中切换四种风格。「映像」用专辑封面作背景，直接显示当前歌词和译文。「声刊」突出专辑名和队列序号，拖动波形即可跳转。
- 两种新风格都能在全屏封面上左右滑动切歌，轻点封面展开歌词。查看歌词或队列时，底部仍可控制播放和音量。
- 左右滑动切换主页时，顶部栏保持固定。编辑长歌单时，勾选和调整顺序只更新受影响的行。

## 音源与歌词

- 「自动」模式同时查询两个平台。找到第一个可播音源后，最多再等 1.5 秒比较音质。账号有权限时优先选无损，同一种有损编码优先选高码率。播放页会显示实际音源和已知音质。
- 改进跨平台的译名和版本匹配。再次播放时会核对之前匹配的录音，减少同名歌曲、现场版或混音版误配。切歌后，上一首歌迟到的歌词不会覆盖当前歌词。

## 应用内更新

从本版开始，应用会在启动时检查新版本。也可以进入「账号与设置」→「软件更新」手动检查。确认更新后，应用会下载并核对安装包的大小、SHA-256、包名、版本和签名，再交给 Android 系统确认安装。

## 下载与验证

- Android 8.0 及以上，版本 **0.2.17**（versionCode 19）。沿用 v0.2.16 正式签名，可直接覆盖安装上一版正式包。
- [下载 YesPlayMusic-Mobile-v0.2.17.apk](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/download/v0.2.17/YesPlayMusic-Mobile-v0.2.17.apk) · [SHA256SUMS.txt](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/download/v0.2.17/SHA256SUMS.txt)
- APK SHA-256 为 `23a10e27b127f8625676f83bebce8ff2aa1a85b0a902cbda4d8919fae2c7b4e4`。
- 79 项 JavaScript 测试和 4,026 项 Java 检查通过。详见[验证记录](https://github.com/M1gr4ine/YesPlayMusic-Mobile/blob/v0.2.17/docs/VERIFICATION-v0.2.17.md)和[完整改动](https://github.com/M1gr4ine/YesPlayMusic-Mobile/compare/v0.2.16...v0.2.17)。

本项目是参考 [qier222/YesPlayMusic](https://github.com/qier222/YesPlayMusic) 的非官方 Android 客户端，采用 MIT 许可证。
