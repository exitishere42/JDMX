# Quick Start

Get your first DMX light running in five minutes.

---

## 1. Launch jdmx

Start `jdmx` from your Desktop/Start Menu shortcut (Windows) or AppImage (Linux).

## 2. Configure Your DMX Output

Open the **I/O Patch** tab (Tab 5):

1. Select **Universe 1**.
2. Choose your output device:
   - **Art-Net** for network nodes (default UDP port `6454`).
   - **USB2DMX** (`jusb2dmx`) for connected FTDI/JMS USB-to-DMX adapters.
   - **Loopback** for testing without hardware.
3. Verify the status indicator switches to **Active**.

## 3. Patch a Fixture

1. Open the **Stage** tab (Tab 1).
2. Use the **Fixture Patch Dialog** to add a fixture from a `.qxf` (QLC+) or `.gdtf` profile.
3. Set its **Universe** and **DMX start address** (1–512).

## 4. Test Your Light

- Select the fixture on the **2D Stage Canvas**.
- Adjust **Intensity**, **Color**, or **Pan/Tilt** in the bottom control dock.
- Switch to the **LightDesk** tab (Tab 2) to control raw DMX channels 1–512 directly.

!!! tip "Safe Blackout"
    Triggering **Blackout** zeroes intensity/dimmer channels (HTP) while preserving Pan/Tilt positions (LTP), so moving heads do not snap back to zero.
