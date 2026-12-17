$ErrorActionPreference = "Stop"

$RootDir = $PSScriptRoot
$BackendDir = Join-Path $RootDir "backend"
$FrontendDir = Join-Path $RootDir "frontend"

if (-not $env:JAVA_HOME -or -not (Test-Path (Join-Path $env:JAVA_HOME "bin\jlink.exe"))) {
    if (Test-Path "D:\jdk\jdk-18.0.2.1\bin\jlink.exe") {
        $env:JAVA_HOME = "D:\jdk\jdk-18.0.2.1"
    }
}

Write-Host "=== [1/3] 构建后端 Jar ==="
Push-Location $BackendDir
mvn package -DskipTests
if ($LASTEXITCODE -ne 0) { throw "后端构建失败" }
Pop-Location

Write-Host "=== [2/3] 生成内置精简 JRE ==="
& (Join-Path $RootDir "scripts\build-jre.ps1")

Write-Host "=== [3/3] 打包 Electron 桌面安装包 ==="
Push-Location $FrontendDir
npm run dist
if ($LASTEXITCODE -ne 0) { throw "Electron 打包失败" }
Pop-Location

Write-Host "=== 打包完成！安装包位于: $FrontendDir\release ==="
