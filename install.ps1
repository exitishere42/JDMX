# ==============================================================================
# jdmx - Windows One-Liner Installer
# Automatischer Windows-Installer für JDMX (Desktop DMX512 Controller).
# Installiert Java 21+ falls erforderlich, lädt das neueste Release herunter
# und erstellt Desktop- und Startmenü-Verknüpfungen mit Logo.
# Aufruf: irm https://raw.githubusercontent.com/exitishere42/JDMX/main/install.ps1 | iex
# ==============================================================================

[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$Repo = "exitishere42/JDMX"
$InstallDir = Join-Path $env:USERPROFILE "jdmx"
$RawBaseUrl = "https://raw.githubusercontent.com/$Repo/main"

Write-Host "==================================================================" -ForegroundColor Cyan
Write-Host "  jdmx - Windows One-Liner Installer" -ForegroundColor Cyan
Write-Host "  Zielordner: $InstallDir" -ForegroundColor DarkGray
Write-Host "==================================================================" -ForegroundColor Cyan

# ------------------------------------------------------------------------------
# 1. Java 21+ Prüfung & automatische Installation
# ------------------------------------------------------------------------------
$javaOk = $false
try {
    $javaCmd = Get-Command java -ErrorAction SilentlyContinue
    if ($javaCmd) {
        $javaVerOutput = & java -version 2>&1 | Select-Object -First 1
        if ($javaVerOutput -match '"(\d+)') {
            $majorVer = [int]$Matches[1]
            if ($majorVer -ge 21) {
                $javaOk = $true
            }
        }
    }
} catch {
    $javaOk = $false
}

if ($javaOk) {
    Write-Host "[OK] Java 21+ ist bereits installiert." -ForegroundColor Green
} else {
    Write-Host "[*] Java 21+ nicht gefunden. Installiere OpenJDK 21 LTS..." -ForegroundColor Yellow
    $winget = Get-Command winget -ErrorAction SilentlyContinue
    if ($winget) {
        Write-Host "[*] Verwende Windows Package Manager (winget)..." -ForegroundColor DarkGray
        Start-Process winget -ArgumentList "install --id EclipseAdoptium.Temurin.21.JRE -e --accept-source-agreements --accept-package-agreements" -Wait -NoNewWindow
    } else {
        Write-Host "[*] Lade OpenJDK 21 MSI von Adoptium herunter..." -ForegroundColor DarkGray
        $msiPath = Join-Path $env:TEMP "temurin21.msi"
        Invoke-WebRequest -Uri "https://api.adoptium.net/v3/installer/latest/21/ga/windows/x64/jre/hotspot/normal/eclipse" -OutFile $msiPath
        Start-Process msiexec.exe -ArgumentList "/i `"$msiPath`" /passive /norestart" -Wait
        Remove-Item -Path $msiPath -Force -ErrorAction SilentlyContinue
    }
    Write-Host "[OK] Java 21+ Installation abgeschlossen." -ForegroundColor Green
}

# ------------------------------------------------------------------------------
# 2. Programmverzeichnis & Dateien herunterladen
# ------------------------------------------------------------------------------
if (-not (Test-Path $InstallDir)) {
    New-Item -ItemType Directory -Path $InstallDir -Force | Out-Null
}

Write-Host "[*] Frage neuestes Release von GitHub ab..." -ForegroundColor DarkCyan
try {
    $latestRel = Invoke-RestMethod -Uri "https://api.github.com/repos/$Repo/releases/latest"
    $asset = $latestRel.assets | Where-Object { $_.name -like 'jdmx-*-all.jar' } | Select-Object -First 1
    if (-not $asset) {
        $asset = $latestRel.assets | Where-Object { $_.name -like '*.jar' -and $_.name -notlike '*javadoc*' -and $_.name -notlike '*sources*' } | Select-Object -First 1
    }

    if ($asset) {
        Write-Host "[*] Lade $($asset.name) herunter..." -ForegroundColor Yellow
        $targetJarPath = Join-Path $InstallDir $asset.name
        Invoke-WebRequest -Uri $asset.browser_download_url -OutFile $targetJarPath
        Copy-Item -Path $targetJarPath -Destination (Join-Path $InstallDir "jdmx.jar") -Force
    } else {
        Write-Host "[!] Kein Release-JAR bei GitHub gefunden, lade Fallback von maven.root1.de..." -ForegroundColor Yellow
        $metaUrl = "https://maven.root1.de/releases/de/exit/jdmx/maven-metadata.xml"
        $xml = Invoke-RestMethod -Uri $metaUrl
        $relVer = $xml.metadata.versioning.release
        if (-not $relVer) { $relVer = $xml.metadata.versioning.latest }
        $jarUrl = "https://maven.root1.de/releases/de/exit/jdmx/$relVer/jdmx-$relVer-all.jar"
        Invoke-WebRequest -Uri $jarUrl -OutFile (Join-Path $InstallDir "jdmx.jar")
    }
} catch {
    Write-Host "[!] GitHub API Fehler, versuche Download über maven.root1.de..." -ForegroundColor Yellow
    try {
        $metaUrl = "https://maven.root1.de/releases/de/exit/jdmx/maven-metadata.xml"
        [xml]$xml = (Invoke-WebRequest -Uri $metaUrl).Content
        $relVer = $xml.metadata.versioning.release
        if (-not $relVer) { $relVer = $xml.metadata.versioning.latest }
        $jarUrl = "https://maven.root1.de/releases/de/exit/jdmx/$relVer/jdmx-$relVer-all.jar"
        Invoke-WebRequest -Uri $jarUrl -OutFile (Join-Path $InstallDir "jdmx.jar")
    } catch {
        Write-Host "[!] Fehler beim Herunterladen der Programmdatei: $($_.Exception.Message)" -ForegroundColor Red
        exit 1
    }
}

Write-Host "[*] Lade Begleitdateien (Icons & Skripte)..." -ForegroundColor DarkCyan
Invoke-WebRequest -Uri "$RawBaseUrl/jdmx.ico" -OutFile (Join-Path $InstallDir "jdmx.ico") -ErrorAction SilentlyContinue
Invoke-WebRequest -Uri "$RawBaseUrl/jdmx.png" -OutFile (Join-Path $InstallDir "jdmx.png") -ErrorAction SilentlyContinue
Invoke-WebRequest -Uri "$RawBaseUrl/update-snapshot.bat" -OutFile (Join-Path $InstallDir "update-snapshot.bat") -ErrorAction SilentlyContinue
Invoke-WebRequest -Uri "$RawBaseUrl/uninstall.bat" -OutFile (Join-Path $InstallDir "uninstall.bat") -ErrorAction SilentlyContinue

# Start-Skript erstellen
$runBatContent = @"
@echo off
cd /d "%~dp0"
start "" javaw -jar "%~dp0jdmx.jar" %*
"@
Set-Content -Path (Join-Path $InstallDir "run.bat") -Value $runBatContent -Encoding Ascii

# ------------------------------------------------------------------------------
# 3. Desktop- & Startmenü-Verknüpfungen anlegen
# ------------------------------------------------------------------------------
Write-Host "[*] Erstelle Verknüpfungen mit Logo..." -ForegroundColor DarkCyan
$wscript = New-Object -ComObject WScript.Shell
$javawPath = (Get-Command javaw -ErrorAction SilentlyContinue).Source
if (-not $javawPath) {
    $adoptiumDir = Get-ChildItem "C:\Program Files\Eclipse Adoptium\jre-21*" -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $adoptiumDir) {
        $adoptiumDir = Get-ChildItem "C:\Program Files\Eclipse Adoptium\jdk-21*" -ErrorAction SilentlyContinue | Select-Object -First 1
    }
    if ($adoptiumDir -and (Test-Path "$($adoptiumDir.FullName)\bin\javaw.exe")) {
        $javawPath = "$($adoptiumDir.FullName)\bin\javaw.exe"
    } else {
        $javawPath = "javaw.exe"
    }
}

$programs = [Environment]::GetFolderPath('Programs')
if (-not $programs) { $programs = Join-Path $env:APPDATA "Microsoft\Windows\Start Menu\Programs" }
$desktop = [Environment]::GetFolderPath('Desktop')

$smLnk = Join-Path $programs "jdmx.lnk"
$dtLnk = Join-Path $desktop "jdmx.lnk"
$shortcutTargets = @($smLnk, $dtLnk)

foreach ($lnk in $shortcutTargets) {
    try {
        $sc = $wscript.CreateShortcut($lnk)
        $sc.TargetPath = $javawPath
        $sc.Arguments = "-jar `"$InstallDir\jdmx.jar`""
        $sc.WorkingDirectory = $InstallDir
        $sc.IconLocation = "$InstallDir\jdmx.ico,0"
        $sc.Description = "jdmx - Modular Java DMX Lighting Controller"
        $sc.Save()
    } catch {
        Write-Host "[!] Konnte Verknüpfung $lnk nicht erstellen: $($_.Exception.Message)" -ForegroundColor DarkYellow
    }
}

Write-Host "==================================================================" -ForegroundColor Green
Write-Host "  [OK] Installation erfolgreich abgeschlossen!" -ForegroundColor Green
Write-Host "  Zielordner: $InstallDir" -ForegroundColor DarkGray
Write-Host "  Startbar über: Startmenü, Desktop-Icon oder `"$InstallDir\run.bat`"" -ForegroundColor Cyan
Write-Host "==================================================================" -ForegroundColor Green
