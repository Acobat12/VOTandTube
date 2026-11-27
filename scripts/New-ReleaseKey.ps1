param(
    [string]$KeyDirectory = (Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'AndroidKeys\NewPipe-VOT'),
    [string]$JavaHome = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'This helper uses Windows ACLs. Generate a keystore with keytool on other systems.' }
if (-not $JavaHome) { throw 'Set JAVA_HOME to JDK 21 or pass -JavaHome.' }
$keytool = Join-Path $JavaHome 'bin\keytool.exe'
if (-not (Test-Path -LiteralPath $keytool)) { throw 'keytool was not found in JavaHome.' }
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')).TrimEnd('\')
$directory = [IO.Path]::GetFullPath($KeyDirectory).TrimEnd('\')
if ($directory -eq $root -or $directory.StartsWith($root + '\', [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Signing keys must be stored outside the source project.'
}
if (Test-Path -LiteralPath $directory) { throw 'Key directory already exists. Reuse the existing key; nothing was overwritten.' }

New-Item -ItemType Directory -Path $directory | Out-Null
# Grant this Windows user only; the generated password must not inherit Documents permissions.
$identity = [Security.Principal.WindowsIdentity]::GetCurrent().User
$acl = Get-Acl -LiteralPath $directory
$acl.SetAccessRuleProtection($true, $false)
$rule = [Security.AccessControl.FileSystemAccessRule]::new(
    $identity, 'FullControl', 'ContainerInherit,ObjectInherit', 'None', 'Allow'
)
$acl.AddAccessRule($rule)
Set-Acl -LiteralPath $directory -AclObject $acl

$keystore = Join-Path $directory 'newpipe-vot-release.jks'
$properties = Join-Path $directory 'signing.properties'
$bytes = [byte[]]::new(32)
$random = [Security.Cryptography.RandomNumberGenerator]::Create()
try { $random.GetBytes($bytes) } finally { $random.Dispose() }
$password = [Convert]::ToBase64String($bytes)
[Array]::Clear($bytes, 0, $bytes.Length)
$oldStorePassword = $env:VOT_RELEASE_STORE_PASSWORD
$oldKeyPassword = $env:VOT_RELEASE_KEY_PASSWORD
try {
    $env:VOT_RELEASE_STORE_PASSWORD = $password
    $env:VOT_RELEASE_KEY_PASSWORD = $password
    & $keytool -genkeypair -keystore $keystore -storetype JKS -alias newpipe-vot `
        -storepass:env VOT_RELEASE_STORE_PASSWORD -keypass:env VOT_RELEASE_KEY_PASSWORD `
        -keyalg RSA -keysize 3072 -validity 10950 -dname 'CN=NewPipe VOT' -noprompt
    if ($LASTEXITCODE -ne 0) { throw 'Key generation failed. No existing key was replaced.' }

    # Generated private data is kept outside Git. Never print these values.
    $contents = "storeFile=$($keystore.Replace('\','/'))`nstorePassword=$password`nkeyAlias=newpipe-vot`nkeyPassword=$password`n"
    [IO.File]::WriteAllText($properties, $contents, [Text.Encoding]::ASCII)
    $certificate = Join-Path $directory 'release-certificate.der'
    & $keytool -exportcert -keystore $keystore -alias newpipe-vot `
        -storepass:env VOT_RELEASE_STORE_PASSWORD -file $certificate
    if ($LASTEXITCODE -ne 0) { throw 'Public certificate export failed.' }
    $hash = (Get-FileHash -LiteralPath $certificate -Algorithm SHA256).Hash
    $fingerprint = $hash -replace '(.{2})(?=.)', '$1:'
    $info = "Package: org.schabi.newpipe.vot`nAlias: newpipe-vot`nRSA: 3072 bits`nSHA-256: $fingerprint`n"
    [IO.File]::WriteAllText((Join-Path $directory 'PUBLIC_SIGNING_INFO.txt'), $info, [Text.Encoding]::ASCII)
    Write-Output "Release key created in private directory: $directory"
    Write-Output "Public certificate SHA-256: $fingerprint"
    Write-Output 'Back up both the JKS and private signing.properties securely. Never upload either to GitHub.'
} finally {
    $env:VOT_RELEASE_STORE_PASSWORD = $oldStorePassword
    $env:VOT_RELEASE_KEY_PASSWORD = $oldKeyPassword
    $password = $null
    $contents = $null
}
