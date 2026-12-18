$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $PSScriptRoot
$FrontendDir = Join-Path $RootDir "frontend"
$BackendDir = Join-Path $RootDir "backend"
$StaticDir = Join-Path $BackendDir "src\main\resources\static"

$needJdk17 = $true
if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $ver = (& cmd /c "`"$env:JAVA_HOME\bin\java.exe`" -version 2>&1" | Select-Object -First 1) -join ""
    $ErrorActionPreference = $prevPref
    if ($ver -notmatch '"1\.8\.') { $needJdk17 = $false }
}
if ($needJdk17 -and (Test-Path "D:\jdk\jdk-18.0.2.1\bin\javac.exe")) {
    $env:JAVA_HOME = "D:\jdk\jdk-18.0.2.1"
}

Write-Host "=== [1/3] 构建前端 Web 静态资源 ==="
Push-Location $FrontendDir
npm run build:web
if ($LASTEXITCODE -ne 0) { throw "前端 Web 构建失败" }
Pop-Location

Write-Host "=== [2/3] 嵌入静态资源至 Spring Boot ==="
if (Test-Path $StaticDir) {
    Remove-Item -Recurse -Force $StaticDir
}
New-Item -ItemType Directory -Force -Path $StaticDir | Out-Null
Copy-Item -Recurse -Force (Join-Path $FrontendDir "dist\*") $StaticDir

Write-Host "=== [3/3] 打包一体化 Web 可执行 Jar ==="
Push-Location $BackendDir
mvn -B package -DskipTests
if ($LASTEXITCODE -ne 0) { throw "后端打包失败" }
Pop-Location

Write-Host "=== Web 版构建完成: $BackendDir\target\mq-desktop-backend-1.0.0.jar ==="
