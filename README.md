# 流光 TV

面向 Android TV、电视盒子、手机及平板的直播播放器，基于 [天光云影](https://github.com/yaoxieyoulei/mytv-android) 3.3.10 继续开发。

- 当前主线支持 Android **7.0 / API 24** 及以上。
- 自动选择电视横屏或手机竖屏界面，可在设置中切换界面模式。
- 不内置个人直播源，首次使用可扫码或手动添加订阅。
- 支持遥控器和触摸操作、首页最近观看、收藏及设置分类入口。
- 电视界面选中频道后，按遥控器菜单键、信息键或键盘 `H` 查看频道详情。长按确认键或按 `L` 切换收藏，已收藏的频道右上角显示金色星标。全屏直播时按 `H` 打开快捷工具栏。
- 支持独立节目单管理、订阅关联及 M3U 节目单地址识别。
- 提供 Media3 和 IJK 播放内核；协议和解码能力依内核、设备及直播源而异。

## 下载

前往 [GitHub Releases](https://github.com/LiuYi0526/mytv-android/releases) 下载正式签名 APK：

| 文件后缀 | 适用设备 |
| --- | --- |
| `armeabi-v7a.apk` | 32 位 ARM 系统 |
| `arm64-v8a.apk` | 64 位 ARM 系统 |
| `universal.apk` | 包含 ARM32、ARM64、x86、x86_64 的通用包 |

按系统支持的 ABI 选择安装包；64 位芯片也可能运行 32 位 Android。无法确定时可使用 universal 包。
正式版包名为 `io.github.liuyi0526.mytv`，调试版为 `io.github.liuyi0526.mytv.dev`。
两者与之前的测试应用分别保存数据，更换包名前请先导出配置。

## 首次使用

1. 在首页打开“设置 → 订阅源”，扫码或手动添加订阅链接。
2. M3U 中的 `url-tvg` / `x-tvg-url` 可自动识别为节目单；也可单独管理默认节目单并关联订阅。
3. 在“设置 → 播放器”选择内核。Media3 提供本项目扩展的 RTSP MP2T、RTMP、DASH DRM 及 MMT/TLV 支持。
4. 遥控器确认键打开频道列表，左右方向键切换相关面板；触摸操作及按键映射可在“控制”中调整。
5. 手机或电脑与设备处于同一局域网时，可访问 `http://<设备IP>:10481` 配置。

「设置 → 播放器」中的字幕翻译源语言和目标语言由 Google 翻译、Google ML Kit 和大模型共用。源语言默认跟随字幕轨，未标注时 Google 翻译和大模型自动识别，ML Kit 使用英语。目标语言默认中文简体。手机和平板可选择 Google ML Kit 离线翻译，模型通过 Wi-Fi 下载。播放时，在 Media3 的字幕菜单中选择「仅译文」或「双语」即可使用。离线译文由 Google 翻译提供。 [Google 翻译说明](https://cloud.google.com/translate)

线路测速显示初始响应延迟。HTTP(S) 和 RTMP 读到首个正文／流字节，RTSP 等到媒体轨道可识别，UDP 和直接 RTP 等到首个数据包。未支持的直连协议会显示“暂不支持测速”。

## 播放截图和实况照片

- 手机轻触画面调出控件，使用右侧截图按钮。电视打开快捷工具栏，选中截图按钮。长按可切换普通截图和实况照片，单击拍摄。
- 图片保存到相册的 `Pictures/流光TV`。截图只包含视频画面。实况照片在一张 JPEG 中嵌入约 3 秒的无声视频，支持动态照片的相册可以播放。
- Media3 播放未加密的 H.264、HEVC 视频时，实况模式会短暂缓存视频帧。建议切换模式后稍等一两秒再拍摄，让播放器取得关键帧。无法使用原始帧时会尝试兼容编码。
- Android 14 及以上设备能读到 HDR 高光时，HLG 和 PQ 画面可保存为 Ultra HDR 照片。实际显示取决于设备和相册。网页播放及系统底层禁止读回的安全图层不支持截图。

## M3U 回看与时移

以下示例假设服务端支持用 Unix 秒数指定起止时间。请按实际接口替换地址和参数名。

```m3u
#EXTM3U catchup-days="7"
#EXTINF:-1 catchup="append" catchup-time="10800" catchup-source="?start={b:10}&end={e:10}" timeshift-source="?start={b:10}",示例频道
https://example.com/live.m3u8
```

- `catchup-days` 按天计算，`catchup-time` 按秒计算。频道配置优先于文件头，同一级同时指定两者时取较长值。示例频道可回看 3 小时，覆盖文件头的 7 天。时长为 0 时关闭模板回看和时移。
- 已结束的节目使用 `catchup-source`。从直播往回拖动时优先使用 `timeshift-source`，省略时沿用回看规则。时移模板可填写完整地址，也可用 `?` 或 `&` 开头追加参数。
- 只有后半段仍可用的节目会标为「部分回看」，播放时从可用范围内开始，节目单保留原始时间。修改 M3U 后请刷新订阅源。

### 原生 DVR

手机和电视的播放器设置中默认开启「自动识别原生时移」。Media3 播放 HLS 或 DASH 直播时，如果时间轴可定位到实际播出时间、允许拖动且窗口至少有 5 分钟，就能在没有其他回看规则的线路上自动启用回看和时移。播放后会按线路记住窗口时长，重新播放时以实际窗口为准。

```m3u
#EXTM3U
#EXTINF:-1 catchup="native",使用完整直播窗口
https://example.org/live/index.m3u8
#EXTINF:-1 catchup="native" catchup-time="3600",最多回看一小时
https://example.org/news/manifest.mpd
```

- 频道指定 `catchup="native"` 时，使用原直播地址，不继承文件头的回看模板和时长。关闭自动识别后仍生效，也不受 5 分钟门槛限制。可用 `catchup-time` 或 `catchup-days` 缩短窗口，无法超出源提供的范围。
- 在同一条已播放的线路内，回看、时移和回到直播直接在时间轴上跳转。源本身必须提供可定位的直播窗口，HLS 需要节目日期时间标记（`EXT-X-PROGRAM-DATE-TIME`）。
- 已配置的回看和时移模板优先于自动识别。要对单条线路禁用回看和时移，可设置 `catchup="none"`。

## 反馈与版本

- 问题反馈：[GitHub Issues](https://github.com/LiuYi0526/mytv-android/issues)。请说明设备、系统、内核、操作步骤及可公开的日志。
- 更新日志：[CHANGELOG.md](CHANGELOG.md)。应用首版仅提供稳定更新通道。
- 正式构建、签名、备份及 GitHub Actions 使用方法：[发布指南](docs/RELEASING.md)。

## 开源来源

保留原项目的 [MIT 许可证](LICENSE) 与作者版权声明。
播放器及原生依赖的来源、许可证和重建说明见 [THIRD_PARTY.md](docs/THIRD_PARTY.md)。

感谢 [天光云影](https://github.com/yaoxieyoulei/mytv-android)、[my-tv](https://github.com/lizongying/my-tv)、
[AndroidX Media](https://github.com/androidx/media)、[fanmingming/live](https://github.com/fanmingming/live) 等上游项目。
