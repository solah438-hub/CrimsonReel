param([switch]$Offline)
$ErrorActionPreference = 'Stop'
Set-Location "$PSScriptRoot/.."
$env:JAVA_HOME = "$env:LOCALAPPDATA/KeesaDev/jdk-21.0.13+9"
$env:ANDROID_HOME = "$env:LOCALAPPDATA/Android/Sdk"
$keys = "$env:LOCALAPPDATA/CrimsonReel/signing"
$env:KEYSTORE_PATH = "$keys/CrimsonReel.p12"
if (!(Test-Path $env:KEYSTORE_PATH)) {throw "Restore the original CrimsonReel signing folder before building."}
$secret = Get-Content -Raw "$keys/password.dpapi" | ConvertTo-SecureString
$env:STORE_PASSWORD = [Net.NetworkCredential]::new('', $secret).Password
$env:KEY_PASSWORD = $env:STORE_PASSWORD
try {
    $options = @('assembleRelease','--console=plain','--no-configuration-cache')
    if ($Offline) { $options += '--offline' }
    & "$env:LOCALAPPDATA/KeesaDev/gradle-9.3.1/bin/gradle.bat" @options
    if ($LASTEXITCODE) {throw 'Gradle failed'}
    $apk = 'app/build/outputs/apk/release/app-release.apk'
    $cert = & "$env:ANDROID_HOME/build-tools/36.0.0/apksigner.bat" verify --print-certs $apk
    if ($LASTEXITCODE -or -not ($cert -match (Get-Content "$PSScriptRoot/signer.sha256"))) { throw 'Signing certificate mismatch' }
    if (Test-Path $apk) {
        New-Item -ItemType Directory -Force dist | Out-Null
        Copy-Item $apk 'dist/CrimsonReel.apk'
    }
} finally {
    $env:STORE_PASSWORD = $null
    $env:KEY_PASSWORD = $null
}


