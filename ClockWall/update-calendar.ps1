# Updates the data files for the clock page: calendar.js, weather.js, air.js and battery.js.
# The scheduled task runs this every 5 minutes. The battery is read every run;
# the calendar and weather are downloaded when they are 14+ minutes old and the
# air quality when it is 55+ minutes old,
# or straight away when run with -Force (the Update now button does that).
# Written to work in PowerShell's restricted (ConstrainedLanguage) mode.
# The scheduled task runs it from C:\ClockWall and it writes the data files there;
# -DataDir writes them to another folder instead (handy for testing).
param([switch]$Force, [string]$DataDir)

$dir = $PSScriptRoot
if ($DataDir) { $dir = $DataDir }
# Heartbeat, so the installer and Settings can tell the task really runs
try { Set-Content -Path (Join-Path $dir 'last-run.txt') -Value ((Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + '  ' + $env:USERNAME) } catch {}
$log     = Join-Path $dir 'update-log.txt'
$tmp     = Join-Path $dir 'download.tmp'
$stamp   = Get-Date -Format 'yyyy-MM-dd HH:mm:ss'
$results = @()
$script:err = ''

function Get-Text($u) {
  $script:err = ''
  $t = $null
  try {
    Invoke-WebRequest -Uri $u -OutFile $tmp -UseBasicParsing -TimeoutSec 60
    $t = Get-Content $tmp -Raw -Encoding UTF8
  } catch {
    $script:err = '' + $_.Exception.Message
  }
  if (-not $t) {
    try {
      & certutil -urlcache -split -f $u $tmp | Out-Null
      & certutil -urlcache $u delete | Out-Null
      if (Test-Path $tmp) { $t = Get-Content $tmp -Raw -Encoding UTF8 }
    } catch {}
  }
  Remove-Item $tmp -ErrorAction SilentlyContinue
  return $t
}

function Save-Js($name, $content) {
  $out = Join-Path $dir $name
  Set-Content -Path ($out + '.tmp') -Value $content -Encoding UTF8
  Move-Item -Path ($out + '.tmp') -Destination $out -Force
}

function Is-Due($name, $minutes) {
  $f = Join-Path $dir $name
  if ($Force -or -not (Test-Path $f)) { return $true }
  return (((Get-Date) - (Get-Item $f).LastWriteTime).TotalMinutes -ge $minutes)
}

# ---------- Battery (every run) ----------
$percent = $null; $online = $null; $charging = $null
$runMin = $null
try {
  $wb = Get-CimInstance -ClassName Win32_Battery -ErrorAction Stop | Select-Object -First 1
  if ($wb) {
    $percent = $wb.EstimatedChargeRemaining
    # 2 = on AC power; 3 = full; 6-9 = charging
    $online = ($wb.BatteryStatus -eq 2 -or $wb.BatteryStatus -eq 3 -or ($wb.BatteryStatus -ge 6 -and $wb.BatteryStatus -le 9))
    $charging = ($wb.BatteryStatus -ge 6 -and $wb.BatteryStatus -le 9)
    # Windows' estimate of minutes left on battery; 71582788 means it doesn't know (or is on AC)
    $run = $wb.EstimatedRunTime
    if ($run -ne $null -and $run -gt 0 -and $run -lt 71582788) { $runMin = [int]$run }
  }
} catch {}
try {
  $bs = Get-CimInstance -Namespace root/wmi -ClassName BatteryStatus -ErrorAction Stop | Select-Object -First 1
  if ($bs) {
    $online = [bool]$bs.PowerOnline
    $charging = [bool]$bs.Charging
  }
} catch {}
if ($percent -ne $null) {
  $on = 'false'; if ($online) { $on = 'true' }
  $ch = 'false'; if ($charging) { $ch = 'true' }
  $left = ''; if (-not $online -and $runMin -ne $null) { $left = ',"minutesLeft":' + $runMin }
  Save-Js 'battery.js' ('var BATTERY = {"percent":' + $percent + ',"online":' + $on + ',"charging":' + $ch + $left + ',"updated":"' + $stamp + '"};' + "`r`n")
}

# ---------- Calendar ----------
# calendar-url.txt: a line with just an address is the family calendar. For a colour per person, one line
# each, "Alex: https://..." or "Alex (teal): https://...", up to 6. Lines starting with # are ignored.
# Each calendar is kept as calendar-family.ics / calendar-person-<name>.ics, so a failed download keeps
# that calendar's last good copy while the others update.
function Js-Text($t) {
  return ($t -replace '\\', '\\' -replace '"', '\"' -replace "`r", '' -replace "`n", '\n' -replace '\u2028', '\u2028' -replace '\u2029', '\u2029')
}
function Get-Calendar($url, $cacheName, $label) {
  $cache = Join-Path $dir $cacheName
  $text = Get-Text $url
  if ($text -and $text.TrimStart().StartsWith('BEGIN:VCALENDAR')) {
    Set-Content -Path $cache -Value $text -Encoding UTF8
    $script:calNotes += ($label + ': ' + (($text -split 'BEGIN:VEVENT').Count - 1) + ' events')
    return $text
  }
  $script:calNotes += ($label + ': download failed, kept the previous copy. ' + $script:err.Replace($url, '<address>'))
  $script:calFailed = $true
  if (Test-Path $cache) { return (Get-Content $cache -Raw -Encoding UTF8) }
  return $null
}

if (Is-Due 'calendar.js' 14) {
  $urlFile = Join-Path $dir 'calendar-url.txt'
  $famUrl = ''
  $people = @()
  if (Test-Path $urlFile) {
    foreach ($ln in (Get-Content $urlFile)) {
      $l = ('' + $ln).Trim()
      if (-not $l -or $l.StartsWith('#')) { continue }
      if ($l.StartsWith('http')) { if (-not $famUrl) { $famUrl = $l }; continue }
      if ($l -match '^([^:(]+?)\s*(\(\s*([A-Za-z]+)\s*\))?\s*:\s*(https?://\S+)$') {
        if ($people.Count -lt 6) { $people += @{ name = $matches[1].Trim(); color = ('' + $matches[3]).ToLower(); url = $matches[4] } }
      }
    }
  }
  if (-not $famUrl -and $people.Count -eq 0) {
    $results += 'Calendar: paste your secret iCal address into calendar-url.txt.'
  } else {
    $script:calNotes = @()
    $script:calFailed = $false
    $got = 0
    $out = 'var CAL_UPDATED = "' + $stamp + '";' + "`r`n"
    if ($famUrl) {
      $t = Get-Calendar $famUrl 'calendar-family.ics' 'Family'
      if ($t) { $out += 'var CAL_ICS = "' + (Js-Text $t) + '";' + "`r`n"; $got++ }
    }
    if ($people.Count -gt 0) {
      $list = @()
      foreach ($p in $people) {
        $safe = ($p.name -replace '[^A-Za-z0-9]', '')
        if (-not $safe) { $safe = 'x' }
        $t = Get-Calendar $p.url ('calendar-person-' + $safe + '.ics') $p.name
        $ics = 'null'
        if ($t) { $ics = '"' + (Js-Text $t) + '"'; $got++ }
        $list += ('{"name":"' + (Js-Text $p.name) + '","color":"' + $p.color + '","ics":' + $ics + '}')
      }
      $out += 'var CAL_PEOPLE = [' + ($list -join ',') + '];' + "`r`n"
    }
    if ($got -gt 0) { Save-Js 'calendar.js' $out }
    if ($script:calFailed) { $results += ('Calendar: ' + ($script:calNotes -join '; ') + '.') }
    else { $results += ('Calendar: updated. ' + ($script:calNotes -join '; ') + '.') }
  }
}

# ---------- Location, shared by weather and air quality ----------
$locFile = Join-Path $dir 'weather-location.txt'
$lat = ''; $lon = ''; $place = ''
$locOk = $false
if ((Is-Due 'weather.js' 14) -or (Is-Due 'air.js' 55)) {
  if (Test-Path $locFile) {
    foreach ($line in (Get-Content $locFile)) {
      $l = $line.Trim()
      if ($l -eq '' -or $l.StartsWith('#')) { continue }
      $parts = $l.Split(',')
      if ($parts.Count -ge 2) {
        $lat = $parts[0].Trim(); $lon = $parts[1].Trim()
        if ($parts.Count -ge 3) { $place = $parts[2].Trim() -replace '["\\]', '' }
      }
      break
    }
  }
  $locOk = ($lat -match '^-?\d+(\.\d+)?$' -and $lon -match '^-?\d+(\.\d+)?$')
  if (-not $locOk) { $results += 'Weather: put "latitude, longitude, name" in weather-location.txt.' }
}

# ---------- Weather, with hourly rain chances for the rain alert ----------
if ($locOk -and (Is-Due 'weather.js' 14)) {
  if ($true) {
    $wurl = 'https://api.open-meteo.com/v1/forecast?latitude=' + $lat + '&longitude=' + $lon +
      '&current=temperature_2m,weather_code,is_day' +
      '&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset' +
      '&hourly=precipitation_probability,precipitation' +
      '&timezone=auto&forecast_days=7'
    $json = Get-Text $wurl
    if (-not $json -or -not $json.TrimStart().StartsWith('{') -or $json.IndexOf('"daily"') -lt 0) {
      $results += ('Weather: download failed, kept the previous one. ' + $script:err)
    } else {
      Save-Js 'weather.js' ('var WEATHER_UPDATED = "' + $stamp + '";' + "`r`n" + 'var WEATHER_PLACE = "' + $place + '";' + "`r`n" + 'var WEATHER = ' + $json.Trim() + ';' + "`r`n")
      $results += ('Weather: updated for ' + $place + '.')
    }
  }
}

# ---------- Air quality: hourly PM2.5 and PM10, yesterday and today ----------
if ($locOk -and (Is-Due 'air.js' 55)) {
  $aurl = 'https://air-quality-api.open-meteo.com/v1/air-quality?latitude=' + $lat + '&longitude=' + $lon +
    '&hourly=pm2_5,pm10&past_days=1&forecast_days=1&timezone=auto'
  $air = Get-Text $aurl
  if (-not $air -or -not $air.TrimStart().StartsWith('{') -or $air.IndexOf('"hourly"') -lt 0) {
    $results += ('Air quality: download failed, kept the previous one. ' + $script:err)
  } else {
    Save-Js 'air.js' ('var AIR_UPDATED = "' + $stamp + '";' + "`r`n" + 'var AIR = ' + $air.Trim() + ';' + "`r`n")
    $results += 'Air quality: updated.'
  }
}

# The log keeps the last calendar and weather result; battery-only runs leave it alone
if ($results.Count -gt 0) {
  $lines = @((Get-Date -Format 'yyyy-MM-dd HH:mm')) + $results
  if ($percent -ne $null) { $lines += ('Battery: ' + $percent + '%, ' + $(if ($online) { 'plugged in' } else { 'on battery' }) + '.') }
  Set-Content -Path $log -Value $lines
}
