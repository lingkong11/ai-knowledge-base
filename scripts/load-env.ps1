<#
.SYNOPSIS
    Load the repository .env file into the current PowerShell session.
.DESCRIPTION
    Spring Boot does not read .env automatically. Native startup
    (mvn spring-boot:run / IDE) needs these variables in the process environment.
    This script must be DOT-SOURCED so the variables persist in the caller session.
.EXAMPLE
    . .\scripts\load-env.ps1
    cd server
    mvn spring-boot:run
.EXAMPLE
    . .\scripts\load-env.ps1 -EnvFile C:\tmp\test.env
.NOTES
    Supported syntax: KEY=VALUE, whole-line comments starting with #.
    Inline comments and multi-line values are NOT supported.
#>
param(
    [string]$EnvFile = (Join-Path (Split-Path -Parent $PSScriptRoot) '.env')
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $EnvFile -PathType Leaf)) {
    Write-Error "Env file not found: $EnvFile`nCreate it first: Copy-Item .env.example .env"
    return
}

$loaded = @()
# Always read as UTF-8. Windows PowerShell 5.1 defaults to ANSI, which mangles
# non-ASCII comments and can swallow the first KEY=VALUE line after them.
foreach ($line in [System.IO.File]::ReadAllLines($EnvFile, [System.Text.Encoding]::UTF8)) {
    $text = $line.Trim()
    if ($text -eq '' -or $text.StartsWith('#')) { continue }
    if ($text -notmatch '^[A-Za-z_][A-Za-z0-9_]*\s*=') { continue }

    $idx = $text.IndexOf('=')
    $name = $text.Substring(0, $idx).Trim()
    $value = $text.Substring($idx + 1).Trim()

    if ($value.Length -ge 2 -and
        (($value[0] -eq '"' -and $value[-1] -eq '"') -or
         ($value[0] -eq "'" -and $value[-1] -eq "'"))) {
        $value = $value.Substring(1, $value.Length - 2)
    }

    Set-Item -Path "Env:$name" -Value $value
    $loaded += $name
}

Write-Host "Loaded $($loaded.Count) variable(s) from $EnvFile"
Write-Host "Keys: $($loaded -join ', ')"
