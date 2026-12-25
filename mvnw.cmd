@echo off
setlocal EnableDelayedExpansion

where mvn.cmd >nul 2>&1
if %errorlevel%==0 (
    set "MVN_BIN=mvn.cmd"
) else (
    echo [ERROR] Maven (mvn.cmd) not found on PATH. Please install Apache Maven 3.8+.
    exit /b 1
)

set "EXTRA_FLAGS="
for %%A in (%*) do (
    if "%%A"=="-o" set "EXTRA_FLAGS=-llr"
    if "%%A"=="--offline" set "EXTRA_FLAGS=-llr"
)

call "%MVN_BIN%" %EXTRA_FLAGS% %*
exit /b %errorlevel%
