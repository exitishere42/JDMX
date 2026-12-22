# DMX Hardware Output

`jdmx` supports three DMX512 output modes simultaneously across 4 universes:

1. **Native USB-to-DMX (`jusb2dmx`)**
2. **Art-Net UDP (Port 6454)**
3. **Virtual Loopback**

---

## Native USB-to-DMX (`jusb2dmx`)

`jdmx` integrates the cross-platform pure-Java library **`jusb2dmx`** (`de.exit.jusb2dmx:jusb2dmx:1.0.0`) via JNA.

### Supported Hardware

- FTDI FT232R-based USB-to-DMX interfaces
- **JMS USB to DMX PRO**
- OpenDMX-compatible adapters

### Why `jusb2dmx`?

- **Direct low-level timing:** Sends proper DMX Break, Mark-After-Break (MAB), and all 512 channels.
- **No external runtimes:** Runs without Python subprocesses, C compilers, or COM-port wrapper overhead.
- **Cross-platform:** Works natively on Windows and Linux.

---

## Art-Net UDP (Port 6454)

Standard Ethernet DMX512 output using Art-Net `OpOutput` (`0x5000`) packets:

- **Default Port:** `6454` (`0x1936`)
- **Addressing:** Supports both broadcast and unicast targets per universe.
- **Refresh Rate:** Fixed **40 Hz** output loop (every `25 ms`).

---

## Virtual Loopback

Use Loopback when building shows, testing timelines, or verifying fixtures without physical DMX hardware connected.
