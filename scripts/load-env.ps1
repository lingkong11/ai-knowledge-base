# Dot-source to inject .env for native runs: Boot ignores .env and defaults datasource.url to
# the Docker-only host "postgres", which otherwise throws JDBCConnectionException. ASCII-only because PS 5.1 mis-decodes BOM-less UTF-8.
$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '..\.env'

if (-not (Test-Path $envFile)) {
    throw "Env file not found: $envFile. Copy .env.example to .env first."
}

# Read UTF8 explicitly because PS 5.1 defaults to ANSI and garbles Chinese comments in .env.
$lines = [System.IO.File]::ReadAllLines($envFile, [System.Text.Encoding]::UTF8)

$loaded = 0
foreach ($line in $lines) {
    $trimmed = $line.Trim()
    if ([string]::IsNullOrEmpty($trimmed) -or $trimmed.StartsWith('#')) {
        continue
    }
    $eq = $trimmed.IndexOf('=')
    if ($eq -le 0) {
        continue
    }
    $key = $trimmed.Substring(0, $eq).Trim()
    $value = $trimmed.Substring($eq + 1).Trim()
    # Strip matching quotes because values may contain '#' or spaces.
    if ($value.Length -ge 2) {
        if (($value.StartsWith([char]34) -and $value.EndsWith([char]34)) -or ($value.StartsWith([char]39) -and $value.EndsWith([char]39))) {
            $value = $value.Substring(1, $value.Length - 2)
        }
    }
    [Environment]::SetEnvironmentVariable($key, $value, 'Process')
    $loaded++
}

Write-Host "Loaded $loaded environment variables from $envFile"
