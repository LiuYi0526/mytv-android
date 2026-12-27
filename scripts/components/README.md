# 播放组件

主 APK 保留 IJK 的 Java 接口和播放器控制代码。原生库放在应用的 noBackupFilesDir/components 下，独立于普通缓存。组件管理入口在手机设置的「播放与控制」和电视设置的「播放器」下。

## IJK 12.0.0

- 使用原有的 Maven 依赖 `io.github.carguo:gsyvideoplayer-ex_so:12.0.0`。按当前进程支持的 ABI 选择原生库。
- 默认向 Maven Central 请求对应 ABI 的连续 ZIP 记录。依次尝试备用 Maven 源和 GitHub 发布资源。手动选择支持下载文件的 GitHub 镜像时，优先尝试这个镜像，失败后再试 Maven。仅支持清单的镜像不用于组件文件。
- GitHub 备用文件与 HTTP Range 的响应完全相同。每个 .bin 只含该 ABI 的库，按 ZIP 本地文件记录顺序读取，不含中央目录。服务器需要按要求返回 206，忽略 Range 的全量响应会被丢弃。
- 主程序内置每个包的长度、下载摘要及按加载顺序计算的原生库摘要。校验通过后才切换当前目录。启动 IJK 前再次检查版本和库摘要。删除正在使用的 IJK 会切回 Media3，进程已加载的原生代码在进程退出后释放。
- 测试 APK 独立携带原始 AAR 作为离线测试样本。安装包和测试包应分别检查。

## 制作可选的 GitHub 备用下载

先核对上游依赖的来源与版本。从 Gradle 缓存找到相同的 AAR 后执行以下命令。

```sh
python3 scripts/components/pack_ijk.py /path/to/gsyvideoplayer-ex_so-12.0.0.aar dist/components
```

脚本校验完整 AAR，生成四个文件并打印 Kotlin 清单。核对输出与 `tv/src/main/java/top/yogiczy/mytv/tv/components/NativeComponent.kt` 一致。发布备用资源时使用本项目独立的 Release 标签 `component-ijk-12.0.0`，上传原名为 `ijk-12.0.0-<abi>.bin` 的四个文件，保留旧版本资源。脚本本身不发布。

升级时同步修改脚本的版本和已核实的 AAR 摘要、应用清单和测试依赖。先确认 Java 接口与各 ABI 库兼容，复测下载、损坏包、冷启动和切换。不要用同版本标签覆盖不同内容。
