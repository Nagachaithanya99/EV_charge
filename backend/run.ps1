param([switch]$BuildOnly)

$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '.env'
$portableMaven = Join-Path $PSScriptRoot '.tools\apache-maven-3.9.11\bin\mvn.cmd'

if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw 'Java 21 is required. Install JDK 21 and reopen PowerShell.'
}
if (-not (Test-Path -LiteralPath $envFile)) {
    throw "Create $envFile from .env.example, then set DB_USER, DB_PASSWORD, and JWT_SECRET."
}

# Spring Boot imports backend/.env as a properties file; these checks only
# validate that required settings exist and never print their values.
$settings = @{}
foreach ($line in Get-Content -LiteralPath $envFile) {
    if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$' -and $Matches[1] -notmatch '^\s*#') {
        $settings[$Matches[1]] = $Matches[2]
    }
}
foreach ($name in @('DB_USER','DB_PASSWORD','JWT_SECRET')) {
    if ([string]::IsNullOrWhiteSpace($settings[$name]) -or $settings[$name] -match 'change-me|replace-with') {
        throw "Set a real $name value in backend/.env before starting the API."
    }
}
if ($settings['JWT_SECRET'].Length -lt 32) {
    throw 'JWT_SECRET must contain at least 32 characters.'
}

if (Get-Command mvn -ErrorAction SilentlyContinue) {
    $maven = 'mvn'
} elseif (Test-Path -LiteralPath $portableMaven) {
    $maven = $portableMaven
} else {
    throw 'Maven is not installed. Install Maven 3.9+ or restore backend/.tools/apache-maven-3.9.11.'
}

if ($BuildOnly) {
    & $maven -DskipTests package
} else {
    & $maven spring-boot:run
}
exit $LASTEXITCODE
