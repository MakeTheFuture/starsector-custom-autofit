package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java flux vents, capacitors, and post-max flux hullmod planner.
 * Implements Starsector meta rules for Core & Specialized presets:
 * - Sustain / Sniper: Vents first up to max, then caps.
 * - Burst / Missile Boat: Capacitors first up to max, then vents.
 * - Balanced / Scrapper: 65/35 caps-first for phase & pure carriers; flux-neutral + 60/40 vents/caps for warships.
 * - Brawler: 70/30 vents-heavy close combat.
 * - PD Escort: 65/35 vents-first sustained screen.
 * - Glass Cannon: Spends only leftover OP 50/50 caps/vents.
 * - Flux Distributor / Flux Coil Adjunct are ONLY recommended after vents / caps are already maxed.
 */
public class FluxPlanner {

    public static class FluxContext {
        public final int unusedOP;
        public final int currentVents;
        public final int currentCaps;
        public final int maxVents;
        public final int maxCaps;
        public final float baseDissipation;
        public final float baseCapacity;
        public final float weaponSustainedFluxPerSec;
        public final float shieldUpkeepPerSec;
        public final float dissipationMultiplier;
        public final boolean isPhase;
        public final boolean isCarrier;
        public final boolean hasSafetyOverrides;
        public final int fluxDistributorCost;
        public final int fluxCoilCost;

        public FluxContext(int unusedOP, int currentVents, int currentCaps, int maxVents, int maxCaps,
                           float baseDissipation, float baseCapacity,
                           float weaponSustainedFluxPerSec, float shieldUpkeepPerSec,
                           float dissipationMultiplier, boolean isPhase, boolean isCarrier,
                           boolean hasSafetyOverrides, int fluxDistributorCost, int fluxCoilCost) {
            this.unusedOP = Math.max(0, unusedOP);
            this.currentVents = Math.max(0, currentVents);
            this.currentCaps = Math.max(0, currentCaps);
            this.maxVents = Math.max(0, maxVents);
            this.maxCaps = Math.max(0, maxCaps);
            this.baseDissipation = Math.max(0f, baseDissipation);
            this.baseCapacity = Math.max(0f, baseCapacity);
            this.weaponSustainedFluxPerSec = Math.max(0f, weaponSustainedFluxPerSec);
            this.shieldUpkeepPerSec = Math.max(0f, shieldUpkeepPerSec);
            this.dissipationMultiplier = dissipationMultiplier > 0f ? dissipationMultiplier : 1f;
            this.isPhase = isPhase;
            this.isCarrier = isCarrier;
            this.hasSafetyOverrides = hasSafetyOverrides;
            this.fluxDistributorCost = fluxDistributorCost;
            this.fluxCoilCost = fluxCoilCost;
        }
    }

    public static class FluxPlanResult {
        public final int ventsToAdd;
        public final int capsToAdd;
        public final List<String> postMaxFluxHullmods;
        public final int totalOPSpent;
        public final int remainingOP;

        public FluxPlanResult(int ventsToAdd, int capsToAdd, List<String> postMaxFluxHullmods,
                              int totalOPSpent, int remainingOP) {
            this.ventsToAdd = ventsToAdd;
            this.capsToAdd = capsToAdd;
            this.postMaxFluxHullmods = postMaxFluxHullmods;
            this.totalOPSpent = totalOPSpent;
            this.remainingOP = remainingOP;
        }
    }

    public FluxPlanResult plan(FluxContext ctx, FitPreset preset) {
        int opLeft = ctx.unusedOP;
        int vents = ctx.currentVents;
        int caps = ctx.currentCaps;
        int maxVents = ctx.maxVents;
        int maxCaps = ctx.maxCaps;

        float requiredFluxPerSec = ctx.weaponSustainedFluxPerSec + ctx.shieldUpkeepPerSec;
        float currentEffectiveDiss = (ctx.baseDissipation + vents * 10f) * ctx.dissipationMultiplier;
        int ventsNeededForNeutral = 0;
        if (requiredFluxPerSec > currentEffectiveDiss) {
            float deficit = requiredFluxPerSec - currentEffectiveDiss;
            ventsNeededForNeutral = (int) Math.ceil(deficit / (10f * ctx.dissipationMultiplier));
        }

        if (preset == FitPreset.SUSTAIN || preset == FitPreset.SNIPER) {
            int addV = Math.min(opLeft, Math.max(0, maxVents - vents));
            vents += addV;
            opLeft -= addV;

            int addC = Math.min(opLeft, Math.max(0, maxCaps - caps));
            caps += addC;
            opLeft -= addC;

        } else if (preset == FitPreset.BURST || preset == FitPreset.MISSILE_BOAT) {
            int addC = Math.min(opLeft, Math.max(0, maxCaps - caps));
            caps += addC;
            opLeft -= addC;

            int addV = Math.min(opLeft, Math.max(0, maxVents - vents));
            vents += addV;
            opLeft -= addV;

        } else if (preset == FitPreset.BRAWLER) {
            // 70% vents / 30% caps sustained close combat
            int targetAddV = (int) Math.round(opLeft * 0.70);
            int addV = Math.min(Math.min(opLeft, targetAddV), Math.max(0, maxVents - vents));
            vents += addV;
            opLeft -= addV;

            int addC = Math.min(opLeft, Math.max(0, maxCaps - caps));
            caps += addC;
            opLeft -= addC;

            int spillV = Math.min(opLeft, Math.max(0, maxVents - vents));
            vents += spillV;
            opLeft -= spillV;

        } else if (preset == FitPreset.PD_ESCORT) {
            // 65% vents / 35% caps sustained screen
            int targetAddV = (int) Math.round(opLeft * 0.65);
            int addV = Math.min(Math.min(opLeft, targetAddV), Math.max(0, maxVents - vents));
            vents += addV;
            opLeft -= addV;

            int addC = Math.min(opLeft, Math.max(0, maxCaps - caps));
            caps += addC;
            opLeft -= addC;

            int spillV = Math.min(opLeft, Math.max(0, maxVents - vents));
            vents += spillV;
            opLeft -= spillV;

        } else if (preset == FitPreset.GLASS_CANNON) {
            // 50/50 caps/vents on whatever leftover OP remains
            int targetAddC = (int) Math.round(opLeft * 0.50);
            int addC = Math.min(Math.min(opLeft, targetAddC), Math.max(0, maxCaps - caps));
            caps += addC;
            opLeft -= addC;

            int addV = Math.min(opLeft, Math.max(0, maxVents - vents));
            vents += addV;
            opLeft -= addV;

            int spillC = Math.min(opLeft, Math.max(0, maxCaps - caps));
            caps += spillC;
            opLeft -= spillC;

        } else {
            // BALANCED & SCRAPPER
            boolean capsFirstHull = ctx.isPhase || (ctx.isCarrier && ctx.weaponSustainedFluxPerSec < ctx.baseDissipation * 0.7f);
            if (capsFirstHull) {
                int targetAddC = (int) Math.round(opLeft * 0.65);
                int addC = Math.min(Math.min(opLeft, targetAddC), Math.max(0, maxCaps - caps));
                caps += addC;
                opLeft -= addC;

                int addV = Math.min(opLeft, Math.max(0, maxVents - vents));
                vents += addV;
                opLeft -= addV;

                int spillC = Math.min(opLeft, Math.max(0, maxCaps - caps));
                caps += spillC;
                opLeft -= spillC;
            } else {
                int neutralBudget = Math.min(opLeft, Math.min(ventsNeededForNeutral, Math.max(0, maxVents - vents)));
                vents += neutralBudget;
                opLeft -= neutralBudget;

                if (opLeft > 0) {
                    int targetAddV = (int) Math.round(opLeft * 0.60);
                    int addV = Math.min(Math.min(opLeft, targetAddV), Math.max(0, maxVents - vents));
                    vents += addV;
                    opLeft -= addV;

                    int addC = Math.min(opLeft, Math.max(0, maxCaps - caps));
                    caps += addC;
                    opLeft -= addC;

                    int spillV = Math.min(opLeft, Math.max(0, maxVents - vents));
                    vents += spillV;
                    opLeft -= spillV;
                }
            }
        }

        // Post-max flux hullmods: ONLY after vents / caps are maxed!
        List<String> postMaxMods = new ArrayList<String>();
        boolean ventsMaxed = vents >= maxVents;
        boolean capsMaxed = caps >= maxCaps;

        boolean capsPriorityPostMax = (preset == FitPreset.BURST || preset == FitPreset.MISSILE_BOAT || ctx.isPhase);
        if (capsPriorityPostMax) {
            if (capsMaxed && ctx.fluxCoilCost > 0 && opLeft >= ctx.fluxCoilCost) {
                postMaxMods.add(HullmodPlanner.ID_FLUX_COIL);
                opLeft -= ctx.fluxCoilCost;
            }
            if (ventsMaxed && ctx.fluxDistributorCost > 0 && opLeft >= ctx.fluxDistributorCost) {
                postMaxMods.add(HullmodPlanner.ID_FLUX_DISTRIBUTOR);
                opLeft -= ctx.fluxDistributorCost;
            }
        } else {
            if (ventsMaxed && ctx.fluxDistributorCost > 0 && opLeft >= ctx.fluxDistributorCost) {
                postMaxMods.add(HullmodPlanner.ID_FLUX_DISTRIBUTOR);
                opLeft -= ctx.fluxDistributorCost;
            }
            if (capsMaxed && ctx.fluxCoilCost > 0 && opLeft >= ctx.fluxCoilCost) {
                postMaxMods.add(HullmodPlanner.ID_FLUX_COIL);
                opLeft -= ctx.fluxCoilCost;
            }
        }

        int ventsAdded = vents - ctx.currentVents;
        int capsAdded = caps - ctx.currentCaps;
        int spent = ctx.unusedOP - opLeft;
        return new FluxPlanResult(ventsAdded, capsAdded, postMaxMods, spent, opLeft);
    }
}
