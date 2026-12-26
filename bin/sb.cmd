@echo off
setlocal
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
where.exe java.exe >nul 2>&1 || goto missing
where.exe javac.exe >nul 2>&1 || goto missing
java -jar "%~dp0sb.jar" %*
exit /b %errorlevel%
:missing
echo sb requires JDK 17+. Set JAVA_HOME or add its bin directory to PATH. 1>&2
exit /b 1
