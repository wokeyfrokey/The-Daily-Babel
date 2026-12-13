param(
    [string]$ConfigPath = ".agent\workers.json"
)

if (-not (Test-Path $ConfigPath)) {
    Write-Error "Missing $ConfigPath. Create .agent/workers.json first."
    exit 1
}

$RepoRoot = (Get-Location).Path
$Cfg      = Get-Content $ConfigPath -Raw | ConvertFrom-Json
$PollSec  = if ($Cfg.pollSeconds) { [int]$Cfg.pollSeconds } else { 15 }
$StallSec = if ($Cfg.stallTimeoutSeconds) { [int]$Cfg.stallTimeoutSeconds } else { 180 }
$MaxRetry = if ($Cfg.maxRetries) { [int]$Cfg.maxRetries } else { 2 }
$Agent    = if ($Cfg.agent) { $Cfg.agent } else { "build" }
$Variant  = if ($Cfg.variant) { $Cfg.variant } else { "low" }

$State = @{}
foreach ($t in $Cfg.tracks) {
    $State[$t.name] = @{
        Retries      = 0
        LastLogSize  = -1
        LastProgress = Get-Date
        Finished     = $false
    }
}

function Launch-WorkerPane($track, [int]$index, [bool]$isRetry) {
    $workDir = [IO.Path]::GetFullPath((Join-Path $RepoRoot $track.worktreeDir))
    if (-not (Test-Path $workDir)) {
        Write-Warning "[WATCHDOG] Creating missing worktree $workDir on branch $($track.branch)..."
        git worktree add "$workDir" "$($track.branch)" 2>$null
        if ($LASTEXITCODE -ne 0) {
            git worktree add "$workDir" -b "$($track.branch)"
        }
    }

    $taskDir = Join-Path $workDir ".agent\tasks"
    New-Item -ItemType Directory -Force -Path $taskDir | Out-Null

    if (Test-Path (Join-Path $RepoRoot "AGENTS.md")) {
        Copy-Item (Join-Path $RepoRoot "AGENTS.md") (Join-Path $taskDir "AGENTS.md") -Force
    }
    $srcTask = Join-Path $RepoRoot ".agent\tasks\$($track.name).md"
    if (-not (Test-Path $srcTask)) {
        Write-Error "Missing task brief: $srcTask"
        return
    }
    Copy-Item $srcTask (Join-Path $taskDir "task.md") -Force

    if (-not $isRetry) {
        Remove-Item (Join-Path $taskDir "status.txt"), (Join-Path $taskDir "log.txt") -ErrorAction SilentlyContinue
    }

    $prompt = if ($isRetry) {
        "Previous run timed out or exited early. Inspect .agent/tasks/log.txt and git status, resume from where it stopped, obey .agent/tasks/AGENTS.md, and complete .agent/tasks/task.md."
    } else {
        "Read .agent/tasks/AGENTS.md and execute .agent/tasks/task.md"
    }

    # Base64 UTF-16LE EncodedCommand avoids wt.exe misparsing quoted -Command strings
    $rawPs = "`$ErrorActionPreference='Continue'; opencode run --agent $Agent -m $($track.model) --variant $Variant '$prompt' 2>&1 | Tee-Object -FilePath .agent/tasks/log.txt"
    $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($rawPs))

    if (Get-Command wt -ErrorAction SilentlyContinue) {
        if ($isRetry -or $index -eq 0) {
            wt -w 0 new-tab --title "$($track.title)" -d "$workDir" powershell.exe -NoExit -EncodedCommand $encoded
        } elseif ($index % 2 -eq 1) {
            wt -w 0 split-pane -V --title "$($track.title)" -d "$workDir" powershell.exe -NoExit -EncodedCommand $encoded
        } else {
            wt -w 0 split-pane -H --title "$($track.title)" -d "$workDir" powershell.exe -NoExit -EncodedCommand $encoded
        }
    } else {
        Start-Process powershell.exe -WorkingDirectory "$workDir" -WindowStyle Normal -ArgumentList "-NoExit", "-EncodedCommand", $encoded
    }
}

for ($i = 0; $i -lt $Cfg.tracks.Count; $i++) {
    Launch-WorkerPane -track $Cfg.tracks[$i] -index $i -isRetry $false
}

Write-Host "[WATCHDOG] Monitoring $($Cfg.tracks.Count) tracks for $($Cfg.projectName) every ${PollSec}s (stall limit:${StallSec}s)..." -ForegroundColor Cyan

while ($true) {
    Start-Sleep -Seconds $PollSec
    $allDone = $true
    $summaryLines = @("PROJECT: $($Cfg.projectName) | UPDATED:$(Get-Date -Format 'o')")

    foreach ($t in $Cfg.tracks) {
        $s          = $State[$t.name]
        $workDir    = [IO.Path]::GetFullPath((Join-Path $RepoRoot $t.worktreeDir))
        $statusFile = Join-Path $workDir ".agent\tasks\status.txt"
        $logFile    = Join-Path $workDir ".agent\tasks\log.txt"

        $statusLine = if (Test-Path $statusFile) { (Get-Content $statusFile -TotalCount 1) } else { "NO_STATUS" }
        $logSize    = if (Test-Path $logFile) { (Get-Item $logFile).Length } else { 0 }

        $workerPid = $null
        if ($statusLine -match 'PID=(\d+)') { $workerPid = [int]$Matches[1] }
        $isAlive = ($null -ne $workerPid) -and ($null -ne (Get-Process -Id $workerPid -ErrorAction SilentlyContinue))

        if ($statusLine -match '^DONE \| EXIT=0') {
            $s.Finished = $true
            $summaryLines += "$($t.name): DONE (retries=$($s.Retries))"
            continue
        }

        $allDone = $false

        if ($logSize -ne $s.LastLogSize) {
            $s.LastLogSize  = $logSize
            $s.LastProgress = Get-Date
        }
        $idleSec = [int]((Get-Date) - $s.LastProgress).TotalSeconds

        if (-not $isAlive -and $idleSec -gt 20) {
            if ($s.Retries -lt $MaxRetry) {
                $s.Retries++
                Write-Host "[WATCHDOG] $($t.name) exited early ($statusLine). Relaunching ($($s.Retries)/$MaxRetry)..." -ForegroundColor Yellow
                Launch-WorkerPane -track $t -index 0 -isRetry $true
                $s.LastProgress = Get-Date
                $summaryLines += "$($t.name): RELAUNCHED ($($s.Retries)/$MaxRetry)"
            } else {
                $summaryLines += "$($t.name): FAILED_MAX_RETRIES ($statusLine)"
            }
        } elseif ($isAlive -and $idleSec -ge $StallSec) {
            Write-Host "[WATCHDOG] $($t.name) stalled for ${idleSec}s (PID $workerPid). Restarting..." -ForegroundColor Red
            Stop-Process -Id $workerPid -Force -ErrorAction SilentlyContinue
            if ($s.Retries -lt $MaxRetry) {
                $s.Retries++
                Launch-WorkerPane -track $t -index 0 -isRetry $true
                $s.LastProgress = Get-Date
                $summaryLines += "$($t.name): RESTARTED_AFTER_STALL ($($s.Retries)/$MaxRetry)"
            } else {
                $summaryLines += "$($t.name): STALLED_MAX_RETRIES"
            }
        } else {
            $summaryLines += "$($t.name): HEALTHY | pid=$workerPid | idle=${idleSec}s | log=${logSize}B | $statusLine"
        }
    }

    $summaryLines | Set-Content -Encoding UTF8 (Join-Path $RepoRoot ".agent\tasks\health_summary.txt")
    Clear-Host
    $summaryLines | ForEach-Object { Write-Host $_ }

    if ($allDone) {
        Write-Host "[WATCHDOG] All tracks completed cleanly (DONE | EXIT=0)." -ForegroundColor Green
        break
    }
}
