package com.customautofit;

/**
 * Pure-Java zoom / pan model for the graphical ship preview in the Custom Autofit window (no OpenGL, no Starsector
 * classes) so every bit of the math can be unit-tested.
 *
 * Coordinates are "screen" units relative to the CENTER of the preview box: a point p of the fitted ship picture
 * (also relative to the box center) is drawn at p * zoom + (panX, panY). Y points up, like Starsector's UI.
 */
public final class PreviewViewportState {

    public static final float MIN_ZOOM = 1.0f;
    /** High enough for individual point-defense turrets on capitals such as the Onslaught or Paragon. */
    public static final float MAX_ZOOM = 5.0f;
    /** Zoom multiplier per mouse wheel notch. */
    public static final float ZOOM_STEP = 1.20f;
    /** Two left clicks within this many milliseconds and pixels count as a double-click (reset). */
    public static final long DOUBLE_CLICK_MS = 300L;
    public static final float DOUBLE_CLICK_PX = 6f;

    private float zoom = MIN_ZOOM;
    private float panX = 0f;
    private float panY = 0f;
    private boolean dragging = false;
    private float lastX;
    private float lastY;

    private boolean hasLastClick = false;
    private long lastClickMs;
    private float lastClickX;
    private float lastClickY;

    // Extents used by the pan clamp (half sizes, in box pixels at zoom 1).
    private float boxHalfW = 100f;
    private float boxHalfH = 100f;
    private float contentHalfW = 100f;
    private float contentHalfH = 100f;

    public float getZoom() { return zoom; }
    public float getPanX() { return panX; }
    public float getPanY() { return panY; }
    public boolean isDragging() { return dragging; }
    public boolean isZoomedIn() { return zoom > 1.001f; }

    /** Back to the fit-to-box view: zoom 1.0, no pan, no drag in progress. */
    public void reset() {
        zoom = MIN_ZOOM;
        panX = 0f;
        panY = 0f;
        dragging = false;
        hasLastClick = false;
    }

    /**
     * Tells the model how big the preview box and the fitted ship picture are (half sizes at zoom 1) so panning can be
     * limited and the ship can never be dragged completely out of view. Re-clamps the current pan.
     */
    public void setExtents(float boxW, float boxH, float contentW, float contentH) {
        boxHalfW = Math.max(1f, boxW * 0.5f);
        boxHalfH = Math.max(1f, boxH * 0.5f);
        contentHalfW = Math.max(1f, contentW * 0.5f);
        contentHalfH = Math.max(1f, contentH * 0.5f);
        clampPan();
    }

    /** Largest allowed |pan| on the X axis at the current zoom. */
    public float maxPanX() {
        return maxPan(contentHalfW, boxHalfW);
    }

    /** Largest allowed |pan| on the Y axis at the current zoom. */
    public float maxPanY() {
        return maxPan(contentHalfH, boxHalfH);
    }

    private float maxPan(float contentHalf, float boxHalf) {
        if (zoom <= 1.001f) return 0f;
        // The ship's far edge may travel until a quarter of the box half-size of it is still showing.
        return Math.max(0f, zoom * contentHalf - boxHalf * 0.25f);
    }

    private void clampPan() {
        if (zoom <= 1.001f) {
            zoom = Math.max(MIN_ZOOM, zoom);
            panX = 0f;
            panY = 0f;
            return;
        }
        float mx = maxPanX();
        float my = maxPanY();
        panX = Math.max(-mx, Math.min(mx, panX));
        panY = Math.max(-my, Math.min(my, panY));
    }

    /**
     * Zooms by 'notches' wheel steps (positive = in), keeping the point of the ship under the cursor where it is.
     * cursorDx / cursorDy are the cursor position relative to the preview box center.
     */
    public void zoomAt(int notches, float cursorDx, float cursorDy) {
        if (notches == 0) return;
        float newZoom = zoom * (float) Math.pow(ZOOM_STEP, notches);
        newZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, newZoom));
        if (newZoom == zoom) return;
        float ratio = newZoom / zoom;
        // Point under the cursor is p = (c - pan) / zoom; keep it at c after the zoom: pan' = c - p * zoom'.
        panX = cursorDx - (cursorDx - panX) * ratio;
        panY = cursorDy - (cursorDy - panY) * ratio;
        zoom = newZoom;
        clampPan();
    }

    /** Starts a left-button drag at the cursor position. */
    public void beginDrag(float x, float y) {
        dragging = true;
        lastX = x;
        lastY = y;
    }

    /** Applies the cursor movement since the last call to the pan (no-op unless dragging). */
    public void dragTo(float x, float y) {
        if (!dragging) return;
        panX += x - lastX;
        panY += y - lastY;
        lastX = x;
        lastY = y;
        clampPan();
    }

    public void endDrag() {
        dragging = false;
    }

    /**
     * Registers a left click inside the preview. Returns true when it completes a double-click (two clicks within
     * 300 ms and 6 px), in which case the view is reset and no drag starts; otherwise a drag begins.
     */
    public boolean onLeftDown(float x, float y, long nowMs) {
        if (hasLastClick && nowMs - lastClickMs <= DOUBLE_CLICK_MS && nowMs >= lastClickMs
                && Math.abs(x - lastClickX) <= DOUBLE_CLICK_PX && Math.abs(y - lastClickY) <= DOUBLE_CLICK_PX) {
            reset();
            return true;
        }
        hasLastClick = true;
        lastClickMs = nowMs;
        lastClickX = x;
        lastClickY = y;
        beginDrag(x, y);
        return false;
    }

    /** True when (mx, my) is inside the rectangle (x..x+w, y..y+h), edges included. */
    public static boolean contains(float x, float y, float w, float h, float mx, float my) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    /**
     * OpenGL scissor rectangle {x, y, w, h} in framebuffer pixels for the INTERIOR (1 virtual px inside the border) of
     * a panel at virtual (x, y, w, h). 'screenScale' is Global.getSettings().getScreenScaleMult() (1.0 normally, e.g.
     * 2.0 on HiDPI displays). Width and height are never negative.
     */
    public static int[] scissorRect(float x, float y, float w, float h, float screenScale) {
        int sx = (int) Math.floor((x + 1f) * screenScale);
        int sy = (int) Math.floor((y + 1f) * screenScale);
        int sw = (int) Math.ceil((w - 2f) * screenScale);
        int sh = (int) Math.ceil((h - 2f) * screenScale);
        return new int[] {sx, sy, Math.max(0, sw), Math.max(0, sh)};
    }

    /** Intersection of two {x, y, w, h} scissor rectangles (so an outer UI scissor is never widened). */
    public static int[] intersectScissor(int[] a, int[] b) {
        int x0 = Math.max(a[0], b[0]);
        int y0 = Math.max(a[1], b[1]);
        int x1 = Math.min(a[0] + a[2], b[0] + b[2]);
        int y1 = Math.min(a[1] + a[3], b[1] + b[3]);
        return new int[] {x0, y0, Math.max(0, x1 - x0), Math.max(0, y1 - y0)};
    }
}
