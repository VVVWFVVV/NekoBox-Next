#Requires -Version 7.0
# 使用当前 Windows 账户的 DPAPI 保存本地签名口令。不要提交签名目录。
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][string]$OutputApk,
    [string]$SigningDirectory = (Join-Path $env:LOCALAPPDATA 'NekoBoxNext\Signing'),
    [switch]$InitializeKey
)
$ErrorActionPreference = 'Stop'
if (-not $IsWindows) { throw '本地签名脚本需要 Windows 和 PowerShell 7。' }
$inputPath = (Resolve-Path -LiteralPath $Apk).Path
$outputPath = [System.IO.Path]::GetFullPath($OutputApk, (Get-Location).Path)
if ($inputPath -eq $outputPath) { throw '签名输出文件需要和输入文件分开。' }
$keytool = (Get-Command keytool.exe -ErrorAction Stop).Source
$signer = (Get-Command apksigner.bat -ErrorAction Stop).Source
$keyStore = Join-Path $SigningDirectory 'nekobox-next.p12'
$passwordFile = Join-Path $SigningDirectory 'password.dpapi'
$aliasName = 'nekobox-next'
try {
    if ($InitializeKey) {
        if ((Test-Path -LiteralPath $keyStore) -or (Test-Path -LiteralPath $passwordFile)) {
            throw '此目录已有签名文件。继续使用原签名时请去掉 -InitializeKey。'
        }
        [System.IO.Directory]::CreateDirectory($SigningDirectory) | Out-Null
        $bytes = [byte[]]::new(36)
        [System.Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
        $env:NB4A_LOCAL_SIGN_PASS = [Convert]::ToBase64String($bytes)
        $protected = ConvertTo-SecureString $env:NB4A_LOCAL_SIGN_PASS -AsPlainText -Force
        ConvertFrom-SecureString $protected | Set-Content -LiteralPath $passwordFile -Encoding ascii
        & $keytool -genkeypair -alias $aliasName -keyalg RSA -keysize 3072 -validity 10000 -storetype PKCS12 -keystore $keyStore -storepass:env NB4A_LOCAL_SIGN_PASS -dname 'CN=NekoBox Next Local Build'
        if ($LASTEXITCODE -ne 0) { throw '本地签名生成失败。' }
    } else {
        if (-not ((Test-Path -LiteralPath $keyStore) -and (Test-Path -LiteralPath $passwordFile))) {
            throw '找不到原签名。只有首次构建才使用 -InitializeKey。'
        }
        $protected = Get-Content -LiteralPath $passwordFile | ConvertTo-SecureString
        $env:NB4A_LOCAL_SIGN_PASS = [System.Net.NetworkCredential]::new('', $protected).Password
    }
    & $signer sign --ks $keyStore --ks-key-alias $aliasName --ks-pass env:NB4A_LOCAL_SIGN_PASS --v4-signing-enabled false --out $outputPath $inputPath
    if ($LASTEXITCODE -ne 0) { throw 'APK 签名失败。' }
} finally {
    Remove-Item -LiteralPath Env:\NB4A_LOCAL_SIGN_PASS -ErrorAction SilentlyContinue
}
& $signer verify --verbose --print-certs $outputPath
if ($LASTEXITCODE -ne 0) { throw 'APK 签名校验失败。' }
