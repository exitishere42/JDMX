@echo off
setlocal EnableDelayedExpansion
chcp 65001 >nul 2>&1

set "REPO=exitishere42/JDMX"
set "INSTALL_DIR=%USERPROFILE%\jdmx"
set "MAVEN_SNAPSHOT_META=https://maven.root1.de/snapshots/de/exit/jdmx/0.38.0-SNAPSHOT/maven-metadata.xml"
set "GITHUB_SNAPSHOT_URL=https://github.com/%REPO%/releases/download/snapshot/jdmx-snapshot-all.jar"

echo ==================================================================
echo   jdmx - Schnelles Snapshot-Update (Dev Channel)
echo   Zielordner: %INSTALL_DIR%
echo ==================================================================

if not exist "%INSTALL_DIR%" mkdir "%INSTALL_DIR%"

echo [*] Schließe eventuell laufende jdmx-Instanzen...
taskkill /F /FI "WINDOWTITLE eq jdmx*" /IM javaw.exe >nul 2>&1
timeout /t 1 /nobreak >nul

echo [*] Lade neuesten jdmx Snapshot von maven.root1.de oder GitHub herunter...
powershell -NoProfile -Command ^
    "$ProgressPreference = 'SilentlyContinue'; " ^
    "$downloaded = $false; " ^
    "try { " ^
    "    [xml]$xml = (Invoke-WebRequest -Uri 'https://maven.root1.de/snapshots/de/exit/jdmx/0.38.0-SNAPSHOT/maven-metadata.xml' -TimeoutSec 5).Content; " ^
    "    $val = ($xml.metadata.versioning.snapshotVersions.snapshotVersion | Where-Object { $_.classifier -eq 'all' -and $_.extension -eq 'jar' }).value; " ^
    "    if ($val) { " ^
    "        $url = 'https://maven.root1.de/snapshots/de/exit/jdmx/0.38.0-SNAPSHOT/jdmx-' + $val + '-all.jar'; " ^
    "        Write-Host ('[*] Lade Snapshot von maven.root1.de (' + $val + ')...') -ForegroundColor Cyan; " ^
    "        Invoke-WebRequest -Uri $url -OutFile '%INSTALL_DIR%\jdmx-snapshot-temp.jar'; " ^
    "        $downloaded = $true; " ^
    "    } " ^
    "} catch { " ^
    "    Write-Host '[*] maven.root1.de nicht erreichbar, wechsle auf GitHub Snapshot Release...' -ForegroundColor DarkYellow; " ^
    "}; " ^
    "if (-not $downloaded) { " ^
    "    try { " ^
    "        Write-Host '[*] Lade Snapshot von GitHub...' -ForegroundColor Cyan; " ^
    "        Invoke-WebRequest -Uri '%GITHUB_SNAPSHOT_URL%' -OutFile '%INSTALL_DIR%\jdmx-snapshot-temp.jar'; " ^
    "        $downloaded = $true; " ^
    "    } catch { " ^
    "        Write-Host ('[!] Fehler beim Herunterladen des Snapshots: ' + $_.Exception.Message) -ForegroundColor Red; " ^
    "        exit 1; " ^
    "    } " ^
    "}; " ^
    "Write-Host '[OK] Snapshot erfolgreich heruntergeladen!' -ForegroundColor Green;"

if %ERRORLEVEL% NEQ 0 (
    echo [!] Update fehlgeschlagen.
    pause
    exit /b 1
)

del /f /q "%INSTALL_DIR%\jdmx-*-all.jar" >nul 2>&1
move /y "%INSTALL_DIR%\jdmx-snapshot-temp.jar" "%INSTALL_DIR%\jdmx.jar" >nul
copy /y "%INSTALL_DIR%\jdmx.jar" "%INSTALL_DIR%\jdmx-snapshot-all.jar" >nul 2>&1

echo [*] Starte aktualisiertes jdmx...
start "" javaw -jar "%INSTALL_DIR%\jdmx.jar"
timeout /t 2 >nul
exit /b 0
