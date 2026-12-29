# Waits for the running Minecraft (javaw) of a test instance to exit, then refreshes the mod jar in it.
param(
    [Parameter(Mandatory)] [string] $Name,
    [Parameter(Mandatory)] [string] $Jar
)
# a bare file name means the one in dist; check it exists before anything is removed from the instance
if (-not [IO.Path]::IsPathRooted($Jar)) { $Jar = Join-Path (Join-Path $PSScriptRoot '..\dist') $Jar }
if (-not (Test-Path $Jar)) { throw "No jar at $Jar" }
$Jar = (Resolve-Path $Jar).Path
$mods = Join-Path $env:APPDATA "PrismLauncher\instances\$Name\minecraft\mods"
Write-Host "Waiting for Minecraft to close so the jar in '$Name' can be replaced..."
while ($true) {
    $running = Get-CimInstance Win32_Process -Filter "Name = 'javaw.exe'" | Where-Object { $_.CommandLine -like "*instances\$Name*" -or $_.CommandLine -like "*instances/$Name*" }
    if (-not $running) { break }
    Start-Sleep -Seconds 2
}
Get-ChildItem $mods -Filter 'asterian_astral-*.jar' | Remove-Item -Force
Copy-Item $Jar $mods -Force
Write-Host "Replaced: $(Split-Path $Jar -Leaf) -> $mods  ($(Get-Date -Format T))"
