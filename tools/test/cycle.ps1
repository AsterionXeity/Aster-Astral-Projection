# closes the test game that launch.ps1 started (by its noted process id), unless it is the window in front and somebody is at the PC
Add-Type 'using System;using System.Runtime.InteropServices;public class FgY{[DllImport("user32.dll")]public static extern IntPtr GetForegroundWindow();[DllImport("user32.dll")]public static extern uint GetWindowThreadProcessId(IntPtr h,out uint p);}'
$id=[int](Get-Content 'E:\Projects\AsterianAstral\build\t\mypid.txt'); $f=0
[void][FgY]::GetWindowThreadProcessId([FgY]::GetForegroundWindow(),[ref]$f)
$p=Get-Process -Id $id -ErrorAction SilentlyContinue
if(-not $p){'not running'}elseif($f -eq $id -and [int](& "$PSScriptRoot\idle.ps1") -lt 120){'in front - left open'}else{[void]$p.CloseMainWindow(); "closed: $($p.WaitForExit(45000))"}
