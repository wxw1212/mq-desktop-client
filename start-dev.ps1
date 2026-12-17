$ErrorActionPreference = "Stop"

$RootDir = $PSScriptRoot
$BackendDir = Join-Path $RootDir "backend"
$FrontendDir = Join-Path $RootDir "frontend"
$JarPath = Join-Path $BackendDir "target\mq-desktop-backend-1.0.0.jar"

function Find-Java17Plus {
    $candidates = @(
        (Join-Path $FrontendDir "runtime\jre\bin\java.exe"),
        "D:\jdk\jdk-18.0.2.1\bin\java.exe"
    )
    if ($env:JAVA_HOME) {
        $candidates = @((Join-Path $env:JAVA_HOME "bin\java.exe")) + $candidates
    }
    foreach ($c in $candidates) {
        if ($c -and (Test-Path $c)) {
            $prevPref = $ErrorActionPreference
            $ErrorActionPreference = "Continue"
            $ver = (& cmd /c "`"$c`" -version 2>&1" | Select-Object -First 1) -join ""
            $ErrorActionPreference = $prevPref
            if ($ver -notmatch '"1\.8\.') {
                return $c
            }
        }
    }
    return "java"
}

if (-not (Test-Path $JarPath)) {
    Write-Host "[1/3] 未检测到后端 Jar，正在执行 mvn package..."
    $env:JAVA_HOME = "D:\jdk\jdk-18.0.2.1"
    Push-Location $BackendDir
    mvn package -DskipTests
    Pop-Location
}

$JavaExe = Find-Java17Plus
Write-Host "[1/3] 使用 Java: $JavaExe"

# 检查 18080 端口是否已在运行
$alreadyUp = $false
try {
    $r = Invoke-WebRequest -Uri "http://127.0.0.1:18080/api/health" -UseBasicParsing -TimeoutSec 2
    if ($r.StatusCode -eq 200) { $alreadyUp = $true }
} catch {}

if (-not $alreadyUp) {
    Write-Host "[2/3] 正在启动本地 Java 后端引擎..."
    Start-Process -FilePath $JavaExe -ArgumentList "-Xmx512m", "-jar", $JarPath -WorkingDirectory $BackendDir
    $ready = $false
    for ($i = 0; $i -lt 35; $i++) {
        Start-Sleep -Milliseconds 600
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:18080/api/health" -UseBasicParsing -TimeoutSec 2
            if ($r.StatusCode -eq 200) { $ready = $true; break }
        } catch {}
    }
    if (-not $ready) {
        throw "后端启动超时，请检查弹出窗口的日志输出。"
    }
} else {
    Write-Host "[2/3] 检测到后端引擎已在 127.0.0.1:18080 运行。"
}

Write-Host "[3/3] 正在启动 Electron 桌面端..."
Set-Location $FrontendDir
npm run electron:dev
