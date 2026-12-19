@echo off
setlocal
cd /d "%~dp0"

if not exist "%JAVA_HOME%\bin\javac.exe" (
    for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-21*") do (
        set "JAVA_HOME=%%~fD"
        set "PATH=%%~fD\bin;%PATH%"
    )
)

echo Starte HardwareFaderTestView...
call mvn -q compile exec:java "-Dmain.class=de.exit.jdmx.ui.component.HardwareFaderTestView$Launcher"
if errorlevel 1 pause
