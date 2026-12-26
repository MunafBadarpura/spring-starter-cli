$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if ($env:OS -eq 'Windows_NT') { & .\build.cmd } else { sh build.sh }
    if ($LASTEXITCODE) { throw 'Build or tests failed' }
    $version = (& java -jar bin/sb.jar --version)
    if ($LASTEXITCODE -or $version -notmatch '^sb ([0-9][0-9a-z.-]+)$') { throw 'Invalid CLI version' }
    $name = "sb-$($Matches[1])"
    $stage = Join-Path 'build' ([guid]::NewGuid().ToString())
    $root = Join-Path $stage $name
    New-Item -ItemType Directory -Path "$root/bin" | Out-Null
    New-Item -ItemType Directory -Path dist -Force | Out-Null
    $hash = (Get-FileHash bin/sb.jar).Hash.ToLowerInvariant()
    [IO.File]::WriteAllText("$PSScriptRoot/SHA256SUMS", "$hash  bin/sb.jar" + [char]10)
    Copy-Item bin/sb,bin/sb.cmd,bin/sb.jar "$root/bin"
    Copy-Item README.md,LICENSE,install.sh,install.ps1,SHA256SUMS $root
    $zip = "$PSScriptRoot/dist/$name.zip"
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    if (Test-Path -LiteralPath $zip) { [IO.File]::Delete($zip) }
    [IO.Compression.ZipFile]::CreateFromDirectory((Resolve-Path $root).Path,$zip,'Optimal',$true)
    $digest = (Get-FileHash $zip).Hash.ToLowerInvariant()
    foreach ($script in 'get.sh','get.ps1') {
        $template = Get-Content $script -Raw
        [IO.File]::WriteAllText("$PSScriptRoot/dist/$script", $template.Replace('@VERSION@',$name.Substring(3)).Replace('@SHA256@',$digest))
    }
    [IO.File]::WriteAllText("$zip.sha256", "$digest  $name.zip" + [char]10)
    Write-Host "$zip $digest"
} finally { Pop-Location }
