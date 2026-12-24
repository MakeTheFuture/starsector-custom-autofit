package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java model of the vanilla-style hullmod tag filter bar in the Custom Autofit picker
 * (no game UI, no OpenGL, fully unit-tested):
 * - collects the UI tags that visible hullmods actually carry and orders them like vanilla
 *   (Defenses, Engines, Logistics, Weapons, Special, Requires Dock, then modded tags alphabetically)
 * - counts hullmods per pill (All / Selected / each tag), respecting "Show Incompatible"
 * - filters the picker list for the active pill (case-insensitive, trimmed tag matching)
 * - falls back to All when the active tag pill no longer has any matches
 * - wraps pills onto compact rows that never exceed the column width
 */
public final class HullmodTagFilter {

    /** Sentinel filter id: every visible hullmod. (Not a legal tag name, so no modded tag can collide.) */
    public static final String ALL = "*all";
    /** Sentinel filter id: only the hullmods the player has ticked. */
    public static final String SELECTED = "*selected";

    /** Vanilla refit-screen tag order. Anything else sorts alphabetically after these. */
    public static final String[] VANILLA_TAG_ORDER = {
        "Defenses", "Engines", "Logistics", "Weapons", "Special", "Requires Dock"
    };

    private HullmodTagFilter() {
    }

    /** One filter pill: the filter id to store as the active filter, its display label and its hullmod count. */
    public static final class Pill {
        public final String filterId;
        public final String label;
        public final int count;

        Pill(String filterId, String label, int count) {
            this.filterId = filterId;
            this.label = label;
            this.count = count;
        }

        /** Text drawn on the button, e.g. "Engines (3)". */
        public String text() {
            return label + " (" + count + ")";
        }
    }

    /** Horizontal slot of a pill inside the bar. */
    public static final class Slot {
        public final int row;
        public final float x;
        public final float width;

        Slot(int row, float x, float width) {
            this.row = row;
            this.x = x;
            this.width = width;
        }
    }

    /** Lower-cased, trimmed tag key ("" for null/blank). */
    public static String normalizeTag(String tag) {
        return tag == null ? "" : tag.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isVisible(HullmodCatalogHelper.PickerEntry e, boolean showIncompatible) {
        return e != null && (e.applicable || showIncompatible);
    }

    private static boolean isSelected(HullmodCatalogHelper.PickerEntry e, Set<String> selected) {
        return e != null && selected != null && selected.contains(e.id) && e.applicable && !e.alreadyBuiltInOrSMod;
    }

    private static boolean hasTag(HullmodCatalogHelper.PickerEntry e, String tagKey) {
        if (tagKey.isEmpty()) return false;
        for (String t : e.uiTags) {
            if (tagKey.equals(normalizeTag(t))) return true;
        }
        return false;
    }

    /** Number of hullmods shown by the All pill (respects Show Incompatible). */
    public static int countAll(List<HullmodCatalogHelper.PickerEntry> entries, boolean showIncompatible) {
        int n = 0;
        if (entries == null) return 0;
        for (HullmodCatalogHelper.PickerEntry e : entries) {
            if (isVisible(e, showIncompatible)) n++;
        }
        return n;
    }

    /** Number of ticked, installable hullmods (what the Selected pill shows). */
    public static int countSelected(List<HullmodCatalogHelper.PickerEntry> entries, Set<String> selected) {
        int n = 0;
        if (entries == null) return 0;
        for (HullmodCatalogHelper.PickerEntry e : entries) {
            if (isSelected(e, selected)) n++;
        }
        return n;
    }

    /** Number of visible hullmods carrying the given tag (case-insensitive, trimmed). */
    public static int countTag(List<HullmodCatalogHelper.PickerEntry> entries, boolean showIncompatible, String tag) {
        String key = normalizeTag(tag);
        int n = 0;
        if (entries == null) return 0;
        for (HullmodCatalogHelper.PickerEntry e : entries) {
            if (isVisible(e, showIncompatible) && hasTag(e, key)) n++;
        }
        return n;
    }

    private static int vanillaIndex(String tagKey) {
        for (int i = 0; i < VANILLA_TAG_ORDER.length; i++) {
            if (VANILLA_TAG_ORDER[i].toLowerCase(Locale.ROOT).equals(tagKey)) return i;
        }
        return -1;
    }

    /**
     * Tag pills (no All / Selected) for the visible hullmods: only tags carried by at least one visible hullmod,
     * vanilla tags first in vanilla order, then modded tags alphabetically (case-insensitive).
     * The pill's filterId is the normalized tag key, its label is the vanilla spelling or the first spelling seen.
     */
    public static List<Pill> collectTagPills(List<HullmodCatalogHelper.PickerEntry> entries, boolean showIncompatible) {
        Map<String, String> labels = new LinkedHashMap<String, String>();
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        if (entries != null) {
            for (HullmodCatalogHelper.PickerEntry e : entries) {
                if (!isVisible(e, showIncompatible)) continue;
                Set<String> seenOnThisEntry = new HashSet<String>();
                for (String raw : e.uiTags) {
                    String key = normalizeTag(raw);
                    if (key.isEmpty() || !seenOnThisEntry.add(key)) continue;
                    if (!labels.containsKey(key)) {
                        int vi = vanillaIndex(key);
                        labels.put(key, vi >= 0 ? VANILLA_TAG_ORDER[vi] : raw.trim());
                        counts.put(key, 0);
                    }
                    counts.put(key, counts.get(key) + 1);
                }
            }
        }
        List<String> keys = new ArrayList<String>(labels.keySet());
        Collections.sort(keys, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int ia = vanillaIndex(a);
                int ib = vanillaIndex(b);
                if (ia >= 0 && ib >= 0) return ia - ib;
                if (ia >= 0) return -1;
                if (ib >= 0) return 1;
                return a.compareTo(b);
            }
        });
        List<Pill> out = new ArrayList<Pill>();
        for (String key : keys) {
            out.add(new Pill(key, labels.get(key), counts.get(key)));
        }
        return out;
    }

    /** The full pill row: All, Selected, then the tag pills. */
    public static List<Pill> buildPills(List<HullmodCatalogHelper.PickerEntry> entries, boolean showIncompatible,
                                        Set<String> selected) {
        List<Pill> out = new ArrayList<Pill>();
        out.add(new Pill(ALL, "All", countAll(entries, showIncompatible)));
        out.add(new Pill(SELECTED, "Selected", countSelected(entries, selected)));
        out.addAll(collectTagPills(entries, showIncompatible));
        return out;
    }

    /** Normalizes a stored filter id: null/blank means All; sentinels pass through; tags are trimmed + lower-cased. */
    public static String normalizeFilter(String filter) {
        if (filter == null || filter.trim().isEmpty()) return ALL;
        String f = filter.trim();
        if (ALL.equals(f) || SELECTED.equals(f)) return f;
        String key = normalizeTag(f);
        return key.isEmpty() ? ALL : key;
    }

    /**
     * Returns the filter that should really be active: a tag whose pill has no visible matches any more
     * (for example after turning Show Incompatible off) falls back to All. Selected stays Selected even when empty
     * so the list can show "No hullmods selected." instead of jumping away from under the player.
     */
    public static String resolveActive(List<HullmodCatalogHelper.PickerEntry> entries, boolean showIncompatible,
                                       Set<String> selected, String active) {
        String f = normalizeFilter(active);
        if (ALL.equals(f) || SELECTED.equals(f)) return f;
        return countTag(entries, showIncompatible, f) > 0 ? f : ALL;
    }

    /** The hullmods the picker list should show for the active filter, in the incoming (sorted) order. */
    public static List<HullmodCatalogHelper.PickerEntry> filter(List<HullmodCatalogHelper.PickerEntry> entries,
                                                                boolean showIncompatible, Set<String> selected,
                                                                String active) {
        List<HullmodCatalogHelper.PickerEntry> out = new ArrayList<HullmodCatalogHelper.PickerEntry>();
        if (entries == null) return out;
        String f = resolveActive(entries, showIncompatible, selected, active);
        for (HullmodCatalogHelper.PickerEntry e : entries) {
            if (!isVisible(e, showIncompatible)) continue;
            if (ALL.equals(f)) {
                out.add(e);
            } else if (SELECTED.equals(f)) {
                if (isSelected(e, selected)) out.add(e);
            } else if (hasTag(e, f)) {
                out.add(e);
            }
        }
        return out;
    }

    /**
     * Greedy left-to-right pill layout. A pill moves to the next row when it would not fit in {@code totalWidth};
     * a pill wider than the whole bar is clamped to {@code totalWidth} and gets a row of its own.
     */
    public static Slot[] layout(float[] widths, float totalWidth, float gap) {
        int n = widths == null ? 0 : widths.length;
        Slot[] slots = new Slot[n];
        int row = 0;
        float x = 0f;
        for (int i = 0; i < n; i++) {
            float w = Math.max(1f, Math.min(widths[i], totalWidth));
            if (x > 0f && x + w > totalWidth + 0.01f) {
                row++;
                x = 0f;
            }
            slots[i] = new Slot(row, x, w);
            x += w + gap;
        }
        return slots;
    }

    /** Number of rows used by a layout (0 for no pills). */
    public static int rowCount(Slot[] slots) {
        int rows = 0;
        if (slots != null) {
            for (Slot s : slots) rows = Math.max(rows, s.row + 1);
        }
        return rows;
    }

    /** Convenience for UI code: the tags of a spec as a clean list. */
    public static List<String> cleanTags(Collection<String> raw) {
        List<String> out = new ArrayList<String>();
        if (raw == null) return out;
        Set<String> seen = new HashSet<String>();
        for (String t : raw) {
            String key = normalizeTag(t);
            if (!key.isEmpty() && seen.add(key)) out.add(t.trim());
        }
        return out;
    }
}
