package org.openaok.game;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Build;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.window.layout.DisplayFeature;
import androidx.window.layout.FoldingFeature;
import androidx.window.layout.WindowInfoTracker;
import androidx.window.layout.WindowInfoTrackerCallbackAdapter;
import androidx.window.layout.WindowLayoutInfo;

import java.util.function.Consumer;

/**
 * vivo X Fold 6 half-fold mode (inner screen folded like a laptop).
 *
 * The X Fold 6 has one display at a time (inner 2504x2312, outer 2528x1120),
 * so the Thor's second-display Presentation does not apply here. Instead,
 * when the inner screen is half-folded with the hinge horizontal
 * (FoldingFeature HALF_OPENED, HORIZONTAL, separating), this splits the
 * single Activity in two: the SDL map view on top, the ThorDeck below,
 * with the hinge's own height left as a gap between them. The split line
 * is the hinge's bounds, never a hardcoded half of the screen.
 *
 * The engine needs no change: half-fold sets ThorBridge.setDualScreen(true),
 * the same flag the Thor's second screen uses, so the engine draws only the
 * map up top and the deck's commands run through the same panel code
 * (src/thor/Thor.cpp, ThorBridge.java command numbers unchanged).
 *
 * Touch routing needs no special case: the map and the deck are separate
 * Views in one LinearLayout, so touches on the top half go to the SDL
 * surface and touches on the bottom half go to ThorDeck.
 *
 * Anything else falls back to the existing single-screen game: fully
 * unfolded (FLAT), folded closed (outer screen), a vertical hinge, or a
 * hinge too close to an edge to split usefully.
 *
 * Not tested on a real X Fold 6: HALF_OPENED is typically reported only
 * around 70-110 degrees, OriginOS flex mode may vary, and re-parenting the
 * SDL surface can recreate it (SDL handles surfaceChanged).
 *
 * Diagnosis: OriginOS system hover can take over half-fold before the app
 * sees it, so every WindowLayoutInfo is logged (tag ThorAoK) — not just
 * the half-fold case — to show what the system actually reports.
 */
final class XFoldHalfFold {
    private static final String TAG = "ThorAoK";
    // A hinge this close to an edge leaves no usable half; ignore it.
    private static final float MIN_SPLIT_FRACTION = 0.15f;
    private static final float MAX_SPLIT_FRACTION = 0.85f;
    // Re-apply only when the split moved by more than this, in pixels.
    private static final int SPLIT_EPSILON_PX = 8;
    // The deck keeps the full bottom-half height / design grid (proportions
    // unchanged); only its view is made narrower and centred.
    private static final float DECK_WIDTH_RATIO = 2f / 3f;

    private final Activity activity;
    private final View gameView;
    private final ViewGroup gameLayout;
    private final WindowInfoTrackerCallbackAdapter tracker;
    private final Consumer<WindowLayoutInfo> listener = this::onLayoutInfo;

    private LinearLayout splitLayout;
    private ThorDeck deck;
    private View hingeGap;
    private boolean halfFolded;
    private int splitY = -1;

    XFoldHalfFold(Activity activity, View gameView, ViewGroup gameLayout) {
        this.activity = activity;
        this.gameView = gameView;
        this.gameLayout = gameLayout;
        this.tracker = new WindowInfoTrackerCallbackAdapter(WindowInfoTracker.getOrCreate(activity));
    }

    void start() {
        Log.i(TAG, "half-fold listener started");
        tracker.addListener(activity::runOnUiThread, listener);
    }

    void stop() {
        try {
            tracker.removeListener(listener);
        } catch (Exception ignored) {
            // Listener was never added, or already removed.
        }
        exitHalfFold();
        if (deck != null) {
            deck.stop();
            deck = null;
        }
    }

    void pause() {
        if (deck != null) deck.stop();
    }

    void resume() {
        if (deck != null && halfFolded) deck.start();
    }

    private void onLayoutInfo(WindowLayoutInfo info) {
        // Log everything the system reports, so a missing half-fold can be
        // told apart from a half-fold that fails the checks below.
        boolean sawFold = false;
        for (DisplayFeature feature : info.getDisplayFeatures()) {
            if (feature instanceof FoldingFeature) {
                sawFold = true;
                FoldingFeature fold = (FoldingFeature) feature;
                Log.i(TAG, "layout: FoldingFeature state=" + fold.getState()
                        + " orientation=" + fold.getOrientation()
                        + " separating=" + fold.isSeparating()
                        + " bounds=" + fold.getBounds());
            } else {
                Log.i(TAG, "layout: DisplayFeature " + feature.getClass().getSimpleName()
                        + " bounds=" + feature.getBounds());
            }
        }
        if (!sawFold) {
            Log.i(TAG, "layout: no FoldingFeature, features=" + info.getDisplayFeatures().size());
        }
        FoldingFeature fold = halfFoldFeature(info);
        if (fold == null) {
            exitHalfFold();
            return;
        }
        int windowH = windowHeight();
        if (windowH <= 0) return;
        Rect bounds = fold.getBounds();
        int top = bounds.top;
        int hingeH = bounds.height();
        if (top < windowH * MIN_SPLIT_FRACTION || top > windowH * MAX_SPLIT_FRACTION) {
            Log.i(TAG, "layout: hinge outside 15%-85%, top=" + top + " windowH=" + windowH);
            exitHalfFold();
            return;
        }
        enterHalfFold(top, hingeH, windowH);
    }

    /** The half-fold feature, if any: HALF_OPENED, horizontal hinge, separating. */
    private static FoldingFeature halfFoldFeature(WindowLayoutInfo info) {
        for (DisplayFeature feature : info.getDisplayFeatures()) {
            if (!(feature instanceof FoldingFeature)) continue;
            FoldingFeature fold = (FoldingFeature) feature;
            if (fold.getState() == FoldingFeature.State.HALF_OPENED
                    && fold.getOrientation() == FoldingFeature.Orientation.HORIZONTAL
                    && fold.isSeparating()) {
                return fold;
            }
        }
        return null;
    }

    private int windowHeight() {
        if (Build.VERSION.SDK_INT >= 30) {
            return activity.getWindowManager().getCurrentWindowMetrics().getBounds().height();
        }
        return activity.getWindow().getDecorView().getHeight();
    }

    private void enterHalfFold(int top, int hingeH, int windowH) {
        if (halfFolded && Math.abs(top - splitY) <= SPLIT_EPSILON_PX) return;
        int bottomH = windowH - top - hingeH;
        if (bottomH <= 0) {
            exitHalfFold();
            return;
        }
        try {
            ThorBridge.setDualScreen(true);
            // Match the game frame to the top area's aspect: the map then
            // fills the whole top area, correct proportions, no black bars.
            int areaW = activity.getWindow().getDecorView().getWidth();
            if (areaW > 0) ThorBridge.setFoldFrame(areaW, top);
        } catch (UnsatisfiedLinkError ignored) {
            // Engine not loaded; the deck will not start without it.
        }
        if (splitLayout == null) {
            splitLayout = new LinearLayout(activity);
            splitLayout.setOrientation(LinearLayout.VERTICAL);
        }
        if (deck == null) {
            deck = new ThorDeck(activity);
        }
        // Re-parent the SDL surface out of its full-screen layout.
        detach(gameView);
        detach(deck);
        if (hingeGap == null) {
            hingeGap = new View(activity);
            hingeGap.setBackgroundColor(0xFF0E0D0B);
        }
        detach(hingeGap);
        splitLayout.removeAllViews();
        splitLayout.addView(gameView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, top));
        splitLayout.addView(hingeGap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, hingeH));
        // Keep the deck's full bottom-half height and its wide design grid
        // (proportions unchanged); reduce only the view width and centre it.
        int bottomW = activity.getWindow().getDecorView().getWidth();
        if (bottomW > 0) deck.setDesignAspect(bottomW / (float) bottomH);
        int deckW = bottomW > 0 ? (int) (bottomW * DECK_WIDTH_RATIO)
                                : ViewGroup.LayoutParams.MATCH_PARENT;
        LinearLayout.LayoutParams deckLp = new LinearLayout.LayoutParams(deckW, bottomH);
        deckLp.gravity = Gravity.CENTER_HORIZONTAL;
        splitLayout.addView(deck, deckLp);
        activity.setContentView(splitLayout);
        deck.start();
        halfFolded = true;
        splitY = top;
        Log.i(TAG, "half-fold: map top " + top + "px, hinge " + hingeH + "px, deck bottom " + bottomH + "px, deck width " + deckW + "px");
    }

    private void exitHalfFold() {
        if (!halfFolded && splitLayout == null) return;
        halfFolded = false;
        splitY = -1;
        if (deck != null) deck.stop();
        if (splitLayout != null) splitLayout.removeAllViews();
        // Put the SDL surface back where SDLActivity put it, full-screen.
        detach(gameView);
        gameLayout.removeAllViews();
        gameLayout.addView(gameView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        activity.setContentView(gameLayout);
        try {
            ThorBridge.setDualScreen(false);
            // Restore the frame size made at game start.
            ThorBridge.restoreFoldFrame();
        } catch (UnsatisfiedLinkError ignored) {
        }
    }

    private static void detach(View view) {
        if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }
}
