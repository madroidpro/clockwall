@echo off
setlocal

net session >nul 2>&1
if errorlevel 1 (
  echo Right-click undo-lock-down.bat and choose "Run as administrator".
  pause
  exit /b
)

echo Allowing incoming connections that the firewall rules permit...
netsh advfirewall set allprofiles firewallpolicy blockinbound,allowoutbound >nul

echo Turning file sharing back on...
sc config lanmanserver start= auto >nul
net start lanmanserver >nul 2>&1

echo.
echo Done. SMB 1 and Remote Assistance stay off; turn them on in Windows settings only if you really need them.
pause
