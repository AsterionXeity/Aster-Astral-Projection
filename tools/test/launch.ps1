# launch.ps1 -Name <Prism instance> [-Seed <number>] [-World <AstralThrowaway...>]: starts it through the running Prism and notes the
# game's process id. The test build then makes that new world by itself on the title screen; worlds people play in are never opened.
param([string]$Name,[string]$World='AstralThrowaway1',[long]$Seed=4242,[switch]$Again)
if($World -notlike 'AstralThrowaway*'){ 'Only AstralThrowaway worlds are for testing'; exit 1 }
Set-Content "$env:APPDATA\PrismLauncher\instances\$Name\minecraft\astral_test_world.txt" "$World $Seed $(if($Again){'again'})"
$out='E:\Projects\AsterianAstral\build\t'
$before=@(Get-Process javaw -ErrorAction SilentlyContinue | Select-Object -Expand Id)
$exe=(Get-Process prismlauncher -ErrorAction SilentlyContinue | Select-Object -First 1).Path
if(-not $exe){ $exe="$env:LOCALAPPDATA\Programs\PrismLauncher\prismlauncher.exe" } # Prism is closed: this opens it too
if(-not (Test-Path $exe)){'Prism Launcher not found'; exit 1}
Start-Process $exe -ArgumentList '-l',"`"$Name`""
for($i=0;$i -lt 40;$i++){ Start-Sleep -Milliseconds 700
  $new=Get-CimInstance Win32_Process -Filter "Name='javaw.exe'" | Where-Object { $before -notcontains $_.ProcessId }
  if($new){ $p=@($new)[0].ProcessId; Set-Content "$out\mypid.txt" $p; "started $p"; exit 0 } }
'no new game process'
