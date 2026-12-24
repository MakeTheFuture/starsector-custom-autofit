package com.makethefuture.customautofit;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure, immutable dry-run preview snapshot produced by the 3-stage Custom Autofit solver
 * (HullmodPlanner -> Fighters & WeaponPlanner -> FluxPlanner) with ZERO mutation to the ship
 * and ZERO credits spent.
 */
public class AutofitPreviewSnapshot {

    public enum FluxHealth {
        COMFORTABLE,   // dissipation >= weapon flux/s (green)
        SLIGHTLY_OVER, // dissipation >= 80% of weapon flux/s (yellow)
        HEAVILY_OVER   // dissipation < 80% of weapon flux/s (orange/red)
    }

    public static class PlannedHullmod {
        public final String id;
        public final String name;
        public final int opCost;
        public final boolean userSelected;
        public final boolean keptExisting;
        public final String reason;

        public PlannedHullmod(String id, String name, int opCost, boolean userSelected, boolean keptExisting, String reason) {
            this.id = id;
            this.name = name != null ? name : id;
            this.opCost = opCost;
            this.userSelected = userSelected;
            this.keptExisting = keptExisting;
            this.reason = reason != null ? reason : "";
        }
    }

    public static class SkippedHullmod {
        public final String id;
        public final String name;
        public final String reason;

        public SkippedHullmod(String id, String name, String reason) {
            this.id = id;
            this.name = name != null ? name : id;
            this.reason = reason != null ? reason : "";
        }
    }

    public static class GroupedItem {
        public final String name;
        public final String slotSize;
        public final int unitOp;
        public final AutofitDecisionReport.ItemSource source;
        public final int unitPrice;
        public int count;

        public GroupedItem(String name, String slotSize, int unitOp,
                           AutofitDecisionReport.ItemSource source, int unitPrice) {
            this.name = name != null ? name : "";
            this.slotSize = slotSize != null ? slotSize : "";
            this.unitOp = unitOp;
            this.source = source != null ? source : AutofitDecisionReport.ItemSource.CARGO;
            this.unitPrice = Math.max(0, unitPrice);
            this.count = 1;
        }

        public int getTotalOp() {
            return unitOp * count;
        }

        public int getTotalPrice() {
            return unitPrice * count;
        }

        public String formatSourceTag() {
            switch (source) {
                case KEPT_ON_SHIP:
                    return "[Kept]";
                case CARGO:
                    return "[Cargo]";
                case STORAGE:
                    return "[Storage]";
                case MARKET:
                    return getTotalPrice() > 0
                            ? "[Market " + formatCredits(getTotalPrice()) + "]"
                            : "[Market]";
                case BLACK_MARKET:
                    return getTotalPrice() > 0
                            ? "[Black Mkt " + formatCredits(getTotalPrice()) + "]"
                            : "[Black Mkt]";
                default:
                    return "";
            }
        }
    }

    public final FitPreset preset;
    public final boolean scrapperZeroSpend;
    public final boolean stripBeforeFit;

    public final int maxOP;
    public final int hullmodsOP;
    public final int weaponsOP;
    public final int fightersOP;
    public final int ventsOP;
    public final int capacitorsOP;
    public final int usedOP;
    public final int freeOP;

    public final int vents;
    public final int maxVents;
    public final int capacitors;
    public final int maxCapacitors;
    public final float fluxDissipation;
    public final float fluxCapacity;
    public final float weaponFluxPerSec;
    public final float shieldUpkeepPerSec;
    public final FluxHealth fluxHealth;

    public final int marketCost;
    public final int blackMarketCost;
    public final int totalCost;

    public final List<PlannedHullmod> plannedHullmods;
    public final List<SkippedHullmod> skippedHullmods;
    public final List<GroupedItem> plannedWeapons;
    public final List<GroupedItem> plannedFighters;

    public final int totalWeaponCount;
    public final int openWeaponSlots;
    public final int totalFighterCount;
    public final int openFighterBays;

    public final Map<String, String> plannedSlotWeapons;
    public final String errorNote;

    public AutofitPreviewSnapshot(
            FitPreset preset,
            boolean scrapperZeroSpend,
            boolean stripBeforeFit,
            int maxOP,
            int hullmodsOP,
            int weaponsOP,
            int fightersOP,
            int ventsOP,
            int capacitorsOP,
            int usedOP,
            int vents,
            int maxVents,
            int capacitors,
            int maxCapacitors,
            float fluxDissipation,
            float fluxCapacity,
            float weaponFluxPerSec,
            float shieldUpkeepPerSec,
            int marketCost,
            int blackMarketCost,
            List<PlannedHullmod> plannedHullmods,
            List<SkippedHullmod> skippedHullmods,
            List<GroupedItem> plannedWeapons,
            List<GroupedItem> plannedFighters,
            int totalWeaponCount,
            int openWeaponSlots,
            int totalFighterCount,
            int openFighterBays,
            String errorNote) {
        this(preset, scrapperZeroSpend, stripBeforeFit, maxOP, hullmodsOP, weaponsOP, fightersOP,
                ventsOP, capacitorsOP, usedOP, vents, maxVents, capacitors, maxCapacitors,
                fluxDissipation, fluxCapacity, weaponFluxPerSec, shieldUpkeepPerSec,
                marketCost, blackMarketCost, plannedHullmods, skippedHullmods,
                plannedWeapons, plannedFighters, totalWeaponCount, openWeaponSlots,
                totalFighterCount, openFighterBays, null, errorNote);
    }

    public AutofitPreviewSnapshot(
            FitPreset preset,
            boolean scrapperZeroSpend,
            boolean stripBeforeFit,
            int maxOP,
            int hullmodsOP,
            int weaponsOP,
            int fightersOP,
            int ventsOP,
            int capacitorsOP,
            int usedOP,
            int vents,
            int maxVents,
            int capacitors,
            int maxCapacitors,
            float fluxDissipation,
            float fluxCapacity,
            float weaponFluxPerSec,
            float shieldUpkeepPerSec,
            int marketCost,
            int blackMarketCost,
            List<PlannedHullmod> plannedHullmods,
            List<SkippedHullmod> skippedHullmods,
            List<GroupedItem> plannedWeapons,
            List<GroupedItem> plannedFighters,
            int totalWeaponCount,
            int openWeaponSlots,
            int totalFighterCount,
            int openFighterBays,
            Map<String, String> plannedSlotWeapons,
            String errorNote) {
        this.preset = preset != null ? preset : FitPreset.BALANCED;
        this.scrapperZeroSpend = scrapperZeroSpend;
        this.stripBeforeFit = stripBeforeFit;
        this.maxOP = Math.max(0, maxOP);
        this.hullmodsOP = Math.max(0, hullmodsOP);
        this.weaponsOP = Math.max(0, weaponsOP);
        this.fightersOP = Math.max(0, fightersOP);
        this.ventsOP = Math.max(0, ventsOP);
        this.capacitorsOP = Math.max(0, capacitorsOP);
        this.usedOP = Math.max(0, usedOP);
        this.freeOP = Math.max(0, this.maxOP - this.usedOP);

        this.vents = Math.max(0, vents);
        this.maxVents = Math.max(0, maxVents);
        this.capacitors = Math.max(0, capacitors);
        this.maxCapacitors = Math.max(0, maxCapacitors);
        this.fluxDissipation = Math.max(0f, fluxDissipation);
        this.fluxCapacity = Math.max(0f, fluxCapacity);
        this.weaponFluxPerSec = Math.max(0f, weaponFluxPerSec);
        this.shieldUpkeepPerSec = Math.max(0f, shieldUpkeepPerSec);
        this.fluxHealth = evaluateFluxHealth(this.fluxDissipation, this.weaponFluxPerSec);

        this.marketCost = Math.max(0, marketCost);
        this.blackMarketCost = Math.max(0, blackMarketCost);
        this.totalCost = this.marketCost + this.blackMarketCost;

        this.plannedHullmods = plannedHullmods != null
                ? Collections.unmodifiableList(new ArrayList<PlannedHullmod>(plannedHullmods))
                : Collections.<PlannedHullmod>emptyList();
        this.skippedHullmods = skippedHullmods != null
                ? Collections.unmodifiableList(new ArrayList<SkippedHullmod>(skippedHullmods))
                : Collections.<SkippedHullmod>emptyList();
        this.plannedWeapons = plannedWeapons != null
                ? Collections.unmodifiableList(new ArrayList<GroupedItem>(plannedWeapons))
                : Collections.<GroupedItem>emptyList();
        this.plannedFighters = plannedFighters != null
                ? Collections.unmodifiableList(new ArrayList<GroupedItem>(plannedFighters))
                : Collections.<GroupedItem>emptyList();

        this.totalWeaponCount = Math.max(0, totalWeaponCount);
        this.openWeaponSlots = Math.max(0, openWeaponSlots);
        this.totalFighterCount = Math.max(0, totalFighterCount);
        this.openFighterBays = Math.max(0, openFighterBays);
        this.plannedSlotWeapons = plannedSlotWeapons != null
                ? Collections.unmodifiableMap(new LinkedHashMap<String, String>(plannedSlotWeapons))
                : Collections.<String, String>emptyMap();
        this.errorNote = errorNote;
    }

    public static FluxHealth evaluateFluxHealth(float fluxDissipation, float weaponFluxPerSec) {
        if (weaponFluxPerSec <= 0.01f || fluxDissipation >= weaponFluxPerSec) {
            return FluxHealth.COMFORTABLE;
        }
        if (fluxDissipation >= weaponFluxPerSec * 0.80f) {
            return FluxHealth.SLIGHTLY_OVER;
        }
        return FluxHealth.HEAVILY_OVER;
    }

    public static AutofitPreviewSnapshot error(FitPreset preset, String message) {
        return new AutofitPreviewSnapshot(
                preset, preset == FitPreset.SCRAPPER, true,
                0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0,
                0f, 0f, 0f, 0f,
                0, 0,
                Collections.<PlannedHullmod>emptyList(),
                Collections.<SkippedHullmod>emptyList(),
                Collections.<GroupedItem>emptyList(),
                Collections.<GroupedItem>emptyList(),
                0, 0, 0, 0,
                message
        );
    }

    public static void addGroupedItem(Map<String, GroupedItem> map, String name, String slotSize,
                                      int unitOp, AutofitDecisionReport.ItemSource source, int unitPrice) {
        String key = name + "|" + slotSize + "|" + source.name() + "|" + unitOp + "|" + unitPrice;
        GroupedItem existing = map.get(key);
        if (existing != null) {
            existing.count++;
        } else {
            map.put(key, new GroupedItem(name, slotSize, unitOp, source, unitPrice));
        }
    }

    /** Starsector Flux Distributor flat dissipation bonus (+30 / +60 / +90 / +150 by hull size). */
    public static float fluxDistributorBonus(HullmodPlanner.HullSizeCategory size) {
        if (size == null) return 0f;
        switch (size) {
            case FRIGATE:   return 30f;
            case DESTROYER: return 60f;
            case CRUISER:   return 90f;
            case CAPITAL:   return 150f;
            default:        return 0f;
        }
    }

    /** Starsector Flux Coil Adjunct flat capacity bonus (+600 / +1200 / +1800 / +3000 by hull size). */
    public static float fluxCoilBonus(HullmodPlanner.HullSizeCategory size) {
        if (size == null) return 0f;
        switch (size) {
            case FRIGATE:   return 600f;
            case DESTROYER: return 1200f;
            case CRUISER:   return 1800f;
            case CAPITAL:   return 3000f;
            default:        return 0f;
        }
    }

    /** Single-click Apply button label (v1.4.0: no 2-click red confirm state). */
    public static String formatApplyButtonLabel(int estimatedCredits) {
        int cr = Math.max(0, estimatedCredits);
        if (cr <= 0) {
            return "Apply Custom Autofit (0 cr)";
        }
        return "Apply & Buy (" + formatCredits(cr) + ")";
    }

    public static String formatCredits(int credits) {
        return NumberFormat.getIntegerInstance(Locale.US).format(Math.max(0, credits)) + " cr";
    }

    /**
     * Pure-Java 3-stage dry-run preview helper (no Starsector runtime dependencies).
     * Runs HullmodPlanner -> WeaponPlanner -> FluxPlanner directly on planner contexts so both
     * in-game previews and headless unit tests share identical OP, flux, and cost math.
     */
    public static AutofitPreviewSnapshot computePureDryRun(
            HullmodPlanner hullmodPlanner,
            WeaponPlanner weaponPlanner,
            FluxPlanner fluxPlanner,
            HullmodPlanner.ShipHullContext hullCtx,
            Map<String, HullmodPlanner.HullmodInfo> hullmodCatalog,
            List<WeaponPlanner.SlotSpec> slotSpecs,
            List<WeaponPlanner.WeaponCandidate> weaponCandidates,
            Map<String, String> weaponDisplayNames,
            Map<String, AutofitDecisionReport.ItemSource> weaponSources,
            float baseFluxDissipation,
            float baseFluxCapacity,
            float shieldUpkeepPerSec,
            int maxVents,
            int maxCaps,
            int fluxDistCost,
            int fluxCoilCost,
            AutofitProfile profile,
            boolean buyMarket,
            boolean buyBlackMarket,
            boolean stripBeforeFit) {

        FitPreset preset = profile != null ? profile.getPreset() : FitPreset.BALANCED;
        boolean scrapper = (preset == FitPreset.SCRAPPER);
        boolean effBuyMarket = !scrapper && buyMarket;
        boolean effBuyBlackMarket = !scrapper && buyBlackMarket;

        int maxOP = hullCtx.maxOP;
        int remainingOP = hullCtx.startingUnusedOP;
        int hullmodsOP = 0;
        int weaponsOP = 0;
        int fightersOP = 0;
        int marketCost = 0;
        int blackMarketCost = 0;

        Set<String> virtualMods = new LinkedHashSet<String>(hullCtx.existingHullmods);
        List<PlannedHullmod> plannedHullmods = new ArrayList<PlannedHullmod>();
        List<SkippedHullmod> skippedHullmods = new ArrayList<SkippedHullmod>();

        // Stage 1: Hullmods
        List<String> userSelected = profile != null
                ? new ArrayList<String>(profile.getSelectedHullmods())
                : Collections.<String>emptyList();
        HullmodPlanner.HullmodPlanResult modPlan = hullmodPlanner.plan(
                hullCtx, profile, userSelected, Collections.<String>emptyList(), hullmodCatalog);

        Set<String> userSelSet = new LinkedHashSet<String>(userSelected);
        for (HullmodPlanner.PlannedHullmod pm : modPlan.installedDetails) {
            if (pm.opCost <= remainingOP) {
                remainingOP -= pm.opCost;
                hullmodsOP += pm.opCost;
                virtualMods.add(pm.id);
                plannedHullmods.add(new PlannedHullmod(
                        pm.id, pm.id, pm.opCost, userSelSet.contains(pm.id), false, pm.sourceTag));
            }
        }
        for (HullmodPlanner.SkippedHullmodReason sk : modPlan.skippedUserHullmods) {
            skippedHullmods.add(new SkippedHullmod(sk.id, sk.id, sk.reason));
        }

        // Stage 2: Weapons (filtering market/black-market sources according to toggles & Scrapper lock)
        List<WeaponPlanner.WeaponCandidate> filteredCandidates = new ArrayList<WeaponPlanner.WeaponCandidate>();
        for (WeaponPlanner.WeaponCandidate c : weaponCandidates) {
            AutofitDecisionReport.ItemSource src = weaponSources != null && weaponSources.containsKey(c.candidateKey)
                    ? weaponSources.get(c.candidateKey)
                    : (c.price > 0f
                        ? (c.blackMarket ? AutofitDecisionReport.ItemSource.BLACK_MARKET : AutofitDecisionReport.ItemSource.MARKET)
                        : AutofitDecisionReport.ItemSource.CARGO);
            if (src == AutofitDecisionReport.ItemSource.MARKET && !effBuyMarket) continue;
            if (src == AutofitDecisionReport.ItemSource.BLACK_MARKET && !effBuyBlackMarket) continue;
            if (scrapper && (c.price > 0f || src == AutofitDecisionReport.ItemSource.MARKET
                    || src == AutofitDecisionReport.ItemSource.BLACK_MARKET)) {
                continue;
            }
            filteredCandidates.add(c);
        }

        boolean hasSO = virtualMods.contains("safetyoverrides");
        boolean hasRangeMod = virtualMods.contains(HullmodPlanner.ID_ITU)
                || virtualMods.contains(HullmodPlanner.ID_DTC)
                || virtualMods.contains("advancedcore");

        WeaponPlanner.ShipWeaponContext wepCtx = new WeaponPlanner.ShipWeaponContext(
                hullCtx.hullSize,
                maxOP,
                remainingOP,
                baseFluxDissipation,
                maxVents,
                hasSO,
                hasRangeMod,
                hullCtx.isPhase,
                hullCtx.fighterBays >= 2
        );

        WeaponPlanner.WeaponPlanResult wepPlan = weaponPlanner.plan(wepCtx, slotSpecs, filteredCandidates, profile);
        Map<String, GroupedItem> groupedWeapons = new LinkedHashMap<String, GroupedItem>();
        Map<String, String> plannedSlots = new LinkedHashMap<String, String>();
        float totalWeaponFlux = 0f;
        int fittedWepCount = 0;

        for (Map.Entry<String, WeaponPlanner.WeaponCandidate> entry : wepPlan.assignments.entrySet()) {
            WeaponPlanner.WeaponCandidate cand = entry.getValue();
            int op = Math.round(cand.opCost);
            if (op > remainingOP) continue;
            remainingOP -= op;
            weaponsOP += op;
            totalWeaponFlux += cand.sustainedFluxPerSec;
            fittedWepCount++;
            plannedSlots.put(entry.getKey(), cand.weaponId);

            AutofitDecisionReport.ItemSource src = weaponSources != null && weaponSources.containsKey(cand.candidateKey)
                    ? weaponSources.get(cand.candidateKey)
                    : (cand.price > 0f
                        ? (cand.blackMarket ? AutofitDecisionReport.ItemSource.BLACK_MARKET : AutofitDecisionReport.ItemSource.MARKET)
                        : AutofitDecisionReport.ItemSource.CARGO);
            int price = (src == AutofitDecisionReport.ItemSource.MARKET || src == AutofitDecisionReport.ItemSource.BLACK_MARKET)
                    ? Math.round(cand.price) : 0;
            if (src == AutofitDecisionReport.ItemSource.MARKET) {
                marketCost += price;
            } else if (src == AutofitDecisionReport.ItemSource.BLACK_MARKET) {
                blackMarketCost += price;
            }

            String displayName = (weaponDisplayNames != null && weaponDisplayNames.containsKey(cand.weaponId))
                    ? weaponDisplayNames.get(cand.weaponId) : cand.weaponId;
            String sizeLabel = cand.size == WeaponPlanner.SlotSize.LARGE ? "Large"
                    : (cand.size == WeaponPlanner.SlotSize.MEDIUM ? "Medium" : "Small");
            addGroupedItem(groupedWeapons, displayName, sizeLabel, op, src, price);
        }

        // Stage 3: Flux (Vents & Capacitors + post-max flux mods)
        float dissMult = hasSO ? 2.0f : 1.0f;
        int vents = 0;
        int caps = 0;
        if (remainingOP > 0) {
            FluxPlanner.FluxContext fluxCtx = new FluxPlanner.FluxContext(
                    remainingOP, 0, 0, maxVents, maxCaps,
                    baseFluxDissipation, baseFluxCapacity,
                    totalWeaponFlux, shieldUpkeepPerSec, dissMult,
                    hullCtx.isPhase, hullCtx.fighterBays >= 2, hasSO,
                    fluxDistCost, fluxCoilCost
            );
            FluxPlanner.FluxPlanResult fluxPlan = fluxPlanner.plan(fluxCtx, preset);
            int addV = Math.min(fluxPlan.ventsToAdd, Math.min(maxVents - vents, remainingOP));
            vents += addV;
            remainingOP -= addV;

            int addC = Math.min(fluxPlan.capsToAdd, Math.min(maxCaps - caps, remainingOP));
            caps += addC;
            remainingOP -= addC;

            for (String modId : fluxPlan.postMaxFluxHullmods) {
                int cost = "fluxdistributor".equals(modId) ? fluxDistCost : fluxCoilCost;
                if (cost >= 0 && cost <= remainingOP && !virtualMods.contains(modId)) {
                    remainingOP -= cost;
                    hullmodsOP += cost;
                    virtualMods.add(modId);
                    plannedHullmods.add(new PlannedHullmod(modId, modId, cost, false, false, "Leftover OP"));
                }
            }

            if (remainingOP > 0) {
                if (hullCtx.isPhase || preset == FitPreset.BURST || preset == FitPreset.MISSILE_BOAT) {
                    int rc = Math.min(remainingOP, maxCaps - caps);
                    caps += rc;
                    remainingOP -= rc;
                    if (remainingOP > 0) {
                        int rv = Math.min(remainingOP, maxVents - vents);
                        vents += rv;
                        remainingOP -= rv;
                    }
                } else {
                    int rv = Math.min(remainingOP, maxVents - vents);
                    vents += rv;
                    remainingOP -= rv;
                    if (remainingOP > 0) {
                        int rc = Math.min(remainingOP, maxCaps - caps);
                        caps += rc;
                        remainingOP -= rc;
                    }
                }
            }
        }

        int usedOP = hullmodsOP + weaponsOP + fightersOP + vents + caps;
        float fluxDistBonus = virtualMods.contains("fluxdistributor") ? fluxDistributorBonus(hullCtx.hullSize) : 0f;
        float fluxCoilBonus = virtualMods.contains("fluxcoil") ? fluxCoilBonus(hullCtx.hullSize) : 0f;
        float effDiss = (baseFluxDissipation + vents * 10f + fluxDistBonus) * dissMult;
        float effCap = baseFluxCapacity + caps * 200f + fluxCoilBonus;

        return new AutofitPreviewSnapshot(
                preset,
                scrapper,
                stripBeforeFit,
                maxOP,
                hullmodsOP,
                weaponsOP,
                fightersOP,
                vents,
                caps,
                usedOP,
                vents,
                maxVents,
                caps,
                maxCaps,
                effDiss,
                effCap,
                totalWeaponFlux,
                shieldUpkeepPerSec,
                marketCost,
                blackMarketCost,
                plannedHullmods,
                skippedHullmods,
                new ArrayList<GroupedItem>(groupedWeapons.values()),
                Collections.<GroupedItem>emptyList(),
                fittedWepCount,
                slotSpecs.size(),
                0,
                hullCtx.fighterBays,
                plannedSlots,
                null
        );
    }

    /**
     * Inline 2-click spend confirmation state machine for the Apply button:
     * - 0 cr: executes immediately on 1 click.
     * - >0 cr: 1st click arms confirmation, 2nd click executes.
     * - Any preset/hullmod/toggle change calls reset(...) to disarm immediately.
     */
    public static class ApplySpendGuard {
        private boolean pendingSpendConfirm = false;
        private int armedCredits = 0;

        public void reset(int estimatedCredits) {
            this.pendingSpendConfirm = false;
            this.armedCredits = Math.max(0, estimatedCredits);
        }

        public boolean isPendingSpendConfirm() {
            return pendingSpendConfirm;
        }

        /**
         * @return true if the fit should execute now, false if it just armed 2nd-click confirmation.
         */
        public boolean onApplyClicked(int estimatedCredits) {
            int cr = Math.max(0, estimatedCredits);
            if (cr <= 0) {
                pendingSpendConfirm = false;
                armedCredits = 0;
                return true;
            }
            if (pendingSpendConfirm && armedCredits == cr) {
                pendingSpendConfirm = false;
                return true;
            }
            pendingSpendConfirm = true;
            armedCredits = cr;
            return false;
        }

        public String getButtonLabel(int estimatedCredits) {
            int cr = Math.max(0, estimatedCredits);
            if (cr <= 0) {
                return "Apply Custom Autofit (0 cr)";
            }
            if (pendingSpendConfirm && armedCredits == cr) {
                return "Confirm Spend (" + formatCredits(cr) + ")";
            }
            return "Apply & Buy (" + formatCredits(cr) + ")";
        }
    }
}
