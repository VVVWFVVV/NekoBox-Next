# NekoBox Next

由 [VVVWFVVV](https://github.com/VVVWFVVV) 独立维护的 Android 代理客户端。基于 [MatsuriDayo / NekoBox for Android 1.4.2](https://github.com/MatsuriDayo/NekoBoxForAndroid/tree/5768494d8ae3c74a057bb6d46c0f8dc071b0d821)，独立发布。使用单独的包名和签名，可与原版共存。

**[下载 ARM64 安装包](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.10/NekoBox-Next-1.4.10-arm64-v8a.apk)**　·　[发布说明](https://github.com/VVVWFVVV/NekoBox-Next/releases/tag/v1.4.10)　·　[完整源码包](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.10/NekoBox-Next-1.4.10-source.zip)　·　[对应源码](https://github.com/VVVWFVVV/NekoBox-Next/tree/v1.4.10)　·　[完整更新日志](CHANGELOG.md)　·　[SHA-256](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.10/SHA256SUMS.txt)

| 版本 | Android | 架构 | 应用 ID | 版本代码 |
| --- | --- | --- | --- | --- |
| `1.4.10` | 5.0 起（API 21） | `arm64-v8a` | `moe.nb4a.maint` | `285` |

## 1.4.10 新功能

- **同一搜索词跨组查看**　在「配置」点放大镜，输入名称、协议或地址。左右滑动切组时搜索词跟着走，每个组仍用自己的筛选；结果还要满足该组已有条件。切换分组不会切换选中节点、启动连接或发起测速。
- **查看各组命中数**　搜索框下方显示当前组的命中数。点 **▾ 命中数 · 组名**（展开后为分组命中列表）可查看各组命中数量、搜索字段与匹配方式，点一行只跳到对应分组。旋转保留搜索；清除搜索或离开配置页后不再使用该临时词。
- **多个搜索词**　用中文或英文逗号分隔关键词，空格可留在名称内。默认任一关键词命中即可；在筛选的临时搜索字段中可限制名称、协议或地址，或勾选「全部搜索词都要命中」。例如 `Tokyo,SOCKS` 可同时匹配名称与协议，前缀、精确或区分大小写沿用文本条件设置。
- **把搜索条件加入筛选**　点「加入筛选」，先比较保留临时搜索与清除后的命中数，再选「仅本次套用」或另存为预设、组合视图。按地址或协议查到的结果也能保留；每条已加入的搜索分别保存字段和匹配方式，必须同时满足，排除词仍优先。要移除时在「筛选」取消该条勾选，预览后再套用。
- **按名称查找旧视图**　在「视图」面板按名称查找已保存的预设、视图和组合条件。组限制继续生效；已保存的条件随设置备份，临时搜索默认不进入备份。
- **零命中与复测保护**　零命中时保留原筛选范围，可只清除临时搜索或调整筛选。「复测 → 当前筛选」只核对当前组可见节点，零项时不能开始。修复了复测中断后立即返回预览有时看不到待核对项的问题。

`1.4.10` 同时包含 `1.4.9` 的累积更新：按节点、站点和状态选择性复测；筛选、排序、命名视图与预设；手动网络诊断；仅恢复设置时保留本机当前分组和选中节点。详见[版本变更和验证范围](CHANGELOG.md)与[使用指南](docs/GUIDE.md)。

![NekoBox Next 1.4.10 界面预览：搜索 Cedar、核对加入筛选、核对复测范围](docs/images/release-1.4.10/preview.png)

报告问题请到[项目 Issues](https://github.com/VVVWFVVV/NekoBox-Next/issues)，请勿上传订阅地址、节点、备份或敏感搜索条件。

## 1.4.10 实测画面

以下截图取自 `NekoBox-Next-1.4.10-arm64-v8a.apk` 最终签名包，在支持 ARM64 转译的 Android 17（API 37）隔离模拟器上使用虚构节点和本地回环站点实测。

| 搜索节点 Cedar | 按组查看搜索结果 |
| :---: | :---: |
| ![在液态玻璃配置页搜索 Cedar](docs/images/release-1.4.10/search-node.png) | ![显示各组命中数与匹配字段](docs/images/release-1.4.10/group-results.png) |
| 当前分组命中 1/2，显示名称、协议、地址的匹配方式 | 「Cedar」与各组筛选取交集，点分组只跳转 |

| 加入筛选预览 | 零项时禁止开始复测 |
| :---: | :---: |
| ![预览加入筛选及清除临时搜索后的命中数](docs/images/release-1.4.10/add-to-filter.png) | ![筛选与搜索交集为零时开始复测按钮禁用](docs/images/release-1.4.10/zero-retest.png) |
| 核对带搜索和清除后的两组命中数，再决定套用范围 | 只列出当前组可见节点，零项时按钮禁用 |

## 三种界面

新装默认使用经典界面，升级保留原有风格。打开 **侧栏 → 设置 → 界面风格** 即可切换。Miuix 和液态玻璃提供底部导航及配置页连接开关，切换时无需重启 VPN。外观示例沿用自 `1.4.8` 界面，`1.4.10` 保留三种风格。

| 经典 | Miuix | 液态玻璃 |
| :---: | :---: | :---: |
| ![经典界面的配置页](docs/images/classic.png) | ![Miuix 风格的配置页](docs/images/miuix.png) | ![液态玻璃配置页的独立圆角按钮与节点列表](docs/images/glass.png) |
| 原有侧栏、主题色与底部状态栏 | 大标题、分组圆角卡片与悬浮连接开关 | 独立圆角玻璃按钮、居中分组选择与玻璃开关 |

Miuix 风格基于 Android View 实现；玻璃只取样应用内背景，图片副本保存在应用私有目录，不随配置备份导出。界面中的延迟与速率为虚构夹具的测试读数，不代表公网性能。

## 安装与升级

1. 下载上方 APK 和校验清单。确认手机支持 64 位 ARM 应用，按下方说明核对文件后再安装。
2. **从维护版升级**　先到「工具 → 备份」导出配置。相同签名的 1.4.3-maint.1 至 maint.4、1.4.4、1.4.5 与 1.4.8 可直接覆盖安装，无需卸载。不要强制降级。维护者的 `1.4.9` 到 `1.4.10` 正式包原地升级已在隔离模拟器核对，详见[1.4.10 回归报告](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.10/REGRESSION-1.4.10.md)。
3. **从上游原版迁移**　先在原版导出 JSON，在 Next 中选择「工具 → 备份 → 从文件中导入」。确认覆盖范围，重新检查外部插件、文件订阅权限及 VPN 授权。两份应用的数据独立保存。
4. **首次连接**　在配置页选择节点，使用连接按钮或开关，并在系统弹窗中确认 VPN 授权。

备份可能含订阅地址、节点和访问凭据。请妥善保管，不要上传到公开仓库或问题反馈中。

<details>
<summary>如何核对 APK 和发布签名</summary>

在下载目录执行 PowerShell 命令，或使用 Linux 的 `sha256sum`。

```powershell
Get-FileHash .\NekoBox-Next-1.4.10-arm64-v8a.apk -Algorithm SHA256
```

APK SHA-256 为 `3bf2a116158c64b2ff6054f014f0c16f9167d2ab1f85dea280dac5306462ae9d`。

安装 Android SDK Build Tools 后，可用 `apksigner verify --verbose --print-certs` 加 APK 路径核对签名。维护版公开签名证书的 SHA-256 指纹为 `63a8e3a72b45cd92cb30132b014b5abf10fd00952b7be53b81353357116b97fd`，与 `1.4.9` 一致。证书指纹与安装包文件摘要用途不同。

</details>

## 订阅、视图与备份

- **更新前预览**　已有订阅的节点发生增删、修改或排序变化时，手动更新会先显示明细。每组可撤销最近一次实际改动。
- **后台保护**　空结果不覆盖旧列表。实际删除比例达到一半时，后台更新会跳过。每组最多保留 50 条后台记录。
- **本地恢复**　覆盖前可以勾选自动备份，默认关闭。应用保留最近 5 份副本，清除数据或卸载会删除本地副本。
- **视图与设置恢复**　命名视图、预设、组默认和全局默认中的条件随设置备份。只恢复设置时保留本机当前分组、选中节点和上次使用的节点；原组偏好和限定分组的视图需要重新绑定。

详见[使用与迁移说明](MAINTENANCE.zh-CN.md)及[版本变更和验证范围](CHANGELOG.md)。

## 源码与构建

仓库包含标签对应的完整 Android 源码、`libcore` 绑定层、预编译 AAR 和规则资源。Release 的 [NekoBox-Next-1.4.10-source.zip](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.10/NekoBox-Next-1.4.10-source.zip) 另附锁定提交的 `sing-box`、`libneko`、`gomobile` 源码、Go 第三方源码参考副本及逐文件校验清单，是可离线保存的对应完整源码包。增量包 `NekoBox-Next-1.4.10-source-delta.zip` 仅含相对 `1.4.9` 的 14 个改动文件，不能代替完整源码。

使用 JDK 21、Android SDK 35 和 Build Tools 36.0.0。在项目根目录执行以下命令，Windows 请用 `.\gradlew.bat` 替换 `./gradlew`。本版发行时 21 套 118 项 JVM 单元测试通过。

```sh
./gradlew --no-daemon -Pnb4a.abis=arm64-v8a :app:testOssDebugUnitTest :app:assembleOssRelease
python3 buildScript/check-subscription-state.py
```

[完整构建指南](docs/BUILD.md)包含内核版本、工具链、原生库重建、签名与复验步骤；[对应源码与许可说明](docs/SOURCE.md)列明完整源码包内容、第三方声明和对应关系。

## 许可与致谢

本维护版沿用 **GNU GPL 第 3 版或任何后续版本**（`GPL-3.0-or-later`），不提供担保。维护改动及日期见[变更记录](CHANGELOG.md)。请参阅 [GPLv3 全文](LICENSE)、[原始许可声明](docs/upstream/NOTICE.txt)、[原作者与贡献者](AUTHORS)、[上游及第三方声明](NOTICE.md)和[对应源码与许可说明](docs/SOURCE.md)。

感谢 [MatsuriDayo](https://github.com/MatsuriDayo/NekoBoxForAndroid)、[SagerNet](https://github.com/SagerNet/SagerNet)、[shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android)、[sing-box](https://github.com/SagerNet/sing-box) 与 [Yacd-meta](https://github.com/MetaCubeX/Yacd-meta) 的作者和贡献者。内含由 [MaxMind](https://www.maxmind.com/) 创建的 GeoLite2 数据。第三方代码和数据各自保留原有声明。
