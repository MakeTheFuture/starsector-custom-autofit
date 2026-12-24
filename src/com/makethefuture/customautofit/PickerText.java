package com.makethefuture.customautofit;

/**
 * Pure text helpers for the picker window (no Starsector classes), unit-tested so wording can never overflow its box.
 */
final class PickerText {

    private PickerText() {
    }

    /** Hint under the "Live Build Preview" heading. Short enough to always fit the preview column with margin. */
    static final String PREVIEW_HINT = "Scroll: Zoom  |  Drag: Pan  |  Right-click: Reset";

    /** Heading of the preview column. */
    static final String PREVIEW_HEADING = "Live Build Preview  -  nothing changes until Apply";

    /** Lines reserved for the active-preset description (it is a fixed box so it can never overlap the toggle row). */
    static final int ACTIVE_LINES = 2;

    /** Conservative average glyph width (logical px) of Fonts.DEFAULT_SMALL used to estimate characters per line. */
    static final float AVG_CHAR_W = 5.8f;

    /** Measures rendered text width in logical px (Starsector's computeStringWidth at runtime, a bitmap-font table in tests). */
    interface Measurer {
        float width(String text);
    }

    /**
     * "Selected: X (Y OP)  |  Logistics: A/B  |  Compatible: C/D" for the action row. The roomy double-spaced separators are used
     * when they fit in availW; otherwise single spaces, so the label never wraps onto a second line over the Clear Selected button.
     */
    static String statusLine(int selCount, int selOp, int logiCount, int maxLogi, int compat, int total,
                             float availW, Measurer m) {
        String head = "Selected: " + selCount + " (" + selOp + " OP)";
        String logi = "Logistics: " + logiCount + "/" + maxLogi;
        String comp = "Compatible: " + compat + "/" + total;
        String roomy = head + "  |  " + logi + "  |  " + comp;
        if (m == null || m.width(roomy) <= availW) return roomy;
        return head + " | " + logi + " | " + comp;
    }

    /** "Active (Core): Burst - ..." line for a preset, limited so it wraps to at most ACTIVE_LINES lines. */
    static String activePresetLine(FitPreset preset, float widthPx) {
        FitPreset p = preset != null ? preset : FitPreset.BALANCED;
        String full = "Active (" + p.getCategoryLabel() + "): " + p.getDisplayName() + " - " + p.getShortDescription();
        return clampToLines(full, charsPerLine(widthPx), ACTIVE_LINES);
    }

    static int charsPerLine(float widthPx) {
        return Math.max(20, (int) Math.floor(widthPx / AVG_CHAR_W));
    }

    /**
     * Returns text unchanged when it fits in maxLines lines of charsPerLine characters (with 10% word-wrap slack),
     * else cuts at a word boundary and appends "...".
     */
    static String clampToLines(String text, int charsPerLine, int maxLines) {
        if (text == null) return "";
        int budget = (int) Math.floor(charsPerLine * maxLines * 0.9f);
        if (text.length() <= budget) return text;
        int cut = budget - 3;
        if (cut < 1) cut = 1;
        int sp = text.lastIndexOf(' ', cut);
        if (sp > budget / 2) cut = sp;
        String head = text.substring(0, cut);
        while (head.endsWith(" ") || head.endsWith(";") || head.endsWith(",") || head.endsWith("-")) {
            head = head.substring(0, head.length() - 1);
        }
        return head + "...";
    }
}
