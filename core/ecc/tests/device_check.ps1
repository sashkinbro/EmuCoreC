# Runs a game on a connected device several times and reports what unit tests cannot see: crashes,
# a frozen picture (movies that never end, a lost flip), the frame rate and fatal log lines.
#
#   core\ecc\tests\device_check.ps1 -Device RG556 -TitleId BLUS30014 -Game /storage/emulated/0/game.iso
#
# -Taps presses the screen on the way into the game: "x,y x,y ..." once per -TapEvery seconds, in turn.
# -MaxLongFrames is the share of frames, in percent, that may stay on the screen for more than 60 ms.
# The exit code is the number of runs that failed. Nothing is installed and no user data is touched.
param(
    [Parameter(Mandatory = $true)][string]$Device,
    [Parameter(Mandatory = $true)][string]$TitleId,
    [Parameter(Mandatory = $true)][string]$Game,
    [int]$Runs = 4,
    [int]$Seconds = 60,
    [string]$Taps = '',
    [int]$TapEvery = 3,
    [int]$TapFrom = 15,
    [double]$MinFps = 5,
    [double]$MaxLongFrames = 100,
    [string]$Screenshots = ''
)

$package = 'com.sbro.emucorec'
$log = "/sdcard/Android/data/$package/files/ps3/cache/emucorec.log"

$adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
if (-not $adb) { $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" }

$serial = & $adb devices | Where-Object { $_ -match "\tdevice$" -and $_ -like "*$Device*" } | Select-Object -First 1
if (-not $serial) { Write-Host "No connected device matches '$Device'"; exit 255 }
$serial = ($serial -split "\t")[0]

function Invoke-Device([string]$Command) { & $adb -s $serial shell $Command }

# The game is on the screen: never press anything on top of another app
function Test-Foreground { [bool](Invoke-Device 'dumpsys window | grep mCurrentFocus' | Where-Object { $_ -like "*$package/*ps3.Emulator*" }) }

# Frames the game surface presents while SurfaceFlinger counts for some seconds
function Measure-Frames([int]$For) {
    Invoke-Device 'dumpsys SurfaceFlinger --timestats -clear -enable' | Out-Null
    $watch = [Diagnostics.Stopwatch]::StartNew()
    Start-Sleep -Seconds $For
    $dump = Invoke-Device 'dumpsys SurfaceFlinger --timestats -dump'
    $elapsed = $watch.Elapsed.TotalSeconds
    Invoke-Device 'dumpsys SurfaceFlinger --timestats -disable' | Out-Null

    $ours = $false
    $frames = 0
    $long = 0
    $histogram = $false
    foreach ($line in $dump) {
        if ($line -match '^\s*layerName = (.*)') { $ours = $Matches[1] -like "*SurfaceView*$package*" }
        elseif ($ours -and $line -match '^\s*totalFrames = (\d+)') { $frames += [int]$Matches[1] }
        elseif ($line -match 'histogram is as below') { $histogram = $line -like '*present2present *' }
        elseif ($ours -and $histogram) {
            foreach ($m in [regex]::Matches($line, '(\d+)ms=(\d+)')) {
                if ([int]$m.Groups[1].Value -gt 60) { $long += [int]$m.Groups[2].Value }
            }
            $histogram = $false
        }
    }
    return @{ Fps = $frames / $elapsed; Long = 100.0 * $long / [Math]::Max($frames, 1) }
}

$failed = 0
$tapList = @($Taps -split '\s+' | Where-Object { $_ })

for ($run = 1; $run -le $Runs; $run++) {
    Invoke-Device "am force-stop $package" | Out-Null
    Invoke-Device "am start -n $package/$package.core.ps3.Emulator -a $package.action.LAUNCH --es titleId $TitleId --es gamePath '$Game'" | Out-Null

    $watch = [Diagnostics.Stopwatch]::StartNew()
    $tap = 0
    while ($watch.Elapsed.TotalSeconds -lt $Seconds) {
        if ($watch.Elapsed.TotalSeconds -ge 10 -and -not (Test-Foreground)) { break }
        if ($tapList.Count -and $watch.Elapsed.TotalSeconds -ge $TapFrom) {
            $x, $y = $tapList[$tap++ % $tapList.Count] -split ','
            Invoke-Device "input swipe $x $y $x $y 120" | Out-Null
        }
        Start-Sleep -Seconds $TapEvery
    }

    $problems = @()
    if (-not (Invoke-Device "pidof $package")) { $problems += 'the process is gone' }

    $fps = 0
    $long = 0
    if (-not (Test-Foreground)) { $problems += 'the game is not on the screen' }
    else {
        $measured = Measure-Frames 6
        $fps = $measured.Fps
        $long = $measured.Long
    }

    if ($problems.Count) { }
    elseif ($fps -eq 0) { $problems += 'the picture is frozen' }
    elseif ($fps -lt $MinFps) { $problems += "below $MinFps fps" }
    elseif ($long -gt $MaxLongFrames) { $problems += "more than $MaxLongFrames% long frames" }

    $fatal = @(Invoke-Device "grep -a '^.\{0,2\}F ' $log | head -3")
    if ($fatal.Count) { $problems += "fatal: $($fatal[0])" }

    if ($Screenshots) {
        Invoke-Device "screencap -p /data/local/tmp/ecc_check.png" | Out-Null
        & $adb -s $serial pull /data/local/tmp/ecc_check.png "$Screenshots\run$run.png" | Out-Null
        Invoke-Device "rm /data/local/tmp/ecc_check.png" | Out-Null
    }

    if ($problems.Count) { $failed++ }
    $verdict = if ($problems.Count) { 'FAIL: ' + ($problems -join '; ') } else { 'ok' }
    Write-Host ("run {0}: {1:N1} fps, {2:N1}% long frames, {3}" -f $run, $fps, $long, $verdict)
}

Invoke-Device "am force-stop $package" | Out-Null
Write-Host "$($Runs - $failed) of $Runs runs passed"
exit $failed
