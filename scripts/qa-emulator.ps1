<#
.SYNOPSIS
  Isolated QA on the emulator: automation never uses a person's account or data.

.EXAMPLE
  .\scripts\qa-emulator.ps1 -Reset           # clear the app on the emulator (fresh install state)
  .\scripts\qa-emulator.ps1 -NewAccount      # create a throwaway qa-…@qa.example.com account on the LOCAL dev server
  .\scripts\qa-emulator.ps1 -Cleanup         # delete every throwaway account this script created
  .\scripts\qa-emulator.ps1 -Reset -NewAccount

Rules (docs/SETUP.md, "Testing"):
  - Automated UI runs start from -Reset and sign in only with an account from -NewAccount.
  - Only the local development server (127.0.0.1:8000, ENV=development) and an emulator are allowed.
  - Created accounts are recorded in qa-evidence/qa-accounts.json (git-ignored) so -Cleanup can remove them.
#>
param([switch]$Reset, [switch]$NewAccount, [switch]$Cleanup)
$ErrorActionPreference = "Continue"
$root = Split-Path $PSScriptRoot -Parent
$api = "http://127.0.0.1:8000"
$ledger = Join-Path $root "qa-evidence\qa-accounts.json"
$pkg = "com.dgs.learn.languages"

# --- safety checks -----------------------------------------------------------------------------
$envLine = (Get-Content (Join-Path $root ".env") | Where-Object { $_ -match "^ENV=" }) -replace "^ENV=", ""
if ($envLine -ne "development") { Write-Error "Refusing: .env ENV is '$envLine', not 'development'."; exit 1 }
$device = (& adb devices | Select-String "`tdevice$" | Select-Object -First 1).ToString().Split("`t")[0]
if (-not $device -or -not $device.StartsWith("emulator-")) { Write-Error "Refusing: no emulator connected (found '$device')."; exit 1 }

function Read-Ledger { if (Test-Path $ledger) { @(Get-Content $ledger -Raw | ConvertFrom-Json) } else { @() } }
function Write-Ledger($items) {
    New-Item -ItemType Directory -Force (Split-Path $ledger) | Out-Null
    ConvertTo-Json -InputObject @($items) -Depth 3 | Out-File -Encoding utf8 $ledger
}

if ($Reset) {
    & adb -s $device shell pm clear $pkg | Out-Null
    Write-Host "Reset app data on $device."
}

if ($NewAccount) {
    $stamp = Get-Date -Format "yyyyMMddHHmmss"
    $email = "qa-$stamp@qa.example.com"
    $password = "qa-" + [guid]::NewGuid().ToString("N").Substring(0, 16)
    $body = @{ email = $email; password = $password; display_name = "QA $stamp"; native_lang = "en" } | ConvertTo-Json
    try {
        Invoke-RestMethod "$api/v1/auth/register" -Method Post -ContentType "application/json" -Body $body | Out-Null
    } catch { Write-Error "Could not register on the local server: $_"; exit 1 }
    $items = @(Read-Ledger) + @([pscustomobject]@{ email = $email; password = $password; created = (Get-Date).ToString("s") })
    Write-Ledger $items
    Write-Host "Throwaway account: $email"
    Write-Host "Password:          $password   (also in qa-evidence\qa-accounts.json)"
}

if ($Cleanup) {
    $left = @()
    foreach ($a in Read-Ledger) {
        try {
            $t = Invoke-RestMethod "$api/v1/auth/login" -Method Post -ContentType "application/json" -Body (@{ email = $a.email; password = $a.password } | ConvertTo-Json)
            Invoke-RestMethod "$api/v1/me" -Method Delete -Headers @{ Authorization = "Bearer $($t.access_token)" } | Out-Null
            Write-Host "Deleted $($a.email)"
        } catch {
            if ($_.Exception.Response.StatusCode.value__ -eq 401) { Write-Host "Already gone: $($a.email)" } else { Write-Warning "Kept $($a.email): $_"; $left += $a }
        }
    }
    Write-Ledger $left
}
