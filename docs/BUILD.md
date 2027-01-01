# 构建与复验

## 选择源码

- **构建 Android 应用**　克隆本仓库并检出 `v1.4.10`，或解压 Release 的 [NekoBox-Next-1.4.10-source.zip](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.10/NekoBox-Next-1.4.10-source.zip) 后进入其中的 `NekoBoxForAndroid/`。预编译的 `app/libs/libcore.aar` 和 `app/src/main/assets/sing-box/` 已随附，无需重建原生库。
- **重新生成原生库**　完整源码包已在 Android 工程同级提供锁定提交的 `sing-box/`、`libneko/`、`gomobile/`，以及仅供查阅的 `go-sources/`。直接使用这些目录时可跳过获取源码的克隆步骤。只检出 Git 仓库时，按下方第 2 节获取相邻依赖。

### 1. 构建 Android 应用

准备 JDK 21、Android SDK Platform 35、Build Tools 36.0.0 和 Python 3。设置 `JAVA_HOME`、`ANDROID_HOME`。首次构建需要网络下载 Gradle 与 Maven 依赖。建议使用较短的英文路径，Windows 可使用 PowerShell 7。无需为无签名构建设置签名变量或提供密钥。

```powershell
.\gradlew.bat --no-daemon --max-workers=4 '-Pkotlin.compiler.execution.strategy=in-process' '-Pnb4a.abis=arm64-v8a' :app:testOssDebugUnitTest :app:assembleOssRelease
if ($LASTEXITCODE -ne 0) { throw 'Gradle 构建失败' }
python .\buildScript\check-subscription-state.py
```

Linux 和 macOS 使用 `./gradlew` 和 `python3`。数据库脚本依赖 Gradle 生成的代码，请在上述任务之后执行。未签名 APK 位于 `app/build/outputs/apk/oss/release/`。版本名、包名和基础版本代码由 [nb4a.properties](../nb4a.properties) 提供；本版为 `1.4.10`、基础代码 57，ABI 拆分后 ARM64 代码为 285。

本版使用 Gradle 8.11.1、AGP 8.9.2、Kotlin 插件 2.1.21 与 KSP 2.1.21-2.0.1。Wrapper 配置已固定 Gradle 发行包 SHA-256。发行时核对 **21 套 118 项 JVM 单元测试**全部通过。配置了调试用 instrumentation runner `NextReviewRunner`，其源码位于 `app/src/androidTest/`；它只面向独立调试包名和回环夹具，不进入正式发布 APK 的测试运行器。编译可能提示上游资源格式、过时 API 及 Java 8 选项警告。

### 2. 可选的原生库重建

使用 Go 1.25.14、JDK 21、Android SDK 和 NDK 30.0.16248370。设置 `ANDROID_NDK_HOME` 并将 Go 和 JDK 可执行文件加入 PATH。以下操作从 Android 仓库根目录开始。建议在独立副本中执行，生成的文件会替换原有 AAR。

[go.mod](../libcore/go.mod) 将两个模块指向 Android 工程的同级目录。以下版本为 [锁定文件](../buildScript/lib/core/get_source_env.sh) 和 [NOTICE](../NOTICE.md)记录的实际版本。使用完整源码包时，`../sing-box`、`../libneko`、`../gomobile` 已存在，可跳过对应的获取步骤。

```powershell
git clone --no-checkout https://github.com/MatsuriDayo/sing-box.git ../sing-box
git -C ../sing-box checkout --detach aed32ee3066cdbc7d471e3e0415c5134088962df
git clone --no-checkout https://github.com/MatsuriDayo/libneko.git ../libneko
git -C ../libneko checkout --detach 1c47a3af71990a7b2192e03292b4d246c308ef0b
git clone --no-checkout https://github.com/MatsuriDayo/gomobile.git ../gomobile
git -C ../gomobile checkout --detach 17d6af34f6bd6d7e1e428e0c652c8b54a46bda4f
```

构建所需的外部 Go 模块依照 `go.mod` 和 `go.sum` 解析。完整源码包的 `go-sources/` 是相关第三方模块的源码与声明参考副本，不是构建缓存；无需将它安装到本机模块缓存。随后在新的工具目录安装 Matsuri 版绑定工具，已有对应版本时可跳过编译：

```powershell
Push-Location ../gomobile
$bin = Join-Path $PWD 'bin'
New-Item -ItemType Directory -Force $bin | Out-Null
go build -o "$bin\gobind-matsuri.exe" ./cmd/gobind
go build -o "$bin\gomobile-matsuri.exe" ./cmd/gomobile
$env:PATH = "$bin;$env:PATH"
$env:GOBIND = 'gobind-matsuri'
$env:CGO_ENABLED = '1'
Pop-Location
gomobile-matsuri init
Push-Location libcore
gomobile-matsuri bind '-target=android/arm64,android/amd64' -androidapi 21 -trimpath -ldflags='-s -w' -tags='with_conntrack,with_gvisor,with_quic,with_wireguard,with_utls,with_clash_api' -o ../app/libs/libcore.aar .
Pop-Location
```

重新执行第 1 节。AAR 同时含 ARM64 和 x86_64 绑定，发布 APK 只选择 ARM64。随仓库提供的原始 AAR 的 SHA-256 为 `acb94c80173d2f4c2f3194b3202e1d469f1445106b06073cf0fecafc77a13a3d`。本地替换路径会影响 Go 构建信息，Git 修订号和签名也会影响 APK 摘要。自行构建的包不保证与发布包字节一致。

### 3. 规则资源

见[来源、版本及原始 SHA-256](../NOTICE.md)。如需重新打包，进入 Android 仓库根目录后执行 `python buildScript/restore-rules.py`。脚本只下载本次锁定的两个文件，先核对上游原始数据库摘要，再使用 XZ 预设 7 压缩并写入版本文件。随附的上游 `buildScript/lib/assets.sh` 会取最新版，不能复原本历史版本。

### 4. 自行签名和校验

发行私钥不会随仓库、完整源码包或 Release 提供。自行签发请使用自己的密钥并保留安全备份。新签名不能覆盖已安装的维护版。建议在独立测试设备或模拟器中安装，卸载应用会清除数据。

可使用 Android SDK 自带的 `apksigner`。Windows 另提供可选的 [本地签名脚本](../buildScript/sign-local.ps1)，适用于有自有签名的构建者。不要把签名目录、口令、备份或本地配置放入仓库。使用 Android SDK Build Tools 核验下载的发行包时执行以下命令。

```sh
apksigner verify --verbose --print-certs NekoBox-Next-1.4.10-arm64-v8a.apk
zipalign -c -P 16 4 NekoBox-Next-1.4.10-arm64-v8a.apk
```

预期 v1、v2、v3 均通过。证书指纹及 APK SHA-256 见 [README](../README.md)。Release 的 `SHA256SUMS.txt` 覆盖全部公开附件；完整源码包内另有顶层 `SOURCE-SHA256SUMS.txt`，可在解压目录逐项核验除清单自身外的源码文件。增量包仅适用于已有 `1.4.9` 完整维护版工程的开发者，不能代替完整源码。对应关系、许可和第三方声明汇总见[对应源码与许可说明](SOURCE.md)。
