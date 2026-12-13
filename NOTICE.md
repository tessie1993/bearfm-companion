# Notices and attribution

This project is licensed under the **GNU General Public License, version 3**
(see `LICENSE`), because parts of it are ported from GPL-3.0 software.

## fm1-workbench-public

<https://github.com/thegiantsnail/fm1-workbench-public> (GPL-3.0)

- `app/src/main/kotlin/com/thefirmwarehub/fm1/domain/fm/Dx7.kt` is a Kotlin
  port of the workbench's `core/Dx7.kt`: the VCED parameter layout, names and
  limits, the 32 DX7 algorithm table, the parameter-change SysEx builder and
  the FM-1+VA brightness law.
- `domain/fm/VoiceLibrary.kt` uses that codec to generate a small factory bank
  from the DX7 INIT voice. No commercial voice bank is copied, sampled or
  redistributed.
- The live link's diff-based voice sending follows `core/Engine.kt`
  (`setVoice`) and `midi/Fm1Midi.kt`; the hardware notes about VCED dumps,
  CC 120/123 and the transpose field come from the workbench's `FINDINGS.md`.

## fm1-dock and Felucca

- The install protocol (`protocol/`, `hardware/FeluccaUpdater.kt`) is ported
  from <https://github.com/joakimeriksson/fm1-dock> (GPL-3.0) and its
  `tools/fm1_install.py`, itself built on
  <https://github.com/hugelton/Felucca> (GPL-3.0).
- Port-name matching, identity handshakes and the wire format follow the same
  projects.

## Trademarks

M-VAVE, JieLi and FM-1 are the property of their respective owners. This is an
independent companion app, not affiliated with or endorsed by M-VAVE. Flashing
firmware is at your own risk; the FM-1's bootloader lives in ROM, but a failed
install still needs a USB replug or a rescue boot.
