# Registers the morning / evening / night jobs in Windows Task Scheduler (folder \bluesky\).
# Run once in your own (non-admin) PowerShell:
#   powershell -ExecutionPolicy Bypass -File register-tasks.ps1 -UserId <your bluesky user id>
#
# - Weekdays only. Wake timers are NOT used: a sleeping PC is never woken.
# - StartWhenAvailable (morning / evening): a run missed while asleep or off starts as soon as the PC is back.
#   The night job has none: it is skipped on a day the PC is already asleep at 05:05.
# - Runs only while you are logged on: claude keeps its login in your user profile.
# - Runs without a window (conhost --headless).
# Remove: Unregister-ScheduledTask -TaskPath '\bluesky\' -TaskName 'market-analysis-*' -Confirm:$false
param(
    [Parameter(Mandatory = $true)][string]$UserId,
    [string]$Api = 'http://localhost:30134',
    # 08:30: after the NXT premarket has traded for 30 minutes (rule v10), before the 09:00 open.
    [string]$MorningAt = '08:30',
    [string]$EveningAt = '18:00',
    # 05:05: night futures and the US market an hour before their 06:00 close, before the PC sleeps (~05:20).
    [string]$NightAt = '05:05'
)
$ErrorActionPreference = 'Stop'

[Environment]::SetEnvironmentVariable('BLUESKY_USER_ID', $UserId, 'User')
[Environment]::SetEnvironmentVariable('BLUESKY_STOCK_API', $Api, 'User')

$weekdays = 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday'
$principal = New-ScheduledTaskPrincipal -UserId "$env:USERDOMAIN\$env:USERNAME" -LogonType Interactive -RunLevel Limited
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
    -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Hours 1)

# Night: no catch-up (a run after the PC wakes in the afternoon would only repeat the evening one).
$nightSettings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
    -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Minutes 30)
# The night session that opens Mon - Fri 18:00 closes Tue - Sat 06:00.
$nightDays = 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'

foreach ($job in @(
        @{ Name = 'morning'; At = $MorningAt; Days = $weekdays; Settings = $settings },
        @{ Name = 'evening'; At = $EveningAt; Days = $weekdays; Settings = $settings },
        @{ Name = 'night'; At = $NightAt; Days = $nightDays; Settings = $nightSettings })) {
    $script = Join-Path $PSScriptRoot "$($job.Name).ps1"
    # conhost --headless: no window at all. -WindowStyle Hidden alone still shows a window on Windows 11 when
    # Windows Terminal is the default terminal (it ignores the style), and claude / curl run inside it.
    $action = New-ScheduledTaskAction -Execute "$env:WINDIR\System32\conhost.exe" `
        -Argument "--headless powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$script`""
    $trigger = New-ScheduledTaskTrigger -Weekly -DaysOfWeek $job.Days -At $job.At
    Register-ScheduledTask -TaskPath '\bluesky\' -TaskName "market-analysis-$($job.Name)" `
        -Action $action -Trigger $trigger -Settings $job.Settings -Principal $principal -Force | Out-Null
    Write-Host "registered \bluesky\market-analysis-$($job.Name) at $($job.At) ($($job.Days -join ' '))"
}
Write-Host "logs: $env:LOCALAPPDATA\bluesky-market-analysis\logs"
