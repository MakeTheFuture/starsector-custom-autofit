package com.makethefuture.customautofit;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;

/**
 * Remembers the player's last-used preset, carrier fighter role, and selected hullmods per hull class (hullId).
 *
 * Stored in campaign persistentData as a plain HashMap<String, String> (zero custom mod classes in save XML,
 * so saves stay 100% safe even if the mod is ever removed).
 */
public final class HullRecipeStore {

    public static final String PERSISTENT_KEY = "custom_autofit_hull_recipes";

    public static final class HullRecipe {
        public final FitPreset preset;
        public final FighterRolePreference fighterRole;
        public final Set<String> selectedHullmods;

        public HullRecipe(FitPreset preset, FighterRolePreference fighterRole, Set<String> selectedHullmods) {
            this.preset = preset != null ? preset : FitPreset.BALANCED;
            this.fighterRole = fighterRole != null ? fighterRole : FighterRolePreference.AUTO;
            Set<String> copy = new LinkedHashSet<String>();
            if (selectedHullmods != null) {
                for (String m : selectedHullmods) {
                    if (m != null && !m.trim().isEmpty()) {
                        copy.add(m.trim());
                    }
                }
            }
            this.selectedHullmods = Collections.unmodifiableSet(copy);
        }
    }

    private static final Map<String, String> fallbackMemory = new HashMap<String, String>();

    private HullRecipeStore() {
    }

    public static void saveRecipe(String hullId, FitPreset preset, FighterRolePreference fighterRole, Set<String> selectedHullmods) {
        if (hullId == null || hullId.trim().isEmpty()) return;
        HullRecipe recipe = new HullRecipe(preset, fighterRole, selectedHullmods);
        Map<String, String> map = getBackingMap();
        map.put(hullId.trim(), serialize(recipe));
    }

    public static HullRecipe loadRecipe(String hullId) {
        if (hullId == null || hullId.trim().isEmpty()) return null;
        Map<String, String> map = getBackingMap();
        String raw = map.get(hullId.trim());
        return deserialize(raw);
    }

    /**
     * Like {@link #loadRecipe(String)} but returns null (start fresh) when the player turned off
     * "Remember Fits per Ship Type", and never returns hullmods that are not unlocked.
     */
    public static HullRecipe loadRecipeFor(String hullId, AutofitProfile profile, java.util.Collection<String> unlockedIds) {
        if (profile != null && !profile.isRememberSavedFits()) return null;
        HullRecipe raw = loadRecipe(hullId);
        if (raw == null || unlockedIds == null) return raw;
        return new HullRecipe(raw.preset, raw.fighterRole,
                new LinkedHashSet<String>(HullmodPlanner.filterToUnlocked(raw.selectedHullmods, unlockedIds)));
    }

    public static void clearFallbackForTests() {
        fallbackMemory.clear();
    }

    public static String serialize(HullRecipe recipe) {
        if (recipe == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(recipe.preset.name()).append('|').append(recipe.fighterRole.name()).append('|');
        boolean first = true;
        for (String mod : recipe.selectedHullmods) {
            if (!first) sb.append(',');
            sb.append(mod);
            first = false;
        }
        return sb.toString();
    }

    public static HullRecipe deserialize(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String[] parts = raw.split("\\|", -1);
        if (parts.length < 2) return null;
        FitPreset preset = FitPreset.fromString(parts[0], FitPreset.BALANCED);
        FighterRolePreference role = FighterRolePreference.fromString(parts[1], FighterRolePreference.AUTO);
        Set<String> mods = new LinkedHashSet<String>();
        if (parts.length >= 3 && !parts[2].trim().isEmpty()) {
            for (String token : parts[2].split(",")) {
                String t = token.trim();
                if (!t.isEmpty()) mods.add(t);
            }
        }
        return new HullRecipe(preset, role, mods);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> getBackingMap() {
        try {
            if (Global.getSector() != null && Global.getSector().getPersistentData() != null) {
                Map<String, Object> pd = Global.getSector().getPersistentData();
                Object existing = pd.get(PERSISTENT_KEY);
                if (existing instanceof Map<?, ?>) {
                    return (Map<String, String>) existing;
                }
                Map<String, String> created = new HashMap<String, String>();
                pd.put(PERSISTENT_KEY, created);
                return created;
            }
        } catch (Throwable ignored) {
        }
        return fallbackMemory;
    }
}
