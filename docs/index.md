# jdmx

**Modular Desktop DMX512 Lighting Controller & Real-Time Stage Visualizer** built with Java 21 LTS and JavaFX 21.

---

## What is jdmx?

`jdmx` is a cross-platform lighting control workstation for live shows, stage performances, and venue lighting. It combines fixture management, a real-time 2D stage visualizer, a 512-channel fader desk, a multi-track show timeline, and native USB/Art-Net DMX hardware output in a single desktop application.

## Why use jdmx?

- **All-in-one workflow:** Control moving heads, LED pars, timelines, and hardware outputs without switching between separate tools.
- **Native hardware support:** Direct USB-to-DMX output via `jusb2dmx` (no Python bridge or COM-port lag) alongside Art-Net 4 (UDP 6454).
- **Cross-platform:** Runs reliably on both Windows and Linux.
- **Built for live shows:** 40 Hz DMX output loop, HTP/LTP merging, and blackout protection that keeps moving heads parked safely.

## Explore the documentation

| Section | Description |
| :--- | :--- |
| **[Installation](getting-started/installation.md)** | Install jdmx on Windows or Linux in under two minutes. |
| **[Quick Start](getting-started/quickstart.md)** | Patch your first fixture and send DMX output right away. |
| **[DMX Hardware Output](guide/hardware-output.md)** | Configure `jusb2dmx` USB adapters, Art-Net UDP, and loopback. |
| **[I/O Patch & Universes](guide/io-patch.md)** | Manage 4 universes with live hardware discovery. |
| **[Developer Guide](dev/onboarding.md)** | Architecture rules, TDD workflow, how-to recipes, and code map. |

!!! tip "Looking for German docs?"
    Switch to **Deutsch** using the language selector in the top bar or go directly to the [German Start Page](de/index.md).
