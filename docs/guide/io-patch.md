# I/O Patch & Universes

The **I/O Patch** workspace tab (Tab 5) manages input and output routing for all 4 DMX universes in a QLC+-style layout.

---

## Features

- **4 Independent Universes:** Assign input and output drivers separately for Universe 1–4.
- **Dynamic Hardware Discovery:** Connected JMS USB2DMX PRO adapters and MIDI controllers are detected live and appear in the dropdown only while physically attached.
- **Visual Status Indicator:** Each universe shows an immediate **Active / Inactive** status.
- **Per-Universe Configuration:** Open the detail configuration dialog for any universe to fine-tune Art-Net targets, USB devices, or MIDI routing.

!!! note "Hot-plugging"
    If you plug in a USB-to-DMX adapter or MIDI controller after launching jdmx, reopen or refresh the I/O Patch view so live discovery picks up the new device.
