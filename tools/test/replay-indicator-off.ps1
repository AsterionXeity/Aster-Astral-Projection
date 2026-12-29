# Turns off the replay mod's on-screen "RECORDING" mark in the test instance, so it stays out of filmed clips. Recording itself stays on.
$f = 'C:\Users\AsterionVT\AppData\Roaming\PrismLauncher\instances\Astral Test 1.21.1\minecraft\config\replaymod.json'
$t = [IO.File]::ReadAllText($f)
$n = $t -replace '"indicator":\s*true', '"indicator": false'
if ($n -ne $t) { [IO.File]::WriteAllText($f, $n); 'indicator off' } else { 'no change' }
