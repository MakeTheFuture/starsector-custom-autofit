package com.makethefuture.customautofit;

/**
 * Pure-Java geometry of the Custom Autofit picker window (no Starsector or OpenGL classes) so the layout can be
 * unit-tested at every UI scale.
 *
 * All values are in Starsector's LOGICAL ("virtual") UI units: Global.getSettings().getScreenWidth()/Height() already
 * equal physicalPixels / getScreenScaleMult(), and PositionAPI / InputEventAPI coordinates use the same space. Only
 * glScissor works in physical framebuffer pixels (see PreviewViewportState.scissorRect).
 *
 * The window is capped at 1180 x 700 logical units, so at 1920x1080 @100%, 2560x1440 @150% and 1920x1080 @150%
 * (1280x720 logical) the columns are the same width and only the vertical room differs.
 */
final class PickerLayout {

    static final float PAD = 16f;
    static final float COL_GAP = 24f;
    static final float TITLE_H = 26f;
    static final float FOOTER_H = 42f;
    static final float HEADER_H_PLAIN = 256f;
    static final float HEADER_H_CARRIER = 284f;
    static final float PREVIEW_HEADER_H = 38f;
    static final float SHIP_PREVIEW_H = 148f;
    static final float MAX_DIALOG_W = 1180f;
    static final float MAX_DIALOG_H = 700f;
    /** Minimum gap between the window and each screen edge when the screen is small enough to matter. */
    static final float SCREEN_MARGIN = 30f;
    static final float MIN_LIST_H = 110f;
    static final float MIN_PREVIEW_H = 140f;
    static final float PRESET_GAP = 6f;

    // Action row (status text | Clear Selected | Show Incompatible), measured from the row's right edge.
    static final float CLEAR_BTN_W = 114f;
    static final float CLEAR_FROM_RIGHT = 262f;
    static final float INCOMPAT_W = 142f;
    /** Width kept free to the right of the status text (Clear + Show Incompatible + gaps). */
    static final float STATUS_RESERVE = 268f;

    /** Left inset of the right-hand preview stats so headings and text never touch the pane border. */
    static final float PREVIEW_PAD_L = 8f;
    /** Room kept clear on the right of section headings for the scroll bar. */
    static final float SCROLLBAR_W = 14f;

    // Footer buttons: [Apply ......][gap][Save ......]            [Cancel]
    static final float APPLY_W = 248f;
    static final float SAVE_W = 188f;
    static final float CANCEL_W = 128f;
    static final float FOOTER_GAP = 10f;

    /** Fractions of the row given to the Cargo / Storage / Market / Black Mkt toggles; Strip First takes the remainder. */
    static final float[] TOGGLE_FRACTIONS = {0.19f, 0.21f, 0.19f, 0.21f};

    /** Widths of the five inventory / behavior toggles (Cargo, Storage, Market, Black Mkt, Strip First); they sum to rowW. */
    static float[] toggleWidths(float rowW) {
        float[] w = new float[5];
        float used = 0f;
        for (int i = 0; i < 4; i++) {
            w[i] = rowW * TOGGLE_FRACTIONS[i];
            used += w[i];
        }
        w[4] = rowW - used;
        return w;
    }

    final float screenW;
    final float screenH;
    final float dialogW;
    final float dialogH;
    /** Top-left corner of the window inside the full-screen overlay (y measured down from the top). */
    final float dialogX;
    final float dialogY;
    final float innerW;
    final float leftW;
    final float rightW;
    final float rightX;
    final float dividerX;
    final float columnsTopY;
    final float leftHeaderH;
    final float filterTopY;
    final float leftRowW;
    final float presetBtnW;
    final float statusW;
    final float shipPreviewTopY;
    final float previewTopY;
    final float previewH;
    final float previewElementW;
    final float previewHeadingW;

    private PickerLayout(float screenW, float screenH, float scale, boolean carrier) {
        this.screenW = screenW;
        this.screenH = screenH;
        float maxW = Math.max(200f, screenW - SCREEN_MARGIN * 2f);
        float maxH = Math.max(200f, screenH - SCREEN_MARGIN * 2f);
        dialogW = (float) Math.floor(Math.min(maxW, MAX_DIALOG_W));
        dialogH = (float) Math.floor(Math.min(maxH, MAX_DIALOG_H));
        dialogX = snap((screenW - dialogW) * 0.5f, scale);
        dialogY = snap((screenH - dialogH) * 0.5f, scale);
        innerW = dialogW - PAD * 2f;
        leftW = (float) Math.floor((innerW - COL_GAP) * 0.58f);
        rightW = innerW - COL_GAP - leftW;
        rightX = PAD + leftW + COL_GAP;
        dividerX = PAD + leftW + COL_GAP * 0.5f;
        columnsTopY = PAD + TITLE_H + 6f;
        leftHeaderH = carrier ? HEADER_H_CARRIER : HEADER_H_PLAIN;
        filterTopY = columnsTopY + leftHeaderH + 2f;
        leftRowW = leftW - 6f;
        presetBtnW = (leftRowW - PRESET_GAP * 2f) / 3f;
        statusW = leftRowW - STATUS_RESERVE;
        shipPreviewTopY = columnsTopY + PREVIEW_HEADER_H + 2f;
        previewTopY = shipPreviewTopY + SHIP_PREVIEW_H + 6f;
        previewH = Math.max(MIN_PREVIEW_H, dialogH - previewTopY - FOOTER_H - PAD - 4f);
        previewElementW = rightW - PREVIEW_PAD_L;
        previewHeadingW = previewElementW - SCROLLBAR_W;
    }

    static PickerLayout compute(float screenW, float screenH, float scale, boolean carrier) {
        return new PickerLayout(screenW, screenH, scale > 0f ? scale : 1f, carrier);
    }

    /** Top of the hullmod list for a tag filter bar of the given number of 24 px rows. */
    float listTopY(int filterRows) {
        return filterTopY + Math.max(1, filterRows) * 24f;
    }

    float listHeight(int filterRows) {
        return Math.max(MIN_LIST_H, dialogH - listTopY(filterRows) - FOOTER_H - PAD - 4f);
    }

    /** Bottom edge (y down from the window top) shared by the hullmod list and the preview stats pane. */
    float contentBottomY() {
        return dialogH - FOOTER_H - PAD - 4f;
    }

    /** Rounds a logical coordinate to the nearest whole PHYSICAL pixel (1.25x would otherwise give half pixels). */
    static float snap(float v, float scale) {
        float s = scale > 0f ? scale : 1f;
        return Math.round(v * s) / s;
    }
}
