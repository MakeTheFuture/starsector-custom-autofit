package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java helper for the Custom Autofit Hullmod Picker UI:
 * - Resolves Starsector %s hullmod description templates safely (never throws on mismatched params)
 * - Formats category/UI tag summaries
 * - Sorts picker entries cleanly (compatible first, then by name; incompatible at bottom)
 */
public class HullmodCatalogHelper {

    public static class PickerEntry {
        public final String id;
        public final String displayName;
        public final String spriteName;
        public final int opCost;
        public final String tagsSummary;
        public final String shortDescription;
        public final String fullDescription;
        public final boolean applicable;
        public final String unapplicableReason;
        public final boolean alreadyBuiltInOrSMod;
        public final boolean logistics;
        /** Raw UI tags of the hullmod (e.g. Engines, Defenses, Requires Dock, modded tags), trimmed and de-duplicated. */
        public final List<String> uiTags;

        public PickerEntry(String id, String displayName, String spriteName, int opCost,
                           String tagsSummary, String shortDescription, String fullDescription,
                           boolean applicable, String unapplicableReason,
                           boolean alreadyBuiltInOrSMod, boolean logistics) {
            this(id, displayName, spriteName, opCost, tagsSummary, shortDescription, fullDescription,
                    applicable, unapplicableReason, alreadyBuiltInOrSMod, logistics, splitTagsSummary(tagsSummary));
        }

        public PickerEntry(String id, String displayName, String spriteName, int opCost,
                           String tagsSummary, String shortDescription, String fullDescription,
                           boolean applicable, String unapplicableReason,
                           boolean alreadyBuiltInOrSMod, boolean logistics, Collection<String> uiTags) {
            this.uiTags = Collections.unmodifiableList(HullmodTagFilter.cleanTags(uiTags));
            this.id = id;
            this.displayName = displayName != null && !displayName.isEmpty() ? displayName : id;
            this.spriteName = spriteName;
            this.opCost = Math.max(0, opCost);
            this.tagsSummary = tagsSummary != null ? tagsSummary : "";
            this.shortDescription = shortDescription != null ? shortDescription : "";
            this.fullDescription = fullDescription != null ? fullDescription : "";
            this.applicable = applicable;
            this.unapplicableReason = unapplicableReason != null ? unapplicableReason : "";
            this.alreadyBuiltInOrSMod = alreadyBuiltInOrSMod;
            this.logistics = logistics;
        }
    }

    /** Splits a "Defenses, Engines" summary back into tags (used by the legacy constructor). */
    static List<String> splitTagsSummary(String summary) {
        List<String> out = new ArrayList<String>();
        if (summary == null || summary.trim().isEmpty()) return out;
        for (String part : summary.split(",")) {
            if (!part.trim().isEmpty()) out.add(part.trim());
        }
        return out;
    }

    public static String formatDescriptionTemplate(String template, String[] params) {
        if (template == null || template.isEmpty()) return "";
        StringBuilder out = new StringBuilder(template.length() + 32);
        int paramIdx = 0;
        int len = template.length();
        for (int i = 0; i < len; i++) {
            char c = template.charAt(i);
            if (c == '%' && i + 1 < len) {
                char next = template.charAt(i + 1);
                if (next == '%') {
                    out.append('%');
                    i++;
                    continue;
                }
                if (next == 's' || next == 'd' || next == 'f') {
                    String replacement = (params != null && paramIdx < params.length && params[paramIdx] != null)
                            ? params[paramIdx]
                            : "?";
                    out.append(replacement);
                    paramIdx++;
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString().trim();
    }

    public static String summarizeOneLine(String fullText, int maxChars) {
        if (fullText == null) return "";
        String collapsed = fullText.replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
        if (collapsed.length() <= maxChars || maxChars < 10) {
            return collapsed;
        }
        return collapsed.substring(0, maxChars - 3).trim() + "...";
    }

    public static String formatUiTags(Set<String> uiTags) {
        if (uiTags == null || uiTags.isEmpty()) return "";
        List<String> sorted = new ArrayList<String>();
        for (String tag : uiTags) {
            if (tag != null && !tag.trim().isEmpty()) {
                sorted.add(tag.trim());
            }
        }
        if (sorted.isEmpty()) return "";
        Collections.sort(sorted, String.CASE_INSENSITIVE_ORDER);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < sorted.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(sorted.get(i));
        }
        return sb.toString();
    }

    public static void sortEntries(List<PickerEntry> entries, final Set<String> initiallySelected) {
        if (entries == null) return;
        Collections.sort(entries, new Comparator<PickerEntry>() {
            @Override
            public int compare(PickerEntry a, PickerEntry b) {
                boolean aCompat = a.applicable && !a.alreadyBuiltInOrSMod;
                boolean bCompat = b.applicable && !b.alreadyBuiltInOrSMod;
                if (aCompat != bCompat) return aCompat ? -1 : 1;

                boolean aSel = initiallySelected != null && initiallySelected.contains(a.id);
                boolean bSel = initiallySelected != null && initiallySelected.contains(b.id);
                if (aSel != bSel) return aSel ? -1 : 1;

                return a.displayName.compareToIgnoreCase(b.displayName);
            }
        });
    }
}
