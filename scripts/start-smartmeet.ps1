$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
if (!(Test-Path 'config/config.properties')) {
    throw 'Configure config/config.properties first (copy from config/config.properties.example). See README.md.'
}
$javaw = if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME/bin/javaw.exe")) {
    "$env:JAVA_HOME/bin/javaw.exe"
} else {
    (Get-Command javaw.exe).Source
}
if (!(Test-Path 'app/SmartMeet.jar')) {
    & .\mvnw.cmd javafx:run
    exit $LASTEXITCODE
}
New-Item -Force -ItemType Directory logs | Out-Null
$tag = Get-Date -Format 'yyyyMMdd-HHmmss'
$process = Start-Process $javaw -ArgumentList '-Dfile.encoding=UTF-8 -cp "app/SmartMeet.jar;app/lib/*" com.smartmeet.Launcher' -RedirectStandardOutput "logs/$tag.log" -RedirectStandardError "logs/$tag.err" -PassThru
Start-Sleep 3
if ($process.HasExited) { throw "Startup failed. See logs/$tag.err" }
Write-Output "SmartMeet PID $($process.Id)"
