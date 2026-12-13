# FM-1 Studio & Groovebox — UI polish audit

Scope: `Fm1Style.kt`, `StudioScreen.kt`, `StudioWidgets.kt` (Studio) and
`GrooveboxScreen.kt`, against `ui/theme/Color.kt` / `Theme.kt`.
Method: source review plus computed WCAG 2.x contrast ratios (relative luminance,
alpha-blended effective colours over `Panel #10161D` / `PanelRaised #161E27` /
`Ground #0A0E13`). No files were changed for this audit; every fix below is a
concrete patch snippet, not a rewrite.

What's already good, and should survive any polish pass:

- Full-strength accents on `Panel` all pass AA for text: Cyan 10.1:1, Teal 9.8:1,
  Green 9.5:1, Amber 8.5:1, Blue 7.2:1, Magenta 6.9:1, Violet 6.7:1, Red 6.6:1.
  `Text #DCE6EC` on `Panel` is 14.4:1.
- `Fm1Scheme` (Studio/Groovebox-local `MaterialTheme(colorScheme = Fm1Scheme)`)
  keeps the firmware identity regardless of wallpaper/dynamic colour — deliberate
  and correct for a hardware-companion surface.
- Transport in the Groovebox is the model the rest should copy: one accent
  (Amber) for the whole card, big labelled knobs, monospace readouts.
- Text labels exist next to most colour coding (track names, drum shorts, pill
  text, cable rows), MatrixPads are 56dp tall, and the Studio step-grid mute
  *does* carry a content description. The failures below are mostly where a
  pattern was applied in one place and not its copy elsewhere.

---

## Top 10 (do these first)

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | High | Groovebox step cells are ~14×16dp touch targets; the mute dot is 8dp; S/E buttons ~28dp | `GrooveboxScreen.kt` → `DrumRow` |
| 2 | High | `TinyButton` is ~28dp tall, has no selected state in semantics, and is used for tabs, Play/Stop, modes, ports | `StudioWidgets.kt` → `TinyButton` |
| 3 | High | Knobs, faders, XY pad, quantum dial and piano are drag-only Canvases: invisible to TalkBack and keyboard users | `Fm1Style.kt` → `FmKnob`, `FaderMeter`; `StudioWidgets.kt` → `Piano`, `QuantumDial`; `GrooveboxScreen.kt` → `XyPad` |
| 4 | High | Colour-only state everywhere it matters: selected chips/buttons, step on/off, current step, muted tracks | `TinyButton`, `StepGrid`, `DrumRow`, `MatrixPad` |
| 5 | High | `Wavetable3D` (9s) and `SpectralTrail` (3.6s) loop forever, run off-screen, and ignore reduced-motion | `Fm1Style.kt` → `Wavetable3D`; `StudioWidgets.kt` → `SpectralTrail` |
| 6 | High | Alpha-derivative text fails 4.5:1: muted labels 1.9:1, patch-field labels 3.5:1 at 7sp, white-on-cyan carrier numbers 1.8:1, unselected `TinyButton` 4.0–4.4:1 | `Fm1Style.kt` → `Fm1.TextDim`, `PatchField`; `StudioWidgets.kt` → `StepGrid`, `AlgorithmDiagram`, `TinyButton` |
| 7 | Medium | Card subtitles carry essential state (BPM, arp mode, last pad, route count) in 9sp single-line ellipsis — silently truncated on phones and at large font scale | `Fm1Style.kt` → `ModuleCard` |
| 8 | Medium | The same Running/Stopped pill means linked, playing, arp on, mod on, recording and looping; Red means error, disconnected, Stop and recording | `Fm1Style.kt` → `StatusPill`; all `ModuleCard` call sites |
| 9 | Medium | Groovebox `TabBar` sits *inside* the scrolling column, so switching tabs means scrolling back to the top first | `GrooveboxScreen.kt` → `GrooveboxScreen` |
| 10 | Medium | 600–839dp devices (small tablets, landscape phones, foldables) get one stretched column; ≥840dp columns are independent scroll traps | `StudioScreen.kt`/`GrooveboxScreen.kt` → `maxWidth >= 840.dp` branches |

---

## 1. Visual hierarchy and density

### 1.1 Every card shouts at the same volume — **Medium**

Why it matters: Connection is the gating task (nothing works until linked), yet
its header is identical in weight to Theory and Physics. When disconnected, the
user's eye has no cue for where to act; instead the TopAppBar red dot and the
card's Teal "Stopped" pill argue with each other (see §2.5).

Fix — give `ModuleCard` an optional emphasis border and use it only for the
un-linked Link card (`Fm1Style.kt` → `ModuleCard`, `StudioScreen.kt` →
`ConnectionCard`, `GrooveboxScreen.kt` → `LinkCard`):

```diff
 fun ModuleCard(
     ...
+    borderColor: Color = Fm1.Line,
     ...
 ) {
     Surface(
         ...
-        border = BorderStroke(1.dp, Fm1.Line),
+        border = BorderStroke(1.dp, borderColor),
     )
```
```diff
 // ConnectionCard / LinkCard
 ModuleCard(
     ...
     running = ui.connected,
+    borderColor = if (ui.connected) Fm1.Line else Fm1.Teal.copy(alpha = 0.55f),
 )
```

### 1.2 Accent overload inside cards — **Medium**

Why it matters: colour currently implies grouping that doesn't exist. In
`VoiceCard` four unrelated knobs are Cyan/Magenta/Teal/Amber; in `PlayCard` one
column stacks Magenta (latch), Cyan (scale lock), Amber (clock) under Magenta
knobs above a Teal chord row. Users will read hue as category. The rainbow
header gradient (`accent.copy(alpha = 0.08f)` on every card) further flattens
the rack into stripes. Reserve hue for the card; make controls neutral unless
the hue is the card's own.

Fix (`StudioScreen.kt` → `VoiceCard`, `PlayCard`; `Fm1Style.kt` → `ModuleCard`):

```diff
-FmKnob("alg", ..., accent = Fm1.Cyan)
-FmKnob("fb", ..., accent = Fm1.Magenta)
-FmKnob("tone", ..., accent = Fm1.Teal)
-FmKnob("vol", ..., accent = Fm1.Amber)
+FmKnob("alg", ..., accent = Fm1.Cyan)
+FmKnob("fb", ..., accent = Fm1.Cyan)   // keep Magenta only if fb is cross-linked to LFO
+FmKnob("tone", ..., accent = Fm1.Cyan)
+FmKnob("vol", ..., accent = Fm1.Cyan)
```
```diff
 TinyButton(..., accent = if (ui.latch) Fm1.Magenta else Fm1.TextDim)
-TinyButton(..., accent = if (ui.scaleLock) Fm1.Cyan else Fm1.TextDim)
-TinyButton(..., accent = if (ui.clockOut) Fm1.Amber else Fm1.TextDim)
+TinyButton(..., accent = if (ui.scaleLock) Fm1.Magenta else Fm1.TextDim)
+TinyButton(..., accent = if (ui.clockOut) Fm1.Magenta else Fm1.TextDim)
```
```diff
 // ModuleCard backdrop gradient: neutralise, keep the 9dp header square as the hue cue
-listOf(accent.copy(alpha = 0.08f), Color.Transparent, Color.Transparent)
+listOf(accent.copy(alpha = 0.04f), Color.Transparent, Color.Transparent)
```

### 1.3 Sub-10sp type is the de-facto scale — **High** (legibility; see also §3.4)

Why it matters: 7–9sp is used for subtitles, knob labels/values, pill text,
patch-field labels, pad captions, meter numbers and the quantum-dial caption.
Explicit `fontSize` overrides also bypass the `Typography` in `Theme.kt`, so
there is no single scale to tune. At 7sp, even AA-passing colours (see §2) are
unreadable for many users, and Paint-drawn Canvas text does not grow its
allotted space — it just overlaps.

Fix — one mechanical pass, minimum 10sp for anything a user must read
(`Fm1Style.kt` → `ModuleCard`, `StatusPill`, `FmKnob`, `PatchField`):

```diff
 // ModuleCard subtitle
-style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = Fm1.TextDim
+style = MaterialTheme.typography.labelSmall, fontSize = 11.sp, color = Fm1.TextDim
 // StatusPill
-fontSize = 8.sp
+fontSize = 10.sp
 // FmKnob label / value
-fontSize = 8.sp   // label
+fontSize = 10.sp
-fontSize = 9.sp   // value
+fontSize = 11.sp
 // PatchField native paint
-paint.textSize = 7.sp.toPx()
-paint.color = Color.argb(190, 124, 139, 150)
+paint.textSize = 9.sp.toPx()
+paint.color = Color.argb(235, 154, 169, 181)   // ≈ new TextDim, see §2.2 — 7sp→9sp also needs the 34.dp jack inset widened to 40.dp
```
And in `GrooveboxScreen.kt` → `MatrixPad` delete the unexplained micro-captions
("P" / "M/S" at 7sp in the pad corners — no legend exists anywhere):

```diff
-Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
-    Text("P", fontSize = 7.sp, color = Fm1.TextDim)
-    Text("M/S", fontSize = 7.sp, color = Fm1.TextDim)
-}
+Spacer(Modifier.height(2.dp))
```

### 1.4 Spacing and radius rhythm is ad-hoc — **Low**

Why it matters: 2/3/4/5/6/7/8/10/12/14/dp all appear; screen padding is 12dp
but inter-card gaps are 10dp, so card edges don't align to one grid; card
radius is 10dp, `TinyButton` 9dp, pads 6dp, legacy `StudioCard` 18dp. Nothing
breaks, but the "hardware rack" impression depends on this regularity.

Fix (`StudioScreen.kt` → both scroll branches; `StudioWidgets.kt` →
`TinyButton`):

```diff
-verticalArrangement = Arrangement.spacedBy(10.dp)   // ×3 branches, both screens
+verticalArrangement = Arrangement.spacedBy(12.dp)
```
```diff
 // TinyButton: align with MatrixPad/pad radius token (6dp)
-.clip(RoundedCornerShape(9.dp))
+.clip(RoundedCornerShape(6.dp))
-shape = RoundedCornerShape(9.dp)
+shape = RoundedCornerShape(6.dp)
```
Chip rows (`Arrangement.spacedBy(4.dp)` in ~10 places) → `6.dp` to match the
port row; do it as a file-wide replace in `StudioScreen.kt`/`GrooveboxScreen.kt`
except `DrumRow`/`ChannelStrip` (see §3).

### 1.5 Dead legacy widgets are a second design system — **Low**

Why it matters: `StudioCard` (18dp radius, 14dp padding, accent-coloured title)
and `Knob` (58dp) in `StudioWidgets.kt` have no callers — both screens use
`ModuleCard`/`FmKnob`. They will be copied by the next feature and drift.
`TrackColors` in `StudioScreen.kt` also re-declares Cyan by hex and adds three
off-palette hues (`#7C5CFF`, `#A3E635`, `#FB7185`); `#7C5CFF` on `Panel` is
only 4.2:1 as text, unlike every `Fm1` accent.

Fix: delete `StudioCard` and `Knob` from `StudioWidgets.kt`; in
`StudioScreen.kt` → `TrackColors` reuse palette values:

```diff
 private val TrackColors = listOf(
-    Color(0xFF22D3EE), Color(0xFF7C5CFF), Color(0xFFF472B6), Color(0xFFF59E0B),
-    Color(0xFF34D399), Color(0xFF60A5FA), Color(0xFFA3E635), Color(0xFFFB7185),
+    Fm1.Cyan, Fm1.Violet, Fm1.Magenta, Fm1.Amber,
+    Fm1.Green, Fm1.Blue, Fm1.Teal, Fm1.Red,
 )
```
(and delete the now-unused `import androidx.compose.ui.graphics.Color` if no
other use remains in that file).

---

## 2. Colour

### 2.1 Contrast results — **High** where flagged

Computed ratios (text colour on effective background). AA normal text needs
4.5:1; large text (≥14sp bold / 18sp) needs 3:1; essential graphics 3:1.

| Pair | Ratio | Verdict |
|---|---|---|
| `Text` on Panel / PanelRaised | 14.4 / 13.3 | Pass |
| Accents (full strength) on Panel | 6.6–10.1 | Pass |
| `TextDim #7C8B96` on Panel | 5.2 | Pass, thin margin at 8–9sp |
| `TextDim` on PanelRaised | 4.8 | Pass barely; fails on its own tinted button bg (below) |
| Unselected `TinyButton`: TextDim text on TextDim @14% bg, over Panel / PanelRaised | 4.4 / 4.0 | **Fail** |
| Muted track name: TextDim @40% (`StepGrid`) | 1.9 | **Fail** |
| Patch-field labels: argb(190) TextDim at 7sp | 3.5 | **Fail** (small text) |
| Carrier numbers: White on Cyan / Teal (`AlgorithmDiagram`) | 1.8 / 1.9 | **Fail** |
| Piano "C" labels: argb(150) ink on cream keys | 3.9 | **Fail** (8sp) |
| Disabled `TinyButton` text (accent @40% on accent @5%) | 1.8–2.4 | Fail (WCAG exempts disabled, still hard to operate) |
| Knob unlit ticks / unlit meter segments: `Line` on Panel | 1.3 | Fail as *essential graphic* if relied on without the numeric value — the value text saves this, see §2.3 |
| QuantumDial unselected arcs (@18–28%) | 1.9 | Decorative-ish; selected arc is full accent, acceptable |
| `7C5CFF` (legacy `TrackColors[1]`) on Panel | 4.2 | **Fail** as text |
| Red error text on Panel (`Fm1.Red`) | 6.6 | Pass |

### 2.2 Raise `TextDim` once, fix four failures at a stroke — **High**

Why it matters: `TextDim` is the unselected/disabled/caption colour for the
whole rack. `#7C8B96` → `#9AA9B5` lifts Panel to 7.6:1, PanelRaised to 7.0:1,
and the unselected-`TinyButton` pair to 5.5:1 — all pass, still visibly dimmer
than `Text`. Muted/alphas still need the floor fix in §2.4, since they compound.

Fix (`Fm1Style.kt` → `object Fm1`):

```diff
-val TextDim = Color(0xFF7C8B96)
+val TextDim = Color(0xFF9AA9B5)
```

Carrier numbers (`StudioWidgets.kt` → `AlgorithmDiagram`): dark ink on the
bright carrier fill passes for every accent (6.2–9.3:1) where white fails:

```diff
-paint.color = if (carrier) Color.WHITE else onSurfaceVariant.toArgbCompat()
+paint.color = if (carrier) Color(0xFF00212A).toArgbCompat() else onSurfaceVariant.toArgbCompat()
```
(`Color.toArgbCompat()` already exists at the bottom of `StudioWidgets.kt`.)

Piano labels (`StudioWidgets.kt` → `Piano`): raise alpha so the blend passes:

```diff
-whitePaint.color = Color.argb(150, 40, 32, 52)
+whitePaint.color = Color.argb(196, 40, 32, 52)
```

### 2.3 `Line` as information — **Medium**

Why it matters: unlit knob ticks, unlit LED segments, quantum-dial
unselected wedges and the Groovebox mute dot are all `Line #1F2B36`
(1.2–1.3:1 on Panel). Where a numeric/textual equivalent exists (knob value,
LED count) this is fine; where the dot *is* the mute indicator
(`DrumRow`, §2.4) it is not.

Fix: keep `Line` for decoration, but brighten only the state-bearing uses —
the mute dot in `GrooveboxScreen.kt` → `DrumRow` (§2.4) and the unlit ticks in
`Fm1Style.kt` → `FmKnob` if you want the ring readable without the value:

```diff
 // FmKnob tick ring, unlit arm
-color = if (lit) accent.copy(alpha = 0.85f) else Fm1.Line
+color = if (lit) accent.copy(alpha = 0.85f) else Fm1.TextDim.copy(alpha = 0.35f)
```

### 2.4 Colour-only state (also §3.3) — **High**

Instances: `TinyButton` selected = hue change only (same bg alpha, same
border alpha, text-only difference); step on/off = fill only; current step =
1dp border in track colour (`StepGrid`) or a slightly lighter fill
(`DrumRow`); muted = dimmed fill (`color.copy(alpha = 0.15f)` looks "off");
solo `S` = text hue only; pad selected = border alpha 0.4→0.9 + tint.

Fixes that add a non-colour channel without visual redesign:

`StudioWidgets.kt` → `TinyButton` — selected also gets a filled background,
and state goes into semantics (full patch in §3.1):

```diff
-color = accent.copy(alpha = if (enabled) 0.14f else 0.05f)
+color = accent.copy(alpha = when { !enabled -> 0.05f; selected -> 0.30f; else -> 0.14f })
```

`StudioWidgets.kt` → `StepGrid` — current step: 2dp border plus a top tick;
muted-on steps get a hollow treatment distinct from off:

```diff
-.border(width = if (step == currentStep) 1.dp else 0.dp, ...)
+.border(width = if (step == currentStep) 2.dp else 0.dp, ...)
```
```diff
 // muted label: stop compounding alpha on an already-dim colour
-color = if (track.mute) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
+color = if (track.mute) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
         else MaterialTheme.colorScheme.onSurface
```
(0.75 alpha of the *new* TextDim ≈ 3.5:1+ — still decorative, but paired with
the VolumeOff icon and the row semantics in §3.3 it no longer carries state
alone. If you want it fully AA, drop the alpha entirely and rely on the icon.)

`GrooveboxScreen.kt` → `DrumRow` — mute dot becomes a labelled toggle with a
shape change (full target-size fix in §3.1); at minimum:

```diff
-Box(Modifier.size(8.dp).background(if (track.mute) Fm1.Line else color, CircleShape)
-    .clickable { onMute() })
+Box(
+    Modifier.size(32.dp).clickable(onClick = onMute)  // touch area; visual dot stays centred
+        .semantics { stateDescription = if (track.mute) "Muted" else "Audible"; role = Role.Switch },
+    contentAlignment = Alignment.Center,
+) {
+    Box(Modifier.size(8.dp).background(if (track.mute) Fm1.Line else color, CircleShape))
+}
```

### 2.5 State-colour semantics are overloaded — **Medium**

Why it matters: one pill, five meanings; one hue, three meanings.

- `StatusPill(running)` renders "Running/Stopped" for: linked
  (`ConnectionCard`, `VoiceCard`, `KeyboardCard`, `MixerCard`), arp on
  (`PlayCard`), mod on (`LfoCard`, `PatchBayCard`, `PhysicsCard`), and
  recording-*or*-looping (`MotionCard`). "Stopped" for "not USB-linked" reads
  as a transport state.
- Red = error text **and** disconnected TopAppBar dot **and** the Stop
  `TinyButton` **and** recording. Stopping playback is a normal action, not an
  error; disconnecting is not an error either.
- PANIC (all-notes-off, the one destructive action) is styled as a plain Cyan
  `TextButton` — same colour as a primary action, no affordance that it silences
  the synth.

Fix — pass the existing-but-unused `runningLabel` (`Fm1Style.kt` →
`ModuleCard` already forwards it), recolour transport Stop, and make PANIC
read as destructive-but-instant (no confirmation dialog: panic must be
immediate; the *styling* is the fix):

```diff
 // StudioScreen.kt ConnectionCard
-ModuleCard(..., running = ui.connected)
+ModuleCard(..., running = ui.connected, runningLabel = "Linked")
 // StudioScreen.kt SequencerCard / GrooveboxScreen.kt TransportCard
-TinyButton(if (ui.playing) "Stop" else "Play", accent = if (ui.playing) Fm1.Red else Fm1.Teal)
+TinyButton(if (ui.playing) "Stop" else "Play", accent = if (ui.playing) Fm1.Amber else Fm1.Teal)
 // StudioScreen.kt PlayCard / LfoCard / PatchBayCard / MotionCard
-running = ui.arpOn            →  runningLabel = "Arp"
-running = ui.modOn            →  runningLabel = "Mod"
-running = ui.motionLooping || ui.motionRecording
+running = ui.motionLooping, runningLabel = if (ui.motionRecording) "Rec" else "Loop"
```
```diff
 // StudioScreen.kt + GrooveboxScreen.kt TopAppBar actions (both copies)
-Dot(if (ui.connected) Fm1.Teal else Fm1.Red, 8.dp)
+Dot(if (ui.connected) Fm1.Teal else Fm1.Amber, 8.dp)
 TextButton(onClick = { vm.panic() }, enabled = ui.connected) {
-    Text("PANIC", ..., color = Fm1.Cyan)
+    Text("PANIC", ..., color = Fm1.Red,
+        modifier = Modifier.semantics { contentDescription = "Panic: stop all notes" })
 }
```
Also add the missing `onError` to `Fm1Scheme` (`Fm1Style.kt`) so error-role
containers don't fall back to M3 defaults over the near-black ground:

```diff
     error = Fm1.Red,
+    onError = Color(0xFF2A0A0A),
+    errorContainer = Color(0xFF450A0A),
+    onErrorContainer = Fm1.Red,
```

### 2.6 `FilterChip` vs `TinyButton` selected styles disagree on one screen — **Low**

Why it matters: preset selection in `VoiceCard` uses M3 `FilterChip`
(primary-container fill) while every neighbouring selector uses `TinyButton`
(tint + hue). Two selection languages in one card.

Fix: either accept `FilterChip` but restyle it to the rack tokens, or (less
code) leave it — it's the one M3 component that already has correct selected
semantics. Recommended: keep the chip, just pin its colours:

```diff
 FilterChip(
     selected = index == ui.voiceIndex,
     onClick = { vm.selectPreset(index) },
+    colors = FilterChipDefaults.filterChipColors(
+        selectedContainerColor = Fm1.Cyan.copy(alpha = 0.22f),
+        selectedLabelColor = Fm1.Cyan,
+        containerColor = Fm1.PanelRaised,
+        labelColor = Fm1.TextDim,
+    ),
     label = { Text(preset.name, fontSize = 10.sp) },
 )
```

---

## 3. Touch targets and accessibility

Minimums used here: 44dp (WCAG 2.5.8 AA is 24dp; 44dp is the platform/M3
guidance and the right bar for a performance surface you operate by feel).
Height/width below are *touch* rects after modifier order — e.g. in `StepGrid`
and `DrumRow` the `.clickable` comes after `.padding()`, so padding shrinks the
target below the visual cell.

### 3.1 Sub-44dp targets, worst first — **High**

| Control | Actual size | Where |
|---|---|---|
| Groovebox step cell | ~14dp wide × 16dp tall (phone) | `DrumRow` |
| Mute dot | 8×8dp | `DrumRow` |
| `MiniToggle` M/S | 20×14dp | `GrooveboxScreen.kt` |
| Studio step cell | 21×21dp (25dp cell − 2dp padding each side) | `StepGrid` |
| Studio mute icon box | 22×22dp | `StepGrid` |
| `TinyButton` (tabs, Play/Stop, modes, ports, S/E, oct±) | ~28dp tall (11sp/16dp text + 12dp padding) | `StudioWidgets.kt` |
| Piano white key | ~24dp wide on a 360dp phone (336dp ÷ 14) | `Piano` |
| Mixer knobs / fader | 34dp diameter / 28dp wide | `ChannelStrip` |
| Patch depth knob | 40dp | `PatchBayCard` |
| Theory chord pads | ~40dp tall | `TheoryCard` |
| `FilterChip` | 32dp (M3 default) | `VoiceCard` |

The Groovebox sequencer cannot literally reach 44dp × 16 steps + controls on a
phone (704dp+ before controls). The honest fix is taller cells now (height is
what fingers miss least badly) plus a synced horizontal scroll for steps as
phase 2 — not sixteen independently-scrolling rows.

Fix 1 — `TinyButton` grows and gains selection semantics
(`StudioWidgets.kt` → `TinyButton`; call sites pass `selected`):

```diff
 @Composable
 fun TinyButton(
     text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
     accent: Color = MaterialTheme.colorScheme.primary, enabled: Boolean = true,
+    selected: Boolean = false,
 ) {
     Surface(
-        modifier = modifier.clip(RoundedCornerShape(9.dp)).clickable(enabled = enabled, onClick = onClick),
+        modifier = modifier
+            .clip(RoundedCornerShape(6.dp))
+            .defaultMinSize(minHeight = 44.dp)
+            .clickable(enabled = enabled, onClick = onClick)
+            .semantics(mergeDescendants = true) {
+                this.selected = selected
+                role = Role.Button
+            },
         ...
     ) {
         Text(...,
-            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
+            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
     }
 }
```
Call-site examples (the pattern repeats at every mode/root/scale row):

```diff
 // GrooveboxScreen.kt TabBar
 TinyButton(label, onClick = { onTab(index) },
-    accent = if (index == tab) Fm1.Cyan else Fm1.TextDim)
+    accent = if (index == tab) Fm1.Cyan else Fm1.TextDim, selected = index == tab)
```
Note: the 12-root and 12-scale rows get tall; that is the correct trade — those
rows were the least tappable controls on the screen. If vertical space becomes
a problem in `PadCard`, drop the third TinyButton row (root+scale+chord mode)
behind the pads' existing long-press instead of shrinking targets.

Fix 2 — `DrumRow` (`GrooveboxScreen.kt`): 40dp row, full-height cells, mute as
a 36dp toggle, S/E at 44dp min height via the new `TinyButton`:

```diff
 Row(
     Modifier.fillMaxWidth()
-        .height(24.dp),
+        .height(40.dp),
     ...
 ) {
     Surface(onClick = onPad, modifier = Modifier.width(44.dp)...) // was 34dp wide, ~21dp tall
     ...
-    repeat(Groove.STEPS) { step ->
-        Box(Modifier.weight(1f).height(18.dp).padding(1.dp).background(...).clickable { onStep(step) })
-    }
+    repeat(Groove.STEPS) { step ->
+        Box(
+            Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp, horizontal = 1.dp)
+                .clip(RoundedCornerShape(3.dp)).background(...)
+                .clickable { onStep(step) }
+                .semantics {
+                    stateDescription = if (on) "On" else "Off"
+                    contentDescription = "${track.drum.label}, step ${step + 1}"
+                },
+        )
+    }
```
(Phase 2, if mis-taps persist: hoist one `rememberScrollState()` into
`DrumCard`, give the step row `.width(32.dp * Groove.STEPS)` inside
`.horizontalScroll(scroll)`, and auto-scroll to `currentStep` — one synced
column, not eight.)

Fix 3 — `StepGrid` (`StudioWidgets.kt`): raise the cell (the grid already
scrolls horizontally, so 25dp → 36dp = 576dp wide breaks nothing) and enlarge
the mute box; keep the modifier order so the visual inset shrinks the touch
rect of a now-big-enough cell (≈32dp both ways):

```diff
-val cell: Dp = 25.dp
+val cell: Dp = 36.dp
```
```diff
 Box(
-    Modifier.size(22.dp)
+    Modifier.size(36.dp)   // mute touch area; icon stays 13dp visual
         .clip(CircleShape).clickable { onMute(i) },
```
```diff
 Box(
     Modifier.width(cell).height(cell).padding(2.dp)
         .clip(RoundedCornerShape(5.dp)).background(...).border(...)
-        .clickable { onToggle(trackIndex, step) },
+        .clickable { onToggle(trackIndex, step) }
+        .semantics {
+            stateDescription = if (on) "On" else "Off"
+            contentDescription = "${track.name}, step ${step + 1}"
+        },
 )
```

`MiniToggle` (`GrooveboxScreen.kt`): `width(20.dp).height(14.dp)` →
`.size(36.dp, 28.dp)` with `Role.Switch` semantics as in §2.4; `ChannelStrip`
knobs 34dp → 40dp (strip width 58dp still fits) as a compromise.

### 3.2 Drag-only controls are invisible to switch/keyboard/TalkBack users — **High**

Why it matters: `FmKnob`, `FaderMeter`, `QuantumDial`, `XyPad` and `Piano` are
Canvases with gesture detectors. They expose no semantics at all: a TalkBack
user hears the label and value as disconnected texts and cannot change the
value at all; a keyboard/D-pad user cannot focus them. This is the single
largest accessibility gap on both screens — every parameter is behind one of
these gestures.

Fix — one reusable semantics block. `Fm1Style.kt` → `FmKnob` (apply the same
shape to `FaderMeter` with `value/max`, to `QuantumDial` with index/size, and
a `contentDescription` + adjustable pair to `XyPad`):

```diff
 Canvas(
     Modifier
         .size(diameter)
-        .draggable(state = dragState, orientation = Orientation.Vertical),
+        .focusable()
+        .semantics(mergeDescendants = true) {
+            contentDescription = "$label, ${valueText(value)}"
+            progressBarRangeInfo = ProgressBarRangeInfo(normalized, 0f..1f)
+            onIncrement = { change((current + 1).coerceAtMost(max)); true }
+            onDecrement = { change((current - 1).coerceAtLeast(min)); true }
+        }
+        .draggable(state = dragState, orientation = Orientation.Vertical),
 )
```
(`valueText` here is the existing `valueText` param — the snippet renames it
only for clarity; keep the real identifier.) `Piano` is a glissando surface:
at minimum give it `contentDescription = "Keyboard, ${octaves} octaves"` and
make each white key reachable via the hardware keys it mirrors — full
per-key semantics is a bigger job, call it out rather than half-doing it.

Also fix `XyPad` tap behaviour (`GrooveboxScreen.kt` → `XyPad`): plain taps
currently may not register because `detectDragGestures` waits for touch slop
before `onDragStart`. Add tap-to-jump:

```diff
-.pointerInput(Unit) { detectDragGestures(onDragStart = { vm.xy(...) }) { ... } }
+.pointerInput(Unit) {
+    // Report the position on press (tap-to-jump) as well as continuously while dragging:
+    awaitPointerEventScope {
+        while (true) {
+            val e = awaitPointerEvent()
+            e.changes.firstOrNull { it.changedToDown() }?.let {
+                vm.xy(it.position.x / size.width, 1f - it.position.y / size.height)
+            }
+            e.changes.firstOrNull { it.pressed }?.let {
+                vm.xy(it.position.x / size.width, 1f - it.position.y / size.height)
+            }
+        }
+    }
+}
```
(Replacement sketch, not a drop-in: keep the existing `detectDragGestures`
block for the drag itself and add the press-reporting `awaitPointerEventScope`
in a *second* chained `.pointerInput` — both detectors then see the stream.
Verify tap vs drag don't double-send on your Compose version; the `vm.xy` call
is idempotent for a given position.)

### 3.3 Missing descriptions and live regions — **Medium**

Why it matters: decorative/live Canvases (`Wavetable3D`, `PatchField`,
`LedMeter`, `SpectralTrail`, `FractalScope`) should be explicitly hidden from
a11y services; dynamic state (connection errors, "step 5/16", recording)
should be announced, not just recoloured. Currently errors appear silently.

Fix (`StudioScreen.kt` → `ConnectionCard`, same in `GrooveboxScreen.kt` →
`LinkCard`):

```diff
 if (ui.error != null) {
     Text(ui.error, style = ..., color = Fm1.Red,
-        modifier = Modifier)
+        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
 }
```
Fix (`Fm1Style.kt` → `Wavetable3D`, `PatchField`, `LedMeter`; `StudioWidgets.kt`
→ `SpectralTrail`, `FractalScope`): wrap the Canvas modifier with
`.clearAndSetSemantics {}` — one-line each, e.g.:

```diff
-Canvas(modifier) { ... }
+Canvas(modifier.clearAndSetSemantics {}) { ... }
```
The transport step readout in `GrooveboxScreen.kt` → `TransportCard` should
*not* be a live region (it would chatter every step) — leave it static, but
give the 16-dot step indicator `clearAndSetSemantics {}` since the text beside
it already conveys the same information.

### 3.4 Fixed heights vs font scaling — **Medium**

Why it matters: `DrumRow` (24dp), `StepGrid` cells (25dp), `MatrixPad` (56dp,
`SpaceBetween` with three text lines) and the 104–140dp fixed Canvas heights
clip or crowd when the system font scale is 1.3–2.0. `sp` scales, `dp` doesn't.

Fix: the §3.1 height raises cover `DrumRow`/`StepGrid`. For `MatrixPad`, let
the row group grow instead of squeezing:

```diff
-    modifier = modifier.height(56.dp),
+    modifier = modifier.defaultMinSize(minHeight = 56.dp),
```
and in `FmKnob` clamp the value text so a long value (preset names) can't
push the knob row out of alignment (`Fm1Style.kt` → `FmKnob`):

```diff
 Text(valueText, fontSize = 11.sp, ..., maxLines = 1,
+    overflow = TextOverflow.Ellipsis,
+    modifier = Modifier.widthIn(max = diameter),
 )
```

---

## 4. Motion

Inventory: exactly two animations exist — `Wavetable3D` (9s linear infinite)
and `SpectralTrail` (3.6s linear infinite). Everything else (tab switch, pad
press, cable toggle, playhead, knob drag) snaps instantly on state change.

### 4.1 Infinite loops ignore reduced motion and run forever — **High**

Why it matters: `rememberInfiniteTransition` redraws every frame the composable
is in the tree — and both screens use `Column(verticalScroll)`, which composes
*all* cards, so the wavetable redraws even when scrolled off-screen, and even
when the FM-1 is disconnected and nothing is sounding. `SpectralTrail`'s ghost
pulse is purely decorative (it shimmers regardless of actual levels), so it is
the first thing reduced-motion settings exist to stop. (Credit: both phases are
sine-periodic, so the `Restart` loop is seamless — no jump cut to fix.)

Fix — gate both transitions on the system animator scale
(`Fm1Style.kt` → `Wavetable3D`; mirror in `StudioWidgets.kt` → `SpectralTrail`):

```diff
+@Composable
+private fun rememberReducedMotion(): Boolean {
+    val ctx = LocalContext.current
+    return remember(ctx) {
+        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
+    }
+}
+
 @Composable
 fun Wavetable3D(...) {
+    val reduced = rememberReducedMotion()
     val transition = rememberInfiniteTransition(label = "wavetable")
-    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, LinearEasing), Restart))
+    val phase by transition.animateFloat(
+        initialValue = 0f, targetValue = 1f,
+        animationSpec = if (reduced) tween(0) else infiniteRepeatable(tween(9000, easing = LinearEasing), repeatMode = RepeatMode.Restart),
+        label = "phase")
```
`SpectralTrail`: same change with 3600ms, plus freeze at a fixed phase
(`initialValue = 0.25f`) rather than 0 so the ghost bars remain visible as a
static affordance. Longer-term, hoist the same check into a shared
`rememberReducedMotion()` in `Fm1Style.kt` and import it in `StudioWidgets.kt`.

### 4.2 Meaningful vs decorative — and the one fake meter — **Medium**

Why it matters: the wavetable drift *is* meaningful (it shows the morphing
harmonic emphasis while editing) — keep it, gated as above. The spectral
ghost-trail and the TopAppBar/transport `LedMeter` are decorative: worse,
`TransportCard` hard-codes `LedMeter(if (ui.playing) 0.7f else 0.08f)` — a
meter that claims activity at 70% whenever playing, regardless of output. A
fake meter on a hardware companion erodes trust in the real ones.

Fix (`GrooveboxScreen.kt` → `TransportCard`): drive it from real activity,
like `MasterStrip` already does:

```diff
-LedMeter(if (ui.playing) 0.7f else 0.08f, accent = Fm1.Green)
+LedMeter(ui.activity.maxOrNull() ?: 0f, accent = Fm1.Green)
```
(Make sure `ui.activity` is in scope on the Groovebox `Ui` state — `MasterStrip`
already reads it from the same state.)

### 4.3 What should animate on state change — **Medium**

| Transition | Today | Should | Why |
|---|---|---|---|
| Tab switch (Pads/Seq/Mixer) | Instant cut | 120–180ms fade only | Causality without delaying a performance surface; do **not** slide — pads must stay spatially stable under fingers |
| Pad press | Persistent tint (selected = last pad hit) | Momentary press flash + decay; persistent selection only where it means "selected" (chord pads) | A drum hit is an event, not a state; current behaviour leaves 8 pads lit ambiguously |
| Cable toggle | Cables pop in/out | 150ms alpha fade | Shows *which* cable appeared — cause and effect at the patch bay |
| Playhead (current step border/dot) | Instant | **Keep instant** | It must stay in sync with audio; any tween lies about the beat. Reduced-motion users are served by the existing static border |
| Knob/fader drag | Instant | **Keep instant** | Direct manipulation; tweening adds lag and overshoot on a musical control |
| Fractal scope dot | Instant | **Keep instant** | It tracks a live modulation source; smoothing would misrepresent it |

Fixes:

Tab fade (`GrooveboxScreen.kt` → `GrooveboxScreen` content lambda):

```diff
-val content: @Composable () -> Unit = {
-    when (tab) { 0 -> PadCard(ui, vm); 1 -> DrumCard(ui, vm); else -> MixerCard(ui, vm) }
-}
+val content: @Composable () -> Unit = {
+    AnimatedContent(targetState = tab, transitionSpec = {
+        fadeIn(tween(140)) togetherWith fadeOut(tween(140))
+    }, label = "grooveTab") { t ->
+        when (t) { 0 -> PadCard(ui, vm); 1 -> DrumCard(ui, vm); else -> MixerCard(ui, vm) }
+    }
+}
```

Cable fade (`Fm1Style.kt` → `PatchField` — animate per-route alpha in the
composable body, consume inside the Canvas):

```diff
 @Composable
 fun PatchField(routes: List<PatchRoute>, modifier: Modifier = Modifier) {
+    val alphas = routes.mapIndexed { i, r ->
+        animateFloatAsState(if (r.on) 1f else 0f, tween(160), label = "cable$i")
+    }
     Canvas(modifier) {
         ...
         routes.forEachIndexed { index, route ->
-            if (!route.on) return@forEachIndexed
+            val a = alphas[index].value
+            if (a <= 0.01f) return@forEachIndexed
             ...
-            drawPath(path, color.copy(alpha = 0.28f), ...)
-            drawPath(path, color, ...)
+            drawPath(path, color.copy(alpha = 0.28f * a), ...)
+            drawPath(path, color.copy(alpha = a), ...)
         }
     }
 }
```

Pad press (`GrooveboxScreen.kt` → `MatrixPad`): momentary scale/flash via
`MutableInteractionSource`, selected tint reserved for chord pads:

```diff
+val interaction = remember { MutableInteractionSource() }
+val pressed by interaction.collectIsPressedAsState()
+val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(80), label = "padScale")
 Surface(
     onClick = onClick,
-    modifier = modifier.height(56.dp),
+    modifier = modifier.height(56.dp).graphicsLayer { scaleX = scale; scaleY = scale },
+    interactionSource = interaction,
     ...
 )
```
Plus a haptic tick on drum pads (not chord pads):
`LocalHapticFeedback.current.performHapticFeedback(HapticFeedbackType.LongPress)`
inside the click handler — performers navigate pads by touch.

---

## 5. Layout

### 5.1 The 840dp cliff and the 600–839dp dead zone — **Medium**

Why it matters: `wide = maxWidth >= 840.dp` is the M3 Expanded breakpoint, but
600–839dp (small tablets, landscape phones, unfolded foldables in portrait) get
a single column whose cards stretch full-width — 4×4 pads become ~190dp wide,
knob rows spread edge-to-edge with dead space in the middle. Conversely the
two ≥840dp columns are *independent* scroll containers: the right column's
TabBar scrolls away (see Top-10 #9), and mouse-wheel/trackpad users get a trap
where scrolling depends on which column the pointer is over.

Fix (`StudioScreen.kt` and `GrooveboxScreen.kt` — same pattern both): introduce
a centred medium column instead of stretching, keep 840dp for two-pane:

```diff
-val wide = maxWidth >= 840.dp
+val wide = maxWidth >= 840.dp
 ...
 } else {
     Column(
         Modifier
-            .fillMaxSize()
-            .verticalScroll(rememberScrollState()),
+            .fillMaxHeight().widthIn(max = 600.dp).align(Alignment.CenterHorizontally)
+            .verticalScroll(rememberScrollState()),
         ...
     )
 }
```
(`widthIn` + `align` need the parent to be a `Box`/`BoxWithConstraints` scope —
`BoxWithConstraints` children can use `Modifier.align(Alignment.CenterHorizontally)`
only inside a `ColumnScope`/`BoxScope`; if it doesn't compile in place, wrap:
`Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Column(Modifier.widthIn(max = 600.dp)...) }`.)
For the Groovebox specifically, consider lowering its two-pane threshold to
600dp — `DrumCard` is the main beneficiary (16 steps get ~2× the width), and
its cards have no 4-knob rows to squeeze.

### 5.2 Groovebox tabs scroll away — **Medium** (Top-10 #9)

Fix (`GrooveboxScreen.kt` → `GrooveboxScreen`, phone branch; mirror structure
in the wide branch's right column): hoist `TabBar` out of the scrollable:

```diff
 } else {
-    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), ...) {
-        LinkCard(ui, vm); TransportCard(ui, vm); TabBar(tab) { tab = it }; content()
-    }
+    Column(Modifier.fillMaxSize()) {
+        LinkCard(ui, vm); TransportCard(ui, vm); TabBar(tab) { tab = it }
+        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { content() }
+    }
 }
```
(The Link/Transport cards then also stay pinned — Transport is the other
control you reach for mid-performance; if screen height is tight on small
phones, pin only the `TabBar` row and let Link/Transport scroll.)

### 5.3 Nested horizontal scrolls hide controls — **Medium**

Why it matters: horizontal chip rows (ports, presets, arp modes, roots, scales,
patch library) and the Mixer strip row scroll with no affordance; on the Mixer
the **Master** strip — the one strip you must not lose — is off-screen by
default on every phone. Nested h-scroll inside v-scroll also steals horizontal
drags meant for knobs in the same row.

Fix (`GrooveboxScreen.kt` → `MixerCard`): put Master first, visually separated,
instead of last:

```diff
 Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
     horizontalArrangement = Arrangement.spacedBy(8.dp)) {
+    MasterStrip(ui, vm)
+    Box(Modifier.width(1.dp).fillMaxHeight().background(Fm1.Line))
     ui.tracks.forEachIndexed { ... ChannelStrip(...) }
-    MasterStrip(ui, vm)
 }
```
For chip rows, add a fading edge affordance once, generically
(`StudioWidgets.kt`, new small helper; apply in the port/preset/root rows):

```diff
+@Composable
+fun BoxScope.EndFade() {
+    Box(
+        Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(24.dp)
+            .background(Brush.horizontalGradient(listOf(Color.Transparent, Fm1.Panel))),
+    )
+}
```
Wrap the `Row` in a `Box` and call `EndFade()` inside it. (If you'd rather not
add chrome: at minimum, make the port row in `ConnectionCard`/`LinkCard` wrap
instead of scroll — ports are few and selecting one is a primary task.)

### 5.4 Truncation is silent and eats state — **Medium**

Why it matters: besides subtitles (§Top-10 #7), watch: port names are
`take(22)` with no full-name fallback; `ConnectionCard`'s explanatory body is
`maxLines = 3` + ellipsis (the "one app can hold the port" instruction simply
vanishes at large font scale); `TheoryCard`'s degree-names line is one
ellipsised line; `KeyboardCard`'s preset knob value is `take(6)`. Truncation
of *chrome* is fine; truncation of state is data loss.

Fix (`Fm1Style.kt` → `ModuleCard`): allow two subtitle lines and expose the
full text to accessibility services (visual ellipsis remains, information
doesn't):

```diff
 Text(subtitle, ...,
-    maxLines = 1, overflow = TextOverflow.Ellipsis)
+    maxLines = 2, overflow = TextOverflow.Ellipsis,
+    modifier = Modifier.semantics { contentDescription = subtitle })
```
Fix (`StudioScreen.kt` → `ConnectionCard`): drop the 3-line cap so the
instruction wraps at large font scales instead of disappearing:

```diff
 Text("Plug the FM-1 in, then Connect. ...",
     style = MaterialTheme.typography.bodySmall, color = Fm1.TextDim,
-    maxLines = 3, overflow = TextOverflow.Ellipsis)
+    maxLines = Int.MAX_VALUE)
```

### 5.5 Everything composes, every step tick recomposes — **Low** (perf-adjacent layout risk)

Why it matters: both screens collect one `Ui` state object and render ten
cards in a plain `Column(verticalScroll(...))` (not `LazyColumn`), so every
`currentStep` tick and every packet of `levels`/`activity` recomposes the whole
rack, including the 12-frame × 110-point wavetable Canvas. This is a layout
choice with jank consequences as cards keep being added.

Fix (incremental, no rewrite): split the ticking readouts into their own
composables that collect only what they need — e.g. the step grids already
receive `currentStep` as a param; the cheap win is `StudioScreen.kt` →
`VoiceCard` reading `ui.levels` only in the three diagram leaves:

```diff
 // VoiceCard: pass levels down (already done) but wrap each leaf so a levels
 // change doesn't recompose the knob row:
+@Composable
+private fun VoiceDiagrams(levels: List<Int>, algorithm: Int, feedback: Int) {
+    // existing Row(AlgorithmDiagram/SpectralTrail) + Wavetable3D, unchanged
+}
```
…then call `VoiceDiagrams(ui.levels, ui.algorithm, ui.feedback)` from
`VoiceCard`. The compiler's restartable-composable skipping then scopes
recomposition to the diagrams. (Full `LazyColumn` migration is the real fix;
flag, don't force it in a polish pass.)

### 5.6 Small inconsistencies worth one pass — **Low**

- `FractalScope` ignores its card's accent: `PhysicsCard` is Green, but the
  call site doesn't pass `accent`, so the scope defaults to scheme `secondary`
  (Teal under `Fm1Scheme`). Fix (`StudioScreen.kt` → `PhysicsCard`):
  `FractalScope(kind = ui.fractalKind, a = a, b = b, modifier = ..., accent = Fm1.Green)`.
- `Piano` white/black keys are hard-coded cream/`#16121E` (`StudioWidgets.kt` →
  `Piano`). Defensible realism, but the cream is the only light surface in the
  rack and will bloom at night. Cheaper compromise: keep white keys, drop them
  to `Color(0xFFE8E2D4)` and remove the warm border stroke. Low priority.
- `SpectralTrail` is tinted Teal while its row-mate `AlgorithmDiagram` and the
  card are Cyan (`StudioScreen.kt` → `VoiceCard`): pass `accent = Fm1.Cyan` to
  `SpectralTrail` for one-hue-per-card (§1.2).
- `FmKnob` value text uses the accent colour while its label is dim — good —
  but `QuantumDial`'s value ("step rate" caption at 8sp) is the inverse:
  value accent, caption dim at 8sp. Caption → 10sp per §1.3 (`StudioWidgets.kt`
  → `QuantumDial`).
- The `Switch` in `PatchBayCard` rows is a stock M3 switch (32dp tall) in an
  otherwise hardware-skinned card — functionally fine (and it *does* carry
  on/off semantics, unlike the TinyButtons around it); recolour via
  `SwitchDefaults.colors(checkedTrackColor = Fm1.Cyan.copy(alpha = 0.35f), checkedThumbColor = Fm1.Cyan)` if you want it to match, not required for a11y.

---

## Appendix: quick-reference patch order

1. `Fm1.TextDim` → `#9AA9B5` (§2.2) — one line, fixes several ratios.
2. `TinyButton`: 44dp min height + `selected` semantics + 6dp radius (§3.1, §2.4).
3. `DrumRow`/`StepGrid` cell heights + cell semantics (§3.1).
4. `rememberReducedMotion()` gating both infinite transitions (§4.1); real
   activity in the transport meter (§4.2).
5. `FmKnob` adjustable semantics, then copy to `FaderMeter`/`QuantumDial`/`XyPad` (§3.2).
6. `runningLabel` at call sites; PANIC red + description; Stop amber (§2.5).
7. Groovebox `TabBar` pinned; Mixer Master first (§5.2, §5.3).
8. Type floor pass (≥10sp) + `ModuleCard` subtitle 2-line + live-region errors (§1.3, §5.4, §3.3).
9. Polish: spacing token (12dp gaps), `TrackColors` dedup, delete dead
   `StudioCard`/`Knob`, `FractalScope` accent (§1.4, §1.5, §5.6).
