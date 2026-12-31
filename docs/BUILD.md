# 构建与复验

## 选择源码

- **构建 Android 应用**　克隆本仓库并检出 `v1.4.3-maint.3`，或解压 [Release 对应源码](https://github.com/VVVWFVVV/NekoBox-Next/releases/download/v1.4.3-maint.3/NekoBox-Next-1.4.3-maint.3-source.zip)，进入其中的 `NekoBoxForAndroid`。预编译的 `app/libs/libcore.aar` 和 `app/src/main/assets/sing-box/` 已随附。
- **重新生成原生库**　Release 源码包在 Android 目录旁放置 `sing-box` 与 `libneko` 的配套源文件，另提供 `go-sources` 供查阅 Go 依赖。仅克隆 Git 仓库时，按下方步骤获取两个相邻目录。

### 1. 构建 Android 应用

准备 JDK 21、Android SDK Platform 35、Build Tools 36.0.0 和 Python 3。设置 `JAVA_HOME`、`ANDROID_HOME`。首次构建需要网络下载 Gradle 与 Maven 依赖。建议使用较短的英文路径，Windows 可使用 PowerShell 7。无需为无签名构建设置签名变量或提供密钥。

```powershell
.\gradlew.bat --no-daemon --max-workers=4 '-Pkotlin.compiler.execution.strategy=in-process' '-Pnb4a.abis=arm64-v8a' :app:testOssDebugUnitTest :app:assembleOssRelease
if ($LASTEXITCODE -ne 0) { throw 'Gradle 构建失败' }
python .\buildScript\check-subscription-state.py
```

Linux 和 macOS 使用 `./gradlew` 和 `python3`。数据库脚本依赖 Gradle 生成的代码，请在上述任务之后执行。未签名 APK 位于 `app/build/outputs/apk/oss/release/`。版本名、包名和基础版本代码由 [nb4a.properties](../nb4a.properties) 提供，ABI 拆分后 ARM64 代码为 245。

本次使用 Gradle 8.11.1、AGP 8.9.2、Kotlin 插件 2.1.21 与 KSP 2.1.21-2.0.1。Wrapper 配置已固定 Gradle 发行包 SHA-256。发行时单元测试共 38 项。编译可能提示上游资源格式、过时 API 及 Java 8 选项警告。

### 2. 可选的原生库重建

使用 Go 1.25.14、JDK 21、Android SDK 和 NDK 30.0.16248370。设置 `ANDROID_NDK_HOME` 并将 Go 和 JDK 可执行文件加入 PATH。以下操作从 Android 项目根目录开始。建议在独立副本中执行，生成的文件会替换原有 AAR。

[go.mod](../libcore/go.mod) 将两个模块指向 Android 工程的同级目录。使用扩展源码包时跳过下面这个代码块。使用纯 Git 快照时，在空的父工作目录下准备相邻依赖，版本见[锁定文件](../buildScript/lib/core/get_source_env.sh)。

```powershell
git clone --no-checkout https://github.com/MatsuriDayo/sing-box.git ../sing-box
git -C ../sing-box checkout --detach aed32ee3066cdbc7d471e3e0415c5134088962df
git clone --no-checkout https://github.com/MatsuriDayo/libneko.git ../libneko
git -C ../libneko checkout --detach 1c47a3af71990a7b2192e03292b4d246c308ef0b
```

以下命令在新的工具目录安装 Matsuri 版绑定工具。已有对应版本时可跳过工具编译。构建所需的外部模块依照 `go.mod` 和 `go.sum` 解析。`go-sources` 仅供查阅，不需要添加到项目或替换 Go 模块缓存。

```powershell
git clone --no-checkout https://github.com/MatsuriDayo/gomobile.git ../gomobile
git -C ../gomobile checkout --detach 17d6af34f6bd6d7e1e428e0c652c8b54a46bda4f
Push-Location ../gomobile
$bin = Join-Path $PWD 'bin'
New-Item -ItemType Directory -Force $bin | Out-Null
go build -o "$bin\gobind-matsuri.exe" ./cmd/gobind
go build -o "$bin\gomobile-matsuri.exe" ./cmd/gomobile
$env:PATH = "$bin;$env:PATH"
Pop-Location
$env:GOBIND = 'gobind-matsuri'
$env:CGO_ENABLED = '1'
gomobile-matsuri init
Push-Location libcore
gomobile-matsuri bind '-target=android/arm64,android/amd64' -androidapi 21 -trimpath -ldflags='-s -w' -tags='with_conntrack,with_gvisor,with_quic,with_wireguard,with_utls,with_clash_api' -o ../app/libs/libcore.aar .
Pop-Location
```

重新执行第 1 节。AAR 同时含 ARM64 和 x86_64 绑定，发布 APK 只选择 ARM64。原始 AAR 的 SHA-256 为 `acb94c80173d2f4c2f3194b3202e1d469f1445106b06073cf0fecafc77a13a3d`。本地替换路径会影响 Go 构建信息，Git 修订号和签名也会影响 APK 摘要。自行构建的包不保证与发布包字节一致。

### 3. 规则资源

见[来源、版本及原始 SHA-256](../NOTICE.md)。如需重新打包，进入 Android 根目录后执行 `python buildScript/restore-rules.py`。脚本只下载本次锁定的两个文件，先核对上游原始数据库摘要，再使用 XZ 预设 7 压缩并写入版本文件。随附的上游 `buildScript/lib/assets.sh` 会取最新版，不能复原本次历史版本。

### 4. 自行签名和校验

发行私钥不会随仓库或 Release 提供。自行签发请使用自己的密钥并保留安全备份。新签名不能覆盖已安装的维护版。建议在独立测试设备或模拟器中安装，卸载应用会清除数据。

可使用 Android SDK 自带的 `apksigner`。Windows 另提供可选的 [本地签名脚本](../buildScript/sign-local.ps1)，适用于有自有签名的构建者。不要把签名目录、口令、备份或本地配置放入仓库。使用 Android SDK Build Tools 核验下载的发行包时执行以下命令。

```sh
apksigner verify --verbose --print-certs NekoBox-Next-1.4.3-maint.3-arm64-v8a.apk
zipalign -c -P 16 4 NekoBox-Next-1.4.3-maint.3-arm64-v8a.apk
```

预期 v1、v2、v3 均通过。证书指纹及 APK SHA-256 见 [README](../README.md)。下载自定义源码包后还可在其顶层目录使用 `sha256sum -c SOURCE-SHA256SUMS.txt` 逐项验证。
