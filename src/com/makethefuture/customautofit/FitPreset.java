package com.makethefuture.customautofit;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Autofit solver presets divided into:
 * - Core Presets (Recommended for most ships): BALANCED, SUSTAIN, BURST
 * - Specialized / Out-There Presets (niche & experimental): BRAWLER, SNIPER, MISSILE_BOAT, PD_ESCORT, GLASS_CANNON, SCRAPPER
 */
public enum FitPreset {
    // Core Presets (Recommended)
    BALANCED(
            "Balanced",
            "Balanced",
            false,
            "60/40 warship vents/caps (caps-first on phase & pure carriers); well-rounded sustained + burst weapons.",
            "Recommended all-rounder for most warships, phase ships, and carriers. Balances sustained and burst DPS with a 60/40 vents/capacitors split (or 65/35 caps-first on phase ships and pure carriers)."
    ),
    SUSTAIN(
            "Sustain",
            "Sustain",
            false,
            "Vents-first until flux-neutral, then max vents; favors sustained DPS & flux efficiency.",
            "Recommended for line warships and prolonged engagements. Prioritizes vents to cover weapon + shield flux, favors sustained DPS and high flux efficiency, and keeps weapons at a similar range."
    ),
    BURST(
            "Burst",
            "Burst",
            false,
            "Capacitors-first for burst engagements; favors high burst DPS and strike missiles.",
            "Recommended for strike ships, flankers, and phase hunters. Maxes capacitors before vents and strongly favors high burst DPS weapons and strike missiles."
    ),

    // Specialized / Out-There Presets
    BRAWLER(
            "Brawler / Close-In",
            "Brawler",
            true,
            "Close-in (~450-600 range) high-DPS weapons with kinetic shield pressure; 70/30 vents/capacitors; no auto-added Integrated Targeting Unit.",
            "Specialized close-range brawler (~450-600 range). Heavily favors high-DPS weapons and kinetic shield pressure, splits flux 70/30 vents/capacitors, and does not force an Integrated Targeting Unit (pairs naturally with Safety Overrides, armor, and mobility hullmods)."
    ),
    SNIPER(
            "Sniper / Kite",
            "Sniper / Kite",
            true,
            "Long-range (900+) railguns/beams; recommends Integrated Targeting Unit or Dedicated Targeting Core & Advanced Optics; vents first.",
            "Specialized long-range build (900+ range). Prioritizes long-range beams and railguns that reach about the same distance, recommends an Integrated Targeting Unit or Dedicated Targeting Core (even on smaller hulls) and Advanced Optics if unlocked, and puts flux points into vents first."
    ),
    MISSILE_BOAT(
            "Missile Boat",
            "Missile Boat",
            true,
            "Fills every missile slot first with the strongest missiles; recommends Expanded Missile Racks & ECCM Package; capacitors first.",
            "Specialized missile-volley ship. Fills every missile slot first with the highest-impact ordnance, recommends Expanded Missile Racks and ECCM Package if unlocked, fills remaining slots with efficient support/PD, and prioritizes capacitors."
    ),
    PD_ESCORT(
            "PD Escort",
            "PD Escort",
            true,
            "Fills small/medium slots with point defense & flak; recommends Integrated Point Defense AI; 65/35 vents/capacitors.",
            "Specialized fleet escort screen. Packs small and medium slots with point defense and flak (leaving large slots for efficient anti-ship support), recommends Integrated Point Defense AI if unlocked, and splits flux 65/35 vents/capacitors for a sustained screen."
    ),
    GLASS_CANNON(
            "Glass Cannon",
            "Glass Cannon",
            true,
            "WARNING: Maximum firepower first, with only leftover OP going to flux (0-5%). Risky for AI officers!",
            "EXPERIMENTAL WARNING: Spends as little OP as possible on flux (0-5%) and takes the highest-damage weapons for every slot, however flux-hungry. Only leftover OP goes 50/50 into capacitors and vents. Fun for player-piloted ships or reckless officers; risky for timid AI!"
    ),
    SCRAPPER(
            "Scrapper / Zero-Spend",
            "Scrapper (0 cr)",
            true,
            "Spends 0 credits: Market & Black Market buying is turned off; Balanced fit from Cargo/Storage only.",
            "Zero-credit mode. Market and Black Market buying are turned off while fitting, so you never spend a credit - builds the best Balanced loadout from only the weapons already in your Cargo, Storage, and on the ship."
    );

    public static final List<FitPreset> CORE_PRESETS = Collections.unmodifiableList(Arrays.asList(
            BALANCED, SUSTAIN, BURST
    ));

    public static final List<FitPreset> SPECIALIZED_PRESETS = Collections.unmodifiableList(Arrays.asList(
            BRAWLER, SNIPER, MISSILE_BOAT, PD_ESCORT, GLASS_CANNON, SCRAPPER
    ));

    private final String displayName;
    private final String buttonLabel;
    private final boolean specialized;
    private final String shortDescription;
    private final String tooltipDescription;

    FitPreset(String displayName, String buttonLabel, boolean specialized,
              String shortDescription, String tooltipDescription) {
        this.displayName = displayName;
        this.buttonLabel = buttonLabel;
        this.specialized = specialized;
        this.shortDescription = shortDescription;
        this.tooltipDescription = tooltipDescription;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getButtonLabel() {
        return buttonLabel;
    }

    public boolean isSpecialized() {
        return specialized;
    }

    public String getCategoryLabel() {
        return specialized ? "Specialized" : "Core";
    }

    public String getShortDescription() {
        return shortDescription;
    }

    public String getTooltipDescription() {
        return tooltipDescription;
    }

    public String getDisplayNameWithCategory() {
        return displayName + " [" + getCategoryLabel() + "]";
    }

    public static FitPreset fromString(String value, FitPreset fallback) {
        if (value == null) return fallback;
        String norm = value.trim().toUpperCase().replace('-', '_').replace(' ', '_');
        if (norm.startsWith("SUSTAIN")) return SUSTAIN;
        if (norm.startsWith("BURST")) return BURST;
        if (norm.startsWith("BALANCED")) return BALANCED;
        if (norm.startsWith("BRAWLER")) return BRAWLER;
        if (norm.startsWith("SNIPER") || norm.startsWith("KITE")) return SNIPER;
        if (norm.startsWith("MISSILE")) return MISSILE_BOAT;
        if (norm.startsWith("PD_") || norm.equals("PD") || norm.startsWith("POINT_DEFENSE")) return PD_ESCORT;
        if (norm.startsWith("GLASS")) return GLASS_CANNON;
        if (norm.startsWith("SCRAPPER") || norm.startsWith("ZERO_SPEND")) return SCRAPPER;
        return fallback;
    }

    /**
     * Resolves mutually exclusive selection from the 3 core vanilla autofit checkboxes.
     * - If none of the 3 core checkboxes are checked (count == 0): preserves lastActive (including
     *   any active Specialized preset so vanilla getOptions() never clobbers a Specialized selection!).
     * - If exactly 1 core checkbox is checked: switches to that core preset.
     * - If 2+ core checkboxes are checked: switches to a newly checked preset (!= lastActive) deterministically.
     */
    public static FitPreset resolveExclusive(boolean sustainChecked,
                                             boolean burstChecked,
                                             boolean balancedChecked,
                                             FitPreset lastActive) {
        FitPreset fallback = lastActive != null ? lastActive : BALANCED;
        int count = (sustainChecked ? 1 : 0) + (burstChecked ? 1 : 0) + (balancedChecked ? 1 : 0);

        if (count == 0) {
            return fallback;
        }
        if (count == 1) {
            if (sustainChecked) return SUSTAIN;
            if (burstChecked) return BURST;
            return BALANCED;
        }

        // Multiple checked: prefer newly checked presets (!= fallback) in deterministic order
        if (sustainChecked && fallback != SUSTAIN) return SUSTAIN;
        if (burstChecked && fallback != BURST) return BURST;
        if (balancedChecked && fallback != BALANCED) return BALANCED;

        return fallback;
    }

    /**
     * Polls all 9 radio button states in CustomAutofitPickerOverlay.advance():
     * - If any preset != currentActive was just checked, switches to that preset.
     * - Otherwise preserves currentActive (so clicking the already-active preset cannot leave 0 selected).
     */
    public static FitPreset pollRadioSelection(Map<FitPreset, Boolean> buttonStates, FitPreset currentActive) {
        FitPreset active = currentActive != null ? currentActive : BALANCED;
        if (buttonStates == null || buttonStates.isEmpty()) {
            return active;
        }
        for (Map.Entry<FitPreset, Boolean> entry : buttonStates.entrySet()) {
            FitPreset candidate = entry.getKey();
            Boolean checked = entry.getValue();
            if (candidate != null && candidate != active && Boolean.TRUE.equals(checked)) {
                return candidate;
            }
        }
        return active;
    }
}
