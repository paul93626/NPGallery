<#
Encrypted backup of the NP Gallery release signing key.

  Backup : powershell -ExecutionPolicy Bypass -File tools\backup-signing-key.ps1
           Zips np-gallery-release.jks + signing.properties, encrypts the zip with AES-256 under a passphrase
           you type (never stored), checks that it decrypts, then commits
           signing-backup\np-gallery-signing.zip.gpg and pushes the current branch to origin. -NoPush stops after the commit.
  Restore: powershell -ExecutionPolicy Bypass -File tools\backup-signing-key.ps1 -Restore
           Decrypts the backup and puts both files back in the project root.

Keep the passphrase in a password manager. Without it the backup cannot be opened; with it and the
repository, anyone can sign updates as NP Gallery. Needs Git for Windows (its bundled gpg).
ASCII-only on purpose: Windows PowerShell 5.1 misreads UTF-8 scripts without a BOM.
#>
param([switch]$Restore, [switch]$NoPush)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$gpg = Join-Path $env:ProgramFiles 'Git\usr\bin\gpg.exe'
$backup = Join-Path $root 'signing-backup\np-gallery-signing.zip.gpg'
$files = @('np-gallery-release.jks', 'signing.properties')
if (-not (Test-Path $gpg)) { throw "gpg not found at $gpg (install Git for Windows)." }

function Read-Passphrase([string]$prompt) {
    $secure = Read-Host -AsSecureString $prompt
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
}

# Returns why a new passphrase is unusable, or $null. Says which rule failed, never what was typed.
function Get-PassphraseProblem([string]$passphrase) {
    $foreign = @($passphrase.ToCharArray() | Where-Object { [int]$_ -lt 0x20 -or [int]$_ -gt 0x7E }).Count
    if ($foreign -gt 0) {
        return "It contains $foreign non-English character(s). The keyboard was probably in Hangul mode " +
            '(hidden input shows * either way). Press the Han/Eng key and type it again.'
    }
    if ($passphrase.Length -lt 12) { return "It is $($passphrase.Length) characters long; use at least 12." }
    return $null
}

# gpg reads the passphrase from stdin, so it never appears on a command line or in shell history.
function Invoke-Gpg([string]$passphrase, [string[]]$arguments) {
    $all = @('--batch', '--yes', '--quiet', '--pinentry-mode', 'loopback', '--passphrase-fd', '0', '--no-symkey-cache') + $arguments
    $psi = New-Object Diagnostics.ProcessStartInfo
    $psi.FileName = $gpg
    $psi.Arguments = ($all | ForEach-Object { '"' + $_ + '"' }) -join ' '
    $psi.UseShellExecute = $false
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardError = $true
    $p = [Diagnostics.Process]::Start($psi)
    # Bare LF: WriteLine would send CRLF and the CR would become part of the passphrase.
    $p.StandardInput.Write($passphrase + "`n")
    $p.StandardInput.Close()
    $err = $p.StandardError.ReadToEnd()
    $p.WaitForExit()
    if ($p.ExitCode -ne 0) { throw "gpg failed (wrong passphrase?): $err" }
}

function Invoke-Git([string[]]$arguments) {
    # git reports progress on stderr; only the exit code decides failure.
    $ErrorActionPreference = 'Continue'
    & git -C $root @arguments
    if ($LASTEXITCODE -ne 0) { throw "git $($arguments -join ' ') failed." }
}

$temp = Join-Path ([IO.Path]::GetTempPath()) ('np-gallery-signing-' + [guid]::NewGuid())
New-Item -ItemType Directory $temp | Out-Null
try {
    $zip = Join-Path $temp 'signing.zip'
    if ($Restore) {
        if (-not (Test-Path $backup)) { throw "No backup at $backup" }
        foreach ($f in $files) {
            if (Test-Path (Join-Path $root $f)) { throw "$f already exists in $root; move it away first." }
        }
        Invoke-Gpg (Read-Passphrase 'Backup passphrase') @('--output', $zip, '--decrypt', $backup)
        Expand-Archive -Path $zip -DestinationPath $root
        Write-Host "Restored $($files -join ' and ') to $root"
        return
    }

    foreach ($f in $files) {
        if (-not (Test-Path (Join-Path $root $f))) { throw "Missing $f in $root" }
    }
    $pass = $null
    for ($try = 1; $try -le 3 -and $null -eq $pass; $try++) {
        $candidate = Read-Passphrase 'New backup passphrase (12+ English letters, digits or symbols)'
        $problem = Get-PassphraseProblem $candidate
        if ($problem) { Write-Host $problem -ForegroundColor Yellow; continue }
        if ((Read-Passphrase 'Repeat the passphrase') -cne $candidate) {
            Write-Host 'The two entries do not match. Try again.' -ForegroundColor Yellow
            continue
        }
        $pass = $candidate
    }
    if ($null -eq $pass) { Write-Host 'No valid passphrase after 3 tries; nothing was changed.' -ForegroundColor Red; return }

    Compress-Archive -Path ($files | ForEach-Object { Join-Path $root $_ }) -DestinationPath $zip
    New-Item -ItemType Directory -Force (Split-Path $backup) | Out-Null
    Invoke-Gpg $pass @('--symmetric', '--cipher-algo', 'AES256', '--s2k-mode', '3', '--s2k-digest-algo', 'SHA512',
        '--s2k-count', '65011712', '--output', $backup, $zip)

    # Prove the passphrase opens the backup before anything is committed.
    $check = Join-Path $temp 'check.zip'
    Invoke-Gpg $pass @('--output', $check, '--decrypt', $backup)
    if ((Get-FileHash $zip).Hash -ne (Get-FileHash $check).Hash) { throw 'Decryption check failed; nothing committed.' }
    Write-Host 'Encrypted and verified: signing-backup\np-gallery-signing.zip.gpg'

    Invoke-Git @('add', '--', $backup)
    Invoke-Git @('commit', '-m', 'Encrypted backup of the release signing key', '--', $backup)
    if (-not $NoPush) { Invoke-Git @('push', 'origin', 'HEAD') }
    Write-Host 'Done. Save the passphrase in a password manager now.'
} finally {
    Remove-Item -Recurse -Force $temp -ErrorAction SilentlyContinue
}
