# YesPlayMusic Mobile

YesPlayMusic 的 Android 移动版，采用接近 Apple Music 的界面，并保留 YesPlayMusic 的音乐服务思路。项目基于 [qier222/YesPlayMusic](https://github.com/qier222/YesPlayMusic) 的开源项目与交互设计独立适配，**不是上游官方 Android 应用**，也不隶属于网易、腾讯、vivo、iQOO 或 Apple。

当前源码版本：**0.2.16**（versionCode 18）。本目录可以独立构建 APK，包含 Android 源码、实机截图和试用版安装包。

[下载最新版 APK](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/latest) · [v0.2.16 发布说明](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/tag/v0.2.16)

## 实机截图

下方是历史版本在 iQOO 手机上的实机截图，展示原版与 Material 3。状态栏、账号名称和当前播放内容保留了实机原样；歌曲、专辑封面与歌词的权利仍归各自权利人。

### Material 3 风格（0.2.14）

| 听听 | 我的 | 界面风格设置 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/m3-listen.png" width="250" alt="Material 3 听听页面" /> | <img src="docs/screenshots/m3-my.png" width="250" alt="Material 3 我的页面和歌单" /> | <img src="docs/screenshots/m3-settings.png" width="250" alt="Material 3 界面风格与外观设置" /> |

| 播放器封面 | 全屏双语歌词 |
| :---: | :---: |
| <img src="docs/screenshots/m3-player-cover.png" width="300" alt="Material 3 播放器封面页" /> | <img src="docs/screenshots/m3-player-lyrics.png" width="300" alt="Material 3 全屏双语滚动歌词" /> |

### 经典风格（0.2.9）

| 听听 | 我的 |
| :---: | :---: |
| <img src="docs/screenshots/listen.png" width="300" alt="听听页面" /> | <img src="docs/screenshots/my.png" width="300" alt="我的页面和歌单" /> |

| 播放器封面 | 全屏歌词 | 播放列表 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/player-cover.png" width="250" alt="播放器封面页" /> | <img src="docs/screenshots/player-lyrics.png" width="250" alt="全屏滚动歌词" /> | <img src="docs/screenshots/player-queue.png" width="250" alt="播放器列表" /> |

## 功能

- 源码版的「自动」模式并行查找同一版本的可播音源。第一路可播后最多再等 1.5 秒，优先选 FLAC，同一有损编码选码率较高的一路。音质相同或无法比较时优先原曲库。全屏播放器显示实际来源和已知音质。手选音源只使用指定平台。
- QQ 音乐按 FLAC 无损、320 kbps MP3、128 kbps MP3、AAC 的顺序尝试已获授权的音源。具体档位取决于歌曲和账号权限。无损不可用时会继续尝试可用的较低档位。
- 在听听、我的或搜索页点右上角头像，进入「账号与设置 → 界面风格」，可选原版、Material 3、映像或声刊。风格与浅色、深色、跟随系统的外观偏好分别保存。
- 映像使用推荐内容和当前曲目的封面，播放时可预览同步歌词。声刊以专辑名、队列序号和波形进度条呈现当前曲目。两种风格都能左右滑动封面切歌，在底部切换封面、歌词和播放列表，或点扬声器调整播放器音量。
- 网易云音乐和 QQ 音乐双账号搜索、歌单与播放；支持自动跨源回退与手动音源偏好设置。跨源选歌沿用 UNM / Yokaze 规则并额外核对主标题、版本标记（含紧贴汉字的英文标记如 `陈君豪Remix`）与专辑一致性，兼顾改名/译名歌手、重制版母带时长漂移、QQ 管道分隔副标题（如 `(Pt. 2|Explicit)`）与出处/合作标注（如 `(from ...)`），同时拦截 30 秒试听与异版录音；QQ 曲目收藏到网易云时要求署名重合。
- 登录用户信息、收藏、自建歌单编辑（名称、简介、重排、移除）、播放历史、跨源同步歌词（含翻译时间轴兼容替换与系统媒体歌词）及横屏歌词待机。
- Android 后台播放服务、通知栏媒体控制、锁屏媒体信息及 MediaSession/MediaBrowser 接口，可供 OriginOS 原子随身听等系统入口读取播放状态。
- 设置中的“允许与其他应用同时播放”默认开启。游戏等应用发声时可继续听歌，来电或通话时音乐仍会暂停。
- 经典风格的全屏播放器支持拖动波形进度条跳转。全屏播放器支持封面、同步滚动歌词和播放列表。上划展开全屏歌词；在全屏歌词顶部标签附近下拉回到封面，正文区域上下滑动浏览歌词；左滑打开播放列表，右滑回歌词。头像打开设置时有弹出动画；设置页支持下滑关闭。

系统卡片和通知的具体样式由 Android 与手机厂商控制，会随设备和 OriginOS 版本变化。

## 安装包

源码版启动后会在后台检查 GitHub Releases，发现更高的正式版时弹窗显示版本号、安装包大小和更新摘要。选择「稍后再说」可继续使用，本次启动不再提醒。选择「立即更新」后，应用会下载 APK，校验文件大小、SHA-256、包名、版本和签名，再由 Android 提示确认安装。首次更新可能需要在系统设置中允许 YesPlayMusic 安装应用。调试包和使用其他签名自行构建的 APK 无法直接覆盖为官方发布包。

点右上角头像，进入「账号与设置 → 软件更新」可查看当前版本。跳过启动提醒后，也可以在这里点「检查更新」重新打开新版弹窗。

试用 APK 放在 [`releases/`](releases/) 目录，并附有 SHA-256 校验文件。安装前可按下面的命令核对：

```sh
cd releases && sha256sum -c SHA256SUMS.txt
```

Windows PowerShell：

```powershell
Get-FileHash .\releases\YesPlayMusic-Mobile-v0.2.16.apk -Algorithm SHA256
```

本次播放器更新、同时播放设置和安装包一致性的验证结果见[验证记录](docs/VERIFICATION-v0.2.16.md)。安装包和 SHA-256 校验文件同时提供在 [GitHub Releases](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases)；`releases/` 目录保留同一份 APK，方便下载源码后直接试用。

## 登录与已知限制

- QQ 音乐账号密码登录可用；官方扫码确认在当前真机上仍可能返回“登录未完成”，因此请优先使用账号密码登录。
- 网易云扫码登录可用。短信验证码登录曾返回 `-462`，当前不保证可用。
- QQ 与网易云服务的接口、版权和播放权限由平台控制，可能变化；部分歌曲可能无法获取可播放链接。
- 项目不读取其他应用的私有 Cookie，也不包含用户账号凭据、签名密钥或设备调试日志。

## 从源码构建

需要 Python 3、JDK 和 Android SDK（Platform 与 Build Tools）。无需安装 Gradle；构建脚本不会下载工具或包含签名私钥。SDK 环境变量和详细参数见[构建说明](docs/BUILDING.md)。

构建本机调试 APK：

```sh
python3 build-apk.py --debug
```

Windows 可以运行：

```powershell
py -3 .\build-apk.py --debug
```

Release APK 需要你自己的签名密钥。请将密钥保存在仓库目录之外，并按[构建说明](docs/BUILDING.md)设置签名环境变量，不要把密钥或密码提交到代码仓。

## 目录结构

```text
assets/                 移动端页面、样式、交互与播放器动画
src/                    Android 原生播放、媒体会话、登录和音乐 API
res/                    Android 图标、通知图标和主题资源
tests/js/               页面逻辑测试（Node.js 内置测试运行器）
tests/java/             原生匹配、协议与数据逻辑测试
docs/BUILDING.md        独立构建指南
docs/screenshots/       经典与 Material 3 两套手机实机页面截图
releases/               试用 APK 与 SHA-256 校验文件
AndroidManifest.xml     Android 权限、组件和版本信息
build-apk.py            便携 APK 构建脚本
run-tests.py            一键运行全部测试
LICENSE                 MIT 许可证
NOTICE.md               上游来源、协议参考和媒体权利说明
```

## 项目来源与许可证

本移动客户端参考 [YesPlayMusic](https://github.com/qier222/YesPlayMusic) 的产品思路，并依据 MIT 许可证发布。上游版权和许可证文本保留在 [LICENSE](LICENSE)，第三方接口与媒体内容说明见 [NOTICE.md](NOTICE.md)。歌曲、专辑封面、歌词、平台名称和商标的权利仍归各自权利人所有；随仓库提供的截图仅用于展示应用界面，其中的媒体内容不随源代码一并采用 MIT 许可。


