$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$signingRoot = Join-Path $env:USERPROFILE "ArrivAlarm-Development\AndroidSigning"
$keystorePath = Join-Path $signingRoot "ArrivAlarm-upload-v1.jks"
$protectedPasswordPath = Join-Path $signingRoot "ArrivAlarm-upload-v1.password.dpapi"
$protectedText = $null
$securePassword = $null
$passwordPointer = [IntPtr]::Zero
$plainPassword = $null

if (-not (Test-Path -LiteralPath $keystorePath)) {
    throw "Release keystore not found at $keystorePath. Configure KEYSTORE_PATH and signing passwords before building."
}
if (-not (Test-Path -LiteralPath $protectedPasswordPath)) {
    throw "The DPAPI-protected signing password was not found for this Windows account."
}

try {
    $protectedText = (Get-Content -LiteralPath $protectedPasswordPath -Raw).Trim()
    $securePassword = ConvertTo-SecureString $protectedText
    $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    $plainPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)

    $env:KEYSTORE_PATH = $keystorePath
    $env:STORE_PASSWORD = $plainPassword
    $env:KEY_PASSWORD = $plainPassword
    $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
    $env:ANDROID_HOME = Join-Path $env:USERPROFILE "AppData\Local\Android\Sdk"
    $env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

    Push-Location $projectRoot
    try {
        & (Join-Path $projectRoot "gradlew.bat") --no-daemon --max-workers=2 testDebugUnitTest assembleRelease
        if ($LASTEXITCODE -ne 0) {
            throw "Release build failed with exit code $LASTEXITCODE."
        }

        $apkPath = Join-Path $projectRoot "app\build\outputs\apk\release\app-release.apk"
        if (-not (Test-Path -LiteralPath $apkPath)) {
            throw "Gradle reported success, but the expected release APK was not found."
        }

        Get-FileHash -LiteralPath $apkPath -Algorithm SHA256
        Get-Item -LiteralPath $apkPath | Select-Object FullName,Length,LastWriteTime
    }
    finally {
        Pop-Location
    }
}
finally {
    Remove-Item Env:KEYSTORE_PATH,Env:STORE_PASSWORD,Env:KEY_PASSWORD -ErrorAction SilentlyContinue
    if ($passwordPointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
    }
    if ($securePassword) { $securePassword.Dispose() }
    $plainPassword = $null
    $protectedText = $null
}