#requires -Version 7.0
<#
.SYNOPSIS
    构建 BB-fgplayer Rust 核心库 libbbfg_core.so（arm64-v8a）。
.DESCRIPTION
    使用 cargo-ndk 交叉编译 rust-core（cdylib + rlib），输出到
    app/src/main/jniLibs/arm64-v8a/libbbfg_core.so，并打印体积与 SHA-256。
    需要 Android NDK；缺失时给出明确提示并以非 0 退出，不影响 Kotlin 回退路径。
#>
[CmdletBinding()]
param(
    [string]$RepoRoot,
    [string]$NdkHome
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)

if (-not $RepoRoot) {
    $scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
    $RepoRoot = (Resolve-Path (Join-Path $scriptDir '..')).Path
}
$crateDir = Join-Path $RepoRoot 'rust-core'
$outDir = Join-Path $RepoRoot 'app\src\main\jniLibs'
$targetSo = Join-Path $outDir 'arm64-v8a\libbbfg_core.so'

function Find-Ndk([string]$explicit) {
    $candidates = New-Object System.Collections.Generic.List[string]
    if ($explicit) { $candidates.Add($explicit) }
    if ($env:ANDROID_NDK_HOME) { $candidates.Add($env:ANDROID_NDK_HOME) }
    if ($env:ANDROID_NDK_ROOT) { $candidates.Add($env:ANDROID_NDK_ROOT) }
    $sdkRoots = @()
    if ($env:ANDROID_HOME) { $sdkRoots += $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { $sdkRoots += $env:ANDROID_SDK_ROOT }
    $sdkRoots += (Join-Path $RepoRoot '.tools\android-sdk')
    foreach ($sdk in $sdkRoots) {
        $ndkDir = Join-Path $sdk 'ndk'
        if (Test-Path -LiteralPath $ndkDir) {
            Get-ChildItem -LiteralPath $ndkDir -Directory -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending |
                ForEach-Object { $candidates.Add($_.FullName) }
        }
    }
    foreach ($c in $candidates) {
        if ($c -and (Test-Path -LiteralPath (Join-Path $c 'source.properties'))) {
            return (Resolve-Path -LiteralPath $c).Path
        }
    }
    return $null
}

if (-not (Get-Command cargo -ErrorAction SilentlyContinue)) {
    Write-Host '[build-rust] 缺少 cargo，请先安装 Rust 工具链。'
    exit 2
}
if (-not (Get-Command cargo-ndk -ErrorAction SilentlyContinue)) {
    Write-Host '[build-rust] 缺少 cargo-ndk，请先执行: cargo install cargo-ndk'
    exit 2
}

$ndk = Find-Ndk $NdkHome
if (-not $ndk) {
    Write-Host '[build-rust] 未找到 Android NDK（ANDROID_NDK_HOME / SDK ndk 目录），无法交叉编译 libbbfg_core.so。'
    Write-Host '[build-rust] 已保留 Kotlin 回退实现；安装 NDK（建议 r27 或以上）后重试本脚本。'
    exit 3
}
$env:ANDROID_NDK_HOME = $ndk
Write-Host "[build-rust] NDK=$ndk"

Push-Location $crateDir
try {
    & cargo ndk -t arm64-v8a -o $outDir build --release
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[build-rust] cargo ndk 失败，exit=$LASTEXITCODE"
        exit $LASTEXITCODE
    }
} finally {
    Pop-Location
}

if (-not (Test-Path -LiteralPath $targetSo)) {
    Write-Host "[build-rust] 未生成预期产物: $targetSo"
    exit 4
}
$item = Get-Item -LiteralPath $targetSo
$hash = (Get-FileHash -LiteralPath $targetSo -Algorithm SHA256).Hash
Write-Host "[build-rust] APK JNI 库: $targetSo"
Write-Host "[build-rust] SIZE=$($item.Length) bytes"
Write-Host "[build-rust] SHA256=$hash"
Write-Host '[build-rust] SUCCESS'
