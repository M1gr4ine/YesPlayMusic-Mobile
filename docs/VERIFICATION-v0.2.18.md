# v0.2.18 发布验证

## 自动测试与匹配验证

从 `6282d11` 导出源码，将版本改为 0.2.18（versionCode 20），运行 `run-tests.py` 全量测试。79 项 JavaScript 测试和 4,063 项 Java 检查全部通过。新增用例覆盖单曲漏配、候选无播放权限、艺人别名核验、缓存复查和歧义排除。

使用两个平台的公开曲目信息，对《POWER》和《Flashing Lights》各模拟三种单曲搜索失败情形。旧版在这 6 次验证中均未匹配到原曲，修复后 6 次都选中了预期的 QQ 歌曲 MID 和媒体 MID。验证止于选曲，未申请音频播放地址。

## 正式安装包

- [正式 APK](../releases/YesPlayMusic-Mobile-v0.2.18.apk) 大小为 411,435 字节，SHA-256 为 `b3cbc6887f03585556de8ae913c3d2c0ac684050f574e7b46b3a41a68de8710a`。[校验清单](../releases/SHA256SUMS.txt) 中的 10 个安装包均已核对。
- 经 aapt2 检查，包名为 `dev.yesplaymusic.probe`，版本为 `0.2.18`（versionCode 20），未启用调试。通过 zipalign 对齐检查及 APK v2、v3 签名验证。
- 正式签名证书 SHA-256 与 v0.2.17 一致，为 `50afa37c0a03640052904db80b28594ab70c677b510367d131513c1eb1aa2759`。
- 与 v0.2.17 正式包逐项比较，24 个非签名文件中只有 `AndroidManifest.xml` 和 `classes.dex` 发生变化。

## 手机验证范围

测试设备沿用原有测试签名和 0.2.17 版本号覆盖安装了修复包。回读的 `base.apk` 与装机包 SHA-256 一致。该包与本次正式包的 24 个非签名文件中，只有 `AndroidManifest.xml` 不同，`classes.dex` 和页面资源均逐字节一致。

测试签名与正式签名不同，两个安装包不能互相覆盖。本次未在手机上安装正式包，也未独立验证这两首歌在真实账号下的播放授权和音频输出。
