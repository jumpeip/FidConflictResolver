# Builds the hold-out sample for x64/x86, release and debug runtime, each with a PDB. Needs MSVC Build Tools.
param([string]$Vc = "C:\Program Files (x86)\Microsoft Visual Studio\18\BuildTools\VC\Auxiliary\Build")
$src = "$PSScriptRoot\src\holdout.cpp"
$jobs = foreach ($a in 'x64', 'x86') { foreach ($rt in 'MT', 'MTd') {
    $n = "hold_${a}_$rt"; $d = "$PSScriptRoot\bins\$n"; New-Item -ItemType Directory -Force $d | Out-Null
    $bat = "$Vc\$(if ($a -eq 'x64') { 'vcvars64.bat' } else { 'vcvars32.bat' })"
    Set-Content "$d\b.cmd" "@call `"$bat`" >nul 2>&1`r`n@cd /d `"$d`"`r`n@cl /nologo /O2 /EHsc /std:c++17 /D_CRT_SECURE_NO_WARNINGS /D_CRT_NONSTDC_NO_WARNINGS /Zi /$rt /Fe:$n.exe `"$src`" /link /DEBUG /INCREMENTAL:NO > b.log 2>&1"
    Start-Process "$d\b.cmd" -PassThru -WindowStyle Hidden } }
$jobs | Wait-Process
Get-ChildItem "$PSScriptRoot\bins\*\*.exe" | ForEach-Object { "$($_.Name) $($_.Length)" }
Select-String "$PSScriptRoot\bins\*\b.log" -Pattern 'error' | Select-Object -First 5
