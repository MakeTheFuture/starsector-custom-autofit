package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java weapon loadout planner implementing Starsector community meta rules
 * across Core (Balanced, Sustain, Burst) and Specialized (Brawler, Sniper/Kite,
 * Missile Boat, PD Escort, Glass Cannon, Scrapper) presets.
 */
public class WeaponPlanner {

    /** Score nudge for completing an identical weapon pair on mirrored slots. */
    static final float MIRROR_PAIR_BONUS = 8f;

    public enum SlotSize {
        SMALL(1), MEDIUM(2), LARGE(3);
        public final int rank;
        SlotSize(int rank) { this.rank = rank; }
    }

    public enum SlotRole {
        PRIMARY, MISSILE, POINT_DEFENSE
    }

    public enum DamageCategory {
        KINETIC, HIGH_EXPLOSIVE, ENERGY, FRAGMENTATION
    }

    public static class SlotSpec {
        public final String slotId;
        public final SlotSize size;
        public final SlotRole role;
        public final boolean hardpoint;
        public final float angle; // 0 = forward, +-180 = rear
        public final String vanillaTargetWeaponId; // nullable
        /** Ship-local forward coordinate (nose = +x); NaN when unknown (slot is then ignored by symmetry placement). */
        public final float locationX;
        /** Ship-local lateral coordinate (+y = port/left, -y = starboard/right, 0 = centerline); NaN when unknown. */
        public final float locationY;
        public final float arc; // NaN when unknown
        public final String slotType; // BALLISTIC / ENERGY / MISSILE / ... ("" when unknown)

        public SlotSpec(String slotId, SlotSize size, SlotRole role, boolean hardpoint,
                        float angle, String vanillaTargetWeaponId) {
            this(slotId, size, role, hardpoint, angle, vanillaTargetWeaponId, Float.NaN, Float.NaN, Float.NaN, "");
        }

        public SlotSpec(String slotId, SlotSize size, SlotRole role, boolean hardpoint,
                        float angle, String vanillaTargetWeaponId,
                        float locationX, float locationY, float arc, String slotType) {
            this.locationX = locationX;
            this.locationY = locationY;
            this.arc = arc;
            this.slotType = slotType != null ? slotType : "";
            this.slotId = slotId;
            this.size = size;
            this.role = role;
            this.hardpoint = hardpoint;
            this.angle = angle;
            this.vanillaTargetWeaponId = vanillaTargetWeaponId;
        }
    }

    public static class WeaponCandidate {
        public final String candidateKey; // unique per inventory entry
        public final String weaponId;
        public final SlotSize size;
        public final DamageCategory damageCategory;
        public final boolean missile;
        public final boolean beam;
        public final boolean purePD;
        public final boolean pdAlso;
        public final boolean strike;
        public final float range;
        public final float sustainedDps;
        public final float burstDps;
        public final float sustainedFluxPerSec;
        public final float fluxPerDamage;
        public final float opCost;
        public final float price;
        public final boolean blackMarket;
        public final boolean priority;
        public int remainingQuantity;
        public final java.util.Set<String> compatibleSlotIds;

        public WeaponCandidate(String candidateKey, String weaponId, SlotSize size, DamageCategory damageCategory,
                               boolean missile, boolean beam, boolean purePD, boolean pdAlso, boolean strike,
                               float range, float sustainedDps, float burstDps, float sustainedFluxPerSec,
                               float fluxPerDamage, float opCost, float price, boolean blackMarket,
                               boolean priority, int quantity, java.util.Set<String> compatibleSlotIds) {
            this.candidateKey = candidateKey;
            this.weaponId = weaponId;
            this.size = size;
            this.damageCategory = damageCategory;
            this.missile = missile;
            this.beam = beam;
            this.purePD = purePD;
            this.pdAlso = pdAlso;
            this.strike = strike;
            this.range = range;
            this.sustainedDps = sustainedDps;
            this.burstDps = burstDps;
            this.sustainedFluxPerSec = sustainedFluxPerSec;
            this.fluxPerDamage = fluxPerDamage;
            this.opCost = opCost;
            this.price = price;
            this.blackMarket = blackMarket;
            this.priority = priority;
            this.remainingQuantity = quantity;
            this.compatibleSlotIds = compatibleSlotIds;
        }
    }

    public static class ShipWeaponContext {
        public final HullmodPlanner.HullSizeCategory hullSize;
        public final int maxOP;
        public final int unusedOP;
        public final float baseDissipation;
        public final int maxVents;
        public final boolean hasSafetyOverrides;
        public final boolean hasTargetingRangeBonus; // ITU / DTC / ATC
        public final boolean isPhase;
        public final boolean isCarrier;

        public ShipWeaponContext(HullmodPlanner.HullSizeCategory hullSize, int maxOP, int unusedOP,
                                 float baseDissipation, int maxVents, boolean hasSafetyOverrides,
                                 boolean hasTargetingRangeBonus, boolean isPhase, boolean isCarrier) {
            this.hullSize = hullSize;
            this.maxOP = maxOP;
            this.unusedOP = unusedOP;
            this.baseDissipation = baseDissipation;
            this.maxVents = maxVents;
            this.hasSafetyOverrides = hasSafetyOverrides;
            this.hasTargetingRangeBonus = hasTargetingRangeBonus;
            this.isPhase = isPhase;
            this.isCarrier = isCarrier;
        }
    }

    public static class WeaponPlanResult {
        public final Map<String, WeaponCandidate> assignments; // slotId -> chosen candidate
        public final float totalOPSpent;
        public final float totalSustainedFluxPerSec;
        public final float averagePrimaryRange;

        public WeaponPlanResult(Map<String, WeaponCandidate> assignments, float totalOPSpent,
                                float totalSustainedFluxPerSec, float averagePrimaryRange) {
            this.assignments = assignments;
            this.totalOPSpent = totalOPSpent;
            this.totalSustainedFluxPerSec = totalSustainedFluxPerSec;
            this.averagePrimaryRange = averagePrimaryRange;
        }
    }

    public float computeTargetRange(ShipWeaponContext ship, FitPreset preset) {
        if (ship.hasSafetyOverrides) {
            return 450f;
        }
        if (preset == FitPreset.BRAWLER) {
            return 525f; // Close-in ~450-600u brawling band
        }
        float base;
        switch (ship.hullSize) {
            case FRIGATE: base = 600f; break;
            case DESTROYER: base = 700f; break;
            case CRUISER: base = 800f; break;
            case CAPITAL: base = 900f; break;
            default: base = 750f; break;
        }
        if (ship.hasTargetingRangeBonus) {
            base += 100f;
        }
        if (preset == FitPreset.SNIPER) {
            return Math.max(950f, base + 200f);
        }
        if (preset == FitPreset.SUSTAIN) {
            base += 50f;
        } else if (preset == FitPreset.BURST) {
            base -= 50f;
        }
        return base;
    }

    public float computeFluxReserveOP(ShipWeaponContext ship, FitPreset preset) {
        if (preset == FitPreset.GLASS_CANNON) {
            // Glass Cannon: minimal 0-5% flux reserve so weapons get maximum OP
            return Math.min(ship.maxOP * 0.03f, Math.max(ship.maxVents * 0.2f, 2f));
        }
        float fraction;
        if (ship.isPhase) {
            fraction = 0.28f;
        } else if (preset == FitPreset.SUSTAIN || preset == FitPreset.SNIPER) {
            fraction = 0.30f;
        } else if (preset == FitPreset.MISSILE_BOAT) {
            fraction = 0.22f;
        } else if (preset == FitPreset.BURST) {
            fraction = 0.24f;
        } else {
            // BALANCED, BRAWLER, PD_ESCORT, SCRAPPER
            fraction = 0.26f;
        }
        float maxUseful = Math.max(ship.maxVents * 1.1f, 8f);
        return Math.min(ship.maxOP * fraction, maxUseful);
    }

    public WeaponPlanResult plan(ShipWeaponContext ship,
                                 List<SlotSpec> slots,
                                 List<WeaponCandidate> inventory,
                                 AutofitProfile profile) {
        Map<String, WeaponCandidate> assignments = new LinkedHashMap<String, WeaponCandidate>();
        if (slots == null || slots.isEmpty() || inventory == null || inventory.isEmpty()) {
            return new WeaponPlanResult(assignments, 0f, 0f, 0f);
        }

        Map<String, Integer> qtyLeft = new HashMap<String, Integer>();
        for (WeaponCandidate c : inventory) {
            qtyLeft.put(c.candidateKey, c.remainingQuantity);
        }

        final FitPreset preset = profile.getPreset();

        List<SlotSpec> orderedSlots = new ArrayList<SlotSpec>(slots);
        Collections.sort(orderedSlots, new Comparator<SlotSpec>() {
            @Override
            public int compare(SlotSpec a, SlotSpec b) {
                int pa = slotPriority(a, preset);
                int pb = slotPriority(b, preset);
                if (pa != pb) return Integer.compare(pb, pa);
                return Float.compare(Math.abs(a.angle), Math.abs(b.angle));
            }
        });

        float targetRange = computeTargetRange(ship, preset);
        float tolerance = profile.getRangeBandTolerance();
        float fluxReserveOP = computeFluxReserveOP(ship, preset);
        float maxWeaponOP = Math.max(0f, ship.unusedOP - fluxReserveOP);

        float estMaxDissipation = (ship.baseDissipation + ship.maxVents * 10f) * (ship.hasSafetyOverrides ? 2.0f : 1.0f);

        // slotId -> slotId of its port/starboard mirror (empty when slots carry no geometry)
        Map<String, String> mirrorPartner = WeaponSymmetryPlanner.mirrorPartners(slots);

        float opSpent = 0f;
        float mountedKineticDps = 0f;
        float mountedHeDps = 0f;
        float totalSustainedFlux = 0f;
        float primaryRangeSum = 0f;
        int primaryCount = 0;

        for (SlotSpec slot : orderedSlots) {
            float effectiveBudget = maxWeaponOP - opSpent;
            if (preset == FitPreset.GLASS_CANNON && (slot.role == SlotRole.PRIMARY || slot.role == SlotRole.MISSILE)) {
                // Glass Cannon: never leave a primary/missile slot empty just to preserve the tiny flux reserve
                effectiveBudget = ship.unusedOP - opSpent;
            } else if (preset == FitPreset.MISSILE_BOAT && slot.role == SlotRole.MISSILE && opSpent == 0f && effectiveBudget < 12f) {
                // Missile Boat: allow dipping into flux reserve so the primary missile bay is never left empty
                effectiveBudget = ship.unusedOP - opSpent;
            } else if (effectiveBudget < 4f && slot.role == SlotRole.PRIMARY && slot.size != SlotSize.SMALL && primaryCount == 0) {
                effectiveBudget = ship.unusedOP - opSpent;
            }
            if (effectiveBudget <= 0f) continue;

            float anchorRange = primaryCount > 0 ? (primaryRangeSum / primaryCount) : targetRange;

            WeaponCandidate best = null;
            float bestScore = Float.NEGATIVE_INFINITY;

            for (WeaponCandidate cand : inventory) {
                Integer q = qtyLeft.get(cand.candidateKey);
                if (q == null || q <= 0) continue;
                if (cand.compatibleSlotIds != null && !cand.compatibleSlotIds.contains(slot.slotId)) continue;
                if (cand.size.rank > slot.size.rank) continue;
                if (cand.opCost > effectiveBudget) continue;

                // Scrapper / Zero-Spend strictly forbids paid weapons
                if (preset == FitPreset.SCRAPPER && cand.price > 0f) continue;

                float score = scoreCandidate(slot, cand, preset, targetRange, anchorRange, tolerance,
                        mountedKineticDps, mountedHeDps, totalSustainedFlux, estMaxDissipation,
                        profile.isKeepVanillaBaseline());
                // Symmetry (selection side): when the mirrored slot already holds this weapon, finishing the
                // matching pair is preferred. Score-only nudge: never bypasses OP / inventory / budget checks above.
                String partnerId = mirrorPartner.get(slot.slotId);
                if (partnerId != null) {
                    WeaponCandidate partnerWeapon = assignments.get(partnerId);
                    if (partnerWeapon != null && partnerWeapon.weaponId.equals(cand.weaponId)) {
                        score += MIRROR_PAIR_BONUS;
                    }
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = cand;
                }
            }

            if (best != null && bestScore > 0f) {
                assignments.put(slot.slotId, best);
                qtyLeft.put(best.candidateKey, qtyLeft.get(best.candidateKey) - 1);
                opSpent += best.opCost;
                totalSustainedFlux += best.sustainedFluxPerSec;

                if (slot.role == SlotRole.PRIMARY && !best.purePD) {
                    primaryRangeSum += best.range;
                    primaryCount++;
                    if (best.damageCategory == DamageCategory.KINETIC) {
                        mountedKineticDps += best.sustainedDps;
                    } else if (best.damageCategory == DamageCategory.HIGH_EXPLOSIVE) {
                        mountedHeDps += best.sustainedDps;
                    } else if (best.damageCategory == DamageCategory.ENERGY) {
                        mountedKineticDps += best.sustainedDps * 0.5f;
                        mountedHeDps += best.sustainedDps * 0.5f;
                    }
                }
            }
        }

        // Symmetry (placement side): identical pairs on mirrored slots, odd weapons on the centerline.
        // Only moves already-chosen weapons between interchangeable slots, so OP / counts / cost are unchanged.
        assignments = WeaponSymmetryPlanner.redistribute(slots, assignments, null);

        float avgRange = primaryCount > 0 ? (primaryRangeSum / primaryCount) : 0f;
        return new WeaponPlanResult(assignments, opSpent, totalSustainedFlux, avgRange);
    }

    private int slotPriority(SlotSpec slot, FitPreset preset) {
        int base;
        if (preset == FitPreset.MISSILE_BOAT) {
            if (slot.role == SlotRole.MISSILE) {
                base = 400; // Every missile slot first!
            } else if (slot.role == SlotRole.PRIMARY) {
                base = 250;
            } else {
                base = 120;
            }
        } else if (preset == FitPreset.PD_ESCORT) {
            if (slot.role == SlotRole.POINT_DEFENSE) {
                base = 350;
            } else if (slot.role == SlotRole.PRIMARY && slot.size != SlotSize.LARGE) {
                base = 320; // Small/medium PD screen slots ahead of missiles
            } else if (slot.role == SlotRole.PRIMARY) {
                base = 280; // Large slots for anti-ship support
            } else {
                base = 160;
            }
        } else {
            if (slot.role == SlotRole.PRIMARY) {
                base = 300;
            } else if (slot.role == SlotRole.MISSILE) {
                base = 200;
            } else {
                base = 100;
            }
        }
        return base + slot.size.rank * 30 + (slot.hardpoint ? 5 : 0);
    }

    private float scoreCandidate(SlotSpec slot, WeaponCandidate c, FitPreset preset,
                                 float targetRange, float anchorRange, float tolerance,
                                 float mountedKineticDps, float mountedHeDps,
                                 float currentSustainedFlux, float estMaxDissipation,
                                 boolean keepVanillaBaseline) {
        float score = 100f;

        // 1. Slot size match
        int sizeDiff = slot.size.rank - c.size.rank;
        if (sizeDiff == 0) {
            score += 45f;
        } else if (sizeDiff == 1) {
            score -= 25f;
        } else {
            score -= 60f;
        }

        // 2. Role fit (including PD Escort small/medium override)
        boolean pdEscortScreenSlot = (preset == FitPreset.PD_ESCORT)
                && slot.role != SlotRole.MISSILE
                && slot.size != SlotSize.LARGE;

        if (slot.role == SlotRole.POINT_DEFENSE || pdEscortScreenSlot) {
            if (c.purePD) {
                score += (preset == FitPreset.PD_ESCORT) ? 85f : 65f;
            } else if (c.pdAlso) {
                score += (preset == FitPreset.PD_ESCORT) ? 62f : 45f;
            } else {
                score -= (preset == FitPreset.PD_ESCORT) ? 55f : 40f;
            }
            float pdOpPenalty = (preset == FitPreset.SNIPER) ? 2.4f : 1.8f;
            score -= c.opCost * pdOpPenalty;
            score -= c.sustainedFluxPerSec * ((preset == FitPreset.PD_ESCORT) ? 0.08f : 0.05f);
        } else if (slot.role == SlotRole.MISSILE) {
            if (!c.missile) {
                score -= 35f;
            } else {
                score += (preset == FitPreset.MISSILE_BOAT) ? 65f : 40f;
                if (preset == FitPreset.MISSILE_BOAT) {
                    score += c.opCost * 2.2f; // Prefer highest-impact missiles for the slot
                    if (c.strike) score += 25f;
                } else if (preset == FitPreset.BURST && c.strike) {
                    score += 30f;
                } else if (preset == FitPreset.SUSTAIN && !c.strike) {
                    score += 18f;
                }
            }
        } else {
            // PRIMARY slot (or LARGE slot on PD Escort)
            if (c.purePD) {
                score -= 70f;
            }
            // Range coherence against both target range and mounted primary anchor range
            float distFromTarget = Math.abs(c.range - targetRange);
            float distFromAnchor = Math.abs(c.range - anchorRange);
            float effectiveDist = (distFromTarget * 0.45f) + (distFromAnchor * 0.55f);
            if (effectiveDist <= tolerance) {
                score += 40f * (1f - (effectiveDist / Math.max(tolerance, 1f)) * 0.5f);
            } else {
                float excess = effectiveDist - tolerance;
                score -= Math.min(80f, excess * 0.15f);
            }

            // Specialized range & archetype bonuses
            if (preset == FitPreset.BRAWLER) {
                if (c.range <= 620f) {
                    score += 32f;
                } else if (c.range > 850f) {
                    score -= 28f;
                }
            } else if (preset == FitPreset.SNIPER) {
                if (c.range >= 900f) {
                    score += 42f;
                } else if (c.range >= 800f) {
                    score += 18f;
                } else if (c.range < 700f) {
                    score -= 35f;
                }
                if (c.beam) {
                    score += 16f;
                }
            }

            // Kinetic vs HE balance
            if (c.damageCategory == DamageCategory.KINETIC) {
                if (preset == FitPreset.BRAWLER) {
                    score += 18f; // Aggressive kinetic shield pressure
                }
                if (mountedKineticDps <= mountedHeDps * 0.85f) {
                    score += 28f;
                } else if (mountedKineticDps > mountedHeDps * 1.8f + 50f) {
                    score -= 12f;
                }
            } else if (c.damageCategory == DamageCategory.HIGH_EXPLOSIVE) {
                if (mountedHeDps <= mountedKineticDps * 0.85f) {
                    score += 28f;
                } else if (mountedHeDps > mountedKineticDps * 1.8f + 50f) {
                    score -= 12f;
                }
            } else if (c.damageCategory == DamageCategory.ENERGY) {
                score += 12f;
            } else if (c.damageCategory == DamageCategory.FRAGMENTATION && !c.purePD) {
                score -= 15f;
            }
        }

        // 3. Preset combat performance weighting
        float safeOp = Math.max(c.opCost, 1f);
        float sustainedDpsPerOp = c.sustainedDps / safeOp;
        float burstDpsPerOp = c.burstDps / safeOp;
        float fluxEffBonus = c.fluxPerDamage > 0.01f ? Math.min(25f, 15f / c.fluxPerDamage) : 10f;

        switch (preset) {
            case SUSTAIN:
            case SNIPER:
                score += Math.min(45f, sustainedDpsPerOp * 1.1f);
                score += fluxEffBonus * 1.2f;
                if (currentSustainedFlux + c.sustainedFluxPerSec > estMaxDissipation * 1.15f) {
                    score -= 35f;
                }
                break;

            case BURST:
                score += Math.min(55f, burstDpsPerOp * 0.9f);
                score += Math.min(20f, sustainedDpsPerOp * 0.4f);
                if (currentSustainedFlux + c.sustainedFluxPerSec > estMaxDissipation * 1.65f) {
                    score -= 20f;
                }
                break;

            case BRAWLER:
                score += Math.min(55f, sustainedDpsPerOp * 1.0f);
                score += Math.min(45f, burstDpsPerOp * 0.75f);
                if (currentSustainedFlux + c.sustainedFluxPerSec > estMaxDissipation * 1.45f) {
                    score -= 22f;
                }
                break;

            case MISSILE_BOAT:
                if (slot.role == SlotRole.MISSILE) {
                    score += Math.min(60f, burstDpsPerOp * 1.0f);
                } else {
                    score += Math.min(30f, sustainedDpsPerOp * 0.6f);
                    score += fluxEffBonus * 1.15f;
                    if (c.pdAlso) score += 10f;
                    if (currentSustainedFlux + c.sustainedFluxPerSec > estMaxDissipation * 1.2f) {
                        score -= 28f;
                    }
                }
                break;

            case PD_ESCORT:
                score += Math.min(35f, sustainedDpsPerOp * 0.75f);
                score += fluxEffBonus * 1.3f;
                if (currentSustainedFlux + c.sustainedFluxPerSec > estMaxDissipation * 1.15f) {
                    score -= 32f;
                }
                break;

            case GLASS_CANNON:
                // Raw firepower first — ignore flux inefficiency penalties!
                score += Math.min(75f, burstDpsPerOp * 1.15f);
                score += Math.min(55f, sustainedDpsPerOp * 0.95f);
                score += Math.min(40f, c.burstDps * 0.04f);
                break;

            case SCRAPPER:
            case BALANCED:
            default:
                score += Math.min(35f, sustainedDpsPerOp * 0.75f);
                score += Math.min(30f, burstDpsPerOp * 0.45f);
                score += fluxEffBonus * 0.8f;
                if (currentSustainedFlux + c.sustainedFluxPerSec > estMaxDissipation * 1.35f) {
                    score -= 25f;
                }
                break;
        }

        // 4. Vanilla baseline affinity (acts as sanity floor / tiebreaker)
        if (keepVanillaBaseline && slot.vanillaTargetWeaponId != null && slot.vanillaTargetWeaponId.equals(c.weaponId)) {
            score += 22f;
        }
        if (c.priority) {
            score += 8f;
        }

        // 5. Inventory source preference: prefer free cargo/storage over buying from market / black market
        if (c.price <= 0f) {
            score += 6f;
        } else if (c.blackMarket) {
            score -= 4f;
        } else {
            score -= 1.5f;
        }

        return score;
    }
}
