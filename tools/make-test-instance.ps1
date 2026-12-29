# Creates (or refreshes) a minimal Prism test instance containing only the Astral Projection jar.
# Usage: & E:\Projects\AsterianAstral\tools\make-test-instance.ps1 -Name "Astral Test 1.21.1" -PackFrom "Aster Moddies Server 1.21.1" -Jar E:\...\x.jar
param(
    [Parameter(Mandatory)] [string] $Name,
    [Parameter(Mandatory)] [string] $PackFrom,
    [Parameter(Mandatory)] [string] $Jar,
    [string] $JavaPath = 'C:/Users/AsterionVT/AppData/Roaming/PrismLauncher/java/java-runtime-delta/bin/javaw.exe'
)
$ErrorActionPreference = 'Stop'
$instances = Join-Path $env:APPDATA 'PrismLauncher\instances'
$dir = Join-Path $instances $Name
$mc = Join-Path $dir 'minecraft'
$mods = Join-Path $mc 'mods'
New-Item -ItemType Directory -Force $mods | Out-Null

Copy-Item (Join-Path (Join-Path $instances $PackFrom) 'mmc-pack.json') (Join-Path $dir 'mmc-pack.json') -Force

$cfg = @"
[General]
ConfigVersion=1.3
InstanceType=OneSix
name=$Name
iconKey=default
notes=Test instance for the Astral Projection mod (made by Claude). Safe to delete.
OverrideJavaLocation=true
JavaPath=$JavaPath
AutomaticJava=false
IgnoreJavaCompatibility=true
OverrideMemory=true
MinMemAlloc=1024
MaxMemAlloc=4096
OverrideWindow=true
LaunchMaximized=false
MinecraftWinWidth=1280
MinecraftWinHeight=720
"@
Set-Content -Path (Join-Path $dir 'instance.cfg') -Value $cfg -Encoding UTF8

$opts = Join-Path $mc 'options.txt'
if (-not (Test-Path $opts)) {
    Set-Content -Path $opts -Encoding ASCII -Value @(
        'version:3955',
        'onboardAccessibility:false',
        'pauseOnLostFocus:false',
        'renderDistance:8',
        'simulationDistance:8',
        'guiScale:2',
        'tutorialStep:none',
        'joinedFirstServer:true',
        'skipMultiplayerWarning:true',
        'narrator:0',
        'soundCategory_music:0.0'
    )
}

Get-ChildItem $mods -Filter 'asterian_astral-*.jar' | Remove-Item -Force
Copy-Item $Jar $mods -Force
Get-ChildItem $mods | Select-Object Name, Length | Format-Table -AutoSize
Write-Host "Instance ready: $dir"
