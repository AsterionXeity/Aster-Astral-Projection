# Opens (or with -Off closes) a debug port on a test instance, so VS Code can attach to the running game.
# Prism keeps instance settings in memory and writes them back on launch, so this waits for Prism to close,
# edits instance.cfg, then starts Prism again and launches the instance (skip that with -NoLaunch).
param(
    [string] $Name = 'Astral Test 1.21.1',
    [int] $Port = 5005,
    [switch] $Off,
    [switch] $NoLaunch
)
$root = Join-Path $env:APPDATA 'PrismLauncher\instances'
$cfg = Join-Path $root "$Name\instance.cfg"
if (-not (Test-Path $cfg)) { throw "No instance.cfg at $cfg" }

if (Get-Process prismlauncher -ErrorAction SilentlyContinue) {
    Write-Host 'Close Prism Launcher (File > Exit, or close its window) to apply the debug setting...'
    while (Get-Process prismlauncher -ErrorAction SilentlyContinue) { Start-Sleep -Seconds 1 }
    Start-Sleep -Seconds 1
}

$jdwp = "-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:$Port"
$lines = [System.Collections.Generic.List[string]](Get-Content $cfg)
$lines.RemoveAll([Predicate[string]] { param($l) $l -like 'JvmArgs=*' }) | Out-Null
$i = $lines.FindIndex([Predicate[string]] { param($l) $l -like 'OverrideJavaArgs=*' })
if ($i -lt 0) {
    $i = $lines.IndexOf('[General]')
    $lines.Insert($i + 1, 'OverrideJavaArgs=false')
    $i++
}
if ($Off) {
    $lines[$i] = 'OverrideJavaArgs=false'
    Write-Host "Debug port closed on '$Name'."
} else {
    $lines[$i] = 'OverrideJavaArgs=true'
    # quoted: Prism reads this file as Qt settings, where an unquoted comma would split the value into a list
    $lines.Insert($i + 1, "JvmArgs=`"$jdwp`"")
    Write-Host "Debug port $Port opened on '$Name' (localhost only)."
}
[IO.File]::WriteAllLines($cfg, $lines, (New-Object Text.UTF8Encoding $false))

if (-not $NoLaunch) {
    Start-Process (Join-Path $env:LOCALAPPDATA 'Programs\PrismLauncher\prismlauncher.exe') -ArgumentList '-l', "`"$Name`""
    Write-Host "Launching '$Name'..."
}
