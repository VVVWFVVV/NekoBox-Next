# 对应源码、许可与构建材料

本页说明 NekoBox Next `1.4.10` 的许可文本、第三方声明与完整对应源码包之间的关系，便于获取、核对和重建。版本变更与验证范围见 [CHANGELOG.md](../CHANGELOG.md)。

## 许可与署名

- 本维护版按 **GNU GPL 第 3 版或任何后续版本**（`GPL-3.0-or-later`）提供，不附带任何担保。完整条款见仓库根目录 [LICENSE](../LICENSE)（GPLv3 全文），应用「关于」页与 Release 的 `LICENSE.txt` 保留同一全文。
- 上游原作者及贡献者署名保留在 [AUTHORS](../AUTHORS)、[上游原始许可声明](upstream/NOTICE.txt)、[应用内声明](../app/src/main/assets/LICENSE)和 [libcore 声明](../libcore/LICENSE)。各源码文件中的版权与许可注释不改写为维护者所有。
- 独立维护改动、日期和验证边界见 [CHANGELOG.md](../CHANGELOG.md)。维护版使用独立包名 `moe.nb4a.maint` 和自己的签名，不冒用上游官方发布。
- 原版来源、内核替换项、Go 与 Android 依赖、Web 面板和 GeoIP/GeoSite 数据的署名及许可见 [NOTICE.md](../NOTICE.md)、[docs/DEPENDENCIES.md](DEPENDENCIES.md)、[docs/licenses/](licenses/) 与 [docs/upstream/NOTICE.txt](upstream/NOTICE.txt)。第三方组件继续适用各自许可；GPL 全文不替代第三方自己的声明。

## 完整对应源码包

Release 附件 `NekoBox-Next-1.4.10-source.zip` 与公开标签 `v1.4.10` 对应，是供保存、审阅和重建的完整源码材料，不是 GitHub 自动生成的空壳归档，也不是仅有 14 个文件的增量补丁。解压后各目录保持可共同构建的相对位置：

| 路径 | 内容 |
| --- | --- |
| `NekoBoxForAndroid/` | 标签对应的完整 Android 维护版工程：应用 Java/Kotlin 源码与资源、测试、Gradle Wrapper、`libcore` Go 绑定层、`buildScript`、文档、GPL 全文与第三方声明、预编译 `app/libs/libcore.aar`、9 项静态资源及 GeoIP/GeoSite 规则。 |
| `sing-box/` | 应用实际使用的定制核心源码，`1.12.19-neko-1`，锁定提交 `aed32ee3066cdbc7d471e3e0415c5134088962df`，保留原许可证与文件。 |
| `libneko/` | 同级辅助模块源码，锁定提交 `1c47a3af71990a7b2192e03292b4d246c308ef0b`，原 `README.md`、模块文件与声明保留。 |
| `gomobile/` | 生成绑定所用 MatsuriDayo/gomobile 源码与许可，锁定提交 `17d6af34f6bd6d7e1e428e0c652c8b54a46bda4f`。 |
| `go-sources/` | 相关 Go 第三方模块的源码与许可声明参考副本，版本与许可标注随文件保留。它便于离线审阅依赖的对应源码，不是预编译缓存；重建时仍按 `go.mod`、`go.sum` 解析模块。 |
| `README.txt` | 源码包版本、目录说明、许可位置与核验方法。 |
| `SOURCE-SHA256SUMS.txt` | 包内除自身外每个文件的 SHA-256，路径相对解压根目录。 |

Android 工程中的应用代码、构建脚本、资源与 `libcore` 绑定层是实际用于构建 `1.4.10` 源码。预编译 AAR 由上述锁定的 `sing-box`、`libneko` 和 `gomobile` 生成，随 Android 工程提供以便直接构建 APK；重新生成原生库是可选的，其方法见 [docs/BUILD.md](BUILD.md)。规则数据库的原始版本与解压后摘要见 [NOTICE.md](../NOTICE.md)，资源复原方法见构建指南。

## 核对与重建

1. 解压完整源码包后，在顶层目录使用 `sha256sum -c SOURCE-SHA256SUMS.txt`（Windows 可用 PowerShell 读取清单逐项比对）验证内部文件。Release 的 `SHA256SUMS.txt` 另行覆盖所有公开附件，包括本源码包、原签名 APK、文档与截图。
2. 进入 `NekoBoxForAndroid/`，按 [docs/BUILD.md](BUILD.md) 使用 JDK 21、Android SDK Platform 35、Build Tools 36.0.0 与随附 AAR、规则资源执行 `:app:testOssDebugUnitTest :app:assembleOssRelease`，再运行 `python buildScript/check-subscription-state.py`。本版发行时单元测试为 21 套 118 项。
3. 需要重编原生库时，按构建指南使用 Go 1.25.14、NDK 30.0.16248370 以及完整包中同级的三个源码目录。自行构建的 APK 使用自己的签名，摘要通常与已发布 APK 不同；不要替换或重签已发布原包。
4. `NekoBox-Next-1.4.10-source-delta.zip` 只含相对 `1.4.9` 的 14 个改动文件，供已有完整 `1.4.9` 维护版工程的开发者选用。它不能独立构建，不能代替完整对应源码或本仓库标签。

## 不包含的材料

完整源码包、公开仓库和 Release 均不包含签名私钥、密钥库、签名口令或 DPAPI 凭据、真实代理节点、用户备份、个人配置、模拟器数据、内部交接/提示词、开发缓存或调试交付包。`buildScript/sign-local.ps1` 只是使用本机自有密钥的可选脚本，本身不含密钥；发布用 APK 的签名材料未公开。应用测试源码中的 `127.0.0.1` 站点与节点都是虚构夹具，不包含真实订阅或用户数据。
