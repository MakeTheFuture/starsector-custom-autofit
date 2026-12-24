package com.makethefuture.customautofit;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java structured report capturing every decision made during a Custom Autofit run:
 * - Header (ship, hull size, active preset + Core/Specialized category, baseline mode, OP used/max)
 * - Preset notes (e.g. Scrapper Zero-Spend market lock)
 * - Hullmods installed (with OP and reason tag) and skipped (with exact reason), plus preserved S-mods/built-ins
 * - Weapons & fighters fitted with exact inventory source (Cargo, Storage, Market, Black Market, Kept) and credit costs
 * - Inventory & credit subtotals
 * - Final vents, capacitors, post-max flux hullmods, and flux dissipation vs weapon+shield load
 */
public class AutofitDecisionReport {

    public enum ItemSource {
        CARGO("Cargo"),
        STORAGE("Storage"),
        MARKET("Market"),
        BLACK_MARKET("Black Market"),
        KEPT_ON_SHIP("Kept on ship");

        private final String label;

        ItemSource(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public static class HullmodDecision {
        public final String id;
        public final String displayName;
        public final int opCost;
        public final String tag;

        public HullmodDecision(String id, String displayName, int opCost, String tag) {
            this.id = id;
            this.displayName = displayName != null && !displayName.isEmpty() ? displayName : id;
            this.opCost = opCost;
            this.tag = tag != null ? tag : "";
        }
    }

    public static class SkippedHullmod {
        public final String id;
        public final String displayName;
        public final String reason;

        public SkippedHullmod(String id, String displayName, String reason) {
            this.id = id;
            this.displayName = displayName != null && !displayName.isEmpty() ? displayName : id;
            this.reason = reason != null ? reason : "Skipped";
        }
    }

    public static class FittedItem {
        public final String name;
        public final String slotDetail;
        public final int opCost;
        public final ItemSource source;
        public final int creditCost;

        public FittedItem(String name, String slotDetail, int opCost, ItemSource source, int creditCost) {
            this.name = name != null ? name : "Unknown";
            this.slotDetail = slotDetail != null ? slotDetail : "";
            this.opCost = Math.max(0, opCost);
            this.source = source != null ? source : ItemSource.CARGO;
            this.creditCost = Math.max(0, creditCost);
        }
    }

    private static class GroupedLine {
        final String name;
        final String slotDetail;
        final int opCost;
        final ItemSource source;
        int count;
        int totalCredits;

        GroupedLine(FittedItem item) {
            this.name = item.name;
            this.slotDetail = item.slotDetail;
            this.opCost = item.opCost;
            this.source = item.source;
            this.count = 1;
            this.totalCredits = item.creditCost;
        }
    }

    private String shipName = "Unknown Ship";
    private String hullSize = "";
    private String presetName = "Balanced";
    private String presetCategory = "Core";
    private String baselineMode = "Custom Autofit";
    private boolean strippedBeforeFit = true;

    private int opUsed = 0;
    private int maxOP = 0;
    private int preservedSpecialHullmods = 0;

    private final List<String> notes = new ArrayList<String>();
    private final List<HullmodDecision> installedHullmods = new ArrayList<HullmodDecision>();
    private final List<SkippedHullmod> skippedHullmods = new ArrayList<SkippedHullmod>();
    private final List<FittedItem> fittedWeapons = new ArrayList<FittedItem>();
    private final List<FittedItem> fittedFighters = new ArrayList<FittedItem>();

    private int ventsFitted = 0;
    private int maxVents = 0;
    private int capsFitted = 0;
    private int maxCaps = 0;
    private float weaponFluxPerSec = 0f;
    private float shieldUpkeepPerSec = 0f;
    private float effectiveDissipation = 0f;
    private float fluxCapacity = 0f;

    public void setHeader(String shipName, String hullSize, String presetName, String baselineMode, boolean strippedBeforeFit) {
        setHeader(shipName, hullSize, presetName, "Core", baselineMode, strippedBeforeFit);
    }

    public void setHeader(String shipName, String hullSize, String presetName, String presetCategory,
                          String baselineMode, boolean strippedBeforeFit) {
        this.shipName = shipName != null ? shipName : "Unknown Ship";
        this.hullSize = hullSize != null ? hullSize : "";
        this.presetName = presetName != null ? presetName : "Balanced";
        this.presetCategory = (presetCategory != null && !presetCategory.isEmpty()) ? presetCategory : "Core";
        this.baselineMode = baselineMode != null ? baselineMode : "Custom Autofit";
        this.strippedBeforeFit = strippedBeforeFit;
    }

    public void addNote(String note) {
        if (note != null && !note.trim().isEmpty()) {
            notes.add(note.trim());
        }
    }

    public List<String> getNotes() {
        return notes;
    }

    public void setOpSummary(int opUsed, int maxOP) {
        this.opUsed = Math.max(0, opUsed);
        this.maxOP = Math.max(0, maxOP);
    }

    public void setPreservedSpecialHullmods(int count) {
        this.preservedSpecialHullmods = Math.max(0, count);
    }

    public void addInstalledHullmod(String id, String displayName, int opCost, String tag) {
        installedHullmods.add(new HullmodDecision(id, displayName, opCost, tag));
    }

    public void addSkippedHullmod(String id, String displayName, String reason) {
        skippedHullmods.add(new SkippedHullmod(id, displayName, reason));
    }

    public void addFittedWeapon(String name, String slotDetail, int opCost, ItemSource source, int creditCost) {
        fittedWeapons.add(new FittedItem(name, slotDetail, opCost, source, creditCost));
    }

    public void addFittedFighter(String name, String slotDetail, int opCost, ItemSource source, int creditCost) {
        fittedFighters.add(new FittedItem(name, slotDetail, opCost, source, creditCost));
    }

    public void setFluxSummary(int ventsFitted, int maxVents, int capsFitted, int maxCaps,
                               float weaponFluxPerSec, float shieldUpkeepPerSec,
                               float effectiveDissipation, float fluxCapacity) {
        this.ventsFitted = Math.max(0, ventsFitted);
        this.maxVents = Math.max(0, maxVents);
        this.capsFitted = Math.max(0, capsFitted);
        this.maxCaps = Math.max(0, maxCaps);
        this.weaponFluxPerSec = Math.max(0f, weaponFluxPerSec);
        this.shieldUpkeepPerSec = Math.max(0f, shieldUpkeepPerSec);
        this.effectiveDissipation = Math.max(0f, effectiveDissipation);
        this.fluxCapacity = Math.max(0f, fluxCapacity);
    }

    public List<HullmodDecision> getInstalledHullmods() {
        return installedHullmods;
    }

    public List<SkippedHullmod> getSkippedHullmods() {
        return skippedHullmods;
    }

    public List<FittedItem> getFittedWeapons() {
        return fittedWeapons;
    }

    public List<FittedItem> getFittedFighters() {
        return fittedFighters;
    }

    public int getCountBySource(ItemSource source) {
        int count = 0;
        for (FittedItem item : fittedWeapons) {
            if (item.source == source) count++;
        }
        for (FittedItem item : fittedFighters) {
            if (item.source == source) count++;
        }
        return count;
    }

    public int getCreditsBySource(ItemSource source) {
        int total = 0;
        for (FittedItem item : fittedWeapons) {
            if (item.source == source) total += item.creditCost;
        }
        for (FittedItem item : fittedFighters) {
            if (item.source == source) total += item.creditCost;
        }
        return total;
    }

    public int getTotalCreditsSpent() {
        int total = 0;
        for (FittedItem item : fittedWeapons) {
            total += item.creditCost;
        }
        for (FittedItem item : fittedFighters) {
            total += item.creditCost;
        }
        return total;
    }

    public int getUnusedOP() {
        return Math.max(0, maxOP - opUsed);
    }

    public String formatCompactSummary() {
        return formatReport(true);
    }

    public String formatFullTextReport() {
        return formatReport(false);
    }

    public String formatCompactTooltip() {
        StringBuilder sb = new StringBuilder();
        sb.append("Last Fit: ").append(shipName);
        if (!hullSize.isEmpty()) sb.append(" (").append(hullSize).append(")");
        sb.append("\nPreset: ").append(presetName).append(" [").append(presetCategory).append("]")
          .append(" | OP: ").append(opUsed).append("/").append(maxOP)
          .append(" (").append(getUnusedOP()).append(" free)");
        for (String note : notes) {
            sb.append("\nNote: ").append(note);
        }
        sb.append("\nHullmods: ").append(installedHullmods.size()).append(" added");
        if (!skippedHullmods.isEmpty()) {
            sb.append(", ").append(skippedHullmods.size()).append(" skipped");
        }
        sb.append("\nOrdnance: ").append(fittedWeapons.size()).append(" weapons");
        if (!fittedFighters.isEmpty()) {
            sb.append(", ").append(fittedFighters.size()).append(" wings");
        }
        sb.append("\nSources: ")
          .append("Cargo ").append(getCountBySource(ItemSource.CARGO))
          .append(", Storage ").append(getCountBySource(ItemSource.STORAGE))
          .append(", Market ").append(getCountBySource(ItemSource.MARKET))
          .append(", Black Mkt ").append(getCountBySource(ItemSource.BLACK_MARKET));
        int kept = getCountBySource(ItemSource.KEPT_ON_SHIP);
        if (kept > 0) sb.append(", Kept ").append(kept);
        sb.append("\nCredits Spent: ").append(formatCredits(getTotalCreditsSpent()));
        sb.append("\nFlux: Vents ").append(ventsFitted).append("/").append(maxVents)
          .append(", Caps ").append(capsFitted).append("/").append(maxCaps);
        return sb.toString();
    }

    private String formatReport(boolean compact) {
        StringBuilder sb = new StringBuilder();
        sb.append("Custom Autofit Summary - ").append(shipName);
        if (!hullSize.isEmpty()) sb.append(" (").append(hullSize).append(")");
        sb.append("\n");
        sb.append("Preset: ").append(presetName).append(" [").append(presetCategory).append("]")
          .append(" | Mode: ").append(baselineMode)
          .append(" | Strip: ").append(strippedBeforeFit ? "Yes" : "No")
          .append("\n");
        sb.append("OP Used: ").append(opUsed).append(" / ").append(maxOP)
          .append(" (").append(getUnusedOP()).append(" unused)")
          .append(" | Preserved S-mods/Built-ins: ").append(preservedSpecialHullmods)
          .append(" (0 SP spent)\n");
        for (String note : notes) {
            sb.append("Note: ").append(note).append("\n");
        }

        sb.append("\n-- HULLMODS --\n");
        if (installedHullmods.isEmpty()) {
            sb.append("  Installed: None\n");
        } else {
            for (HullmodDecision hm : installedHullmods) {
                sb.append("  + ").append(hm.displayName)
                  .append(" (").append(hm.opCost).append(" OP");
                if (!hm.tag.isEmpty()) sb.append(", ").append(hm.tag);
                sb.append(")\n");
            }
        }
        if (!skippedHullmods.isEmpty()) {
            for (SkippedHullmod sk : skippedHullmods) {
                sb.append("  - Skipped ").append(sk.displayName)
                  .append(": ").append(sk.reason).append("\n");
            }
        }

        sb.append("\n-- WEAPONS (").append(fittedWeapons.size()).append(") --\n");
        appendGroupedItems(sb, fittedWeapons, compact ? 10 : Integer.MAX_VALUE);

        if (!fittedFighters.isEmpty()) {
            sb.append("\n-- FIGHTERS (").append(fittedFighters.size()).append(") --\n");
            appendGroupedItems(sb, fittedFighters, compact ? 6 : Integer.MAX_VALUE);
        }

        int cargoCnt = getCountBySource(ItemSource.CARGO);
        int storageCnt = getCountBySource(ItemSource.STORAGE);
        int keptCnt = getCountBySource(ItemSource.KEPT_ON_SHIP);
        int marketCnt = getCountBySource(ItemSource.MARKET);
        int marketCr = getCreditsBySource(ItemSource.MARKET);
        int bmCnt = getCountBySource(ItemSource.BLACK_MARKET);
        int bmCr = getCreditsBySource(ItemSource.BLACK_MARKET);
        int totalCr = getTotalCreditsSpent();

        sb.append("\n-- INVENTORY & COST --\n");
        sb.append("  Cargo: ").append(cargoCnt)
          .append(" | Storage: ").append(storageCnt);
        if (keptCnt > 0) sb.append(" | Kept: ").append(keptCnt);
        sb.append("\n");
        sb.append("  Market: ").append(marketCnt).append(" (").append(formatCredits(marketCr)).append(")")
          .append(" | Black Market: ").append(bmCnt).append(" (").append(formatCredits(bmCr)).append(")\n");
        sb.append("  Total Credits Spent: ").append(formatCredits(totalCr)).append("\n");

        sb.append("\n-- FLUX --\n");
        sb.append("  Vents: ").append(ventsFitted).append(" / ").append(maxVents)
          .append(" | Capacitors: ").append(capsFitted).append(" / ").append(maxCaps).append("\n");
        sb.append("  Dissipation: ").append(Math.round(effectiveDissipation)).append("/s")
          .append(" vs Weapon+Shield Load: ").append(Math.round(weaponFluxPerSec + shieldUpkeepPerSec)).append("/s")
          .append(" | Capacity: ").append(formatNumber(Math.round(fluxCapacity))).append("\n");

        return sb.toString();
    }

    private void appendGroupedItems(StringBuilder sb, List<FittedItem> items, int maxLines) {
        if (items.isEmpty()) {
            sb.append("  None\n");
            return;
        }
        Map<String, GroupedLine> groups = new LinkedHashMap<String, GroupedLine>();
        for (FittedItem item : items) {
            String key = item.name + "|" + item.slotDetail + "|" + item.opCost + "|" + item.source.name();
            GroupedLine line = groups.get(key);
            if (line == null) {
                groups.put(key, new GroupedLine(item));
            } else {
                line.count++;
                line.totalCredits += item.creditCost;
            }
        }

        int shown = 0;
        int totalGroups = groups.size();
        for (GroupedLine g : groups.values()) {
            if (shown >= maxLines) {
                int remaining = totalGroups - shown;
                sb.append("  ... (+").append(remaining).append(" more groups in ")
                  .append(ProfileStore.LAST_REPORT_FILE).append(")\n");
                break;
            }
            sb.append("  ").append(g.count).append("x ").append(g.name);
            sb.append(" (");
            if (!g.slotDetail.isEmpty()) {
                sb.append(g.slotDetail).append(", ");
            }
            sb.append(g.opCost).append(" OP");
            if (g.count > 1) sb.append(" ea");
            sb.append(") - ").append(formatSourcePhrase(g.source, g.totalCredits)).append("\n");
            shown++;
        }
    }

    private static String formatSourcePhrase(ItemSource source, int totalCredits) {
        switch (source) {
            case MARKET:
                return "Bought from Market (" + formatCredits(totalCredits) + ")";
            case BLACK_MARKET:
                return "Bought from Black Market (" + formatCredits(totalCredits) + ")";
            case STORAGE:
                return "Storage";
            case KEPT_ON_SHIP:
                return "Kept on ship";
            case CARGO:
            default:
                return "Cargo";
        }
    }

    public static String formatCredits(int credits) {
        return formatNumber(credits) + " cr";
    }

    public static String formatNumber(int value) {
        return NumberFormat.getIntegerInstance(Locale.US).format(value);
    }
}
