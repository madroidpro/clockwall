@echo off
setlocal
cd /d "%~dp0"
set "LOG=%~dp0lock-down-log.txt"
> "%LOG%" echo ClockWall lock-down, %date% %time%
ver >> "%LOG%"

net session >nul 2>&1
if errorlevel 1 (
  echo Right-click lock-down.bat and choose "Run as administrator".
  >> "%LOG%" echo Not running as administrator.
  pause
  exit /b
)

echo This closes the tablet to incoming connections. The clock keeps working.
echo It also stops sharing folders from this tablet, so copy files with a USB drive.
echo.
set "FAILS=0"

echo [1/5] Firewall on, all incoming connections blocked...
netsh advfirewall set allprofiles state on >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Firewall on"
netsh advfirewall set allprofiles firewallpolicy blockinboundalways,allowoutbound >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Block all incoming"

echo [2/5] Turning off file sharing...
net stop lanmanserver /y >> "%LOG%" 2>&1
sc config lanmanserver start= disabled >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Disable file sharing service"

echo [3/5] Removing the old SMB 1 protocol...
dism /online /disable-feature /featurename:SMB1Protocol /norestart >> "%LOG%" 2>&1
set "EC=%errorlevel%"
rem 3010 means it worked and needs a restart
if "%EC%"=="3010" set "EC=0"
call :result "Remove SMB 1"

echo [4/5] Turning off Remote Assistance...
reg add "HKLM\SYSTEM\CurrentControlSet\Control\Remote Assistance" /v fAllowToGetHelp /t REG_DWORD /d 0 /f >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Turn off Remote Assistance"

echo [5/5] Setting networks to Public...
powershell -NoProfile -ExecutionPolicy Bypass -Command "Get-NetConnectionProfile | Set-NetConnectionProfile -NetworkCategory Public" >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Networks set to Public"

echo.
echo ---------------- Check ----------------
netsh advfirewall show allprofiles firewallpolicy | findstr /i "Policy"
sc query lanmanserver | findstr /i "STATE"
dism /online /get-featureinfo /featurename:SMB1Protocol 2>nul | findstr /i "State"
powershell -NoProfile -ExecutionPolicy Bypass -Command "Get-NetConnectionProfile | ForEach-Object { $_.Name + ': ' + $_.NetworkCategory }" 2>nul
echo ---------------------------------------
echo.
if "%FAILS%"=="0" (
  echo All steps worked. Restart the tablet to finish removing SMB 1.
) else (
  echo %FAILS% step^(s^) failed. Open lock-down-log.txt in this folder to see why, and share what it says.
)
echo To undo, run undo-lock-down.bat as administrator.
>> "%LOG%" echo Finished with %FAILS% failed step^(s^).
pause
exit /b

:result
if "%EC%"=="0" (
  echo       ok
  >> "%LOG%" echo OK: %~1
) else (
  echo       FAILED, code %EC%
  >> "%LOG%" echo FAILED, code %EC%: %~1
  set /a FAILS+=1
)
exit /b
