# 上游署名与第三方声明

## 项目来源

NekoBox Next 是 VVVWFVVV 于 2026 年 12 月 31 日整理发布的独立维护版本。基于 [MatsuriDayo/NekoBoxForAndroid 1.4.2](https://github.com/MatsuriDayo/NekoBoxForAndroid/releases/tag/1.4.2)，基线为 [5768494d8ae3c74a057bb6d46c0f8dc071b0d821](https://github.com/MatsuriDayo/NekoBoxForAndroid/commit/5768494d8ae3c74a057bb6d46c0f8dc071b0d821)。本仓库采用独立快照，贡献历史请查阅[上游贡献者](https://github.com/MatsuriDayo/NekoBoxForAndroid/graphs/contributors)和 [AUTHORS](AUTHORS)。

保留 nekohasekai、SagerNet、MatsuriDayo 及各源文件中原作者的署名与声明。参见[上游根目录许可原文](docs/upstream/NOTICE.txt)、[绑定层声明](libcore/LICENSE)与[应用内声明](app/src/main/assets/LICENSE)。本项目与维护改动按 [GNU GPL 第 3 版](LICENSE)或任何后续版本提供，不附带任何担保。变更范围及日期见 [CHANGELOG.md](CHANGELOG.md)。第三方材料适用各自的许可与声明。

此维护版由本仓库独立构建与签发。下列项目名称仅用于说明来源，不代表任何上游的官方发布、认可或关联。应用「关于」页中的原版链接及捐助入口指向上游。

## 代码与界面

| 组成 | 版本及来源 | 说明 |
| --- | --- | --- |
| Android 图形界面 | [SagerNet/SagerNet](https://github.com/SagerNet/SagerNet) · [shadowsocks/shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android) | 延续上游对界面来源的署名。 |
| 核心引擎 | [SagerNet/sing-box](https://github.com/SagerNet/sing-box) → [MatsuriDayo/sing-box](https://github.com/MatsuriDayo/sing-box/tree/aed32ee3066cdbc7d471e3e0415c5134088962df) | `1.12.19-neko-1`。保留[许可与名称使用声明](docs/licenses/sing-box.txt)和 [JA3 声明](docs/licenses/ja3.txt)。 |
| Android 原生绑定与辅助代码 | [libcore](libcore/) · [MatsuriDayo/libneko](https://github.com/MatsuriDayo/libneko/tree/1c47a3af71990a7b2192e03292b4d246c308ef0b) | 按[上游 Android 构建脚本](https://github.com/MatsuriDayo/NekoBoxForAndroid/blob/5768494d8ae3c74a057bb6d46c0f8dc071b0d821/buildScript/lib/core/get_source_env.sh)锁定。libneko 的该提交未单列 LICENSE。此处只记录本应用集成的来源及版本，不为其单独指定许可。 |
| 绑定生成工具 | [MatsuriDayo/gomobile](https://github.com/MatsuriDayo/gomobile/tree/17d6af34f6bd6d7e1e428e0c652c8b54a46bda4f) | [Go](docs/licenses/Go.txt) · [gomobile](docs/licenses/gomobile.txt) |
| Web 面板 | [MetaCubeX/Yacd-meta](https://github.com/MetaCubeX/Yacd-meta) · [haishanh/yacd](https://github.com/haishanh/yacd) | 原样沿用 [Android 上游的 yacd.zip](https://github.com/MatsuriDayo/NekoBoxForAndroid/blob/c5b66e58fa055cb85245ba296f3581e87e1ff618/app/src/main/assets/yacd.zip)。包内标记 0.3.6，归档注释为 `f2876c17419e95622a78c73d1aba10fda1a14a47`。见[同期项目许可标记](https://github.com/MetaCubeX/Yacd-meta/blob/7af346fb01600e86efda68065e57d673f4290f9b/package.json)及 [MIT 许可](docs/licenses/yacd.txt)。 |

其余依赖见 [Android 与 Go 依赖清单](docs/DEPENDENCIES.md)，另保留 [Objenesis NOTICE](docs/licenses/objenesis-NOTICE.txt) 和 [Apache License 2.0](docs/licenses/Apache-2.0.txt)。项目保留 Gradle Wrapper 用于构建。

## 规则数据库

原始文件取自下列发布页，转换工作由对应上游完成。本维护版仅用 XZ 压缩，未编辑数据库记录。下表为**解压后**文件的 SHA-256。

| 资源 | 数据来源与构建 | 原始文件 SHA-256 |
| --- | --- | --- |
| [GeoIP 20261212](https://github.com/SagerNet/sing-geoip/releases/tag/20261212) | [SagerNet 转换器](https://github.com/SagerNet/sing-geoip/tree/ecd02c178af5efbac38d427a8d178f940327de1f) · [Dreamacro/maxmind-geoip](https://github.com/Dreamacro/maxmind-geoip/releases/tag/20261212) | `093703c41bc539eefa0d6f70c20219166739608001716cc3ce746396e2ac63ed` |
| [GeoSite 20261231020451](https://github.com/SagerNet/sing-geosite/releases/tag/20261231020451) | [SagerNet 转换器](https://github.com/SagerNet/sing-geosite/tree/dd64ae0ebf2ee69166c0510042b3e96c085f27df) · [v2fly/domain-list-community](https://github.com/v2fly/domain-list-community/tree/20261231020451) | `4ad7c2dd82ec36d21bcd87ce4c57e548dea735f6ec97339b50bc9c9129c50ee1` |

This product includes GeoLite2 data created by MaxMind, available from [https://www.maxmind.com](https://www.maxmind.com/).

GeoLite2 数据及内容版权归 MaxMind, Inc. 所有。请参阅 [GeoLite2 使用条款](https://www.maxmind.com/en/geolite2/eula)及[署名与相同方式共享 4.0](https://creativecommons.org/licenses/by-sa/4.0/)。GeoSite 的社区数据见 [V2Ray 的 MIT 声明](docs/licenses/domain-list-community.txt)。[sing-geoip](docs/licenses/sing-geoip.txt) 与 [sing-geosite](docs/licenses/sing-geosite.txt) 的程序许可适用于各自的转换器，数据来源和相应条款另列如上。

## 对应源码与许可核对

`1.4.10` 的 GPLv3 全文、原始版权声明、第三方许可索引及 Release 完整源码包的目录、锁定提交和校验方法汇总于 [docs/SOURCE.md](docs/SOURCE.md)。完整源码包保留上述核心、绑定层、第三方材料的来源和声明，以供核对与重建；第三方条款继续分别适用。
