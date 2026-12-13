# Firmware Hub — FM-1 companion app

[![Android CI](https://github.com/tessie1993/bearfm-companion/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/tessie1993/bearfm-companion/actions/workflows/android.yml)

An Android companion for the **M-VAVE FM-1** and its open-firmware family:
a marketplace of our own firmwares, a local library that flashes them to the
hardware, a Workbench that combines **engines inside a shell** — the same way
[Felucca](https://github.com/hugelton/Felucca) and
[fm1-dock](https://github.com/joakimeriksson/fm1-dock) compose sound — and a
live **Studio** that plays and edits the FM-1 over USB-MIDI.

Jetpack Compose + Material 3, adaptive (navigation bar on phones, navigation
rail on tablets and foldables), Navigation 3, Room, WorkManager, Hilt.

```
./gradlew :app:assembleDebug        # build
./gradlew :app:testDebugUnitTest    # protocol + composer tests
```

GitHub Actions runs the same pipeline with the Android CLI: describe the
project, build the debug APK, run the unit tests and analyse the APK. Locally,
run `scripts/ci.ps1` on Windows or `scripts/ci.sh` on macOS/Linux with the
[Android CLI](https://developer.android.com/tools/android-cli) on `PATH`. See
[`docs/ci.md`](docs/ci.md).

## What the app does

- **Marketplace** — our own hosting of firmwares for the FM-1. Open-source
  packages are mirrored unchanged and install in one tap; closed firmwares are
  link cards that send you to their maker. Downloads are WorkManager jobs with
  progress and retries; the list falls back to the bundled catalogue offline.
- **Library** — what is stored on the phone (downloads, your builds, imports).
  Each package is parsed and verified before it can be flashed.
- **Workbench** — pick a shell, bind an engine per track with its presets and
  parameters, set FX sends. The composer refuses what the real firmware would
  not run (an engine the shell was built without, a track out of range, a
  duplicate track, an override outside a descriptor's range, an image that
  outgrows the app area) and saves the result as a recipe package you can
  publish to the marketplace.
- **FM-1 (Device)** — connect over USB-MIDI, see the device identity and mode
  (running / update loader), fm1-dock's add-ons where they sit, live install
  progress, one-tap restore of the official V15, and the rescue path.
- **Studio** — a live surface for the instrument: connect, play the on-screen
  keyboard, edit a DX7 voice (algorithm diagram, spectral trail, a 3D wavetable,
  feedback, tone, volume), mutate the patch with Dice, run a 16-step / 8-track
  sequencer with per-step ratchets and swing, play diatonic chord pads in any of
  ten scales, and route LFOs, generative sources, the mod wheel and the physics
  field through a modular patch bay.
  **Play-along**: the FM-1's own keys light up the on-screen keyboard and feed
  an arpeggiator (six directions, 1–4 octaves, gate, latch) with chord memory,
  scale lock and MIDI clock out — so the hardware plays the app like a module.
  A **polyrhythm** ring sequencer orbits 3/4/5/7 pulses and plays a note per dot.
- **Groovebox** — a drum machine and performance surface, tabbed like the
  firmware: a 4×4 pad matrix (eight drums + eight diatonic chords) with macro
  knobs and an XY modulation pad, a 16-step / eight-lane sequencer with
  euclidean fills, undo/redo and four pattern slots, and an eight-strip mixer
  (level, pan, tone) over the same live link. Any MIDI device can drive the
  link; an FM-1 is preferred when present.

## The Studio

The Studio keeps **one** USB-MIDI link open for playing and parses the incoming
byte stream itself (`protocol/MidiStream.kt`): USB packets do not line up with
MIDI messages and the FM-1 uses running status, so a packet-at-a-time parser
would drop notes. Notes the FM-1 sends are reported as hardware-held keys;
anything the app plays goes out on channel 9, leaving the hardware's own
keyboard on channel 1 and the sequencer's eight tracks on channels 1–8.

The **Play** card turns the hardware into a modular controller: press the
FM-1's keys and the arpeggiator cycles them in the selected direction, over up
to four octaves, with gate, latch and tempo taken from the Studio. Chord memory
stacks a diatonic triad, seventh, power or octave chord on every key, and scale
lock folds both the keys and the chords into the selected mode. Clock out sends
24 PPQ plus start/stop for gear that follows the Studio.

The **patch bay** is a set of four cables: each takes LFO 1, LFO 2, the physics
field, the FM-1's mod wheel, a cellular automaton, a strange attractor or a
euclidean gate and sends it, at a chosen depth, to a MIDI CC (modulation,
brightness, volume or feedback). Built-in patches load a whole cable set with
its LFO shapes, and a **motion recorder** captures one knob gesture and loops it
back out as CC 1, like recording a knob move in a modular rack.

Edits go out as DX7 parameter-change SysEx, not a full VCED dump: the FM-1
stalls for 20–450 ms on a dump, while single parameter messages apply to the
next note. A local mirror means only the parameters that actually changed are
sent. The voice, scale, play-along, generative and modulation helpers are pure
Kotlin (`domain/fm`, `domain/music`, `domain/physics`, `domain/play`,
`domain/generative`, `domain/motion`, `domain/patch`) and are unit-tested
without a device.


## The update protocol (`protocol/`, `hardware/`)

Ported from the reference implementation `fm1-dock/tools/fm1_install.py` and
the firmware's `src/ota.c`; the unit tests pin the wire format against it.

- **Transport**: the FM-1 is class-compliant USB-MIDI, so the platform
  `android.media.midi` drives it — no drivers, like the web installer's USB
  port. Only ports whose name belongs to the FM-1 / SMK-37 family are probed.
- **Wire format**: SysEx with 7-bit packing; read requests from the device
  answered by the host; identities `FM-1_906` / `ota-FM-1_906`.
- **Package**: `.fwsc` — 20 marker bytes carry the identity, the logical image
  is the file without them; CRC-16/XMODEM header and per-file checks, the ENC
  stream cipher, the SFC cipher of the app area for board detection.
- **Install**: check (running firmware reads parts, enters the loader) → write
  (loader reads the whole image) → reboot → verify the reported identity.
  A device already in update mode resumes with only the write.
- **Safety first**: the board layout is read from the package itself (an FM-1
  image is never written to an SMK-37), another firmware's loader is refused,
  and fm1-dock's add-ons are asked first — a package that would reach them is
  refused before a single byte is sent.

## Layout

```
app/src/main/kotlin/com/thefirmwarehub/fm1/
  protocol/     the wire format and the .fwsc package (no Android imports)
  hardware/     USB-MIDI transport, updater state machine, flash controller,
                LiveSession (the Studio's note/CC/voice link)
  domain/       catalog + build models, ShellComposer
    fm/           DX7 VCED codec, 32 algorithms, generated voice bank
    music/        scales, chords, quantisation, note names
    play/         arp cycles, chord memory, scale lock, patch-bay maths
    groove/       drum lanes, euclidean rhythms, pattern dice
    generative/   cellular automata, strange attractors, euclidean gates
    motion/       knob-gesture recorder that loops into CC
    patch/        serializable patch library with built-in presets
    physics/      Lorenz / Clifford / pendulum / entanglement modulation
  data/         Room library, settings, marketplace client, downloads
  ui/           Material 3 screens: market, workbench, studio, groovebox,
                library, device
    studio/       FM-1 rack: live link, keyboard, play-along, sequencer, theory,
                  patch bay, firmware-style modules
    groove/       drum machine: eight GM lanes, 16 steps, euclid, pads
  assets/catalog/  engines, shells, marketplace (bundled, offline-ready)
```

The firmware side of that contract — which MIDI the FM-1 parses, which it
sends, the two loader SysEx messages the app refuses, and the voice counts —
is written up in [`docs/firmware-midi.md`](docs/firmware-midi.md).

## Notes

- The Workbench produces a **recipe package**; the marketplace hosting compiles
  recipes into firmware, and the built package then installs like any other.
- `BuildConfig.MARKETPLACE_URL` points at our own hosting by default; point it
  at your server for a private marketplace.
- The FM-1's bootloader lives in ROM: nothing here can brick one. Back to
  official V15, or rescue, always brings it back.
- **Licence**: GPL-3.0. The DX7 codec, the FM-1's parameter quirks and the
  install protocol are ported from GPL-3.0 projects; see `NOTICE.md` for the
  attribution. No commercial voice bank is included — the Studio's presets are
  generated from the DX7 INIT voice.
- **Design references**: the FM-1 community's tools informed the interaction
  design (not the code): Lupe (`sgerstl/fm1-ipad`), SLOOP for FM-1
  (`jahlib/sloop-fm1-go`), EFM Rack, the FM-1 Emulator and the firmware's own
  screen language. All are GPL-3.0 or open-licensed; check them out.