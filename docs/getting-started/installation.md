# Installation

Choose your operating system below to install **jdmx** quickly.

---

## Windows (One-Liner)

Open **PowerShell** and run:

```powershell
irm https://raw.githubusercontent.com/exitishere42/JDMX/main/install.ps1 | iex
```

The installer automatically:

1. Checks for Java 21 LTS (and installs Eclipse Temurin 21 via `winget` if missing).
2. Downloads the latest release JAR from GitHub.
3. Creates Start Menu and Desktop shortcuts with the jdmx icon.

---

## Linux (AppImage or Script)

Download the latest `-x86_64.AppImage` from the [GitHub Releases](https://github.com/exitishere42/JDMX/releases) page, make it executable, and run it:

```bash
chmod +x jdmx-*-x86_64.AppImage
./jdmx-*-x86_64.AppImage
```

Alternatively, use the bundled `install.sh` / `uninstall.sh` scripts from the release archive.

---

## Prerequisites for Building from Source

- **Java 21 LTS** (Eclipse Temurin recommended)
- **Apache Maven 3.9+**
- **Git**

See the [Developer Onboarding](dev/onboarding.md) guide for running jdmx from source.
