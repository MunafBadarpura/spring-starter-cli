@echo off
setlocal
cd /d "%~dp0"
set "out=build\classes-%RANDOM%-%RANDOM%"
mkdir "%out%" || exit /b 1
if not exist bin mkdir bin
javac --release 17 -encoding UTF-8 -d "%out%\main" src\sb\*.java || exit /b 1
javac --release 17 -encoding UTF-8 -cp "%out%\main" -d "%out%\test" test\sb\*.java || exit /b 1
jar --create --file bin\sb.jar --main-class sb.Main -C "%out%\main" . || exit /b 1
java -cp "%out%\main;%out%\test" sb.Tests || exit /b 1
powershell.exe -NoProfile -Command "$ErrorActionPreference='Stop'; $hash=[Security.Cryptography.SHA256]::Create().ComputeHash([IO.File]::ReadAllBytes('bin/sb.jar')); [IO.File]::WriteAllText('SHA256SUMS',[BitConverter]::ToString($hash).Replace('-','').ToLowerInvariant()+'  bin/sb.jar'+[char]10)"
exit /b %errorlevel%
