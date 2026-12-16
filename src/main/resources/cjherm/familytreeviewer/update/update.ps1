# Replaces the program folder of FamilyTreeViewer with a new version.
# Started by the program (Updater.install) right before it exits; runs hidden.
#
# 1. Waits until FamilyTreeViewer.exe from the program folder has ended.
# 2. Renames the program folder to "<folder>.previous" (backup).
# 3. Copies the new version to the program folder; language files that were copied into
#    "texts" by hand and are not part of the new version are kept.
# 4. Starts the new version and checks that it is still running after a few seconds (a virus
#    scanner may block or remove a new program file). Only then the backup is deleted.
# 5. On failure the backup is put back and the previous version is started. The program finds
#    the outcome in the result file (line 1: ok/failed, line 2: version, then the error: either a
#    code "code:<name>" that the program shows as a text of its own, or a system message).
#
# If the folder above the program folder is not writable (e.g. C:\Program Files), the script
# starts itself again with administrator rights (Windows asks for permission).
param(
    [Parameter(Mandatory = $true)] [string] $AppDir,
    [Parameter(Mandatory = $true)] [string] $NewDir,
    [Parameter(Mandatory = $true)] [string] $Version,
    [Parameter(Mandatory = $true)] [string] $ResultFile
)

$ErrorActionPreference = 'Stop'
$exe = Join-Path $AppDir 'FamilyTreeViewer.exe'
$backup = "$AppDir.previous"
$log = Join-Path (Split-Path -Parent $ResultFile) 'update.log'

function Write-Log([string] $text) {
    Add-Content -LiteralPath $log -Value "$(Get-Date -Format s) $text" -Encoding UTF8
}

function Write-Result([string] $status, [string] $message) {
    Set-Content -LiteralPath $ResultFile -Value @($status, $Version, $message) -Encoding UTF8
}

function Test-Elevated {
    $principal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
    return $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

# Processes of the program folder (launcher and Java).
function Get-AppProcess {
    Get-Process -Name 'FamilyTreeViewer' -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq $exe }
}

# Starts the program and returns whether it is still running after a few seconds.
function Test-AppStart {
    try {
        if (-not (Test-Path -LiteralPath $exe)) { return $false }
        Start-App
    } catch {
        Write-Log "Start failed: $($_.Exception.Message)"
        return $false
    }
    $deadline = (Get-Date).AddSeconds(20)
    while (-not (Get-AppProcess)) {
        if ((Get-Date) -gt $deadline) { return $false }
        Start-Sleep -Milliseconds 500
    }
    Start-Sleep -Seconds 5
    return [bool](Get-AppProcess) -and (Test-Path -LiteralPath $exe)
}

# Puts the backup back in place of the program folder.
function Restore-Backup {
    Get-AppProcess | Stop-Process -Force -ErrorAction SilentlyContinue
    Invoke-Retry {
        if (Test-Path -LiteralPath $AppDir) { Remove-Item -LiteralPath $AppDir -Recurse -Force }
        Move-Item -LiteralPath $backup -Destination $AppDir
    }
}

function Start-App {
    if (Test-Elevated) {
        # explorer starts the program with normal rights again
        Start-Process -FilePath 'explorer.exe' -ArgumentList "`"$exe`""
    } else {
        Start-Process -FilePath $exe -WorkingDirectory $AppDir
    }
}

# Repeats an action a few times: virus scanners lock new or changed files for a moment.
function Invoke-Retry([scriptblock] $action) {
    for ($i = 1; ; $i++) {
        try {
            & $action
            return
        } catch {
            if ($i -ge 10) { throw }
            Start-Sleep -Seconds 1
        }
    }
}

function Test-Writable([string] $dir) {
    $probe = Join-Path $dir ".ftv-update-$PID.tmp"
    try {
        New-Item -ItemType File -Path $probe -Force | Out-Null
        Remove-Item -LiteralPath $probe -Force
        return $true
    } catch {
        return $false
    }
}

try {
    Write-Log "Update to $Version, program folder $AppDir"

    # 1. wait until the program has ended (at most 2 minutes)
    $deadline = (Get-Date).AddMinutes(2)
    while (Get-AppProcess) {
        if ((Get-Date) -gt $deadline) {
            throw 'code:still-running'
        }
        Start-Sleep -Milliseconds 500
    }

    if (-not (Test-Writable (Split-Path -Parent $AppDir))) {
        if (Test-Elevated) {
            throw "No write access to $(Split-Path -Parent $AppDir)."
        }
        Write-Log 'No write access: restarting with administrator rights'
        $arguments = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-WindowStyle', 'Hidden',
            '-File', "`"$PSCommandPath`"", '-AppDir', "`"$AppDir`"", '-NewDir', "`"$NewDir`"",
            '-Version', "`"$Version`"", '-ResultFile', "`"$ResultFile`"")
        try {
            Start-Process -FilePath 'powershell.exe' -Verb RunAs -WindowStyle Hidden -ArgumentList $arguments
        } catch {
            Write-Result 'failed' 'code:no-admin'
            Start-App
        }
        exit 0
    }

    # 2. backup
    if (Test-Path -LiteralPath $backup) {
        Invoke-Retry { Remove-Item -LiteralPath $backup -Recurse -Force }
    }
    Invoke-Retry { Move-Item -LiteralPath $AppDir -Destination $backup }

    # 3. new version
    try {
        Invoke-Retry {
            if (Test-Path -LiteralPath $AppDir) { Remove-Item -LiteralPath $AppDir -Recurse -Force }
            Copy-Item -LiteralPath $NewDir -Destination $AppDir -Recurse
        }
        $oldTexts = Join-Path $backup 'texts'
        $newTexts = Join-Path $AppDir 'texts'
        if (Test-Path -LiteralPath $oldTexts) {
            New-Item -ItemType Directory -Path $newTexts -Force | Out-Null
            Get-ChildItem -LiteralPath $oldTexts -Filter '*.xml' -File |
                Where-Object { -not (Test-Path -LiteralPath (Join-Path $newTexts $_.Name)) } |
                ForEach-Object { Copy-Item -LiteralPath $_.FullName -Destination $newTexts }
        }
    } catch {
        # 5. failed: put the backup back
        $problem = $_.Exception.Message
        Write-Log "Failed: $problem"
        Restore-Backup
        Write-Result 'failed' $problem
        Start-App
        exit 1
    }

    # 4. start the new version; the backup stays until it is running
    Write-Result 'ok' ''
    if (-not (Test-AppStart)) {
        Write-Log 'The new version did not start: restoring the previous version'
        Restore-Backup
        Write-Result 'failed' 'code:start-failed'
        Start-App
        exit 1
    }
    try {
        Remove-Item -LiteralPath $backup -Recurse -Force
    } catch {
        Write-Log "Backup not removed: $($_.Exception.Message)"
    }
    Write-Log 'Done'
} catch {
    $problem = $_.Exception.Message
    try { Write-Log "Failed: $problem" } catch { }
    Write-Result 'failed' $problem
    if (Test-Path -LiteralPath $exe) { Start-App }
    exit 1
}
