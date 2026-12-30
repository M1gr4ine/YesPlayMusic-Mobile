# YesPlayMusic Mobile v0.2.18

减少网易云歌曲使用 QQ 音源时的跳歌。单曲搜索漏掉原版时，播放器会从原专辑补查，并核对主唱和录音版本。

## 播放与匹配

- 遇到《POWER》《Flashing Lights》这类单曲搜索漏配的情况，播放器可以从专辑曲目表里找到原曲。这项改进适用于其他歌曲。
- 补查时会核对歌名、版本、专辑、发行日期、曲序和时长。主唱署名不同时，会查原唱的艺人资料确认别名。再次使用已保存的匹配时也会复核。
- 如果专辑或录音有多个可能结果，播放器会放弃这次补查，避免误播同名曲、翻唱或混音版。实际播放仍需账号有相应权限。

## 下载与验证

- Android 8.0 及以上，版本 **0.2.18**（versionCode 20）。沿用 v0.2.17 正式签名。上一版正式包用户可在「账号与设置」→「软件更新」检查更新。
- [下载 YesPlayMusic-Mobile-v0.2.18.apk](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/download/v0.2.18/YesPlayMusic-Mobile-v0.2.18.apk) · [SHA256SUMS.txt](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/download/v0.2.18/SHA256SUMS.txt)
- APK SHA-256 为 `b3cbc6887f03585556de8ae913c3d2c0ac684050f574e7b46b3a41a68de8710a`。
- 79 项 JavaScript 测试和 4,063 项 Java 检查通过。详见[验证记录](https://github.com/M1gr4ine/YesPlayMusic-Mobile/blob/v0.2.18/docs/VERIFICATION-v0.2.18.md)和[完整改动](https://github.com/M1gr4ine/YesPlayMusic-Mobile/compare/v0.2.17...v0.2.18)。

本项目是参考 [qier222/YesPlayMusic](https://github.com/qier222/YesPlayMusic) 的非官方 Android 客户端，采用 MIT 许可证。
