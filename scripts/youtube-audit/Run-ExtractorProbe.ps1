param(
    [Parameter(Mandatory=$true)][string]$JavaHome,
    [Parameter(Mandatory=$true)][string]$AndroidHome,
    [string[]]$VideoIds = @('jNQXAC9IVRw', 'aqz-KE-bpKQ', 'wtbZUJtjN0Q'),
    [ValidateSet('upstream','web-host','headers','safari','tv')][string]$Profile='upstream',
    [ValidateSet('youtube','peertube','ccc')][string]$Service='youtube',
    [switch]$Desktop,
    [string]$CacheRoot = "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1"
)
$ErrorActionPreference='Stop'
$env:JAVA_HOME=$JavaHome
$commit='3313901108f0f52df68c28a04d88c2891f9c400b'
$out=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../app/build/youtube-audit'))
New-Item -ItemType Directory -Path $out,(Join-Path $out 'classes') -Force | Out-Null
function Artifact([string]$path, [string]$pattern='*.jar') {
    $files=@(Get-ChildItem -LiteralPath (Join-Path $CacheRoot $path) -Recurse -Filter $pattern -File)
    if($files.Count -ne 1){throw "Expected one cached artifact: $path / $pattern"}
    $files[0].FullName
}
$aar=Artifact 'com.squareup.okhttp3/okhttp-android/5.5.0' '*.aar'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[IO.Compression.ZipFile]::OpenRead($aar)
$okhttp=Join-Path $out 'okhttp.jar'
try { [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'),$okhttp,$true) } finally {$zip.Dispose()}
$extractor=Artifact "com.github.TeamNewPipe/NewPipeExtractor/$commit"
if((Get-FileHash -LiteralPath $extractor -Algorithm SHA256).Hash -ne '6BE20D806AC5103BA9C260C8E95386AD9DF78D45275FD640D10B4F0CA6C8772E') {throw 'Unexpected extractor artifact'}
$jars=@(
    $extractor, $okhttp,
    (Artifact 'com.github.TeamNewPipe/nanojson/e9d656ddb49a412a5a0a5d5ef20ca7ef09549996'),
    (Artifact 'com.squareup.okhttp3/okhttp-brotli/5.5.0'),
    (Artifact 'com.squareup.okio/okio-jvm/3.18.1'),
    (Artifact 'org.brotli/dec/0.1.2'),
    (Artifact 'org.jetbrains.kotlin/kotlin-stdlib/2.4.21'),
    (Artifact 'org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm/1.11.0'),
    (Artifact 'org.jsoup/jsoup/1.23.2'),
    (Artifact 'com.google.code.findbugs/jsr305/3.0.2'),
    (Artifact 'com.google.protobuf/protobuf-javalite/4.36.2'),
    (Artifact 'org.mozilla/rhino/1.8.1'),
    (Artifact 'org.mozilla/rhino-engine/1.8.1')
)
$platforms=@(Get-ChildItem (Join-Path $AndroidHome 'platforms') -Directory | Where-Object {$_.Name -like 'android-37*'})
$androidJar=Join-Path $platforms[0].FullName 'android.jar'
$classpath=($jars + $androidJar) -join [IO.Path]::PathSeparator
if($Desktop) {
    $jvmOkhttp=Join-Path $out 'okhttp-jvm-5.5.0.jar'
    if(-not (Test-Path -LiteralPath $jvmOkhttp)) {
        Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp-jvm/5.5.0/okhttp-jvm-5.5.0.jar' -OutFile $jvmOkhttp
    }
    $jars=@($jars | Where-Object {$_ -ne $okhttp}) + $jvmOkhttp
    $classpath=$jars -join [IO.Path]::PathSeparator
}
& "$JavaHome/bin/javac.exe" --release 17 -cp $classpath -d (Join-Path $out 'classes') (Join-Path $PSScriptRoot 'ExtractorProbe.java')
if($LASTEXITCODE -ne 0){throw 'Probe compilation failed'}
$probe=Join-Path $out 'probe.jar'
& "$JavaHome/bin/jar.exe" --create --file $probe -C (Join-Path $out 'classes') .
if($LASTEXITCODE -ne 0){throw 'Probe JAR failed'}
if($Desktop) {
    & "$JavaHome/bin/java.exe" -cp "$probe;$classpath" ExtractorProbe "--profile=$Profile" "--service=$Service" @VideoIds
    if($LASTEXITCODE -ne 0){throw 'Desktop probe failed'}
    return
}
$dex=Join-Path $out 'probe.dex.zip'
$d8Log=Join-Path $out 'd8.log'
& "$AndroidHome/build-tools/36.0.0/d8.bat" --release --min-api 33 --lib $androidJar --output $dex $probe @jars *> $d8Log
if($LASTEXITCODE -ne 0){Get-Content -LiteralPath $d8Log -Tail 12; throw 'Probe dex compilation failed'}
$adb=Join-Path $AndroidHome 'platform-tools/adb.exe'
& $adb push $dex /data/local/tmp/vot-extractor-probe.dex.zip
if($LASTEXITCODE -ne 0){throw 'Probe transfer failed'}
& $adb shell 'CLASSPATH=/data/local/tmp/vot-extractor-probe.dex.zip' app_process /system/bin ExtractorProbe "--profile=$Profile" "--service=$Service" @VideoIds
if($LASTEXITCODE -ne 0){throw 'Probe execution failed'}
