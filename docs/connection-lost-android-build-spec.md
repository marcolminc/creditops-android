# Build Spec: "Connection Lost" Screen — Native Android (Java + XML, Material 3)

Hand this document to a coding agent (or developer) as the complete brief for
implementing the Connection Lost interrupt screen shown in the reference
mockups (light and dark). It covers layout, Material 3 theming for both
modes, and a full frame-by-frame animation spec for the robot mascot that
plugs its own arm into a wall socket.

Stack constraints: **native Android, Java, XML layouts, strictly Material 3**
(`com.google.android.material:material:1.12+`, `Theme.Material3.*`). No
Lottie, no Compose, no third-party animation libraries — the mascot is drawn
and animated with a custom `View` using `Canvas`/`Path`/`ValueAnimator`.

---

## 1. Screen inventory

- **Screen name:** `Connection Lost` (SYS-level full-screen interrupt)
- **Trigger:** connectivity drops mid-action (distinct from "Network Error" —
  a failed load — and "Offline Mode" — browsing cached data; do not reuse
  those states for this one)
- **Content, top to bottom, centered, vertical:**
  1. Animated robot illustration (mascot)
  2. Title: `Connection lost` — Material 3 `titleMedium`
  3. Body copy: `We'll keep trying in the background — your payment is saved
     and won't be lost.` — Material 3 `bodySmall`, muted color, max width
     ~230dp, centered
  4. Status line: `Searching for signal...` — `bodySmall`, bold, error color,
     with 3 blinking dots (staggered opacity pulse)
  5. Primary action: `Retry now` — Material 3 `OutlinedButton`, full width,
     pill-shaped (fully rounded corners)
  6. Secondary action: `Save & exit` — Material 3 `TextButton`, brand/primary
     color

No app bar/toolbar chrome on this screen — it's a full-bleed interrupt over
the current surface background, status bar visible above it.

---

## 2. Design tokens (light / dark)

Sample these precisely against the provided mockups with a color picker
before finalizing — the values below are close approximations to seed a
Material 3 dynamic/custom color scheme (`Theme Builder` or hand-rolled
`ColorScheme`/`values/themes.xml` + `values-night/themes.xml`).

| Role (semantic)                | Light            | Dark             | Used for |
|---|---|---|---|
| `colorSurface` / background    | `#FAFAF8`        | `#121212`        | screen background |
| `colorSurfaceContainerHigh`    | `#FFFFFF`        | `#1E1E1E`        | robot body, socket plate fill |
| `colorOnSurface`                | `#1B1B1B`        | `#F2F2F2`        | primary text, robot outline/eyes/mouth, prongs, rod |
| `colorOnSurfaceVariant` / muted | `#6F6F6F`        | `#A3A3A3`        | body copy, feet/legs fill |
| `colorOutline`                  | `#C7C7C7`        | `#5C5C5C`        | secondary strokes, muted infinity emblem |
| `colorPrimary` (brand green)    | `#1E9D6B`        | `#4FD8A0`        | status-bar clock, `Save & exit`, focus/accent |
| `colorError`                    | `#C0362C`        | `#FF6B60`        | "Searching for signal…" text, antenna break dot, hole-interior accent |
| `colorTertiary` (plug head)     | `#3E5C99`         | `#7C9CF5`        | plug head/connector body |
| **custom** `colorWarningSpark`  | `#F6A821`         | `#FFC846`        | lightning bolt, sweat-drop, spark burst — **not a stock M3 role**, add as a custom theme attribute (`attr name="colorWarningSpark"`) since M3 has no "warning" role by default |
| Socket hole interior (fixed, non-themed) | `#2A2A33` | `#2A2A33` | always-dark cavity behind the socket holes, in both themes — this is intentionally *not* a token, it must read as a dark cavity regardless of theme |

Define `colorWarningSpark` as a custom theme attribute in `attrs.xml` and set
it per theme in `themes.xml` / `themes.xml (night)` — do **not** hardcode hex
in the view; resolve all colors via `TypedValue`/`MaterialColors.getColor()`
so the mascot re-themes automatically on light/dark toggle and any future
dynamic color changes.

Status bar time (`9:41`) and battery/signal glyphs are system chrome —
don't build them; they're shown in mockups only for context.

---

## 3. Layout (XML)

`res/layout/screen_connection_lost.xml` — `ConstraintLayout` root,
`?attr/colorSurface` background, content group centered vertically and
horizontally with ~28dp screen padding (matches mockup margins).

```xml
<androidx.constraintlayout.widget.ConstraintLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="?attr/colorSurface"
    android:padding="28dp">

    <com.yourapp.ui.connectionlost.RobotPlugView
        android:id="@+id/robotPlugView"
        android:layout_width="220dp"
        android:layout_height="156dp"
        android:importantForAccessibility="no"
        app:layout_constraintTop_toTopOf="parent"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"
        app:layout_constraintBottom_toTopOf="@id/title" />

    <TextView
        android:id="@+id/title"
        style="@style/TextAppearance.Material3.TitleMedium"
        android:textColor="?attr/colorOnSurface"
        android:text="@string/connection_lost_title"
        app:layout_constraintTop_toBottomOf="@id/robotPlugView"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent" />

    <TextView
        android:id="@+id/body"
        style="@style/TextAppearance.Material3.BodySmall"
        android:textColor="?attr/colorOnSurfaceVariant"
        android:text="@string/connection_lost_body"
        android:textAlignment="center"
        android:maxWidth="230dp"
        app:layout_constraintTop_toBottomOf="@id/title"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent" />

    <com.yourapp.ui.connectionlost.BlinkingStatusView
        android:id="@+id/searchingStatus"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/connection_lost_searching"
        android:textAppearance="@style/TextAppearance.Material3.BodySmall"
        android:textStyle="bold"
        android:textColor="?attr/colorError"
        app:layout_constraintTop_toBottomOf="@id/body"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent" />

    <com.google.android.material.button.MaterialButton
        android:id="@+id/retryButton"
        style="@style/Widget.Material3.Button.OutlinedButton"
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:text="@string/connection_lost_retry"
        app:cornerRadius="28dp"
        app:layout_constraintTop_toBottomOf="@id/searchingStatus"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent" />

    <com.google.android.material.button.MaterialButton
        android:id="@+id/saveExitButton"
        style="@style/Widget.Material3.Button.TextButton"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/connection_lost_save_exit"
        android:textColor="?attr/colorPrimary"
        app:layout_constraintTop_toBottomOf="@id/retryButton"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent" />

</androidx.constraintlayout.widget.ConstraintLayout>
```

Notes:
- `robotPlugView` is `importantForAccessibility="no"` — it's decorative; the
  meaningful state is conveyed by the text below it. See §7.
- `retryButton` uses `Widget.Material3.Button.OutlinedButton` with an
  explicit `cornerRadius` large enough to force a full pill (half of the
  button's height) — set via `app:cornerRadius` or, cleaner, a
  `ShapeAppearance` override (`shapeAppearanceOverlay` with
  `cornerFamily="rounded"` and a `50%` corner size) so it scales with any
  button height.
- `BlinkingStatusView` is a small custom `TextView` subclass (or a plain
  `TextView` + `SpannableString` with three `AlphaAnimation`-driven dot
  spans) implementing the staggered dot blink described in §6.

---

## 4. Material 3 component mapping

| Mockup element | Material 3 widget/style |
|---|---|
| Retry now | `Widget.Material3.Button.OutlinedButton`, pill shape override |
| Save & exit | `Widget.Material3.Button.TextButton`, `colorPrimary` text |
| Title | `TextAppearance.Material3.TitleMedium` |
| Body copy | `TextAppearance.Material3.BodySmall`, `colorOnSurfaceVariant` |
| Status line | `TextAppearance.Material3.BodySmall` + bold + `colorError` |

Do not introduce M2 (`Widget.MaterialComponents.*`) styles anywhere in this
screen — parent theme must be `Theme.Material3.DayNight.NoActionBar` (or
your app's M3 base) so all inherited attrs resolve correctly in both modes.

---

## 5. The robot mascot — construction approach

Build `RobotPlugView extends View` that draws the entire scene procedurally
with `Canvas`, `Path`, and `Paint` — this is the only approach that can
reproduce the "prongs disappear into real socket holes" effect and the
dynamic sagging wire, neither of which is practical with
`AnimatedVectorDrawable` alone.

### 5.1 Coordinate system

Design the whole scene on a virtual canvas **240 × 170** units (mirrors the
prototype's SVG `viewBox`). In `onDraw`, `canvas.scale(width / 240f, height
/ 170f)` once at the top so every subsequent draw call can use the fixed
design coordinates below verbatim — do not hand-convert coordinates to
pixels.

### 5.2 Z-order (paint order) — this is load-bearing, do not reorder

The "real hole" illusion depends entirely on draw order. Each step below is
one `canvas` draw call, in this exact sequence:

1. Left leg (foot ellipse, then leg rect)
2. Right leg (foot ellipse, then leg rect)
3. Left arm (curved path) + hand circle
4. Right shoulder stub (static rounded rect, fixed at torso edge)
5. **Wire** — quadratic bezier from shoulder to current hand position (§5.5)
6. **Socket hole interiors** — two small dark rounded rects, fixed position,
   always drawn, always dark (`#2A2A33` in both themes — see §2)
7. **Prongs** — two small rects, animated (§5.4), drawn *before* the socket
   plate so the plate can occlude them
8. Torso/head rounded rect + face (infinity emblem, eyes, mouth, sweat drop,
   antenna + break dot + spark bolt)
9. **Socket face-plate** — a `Path` built as `(outer rounded rect) −
   (hole rect 1) − (hole rect 2)` via `Path.op(hole, Path.Op.DIFFERENCE)`,
   so the holes are genuine transparent cut-outs, not a mask/alpha trick.
   Whatever was drawn in steps 6–7 shows through naturally because it's real
   geometry, not compositing. Apply the socket-shake offset here (§5.4).
10. **Hand + plug head** — animated (§5.4), drawn after the plate so they're
    always in front and visually "stop" at the plate face
11. **Spark burst** — an 8-point star `Path`, fixed at the socket face
    position, opacity/scale animated (§5.4)

Step 9's `Path.op(DIFFERENCE)` is the key upgrade over the web prototype's
`<mask>` — on Android, building the actual negative-space path is simpler and
more reliable than compositing tricks, and it guarantees the holes are real
transparent geometry (nothing shows through them unless something is
actually drawn behind, at that exact location, which is exactly the desired
"through the hole" effect for the prongs).

### 5.3 Static geometry (design-space coordinates, unscaled)

```
Torso:            rounded rect  x=46  y=40  w=68 h=68  r=20
Left leg:         rect          x=54  y=106 w=18 h=32  r=7
Left foot:        ellipse       cx=63 cy=140 rx=13 ry=6
Right leg:        rect          x=88  y=106 w=18 h=32  r=7
Right foot:       ellipse       cx=97 cy=140 rx=13 ry=6
Left arm path:    M48,60 C34,58 26,46 24,36   (stroke 7, round cap)
Left hand:        circle        cx=23 cy=34 r=7
Right shoulder:   rounded rect  x=110 y=68 w=14 h=12 r=5   (fixed, static)
Eyes (X, left):   M60,54 L68,62  M68,54 L60,62
Eyes (X, right):  M88,54 L96,62  M96,54 L88,62
Mouth (zigzag):   M64,74 L70,70 L76,76 L82,70 L88,76 L94,72
Sweat drop:       M98,42 C98,46 94,48 94,44 C94,41 96,40 98,42 Z
Antenna line:     x=80  y1=40 y2=20
Antenna dot:      circle cx=80 cy=16 r=4         (color: error)
Antenna spark:    M90,8 L80,22 L88,22 L76,38     (color: warningSpark)
Infinity emblem:  (see prototype path — decorative, muted outline color)

Socket hole 1 (interior + prong target):  x=205 y=65 w=11 h=9 r=2
Socket hole 2:                             x=205 y=79 w=11 h=9 r=2
Socket plate outer:                        x=198 y=50 w=32 h=48 r=6

Prong rest position (unplugged, tx=0):
  prong 1: x=180 y=67 w=8 h=6 r=1.5
  prong 2: x=180 y=79 w=8 h=6 r=1.5
  (both animate by translateX only — see §5.4)

Hand (rest):       circle cx=163 cy=74 r=9
Plug head (rest):  rect   x=168 y=64 w=14 h=20 r=3

Spark burst center (fixed): (212, 71) — an 8-point star, ~13 design-unit
  outer radius / ~6 inner radius (port the star shape from the prototype's
  `plug-spark` path, or regenerate procedurally as an 8-point star `Path`)
```

### 5.4 Animation timeline — master cycle: **3600ms, looping**

Drive everything from **one** `ValueAnimator` (0f → 1f, duration 3600,
`REPEAT_MODE=RESTART`, `LinearInterpolator` — the easing is baked into the
keyframe density, not the interpolator) with an `addUpdateListener` that
computes every sub-value from the fraction and calls `invalidate()`. Use
`PropertyValuesHolder`/`Keyframe.ofFloat(fraction, value)` sets (or a small
hand-rolled multi-stop lerp helper) for each channel below — the fraction
breakpoints are ported directly from the web prototype's CSS `@keyframes`
percentages, do not re-time them by feel:

**A. Plug thrust (`plugThrustPx`) — drives prongs + hand + plug head + wire endpoint together, translateX only:**

| fraction | value (px, design units) |
|---|---|
| 0.00 – 0.10 | 0 |
| 0.24 | 30 (overshoot past target) |
| 0.29 | 24 (settle back) |
| 0.34 – 0.58 | 26 (held — "plugged in") |
| 0.66 | −6 (yank recoil, past zero) |
| 0.72 | 2 (bounce back) |
| 0.78 – 1.00 | 0 |

Apply this value as a straight `x`-offset added to the design-space X of:
prong 1, prong 2, hand circle, plug head — every frame, before the global
canvas scale.

**B. Socket shake (`socketShakePx`) — applied only to the socket plate's own translateX:**

| fraction | value |
|---|---|
| 0.00 – 0.63 | 0 |
| 0.67 | 3 |
| 0.71 | −3 |
| 0.75 – 1.00 | 0 |

**C. Spark opacity/scale (`sparkAlpha`, `sparkScale`, `sparkRotationDeg`) — pinned at the fixed spark position, two flashes per cycle:**

| fraction | alpha | scale | rotation |
|---|---|---|---|
| 0.00 – 0.21 | 0 | 0.3 | 0° |
| 0.25 | 1 | 1.3 | 15° |
| 0.31 – 0.63 | 0 | 0.5 | 25° |
| 0.67 | 1 | 1.7 | −20° |
| 0.74 – 1.00 | 0 | 0.4 | −35° |

**D. Left leg / right leg shuffle (`legLiftPx`, `legRotateDeg`) — right leg offset by +0.5 phase (i.e., evaluate the *same* table at `(fraction + 0.5) % 1.0` for the right leg):**

| fraction | lift (Y, px, negative = up) | rotate |
|---|---|---|
| 0.00, 0.40, 1.00 | 0 | 0° |
| 0.20 | −3 | −3° |

Pivot for rotation: top-center of each leg rect.

**E. Left arm idle wiggle (`armRotateDeg`)** — simple oscillation, not keyed to the master cycle's dramatic beats (runs at its own 1800ms period, so it visually reads as "independent nervous fidgeting" rather than synced to the plug event):

```
0%   → -4°
50%  → +5°
100% → -4°
```//pivot near the shoulder point (48, 63)

Implement as its own short-period `ValueAnimator` (1800ms, `REVERSE` repeat
mode) separate from the master cycle, or fold into the master as a
`sin(fraction * 2 * PI * 2)`‑based function if you'd rather keep a single
animator — either is fine, just don't sync it 1:1 with the plug beats.

**F. Whole-scene wobble (`wobbleDeg`) + gentle float (`floatYPx`)** — applied
to the *entire canvas* after the master scale, pivot roughly at 40%/55% of
the view:

```
wobble: 0% -4  → 100% ... use a 2600ms period, -2° / +2° sine oscillation
float:  2800ms period, 0 → -3px → 0 (sine)
```

Run these as their own animators too (independent periods, same rationale
as the arm wiggle — a single rigid full-scene motion synced exactly to the
plug cycle would look too mechanical).

**G. Antenna spark flicker (`sparkFlickerAlpha`)** — applied to the antenna
break-spark path and the sweat drop, 1000ms period:

```
0%, 100% → alpha 1.0
45%      → alpha 0.15
55%      → alpha 1.0
```

### 5.5 The wire (critical — do not skip)

The wire must be **recomputed every frame** from the current animated hand
X position — it is not a static asset. This is what makes the arm read as
attached to the body at every point in the cycle instead of detaching.

Given:
- fixed shoulder point `S = (124, 74)`
- current hand X = `163 + plugThrustPx` (from channel A above), hand Y fixed
  at `74`

Compute:
```java
float endX = 163 + plugThrustPx;
float reach = endX - 124f;                     // 124 = shoulder X
float sag = clamp(18f - reach * 0.32f, 6f, 18f); // more slack when short, taut when extended
float midX = (124f + endX) / 2f;
float midY = 74f + sag;

Path wire = new Path();
wire.moveTo(124f, 74f);
wire.quadTo(midX, midY, endX, 74f);
```
Stroke it with `colorOnSurface`, width 6 design units, round cap, no fill.
Draw this fresh `Path` every `onDraw` call (step 5 in §5.2) — it's cheap,
it's two floats and a quad curve, don't cache it.

### 5.6 Reduced motion / accessibility fallback

- Check `Settings.Global.getFloat(ANIMATOR_DURATION_SCALE, 1f)`. If `0f`
  (system "Remove animations" is on) or if the OS reports
  `AccessibilityManager.isEnabled() &&
  !accessibilityManager.isAnimationsEnabled()` — bypass all `ValueAnimator`s
  entirely and draw a single static frame at the "plugged in, no spark"
  state (fraction ≈ 0.45). Don't just set duration to near-zero; skip the
  animation path altogether so `invalidate()` is never called in a loop.
- Because `robotPlugView` is `importantForAccessibility="no"`, TalkBack
  users get their situational awareness entirely from the text content
  below it — make sure `searchingStatus`'s text changes (e.g., to
  "Reconnected" on success) are wrapped so TalkBack announces them
  (`android:accessibilityLiveRegion="polite"` on that view, or
  `View.announceForAccessibility(...)` when the state actually flips).

---

## 6. `Retry now` / `Save & exit` behavior

- `retryButton`: on click, trigger the app's connectivity retry path
  (`ConnectivityManager` check + your existing reconnect/backoff logic,
  outside the scope of this doc). While a retry is in flight, disable the
  button and swap `searchingStatus` text to reflect the attempt; on success,
  navigate away from this screen (do not just hide the mascot and leave the
  static text behind).
- `saveExitButton`: persists the in-flight payment/session state locally
  (already guaranteed by the product copy — "your payment is saved") and
  exits the flow, per your existing save/exit navigation contract.
- `Searching for signal...` dot blink: three `TextView`/span dots, opacity
  cycle 200ms → 1.0 → 0.2, each dot delayed by ~200ms from the previous
  (`AlphaAnimation` with `startOffset`, or a single `ValueAnimator` sampling
  three offset phases — consistent with the CSS `dotBlink` keyframes: 0–20%
  opacity 0.2, 50% opacity 1, back to 0.2 by 100%, 1000–1200ms period).

---

## 7. File/class deliverables checklist

- `res/layout/screen_connection_lost.xml`
- `res/values/colors.xml` + `res/values-night/colors.xml` (tokens from §2)
- `res/values/attrs.xml` — declare `colorWarningSpark`
- `res/values/themes.xml` + `res/values-night/themes.xml` — set
  `colorWarningSpark` per mode
- `res/values/strings.xml` — `connection_lost_title`,
  `connection_lost_body`, `connection_lost_searching`,
  `connection_lost_retry`, `connection_lost_save_exit`
- `RobotPlugView.java` — the custom `View` from §5 (geometry constants,
  the master `ValueAnimator` + the 2–3 independent secondary animators,
  `onDraw` implementing the exact z-order in §5.2, lifecycle-safe
  start/stop of animators in `onAttachedToWindow`/`onDetachedFromWindow`)
- `BlinkingStatusView.java` (or equivalent small helper) for the dot blink
- `ConnectionLostFragment.java` / `Activity.java` — wires up retry/save-exit
  behavior per §6, owns the reduced-motion check before starting
  `RobotPlugView`'s animation

## 8. QA checklist before calling this done

- [ ] Holes read as visibly dark/empty at rest in **both** themes (this was
      the exact bug the mask-based web version had — verify the Canvas
      `Path.op(DIFFERENCE)` approach doesn't regress it)
- [ ] Wire visibly reaches the hand at every point in the cycle — pause the
      animator at fractions 0.24, 0.34, 0.66, 0.72 and confirm no gap
      between shoulder stub and wire, and no gap between wire and hand
- [ ] Prongs fully disappear behind the plate (visible only inside the hole
      cut-outs) during the 0.34–0.58 "plugged" hold
- [ ] Spark bursts are pinned to the socket, not the moving plug — confirm
      position doesn't drift with `plugThrustPx`
- [ ] Light/dark theme toggle re-colors the mascot with no restart needed
      (all colors resolved live via theme attrs, not cached at construction
      unless you invalidate the cache on `onConfigurationChanged`)
- [ ] `ANIMATOR_DURATION_SCALE = 0` shows the static fallback frame, not a
      frozen mid-animation glitch
- [ ] Retry button reaches min touch target (48dp) despite pill shape
- [ ] `Searching for signal…` dot blink doesn't trigger excessive
      recomposition/overdraw — profile with GPU rendering profiler if in
      doubt
