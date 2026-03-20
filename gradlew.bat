@rem Gradle startup script for Windows
@echo off
setlocal
set GRADLE_OPTS=%GRADLE_OPTS%
:execute
"%JAVA_HOME%\bin\java.exe" -jar "%~dp0gradle\wrapper\gradle-wrapper.jar" %*
:end
endlocal
