# Launches a Prism instance with a debug port open and returns once the game is listening on it,
# so VS Code can attach right after (it runs as the preLaunchTask of the "Debug ..." configs in launch.json).
#   1. If the game is already running with the port open, it just returns.
#   2. Otherwise it copies the newest jar from dist into the instance's mods folder (skip with -NoJarSwap).
#   3. If the instance's JVM args don't open the port yet, enable-debug.ps1 adds them (that needs Prism closed;
#      it asks you to close it), otherwise the instance is launched straight away.
#   4. Waits until the game's JVM listens on the port.
# Usage: & E:\Projects\AsterianAstral\tools\launch-debug.ps1 -Name "Welloak is modding" -Port 5006
param(
    [string] $Name = 'Welloak is modding',
    [int] $Port = 5006,
    [string] $Jar = 'asterian_astral-1.0.0-neoforge-1.21.1.jar',
    [int] $WaitSeconds = 300,
    [switch] $NoJarSwap
)
$ErrorActionPreference = 'Stop'
$instance = Join-Path $env:APPDATA "PrismLauncher\instances\$Name"
$cfg = Join-Path $instance 'instance.cfg'
if (-not (Test-Path $cfg)) { throw "No Prism instance '$Name' (looked for $cfg)" }
$prism = Join-Path $env:LOCALAPPDATA 'Programs\PrismLauncher\prismlauncher.exe'

# the game's command line holds the instance folder (-Djava.library.path=.../instances/<Name>/natives)
$namePattern = [WildcardPattern]::Escape($Name)
function Get-GamePids {
    @(Get-CimInstance Win32_Process -Filter "Name = 'javaw.exe' OR Name = 'java.exe'" |
        Where-Object { $_.CommandLine -like "*instances[\/]$namePattern[\/]*" } |
        ForEach-Object { [int]$_.ProcessId })
}
# passive check (no connection), so the JDWP handshake is left for VS Code
function Get-ListenerPid {
    $c = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($c) { [int]$c.OwningProcess } else { $null }
}

$game = Get-GamePids
$listener = Get-ListenerPid
if ($game.Count -gt 0) {
    if ($listener -and $game -contains $listener) {
        Write-Host "'$Name' is already running with debug port $Port open; attaching."
        exit 0
    }
    throw "'$Name' is running without debug port $Port. Close the game, then start debugging again."
}
if ($listener) {
    $owner = (Get-Process -Id $listener -ErrorAction SilentlyContinue).ProcessName
    throw "Port $Port is already taken by $owner (pid $listener). Pass another -Port and match it in launch.json."
}

if (-not $NoJarSwap) {
    $src = if ([IO.Path]::IsPathRooted($Jar)) { $Jar } else { Join-Path (Join-Path $PSScriptRoot '..\dist') $Jar }
    if (-not (Test-Path $src)) { throw "No jar at $src (build first)" }
    $src = (Resolve-Path $src).Path
    $mods = Join-Path $instance 'minecraft\mods'
    $dst = Join-Path $mods (Split-Path $src -Leaf)
    if ((Test-Path $dst) -and (Get-FileHash $dst).Hash -eq (Get-FileHash $src).Hash) {
        Write-Host "Mod jar in '$Name' is up to date."
    } else {
        Get-ChildItem $mods -Filter 'asterian_astral-*.jar' | Remove-Item -Force
        Copy-Item $src $mods -Force
        Write-Host "Copied $(Split-Path $src -Leaf) -> $mods"
    }
}

$cfgText = Get-Content $cfg -Raw
$debugOn = ($cfgText -match '(?m)^OverrideJavaArgs=true\s*$') -and
           ($cfgText -match "(?m)^JvmArgs=.*-agentlib:jdwp=[^`r`n]*address=127\.0\.0\.1:$Port\b")
if ($debugOn) {
    # a running Prism takes the launch request over; otherwise this starts Prism and the game
    Start-Process $prism -ArgumentList '-l', "`"$Name`""
    Write-Host "Launching '$Name'..."
} else {
    & (Join-Path $PSScriptRoot 'enable-debug.ps1') -Name $Name -Port $Port
}

Write-Host "Waiting for the game to open debug port $Port (up to $WaitSeconds s)..."
$deadline = (Get-Date).AddSeconds($WaitSeconds)
while ((Get-Date) -lt $deadline) {
    $listener = Get-ListenerPid
    if ($listener -and (Get-GamePids) -contains $listener) {
        Write-Host "Debug port $Port is open; attaching."
        exit 0
    }
    Start-Sleep -Milliseconds 500
}
throw "The game did not open port $Port within $WaitSeconds s. Check Prism's log for '$Name'."
