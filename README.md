# NekoBox Next

由 [VVVWFVVV](https://github.com/VVVWFVVV) 独立维护的 Android 代理客户端。基于 [MatsuriDayo / NekoBox for Android 1.4.2](https://github.com/MatsuriDayo/NekoBoxForAndroid/tree/5768494d8ae3c74a057bb6d46c0f8dc071b0d821)，独立发布。使用单独的包名和签名，可与原版共存。

**[下载 ARM64 安装包](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.5/NekoBox-Next-1.4.5-arm64-v8a.apk)**　·　[发布说明](https://github.com/VVVWFVVV/NekoBox-Next/releases/tag/v1.4.5)　·　[对应源码及内核依赖](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.5/NekoBox-Next-1.4.5-source.zip)　·　[SHA-256](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.5/SHA256SUMS.txt)

| 版本 | Android | 架构 | 应用 ID | 版本代码 |
| --- | --- | --- | --- | --- |
| `1.4.5` | 5.0 起（API 21） | `arm64-v8a` | `moe.nb4a.maint` | `260` |

## 1.4.5 新功能

- **检查更新**　在侧栏或「关于」点「检查更新」，查看本仓库的最新正式版。应用只在点按时查询，不会自动下载安装包。
- **多网站测速**　在「设置 → 杂项 → 测速网站」逐条添加并命名网站。连接后点状态区，查看各站的延迟和可用性。上传和下载仍显示代理总速率。
- **悬浮导航**　Miuix 和液态玻璃界面支持底栏轻扫切页、宽高预览和恢复默认，也可以在设置中切回经典界面。

查看[使用指南](docs/GUIDE.md)，了解安装、路由和插件。报告问题请到[项目 Issues](https://github.com/VVVWFVVV/NekoBox-Next/issues)，请勿上传订阅地址、节点或备份。

## 三种界面

新装默认使用经典界面，升级保留原有风格。打开 **侧栏 → 设置 → 界面风格** 即可切换。Miuix 和液态玻璃提供底部导航及配置页连接开关，切换时无需重启 VPN。

| 经典 | Miuix | 液态玻璃 |
| :---: | :---: | :---: |
| ![经典界面的设置页](docs/images/classic.png) | ![Miuix 风格设置页](docs/images/miuix.png) | ![液态玻璃设置页](docs/images/glass.png) |
| 原有侧栏与主题色 | 分组卡片与大标题 | 自选背景与透明度 |

预览取自使用虚构数据的模拟器。Miuix 风格基于 Android View 实现。玻璃只取样应用内背景，图片副本保存在应用私有目录，不随配置备份导出。

## 安装与升级

1. 下载上方 APK 和校验清单。确认手机支持 64 位 ARM 应用，按下方说明核对文件后再安装。
2. **从维护版升级**　先到「工具 → 备份」导出配置。相同签名的 1.4.3-maint.1 至 maint.4 和 1.4.4 可直接覆盖安装，无需卸载。不要强制降级。
3. **从上游原版迁移**　先在原版导出 JSON，在 Next 中选择「工具 → 备份 → 从文件中导入」。确认覆盖范围，重新检查外部插件、文件订阅权限及 VPN 授权。两份应用的数据独立保存。
4. **首次连接**　在配置页选择节点，使用连接按钮或开关，并在系统弹窗中确认 VPN 授权。

备份可能含订阅地址和访问凭据。请妥善保管，不要上传到公开仓库或问题反馈中。

<details>
<summary>如何核对 APK 和发布签名</summary>

在下载目录执行 PowerShell 命令，或使用 Linux 的 `sha256sum`。

```powershell
Get-FileHash .\NekoBox-Next-1.4.5-arm64-v8a.apk -Algorithm SHA256
```

APK SHA-256 为 `e0a49b5f75d82b8c5a1d7804ee44a0c7c8da79b3e2cb7ea04b13505165dc3356`。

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

[完整构建指南](docs/BUILD.md)包含内核版本、工具链、签名与复验步骤。需要重编原生库时，推荐下载 [Release 源码包](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.5/NekoBox-Next-1.4.5-source.zip)，其中另附配套 Go 源码。GitHub 自动生成的 Source code 只包含标签对应的仓库快照。

## 许可与致谢

本维护版沿用 **GNU GPL 第 3 版或任何后续版本**（`GPL-3.0-or-later`），不提供担保。维护改动及日期见[变更记录](CHANGELOG.md)。请参阅 [GPLv3 全文](LICENSE)、[原始许可声明](docs/upstream/NOTICE.txt)、[原作者与贡献者](AUTHORS)和[上游及第三方声明](NOTICE.md)。

感谢 [MatsuriDayo](https://github.com/MatsuriDayo/NekoBoxForAndroid)、[SagerNet](https://github.com/SagerNet/SagerNet)、[shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android)、[sing-box](https://github.com/SagerNet/sing-box) 与 [Yacd-meta](https://github.com/MetaCubeX/Yacd-meta) 的作者和贡献者。内含由 [MaxMind](https://www.maxmind.com/) 创建的 GeoLite2 数据。第三方代码和数据各自保留原有声明。
