param(
    [switch]$Rebuild,
    [int]$Port = 18080,
    [string]$AuthToken = ""
)

$ErrorActionPreference = "Stop"
$RootDir = $PSScriptRoot
$JarPath = Join-Path $RootDir "backend\target\mq-desktop-backend-1.0.0.jar"

function Find-Java17Plus {
    $candidates = @(
        (Join-Path $RootDir "frontend\runtime\jre\bin\java.exe"),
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

if ($Rebuild -or -not (Test-Path $JarPath)) {
    & (Join-Path $RootDir "scripts\build-web.ps1")
}

$JavaExe = Find-Java17Plus
$env:MQ_CLIENT_HOST = "0.0.0.0"
$env:MQ_CLIENT_PORT = "$Port"
if ($AuthToken) {
    $env:MQ_CLIENT_AUTH_TOKEN = $AuthToken
}

Write-Host "正在启动 MQ Client Web 服务: http://127.0.0.1:$Port (按 Ctrl+C 停止)"
Start-Job -ScriptBlock {
    param($p)
    for ($i = 0; $i -lt 30; $i++) {
        Start-Sleep -Milliseconds 600
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:$p/api/health" -UseBasicParsing -TimeoutSec 2
            if ($r.StatusCode -eq 200) {
                Start-Process "http://127.0.0.1:$p"
                break
            }
        } catch {}
    }
} -ArgumentList $Port | Out-Null

& $JavaExe -Xmx512m -jar $JarPath
