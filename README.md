# Firmware Hub — FM-1 companion app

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
  keyboard, edit a DX7 voice (algorithm diagram, feedback, tone, volume),
  mutate the patch with Dice, run a 16-step / 8-track sequencer with per-step
  ratchets and swing, play diatonic chord pads in any of ten scales, and send
  physics/fractal modulation (Lorenz, Clifford, a damped pendulum, a pair of
  entangled oscillators) to CC 1 and CC 74.

## The Studio

The Studio keeps **one** USB-MIDI link open for playing. Only one app can hold
the FM-1's input port, so the Device screen and the flasher close that link
before they probe or install; the Studio reconnects when you return to it.

Edits go out as DX7 parameter-change SysEx, not a full VCED dump: the FM-1
stalls for 20–450 ms on a dump, while single parameter messages apply to the
next note. A local mirror means only the parameters that actually changed are
sent. The voice, scale and modulation helpers are pure Kotlin
(`domain/fm`, `domain/music`, `domain/physics`) and are unit-tested without
a device.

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
    physics/      Lorenz / Clifford / pendulum / entanglement modulation
  data/         Room library, settings, marketplace client, downloads
  ui/           Material 3 screens: market, workbench, studio, library, device
    studio/       live link, keyboard, voice, sequencer, theory pads, scope
  assets/catalog/  engines, shells, marketplace (bundled, offline-ready)
```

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