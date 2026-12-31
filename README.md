<div align="center">
  <img src="docs/app-icon.svg" width="96" height="96" alt="YesPlayMusic Mobile 应用图标" />
  <h1>YesPlayMusic Mobile</h1>
  <p>在 Android 上听网易云音乐和 QQ 音乐，配同步双语歌词与四种可切换界面。</p>
  <p>
    <img src="https://img.shields.io/badge/Android-8.0%2B-4B5563?style=flat&labelColor=1F2328" alt="支持 Android 8.0 及以上" />
    <a href="https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/latest"><img src="https://img.shields.io/badge/Release-APK-FA3157?style=flat&labelColor=1F2328" alt="下载正式版 APK" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-4B5563?style=flat&labelColor=1F2328" alt="MIT 许可" /></a>
  </p>
  <p>
    <a href="https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/latest"><strong>下载 APK</strong></a>
    ·
    <a href="#gestures">风格与手势</a>
    ·
    <a href="docs/BUILDING.md">构建指南</a>
  </p>
</div>

<br />

<p align="center">
  <img src="docs/screenshots/m3-player-cover.png" width="30%" alt="Material 3 播放器封面页" />
  <img src="docs/screenshots/m3-player-lyrics.png" width="30%" alt="Material 3 同步歌词页" />
  <img src="docs/screenshots/m3-listen.png" width="30%" alt="Material 3 听听主页" />
</p>

<p align="center"><sub>界面示例（Material 3 风格）</sub></p>

<details>
<summary>查看其余页面与原版风格</summary>

<br />

<p align="center"><strong>Material 3</strong></p>
<p align="center">
  <img src="docs/screenshots/m3-my.png" width="35%" alt="Material 3 我的页面" />
  <img src="docs/screenshots/m3-settings.png" width="35%" alt="Material 3 账号与设置页" />
</p>

<p align="center"><strong>原版</strong></p>
<p align="center">
  <img src="docs/screenshots/player-cover.png" width="30%" alt="原版播放器封面页" />
  <img src="docs/screenshots/player-lyrics.png" width="30%" alt="原版同步歌词页" />
  <img src="docs/screenshots/player-queue.png" width="30%" alt="原版播放队列页" />
</p>
<p align="center">
  <img src="docs/screenshots/listen.png" width="35%" alt="原版听听主页" />
  <img src="docs/screenshots/my.png" width="35%" alt="原版我的页面" />
</p>

</details>

<a name="gestures"></a>

## 风格与手势

点右上角头像进入「账号与设置」。在「界面风格」里选布局，在「外观」里单独选浅色、深色或跟随系统。

### 四种界面风格

| 风格 | 页面与播放器特点 |
| --- | --- |
| **原版** | 默认风格。拖动波形进度条可跳转。展开歌词或播放列表时，封面和播放控件随页面向上收起。 |
| **Material&nbsp;3** | 沿用原版的播放布局，搭配 Material Design 3 配色、圆角卡片和胶囊形按钮。 |
| **映像** | 在「听听」顶部横滑或点圆点切换推荐卡片。播放页用专辑封面铺满背景，直接显示当前一句歌词和可用的译文。 |
| **声刊** | 「听听」把带编号的「今日曲目」排在「精选歌单」前。播放页用大标题展示专辑名，封面圆标显示队列序号，波形进度条可拖动。 |

### 手势与常用操作

- **主页面**　左右滑动切换「听听」「我的」「搜索」，顶部栏保持固定。在歌单栏或搜索筛选条上横滑，只滚动栏内内容。
- **迷你播放器**　在歌曲信息上左滑切到下一首，右滑切到上一首。轻点进入全屏，右侧可收藏、播放或暂停、打开播放列表。
- **全屏播放**　拖动进度条跳转播放位置。歌手或专辑名可点击时，点开即可查看详情。在封面或标签栏上滑，展开歌词或播放列表。
- **歌词与播放列表**　左滑看播放列表，右滑回歌词。上下翻看歌词会暂停自动跟随，停手几秒后恢复。从歌词区顶部下拉可回到封面。

### 映像与声刊的快捷操作

这两种风格在打开歌词或播放列表后，底部仍能控制播放。左侧可切换播放模式，右侧的扬声器可以调节音量或静音。

- **切歌与看词**　在全屏封面上左滑切到下一首、右滑切到上一首，点封面打开完整歌词。「映像」的歌词预览区也支持这些操作。
- **返回封面**　点左上角箭头、顶部歌名或底部封面图标，也可以再点一次已选中的「歌词」或「播放列表」。回到封面后再点左上角箭头，收起播放器。

## 双平台、音质与歌单

- **双平台账号** 在「账号与设置」里可分别登录网易云音乐与 QQ 音乐。网易云推荐扫码登录，QQ 音乐推荐账号密码登录。可播曲目与音质受账号授权和平台限制。
- **自动选源与手动切换** 默认的「自动」模式会同时查找两个平台的同版本音源，首个可用结果返回后最多再等 1.5 秒比较音质。优先选择已授权的无损 FLAC。有损编码相同时优先高码率，音质相同或不可直接比较时优先原曲库。也可手动切到「网易云音乐」或「QQ 音源」只走单一平台，切到「QQ 音源」后搜索默认查 QQ 曲库。播放页会标明实际音源和已知音质。
- **收藏去向** 收藏统一写入网易云音乐账号。网易云歌曲借 QQ 音源播放时仍按原网易云歌曲收藏。QQ 曲目会先核实对应的网易云版本再收藏，无法确认对应版本时会提示无法收藏。
- **自建歌单编辑** 仅支持当前网易云账号自己创建的普通歌单，不含订阅歌单和「我喜欢的音乐」。在歌单页可修改名称与简介、移除歌曲，曲目完整载入后还能调整顺序。

## 歌词、横屏与后台播放

- **同步双语歌词** 播放页随进度滚动歌词，有译文时，点「译」即可显示或隐藏中文翻译。设置默认开启「在系统播放卡片显示歌词」，支持的系统播放卡片会用标题显示当前一句，歌名与歌手移到副标题。
- **横屏歌词** 手机横放进入宽屏布局后，可以一边看同步双语歌词，一边查看时间、电量和专辑封面，也能直接切歌。点锁形图标即可锁定横屏，避免转动手机或误按返回键时退出。再点一次解锁。
- **后台播放** 支持后台播放和系统媒体控制。设置默认开启「允许与其他应用同时播放」，游戏或其他应用发声时不打断音乐，来电通话仍会自动暂停。
- **在线播放与缓存** 歌曲仅在线播放，不会保存到本机。在「账号与设置」的「存储」里可随时清除封面图片与网络缓存。

## 安装与更新

应用内更新仅适用于与 GitHub 正式版签名一致的安装包。自行构建或测试版请使用原签名密钥构建新版并覆盖安装。卸载会清除本地应用数据。

支持 Android 8.0 及以上系统。可从 [GitHub Releases](https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/latest) 下载安装 APK，或按下方步骤从当前源码自行构建。应用启动时会自动检查更新，也可在「账号与设置」的「软件更新」里手动点「检查更新」。

## 构建与测试

构建不依赖 Gradle，需要 Python 3、JDK 和 Android SDK（Platform 与 Build Tools），运行页面测试另需 Node.js 18 及以上。

```sh
# 构建调试版 APK，输出到 dist/YesPlayMusic-Mobile-debug.apk
python3 build-apk.py --debug

# 只跑页面逻辑测试（Node.js 18+）
python3 run-tests.py --js-only

# 跑页面与原生 JVM 全量测试（需提供真实的 org.json jar）
python3 run-tests.py --json-jar /path/to/json.jar
```

正式版签名、自定义 SDK 路径与环境变量配置见 [构建指南](docs/BUILDING.md)。

## 说明与许可

本项目为非官方独立 Android 实现，参考了 [YesPlayMusic](https://github.com/qier222/YesPlayMusic)，与原项目、网易云音乐及 QQ 音乐均无隶属关系。

本项目代码按 MIT 许可发布，详见 [LICENSE](LICENSE) 与 [NOTICE.md](NOTICE.md)。截图与界面示例中涉及的歌曲信息、封面和歌词归各自权利人所有。
