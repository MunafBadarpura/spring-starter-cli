[CmdletBinding()]
param([switch]$Uninstall, [switch]$NoPath)
$ErrorActionPreference = 'Stop'
$bin = Join-Path $env:LOCALAPPDATA 'SpringStarter\bin'
$marker = Join-Path $bin '.spring-starter'
$files = @('sb.jar','sb.cmd','uninstall.ps1')
$scope = [EnvironmentVariableTarget]::User
if ($bin.Contains(';')) { throw 'Install path contains a semicolon.' }
if (!$Uninstall) {
    $src = Join-Path $PSScriptRoot 'bin'
    $jar = Join-Path $src 'sb.jar'
    $hash = ((Get-Content (Join-Path $PSScriptRoot 'SHA256SUMS') -First 1) -split '\s+')[0]
    if ((Get-FileHash -LiteralPath $jar).Hash -ne $hash) { throw 'Invalid sb.jar checksum. Download a fresh copy.' }
    & (Join-Path $src 'sb.cmd') --version
    if ($LASTEXITCODE) { throw 'Check your JDK (17+).' }
    if (!(Test-Path -LiteralPath $marker)) {
        foreach ($name in $files) {
            if (Test-Path -LiteralPath (Join-Path $bin $name)) { throw "File already exists: $bin\$name" }
        }
    }
    [IO.Directory]::CreateDirectory($bin) | Out-Null
    $stage = Join-Path $bin ([guid]::NewGuid().ToString())
    [IO.Directory]::CreateDirectory($stage) | Out-Null
    try {
        Copy-Item -LiteralPath $jar,(Join-Path $src 'sb.cmd') -Destination $stage
        Copy-Item -LiteralPath $PSCommandPath -Destination (Join-Path $stage 'uninstall.ps1')
        [IO.File]::WriteAllText($marker,'Spring Starter CLI')
        foreach ($name in $files) {
            $to = Join-Path $bin $name
            $from = Join-Path $stage $name
            if ([IO.File]::Exists($to)) { [IO.File]::Replace($from,$to,"$from.old") }
            else { [IO.File]::Move($from,$to) }
        }
    } finally {
        foreach ($name in $files) {
            [IO.File]::Delete((Join-Path $stage $name))
            [IO.File]::Delete((Join-Path $stage "$name.old"))
        }
        [IO.Directory]::Delete($stage)
    }
}
function Update-SpringStarterPath([string]$value) {
    $parts = @($value -split ';' | Where-Object { $_ -and $_ -ne $bin })
    if (!$Uninstall) { $parts += $bin }
    return $parts -join ';'
}
if (!$NoPath) {
    $old = [Environment]::GetEnvironmentVariable('Path', $scope)
    $new = Update-SpringStarterPath $old
    if ($old -cne $new) { [Environment]::SetEnvironmentVariable('Path', $new, $scope) }
}
$env:Path = Update-SpringStarterPath $env:Path
if ($Uninstall) {
    if (Test-Path -LiteralPath $marker) {
        foreach ($name in $files) { [IO.File]::Delete((Join-Path $bin $name)) }
        [IO.File]::Delete($marker)
    }
    Write-Host 'Uninstalled. Project backups were kept.'
} else { Write-Host "Installed in $bin. Try sb.cmd help." }
