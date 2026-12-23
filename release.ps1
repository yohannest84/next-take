# Build a sideloadable release on this Windows account. Never include private keys in a distribution.
param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
if (!$env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }
if (!$env:JAVA_HOME) {
    foreach ($jdk in @('C:\Program Files\Android\Android Studio1\jbr','C:\Program Files\Android\Android Studio\jbr')) {
        if (Test-Path "$jdk\bin\java.exe") { $env:JAVA_HOME=$jdk; break }
    }
}
if (!$SkipBuild) {
    & .\gradlew.bat testDebugUnitTest lintDebug assembleRelease
    if ($LASTEXITCODE) { throw 'Build or verification failed.' }
}
$inputApk = (Resolve-Path 'app\build\outputs\apk\release\app-release-unsigned.apk').Path
$signer = (Resolve-Path "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat").Path
$private = "$HOME\.android\cueframe-signing"
$store = "$private\cueframe.p12"
$secret = "$private\windows.xml"
New-Item -ItemType Directory -Path $private, 'dist' -Force | Out-Null
try {
    if (!(Test-Path $secret) -and !(Test-Path $store)) {
        $bytes=New-Object byte[] 32
        $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
        $rng.GetBytes($bytes)
        $rng.Dispose()
        ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -Force -AsPlainText | Export-Clixml -Path $secret
    }
    $pw = Import-Clixml -LiteralPath $secret
    $env:CUEFRAME_PASS = [Net.NetworkCredential]::new('local',$pw).Password
    if (!(Test-Path $store)) {
        & "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -keystore $store -storetype PKCS12 -storepass:env CUEFRAME_PASS -keyalg RSA -keysize 3072 -alias cueframe -dname 'CN=Next Take local Android builds' -validity 10950
        if ($LASTEXITCODE) { throw 'Unable to create local Android signing key.' }
    }
    & $signer sign --ks $store --ks-pass env:CUEFRAME_PASS --ks-key-alias cueframe --out dist\NextTake.apk $inputApk
    if ($LASTEXITCODE) { throw 'Signing failed.' }
    & $signer verify --verbose dist\NextTake.apk
    if ($LASTEXITCODE) { throw 'Verification failed.' }
} finally {
    Remove-Item Env:\CUEFRAME_PASS -ErrorAction SilentlyContinue
}
Get-FileHash dist\NextTake.apk
