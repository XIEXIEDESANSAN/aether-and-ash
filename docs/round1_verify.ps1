# Local verification & 5-module Gradle build script (pure ASCII for Windows PowerShell 5.1)
$ErrorActionPreference = "Continue"
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root
$LogFile = Join-Path $PSScriptRoot "round1_local_verify.log"

"=== LOCAL VERIFY ($(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')) ===" | Out-File $LogFile -Encoding utf8

"--- 1. GIT STATUS ---" | Tee-Object -FilePath $LogFile -Append
git status -s 2>&1 | Tee-Object -FilePath $LogFile -Append

"--- 2. JAVA VERSION ---" | Tee-Object -FilePath $LogFile -Append
cmd /c "java -version 2>&1" | Tee-Object -FilePath $LogFile -Append

# Auto-detect Gradle: prefer Gradle 8.6-8.10 for fabric-loom 1.6.12 compatibility (Gradle 8.11+ breaks Loom 1.6.12)
$GradleCmd = $null
$AllCandidates = @()
if (Test-Path (Join-Path $Root "gradlew.bat")) {
    $GradleCmd = Join-Path $Root "gradlew.bat"
} else {
    $SearchDirs = @(
        (Join-Path $env:USERPROFILE ".gradle\wrapper\dists"),
        "C:\gradle",
        "D:\gradle",
        "E:\gradle",
        (Join-Path $env:USERPROFILE "scoop\apps\gradle"),
        "C:\ProgramData\chocolatey\lib\gradle"
    )
    foreach ($dir in $SearchDirs) {
        if (Test-Path $dir) {
            $found = Get-ChildItem -Path $dir -Filter "gradle.bat" -Recurse -ErrorAction SilentlyContinue
            if ($found) { $AllCandidates += $found }
        }
    }
    $Compat = $AllCandidates | Where-Object { $_.FullName -match 'gradle-8\.(6|7|8|9|10)(\.|\-|\\)' } |
        Sort-Object FullName -Descending | Select-Object -First 1
    if ($Compat) {
        $GradleCmd = $Compat.FullName
    } elseif (Get-Command gradle -ErrorAction SilentlyContinue) {
        $GradleCmd = (Get-Command gradle).Source
    } elseif ($AllCandidates.Count -gt 0) {
        $GradleCmd = ($AllCandidates | Sort-Object FullName -Descending | Select-Object -First 1).FullName
    }
}

"--- 3. GRADLE VERSION ---" | Tee-Object -FilePath $LogFile -Append
if ($AllCandidates.Count -gt 0) {
    "Cached Gradle binaries found:" | Tee-Object -FilePath $LogFile -Append
    foreach ($c in $AllCandidates) {
        "  - $($c.FullName)" | Tee-Object -FilePath $LogFile -Append
    }
}
if ($GradleCmd) {
    "Selected Gradle: $GradleCmd" | Tee-Object -FilePath $LogFile -Append
} else {
    "[MISSING] No gradle.bat or gradlew.bat found." | Tee-Object -FilePath $LogFile -Append
}

"--- 4. PYTHON BASELINE, POLICY INTEGRITY & PARITY FIXTURES (TASK 02/03/14/50) ---" | Tee-Object -FilePath $LogFile -Append
python .\docs\round1_obs_baseline.py 2>&1 | Tee-Object -FilePath $LogFile -Append
python .\docs\gen_parity_fixtures.py 2>&1 | Tee-Object -FilePath $LogFile -Append

"--- 5. FIVE-MODULE GRADLE BUILD & JAVA-PYTHON PARITY (TASK 01/14/50) ---" | Tee-Object -FilePath $LogFile -Append
if ($GradleCmd) {
    cmd /c "`"$GradleCmd`" build :relic-ruin:runJavaPythonParity --offline --parallel 2>&1" | Tee-Object -FilePath $LogFile -Append
    if ($LASTEXITCODE -ne 0) {
        "[INFO] Offline build failed (missing cache?), retrying online..." | Tee-Object -FilePath $LogFile -Append
        cmd /c "`"$GradleCmd`" build :relic-ruin:runJavaPythonParity --parallel 2>&1" | Tee-Object -FilePath $LogFile -Append
    }
    "Build ExitCode: $LASTEXITCODE" | Tee-Object -FilePath $LogFile -Append
} else {
    "[SKIPPED] Gradle executable not found; skipping build." | Tee-Object -FilePath $LogFile -Append
}

"=== DONE: log saved to $LogFile ===" | Tee-Object -FilePath $LogFile -Append
