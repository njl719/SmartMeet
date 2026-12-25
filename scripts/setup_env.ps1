<#
.SYNOPSIS
    SmartMeet local environment preflight & dependency setup helper.
.DESCRIPTION
    Checks JDK 11+, MySQL 8.0, FFmpeg availability, and Python faster-whisper package.
    Pass -InstallMissing to attempt winget / pip installation for ffmpeg and faster-whisper.
#>
param(
    [switch]$InstallMissing
)

Write-Host "=== SmartMeet Environment Check ===" -ForegroundColor Cyan

# 1. Java
if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\javac.exe")) {
    Write-Host "[OK] JDK found via JAVA_HOME: $env:JAVA_HOME" -ForegroundColor Green
} else {
    Write-Host "[INFO] Checking java on PATH..." -ForegroundColor Yellow
    java -version
}

# 2. MySQL80 Service
$mysqlSvc = Get-Service -Name "MySQL80" -ErrorAction SilentlyContinue
if ($mysqlSvc) {
    Write-Host "[INFO] MySQL80 service status: $($mysqlSvc.Status)" -ForegroundColor Cyan
    if ($mysqlSvc.Status -ne "Running" -and $InstallMissing) {
        Start-Service -Name "MySQL80" -ErrorAction SilentlyContinue
    }
} else {
    Write-Host "[INFO] Ensure MySQL 8.0 is installed and running." -ForegroundColor Yellow
}

# 3. FFmpeg
$ffmpeg = Get-Command ffmpeg -ErrorAction SilentlyContinue
if ($ffmpeg) {
    Write-Host "[OK] FFmpeg found: $($ffmpeg.Source)" -ForegroundColor Green
} else {
    Write-Host "[MISSING] FFmpeg is not on PATH." -ForegroundColor Red
    if ($InstallMissing) {
        winget install Gyan.FFmpeg --accept-package-agreements --accept-source-agreements
    } else {
        Write-Host "  Tip: Run 'winget install Gyan.FFmpeg' or set ffmpeg.path in config/config.properties."
    }
}

# 4. Python faster-whisper
$whisperCheck = python -c "import importlib.util; print('OK' if importlib.util.find_spec('faster_whisper') or importlib.util.find_spec('whisper') else 'MISSING')" 2>&1
if ($whisperCheck -eq "OK") {
    Write-Host "[OK] Python Whisper package is installed." -ForegroundColor Green
} else {
    Write-Host "[MISSING] Neither faster-whisper nor openai-whisper is installed in Python." -ForegroundColor Red
    if ($InstallMissing) {
        python -m pip install faster-whisper
    } else {
        Write-Host "  Tip: Run 'python -m pip install faster-whisper' to enable offline transcription."
    }
}
