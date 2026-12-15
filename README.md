# 礼物驿站（GiftStation）

[![License](https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square)](LICENSE)
[![Android](https://img.shields.io/badge/Android-6.0%2B-3DDC84.svg?style=flat-square&logo=android&logoColor=white)](#安装前提与安全提示)
[![Version](https://img.shields.io/badge/Version-3.0.0-orange.svg?style=flat-square)](CHANGELOG.md)
![ABI](https://img.shields.io/badge/ABI-armeabi--v7a%20%7C%20arm64--v8a-lightgrey.svg?style=flat-square)
![Java](https://img.shields.io/badge/Java-17-ED8B00.svg?style=flat-square&logo=openjdk&logoColor=white)
[![GitHub Release](https://img.shields.io/github/v/release/YJiva/GiftStation?style=flat-square&logo=github)](https://github.com/YJiva/GiftStation/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/YJiva/GiftStation/total?style=flat-square&logo=github)](https://github.com/YJiva/GiftStation/releases)
[![请作者喝咖啡](https://img.shields.io/badge/%E8%AF%B7%E4%BD%9C%E8%80%85%E5%96%9D%E6%9D%AF%E5%92%96%E5%95%A1-FFC65C.svg?style=flat-square)](#支持作者)

礼物驿站（GiftStation）- 面向 **Android TV / 电视盒子 / 投影仪** 的圣诞大屏互动应用：电视上是一棵圣诞树和一堆礼物盒，**每一份保存的祝福都是一个礼物盒**；朋友用手机扫码挑包装、送礼物；礼物在宴会开启时间前全部锁定，到点才能拆开文字、图片、视频和语音。

本版升级到 **3.0.0**：新增首次开屏教程、专门日历时间选择器、长按录音的圆形语音按钮、历史宴会（右右左左进入）、独立端口的多宴会管理页，以及可上传 / 可切换的循环背景音乐。

- 应用名称：**礼物驿站**
- 包名：`com.giftstation.tv`
- 最低系统：**Android 6.0（API 23）**
- 目标系统：Android 14（API 34）
- 版本：**3.0.0（versionCode 3）**
- 支持 ABI：`armeabi-v7a`、`arm64-v8a`

## 安装包

构建产物位于 [`dist/`](dist/)，也可以从 [GitHub Releases](https://github.com/YJiva/GiftStation/releases/latest) 直接下载：

| 文件 | ABI | 适用设备 |
| --- | --- | --- |
| [`GiftStation-release-v7a.apk`](https://github.com/YJiva/GiftStation/releases/download/v3.0.0/GiftStation-release-v7a.apk) | armeabi-v7a | 32 位电视 / 电视盒子 / 投影仪 |
| [`GiftStation-release-v8a.apk`](https://github.com/YJiva/GiftStation/releases/download/v3.0.0/GiftStation-release-v8a.apk) | arm64-v8a | 64 位电视 / 电视盒子 / 投影仪 |

两个 APK 均已签名，APK Signature Scheme v1 + v2，最低 SDK 23。**按电视 CPU 架构只安装其中一个即可。**

```powershell
adb install -r dist\GiftStation-release-v8a.apk
```

校验值见 [`dist/SHA256SUMS.txt`](dist/SHA256SUMS.txt)（Release 附件中也包含同名文件）。

每次发布还会把这两个 APK 和 [`SHA256SUMS.txt`](https://github.com/YJiva/GiftStation/releases/download/v3.0.0/SHA256SUMS.txt) 作为 [GitHub Release](https://github.com/YJiva/GiftStation/releases/latest) 的附件，便于没有源码的用户直接下载。

## 首次开屏教程

第一次启动会先显示 4 页使用教程（只显示一次）：

1. 礼物盒与开启时间的关系；
2. 遥控器玩法：方向键、OK、**左左右右**进入当前宴会设置、**右右左左**进入历史宴会；
3. 朋友用手机送礼物，以及圆形语音按钮的用法；
4. 多宴会管理页的地址和用途。

教程可以由遥控器方向键和 OK 操作，也可以点“跳过教程”。中途退出（未跳过也未完成）的情况下，下次启动会重新出现。完成后会写入本地标记，不再重复提示。

![首次使用教程](docs/screenshots/onboarding.png)

## 电视首页：圣诞树下的礼物盒

![圣诞礼物首页](docs/screenshots/main-locked.png)

- 到达开启时间后，小锁消失、礼物盒可以拆开：

![解锁后的首页](docs/screenshots/main-unlocked.png)

- **一场宴会里，每一个礼物盒对应一份本地保存的 Blessing**。
- 未到“开启时间”时礼物盒全部上锁；按 OK 弹出：

  > 还没到时候呐，再等一等吧

  并显示开启时间/倒计时。未设置开启时间时显示“宴会开启时间还没有设置”。
- 到达开启时间后，锁消失、选中的礼物盒出现星光；按 OK 可以打开文字、图片、视频和语音礼物。
- 首页顶部显示当前宴会名称、开启状态/倒计时；右上角在布置窗口内显示“布置礼物中 · 剩余时间”。新礼物到达时会自动出现并提示。
- 每页 8 个礼物盒（4 列 × 2 行），礼物多时用左右键翻页，底部显示“第 X/Y 页”。
- 首页会循环播放当前宴会的背景音乐（如果已设置）。打开视频/语音礼物时背景音乐自动降低音量，关闭后恢复；打开文字/图片时继续播放。

![未到时间的提示](docs/screenshots/locked-prompt.png)

## 当前宴会设置：左、左、右、右

在首页没有弹层时依次按 **左、左、右、右** 进入“宴会设置”，编辑**当前宴会**的：

- 宴会名称；
- 主题（当前只有“圣诞”，但保留多主题列表界面）；
- 布置开始 / 布置截止 / 开启时间；
- 二维码公开与关闭；
- 本地写一条。

![宴会设置及二维码](docs/screenshots/event-settings.png)

### 专门日历 + 时间选择器

时间不再用文本框输入。点击任意时间字段会进入专门的日历时间选择器：

- 月历按周一至周日排列，可用方向键在日期之间移动；选中日期会实时更新；
- 右侧是 24 小时制的小时/分钟选择器，可在数字上按上下键调整；
- 顶部有 **现在 / 1小时后 / 1天后** 快捷按钮；
- 底部“确定 / 取消”，方向键可到达；确认后时间回填到设置页。
- 时间字段显示为 `yyyy-MM-dd HH:mm ▾`；按 OK 打开选择器。

![日历时间选择器](docs/screenshots/calendar-picker.png)

说明：

- 时间按绝对时间（毫秒时间戳）保存，显示时使用各自设备本地时区；**建议电视、管理页浏览器和手机处于同一个时区**。
- “布置开始/截止”决定朋友扫码发送礼物的窗口；“开启时间”决定礼物能否拆开，两者互相独立。
- 如果还没在当前宴会上设置时间，设置页会临时填入“现在 ~ 2 小时后”和“2 小时后开启”，保存后才真正写入。
- 保存宴会时如果当前布置窗口已经结束，会保存开启时间和活动信息、关闭二维码；如果布置窗口仍有效，则同时公开二维码。
- “关闭二维码”只停掉手机布置通道，保留已收到的礼物、宴会名称、时间和背景音乐。

## 历史宴会：右、右、左、左

在首页没有弹层时依次按 **右、右、左、左** 进入历史宴会列表。

![历史宴会列表](docs/screenshots/history.png)

- 列表展示**不是当前宴会的其他宴会**，按创建时间从新到旧排列。
- 每条显示名称、开启时间、布置时间、礼物数量；如果设置了背景音乐也会显示。
- 按 OK 弹出操作：**查看历史礼物** / **删除宴会**。
- “查看历史礼物”复用首页的礼物墙、锁定规则、文字弹窗和媒体播放；顶部保留“返回键回列表”提示。
- “删除宴会”需要再次确认；会同时删除该宴会的所有礼物、媒体文件和自定义背景音乐。删除后不可恢复。
- 当前宴会不在历史列表中；要查看当前宴会的礼物直接回首页即可。要创建/切换当前宴会，请使用下方开放管理页。

> 当前宴会经过布置、开启并结束以后，用管理页新建并切换到下一场宴会，旧宴会就会进入历史列表。电视上的“宴会设置”只编辑当前宴会，新建和切换当前宴会在管理页完成。

## 开放管理页：另一个端口、适配手机和电脑

电视端应用启动后会一直运行一个**独立端口**的管理页（不依赖二维码通道是否开启）：

- 默认地址：`http://<电视IP>:8090/`
- 端口范围：8090–8099（被占用时自动顺延，界面会显示实际端口）
- 电视上的“宴会设置”“历史宴会”和首次教程都会显示实际地址
- 可通过电脑或手机的同一局域网浏览器打开
- **开放页面，没有登录鉴权**：同一局域网内知道地址的人都可以查看、修改和删除宴会/礼物/背景音乐，请只在可信网络使用

![管理台（电脑）](docs/screenshots/admin-desktop.png)

![管理台（手机，390px 宽度）](docs/screenshots/admin-mobile.png)

### 宴会管理

- 查看全部宴会及状态：当前、已开启、即将开启、未设置时间；
- 新建宴会（名称、主题、布置窗口、开启时间、可选预置背景音乐、是否立即设为当前）；
- 编辑宴会名称、主题、布置开始/截止、开启时间；
- 设为当前宴会（会关闭原来打开的二维码通道，需要在电视上重新开启）；
- 删除宴会（确认后连同里面的礼物、媒体和自定义背景音乐一起删除）；
- 显示当前宴会的手机二维码通道状态和手机祝福页链接（通道开启时）。

### 礼物与媒体内容管理

![礼物与背景音乐管理](docs/screenshots/admin-gifts.png)

- 按宴会查看礼物：文字/膜拜可直接查看；图片、视频、语音会在卡片内预览/播放；
- 添加礼物：文字、图片、视频、语音、膜拜；
- 编辑礼物：发送者、祝福语、包装；媒体礼物可替换文件；也可以切换类型；
- 删除礼物（确认后删除对应媒体文件）；
- 上传大小限制：图片 20MB、视频 300MB、语音 80MB；
- 礼物媒体在管理页内直接预览，接口支持 HTTP Range，视频/语音可以拖动进度；
- 查看、修改的文字和媒体都保存在电视本地 `files` 目录中。

管理页对应的礼物内容和电视端礼物墙共用同一份本地数据；管理页修改后首页和历史礼物预览会自动刷新，历史宴会列表会在重新进入或返回时刷新。

### 循环背景音乐

- 每个宴会可以独立设置背景音乐；
- 预置音乐（随 APK 内置 WAV）：
  - 铃儿响叮当；
  - 平安夜；
  - 我们祝你圣诞快乐；
- 管理页可以选择预置音乐、取消背景音乐，或上传自定义音乐（最大 50MB，支持 MP3 / M4A / AAC / WAV / OGG / FLAC / WebM / AMR / 3GP）；
- 音乐在电视首页循环播放，随当前宴会切换而切换；设置页/历史页不播放背景音乐；
- 打开视频或语音礼物时背景音乐自动降到较低音量，媒体结束后恢复；
- 自定义音乐文件也保存在电视本地，删除宴会或切换背景音乐会清理不再被引用的自定义文件。

预置音乐由 [`scripts/generate_music.py`](scripts/generate_music.py) 生成，脚本使用公开版权的传统圣诞旋律，输出到 `app/src/main/res/raw/`。可以运行 `python scripts\generate_music.py` 重新生成。

## 手机端：包装、文字、图片、视频、语音

手机扫描“宴会设置”里的二维码后打开电视本地托管的页面（默认端口 8080–8089）。手机与电视需在同一个局域网。

![手机礼物页面](docs/screenshots/phone-page.png)

- 顶部显示当前宴会名称、布置状态、布置截止倒计时和开启时间；
- 5 种圣诞包装，随主题动态下发，文字、图片、视频、语音和膜拜都会使用当前选中的包装；
- 支持文字、图片、视频、语音和膜拜；
- 视频可以直接拍摄，也可以从相册选择；图片从相册选择；
- 文件类型/大小在手机端先校验，电视端再按文件头嗅探兜底；
- 页面每 3 秒刷新状态、每秒刷新倒计时；非布置窗口或通道关闭时发送按钮自动禁用。

### 语音礼物：长按圆形按钮，预览后直接发送

语音页不再有“上传已有音频”按钮，而是一个圆形录音按钮：

- 页面在安全上下文（HTTPS 或 localhost）中时：**按住圆形按钮开始录音，松开结束**；
- 松开后自动显示并播放语音预览，**预览播放结束就直接上传到电视**；
- 页面提供记录时长与语音消息预览；发送失败时会出现“发送失败，重试发送”；
- 最长录音 60 秒，松开后播放当前录音；
- 浏览器会显示录音预览和录音状态，但没有音频文件上传入口。

![按住录音、自动预览](docs/screenshots/phone-voice.png)

#### 关于局域网 HTTP 页面的浏览器限制

浏览器规定 `getUserMedia` / `MediaRecorder` 只能在**安全上下文**中使用。当前应用默认通过局域网 `http://电视IP:8080/` 提供手机页面，手机浏览器不会开放麦克风给这样的网页，因此：

- 实际手机通过默认二维码以 HTTP 打开时，麦克风不能在网页内直接调用；
- 圆形按钮会**调用手机录音机**（页面内隐藏的音频采集入口），录完回到本页后仍然自动播放预览、预览结束自动发送；
- 手机页没有“上传已有音频”按钮；隐藏的采集入口只用于系统录音机回传，不是音频文件上传按钮；
- 如果浏览器允许安全上下文（例如通过 HTTPS 打开），同一个圆形按钮会直接在网页内长按录音，不需要系统录音机。

如果要求**严格在网页内长按录音、完全不使用系统录音机**，需要给电视端部署一张手机信任的 HTTPS 证书（或让访客安装本地 CA）。当前 APK 没有内置自签名 HTTPS 服务；这部分属于部署安全配置，可以按实际场地进一步接入。下方的“已知限制”中也有说明。

![局域网 HTTP 下的语音按钮提示](docs/screenshots/phone-voice-fallback.png)

## 多主题接口

当前只有“圣诞”主题，但保留了多主题结构：

- [`GiftTheme`](app/src/main/java/com/giftstation/tv/GiftTheme.java)：主题 id、显示名、背景、包装样式集合、默认包装和环境动效；
- [`ChristmasGiftTheme`](app/src/main/java/com/giftstation/tv/ChristmasGiftTheme.java)：当前注册的圣诞主题；
- [`ThemeRegistry`](app/src/main/java/com/giftstation/tv/ThemeRegistry.java)：主题注册表；
- [`WrapStyle`](app/src/main/java/com/giftstation/tv/WrapStyle.java)：包装颜色和图案。

新增主题时实现 `GiftTheme` 并注册到 `ThemeRegistry` 即可；首页、设置页、管理页和手机页会自动读取新主题及其包装、背景；每个宴会保存自己的 `themeId`。

## 安装、网络与安全提示

1. 手机与电视必须在同一个局域网（同一 Wi-Fi，或电视盒与手机所在 Wi-Fi 互通）。
2. 路由器若开启 AP 隔离 / 访客网络隔离，手机无法访问电视。
3. 管理页入口没有密码。**只在可信局域网使用**，必要时用路由器防火墙限制端口访问，或尽量关闭二维码通道。
4. 手机配置页默认使用 HTTP，不加密传输；没有账号体系、云端同步或远程管理。
5. 电视 IP 变化后，二维码和 8090 管理页地址都会变化；建议在路由器给电视保留固定 IP。
6. 卸载应用或在系统设置里“清除数据”会删除所有宴会、礼物、媒体和背景音乐。
7. 时间戳按绝对时间保存；建议电视、管理页浏览器和手机设置相同的时区（例如都使用系统自动时区）。
8. 切换当前宴会会关闭原来打开的二维码通道；二维码需要在电视的“宴会设置”里重新打开。
9. 手机直接扫码得到的是局域网 HTTP 地址，手机浏览器不会为它开放麦克风（见上文语音说明）；视频拍摄不受此限制。

## 构建

### 环境

- JDK 17
- Android SDK：`platforms;android-34`、`build-tools;34.0.0`
- 可选：NDK（重新编译 `libgiftstation.so` 时需要）

### 一键构建

```powershell
cd E:\SRCWORk\GiftStation
.\scripts\build-release.bat -Clean
```

或：

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:ANDROID_HOME = "C:\path\to\android-sdk"
.\gradlew.bat clean assembleRelease --console=plain
```

构建完成后 `collectReleaseApks` 会把两个 APK 收集到 [`dist/`](dist/)。

- 模拟器调试包：`.\gradlew.bat assembleDebug -PtestAbi=x86_64`（或 `x86`），不要用于发布；
- 正式包不要带 `-PtestAbi`；
- Gradle Wrapper 使用腾讯云镜像，依赖仓库使用阿里云公共镜像；如果网络不通可以改回官方地址；
- `local.properties` 是机器相关文件，`scripts\build-release.bat` 会按 `ANDROID_HOME` 或 `..\tools\android-sdk` 自动重写；
- 签名：公开仓库**不包含 release 签名密钥**；v3.0.0 的 APK 由作者本地持有的密钥签名。贡献者要构建正式签名包，请自备 keystore 并修改 `app/build.gradle` 的 `signingConfigs.release`；具体说明与命令示例见 [`keystore/README.md`](keystore/README.md)。不要把生产 keystore 或密码提交到仓库。

重新生成预置背景音乐：

```powershell
python scripts\generate_music.py
```

重新生成圣诞背景、图标和 TV Banner：

```powershell
python scripts\generate_assets.py
```

## 目录结构（主要文件）

```text
GiftStation/
├─ app/
│  ├─ build.gradle
│  └─ src/main/
│     ├─ AndroidManifest.xml
│     ├─ java/com/giftstation/tv/
│     │  ├─ MainActivity.java              # 首页礼物墙，左右左右入口序列，当前宴会
│     │  ├─ OnboardingActivity.java        # 首次开屏教程
│     │  ├─ EventActivity.java             # 当前宴会设置（左左右右）
│     │  ├─ DateTimePickerActivity.java    # 日历 + 时间选择器
│     │  ├─ HistoryActivity.java           # 历史宴会列表（右右左左）
│     │  ├─ HistoryDetailActivity.java     # 历史礼物查看（复用首页）
│     │  ├─ BanquetStore.java / Banquet.java
│     │  ├─ BlessingStore.java / Blessing.java
│     │  ├─ AdminServer.java               # 8090 管理页与媒接口
│     │  ├─ BlessingServer.java            # 8080 手机页上传接口
│     │  ├─ ChannelManager.java            # 二维码通道和布置窗口
│     │  ├─ BgmPlayer.java / MusicPresets.java
│     │  ├─ GiftWallView.java / GiftTheme.java / ThemeRegistry.java / ChristmasGiftTheme.java
│     │  ├─ SettingsStore.java / GiftApp.java
│     │  └─ ...
│     ├─ assets/www/                       # 手机祝福页
│     ├─ assets/admin/                     # 开放管理页（index.html/style.css/app.js）
│     ├─ res/raw/                          # 三个预置背景音乐 WAV
│     ├─ res/layout/                       # 首页、设置、日历、历史、教程等
│     └─ res/drawable*/                    # 背景、礼物主题、图标
├─ scripts/
│  ├─ build-release.ps1 / .bat
│  ├─ build-native.ps1
│  ├─ generate_assets.py
│  └─ generate_music.py
├─ keystore/README.md                       # 本地签名说明（release 密钥不随仓库发布）
├─ docs/screenshots/
├─ docs/donate/                            # Jiva 的赞赏码
├─ licenses/                               # 第三方许可证全文
├─ dist/                                   # 最终 APK + SHA256SUMS.txt
├─ LICENSE                                 # MIT
├─ THIRD-PARTY-NOTICES.md
├─ CHANGELOG.md
├─ gradle/wrapper/
├─ gradlew / gradlew.bat
├─ settings.gradle / build.gradle
└─ README.md
```

## 测试情况

在 Windows 主机上使用 Android TV 11（API 30）和 Android 6.0（API 23）模拟器联调，主要验证点：

- **首次教程**：清空数据后首次启动自动进入 4 页教程；方向键/OK 可逐页前进、跳过；完成或跳过后再次启动不再出现；API 23 上首次焦点也正确落在“下一步”。
- **首页与锁定**：每份祝福对应一个礼物盒；未设置开启时间按 OK 出现精确文案“还没到时候呐，再等一等吧”；列表/分页/选择/媒体播放正常。
- **日历时间选择器**：在 API 30 和 API 23 上验证月历方向键、日期选中、小时/分钟调整、现在/1小时后/1天后快捷按钮、确定回填和保存后时间持久化。
- **历史宴会**：右右左左进入；列表展示非当前宴会；OK 操作对话框；查看历史礼物、返回栈（历史详情 → 历史列表 → 首页）；在历史列表中删除宴会并显示确认框；删除后列表刷新。
- **宴会设置与二维码**：保存宴会、打开/关闭二维码、保存后布置窗口生效、切换/删除当前宴会的处理；二维码内容解码验证。
- **开放管理页（8090）**：桌面 1440px 与手机 390px 布局；真实后端 + 浏览器自动化验证宴会新建/激活/删除、礼物新增/编辑/删除、图片上传与媒体预览、预置音乐切换、自定义 BGM 上传与恢复、上传进度与错误提示、无 JS 异常。
- **循环背景音乐**：预置 WAV 和自定义 WAV 都能被电视 MediaPlayer 载入并开始播放；Android 6 上日志出现正常 `NuPlayerDriver` 启动；切换当前宴会/背景音乐后重新载入。
- **语音礼物**：在 localhost 安全上下文使用假麦克风验证按住录音、松开自动预览、自动发送和电视端入库（服务器 blessingCount 增加）；验证了失败重试按钮与成功反馈；验证了通过局域网 IP 的非安全上下文下的圆形按钮与降级提示，页面没有音频文件上传入口。
- **数据迁移**：v2 的单宴会 SharedPreferences 和旧礼物自动迁移成一个默认宴会；旧礼物被归入该宴会。
- **通道生命周期**：应用重启后在布置窗口内自动恢复二维码服务；布置截止后自动停止服务、保留宴会和开启时间；通道绑定当前宴会，切换/删除当前宴会不会错误复用旧二维码。
- **兼容性**：Android 6.0 上安装、首次教程、首页锁定提示、宴会设置、日期选择器、二维码服务、管理接口、BGM 播放和历史列表均已验证。
- **构建产物**：`assembleRelease` 成功；发布 APK 通过 `aapt2`、`apksigner`（v1/v2）和 `zipalign` 检查；ABI、minSdk、targetSdk、版本号和资源见最终 APK 检查记录。

> 模拟器测试使用同源代码的 x86 / x86_64 调试包；正式 ARM 分包 APK 的 ABI、minSdk、资源和签名由 Android 构建工具静态校验。不同电视厂商的解码器、桌面和文件选择器可能存在差异，建议在目标电视上再做实际安装验收。

## 已知限制

1. **网页内麦克风必须使用 HTTPS / localhost**：默认的局域网 `http://IP:端口` 页面在手机浏览器中不会开放麦克风。默认二维码下，语音圆形按钮会打开手机录音机；录完仍自动预览并直接发送。页面没有“上传已有音频”入口。若要严格做到在网页内长按录音并完全不使用系统录音机，需要部署手机信任的 HTTPS 证书；当前未内置自签名 HTTPS 服务。
2. **管理页没有鉴权**：这是按“开放页面”的需求实现的；同网段知道地址的人都能修改、删除。请仅在可信局域网使用，及时关闭二维码通道。
3. **新宴会/切换当前宴会在管理页操作**：电视“宴会设置”只编辑当前宴会；历史列表只能查看/删除非当前宴会。
4. **iPhone `.mov` 视频**：当前只接受 MP4 / WebM / 3GP 视频；iPhone 拍摄的 MOV 需要转换，或从相册选择 MP4。
5. **HEIC 图片**：为了兼容 Android 6 暂不接受 HEIC；请转换为 JPG/PNG。
6. **媒体解码能力**：视频、语音和背景音乐最终由电视系统 MediaCodec/MediaPlayer 解码，旧设备可能不支持某些编码格式。
7. **全局开启时间**：一场宴会里的所有礼物共用同一个开启时间，不支持为每个礼物单独设置解锁时间。
8. **电视/手机/管理页时区**：时间戳本身是绝对时间，但显示依赖设备本地时区；建议三端使用相同的正确时区。
9. **网络变化**：电视 IP 变化后二维码和管理页地址会变化；服务在应用进程被系统杀死或强制停止后不可用，重新打开应用可恢复（二维码窗口内）。
10. **Release 签名密钥不公开**：仓库不包含正式签名密钥；当前 APK 由作者本地密钥签名。想自行构建同签名包需要作者本地密钥，否则只能使用你自己的 keystore 重新签名，无法直接覆盖安装官方发布的 APK。

## 支持作者

<p align="center">
  <img src="docs/donate/jiva-zanshang.jpg" alt="Jiva 的赞赏码" width="300">
</p>

如果这个项目帮到了你，欢迎扫码请作者喝杯咖啡。赞赏完全自愿，不影响使用、更新或任何功能。

## 开源协议与第三方许可

本项目采用 **MIT License**，完整协议见 [`LICENSE`](LICENSE)。

[![ZXing Core](https://img.shields.io/badge/ZXing-3.5.3%20Apache--2.0-orange.svg?style=flat-square)](licenses/Apache-2.0.txt)
[![NanoHTTPD](https://img.shields.io/badge/NanoHTTPD-2.3.1%20BSD--3--Clause-blue.svg?style=flat-square)](licenses/BSD-3-Clause-NanoHTTPD.txt)

- 主项目：MIT，Copyright (c) 2026 Jiva
- ZXing Core 3.5.3：Apache License 2.0，全文见 [`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt)
- NanoHTTPD 2.3.1：BSD 3-Clause，全文见 [`licenses/BSD-3-Clause-NanoHTTPD.txt`](licenses/BSD-3-Clause-NanoHTTPD.txt)
- 完整第三方声明见 [`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md)

背景音乐由脚本以基础波形合成，旋律来自公共领域传统圣诞歌曲（WAV，无第三方录音采样）；图标、TV Banner 和圣诞场景由 [`scripts/generate_assets.py`](scripts/generate_assets.py) 生成。
