& {
    $ErrorActionPreference = 'Stop'
    $tmp = Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString())
    [IO.Directory]::CreateDirectory($tmp) | Out-Null
    try {
        $zip = Join-Path $tmp 'sb.zip'
        Invoke-WebRequest -UseBasicParsing -Uri 'https://github.com/MunafBadarpura/spring-starter-cli/releases/download/v@VERSION@/sb-@VERSION@.zip' -OutFile $zip
        if ((Get-FileHash -LiteralPath $zip).Hash -ne '@SHA256@') { throw 'Release checksum mismatch' }
        Expand-Archive -LiteralPath $zip -DestinationPath $tmp
        & "$tmp\sb-@VERSION@\install.ps1"
    } finally {
        Remove-Item -LiteralPath $tmp -Recurse -Force
    }
}
