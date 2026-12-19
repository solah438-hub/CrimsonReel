# Install an update only. Never uninstall or clear an existing installation.
param([string]$Serial)
$ErrorActionPreference = 'Stop'
Set-Location "$PSScriptRoot/.."
$env:JAVA_HOME = "$env:LOCALAPPDATA/KeesaDev/jdk-21.0.13+9"
$sdk = "$env:LOCALAPPDATA/Android/Sdk"
$adb = "$sdk/platform-tools/adb.exe"
$signer = "$sdk/build-tools/36.0.0/apksigner.bat"
$apk = (Resolve-Path 'dist/CrimsonReel.apk').Path
$packageId = 'com.aistudio.crimsonreel.qxvkmr'
$fingerprint = (Get-Content -Raw "$PSScriptRoot/signer.sha256").Trim()
if ($fingerprint -notmatch '^[a-f0-9]{64}$') {throw 'Expected signing identity missing.'}
if (!$Serial) { $Serial = & $adb get-serialno }
if (!$Serial -or $Serial -eq 'unknown') {throw 'Select a connected phone using -Serial.'}
function Assert-CrimsonSignature([string]$Path) {
    $cert = & $signer verify --print-certs $Path
    if ($LASTEXITCODE -or !($cert -match "^Signer #1 certificate SHA-256 digest: $fingerprint$")) {
        throw 'Unexpected signing identity. Installation blocked.'
    }
}
Assert-CrimsonSignature $apk
$manifest = & "$sdk/build-tools/36.0.0/aapt.exe" dump badging $apk
if ($LASTEXITCODE -or ($manifest -match 'application-debuggable')) { throw 'Expected an intact release APK.' }
$package = $manifest | Where-Object { $_ -like 'package:*' } | Select-Object -First 1
if ($package -notmatch "^package: name='([a-zA-Z0-9._]+)' versionCode='([0-9]+)'") {throw 'Cannot read APK identity.'}
if ($Matches[1] -ne $packageId) {throw 'Package name changed.'}
$code = [long]$Matches[2]
$info = & $adb -s $Serial shell dumpsys package $packageId
$version = $info | Where-Object { $_ -match 'versionCode=' } | Select-Object -First 1
if (!$version -or $version -notmatch 'versionCode=(\d+)') {throw 'Original app missing.'}
if ($code -le [long]$Matches[1]) {throw 'Increment versionCode before updating.'}
$base = & $adb -s $Serial shell pm path --user 0 $packageId | Where-Object { $_ -match '/base.apk$' } | Select-Object -First 1
if (!$base) {throw 'No installation in the primary profile.'}
$temp = Join-Path ([IO.Path]::GetTempPath()) ("Crimson-" + [guid]::NewGuid() + ".apk")
try {
    & $adb -s $Serial pull $base.Substring(8) $temp
    if ($LASTEXITCODE) {throw 'Cannot read installed package.'}
    Assert-CrimsonSignature $temp
} finally {
    if (Test-Path -LiteralPath $temp) {Remove-Item -LiteralPath $temp}
}
& $adb -s $Serial install -r --user 0 $apk
if ($LASTEXITCODE) {throw 'Update failed. Existing data was not cleared.'}
& $adb -s $Serial shell dumpsys package $packageId | Select-String 'versionCode=|versionName=|firstInstallTime=' | Select-Object -First 3
