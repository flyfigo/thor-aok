# vivo X Fold 6 half-fold mode

Fold the inner screen halfway with the hinge horizontal, like a laptop:
the top half shows the game map, the bottom half is the touch command deck.
Fully unfolded or folded closed, the game falls back to the normal
single-screen interface.

## How it works

- Detection: Jetpack WindowManager `WindowInfoTracker` +
  `WindowInfoTrackerCallbackAdapter` (Java API, no coroutines, no lifecycle
  dependency). A half-fold is a `FoldingFeature` with state `HALF_OPENED`,
  orientation `HORIZONTAL` and `isSeparating() == true`
  (`android/app/src/main/java/org/openaok/game/XFoldHalfFold.java`).
- Split line: the hinge's own `FoldingFeature.getBounds()` — top edge is
  where the map ends, the hinge height is left as a gap, the rest is the
  deck. Never a hardcoded half of the screen. A hinge closer than 15% or
  further than 85% of the window height is ignored as unusable.
- One Activity, one display: the SDL surface and the `ThorDeck` are two
  children of one vertical `LinearLayout`. No `Presentation`, no second
  display — the X Fold 6 shows one display at a time (inner 2504x2312,
  outer 2528x1120).
- Engine unchanged: half-fold sets `ThorBridge.setDualScreen(true)`, the
  same flag the AYN Thor's second screen uses, so the engine draws only
  the map up top and the deck's commands run through the same panel code
  (`src/thor/Thor.cpp`). Command numbers in `ThorBridge.java` and the
  `Thor::Command` enum are unchanged.
- Touch: no special routing. The top half's touches go to the SDL surface
  (map select/move), the bottom half's to `ThorDeck` (commands), because
  they are separate Views.
- Deck layout: `ThorDeck` now lays out from a design grid proportional
  to W/H (`layoutDesign()`). The standard grid is 1240x1080; a view at
  least 1.8x as wide as tall (the half-fold bottom half, about 2504x1150)
  switches to a 2200x1080 wide grid via `setDesignAspect()`, and the grid
  is scaled and centred in the view (`onSizeChanged` / `onDraw` /
  `onTouchEvent` all account for the centring offset). The standard Thor
  bottom screen (1240x1080) is unchanged: scale 1, offset 0.
- Fold/unfold does not restart the game: `GameActivity` already declares
  `android:configChanges` including `screenLayout|screenSize|
  smallestScreenSize`, which is what a fold change reports, so the
  Activity is not recreated and game state is kept. No manifest change
  was needed for this feature.

## Files

| File | Change |
|---|---|
| `android/app/src/main/java/org/openaok/game/XFoldHalfFold.java` | New: fold detection + top/bottom split layout |
| `android/app/src/main/java/org/openaok/game/GameActivity.java` | Start `XFoldHalfFold` when there is no Thor second screen and no `single=true` extra; lifecycle passthrough |
| `android/app/src/main/java/org/openaok/game/ThorDeck.java` | Proportional design grid (`layoutDesign()`), wide grid + `setDesignAspect()`, centred scaling and touch mapping |
| `android/app/build.gradle` | New `dependencies` block: `androidx.window:window:1.4.0` |
| `README.md` | Short half-fold section |
| `docs/xfold6-half-fold.md` | This file |

`src/thor/Thor.h` / `Thor.cpp`, `ThorBridge.java` and `ThorScreens.java`
are unchanged. `AndroidManifest.xml` is unchanged (see above).

## How to use it

1. Start the game on the inner screen, unfolded.
2. Rotate the phone so the hinge is horizontal, then fold the inner
   screen to about a right angle, like a laptop: top half map, bottom
   half deck.
3. Unfold fully (or fold closed) to go back to the single-screen game.

## Limits — not tested on a real X Fold 6

- `HALF_OPENED` is typically reported only around 70–110 degrees; a
  shallower or deeper fold reads as unfolded or closed, and the game
  falls back to single-screen.
- OriginOS flex mode behaviour may vary; the app does not force it.
- Re-parenting the SDL surface between the full-screen layout and the
  split layout can recreate the surface (SDL handles `surfaceChanged`,
  but this has not been observed on a device).
- The deck keeps its 1240x1080 design grid in standard mode and a
  2200x1080 grid in wide mode; it is centred, not stretched, so very
  wide bottom halves leave side margins.
- No build or device test has been run for this change.
