# Runs the same checks as .github/workflows/android.yml on Windows.
# Requires the Android CLI (https://developer.android.com/tools/android-cli)
# and the project's JDK, with `android` on PATH.
$ErrorActionPreference = "Stop"
Push-Location (Join-Path $PSScriptRoot "..")
try {
  function Invoke-Checked([string]$exe, [string[]]$arguments) {
    & $exe @arguments
    if ($LASTEXITCODE -ne 0) {
      throw "$exe $($arguments -join ' ') failed with exit code $LASTEXITCODE"
    }
  }

  Invoke-Checked "android" @("describe", "--project_dir", ".")
  Invoke-Checked "android" @("build", "?:app:assembleDebug", "--", "--console=plain")
  Invoke-Checked ".\gradlew.bat" @(":app:testDebugUnitTest", "--console=plain")

  $apk = Get-ChildItem "app\build\outputs\apk\debug" -Filter *.apk |
    Select-Object -First 1
  if (-not $apk) { throw "No debug APK was produced." }
  Invoke-Checked "android" @("analyze", $apk.FullName, "--analysis", "basic")

  Write-Host "CI checks passed: $($apk.FullName)"
}
finally {
  Pop-Location
}
