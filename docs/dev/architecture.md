# Architecture

This document outlines the internal timing model, threading, DMX512 mixing rules, and network protocol used in **jdmx**.

---

## 1. DMX512 Timing & Threading Model

```mermaid
flowchart TD
    subgraph UI_Thread ["JavaFX Application Thread (60 FPS)"]
        A["User Interaction<br/>(Sliders, 2D XY-Pad, Keyboard)"]
        B["Timeline Canvas Redraw<br/>(Playhead, Waveform, Grid)"]
    end

    subgraph Service_Layer ["Service Layer (Thread-Safe)"]
        C["DmxService<br/>setChannel() / setFixtureValue()"]
        D["TimelineService<br/>(25ms Scheduled Clock)"]
    end

    subgraph Core_Engine ["DMX Core Engine (40 Hz Loop)"]
        E["DmxUniverse Buffer<br/>(int[513] Channels 1-512)"]
        F["DmxEngine Loop<br/>(Every 25.0 ms)"]
    end

    subgraph Hardware_Outputs ["Output Drivers (Non-Blocking)"]
        G["ArtNetSender<br/>(UDP Port 6454)"]
        H["jusb2dmx Driver<br/>(FTDI / JNA)"]
    end

    A -->|Calls| C
    C -->|Thread-Safe Buffer| E
    F -->|Reads Snapshot| E
    F -->|Sends Frame| G
    F -->|Sends Frame| H
    D -->|Platform.runLater| B
```

### The 40 Hz DMX Loop

`DmxEngine` uses a `ScheduledExecutorService` running strictly every **25 ms** (40 Hz). Even under heavy UI load, DMX frames continue transmitting reliably to all active Art-Net and USB outputs.

---

## 2. Mixing Rules: HTP, LTP & 16-Bit Pan/Tilt

### HTP (Highest Takes Precedence) — Dimmer / Intensity

When multiple sources control the same intensity channel, the higher value wins:

```text
DMX_Out = max(Value_A, Value_B)
```

### LTP (Latest Takes Precedence) — Pan, Tilt, Color, Gobo, Shutter

The most recent command wins. **Blackout and Grand Master never zero Pan or Tilt channels**, keeping moving heads safely parked at their current position.

### 16-Bit Pan/Tilt Resolution

Moving heads combine two consecutive DMX channels (MSB coarse + LSB fine):

```text
DMX_16 = round(normalized * 65535)
Coarse = (DMX_16 >> 8) & 0xFF
Fine   = DMX_16 & 0xFF
```

---

## 3. Art-Net UDP Protocol

- **Port:** `6454` (`0x1936`)
- **OpCode:** `OpOutput` (`0x5000`, sent little-endian as `0x00 0x50`)
- **Header:** `Art-Net\0` (8 bytes) followed by OpCode and Protocol Version 14.
