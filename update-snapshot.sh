#!/usr/bin/env bash
set -e

REPO="exitishere42/JDMX"
INSTALL_DIR="${INSTALL_DIR:-$HOME/jdmx}"
SNAPSHOT_URL="https://github.com/$REPO/releases/download/snapshot/jdmx-snapshot-all.jar"
MAVEN_META_URL="https://maven.root1.de/snapshots/de/exit/jdmx/0.38.0-SNAPSHOT/maven-metadata.xml"

echo "=================================================================="
echo "  jdmx - Schnelles Snapshot-Update (Dev Channel)"
echo "  Zielordner: $INSTALL_DIR"
echo "=================================================================="

mkdir -p "$INSTALL_DIR"

echo "[*] Lade neuesten jdmx Snapshot herunter..."
DOWNLOADED=0

# Versuch 1: maven.root1.de
if command -v curl &> /dev/null; then
    META_XML=$(curl -fsSL --max-time 4 "$MAVEN_META_URL" 2>/dev/null || true)
    if [ -n "$META_XML" ]; then
        VAL=$(echo "$META_XML" | grep -A 2 '<classifier>all</classifier>' | grep -o '<value>[^<]*</value>' | sed -e 's/<[^>]*>//g' | head -n 1 || true)
        if [ -n "$VAL" ]; then
            JAR_URL="https://maven.root1.de/snapshots/de/exit/jdmx/0.38.0-SNAPSHOT/jdmx-$VAL-all.jar"
            echo "[*] Lade Snapshot von maven.root1.de ($VAL)..."
            if curl -fL --progress-bar -o "$INSTALL_DIR/jdmx-snapshot-temp.jar" "$JAR_URL"; then
                DOWNLOADED=1
            fi
        fi
    fi
fi

# Versuch 2: GitHub Releases Fallback
if [ "$DOWNLOADED" -eq 0 ]; then
    echo "[*] Lade Snapshot von GitHub..."
    if command -v curl &> /dev/null; then
        curl -fL --progress-bar -o "$INSTALL_DIR/jdmx-snapshot-temp.jar" "$SNAPSHOT_URL"
    elif command -v wget &> /dev/null; then
        wget -q --show-progress -O "$INSTALL_DIR/jdmx-snapshot-temp.jar" "$SNAPSHOT_URL"
    else
        echo "[!] Weder curl noch wget installiert."
        exit 1
    fi
fi

echo "[*] Schließe eventuell laufende jdmx-Instanzen..."
pkill -f "jdmx" 2>/dev/null || true
sleep 1

# Alte Versionen entfernen, damit garantiert der neue Snapshot startet
rm -f "$INSTALL_DIR"/jdmx-*-all.jar

mv "$INSTALL_DIR/jdmx-snapshot-temp.jar" "$INSTALL_DIR/jdmx.jar"
cp -f "$INSTALL_DIR/jdmx.jar" "$INSTALL_DIR/jdmx-snapshot-all.jar" 2>/dev/null || true
echo "[OK] Snapshot erfolgreich aktualisiert!"

if command -v java &> /dev/null; then
    echo "[*] Starte aktualisiertes jdmx..."
    nohup java -jar "$INSTALL_DIR/jdmx.jar" >/dev/null 2>&1 &
fi
