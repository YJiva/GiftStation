# 第三方组件与许可

本项目（礼物驿站 GiftStation）以 MIT License 发布；详见仓库根目录的 [`LICENSE`](LICENSE)。APK 中包含了以下第三方库，它们分别适用各自的开源协议。

| 组件 | 版本 | 用途 | 许可协议 | 许可文本 |
| --- | --- | --- | --- | --- |
| [ZXing Core](https://github.com/zxing/zxing) | 3.5.3 | 离屏生成邀请二维码 | Apache License 2.0 | [`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt) |
| [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd) | 2.3.1 | 电视端本地 HTTP 服务（手机祝福页和管理页） | BSD 3-Clause | [`licenses/BSD-3-Clause-NanoHTTPD.txt`](licenses/BSD-3-Clause-NanoHTTPD.txt) |
| Android Gradle Plugin / Gradle Wrapper | 构建期使用 | 构建工具，不随 APK 分发 | Apache License 2.0 | 见 Gradle / Android 官方仓库 |

## ZXing Core

Copyright ZXing Authors. 采用 Apache License 2.0。许可全文见 [`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt)。完整源码与许可信息见 <https://github.com/zxing/zxing>。

## NanoHTTPD

Copyright (c) 2012 - 2016, nanohttpd. 采用 BSD 3-Clause。许可全文见 [`licenses/BSD-3-Clause-NanoHTTPD.txt`](licenses/BSD-3-Clause-NanoHTTPD.txt)。完整源码与许可信息见 <https://github.com/NanoHttpd/nanohttpd>。

## 项目原创内容

- 界面、圣诞背景图、礼物盒绘制逻辑、主题接口、二维码选择器、日历选择器、管理页前端与后端、语音录制流程等为项目原创内容，适用根目录 MIT License。
- `res/raw/` 中的三首背景音乐由 [`scripts/generate_music.py`](scripts/generate_music.py) 以基础波形合成，旋律来自公共领域的传统圣诞歌曲；不包含第三方录音采样。
- `docs/screenshots/` 为项目运行截图。
- `docs/donate/jiva-zanshang.jpg` 为作者本人提供的赞赏码图片，由作者授权随本仓库展示。

> 若本仓库的作者或维护者发生变更，请同时更新本文件与根目录的 `LICENSE`。
