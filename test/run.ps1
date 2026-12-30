# Headless run in a throwaway Ghidra profile; the user's own profile is not touched.
# usage: run.ps1 -Tag <name> -Exe <file> [-Fidb a,b] [-Truth]   or   run.ps1 -Tag <name> -Post '<script> <args>'
param([string]$Tag, [string]$Exe, [string[]]$Fidb, [switch]$Truth, [string[]]$Post, [string]$Ghidra = $env:GHIDRA_INSTALL_DIR)
if (-not $Ghidra) { throw 'Set -Ghidra or GHIDRA_INSTALL_DIR' }
$ErrorActionPreference = 'Continue'
$kind = if ($Truth) { 'truth' } else { 'fid' }
$w = Join-Path $PSScriptRoot "work\$Tag.$kind"
if ($Exe) { $Exe = (Resolve-Path $Exe -ErrorAction Stop).Path; Remove-Item -Recurse -Force $w -ErrorAction SilentlyContinue }
$env:GHIDRA_HEADLESS_MAXMEM = '2G'
$S = "$w\scripts"; New-Item -ItemType Directory -Force "$w\tmp", "$w\proj", $S | Out-Null
$env:TMP = "$w\tmp"; $env:TEMP = "$w\tmp"; $env:APPDATA = "$w\appdata\Roaming"; $env:LOCALAPPDATA = "$w\appdata\Local"
Copy-Item "$PSScriptRoot\scripts\*.java", "$PSScriptRoot\..\ghidra_scripts\*.java" $S -Force
Set-Location $w
$H = "$Ghidra\support\analyzeHeadless.bat"
if ($Exe) {
    $pre = @("pdb:$(([bool]$Truth).ToString().ToLower())") + @($Fidb | Where-Object { $_ } | ForEach-Object { "fidb:$_" })
    $pre += 'off:Decompiler_Parameter_ID', 'off:Call_Convention_ID', 'off:Stack'
    if ($Truth) { $pre += 'off:Decompiler_Switch_Analysis', 'off:Function_ID' }
    & $H "$w\proj" $Tag -import $Exe -scriptPath $S -preScript FcTestSetup.java @pre -postScript FcTestTruth.java "out:$w\names.tsv" 2>&1 | Out-File "$w\import.log" -Encoding utf8
    Select-String "$w\import.log" -Pattern 'attached|no analyzer|SCRIPT ERROR|Exception' | Select-Object -First 5 | ForEach-Object { $_.Line.Trim() }
}
if ($Post) {
    & $H "$w\proj" $Tag -process -noanalysis -readOnly -scriptPath $S -postScript @Post 2>&1 | Out-File "$w\post.log" -Encoding utf8
    Select-String "$w\post.log" -Pattern '\.java>|ERROR|Exception' | Select-Object -First 60 | ForEach-Object { $_.Line.Trim() }
}
"[$Tag.$kind] done"
