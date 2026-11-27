param(
    [Parameter(Mandatory = $true)]
    [string]$NodeModulesPath
)

$ErrorActionPreference = 'Stop'
$target = (Resolve-Path -LiteralPath $NodeModulesPath).Path
if (-not (Get-Item -LiteralPath $target).PSIsContainer) {
    throw 'NodeModulesPath must point to an existing dependency directory.'
}
foreach ($package in @('@vot.js/core', '@vot.js/ext', '@vot.js/shared', 'vite', 'typescript')) {
    if (-not (Test-Path -LiteralPath (Join-Path $target "$package/package.json"))) {
        throw "Existing dependencies are missing $package."
    }
}

$link = Join-Path $PSScriptRoot 'node_modules'
if (Test-Path -LiteralPath $link) {
    throw 'vot-engine/node_modules already exists. Nothing was replaced.'
}
New-Item -ItemType Junction -Path $link -Target $target | Out-Null
Write-Output 'Existing dependencies linked. Use npm run build, npm test or npm run typecheck; do not run npm ci/install on the linked directory.'
