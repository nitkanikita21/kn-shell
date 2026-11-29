# Task: Compose-owned content-size animation + vsync frame clock

**Status:** implemented (the "Modifier" approach was chosen right away, without an `AnimatedBox` phase)
**Estimate:** 3.5–5 person-days (4 phases)
**Modules:** `framework`, `rust-core`, `shell-app`

> **Decision (implementation):** instead of an `AnimatedBox`/`AnimatedWidth`/`AnimatedHeight` component
> there are `Modifier.animatedWidth` / `animatedHeight` / `animatedSize(axis, …)` on a container
> (`Row`/`Column`). Compose owns the tween (spec, retarget, interruption), the C layout manager
> `kn_animated_size_layout.c` is "dumb" (it only applies a float and reports the natural size).
> `GtkAnimatedBoxNode` as a `ComposeNode` was removed; the state of the tween lives in
> `AnimatedSizeAnimator`, keyed by the widget pointer. See `docs/framework-api.md` → Animated size.

## 1. Motivation

Today "the parent expands with an animation when the natural width of its children changes" works, but
the animation is performed by C code inside a `GtkLayoutManager`, not by Compose. This breaks the Compose
idea of layout: Compose does not own the animated value, cannot interrupt or retarget it, give it a
spring, coordinate it with other animations or test it. Besides, the Compose clock is `g_timeout_add(16)`
(62.5 Hz, not vsync), while the C animation ticks from the GTK frame clock (vsync). So there are two
independent clocks, and C animations are smoother on 144 Hz than any Compose animation.

**The goal:**
1. the size value belongs to Compose (spec, state, interruption, coordination);
2. the C manager only **applies** a ready float value and reports the natural size of the content;
3. there is **one** clock, the GTK frame clock, with lazy ticks (zero wake-ups when idle);
4. the public API stays a Compose DSL, with no CSS in the user's hands.

## 2. Current state (facts)

| What | Where | Problem |
|---|---|---|
| `AnimatedBox`/`AnimatedWidth`/`AnimatedHeight` + a C `GtkLayoutManager` | `framework/src/nativeMain/kotlin/dev/knshell/compose/AnimatedSize.kt`, `rust-core/src/kn_animated_size_layout.c` | animation in C: `duration_ms`, `easing`, `from/target`, `g_get_monotonic_time`, its own `gtk_widget_add_tick_callback`; the spec is baked in at creation and does not change |
| `widthBehavior()/heightBehavior()/sizeBehavior()` + `AutoSizeAnimator` | `framework/src/nativeMain/kotlin/dev/knshell/compose/Behavior.kt` | a tween in Kotlin, but through the `gtk_widget_set_size_request` hack and a 10 Hz probe; int only; may oscillate |
| `SizeAnimator` for explicit sizes | the same file | a third mechanism for the same job |
| `GLibFrameClock` | `framework/src/nativeMain/kotlin/dev/knshell/compose/ComposeWindow.kt` | `g_timeout_add(16)` instead of the GTK frame clock; `Snapshot.sendApplyNotifications()` polled every tick; eternal wake-ups 62.5/s |
| Usage | `PlayerChip.kt`, `CenterIsland.kt`, `Clock.kt`, `Network.kt`, `modules/Workspaces.kt` | behaviour has to stay identical after the migration |

## 3. Goals and non-goals

**Goals**
- G1. Compose owns the animated size value (tween/spring/snap, retarget, interrupt).
- G2. "The natural size of the children changed → the container expands or shrinks with an animation" is a
  first-class feature of the DSL.
- G3. One clock = the GTK frame clock; ticks are lazy (waiters or animations → ticks).
- G4. The public API is Compose/Kotlin only; CSS remains purely the internal renderer of static styles.
- G5. No regression in smoothness: timings visually match the current C version within ±1 frame.

**Non-goals (separate tasks)**
- N1. A Compose-owned float layout (`MeasurePolicy` + Pango metrics): this task only prepares the ground.
- N2. Animating colours and backgrounds without CSS (`transitionMs`, `Modifier.transition`): a separate
  task; in this one they stay as they are (see Q2).
- N3. A Rust layout engine (taffy).
- N4. Any change in the looks of widgets.

## 4. Architecture

Division of responsibility:

| Question | Responsible |
|---|---|
| What is the **natural** size of the content? | GTK: `gtk_widget_measure(child, MAIN, -1)` over the children (a C helper) |
| What is the **current** (animated) value? | Compose: `AnimationSpec` + `SizeTween` + the GTK frame clock |
| Allocate exactly that much | the C `GtkLayoutManager`: "dumb", `current`, `fixed`, `spacing`, `axis` |
| When to tick? | the GTK frame clock (`GdkFrameClock`) → Compose `withFrameNanos` |

**Stability invariant:** the target in content-driven mode is the natural size at `for_size = -1`, so it
**does not depend** on the current animated value. Hence no feedback loop and no oscillation; children are
allocated at their natural size and the container clips (`GTK_OVERFLOW_HIDDEN`): content is "revealed",
not reformatted every frame.

### 4.1 Phase 1: the frame clock on the GTK frame clock

A new file `framework/src/nativeMain/kotlin/dev/knshell/compose/GtkFrameClock.kt` (or rewrite
`GLibFrameClock` in `ComposeWindow.kt`).

- A `MonotonicFrameClock` implementation holding a list of waiters (broadcast, as now).
- Frame time: `gdk_frame_clock_get_frame_time(clock)` (microseconds) → nanoseconds. The source is the
  `GdkFrameClock*` that arrives in the tick callback; the fallback is `TimeSource.Monotonic`.
- Tick: `gtk_widget_add_tick_callback(rootWidget, cb, ref, destroy)` on the root widget of the window.
  - **Lazy**: the callback is added when the first waiter or the first animated node appears and removed
    (`gtk_widget_remove_tick_callback`) when none are left. When idle, zero ticks.
  - One instance per window (a multi-monitor bar → several windows, each with its own widget).
  - On every tick: `Snapshot.sendApplyNotifications()` → wake the waiters →
    `SizeAnimationRegistry.tick(nanos)` → if there is work afterwards keep the callback, else remove it.
- `Snapshot.sendApplyNotifications()` is no longer polled by a timer. Instead:
  `Snapshot.registerApplyObserver { _, _ -> scheduleNotify() }`, where `scheduleNotify()` posts **one**
  deduplicated `g_idle_add` that calls `sendApplyNotifications()`. It must be checked that state writes
  from Rust callbacks (other threads) still reach the UI.
- Clamp `dt` between frames to 1..50 ms (as in `Spring.kt`); after unmap/remap resync (do not apply a
  gigantic dt).
- Remove `g_timeout_add(16)`. Leave `GLibDispatcher` alone.

### 4.2 Phase 2: the "dumb" C layout manager

`rust-core/src/kn_animated_size_layout.c`:

**Remove:** `duration_ms`, `easing`, `from`, `target`, `animating`, `start_us`, `kn_ease`, `kn_update`,
`kn_tick`, `kn_tick_destroy`, `gtk_widget_add_tick_callback`.

**Keep:** `current` (double), `fixed_size`, `fixed_cross`, `spacing`, `axis`, `ready` (bool), the `probe`
stabilisation of the first frame (see below), `gtk_widget_set_overflow(HIDDEN)`, allocate (children at
natural size, clipped).

**Semantics of `measure()`:** main axis → `ready ? lround(current) : lround(content())`; cross axis →
`fixed_cross >= 0 ? fixed_cross : max(children cross)`. So before the first `set_current` the container
behaves like an ordinary content one, without a jump.

**New C functions (extern "C"):**
- `void kn_animated_size_layout_set_current(GtkWidget *w, double current)`: the main one; sets `current`,
  `ready = TRUE`, `gtk_widget_queue_resize(w)`; skip `queue_resize` if `|new - old| < 0.01`.
- `double kn_animated_size_layout_content(GtkWidget *w)`: the natural size on the main axis (sum of the
  natural sizes of the children + `spacing`); used for probing from Kotlin.
- `gboolean kn_animated_size_layout_is_ready(GtkWidget *w)`: (optional, for diagnostics).

`kn_animated_size_layout_set_fixed()` stays (explicit target: `>= 0` px, `-1` content-driven);
`set_cross()` is unchanged; `kn_attach_animated_size_layout()` no longer takes `duration_ms`/`easing`
(keep `spacing`, `axis` and signature compatibility, adding `kn_attach_animated_size_layout2` if needed).

> Note: `set_fixed()` currently resets `have_probe`. After the refactoring make sure that switching
> content ↔ explicit causes no jump (the transition has to animate from the current value).

### 4.3 Phase 2: Rust FFI

`rust-core/src/animated_layout.rs`, exports (UniFFI, `u64` = `GtkWidget*`, main thread only):

```rust
#[uniffi::export]
pub fn set_animated_size_current(widget: u64, current: f64);

#[uniffi::export]
pub fn animated_size_content(widget: u64) -> f64;   // 0.0 if not the right type
```

Plus keep `attach_animated_size_layout` / `set_animated_size_fixed` / `set_animated_size_cross`. In
debug, assert that the call is on the GTK main thread
(`g_main_context_is_owner(g_main_context_default())`), otherwise log a warning.

### 4.4 Phase 2: the Kotlin engine

New files in `framework/src/nativeMain/kotlin/dev/knshell/animation/`:

- `AnimationSpec.kt`
  ```kotlin
  sealed interface AnimationSpec
  data class Tween(val durationMs: Int = 180, val easing: Easing = Easing.OutCubic) : AnimationSpec
  data class Spring(val stiffness: Float = 500f, val dampingRatio: Float = 0.7f,
                    val visibilityThreshold: Float = 0.5f) : AnimationSpec
  object Snap : AnimationSpec
  ```
- `SizeTween.kt`: a node-level animator (no `mutableStateOf`, no recomposition):
  `current: Double`, `velocity: Double`, `target: Double`, `lastNanos: Long`;
  `fun retarget(t: Double, spec: AnimationSpec)`; `fun advance(nowNanos: Long): Boolean` computes the new
  value (a tween from `current` to `target`; a spring keeping its velocity) and returns "is there work".
  The first frame after creation is a `snap` to the target.
- `SizeAnimationRegistry`: the set of active nodes; `tick(nanos)` iterates and for each: probe the content
  (below) → retarget → advance → `setAnimatedSizeCurrent`. The registry tells the frame clock that frames
  are needed (the lazy subscription of §4.1).

`framework/.../compose/AnimatedSize.kt`: rewrite `GtkAnimatedBoxNode`:

- Fields: `spec: AnimationSpec`, `axis`, `spacing`, `mainSize: Int?`, `crossSize: Int?`,
  `tween: SizeTween`, `dirty: Boolean`, `initFrames: Int`.
- `attachAnimatedSizeLayout(widget, spacing, axis)`; `mainSize/crossSize` →
  `setAnimatedSizeFixed/Cross`.
- `update {}`: `spec` and `mainSize` may change on every composition → retarget from the current value (do
  not "bake in" the spec at creation as now).
- `attachChild/detachChild/moveChild` → `dirty = true`.
- Content probe: `animatedSizeContent(widget)`.
  - `dirty == true` → probe for sure; reset `dirty`.
  - otherwise probe once a frame (GTK caches `gtk_widget_measure`, cheap) or once in 2–3 frames; measure
    both and keep the cheaper one that does not lose the reaction to a text change.
  - while `!ready`, initialisation: wait until the `widget` is mapped and the natural size is stable for 2
    frames in a row; then `current = target`, `set_current` → done.
- Leave `getPreferredSize()`/`Modifier.size()` alone: explicit sizes go through `fixed`, as now.

A new file `framework/.../compose/Modifier.kt` (or `Sizing.kt`), the public API (phase 3):

```kotlin
// primary
AnimatedBox(vertical, spacing, spec = Tween(180, OutCubic), axis, mainSize, crossSize, modifier) { }
AnimatedWidth(spacing, spec) { }        // = AnimatedBox(vertical = false)
AnimatedHeight(spacing, spec) { }       // = AnimatedBox(vertical = true)

// convenience
Modifier.animateContentSize(spec)        // stretch: sugar for Box/Row/Column nodes
Modifier.animateSize(targetPx: Int, spec) // explicit target
AnimatedContentSize(axis, spec) { }       // an alias of the container, if we want Compose naming
```

Semantics (document in KDoc):
- the content-driven target = the natural size; an explicit `mainSize` overrides it;
- **the default is a monotonic `Tween`**, because a container overshooting = content clipped for a moment;
  `Spring` is opt-in, for leaves and indicators;
- a retarget in the middle of an animation goes from the current value, without a jump;
- nested animated containers move towards their own natural targets; coordinate them with a shared `spec`
  (or the existing `Animate {}` for shared progress);
- clip, not reflow; float→int rounding only in allocation.

### 4.5 Phase 3: migration and removal of the old code

- `Behavior.kt`: remove `AutoSizeAnimator`, `SizeAnimator`, `SizeBehaviorRegistry`, `BehaviorElement` and
  the `applyModifiers` branch that serves them. Keep deprecated aliases:
  ```kotlin
  @Deprecated("Use AnimatedWidth/AnimatedHeight", ReplaceWith("AnimatedWidth(...)"))
  fun Modifier.widthBehavior(...) // => do nothing, only warn?
  ```
  Decision: either remove the aliases altogether and update the call sites (`Workspaces.kt`), or keep them
  as a `@Deprecated` mapping to the new API; choose at review (recommendation: remove, because a Modifier
  cannot replace the owner of the layout; replace the call site with `AnimatedWidth`).
- `ComposeWindow.kt`: remove the `g_timeout_add` clock and `SizeBehaviorRegistry.tick`.
- Update `docs/framework-api.md` (the section on animations and sizes) and README (deviation #2: the
  framework now has its own animation engine on Compose Runtime + the GTK frame clock).
- Check all call sites: `PlayerChip.kt`, `CenterIsland.kt`, `Clock.kt`, `Network.kt`,
  `modules/Workspaces.kt`.

## 5. Acceptance criteria

**Build**
- `./gradlew :shell-app:linkDebugExecutableLinuxX64` is green; `./scripts/dev.sh` starts; `rust-core`
  builds with no new warnings (`-Wall` for C).
- `./gradlew build` (debug+release+tests) is green.

**Parity of behaviour (manual scenarios)**
1. `PlayerChip`: icon ↔ equalizer, the width animates both ways without a jump.
2. `Clock`/`Network`: a text change → the width animates; updating digits causes no jitter.
3. `CenterIsland`: expanding and collapsing downwards, as now.
4. `Workspaces`: after replacing `widthBehavior()` the result is visually identical.
5. Fast toggling 5 times a second: no snaps, the final size is exact.
6. Inserting or removing a child during an animation: a new target, no oscillation.
7. First show of a window or popover: no jump on the first frame.

**Smoothness (measurable)**
- `GDK_DEBUG=frames` during an animation: tick interval ≈ the monitor period (16.7 ms @60 Hz, 6.9 ms
  @144 Hz), std < 1 ms, the largest gap ≤ 2 periods.
- A series of screenshots during an animation (`grim` in a loop) → width deltas are monotonic (for
  `OutCubic`), with no plateau longer than 1 frame.
- The visual timing matches the current C version within ±1 frame (compare recorded series).

**Efficiency**
- Idle: zero 16 ms wake-ups (check `voluntary_ctxt_switches` over 10 s of stillness, or `perf trace`):
  expected to drop from about 62.5/s to about 0.
- During an animation: CPU ≤ the current C version +10 %.
- The recomposition counter during an animation == 0 (add a debug counter in a `Recomposer` observer).

**Memory**
- 30 minutes of continuous toggling: RSS drift < 5 MB.

## 6. Plan by phases

| Phase | Contents | Files | Estimate |
|---|---|---|---|
| 1 | The frame clock on a GTK tick callback + an apply observer instead of polling | `framework/.../compose/ComposeWindow.kt`, new `GtkFrameClock.kt` | 1–1.5 days |
| 2 | The "dumb" C manager + FFI + Kotlin `AnimationSpec`/`SizeTween`/registry + `AnimatedBox` | `rust-core/src/kn_animated_size_layout.c`, `rust-core/src/animated_layout.rs`, `framework/.../compose/AnimatedSize.kt`, new `animation/AnimationSpec.kt`, `animation/SizeTween.kt`, `animation/SizeAnimationRegistry.kt` | 1.5–2 days |
| 3 | Migrating call sites, removing the `Behavior.kt` mechanisms, docs | `framework/.../compose/Behavior.kt`, `shell-app/...` (5 files), `docs/framework-api.md`, `README.md` | 0.5–1 day |
| 4 | Benchmarks and visual checks, 144 Hz, documenting the semantics | a script `scripts/anim-bench.sh` (new), docs | 1 day |

**Total: 3.5–5 days.** Phases 1 and 2 can be done in parallel (different files), but the merge order is
1 → 2, because the ticks of the registry depend on the new clock.

## 7. Risks and mitigation

| Risk | Mitigation |
|---|---|
| Reentrancy of `gtk_widget_measure` from a tick | probe only outside a layout pass (in the tick callback), not in `allocate`; a test "insert a child during an animation" |
| Ticks do not arrive while the window is invisible → the animation "hangs" | on map resync: `snap` to the target or clamp dt; document |
| Losing `sendApplyNotifications` after dropping the timer | an apply observer + a deduplicated idle; a test: volume and media updates from a Rust thread while idle |
| Two clocks during the transition | in phase 3 remove `g_timeout_add` and `SizeBehaviorRegistry` completely; for a while a feature flag in the build |
| A Kotlin/Native `StableRef` for the tick `user_data` | keep the ref until the tick callback is removed; remove on window destroy; a test of closing and opening a popover |
| Spring overshoot in a container → clipping | default `Tween`; `Spring` only for leaves; document |
| Nested animated containers "argue" | the target is always natural (`for_size=-1`), clip; a test with 2 levels of nesting |
| Fractional scaling / RTL | rounding only in allocation; a test at scale=1.5 (if available) and with RTL text |
| ABI/compatibility C↔Rust | `f64` through UniFFI, `u64` is a handle; assert the main thread; a smoke test with `Debug` |

## 8. Out of scope (next tasks)

- A Compose-owned float layout: `MeasurePolicy`, `Constraints`, Pango text metrics (removes the
  dependency on GTK measuring and gives anchored and weighted layouts).
- Animating colours and backgrounds without CSS: quantised CSS classes (Compose picks the step) or cairo
  rendering for hot decorations; removing `transitionMs`/`Modifier.transition`.
- A Rust/taffy layout engine, comparison with Qt/QML.

## 9. Open questions (decided at review)

- **Q1.** `Modifier.animateContentSize(spec)`: right away, or only the container
  `AnimatedBox`/`AnimatedWidth`? *Recommendation: the container now (phase 2), the Modifier as a stretch
  goal in phase 3, because a Modifier has to replace the layout manager in `update {}` and carry
  `spacing`.*
- **Q2.** `Modifier.transition(ms)` / `transitionMs` (CSS colour animations): keep them until a separate
  task? *Recommendation: yes, but add `@Deprecated` in KDoc referring to task N2.*
- **Q3.** Support an explicit `mainSize` (Behavior on explicit width) right away?
  *Recommendation: yes, it is about 20 lines and covers `Behavior on explicit width`.*
- **Q4.** Rename `AnimatedBox` → `AnimateContentSize`? *Recommendation: keep `AnimatedBox`, add the alias
  `AnimatedContentSize`.*
