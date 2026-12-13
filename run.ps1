<#
  Compile and run the JavaFX app.
  Usage (from the project folder):
    powershell -ExecutionPolicy Bypass -File .\run.ps1 -JavaFx "C:\javafx-sdk-21.0.5" -DbPassword "YOURPASSWORD"
  -JavaFx  = the extracted JavaFX SDK folder (the one that contains "lib")
  -DbUser  = MySQL user (default: root)
#>
param(
    [Parameter(Mandatory = $true)][string]$JavaFx,
    [string]$DbUser = "root",
    [string]$DbPassword
)

if (-not $DbPassword) {
    $sec = Read-Host "MySQL password for '$DbUser'" -AsSecureString
    $DbPassword = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
        [Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec))
}

$fxLib = Join-Path $JavaFx "lib"
if (-not (Test-Path (Join-Path $fxLib "javafx.controls.jar"))) {
    Write-Host "Could not find javafx.controls.jar in '$fxLib'. Check the -JavaFx path." -ForegroundColor Red
    exit 1
}
if (-not (Get-ChildItem lib -Filter *.jar -ErrorAction SilentlyContinue)) {
    Write-Host "No MySQL Connector/J jar found in .\lib - copy it there first." -ForegroundColor Red
    exit 1
}

New-Item -ItemType Directory -Force -Path out | Out-Null
$files = (Get-ChildItem -Recurse src -Filter *.java).FullName
Write-Host "Compiling..." -ForegroundColor Cyan
javac --module-path $fxLib --add-modules javafx.controls -encoding UTF-8 -d out $files
if ($LASTEXITCODE -ne 0) { Write-Host "Compilation failed." -ForegroundColor Red; exit 1 }

Write-Host "Starting application..." -ForegroundColor Cyan
java --module-path $fxLib --add-modules javafx.controls -cp "out;lib\*" "-Ddb.user=$DbUser" "-Ddb.password=$DbPassword" ui.App
