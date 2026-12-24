package com.makethefuture.customautofit;

import com.fs.starfarer.api.loading.FighterWingSpecAPI;
import com.fs.starfarer.api.loading.WingRole;

/**
 * Carrier fighter-wing role override (hidden on non-carriers; defaults to AUTO which follows the active FitPreset).
 */
public enum FighterRolePreference {
    AUTO("Auto", "Follow the active preset (PD Escort -> Interceptors, Burst/Missile -> Bombers, Balanced -> Escort + Bomber mix)."),
    BOMBERS("Bombers", "Prioritize heavy strike bombers (Daggers, Longbows, Khopeshes, Tridents) across fighter bays."),
    FIGHTERS("Fighters", "Prioritize space-superiority & assault fighters (Broadswords, Thunders, Gladii, Warthogs)."),
    INTERCEPTORS("Interceptors", "Prioritize point-defense interceptors & support wings (Sparks, Wasps, Talons, Xyphos, Claws).");

    private final String displayName;
    private final String description;

    FighterRolePreference(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public static FighterRolePreference fromString(String raw, FighterRolePreference fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback != null ? fallback : AUTO;
        }
        String norm = raw.trim().toUpperCase().replace('-', '_').replace(' ', '_');
        for (FighterRolePreference p : values()) {
            if (p.name().equals(norm) || p.displayName.toUpperCase().equals(norm)) {
                return p;
            }
        }
        return fallback != null ? fallback : AUTO;
    }

    /**
     * Resolves a FighterWingSpecAPI into its WingRole (falling back to boolean predicates if getRole() is null).
     */
    public static WingRole resolveWingRole(FighterWingSpecAPI spec) {
        if (spec == null) return WingRole.FIGHTER;
        WingRole role = spec.getRole();
        if (role != null) return role;
        if (spec.isBomber()) return WingRole.BOMBER;
        if (spec.isInterceptor()) return WingRole.INTERCEPTOR;
        if (spec.isSupport()) return WingRole.SUPPORT;
        if (spec.isAssault()) return WingRole.ASSAULT;
        return WingRole.FIGHTER;
    }

    /**
     * Preset-aware and role-override-aware wing role score bonus.
     * Shared by both live applyPlannedFighters() and dry-run computeDryRunPreview().
     */
    public static float scoreWingRole(WingRole role,
                                      FitPreset preset,
                                      FighterRolePreference pref,
                                      int bayIndex,
                                      int numBays,
                                      int existingEscorts,
                                      int existingBombers) {
        WingRole r = role != null ? role : WingRole.FIGHTER;
        FighterRolePreference p = pref != null ? pref : AUTO;
        FitPreset pr = preset != null ? preset : FitPreset.BALANCED;

        // Explicit carrier wing-role override
        if (p == BOMBERS) {
            switch (r) {
                case BOMBER:      return 75f;
                case ASSAULT:     return 25f;
                case FIGHTER:     return -10f;
                case SUPPORT:     return -20f;
                case INTERCEPTOR: return -30f;
            }
        } else if (p == FIGHTERS) {
            switch (r) {
                case FIGHTER:     return 70f;
                case ASSAULT:     return 60f;
                case SUPPORT:     return 30f;
                case INTERCEPTOR: return 15f;
                case BOMBER:      return -30f;
            }
        } else if (p == INTERCEPTORS) {
            switch (r) {
                case INTERCEPTOR: return 80f;
                case SUPPORT:     return 50f;
                case FIGHTER:     return 25f;
                case ASSAULT:     return -5f;
                case BOMBER:      return -45f;
            }
        }

        // AUTO: preset-aware carrier doctrine
        switch (pr) {
            case PD_ESCORT:
                switch (r) {
                    case INTERCEPTOR: return 80f;
                    case SUPPORT:     return 60f;
                    case FIGHTER:     return 35f;
                    case ASSAULT:     return 5f;
                    case BOMBER:      return -50f;
                }
                break;

            case BURST:
            case MISSILE_BOAT:
            case GLASS_CANNON:
                switch (r) {
                    case BOMBER:      return 70f;
                    case ASSAULT:     return 25f;
                    case FIGHTER:     return -5f;
                    case SUPPORT:     return -15f;
                    case INTERCEPTOR: return -25f;
                }
                break;

            case BRAWLER:
                switch (r) {
                    case ASSAULT:     return 60f;
                    case FIGHTER:     return 48f;
                    case BOMBER:      return 32f;
                    case INTERCEPTOR: return 12f;
                    case SUPPORT:     return 0f;
                }
                break;

            case SNIPER:
                switch (r) {
                    case BOMBER:      return 48f;
                    case INTERCEPTOR: return 38f;
                    case SUPPORT:     return 32f;
                    case FIGHTER:     return 20f;
                    case ASSAULT:     return -10f;
                }
                break;

            case BALANCED:
            case SUSTAIN:
            case SCRAPPER:
            default:
                // Classic Starsector carrier mix: ensure at least 1 escort wing on >=2-bay carriers
                boolean needEscort = numBays >= 2 && existingEscorts == 0
                        && (bayIndex >= numBays - 1 || existingBombers >= Math.max(1, numBays - 1));
                if (needEscort) {
                    switch (r) {
                        case FIGHTER:     return 60f;
                        case INTERCEPTOR: return 55f;
                        case SUPPORT:     return 42f;
                        case ASSAULT:     return 36f;
                        case BOMBER:      return -15f;
                    }
                } else {
                    switch (r) {
                        case BOMBER:      return 44f;
                        case FIGHTER:     return 32f;
                        case ASSAULT:     return 30f;
                        case INTERCEPTOR: return 22f;
                        case SUPPORT:     return 16f;
                    }
                }
                break;
        }
        return 0f;
    }

    public static boolean isEscortRole(WingRole role) {
        return role == WingRole.FIGHTER || role == WingRole.INTERCEPTOR || role == WingRole.SUPPORT;
    }
}
