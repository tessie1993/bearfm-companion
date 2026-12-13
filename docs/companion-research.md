# Companion-app landscape and UI ideas

What other M-VAVE FM-1 companions do, and what this app should borrow next.
Researched from the projects' own docs and live sites (December 2026).

## The ecosystem

| Project | Platform | What it is |
| --- | --- | --- |
| [Lupe (`sgerstl/fm1-ipad`)](https://github.com/sgerstl/fm1-ipad) | iPad, iPhone, Android | Pads / Edit / Timeline / Mix over Skiff and SLOOP; projects on the phone; demo FM-1. |
| [SLOOP Go (`jahlib/sloop-fm1-go`)](https://github.com/jahlib/sloop-fm1-go) | Android | Full SLOOP editor: song order, live page, sampler, USB-audio recorder, FM6 banks. |
| [FM-1 Companion Suite (`bit-wmike/fm1-companion`)](https://github.com/bit-wmike/fm1-companion) | Linux desktop | Overview, backups, installation plans, firmware catalog, Studio twins, recovery, MIDI tools. |
| [EFM Rack](https://efmrack.com/) | VCV Rack | Dual engine slots, routing matrix, knob-move recording, 100 firmware engines. |
| [FM-1 Emulator (`briksquared/fm1-emulator`)](https://github.com/briksquared/fm1-emulator) | Desktop | Runs `.fwsc` firmwares offline; firmware catalog, themes, patch bay. |
| [Expander](https://www.oficinadesonido.com/) | Hardware | Firmware switching, song library, 3 MIDI outs, clock profiles. |
| [The Firmware Hub](https://fm1-editor.com/firmware/) | Web | Open-source firmware catalog (also this app's marketplace). |

## What they get right

### Lupe - interaction design
- Pads change **shape by state**: playing is a full pill, everything else a
  rounded card; the shape springs when it changes.
- **Hold vs drag arbitration**: a press past the slop is a swipe, a still hold
  opens a menu, a tap stays a tap.
- **Edge wells** while dragging: clear/delete at the top, duplicate left, edit
  right, cancel at the bottom.
- **Message strip**: one place for refusals, undo and confirmations, with fixed
  lifetimes; destructive actions confirm **in place**, never in a system dialog.
- Edit grows out of the pad it was opened from; the step panel pages 8 steps at
  a time with a 16-cell minimap and a Follow toggle.
- Projects live on the phone (and in the FM-1's four slots); a safety copy is
  taken before opening over unsaved work.
- Auto-opens on USB attach and reconnects after sleep.

### Companion Suite - trust and overview
- An **Overview page**: the connected unit, firmware, backup status, memory,
  projects and the most-used actions.
- An **installation plan** before any flash: every step with its risk, what will
  be lost, and whether that kind of install has ever run on real hardware,
  behind an explicit confirmation.
- One **"Back to ..."** button for every way back (last flash backup, SLOOP 3,
  Felucca-family firmware, original V15).
- **Hardware revisions matter**: newer FM-1 units (logo on the front) use a
  different flash chip; a firmware written for the old chip can brick the
  update path. The app keeps a table of the first version of each firmware that
  knows the chip and refuses unsafe installs.
- Device profiles for several FM-1s, with firmware history.
- **Demo mode** (`--demo`) with simulated devices so the UI works with no
  hardware.
- Firmware catalog with search/filters, and a simulator to try one before
  installing.

### EFM Rack / VCV - sound design
- Two engine slots with a crossfader, per-slot level and pan.
- A **routing matrix**: any input to any parameter, with bipolar amounts.
- **Knob-move recording**: hold a knob, perform, release; the move loops.
- Patch cables as the primary interaction, not a settings list.

## Ideas for this app, ranked

| # | Idea | Effort | Why |
| --- | --- | --- | --- |
| 1 | **Installation plan** before flashing (steps, risk, what is lost, tested-on-hardware line, confirmation) | S | The flasher is the riskiest feature; the plan is mostly UI over data we have. |
| 2 | **Hardware revision warning** in the Device screen (newer FM-1, different flash chip) | S | Prevents a real class of dead units; needs the chip table from the firmware docs. |
| 3 | **Demo mode** (simulated connected FM-1 behind a flag) | S | Lets every screen be tried and previewed without hardware; useful for screenshots and CI. |
| 4 | **Auto-open / reconnect on USB attach** (intent filter + rescan on resume) | M | The FM-1 is the reason to open the app. |
| 5 | **Message strip + in-place confirm** shared by all screens | M | Replaces ad-hoc snackbars and alerts. |
| 6 | **Overview dashboard** as the first Studio card | M | One glance at link, voice, clock, patch and pattern state. |
| 7 | **Persist pattern slots and patches** (DataStore/Room instead of memory) | M | The slots exist; they should survive a restart. |
| 8 | **Arranger timeline** for chaining the four pattern slots | L | The last big DAW surface from the mockups. |
| 9 | **Editor protocol** `F0 7D 46 4C` for Skiff/SLOOP | XL | Unlocks everything Lupe can do, but only on editor firmwares; must be feature-detected. |
| 10 | **USB-audio recording / sampler** | XL | The FM-1 exposes a UAC1 capture interface; record and slice on the phone. |

## Look and feel notes

- Dark rack panels with one accent hue per module, monospace values, thin
  borders and small status LEDs read as "hardware companion", not as a generic
  Material app.
- Minimum readable label size is ~10sp; 7-9sp labels fail at a glance and at
  large font scales.
- Full-strength accents pass contrast on the panel; dimmed derivatives do not.
  Keep muted text at `#9AA9B5` or brighter.
- Motion: state changes 150 ms, finger-following instant, panels 200-300 ms;
  honour the system animator scale (no infinite animation when it is off).
- Meters should show real activity, not a fixed animation while "playing".
