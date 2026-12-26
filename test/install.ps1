$ErrorActionPreference = 'Stop'
$oldPath = $env:Path
$oldLocal = $env:LOCALAPPDATA
try {
    $env:LOCALAPPDATA = "$PWD\build\test install $([guid]::NewGuid())"
    $bin = "$env:LOCALAPPDATA\SpringStarter\bin"
    $zip = @(Get-ChildItem dist/sb-*.zip | Sort-Object LastWriteTime -Descending)[0]
    $expected = ((Get-Content "$($zip.FullName).sha256") -split '\s+')[0]
    if ((Get-FileHash $zip.FullName).Hash -ne $expected) { throw 'ZIP checksum mismatch' }
    Expand-Archive -LiteralPath $zip.FullName -DestinationPath $env:LOCALAPPDATA
    $install = Join-Path $env:LOCALAPPDATA "$($zip.BaseName)\install.ps1"
    & $install -NoPath
    & $install -NoPath
    if (@($env:Path.Split(';') | Where-Object { $_ -eq $bin }).Count -ne 1) { throw 'PATH mismatch' }
    if ((Get-Command sb.cmd).Source -ne "$bin\sb.cmd") { throw 'Unexpected launcher' }
    sb.cmd --version
    if ($LASTEXITCODE) { throw 'Launcher failed' }
    & "$bin\uninstall.ps1" -Uninstall -NoPath
    if ((Test-Path "$bin\sb.jar") -or ($env:Path.Split(';') -contains $bin)) { throw 'Uninstall failed' }
    Write-Host 'Windows package checks passed'
} finally {
    $env:Path = $oldPath
    $env:LOCALAPPDATA = $oldLocal
}
