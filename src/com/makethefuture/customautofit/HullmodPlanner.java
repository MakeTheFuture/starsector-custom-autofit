package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java hullmod selection planner.
 * Guarantees:
 * - Never auto-adds S-mods (normal OP hullmods only).
 * - Respects user exclusions, availability, applicability, OP budget, and the 2-logistics-mod cap.
 * - Handles ITU <-> DTC fallback, mutual exclusions, and preset-specific meta recommendations
 *   (Brawler, Sniper / Kite, Missile Boat, PD Escort, Glass Cannon, Scrapper).
 * - Records detailed reasons for every installed and skipped hullmod for AutofitDecisionReport.
 */
public class HullmodPlanner {

    public static final int MAX_LOGISTICS_MODS = 2;

    public static final String ID_ITU = "targetingunit";
    public static final String ID_DTC = "dedicated_targeting_core";
    public static final String ID_ATC = "advancedcore";
    public static final String ID_DFC = "distributed_fire_control";
    public static final String ID_SO = "safetyoverrides";
    public static final String ID_EXPANDED_DECK_CREW = "expanded_deck_crew";
    public static final String ID_HARDENED_SUBSYSTEMS = "hardened_subsystems";
    public static final String ID_FRAGILE_SUBSYSTEMS = "fragile_subsystems";
    public static final String ID_FLUX_DISTRIBUTOR = "fluxdistributor";
    public static final String ID_FLUX_COIL = "fluxcoil";
    public static final String ID_MISSILE_RACKS = "missleracks";
    public static final String ID_ECCM = "eccm";
    public static final String ID_PD_AI = "pointdefenseai";
    public static final String ID_ADVANCED_OPTICS = "advancedoptics";

    public enum HullSizeCategory {
        FRIGATE, DESTROYER, CRUISER, CAPITAL
    }

    public static class HullmodInfo {
        public final String id;
        public final int opCost;
        public final boolean logistics;
        public final boolean phaseOnly;
        public final boolean nonPhaseOnly;
        public final boolean shieldOnly;
        public final boolean applicable;
        public final boolean available;

        public HullmodInfo(String id, int opCost, boolean logistics, boolean phaseOnly,
                           boolean nonPhaseOnly, boolean shieldOnly, boolean applicable, boolean available) {
            this.id = id;
            this.opCost = opCost;
            this.logistics = logistics;
            this.phaseOnly = phaseOnly;
            this.nonPhaseOnly = nonPhaseOnly;
            this.shieldOnly = shieldOnly;
            this.applicable = applicable;
            this.available = available;
        }
    }

    public static class ShipHullContext {
        public final HullSizeCategory hullSize;
        public final boolean isPhase;
        public final boolean hasShield;
        public final int fighterBays;
        public final boolean isPureCarrier;
        public final int maxOP;
        public final int startingUnusedOP;
        public final Set<String> existingHullmods; // includes built-in, S-mods, and unstripped mods
        public final int existingNonBuiltInLogisticsCount;

        public ShipHullContext(HullSizeCategory hullSize, boolean isPhase, boolean hasShield,
                               int fighterBays, boolean isPureCarrier, int maxOP, int startingUnusedOP,
                               Set<String> existingHullmods, int existingNonBuiltInLogisticsCount) {
            this.hullSize = hullSize;
            this.isPhase = isPhase;
            this.hasShield = hasShield;
            this.fighterBays = fighterBays;
            this.isPureCarrier = isPureCarrier;
            this.maxOP = maxOP;
            this.startingUnusedOP = startingUnusedOP;
            this.existingHullmods = new LinkedHashSet<String>(existingHullmods);
            this.existingNonBuiltInLogisticsCount = existingNonBuiltInLogisticsCount;
        }
    }

    public static class PlannedHullmod {
        public final String id;
        public final int opCost;
        public final String sourceTag;

        public PlannedHullmod(String id, int opCost, String sourceTag) {
            this.id = id;
            this.opCost = opCost;
            this.sourceTag = sourceTag;
        }
    }

    public static class SkippedHullmodReason {
        public final String id;
        public final String reason;

        public SkippedHullmodReason(String id, String reason) {
            this.id = id;
            this.reason = reason;
        }
    }

    public static class HullmodPlanResult {
        public final List<String> hullmodsToInstall;
        public final List<PlannedHullmod> installedDetails;
        public final List<SkippedHullmodReason> skippedUserHullmods;
        public final int totalOPSpent;
        public final int remainingOP;
        public final int finalLogisticsCount;
        /** Selected ids that were silently ignored because they are not unlocked in this campaign (never shown as a result). */
        public final List<String> ignoredLockedHullmods;

        public HullmodPlanResult(List<String> hullmodsToInstall,
                                 List<PlannedHullmod> installedDetails,
                                 List<SkippedHullmodReason> skippedUserHullmods,
                                 int totalOPSpent, int remainingOP, int finalLogisticsCount) {
            this(hullmodsToInstall, installedDetails, skippedUserHullmods, totalOPSpent, remainingOP,
                    finalLogisticsCount, new ArrayList<String>());
        }

        public HullmodPlanResult(List<String> hullmodsToInstall,
                                 List<PlannedHullmod> installedDetails,
                                 List<SkippedHullmodReason> skippedUserHullmods,
                                 int totalOPSpent, int remainingOP, int finalLogisticsCount,
                                 List<String> ignoredLockedHullmods) {
            this.ignoredLockedHullmods = ignoredLockedHullmods != null ? ignoredLockedHullmods : new ArrayList<String>();
            this.hullmodsToInstall = hullmodsToInstall;
            this.installedDetails = installedDetails;
            this.skippedUserHullmods = skippedUserHullmods;
            this.totalOPSpent = totalOPSpent;
            this.remainingOP = remainingOP;
            this.finalLogisticsCount = finalLogisticsCount;
        }
    }

    /**
     * Keeps only the ids that are unlocked (present in the unlocked id set), in their original order.
     * Used so leftover selections from another save or an older config never reach the planner or the preview.
     */
    public static List<String> filterToUnlocked(java.util.Collection<String> ids, java.util.Collection<String> unlockedIds) {
        List<String> kept = new ArrayList<String>();
        if (ids == null) return kept;
        for (String id : ids) {
            if (id == null || id.isEmpty()) continue;
            if (unlockedIds != null && unlockedIds.contains(id) && !kept.contains(id)) kept.add(id);
        }
        return kept;
    }

    /** True when the catalog knows this hullmod and it is unlocked for the player. */
    public static boolean isUnlocked(String id, Map<String, HullmodInfo> catalog) {
        HullmodInfo info = catalog != null ? catalog.get(id) : null;
        return info != null && info.available;
    }

    public HullmodPlanResult plan(ShipHullContext ship,
                                  AutofitProfile profile,
                                  List<String> userSelectedOrder,
                                  List<String> vanillaBaselineHullmods,
                                  Map<String, HullmodInfo> catalog) {
        List<String> planned = new ArrayList<String>();
        List<PlannedHullmod> installedDetails = new ArrayList<PlannedHullmod>();
        List<SkippedHullmodReason> skippedUser = new ArrayList<SkippedHullmodReason>();
        List<String> ignoredLocked = new ArrayList<String>();
        Set<String> installed = new LinkedHashSet<String>(ship.existingHullmods);
        int opLeft = ship.startingUnusedOP;
        int opSpent = 0;
        int logisticsCount = ship.existingNonBuiltInLogisticsCount;

        // 1. User-selected hullmods first (highest priority)
        if (userSelectedOrder != null) {
            for (String rawId : userSelectedOrder) {
                if (rawId == null || rawId.isEmpty()) continue;
                // A selection that is not unlocked has no checkbox to untick, so ignore it instead of reporting it.
                if (!isUnlocked(rawId, catalog)) {
                    if (!ignoredLocked.contains(rawId)) ignoredLocked.add(rawId);
                    continue;
                }
                if (profile.getExcludedHullmods().contains(rawId)) {
                    skippedUser.add(new SkippedHullmodReason(rawId, "Excluded in settings"));
                    continue;
                }
                String resolved = resolveModId(rawId, ship, installed, catalog, profile.getExcludedHullmods());
                if (resolved == null) {
                    skippedUser.add(new SkippedHullmodReason(rawId, "Excluded in settings"));
                    continue;
                }
                String failReason = diagnoseSkipReason(resolved, ship, installed, catalog, profile.getExcludedHullmods(), opLeft, logisticsCount);
                if (failReason != null) {
                    skippedUser.add(new SkippedHullmodReason(rawId, failReason));
                    continue;
                }
                HullmodInfo info = catalog.get(resolved);
                installed.add(resolved);
                planned.add(resolved);
                String tag = rawId.equals(resolved) ? "User-selected" : "Chosen by you";
                installedDetails.add(new PlannedHullmod(resolved, info.opCost, tag));
                opLeft -= info.opCost;
                opSpent += info.opCost;
                if (info.logistics) logisticsCount++;
            }
        }

        FitPreset preset = profile.getPreset();
        // Keep an OP reserve so auto-meta / baseline hullmods don't starve weapons & vents
        float reserveFraction = (preset == FitPreset.GLASS_CANNON) ? 0.65f : 0.45f;
        int minReserveForWeaponsAndFlux = (int) Math.floor(ship.maxOP * reserveFraction);

        // 2. Meta-recommended core & preset-specific hullmods (if enabled)
        if (profile.isAutoMetaHullmods()) {
            List<String> metaCandidates = buildMetaRecommendations(ship, preset, installed);
            for (String rawId : metaCandidates) {
                String resolved = resolveModId(rawId, ship, installed, catalog, profile.getExcludedHullmods());
                if (resolved == null) continue;
                HullmodInfo info = catalog.get(resolved);
                if (info == null) continue;
                if (opLeft - info.opCost < minReserveForWeaponsAndFlux) continue;
                if (diagnoseSkipReason(resolved, ship, installed, catalog, profile.getExcludedHullmods(), opLeft, logisticsCount) == null) {
                    installed.add(resolved);
                    planned.add(resolved);
                    String tag = preset.isSpecialized() ? ("Preset (" + preset.getButtonLabel() + ")") : "Recommended";
                    installedDetails.add(new PlannedHullmod(resolved, info.opCost, tag));
                    opLeft -= info.opCost;
                    opSpent += info.opCost;
                    if (info.logistics) logisticsCount++;
                }
            }
        }

        // 3. Vanilla baseline hullmods (if keepVanillaBaseline is enabled and OP reserve permits)
        if (profile.isKeepVanillaBaseline() && vanillaBaselineHullmods != null) {
            for (String rawId : vanillaBaselineHullmods) {
                if (ID_FLUX_DISTRIBUTOR.equals(rawId) || ID_FLUX_COIL.equals(rawId)) continue;
                // In Brawler preset, don't let vanilla baseline sneak in ITU/DTC if not user-selected
                if (preset == FitPreset.BRAWLER && (ID_ITU.equals(rawId) || ID_DTC.equals(rawId))) continue;
                String resolved = resolveModId(rawId, ship, installed, catalog, profile.getExcludedHullmods());
                if (resolved == null) continue;
                HullmodInfo info = catalog.get(resolved);
                if (info == null) continue;
                if (opLeft - info.opCost < minReserveForWeaponsAndFlux) continue;
                if (diagnoseSkipReason(resolved, ship, installed, catalog, profile.getExcludedHullmods(), opLeft, logisticsCount) == null) {
                    installed.add(resolved);
                    planned.add(resolved);
                    installedDetails.add(new PlannedHullmod(resolved, info.opCost, "From vanilla autofit"));
                    opLeft -= info.opCost;
                    opSpent += info.opCost;
                    if (info.logistics) logisticsCount++;
                }
            }
        }

        return new HullmodPlanResult(planned, installedDetails, skippedUser, opSpent, opLeft, logisticsCount, ignoredLocked);
    }

    private List<String> buildMetaRecommendations(ShipHullContext ship, FitPreset preset, Set<String> installed) {
        List<String> recs = new ArrayList<String>();
        boolean hasTargetingOrSO = installed.contains(ID_SO)
                || installed.contains(ID_ATC)
                || installed.contains(ID_DFC);

        if (preset == FitPreset.SNIPER) {
            // Sniper / Kite: recommend ITU (or DTC fallback on cruiser/capital) even on frigates & destroyers
            if (!ship.isPureCarrier && !hasTargetingOrSO) {
                recs.add(ID_ITU);
            }
            if (!ship.isPureCarrier && !installed.contains(ID_SO)) {
                recs.add(ID_ADVANCED_OPTICS);
            }
        } else if (preset == FitPreset.MISSILE_BOAT) {
            // Missile Boat: prioritize Expanded Missile Racks & ECCM Package
            recs.add(ID_MISSILE_RACKS);
            recs.add(ID_ECCM);
            if ((ship.hullSize == HullSizeCategory.CRUISER || ship.hullSize == HullSizeCategory.CAPITAL)
                    && !ship.isPureCarrier && !hasTargetingOrSO) {
                recs.add(ID_ITU);
            }
        } else if (preset == FitPreset.PD_ESCORT) {
            // PD Escort: prioritize Integrated Point Defense AI
            recs.add(ID_PD_AI);
            if ((ship.hullSize == HullSizeCategory.CRUISER || ship.hullSize == HullSizeCategory.CAPITAL)
                    && !ship.isPureCarrier && !hasTargetingOrSO) {
                recs.add(ID_ITU);
            }
        } else if (preset == FitPreset.BRAWLER) {
            // Brawler / Close-In: do NOT force ITU/DTC so close-in hulls stay free for SO / armor / mobility
        } else {
            // Core presets, Glass Cannon, Scrapper: standard cruiser/capital ITU recommendation
            if ((ship.hullSize == HullSizeCategory.CRUISER || ship.hullSize == HullSizeCategory.CAPITAL)
                    && !ship.isPureCarrier && !hasTargetingOrSO) {
                recs.add(ID_ITU);
            }
        }

        if (ship.fighterBays >= 2) {
            recs.add(ID_EXPANDED_DECK_CREW);
        }
        if (installed.contains(ID_FRAGILE_SUBSYSTEMS)
                && (ship.hullSize == HullSizeCategory.FRIGATE || ship.hullSize == HullSizeCategory.DESTROYER)) {
            recs.add(ID_HARDENED_SUBSYSTEMS);
        }
        return recs;
    }

    private String resolveModId(String rawId, ShipHullContext ship, Set<String> installed,
                                Map<String, HullmodInfo> catalog, Set<String> excluded) {
        if (rawId == null || rawId.isEmpty()) return null;
        if (excluded.contains(rawId)) return null;

        String id = rawId;
        HullmodInfo info = catalog.get(id);

        // ITU -> DTC fallback on cruisers/capitals if ITU is unavailable
        if (ID_ITU.equals(id) && (info == null || !info.available)) {
            if (ship.hullSize == HullSizeCategory.CRUISER || ship.hullSize == HullSizeCategory.CAPITAL) {
                if (!excluded.contains(ID_DTC)) {
                    HullmodInfo dtc = catalog.get(ID_DTC);
                    if (dtc != null && dtc.available) {
                        id = ID_DTC;
                    }
                }
            }
        }
        // DTC -> ITU upgrade if ITU is available and not excluded
        if (ID_DTC.equals(id) && !excluded.contains(ID_ITU)) {
            HullmodInfo itu = catalog.get(ID_ITU);
            if (itu != null && itu.available && itu.applicable) {
                id = ID_ITU;
            }
        }
        return excluded.contains(id) ? null : id;
    }

    private String diagnoseSkipReason(String id, ShipHullContext ship, Set<String> installed,
                                      Map<String, HullmodInfo> catalog, Set<String> excluded,
                                      int opLeft, int logisticsCount) {
        if (installed.contains(id)) {
            return ship.existingHullmods.contains(id) ? "Already built in or S-modded" : "Already installed";
        }
        if (excluded.contains(id)) {
            return "Excluded in settings";
        }
        HullmodInfo info = catalog.get(id);
        if (info == null || !info.available) {
            return "Not unlocked";
        }
        if (ship.isPhase && (info.nonPhaseOnly || info.shieldOnly)) {
            return "Incompatible with phase ship";
        }
        if (!ship.isPhase && info.phaseOnly) {
            return "Phase ships only";
        }
        if (!ship.hasShield && info.shieldOnly) {
            return "Requires shields";
        }
        if (!info.applicable) {
            return "Incompatible with hull";
        }
        if (ID_SO.equals(id) && (installed.contains(ID_ITU) || installed.contains(ID_DTC) || installed.contains(ID_ATC))) {
            return "Conflicts with targeting hullmod";
        }
        if ((ID_ITU.equals(id) || ID_DTC.equals(id))
                && (installed.contains(ID_SO) || installed.contains(ID_ITU) || installed.contains(ID_DTC)
                || installed.contains(ID_ATC) || installed.contains(ID_DFC))) {
            return installed.contains(ID_SO) ? "Conflicts with Safety Overrides" : "Conflicts with targeting hullmod";
        }
        if (info.logistics && logisticsCount >= MAX_LOGISTICS_MODS) {
            return "Logistics cap (" + logisticsCount + "/" + MAX_LOGISTICS_MODS + ")";
        }
        if (info.opCost > opLeft) {
            return "Insufficient OP (needs " + info.opCost + " OP, " + opLeft + " left)";
        }
        return null;
    }
}
