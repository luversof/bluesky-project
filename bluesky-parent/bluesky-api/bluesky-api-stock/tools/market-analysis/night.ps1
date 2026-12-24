# Night job: prices of the analyzed symbols -> news -> market-daily (the night futures session still open, about an hour before its 06:00 close)
# -> live analysis only (slot NIGHT, night futures rule). No backfill: the PC goes to sleep around 05:20 on
# weekdays, so the run must finish quickly (user decision 2026-12-15, EXPERIMENTS.md).
# Registered by register-tasks.ps1 (Tue - Sat 05:05, no catch-up run: a late run would only repeat the evening one).
$JobName = 'night'
. "$PSScriptRoot\common.ps1"
. "$PSScriptRoot\analyze.ps1"

try {
    Write-Log "start ($Api)"
    Wait-Api
    Update-AnalysisPrices
    Update-News
    Update-MarketDaily
    Invoke-AnalysisRun -NoBackfill
    exit 0
} catch {
    Write-Log "FAILED: $_"
    exit 1
}
