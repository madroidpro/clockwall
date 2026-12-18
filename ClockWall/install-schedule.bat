@echo off
setlocal
cd /d "%~dp0"
set "LOG=%~dp0install-log.txt"
> "%LOG%" echo ClockWall install, %date% %time%
ver >> "%LOG%"

net session >nul 2>&1
if errorlevel 1 (
  echo Right-click install-schedule.bat and choose "Run as administrator".
  >> "%LOG%" echo Not running as administrator.
  pause
  exit /b
)

if /i not "%~d0"=="C:" (
  echo This folder is on drive %~d0. Copy the ClockWall folder to C:\ first,
  echo so it is C:\ClockWall, and run install-schedule.bat from there.
  >> "%LOG%" echo Stopped: run from drive %~d0 instead of C.
  pause
  exit /b
)

rem Data folder without its trailing backslash
set "DATA=%~dp0"
set "DATA=%DATA:~0,-1%"
set "SCRIPT=%DATA%\update-calendar.ps1"
set "PROG=%ProgramFiles%\ClockWall"
set "FAILS=0"
>> "%LOG%" echo Folder: %DATA%
>> "%LOG%" echo User: %USERDOMAIN%\%USERNAME%

rem Leftovers that macOS adds when copying to a USB drive
del /q "%DATA%\._*" >nul 2>&1

echo [1/6] Removing the old copy in Program Files, if there is one...
if not exist "%PROG%" goto noprog
takeown /f "%PROG%" /a /r /d y >> "%LOG%" 2>&1
icacls "%PROG%" /reset /t /c >> "%LOG%" 2>&1
attrib -r -h -s "%PROG%\*" >nul 2>&1
rmdir /s /q "%PROG%" >> "%LOG%" 2>&1
set "EC=0"
if exist "%PROG%" set "EC=1"
call :result "Remove %PROG%"
goto progdone
:noprog
echo       nothing to remove
:progdone

echo [2/6] Creating the background update task, running as SYSTEM...
schtasks /Create /TN "ClockWall Calendar" /SC MINUTE /MO 5 /RU SYSTEM /RL HIGHEST /F /TR "powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File \"%SCRIPT%\"" >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Create task as SYSTEM"
if not "%EC%"=="0" goto stopped

echo [3/6] Checking that the task really runs, this can take up to 90 seconds on this tablet...
set "TASKUSER=SYSTEM"
call :testrun
set "EC=1"
if "%RAN%"=="1" set "EC=0"
call :result "Task ran as SYSTEM"
if "%RAN%"=="1" goto ranok
>> "%LOG%" echo Task details:
schtasks /Query /TN "ClockWall Calendar" /V /FO LIST 2>&1 | findstr /i /c:"Last Result" /c:"Run As User" /c:"Task To Run" >> "%LOG%"
>> "%LOG%" echo Running the script directly to see PowerShell's message:
powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT%" -Force >> "%LOG%" 2>&1
>> "%LOG%" echo PowerShell exit code: %errorlevel%

echo       Switching to your own account, which works when the script is started directly...
>> "%LOG%" echo Falling back to a task that runs as %USERDOMAIN%\%USERNAME% while signed in.
schtasks /Create /TN "ClockWall Calendar" /SC MINUTE /MO 15 /RU "%USERDOMAIN%\%USERNAME%" /IT /F /TR "powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File \"%SCRIPT%\"" >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Create task as %USERNAME%"
if not "%EC%"=="0" goto ranok
set "TASKUSER=%USERNAME%"
call :testrun
set "EC=1"
if "%RAN%"=="1" set "EC=0"
call :result "Task ran as %USERNAME%"
rem The SYSTEM attempt doesn't count as a failure once this works
if "%RAN%"=="1" set /a FAILS-=1
:ranok

echo [4/6] Letting the task run on battery too...
powershell -NoProfile -ExecutionPolicy Bypass -Command "$s = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -ExecutionTimeLimit (New-TimeSpan -Minutes 10); Set-ScheduledTask -TaskName 'ClockWall Calendar' -Settings $s | Out-Null" >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Run on battery"

echo [5/6] Setting up the Update now button...
reg add "HKCU\Software\Classes\clockwall" /ve /d "URL:ClockWall" /f >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Register clockwall link"
reg add "HKCU\Software\Classes\clockwall" /v "URL Protocol" /d "" /f >> "%LOG%" 2>&1
reg add "HKCU\Software\Classes\clockwall\shell\open\command" /ve /d "powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File \"%SCRIPT%\" -Force" /f >> "%LOG%" 2>&1
set "EC=%errorlevel%" & call :result "Register clockwall link command"

echo [6/6] Adding the clock to startup...
set "P=%~dp0"
set "P=%P:\=/%"
> "%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup\Clock wall.url" (
  echo [InternetShortcut]
  echo URL=file:///%P%clock-wall.html
)
set "EC=%errorlevel%" & call :result "Startup shortcut"

echo.
echo Waiting a few seconds for the first update to finish...
timeout /t 15 /nobreak >nul
if exist update-log.txt type update-log.txt
echo.
if "%FAILS%"=="0" (
  echo All steps worked. The update task runs as %TASKUSER%.
) else (
  echo %FAILS% step^(s^) failed. Open install-log.txt in this folder to see why, and share what it says.
)
>> "%LOG%" echo Finished with %FAILS% failed step^(s^). Task account: %TASKUSER%.
pause
exit /b

:stopped
echo.
echo Setup stopped because a required step failed.
echo Open install-log.txt in this folder to see why, and share what it says.
>> "%LOG%" echo Stopped after a required step failed.
pause
exit /b

:testrun
set "RAN=0"
schtasks /End /TN "ClockWall Calendar" >nul 2>&1
del "%DATA%\last-run.txt" >nul 2>&1
schtasks /Run /TN "ClockWall Calendar" >> "%LOG%" 2>&1
for /l %%i in (1,1,45) do (
  if exist "%DATA%\last-run.txt" set "RAN=1"
  if not exist "%DATA%\last-run.txt" timeout /t 2 /nobreak >nul
)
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
