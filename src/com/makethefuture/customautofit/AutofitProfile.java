package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Plain settings object for Custom Autofit: active preset, carrier fighter role, inventory/behavior
 * toggles, hullmod checklist and the player's selected / excluded hullmods.
 * <p>
 * Defaults come from {@code custom_autofit_defaults.json}; {@link ProfileStore} layers saved user settings
 * and LunaLib values on top. {@link #copy()} makes a safe snapshot for preview runs.
 */
public class AutofitProfile {

    public static final List<String> DEFAULT_CHECKLIST_HULLMODS = Collections.unmodifiableList(Arrays.asList(
            "targetingunit",
            "hardenedshieldemitter",
            "stabilizedshieldemitter",
            "heavyarmor",
            "reinforcedhull",
            "blast_doors",
            "safetyoverrides",
            "unstable_injector",
            "auxiliarythrusters",
            "missleracks",
            "expanded_deck_crew",
            "hardened_subsystems"
    ));

    private boolean customSolverEnabled = true;
    private FitPreset preset = FitPreset.BALANCED;
    private FighterRolePreference fighterRolePreference = FighterRolePreference.AUTO;
    private boolean showDirectRefitButton = true;
    private boolean allowBlackMarket = true;
    private boolean keepVanillaBaseline = true;
    private boolean autoMetaHullmods = true;
    private boolean autoWeaponGroups = true;
    private boolean rememberSavedFits = true;
    private float rangeBandTolerance = 200f;

    private final List<String> checklistHullmods = new ArrayList<String>(DEFAULT_CHECKLIST_HULLMODS);
    private final Set<String> selectedHullmods = new LinkedHashSet<String>();
    private final Set<String> excludedHullmods = new LinkedHashSet<String>();

    public AutofitProfile() {
    }

    public AutofitProfile copy() {
        AutofitProfile p = new AutofitProfile();
        p.customSolverEnabled = this.customSolverEnabled;
        p.preset = this.preset;
        p.fighterRolePreference = this.fighterRolePreference;
        p.showDirectRefitButton = this.showDirectRefitButton;
        p.allowBlackMarket = this.allowBlackMarket;
        p.keepVanillaBaseline = this.keepVanillaBaseline;
        p.autoMetaHullmods = this.autoMetaHullmods;
        p.autoWeaponGroups = this.autoWeaponGroups;
        p.rememberSavedFits = this.rememberSavedFits;
        p.rangeBandTolerance = this.rangeBandTolerance;
        p.checklistHullmods.clear();
        p.checklistHullmods.addAll(this.checklistHullmods);
        p.selectedHullmods.clear();
        p.selectedHullmods.addAll(this.selectedHullmods);
        p.excludedHullmods.clear();
        p.excludedHullmods.addAll(this.excludedHullmods);
        return p;
    }

    public boolean isCustomSolverEnabled() {
        return customSolverEnabled;
    }

    public void setCustomSolverEnabled(boolean customSolverEnabled) {
        this.customSolverEnabled = customSolverEnabled;
    }

    public FitPreset getPreset() {
        return preset;
    }

    public void setPreset(FitPreset preset) {
        this.preset = preset != null ? preset : FitPreset.BALANCED;
    }

    public FighterRolePreference getFighterRolePreference() {
        return fighterRolePreference;
    }

    public void setFighterRolePreference(FighterRolePreference fighterRolePreference) {
        this.fighterRolePreference = fighterRolePreference != null ? fighterRolePreference : FighterRolePreference.AUTO;
    }

    public boolean isShowDirectRefitButton() {
        return showDirectRefitButton;
    }

    public void setShowDirectRefitButton(boolean showDirectRefitButton) {
        this.showDirectRefitButton = showDirectRefitButton;
    }

    public boolean isAllowBlackMarket() {
        return allowBlackMarket;
    }

    public void setAllowBlackMarket(boolean allowBlackMarket) {
        this.allowBlackMarket = allowBlackMarket;
    }

    public boolean isKeepVanillaBaseline() {
        return keepVanillaBaseline;
    }

    public void setKeepVanillaBaseline(boolean keepVanillaBaseline) {
        this.keepVanillaBaseline = keepVanillaBaseline;
    }

    public boolean isAutoMetaHullmods() {
        return autoMetaHullmods;
    }

    public void setAutoMetaHullmods(boolean autoMetaHullmods) {
        this.autoMetaHullmods = autoMetaHullmods;
    }

    /** True when Apply should organize fitted weapons into balanced weapon groups (LunaLib: Smart Weapon Groups by Default). */
    public boolean isAutoWeaponGroups() {
        return autoWeaponGroups;
    }

    public void setAutoWeaponGroups(boolean autoWeaponGroups) {
        this.autoWeaponGroups = autoWeaponGroups;
    }

    /** True when Custom Autofit recalls and stores the last preset, fighter role and hullmods per ship hull (LunaLib: Remember Fits per Ship Type). */
    public boolean isRememberSavedFits() {
        return rememberSavedFits;
    }

    public void setRememberSavedFits(boolean rememberSavedFits) {
        this.rememberSavedFits = rememberSavedFits;
    }

    /**
     * Resets this profile to a clean slate for opening Custom Autofit without remembered fits: the given default preset,
     * automatic carrier fighter role and no selected hullmods.
     */
    public void startFresh(FitPreset defaultPreset) {
        setPreset(defaultPreset);
        this.fighterRolePreference = FighterRolePreference.AUTO;
        this.selectedHullmods.clear();
    }

    /**
     * Drops every selected hullmod that is not in the given set of unlocked hullmod ids, so leftovers from another
     * save or an older config can never reach the planner or the preview. Returns the ids that were removed.
     */
    public List<String> sanitizeSelectedHullmods(java.util.Collection<String> unlockedIds) {
        List<String> removed = new ArrayList<String>();
        if (unlockedIds == null) return removed;
        java.util.Iterator<String> it = selectedHullmods.iterator();
        while (it.hasNext()) {
            String id = it.next();
            if (!unlockedIds.contains(id)) {
                removed.add(id);
                it.remove();
            }
        }
        return removed;
    }

    public float getRangeBandTolerance() {
        return rangeBandTolerance;
    }

    public void setRangeBandTolerance(float rangeBandTolerance) {
        this.rangeBandTolerance = Math.max(50f, Math.min(600f, rangeBandTolerance));
    }

    public List<String> getChecklistHullmods() {
        return checklistHullmods;
    }

    public void setChecklistHullmods(List<String> mods) {
        checklistHullmods.clear();
        if (mods != null) {
            for (String m : mods) {
                if (m != null && !m.trim().isEmpty() && !checklistHullmods.contains(m.trim())) {
                    checklistHullmods.add(m.trim());
                }
            }
        }
    }

    public Set<String> getSelectedHullmods() {
        return selectedHullmods;
    }

    public void setSelectedHullmods(Set<String> mods) {
        selectedHullmods.clear();
        if (mods != null) {
            for (String m : mods) {
                if (m != null && !m.trim().isEmpty()) {
                    selectedHullmods.add(m.trim());
                }
            }
        }
    }

    public Set<String> getExcludedHullmods() {
        return excludedHullmods;
    }

    public void setExcludedHullmods(Set<String> mods) {
        excludedHullmods.clear();
        if (mods != null) {
            for (String m : mods) {
                if (m != null && !m.trim().isEmpty()) {
                    excludedHullmods.add(m.trim());
                }
            }
        }
    }
}
