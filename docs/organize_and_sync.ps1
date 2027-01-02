# Pure-ASCII safe folder organizer and local Git sync helper for Aether & Ash.
# Moves historical/scratch docs into docs/archive/ (never deletes anything, never bumps version, never pushes).
param(
    [switch]$StageGit,
    [switch]$CommitLocal
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $RepoRoot

$ArchiveDir = Join-Path $RepoRoot "docs\archive"
if (-not (Test-Path $ArchiveDir)) {
    New-Item -ItemType Directory -Path $ArchiveDir | Out-Null
}

# 1. Safely archive completed stage logs and dropped scratch docs (no permanent deletes)
$ToArchive = @(
    "docs\ROUND1_PROGRESS.md",
    "docs\ROUND2_PROGRESS.md",
    "docs\TASK02_OBS_ACTION_AUDIT.md",
    "docs\TASKS_23_24_25_AUDIT.md",
    "docs\CLOUD_VERIFY_20270102_SUMMARY.md",
    "docs\RELEASE_7.3.0_DRAFT.md",
    "docs\TASK27_FILMING_STUDIO.md"
)

# Also move root-level Chinese task/scratch markdown files by pattern if present
Get-ChildItem -Path $RepoRoot -File -Filter "*.md" | ForEach-Object {
    if ($_.Name -notin @("README.md", "LORE.md", "ROADMAP.md")) {
        $ToArchive += $_.Name
    }
}

$MovedCount = 0
foreach ($rel in $ToArchive) {
    $src = Join-Path $RepoRoot $rel
    if (Test-Path $src) {
        $dest = Join-Path $ArchiveDir (Split-Path -Leaf $src)
        Move-Item -Path $src -Destination $dest -Force
        Write-Host "[ARCHIVED] $rel -> docs\archive\$(Split-Path -Leaf $src)"
        $MovedCount++
    }
}

Write-Host ""
Write-Host "=== Folder Organize Summary: moved $MovedCount file(s) into docs\archive ==="

# 2. Check git status
Write-Host ""
Write-Host "=== Git Status (short) ==="
git status -s

if ($StageGit -or $CommitLocal) {
    Write-Host ""
    Write-Host "=== Staging tracked & core project files ==="
    git add build.gradle gradle.properties .gitignore LORE.md ROADMAP.md relic-ruin/build.gradle aether-core arcane-forge relic-ruin dark_forest_sim dark_forest_policy_mc.json docs
    git status -s
}

if ($CommitLocal) {
    Write-Host ""
    Write-Host "=== Creating local milestone commit (no push, mod_version stays 7.2.0) ==="
    git commit -m "chore(7.2.0): sync v8.0 lore/roadmap, organize docs archive, and anchor verified 7.2.0 build"
}
