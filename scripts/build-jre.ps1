$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $PSScriptRoot
$TargetJre = Join-Path $RootDir "frontend\runtime\jre"

$Modules = "java.base,java.compiler,java.desktop,java.instrument,java.logging,java.management,java.naming,java.net.http,java.rmi,java.scripting,java.security.jgss,java.security.sasl,java.sql,java.xml,jdk.crypto.ec,jdk.management,jdk.unsupported"

function Find-Jlink {
    $candidates = @()
    if ($env:JAVA_HOME) {
        $candidates += (Join-Path $env:JAVA_HOME "bin\jlink.exe")
    }
    $candidates += "D:\jdk\jdk-18.0.2.1\bin\jlink.exe"
    $cmd = Get-Command jlink -ErrorAction SilentlyContinue
    if ($cmd) { $candidates += $cmd.Source }

    foreach ($c in $candidates) {
        if ($c -and (Test-Path $c)) {
            $javaExe = Join-Path (Split-Path -Parent $c) "java.exe"
            $prevPref = $ErrorActionPreference
            $ErrorActionPreference = "Continue"
            $verLine = (& cmd /c "`"$javaExe`" -version 2>&1" | Select-Object -First 1) -join ""
            $ErrorActionPreference = $prevPref
            if ($verLine -notmatch '"1\.8\.') {
                return $c
            }
        }
    }
    throw "未找到 JDK 17+ 的 jlink.exe，请设置 JAVA_HOME 指向 JDK 17 或更高版本。"
}

$Jlink = Find-Jlink
Write-Host "[build-jre] Using jlink: $Jlink"

if (Test-Path $TargetJre) {
    Remove-Item -Recurse -Force $TargetJre
}
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $TargetJre) | Out-Null

& $Jlink `
    --add-modules $Modules `
    --strip-debug `
    --no-man-pages `
    --no-header-files `
    --compress=2 `
    --output $TargetJre

if ($LASTEXITCODE -ne 0) {
    throw "jlink 执行失败 (exit code $LASTEXITCODE)"
}

$SizeMB = [math]::Round(((Get-ChildItem -Recurse $TargetJre | Measure-Object -Property Length -Sum).Sum / 1MB), 2)
Write-Host "[build-jre] 精简 JRE 生成完成: $TargetJre ($SizeMB MB)"
