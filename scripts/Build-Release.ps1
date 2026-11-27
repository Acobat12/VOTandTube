param(
    [string]$SigningPropertiesFile = (Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'AndroidKeys\NewPipe-VOT\signing.properties'),
    [int]$VersionCode = 0
)

$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $SigningPropertiesFile -PathType Leaf)) {
    throw 'Private signing.properties was not found. Run New-ReleaseKey.ps1 once or supply -SigningPropertiesFile.'
}
$signingFile = (Resolve-Path -LiteralPath $SigningPropertiesFile).Path
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$gradleArguments = @(
    ':app:assembleSignedRelease', ':app:runCheckstyle', ':app:runKtlint', ':app:checkDependenciesOrder',
    "-PvotSigningPropertiesFile=$signingFile", '--no-configuration-cache', '-DskipFormatKtlint=true', '--console=plain'
)
if ($VersionCode -lt 0) { throw 'VersionCode must be positive or omitted.' }
if ($VersionCode -gt 0) { $gradleArguments += "-DversionCodeOverride=$VersionCode" }
Push-Location $root
try {
    & (Join-Path $root 'gradlew.bat') @gradleArguments
    if ($LASTEXITCODE -ne 0) { throw 'Signed release build failed.' }
    $apk = Join-Path $root 'app\build\outputs\apk\release\app-release.apk'
    if (-not (Test-Path -LiteralPath $apk)) { throw 'Expected signed APK was not produced.' }
    $metadata = Get-Content -LiteralPath (Join-Path (Split-Path $apk) 'output-metadata.json') -Raw | ConvertFrom-Json
    if ($metadata.applicationId -ne 'org.schabi.newpipe.vot') { throw 'Unexpected release package.' }
    $version = [string]$metadata.elements[0].versionName
    $code = [string]$metadata.elements[0].versionCode
    if ($version -notmatch '^[A-Za-z0-9.+_-]+$' -or $code -notmatch '^[1-9][0-9]*$') {
        throw 'Invalid release version metadata.'
    }
    $brandedApk = Join-Path (Split-Path $apk) "VOTandTube-$version-code$code-release.apk"
    if (Test-Path -LiteralPath $brandedApk) { throw "Artifact already exists: $brandedApk" }
    Copy-Item -LiteralPath $apk -Destination $brandedApk
    Write-Output "Signed release APK: $brandedApk"
} finally { Pop-Location }
