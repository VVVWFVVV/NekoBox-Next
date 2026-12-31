# NekoBox Next

由 [VVVWFVVV](https://github.com/VVVWFVVV) 独立维护的 Android 代理客户端。基于 [MatsuriDayo / NekoBox for Android 1.4.2](https://github.com/MatsuriDayo/NekoBoxForAndroid/tree/5768494d8ae3c74a057bb6d46c0f8dc071b0d821)，独立发布。使用单独的包名和签名，可与原版共存。

**[下载 ARM64 安装包](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.8/NekoBox-Next-1.4.8-arm64-v8a.apk)**　·　[发布说明](https://github.com/VVVWFVVV/NekoBox-Next/releases/tag/v1.4.8)　·　[对应源码](https://github.com/VVVWFVVV/NekoBox-Next/tree/v1.4.8)　·　[完整更新日志](CHANGELOG.md)　·　[SHA-256](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.8/SHA256SUMS.txt)

| 版本 | Android | 架构 | 应用 ID | 版本代码 |
| --- | --- | --- | --- | --- |
| `1.4.8` | 5.0 起（API 21） | `arm64-v8a` | `moe.nb4a.maint` | `275` |

## 1.4.8 新功能

- **独立玻璃顶栏**　液态玻璃配置页顶部改为独立圆角玻璃按钮，列表上方不再显示整排分组标签或常驻的已连接状态卡片，为节点列表释放更多显示空间。
- **居中分组选择**　当前分组居中显示，轻点展开下拉选择器；长分组名在按钮上自动省略，展开后可查看完整名称。顶部按钮区和节点列表均支持左右滑动切换分组，滑到边界停留在当前组。
- **玻璃连接开关**　底栏正上方的连接开关采用液态玻璃材质，沿用原有图标与蓝绿启停状态。实时速率和连接测试移入右上角 **⋮ → 速率与连接测试**，按需打开、测速与重测，可展开并滚动查看全部站点。
- **测速与缓存**　保留多网站测速、URL Test、TCPing、按首站延迟排序及测速结果缓存。节点卡片保留各自的逐站延迟；连接后的单节点重测只更新当前节点，批量测试仍以首站的单值用于排序。
- **适配与兼容**　优化横屏、窄屏、130% 大字体和深色模式；保留 Miuix、经典界面、原有连接入口及主题设置。

`1.4.8` 同时包含自 `1.4.5` 以来累积的本地迭代：`1.4.6` 的节点卡片逐站测速，以及 `1.4.7` 的底栏上方悬浮连接开关、顶部状态区与列表空间优化。详见[版本变更和验证范围](CHANGELOG.md)。

![NekoBox Next 1.4.8 界面预览：独立玻璃按钮、居中分组选择器与速率和连接测试](docs/images/release-1.4.8/preview.png)

查看[使用指南](docs/GUIDE.md)，了解安装、路由和插件。报告问题请到[项目 Issues](https://github.com/VVVWFVVV/NekoBox-Next/issues)，请勿上传订阅地址、节点或备份。

## 三种界面

新装默认使用经典界面，升级保留原有风格。打开 **侧栏 → 设置 → 界面风格** 即可切换。Miuix 和液态玻璃提供底部导航及配置页连接开关，切换时无需重启 VPN。

| 经典 | Miuix | 液态玻璃 |
| :---: | :---: | :---: |
| ![经典界面的配置页](docs/images/classic.png) | ![Miuix 风格的配置页](docs/images/miuix.png) | ![液态玻璃配置页的独立圆角按钮与节点列表](docs/images/glass.png) |
| 原有侧栏、主题色与底部状态栏 | 大标题、分组圆角卡片与悬浮连接开关 | 独立圆角玻璃按钮、居中分组选择与玻璃开关 |

截图取自 `1.4.8` 最终签名包的 Android 17（API 37）模拟器实测，使用虚构节点和本地回环测试站点。图中的延迟与速率为界面测试读数，不代表公网性能。Miuix 风格基于 Android View 实现；玻璃只取样应用内背景，图片副本保存在应用私有目录，不随配置备份导出。

## 安装与升级

1. 下载上方 APK 和校验清单。确认手机支持 64 位 ARM 应用，按下方说明核对文件后再安装。
2. **从维护版升级**　先到「工具 → 备份」导出配置。相同签名的 1.4.3-maint.1 至 maint.4、1.4.4 与 1.4.5 可直接覆盖安装，无需卸载。不要强制降级。
3. **从上游原版迁移**　先在原版导出 JSON，在 Next 中选择「工具 → 备份 → 从文件中导入」。确认覆盖范围，重新检查外部插件、文件订阅权限及 VPN 授权。两份应用的数据独立保存。
4. **首次连接**　在配置页选择节点，使用连接按钮或开关，并在系统弹窗中确认 VPN 授权。

备份可能含订阅地址和访问凭据。请妥善保管，不要上传到公开仓库或问题反馈中。

<details>
<summary>如何核对 APK 和发布签名</summary>

在下载目录执行 PowerShell 命令，或使用 Linux 的 `sha256sum`。

```powershell
Get-FileHash .\NekoBox-Next-1.4.8-arm64-v8a.apk -Algorithm SHA256
```

APK SHA-256 为 `fcb4fdd661c5c5abab443293720af91ed08a5f0022ef5927a5b2ccc9bd3100ed`。

安装 Android SDK Build Tools 后，可用 `apksigner verify --verbose --print-certs` 加 APK 路径核对签名。维护版公开签名证书的 SHA-256 指纹为 `63a8e3a72b45cd92cb30132b014b5abf10fd00952b7be53b81353357116b97fd`。这与安装包的文件摘要用途不同。

</details>

## 订阅与备份

- **更新前预览**　已有订阅的节点发生增删、修改或排序变化时，手动更新会先显示明细。每组可撤销最近一次实际改动。
- **后台保护**　空结果不覆盖旧列表。实际删除比例达到一半时，后台更新会跳过。每组最多保留 50 条后台记录。
- **本地恢复**　覆盖前可以勾选自动备份，默认关闭。应用保留最近 5 份副本，清除数据或卸载会删除本地副本。

详见[使用与迁移说明](MAINTENANCE.zh-CN.md)及[版本变更和验证范围](CHANGELOG.md)。

## 源码与构建

仓库已包含 Android 源码、`libcore` 绑定层、预编译 AAR 和对应的规则资源。使用 JDK 21、Android SDK 35 和 Build Tools 36.0.0。在项目根目录执行以下命令，Windows 请用 `.\gradlew.bat` 替换 `./gradlew`。

```sh
./gradlew --no-daemon -Pnb4a.abis=arm64-v8a :app:testOssDebugUnitTest :app:assembleOssRelease
python3 buildScript/check-subscription-state.py
```

[完整构建指南](docs/BUILD.md)包含内核版本、工具链、签名与复验步骤。需要重编原生库时，可按指南获取锁定的 `sing-box`、`libneko` 与 `gomobile` 源码。也可从本仓库 `v1.4.8` 标签页下载 GitHub 自动生成的源码归档，其中包含标签对应的完整仓库快照、预编译 AAR 和规则资源。

## 许可与致谢

本维护版沿用 **GNU GPL 第 3 版或任何后续版本**（`GPL-3.0-or-later`），不提供担保。维护改动及日期见[变更记录](CHANGELOG.md)。请参阅 [GPLv3 全文](LICENSE)、[原始许可声明](docs/upstream/NOTICE.txt)、[原作者与贡献者](AUTHORS)和[上游及第三方声明](NOTICE.md)。

感谢 [MatsuriDayo](https://github.com/MatsuriDayo/NekoBoxForAndroid)、[SagerNet](https://github.com/SagerNet/SagerNet)、[shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android)、[sing-box](https://github.com/SagerNet/sing-box) 与 [Yacd-meta](https://github.com/MetaCubeX/Yacd-meta) 的作者和贡献者。内含由 [MaxMind](https://www.maxmind.com/) 创建的 GeoLite2 数据。第三方代码和数据各自保留原有声明。
