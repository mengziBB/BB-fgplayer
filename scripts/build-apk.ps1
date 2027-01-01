#requires -Version 7.0
<#
.SYNOPSIS
    使用本机或便携工具链构建 BB-fgplayer 的 APK（仅 Windows + PowerShell 7 / pwsh）。

.DESCRIPTION
    脚本不包含任何账号、密码、密钥或个人路径；通过参数或环境变量定位 JDK 17、Android SDK 与 Gradle。
    构建时会自动以 -Pandroid.aapt2FromMavenOverride= 清空 gradle.properties 中遗留的 Termux aapt2 路径，
    使 AGP 使用 Android SDK build-tools 35.0.0 自带的 aapt2。

    已验证环境组合：
      - Windows 10/11 x64 + PowerShell 7 (pwsh)
      - OpenJDK 17（Microsoft Build of OpenJDK 17 或其他 JDK 17）
      - Gradle 8.14.3（便携版 gradle.bat 即可，仓库本身不含 gradlew / gradle wrapper）
      - Android SDK：platforms;android-35、build-tools;35.0.0（cmdline-tools 与 platform-tools 需同时存在）

.PARAMETER Task
    Gradle 任务，默认 assembleDebug；发布/性能测试可用 assembleRelease。

.PARAMETER RepoRoot
    工程根目录（包含 app/ 与 settings.gradle.kts 的目录）。默认取脚本所在目录的上一级。

.PARAMETER JdkHome
    JDK 17 根目录（其下应有 bin\java.exe）。默认依次取 $env:JAVA_HOME、<RepoRoot>\.tools\jdk17。

.PARAMETER AndroidSdk
    Android SDK 根目录（需含 platforms\android-35\android.jar 与 build-tools\35.0.0）。
    默认依次取 $env:ANDROID_HOME、$env:ANDROID_SDK_ROOT、<RepoRoot>\.tools\android-sdk。

.PARAMETER GradleExe
    gradle.bat / gradle 可执行文件路径。默认依次取 <RepoRoot>\.tools\gradle-8.14.3\bin\gradle.bat、PATH 中的 gradle.bat 或 gradle。

.PARAMETER LogDir
    构建日志目录，默认 <RepoRoot>\.build-logs（已列入 .gitignore）。

.PARAMETER Stacktrace
    追加 --stacktrace 以便定位构建错误。

.EXAMPLE
    pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug

    默认在仓库根目录查找 .tools\jdk17、.tools\android-sdk、.tools\gradle-8.14.3（均为可选，也可用参数/环境变量指定）。

.EXAMPLE
    pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleRelease `
        -JdkHome D:\tools\jdk17 -AndroidSdk D:\tools\android-sdk `
        -GradleExe D:\tools\gradle-8.14.3\bin\gradle.bat -Stacktrace

.EXAMPLE
    # 也可通过环境变量指定工具位置（当前会话有效，不写入系统）：
    $env:JAVA_HOME = 'D:\tools\jdk17'; $env:ANDROID_HOME = 'D:\tools\android-sdk'
    pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug

.NOTES
    * 仓库不包含任何签名密钥。Debug 包由 AGP 自动使用本机 Android debug keystore 签名；
      Release 包（isMinifyEnabled=false）需在 git-ignored 的 local.properties 或环境变量中提供签名配置：
        local.properties: fxfg.storeFile / fxfg.storePassword / fxfg.keyAlias / fxfg.keyPassword
        环境变量: FXFG_STORE_FILE / FXFG_STORE_PASSWORD / FXFG_KEY_ALIAS / FXFG_KEY_PASSWORD
      未提供签名配置时 assembleRelease 仍会产出 app-release-unsigned.apk（无法直接安装）。
    * 所有构建日志均以 UTF-8（无 BOM）写入 -LogDir。
    * 首次构建需联网访问 google()、mavenCentral()、plugins.gradle.org 与 jitpack.io 下载依赖。
#>
[CmdletBinding()]
param(
    [string]$Task = 'assembleDebug',
    [string]$RepoRoot,
    [string]$JdkHome,
    [string]$AndroidSdk,
    [string]$GradleExe,
    [string]$LogDir,
    [switch]$Stacktrace,
    [switch]$SkipRust
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)

if (-not $RepoRoot) {
    $scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
    $RepoRoot = (Resolve-Path (Join-Path $scriptDir '..')).Path
}
if (-not (Test-Path (Join-Path $RepoRoot 'settings.gradle.kts'))) {
    throw "未在 RepoRoot 找到 settings.gradle.kts：$RepoRoot（请用 -RepoRoot 指定工程根目录）"
}

if (-not $JdkHome) {
    if ($env:JAVA_HOME) { $JdkHome = $env:JAVA_HOME }
    elseif (Test-Path (Join-Path $RepoRoot '.tools\jdk17\bin\java.exe')) { $JdkHome = Join-Path $RepoRoot '.tools\jdk17' }
}
if (-not $JdkHome -or -not (Test-Path (Join-Path $JdkHome 'bin\java.exe'))) {
    throw "找不到 JDK 17：请用 -JdkHome 指定，或设置 JAVA_HOME，或将便携 JDK 放到 <RepoRoot>\.tools\jdk17"
}

if (-not $AndroidSdk) {
    if ($env:ANDROID_HOME) { $AndroidSdk = $env:ANDROID_HOME }
    elseif ($env:ANDROID_SDK_ROOT) { $AndroidSdk = $env:ANDROID_SDK_ROOT }
    elseif (Test-Path (Join-Path $RepoRoot '.tools\android-sdk\platforms\android-35\android.jar')) { $AndroidSdk = Join-Path $RepoRoot '.tools\android-sdk' }
}
if (-not $AndroidSdk -or -not (Test-Path (Join-Path $AndroidSdk 'platforms\android-35\android.jar'))) {
    throw "Android SDK 缺少 platforms\android-35：请用 -AndroidSdk 指定（需安装 platforms;android-35 与 build-tools;35.0.0）"
}
if (-not (Test-Path (Join-Path $AndroidSdk 'build-tools\35.0.0\aapt2.exe'))) {
    throw "Android SDK 缺少 build-tools;35.0.0：$AndroidSdk（请用 sdkmanager / Android CLI 安装）"
}

if (-not $GradleExe) {
    $portable = Join-Path $RepoRoot '.tools\gradle-8.14.3\bin\gradle.bat'
    if (Test-Path $portable) { $GradleExe = $portable }
    else {
        $cmd = Get-Command 'gradle.bat' -ErrorAction SilentlyContinue
        if (-not $cmd) { $cmd = Get-Command 'gradle' -ErrorAction SilentlyContinue }
        if ($cmd) { $GradleExe = $cmd.Source }
    }
}
if (-not $GradleExe -or -not (Test-Path $GradleExe)) {
    throw "找不到 Gradle：请用 -GradleExe 指定 gradle.bat，或设置 PATH（已验证版本：Gradle 8.14.3）"
}

if (-not $LogDir) { $LogDir = Join-Path $RepoRoot '.build-logs' }
New-Item -ItemType Directory -Force -Path $LogDir | Out-Null

# 仅影响当前进程，不修改系统/用户级环境变量
$env:JAVA_HOME = (Resolve-Path $JdkHome).Path
$env:ANDROID_HOME = (Resolve-Path $AndroidSdk).Path
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:PATH = "$(Join-Path $env:JAVA_HOME 'bin');$env:PATH"

$taskList = $Task -split '\s+'
$safeTask = ($taskList -join '-') -replace '[^A-Za-z0-9_.-]', '_'
$logFile = Join-Path $LogDir ("gradle-{0}.log" -f $safeTask)

$gradleArgs = @(
    '--project-dir', $RepoRoot,
    '--console=plain',
    '--no-daemon',
    '-Dfile.encoding=UTF-8',
    # gradle.properties 中遗留了 Termux 路径的 aapt2FromMavenOverride，这里清空以回退到 SDK build-tools 自带 aapt2
    '-Pandroid.aapt2FromMavenOverride='
)
if ($Stacktrace) { $gradleArgs += '--stacktrace' }
$gradleArgs += $taskList

Write-Host "[build] repo       = $RepoRoot"
Write-Host "[build] JAVA_HOME  = $env:JAVA_HOME"
Write-Host "[build] ANDROID_HOME = $env:ANDROID_HOME"
Write-Host "[build] gradle     = $GradleExe"
Write-Host "[build] task       = $($taskList -join ' ')"
Write-Host "[build] log        = $logFile"

# [2027-01-01 优化 01] 打包类任务自动尝试构建 Rust 核心库；缺 NDK/cargo 时保留 Kotlin 自动回退，不阻塞构建
$isPackageTask = $taskList | Where-Object { $_ -match '^(assemble|bundle|package)' }
$rustBuilt = $false
if ($isPackageTask -and -not $SkipRust) {
    $rustScript = Join-Path $RepoRoot 'scripts\build-rust.ps1'
    if (Test-Path -LiteralPath $rustScript) {
        Write-Host '[build] 尝试构建 Rust 核心库 libbbfg_core.so ...'
        & pwsh -NoProfile -File $rustScript -RepoRoot $RepoRoot
        $rustExit = $LASTEXITCODE
        if ($rustExit -eq 0) {
            $rustBuilt = $true
            Write-Host '[build] Rust 核心库构建完成，将打包 libbbfg_core.so'
        } elseif ($rustExit -eq 2 -or $rustExit -eq 3) {
            Write-Host "[build] Rust 核心库未构建 (exit=$rustExit)，保留 Kotlin 自动回退实现"
        } else {
            Write-Host "[build] Rust 核心库构建失败 (exit=$rustExit)，停止构建以避免发布缺少核心库的包"
            exit $rustExit
        }
    }
}

Set-Content -Path $logFile -Value '' -Encoding utf8
& $GradleExe @gradleArgs 2>&1 | ForEach-Object {
    $line = [string]$_
    Write-Host $line
    Add-Content -Path $logFile -Value $line -Encoding utf8
}
$code = $LASTEXITCODE
Add-Content -Path $logFile -Value "[exit code] $code" -Encoding utf8
if ($code -ne 0) {
    Write-Host "[build] FAILED exit=$code (see $logFile)"
    exit $code
}

# [2027-01-01 优化 11] 打印产物位置、断言 Rust 库已打入 APK，并归档 Release mapping
Add-Type -AssemblyName System.IO.Compression.FileSystem
foreach ($apk in @(
    (Join-Path $RepoRoot 'app\build\outputs\apk\debug\app-debug.apk'),
    (Join-Path $RepoRoot 'app\build\outputs\apk\release\app-release.apk')
)) {
    if (Test-Path $apk) {
        $item = Get-Item $apk
        Write-Host ("[build] APK: {0} ({1:N2} MB)" -f $item.FullName, ($item.Length / 1MB))
        if ($isPackageTask) {
            $zip = [System.IO.Compression.ZipFile]::OpenRead($apk)
            try {
                $entry = $zip.Entries | Where-Object { $_.FullName -eq 'lib/arm64-v8a/libbbfg_core.so' } | Select-Object -First 1
            } finally {
                $zip.Dispose()
            }
            if ($entry) {
                Write-Host ("[build] APK 校验通过: 包含 lib/arm64-v8a/libbbfg_core.so ({0:N0} bytes)" -f $entry.Length)
            } elseif ($SkipRust -or -not $rustBuilt) {
                Write-Host '[build] WARN: APK 未包含 libbbfg_core.so（Kotlin 回退构建）'
            } else {
                Write-Host '[build] ERROR: APK 缺少 lib/arm64-v8a/libbbfg_core.so，构建产物不完整'
                exit 5
            }
        }
    }
}

$mappingPath = Join-Path $RepoRoot 'app\build\outputs\mapping\release\mapping.txt'
if (($taskList | Where-Object { $_ -match 'assembleRelease|bundleRelease' }) -and (Test-Path -LiteralPath $mappingPath)) {
    $mappingDst = Join-Path $LogDir ("mapping-release-{0}.txt" -f (Get-Date -Format 'yyyyMMdd-HHmmss'))
    Copy-Item -LiteralPath $mappingPath -Destination $mappingDst -Force
    Write-Host "[build] mapping 已归档: $mappingDst"
}
Write-Host "[build] SUCCESS ($Task)"
