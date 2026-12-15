# 项目待办

## 已完成

- [x] **调整「关于」页的更新入口**（2026-12-03，已实现并通过回归）

  「检查更新」位于第一项，结果在原页下方提示。有新版本时弹出更新摘要和安装操作。
  「更新日志」位于第二项，支持离线查看已发布的版本记录。原「更新」分类已并入「关于」。
  GitHub 镜像源支持直连、镜像回退和手动选择，内置 10 个镜像，可测试更新清单的读取耗时。
  USB 真机和单元测试各通过 10 项，正式版覆盖升级待实测。

- [x] **按频道记住 Media3 字幕轨**（2026-12-02，`641e22c`）

  记住手动选择的字幕轨或「关闭」。换线路时按轨道特征匹配，原轨道缺失或匹配不唯一时回退到默认选择。
  「默认」标签支持字幕轨和默认关闭两种情况。USB 真机用 BBC World News 验证了重启后恢复。

- [x] **翻译 Media3 现有文本字幕**（2026-12-03，`4240a77`）

  已接入 Google 在线翻译、ML Kit 离线翻译和 OpenAI Chat Completions 兼容接口。三种服务共用源语言和目标语言设置，支持关闭翻译、仅译文和双语。大模型接口地址、密钥和模型可配置，密钥仅保存在本机。
  支持提前翻译、同句请求复用、滚动字幕按句替换和 Google 署名避让。译文未就绪时先显示原文。
  USB 真机两轮通过 25 项回归，另有 3 项请求单测通过。小米 15 已用 HBO Family 实测 ML Kit 离线翻译。

- [x] **支持 MPEG-TS 中通过 ID3 传输的 ARIB STD-B24 字幕**（记录于 2026-11-03；实现及自动验证于 2026-11-07）

  用户提供的 NHK G HEVC 1080p 源返回 MPEG-TS。抓取样本确认 PMT 中 PID `0x103` 为 `stream_type=0x15`，
  ID3 `PRIV` 帧 owner 为 `aribb24.js`，含日语字幕管理数据及正文数据，不属于 MMT/TTML。
  Media3 保留原有 TS/HLS 元数据提取和播放时钟调度，通过 ARIB 字幕桥接在现有菜单中展示已发现的字幕服务。
  接入固定源码的 libaribcaption 1.1.2 和 FreeType 2.14.3，支持 JIS/UTF-8 字形、字幕/叠加字幕选择、关闭和清屏。
  原生解码在独立有界工作线程运行，位图按广播画布映射至视频区域；暂停/缓冲沿用媒体时钟，跳转和切源清理旧状态。
  四架构原生 AAR、JNI 源码、许可及重建脚本已加入，16 KB 静态对齐检查通过。

  - [x] 确认实际封装、ID3 owner 与字幕正文存在；样本保留在仓库外。
  - [x] 接入 ID3 内 ARIB 字幕识别、解码和时间同步，支持字幕选择与关闭。
  - [x] 21 项数据层回归通过（8 项新增 ARIB 封装回归及 13 项 MMT 解析回归）。
  - [x] 5 项 ARIB 设备回归通过：字形实际像素与位置、UTF-8 日文/叠加、清屏、选择/关闭/重置、暂停媒体时钟。
  - [x] 原有 13 项 MMT TTML 字幕设备回归通过。
  - [x] USB 手机 CMA-AN40 上 NHK G 实流验证通过：视频出帧、字幕服务发现、选择后绘出位图、切源恢复普通字幕选择。
  - [x] 用户于 2026-11-08 反馈实际播放未发现问题。仅覆盖 ID3 封装；原始 ARIB 私有 PES 和 IJK 字幕另行评估。

- [x] **无显式媒体类型时自动识别 HLS 并复用首次响应**（2026-11-11）

  无扩展名 HTTP(S) 的首次读取检查清单头，不依赖正确的 Content-Type。
  确认 HLS 后，复用完整清单及最终跳转地址交给 HLS 媒体源，避免切换容器时再次请求入口。
  沿用现有 UA、认证、请求头、Cookie 和透明 gzip 处理；增加 UTF-8 BOM 的清单解析兼容。

  - [x] 无线设备验证直返、302、跨域跳转、相对密钥/分片、主/子清单、gzip、BOM 和正常直播刷新。
  - [x] 只复用一次，按当前播放会话隔离；换台、停止、释放和重建播放器清理旧数据。
  - [x] 清单缓存上限 2 MiB；超限、有限范围/部分响应和读取失败保留原回退，不存残缺清单。
  - [x] 普通媒体开头字节原样回放；显式类型优先级、TS/DASH 源准备及现有解码扩展保持原路径。
  - [x] 编译、28 项针对性设备测试及 13 项 Widevine/ClearKey/HLS 设备回归通过。
  - [x] 用户提供的 TVB 无扩展名入口在无线手机上实际起播、视频解码器初始化和进度推进检查通过，未指定 manifest_type。

  入口一次请求仅针对首次识别的完整 HLS 响应，不包含正常刷新、网络失败重试或上述不能复用的情况。
  请求次数由固定 HTTP 用例核对；真实源单独检查起播和解码状态。可选实流测试使用独立设置和有界超时，不更改用户配置。

- [x] **支持 HLS 显式媒体类型，避免无扩展名入口重复起播请求**（记录于 2026-11-05；完成于 2026-11-11）

  `#KODIPROP:inputstream.adaptive.manifest_type=hls` 现在直接选择现有 Media3 HLS 媒体源，
  兼容 `m3u8` 别名、大小写、双引号及首尾空白；无需清理已有频道缓存。
  显式指定保持优先；未指定或未知值使用 URL 类型推断、上述首次响应识别及原来的解析回退。
  按实际选定类型记录尝试，显式类型遇到不支持的容器时不再反复重建同一种媒体源。

  - [x] 覆盖参数归属、分组转换、频道缓存往返、旧数据兼容及媒体源选择。
  - [x] 无线设备上的本地 HTTP 直返及 302 入口均只请求一次；正常刷新/网络重试不在此计数保证内。
  - [x] 同源认证、UA、自定义头、Cookie 以及 AES-128 密钥/分片请求回归通过。
  - [x] 保留 `.m3u8` 自动识别和无扩展名回退；普通 TS、DASH 媒体源准备及 Widevine/ClearKey 配置回归通过。
  - [x] 编译、43 项数据层测试及 25 项设备测试通过，已安装到 24129PN74C。

  本次 HTTP 设备用例使用固定合成轨道检查媒体源准备和请求次数，不代替具体运营商频道的实际解码验收。
  参考 APK 之前已静态对照：mytv3 3.0.0.230 支持 `manifest_type=hls`；YYKM 3.8.4-1 complete
  使用 `content-type=hls`；C天光云影C 1.17.2 保存 `manifest_type`，但未发现 Media3 的 HLS 显式选型。
  本次仅接入上述 Kodi 参数，不扩展其它语法。

- [x] **精简 Widevine 标准配置路径**（2026-11-03）

  使用 `MediaItem.DrmConfiguration` 与 `DefaultDrmSessionManagerProvider` 替代手动会话组装，
  保留订阅许可证代理优先、URL/显式认证、频道/全局 UA、请求头及独立许可证网络客户端。
  多会话和明文片段播放沿用原先的启用值，ClearKey 仍使用原有独立路径。
  编译通过；24129PN74C 上 8 项 Widevine 配置/HTTP 请求和 4 项 ClearKey/DASH 回归通过，
  包括原始二进制 POST、provisioning、显式 Authorization、同名 UA 请求头顺序和 Cookie 行为。
  已保留数据安装调试版，用户已确认实际 Widevine 频道播放正常。

- [x] **清理无效的“跳过多帧渲染”开关**（2026-11-03）

  移除播放器设置入口、ViewModel 状态、持久化访问和配置导出字段，以及已注释的播放器接入。
  旧本地值无需清空；旧 JSON 字段通过现有 `ignoreUnknownKeys` 兼容读取，不再导出或应用。

- [x] **核验并精简 MMT TTML 的时间继承兼容补丁**（记录于 2026-10-31；更新于 2026-11-03）

  Media3 1.11.0 已修复子节点缺少 `begin` 时继承父节点起始时间的问题，1.11.1 已包含修复。
  原来为 `body/div/p/span` 逐一补写 `begin="0s"` 的处理已精简：删除 `div/p/span` 的补写，保留缺少 `begin` 的 `body` 起点。
  对照中发现：完全没有 `begin`、只写 `end` 或 `dur` 的文档，直接交给 1.11.1 仍不能正确输出字幕，因此暂不能删除 `body` 的兜底。
  MMT 数据单元组装、媒体时间轴换算、显式 `begin/end` 和缺失画布尺寸补齐保持原有行为。

  实施与验收：

  - [x] 核对官方修复，并用原始 TTML 验证父级 `div` 计时、嵌套容器与子节点显式时间。
  - [x] 保存旧补丁下的 MMT 字幕基线；真实样本保留在仓库外。
  - [x] 精简逐节点补写，补充仅 `end/dur` 的边界回归。
  - [x] 编译通过，13 项 MMT 核心测试通过。
  - [x] 精简后的 8 项手机字幕对照测试通过，3 份原始 TTML 及 MMT 流中的 5 个字幕样本文字、时间、位置与旧基线一致。
  - [x] 在 24129PN74C 上验证实时 MMT 播放进入就绪、进度推进及两个字幕轨道切换。
  - [x] 根据实测截图修复广播像素字号缩放、字幕层与视频区域对齐及订阅监听生命周期；新增 5 项字号和实际绘制回归，与原 8 项对照合计 13 项手机测试通过，实时播放及双字幕轨道切换复测通过。
  - [x] 用户反馈之前的 MMT 源字幕应该正常，完成该源的显示验收。

  当前限制：此前 CMA-AN40 上的无界面播放测试未进入就绪状态，期间日志出现
  `OMX.MTK.VIDEO.DECODER.HEVC` 解码异常。改用 24129PN74C 后，实时播放及两个字幕轨道切换测试通过，
  8 项字幕对照测试也通过。随后用户截图发现字号过大、重叠及溢出；已增加 MMT 专用像素字号适配，
  字幕层跟随视频区域缩放并裁剪，修正监听注册与释放。13 项字幕解析/绘制测试及实时播放、轨道切换复测通过；
  用户随后反馈之前的源应该正常；本任务据此完成，新的 NHK G MPEG-TS 字幕兼容另行记录。

  相关代码与测试：

  - `core/data/src/main/java/top/yogiczy/mytv/core/data/media/mmt/MmtSubtitle.kt`
  - `core/data/src/test/java/top/yogiczy/mytv/core/data/media/mmt/MmtSubtitleTest.kt`
  - `tv/src/androidTest/java/top/yogiczy/mytv/tv/player/MmtSubtitleDecodeTest.kt`
  - `tv/src/main/java/top/yogiczy/mytv/tv/ui/screensold/videoplayer/player/mmt/MmtTtmlParser.kt`
  - `tv/src/androidTest/java/top/yogiczy/mytv/tv/player/MmtSubtitleRenderingTest.kt`

  官方依据：[问题 #3246](https://github.com/androidx/media/issues/3246)、[Media3 1.11.0 更新说明](https://developer.android.com/jetpack/androidx/releases/media3#1.11.0)。

## 待处理

- [ ] **优化读取旧节目单缓存并提取历史节目**（2026-12-09）

  USB 真机读取约 37.5 MB 的旧缓存并提取历史节目用了 2.26 秒，包含读盘、整份 JSON 反序列化和筛选。后续合并历史节目用了约 61 毫秒。

  - [ ] 先沿用现有 JSON 格式和原子替换，试做按节目结束时间流式筛选，减少被丢弃的节目对象分配。用同一台 USB 手机、同一份旧缓存及相同的刷新时间和保留设置对照计时，核对保留结果一致，并统计可按日期整块跳过的数据量。
  - [ ] 根据实测评估按节目结束日期分块并建立时间索引的收益。只读取与历史保留窗口相交的块，按本次刷新时间筛选边界节目。覆盖跨午夜节目、新版缺少的历史日期、旧格式兼容和原子提交。

- [ ] **为播放页右上角时钟添加字体选项**（2026-12-08）

  在「设置 → 界面 → 时间显示」中增加「播放时钟字体」。默认使用第一张参考图风格的 DSEG7 Classic 七段数码管字体，也可选择当前使用的 HarmonyOS Sans。字体选择仅应用于播放页右上角时钟。参考 [DSEG7 官方字样](https://www.keshikan.net/fonts-e.html)。

- [ ] **通过 GitHub Actions 自动提供开发版 APK**（2026-12-03）

  复用现有 `.github/workflows/ci.yml`。推送 `main` 并通过构建和单元测试后，将通用 `.dev` APK 上传到 Actions Artifacts，名称包含短提交号，保留 7 天。

  - [ ] 为 CI 构建配置固定开发签名。若要覆盖现有测试机上的 `.dev` 版并保留数据，先核对签名证书一致。
  - [ ] 从成功的 Actions 运行下载 APK，在测试机验证安装及覆盖升级。

- [ ] **评估移除或按需配置内置 Sentry 崩溃监控**（2026-12-01，待评估）

  当前 `tv` 模块已集成 `io.sentry.android.gradle` 与 `SentryAndroid`，但 `BuildConfig.SENTRY_DSN` 默认为空字符串，处于静默不上报状态，崩溃展示实际由本地 `CrashHandlerActivity` 与设置内“日志”页承担。

  - [ ] 若仅自用或小范围使用，评估移除 Sentry Gradle 插件与运行时依赖以减小 APK 体积并简化构建。
  - [ ] 若后续公开发布需要线上崩溃收集，评估通过本地/CI 注入 `SENTRY_DSN`，并在 `beforeSend` 中脱敏过滤用户私有订阅源 URL、请求头及鉴权参数。

- [ ] **兼容 Kodi 的复合 DRM 许可证配置**（2026-11-30）

  当前 `#KODIPROP:inputstream.adaptive.license_key` 按普通许可证 URL 处理，尚未解析 `许可证地址|请求头|请求体模板|响应处理` 四段格式。
  用户示例为 `http\://…/widevine?AssetId=…|Content-Type=application%2Foctet-stream|R{SSM}|`，末尾反斜杠已确认为多余字符，不作为续行需求。

  - [ ] 支持示例中的 URL 转义还原、许可证请求头 URL 解码、`R{SSM}` 原始 challenge POST，以及第四段为空或 `R` 时的原始二进制响应；其它模板明确报不支持，避免整段误当 URL。
  - [ ] 保留普通 Widevine URL 和现有 ClearKey 行为，许可证专用请求头与媒体请求隔离；覆盖分隔符、空字段、URL 查询参数及旧缓存兼容。
  - [ ] 用本地 HTTP 用例核对请求地址、Content-Type、POST 原始字节和响应，再验证实际授权源播放。

  参考：[Kodi 官方旧版 DRM 配置说明](https://github.com/xbmc/inputstream.adaptive/wiki/Integration-DRM-(old)#inputstreamadaptivelicense_key)。

- [ ] **字幕翻译的实流质量与延迟复测**（2026-11-30）

  用实际兼容接口和直播源继续核对大模型翻译的质量与延迟。参考 [Gemini 兼容接口](https://ai.google.dev/gemini-api/docs/openai)。

- [ ] **实时语音字幕**（2026-11-30）

  参考 C天光云影C 1.17.2 和 mytv3 3.0.0.247。已核对 mytv3 APK，「大模型（LLM）」接收现有字幕文本或语音识别文本，支持 OpenAI Chat Completions、OpenAI Responses 和 Anthropic Messages。它另有从音频直接生成译文的 Gemini Live 引擎。

  - [ ] 从 Media3 单频道播放获取解码后的 PCM，后台运行本地语音识别。按需下载模型，优先评估支持普通话、粤语和英语的 sherpa-onnx SenseVoice INT8。音频直通或 offload 无 PCM 时提示暂不可用，保留当前声音输出。
  - [ ] 在小米 15 与 Android 9 盒子上验证字幕延迟、识别准确度、CPU 占用及播放稳定性，并覆盖字幕样式、切台、切换音轨和回看跳转。IJK、云端识别和 HLS 音频预解码在实测后另行评估。

  参考 [mytv3 3.0.0.247](https://github.com/mytv-android/mytv-android/releases/tag/V3.0.0.247)。

- [ ] **音画组合**（2026-12-05）

  看当前频道的画面，听同一频道另一条线路或另一个频道的声音。参考 TiviMini 1.4.7 Android APK。画面继续由主播放会话输出，另一条会话提供声音，关闭组合时恢复当前频道原声。

  - [ ] 评估在播放快捷工具栏选择声音来源，支持手动延后音频或画面。验证第二路连接失败、服务器只允许一个连接、换台和退出播放时的原声恢复与资源释放。
  - [ ] 评估自动对齐。TiviMini 的桥接代码把两路音频样本和时间戳交给本地对齐模块，检测到稳定结果后应用延迟。不同解说或匹配失败时保留手动调节。

  参考本地反编译的[入口](../analysis/tivimini-android/jadx/sources/defpackage/zs0.java#L670)、[第二路连接](../analysis/tivimini-android/jadx/sources/defpackage/n.java#L257)、[手动延迟](../analysis/tivimini-android/jadx/sources/defpackage/m0.java#L165)、[音频样本桥接](../analysis/tivimini-android/jadx/sources/defpackage/f.java#L35)、[自动对齐结果](../analysis/tivimini-android/jadx/sources/defpackage/h.java#L109)和[匹配失败处理](../analysis/tivimini-android/jadx/sources/defpackage/i.java#L222)。

- [ ] **录制当前直播流**（2026-11-30）

  首版支持普通 HLS 和直连 MPEG-TS。在播放快捷工具栏提供「开始录制／停止录制」和录制状态，将当前频道的原始音视频重新封装成文件，避免重新编码。手动停止或换台时结束并保存当前录制。

  - [ ] 验证两类流的录制文件能正常播放，检查音画同步，并覆盖手动停止、换台、网络中断和存储空间不足。
  - [ ] 后续评估定时录制和 DRM 频道的支持范围。

- [ ] **播放快捷栏软硬解优先的直播实测验收**（2026-11-03）

  已参考 YYKM 3.8.4 与 mytv3 3.0.0.230 的代码；确认后者使用 Media3 1.11.1。
  新增“硬解优先 / 软解优先”切换，默认硬解优先；选择在当前播放会话内沿用，切换内核后保留。
  Media3 复用官方 `PREFER_SOFTWARE`，保留硬件候选与安全解码要求，音视频自动回退分别处理；
  IJK 通过 MediaCodec 开关切换 FFmpeg 视频软解。不新增全局配置，不改变独立的“强制音频软解”设置。

  - [x] 编译通过，保留数据安装到 USB 手机 CMA-AN40。
  - [x] 三项功能回归通过：实际 Media3/IJK 视频解码器切换、暂停与位置保留、触摸/遥控各触发一次。
  - [x] Media3 额外验证音量、显示模式保留，以及音频失败回退不改变视频解码策略。
  - [x] 8 项 Widevine 与 4 项 ClearKey/DASH 回归通过，合计 15 项手机测试通过。
  - [ ] 用户在真实直播源中验证切换效果及切换内核后的会话偏好。

## 使用约定

- 新任务记录背景和验收条件，完成后勾选；仅记录待办不代表已修改或验证功能。
- Git 提交仍需先确认具体描述，待办完成不自动提交或推送。
