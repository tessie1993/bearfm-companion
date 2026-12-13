# What the FM-1 firmware does with MIDI

Notes from reading the shipped firmware (`fm1-dock`, identical MIDI core in the
`bearfm` fork) and the workbench. This is the contract the Studio designs
against; the unit tests cover the app side, not the firmware.

## USB

- One class-compliant MIDI function, cable 0, 64-byte endpoints, one input and
  one output port. Android's `MidiManager` drives it without a driver.
- The descriptors expose no serial number and no per-interface name, so the
  port is named after the product string ("Felucca", "FM-1", "SMK-37") and
  several units cannot be told apart by descriptor alone.
- The same device also exposes a UAC1 capture interface; Android may list a USB
  audio input next to the MIDI port.

## Input (app → FM-1)

- Every channel message reaches the active module. A module without `midi()`
  only gets notes and CC; program change, bend and aftertouch are dropped.
- MIDI channel filtering and the channel-1 fold happen on the device only when
  the MIDI CH option is set; the factory default is ALL.
- CC7 is consumed as master volume when the `CC7 VOLUME` option is on, and
  aftertouch can be remapped to channel pressure, CC1 or CC74.
- Notes the app sends are not echoed back, so there is no loopback.

## Output (FM-1 → app)

- The module echoes the unit's own keys, or the host echoes them when LOCAL is
  off; either way the app receives them as normal notes. That is what lights up
  the on-screen keyboard and feeds the arpeggiator.
- Encoders can be enabled to send CC 74, 71, 73, 72 and the master knob CC 7.
- **No clock is generated** by the default modules. The app must be the clock
  master (`F8` / `FA` / `FB` / `FC`); Obervave follows it fully, CS1 uses it
  for delay/sub-osc tempo, Scintilla ignores it. FM106 is the only module that
  sends clock itself.
- There is no input echo, so the app's arpeggiator cannot be replaced by the
  optional PLAY stage: PLAY only receives the unit's own keys.

## SysEx safety

The firmware treats two short messages as commands:

| Message | Effect |
| --- | --- |
| `F0 22 24 35 7D F7` | reboot into the update loader |
| `F0 22 24 35 7F F7` | OTA / upgrade request |
| `F0 7D 48 42 …` | deploy/editor protocol, can write flash |

`LiveSession.raw()` refuses the first two outright. The app only ever sends
DX7 parameter-change SysEx (`F0 43 1n gg pp dd F7`) for voice edits; no user or
controller stream is forwarded to the device.

## Voice allocation

- CS1: 8 voices, 2 per note in unison (4 keys).
- Scintilla: 8 voices per layer, 1–2 layers.
- Obervave: 8 voice cards shared by four parts; mono/unison groups per part.
- SINE fallback: 4 voices.

Re-striking a sounding key allocates a new voice; note-off releases the oldest
voice for that key. An arpeggiator therefore has ~12 voices of headroom on the
stock engine before it starts stealing.

## References

- `fm1-dock` firmware: `firmware/src/usb.c`, `firmware/src/input.c`,
  `firmware/src/platform.c`, `firmware/src/ota.c`, `firmware/dock/dock.c`,
  `modules/*`.
- Workbench: `core/Play.kt` (arp modes, chord memory, scale locks),
  `core/Clock.kt` (clock follower), `FINDINGS.md`.
- `Felucca-Engines` is DSP only and has no MIDI code.
