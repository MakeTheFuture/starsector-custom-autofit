package com.makethefuture.customautofit;

import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.apache.log4j.Logger;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import com.fs.starfarer.api.Global;

/**
 * Loads and persists Custom Autofit profiles via:
 * 1. Mod defaults (data/config/custom_autofit_defaults.json)
 * 2. User common config (saves/common/custom_autofit_settings.json)
 * 3. Optional LunaLib settings (if LunaLib is installed & enabled) via MethodHandles (zero java.lang.reflect).
 * Also persists the latest autofit decision report to saves/common/custom_autofit_last_report.txt.
 */
public class ProfileStore {

    public static final String MOD_ID = "custom_autofit";
    public static final String DEFAULTS_PATH = "data/config/custom_autofit_defaults.json";
    public static final String COMMON_SETTINGS_FILE = "custom_autofit_settings.json";
    public static final String LAST_REPORT_FILE = "custom_autofit_last_report.txt";

    private static final Logger log = Logger.getLogger(ProfileStore.class);
    private static AutofitProfile cachedProfile = new AutofitProfile();
    private static AutofitDecisionReport lastReport = null;

    public static synchronized AutofitProfile getProfile() {
        return cachedProfile.copy();
    }

    public static synchronized void setProfile(AutofitProfile profile) {
        if (profile != null) {
            cachedProfile = profile.copy();
        }
    }

    public static synchronized AutofitDecisionReport getLastReport() {
        return lastReport;
    }

    public static synchronized void saveLastReport(AutofitDecisionReport report) {
        lastReport = report;
        if (report == null) return;
        try {
            if (Global.getSettings() != null) {
                Global.getSettings().writeTextFileToCommon(LAST_REPORT_FILE, report.formatFullTextReport());
            }
        } catch (Throwable t) {
            log.warn("CustomAutofit: failed to write " + LAST_REPORT_FILE, t);
        }
    }

    /**
     * Loads defaults, overlays saves/common/custom_autofit_settings.json, and overlays LunaLib if enabled.
     */
    public static synchronized AutofitProfile reloadFromDiskAndLuna() {
        AutofitProfile profile = new AutofitProfile();

        try {
            if (Global.getSettings() != null) {
                try {
                    JSONObject defaults = Global.getSettings().loadJSON(DEFAULTS_PATH, MOD_ID);
                    if (defaults != null) {
                        applyJson(profile, defaults);
                    }
                } catch (Exception e) {
                    log.warn("CustomAutofit: could not load defaults JSON (" + DEFAULTS_PATH + "), using built-in defaults", e);
                }

                try {
                    if (Global.getSettings().fileExistsInCommon(COMMON_SETTINGS_FILE)) {
                        String text = Global.getSettings().readTextFileFromCommon(COMMON_SETTINGS_FILE);
                        if (text != null && !text.trim().isEmpty()) {
                            applyJson(profile, new JSONObject(text));
                        }
                    } else {
                        saveToCommon(profile);
                    }
                } catch (Exception e) {
                    log.warn("CustomAutofit: could not read common settings JSON (" + COMMON_SETTINGS_FILE + ")", e);
                }

                overlayLunaSettings(profile);
            }
        } catch (Throwable t) {
            log.warn("CustomAutofit: unexpected error reloading settings", t);
        }

        cachedProfile = profile.copy();
        return profile;
    }

    /**
     * The preset a fresh Custom Autofit window starts on: the LunaLib "Default Preset" when LunaLib is active,
     * otherwise the mod's built-in default (Balanced).
     */
    public static synchronized FitPreset loadDefaultPreset() {
        FitPreset result = new AutofitProfile().getPreset();
        try {
            if (Global.getSettings() == null) return result;
            try {
                JSONObject defaults = Global.getSettings().loadJSON(DEFAULTS_PATH, MOD_ID);
                if (defaults != null && defaults.has("preset")) {
                    result = FitPreset.fromString(defaults.optString("preset", null), result);
                }
            } catch (Exception e) {
                log.warn("CustomAutofit: could not read default preset from " + DEFAULTS_PATH, e);
            }
            AutofitProfile lunaOnly = new AutofitProfile();
            lunaOnly.setPreset(result);
            overlayLunaSettings(lunaOnly);
            result = lunaOnly.getPreset();
        } catch (Throwable t) {
            log.warn("CustomAutofit: could not resolve the default preset; using Balanced", t);
        }
        return result;
    }

    public static synchronized void saveToCommon(AutofitProfile profile) {
        if (profile == null) return;
        cachedProfile = profile.copy();
        try {
            if (Global.getSettings() != null) {
                JSONObject json = toJson(profile);
                Global.getSettings().writeTextFileToCommon(COMMON_SETTINGS_FILE, json.toString(2));
            }
        } catch (Exception e) {
            log.warn("CustomAutofit: failed to write " + COMMON_SETTINGS_FILE, e);
        }
    }

    public static JSONObject toJson(AutofitProfile profile) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("customSolverEnabled", profile.isCustomSolverEnabled());
        obj.put("preset", profile.getPreset().name());
        obj.put("fighterRolePreference", profile.getFighterRolePreference().name());
        obj.put("showDirectRefitButton", profile.isShowDirectRefitButton());
        obj.put("allowBlackMarket", profile.isAllowBlackMarket());
        obj.put("keepVanillaBaseline", profile.isKeepVanillaBaseline());
        obj.put("autoMetaHullmods", profile.isAutoMetaHullmods());
        obj.put("autoWeaponGroups", profile.isAutoWeaponGroups());
        obj.put("rememberSavedFits", profile.isRememberSavedFits());
        obj.put("rangeBandTolerance", (double) profile.getRangeBandTolerance());
        obj.put("checklistHullmods", new JSONArray(profile.getChecklistHullmods()));
        obj.put("selectedHullmods", new JSONArray(new ArrayList<String>(profile.getSelectedHullmods())));
        obj.put("excludedHullmods", new JSONArray(new ArrayList<String>(profile.getExcludedHullmods())));
        return obj;
    }

    public static void applyJson(AutofitProfile profile, JSONObject json) {
        if (profile == null || json == null) return;
        if (json.has("customSolverEnabled")) {
            profile.setCustomSolverEnabled(json.optBoolean("customSolverEnabled", profile.isCustomSolverEnabled()));
        }
        if (json.has("preset")) {
            profile.setPreset(FitPreset.fromString(json.optString("preset", null), profile.getPreset()));
        }
        if (json.has("fighterRolePreference")) {
            profile.setFighterRolePreference(FighterRolePreference.fromString(
                    json.optString("fighterRolePreference", null), profile.getFighterRolePreference()));
        }
        if (json.has("showDirectRefitButton")) {
            profile.setShowDirectRefitButton(json.optBoolean("showDirectRefitButton", profile.isShowDirectRefitButton()));
        }
        if (json.has("allowBlackMarket")) {
            profile.setAllowBlackMarket(json.optBoolean("allowBlackMarket", profile.isAllowBlackMarket()));
        }
        if (json.has("keepVanillaBaseline")) {
            profile.setKeepVanillaBaseline(json.optBoolean("keepVanillaBaseline", profile.isKeepVanillaBaseline()));
        }
        if (json.has("autoMetaHullmods")) {
            profile.setAutoMetaHullmods(json.optBoolean("autoMetaHullmods", profile.isAutoMetaHullmods()));
        }
        if (json.has("autoWeaponGroups")) {
            profile.setAutoWeaponGroups(json.optBoolean("autoWeaponGroups", profile.isAutoWeaponGroups()));
        }
        if (json.has("rememberSavedFits")) {
            profile.setRememberSavedFits(json.optBoolean("rememberSavedFits", profile.isRememberSavedFits()));
        }
        if (json.has("rangeBandTolerance")) {
            profile.setRangeBandTolerance((float) json.optDouble("rangeBandTolerance", profile.getRangeBandTolerance()));
        }
        if (json.has("checklistHullmods")) {
            JSONArray arr = json.optJSONArray("checklistHullmods");
            if (arr != null && arr.length() > 0) {
                List<String> list = new ArrayList<String>();
                for (int i = 0; i < arr.length(); i++) {
                    String s = arr.optString(i, "").trim();
                    if (!s.isEmpty()) list.add(s);
                }
                if (!list.isEmpty()) profile.setChecklistHullmods(list);
            }
        }
        if (json.has("selectedHullmods")) {
            JSONArray arr = json.optJSONArray("selectedHullmods");
            if (arr != null) {
                Set<String> set = new LinkedHashSet<String>();
                for (int i = 0; i < arr.length(); i++) {
                    String s = arr.optString(i, "").trim();
                    if (!s.isEmpty()) set.add(s);
                }
                profile.setSelectedHullmods(set);
            }
        }
        if (json.has("excludedHullmods")) {
            JSONArray arr = json.optJSONArray("excludedHullmods");
            if (arr != null) {
                Set<String> set = new LinkedHashSet<String>();
                for (int i = 0; i < arr.length(); i++) {
                    String s = arr.optString(i, "").trim();
                    if (!s.isEmpty()) set.add(s);
                }
                profile.setExcludedHullmods(set);
            }
        }
    }

    /**
     * Soft-dependency LunaLib integration using MethodHandles (java.lang.reflect is blocked for mods)
     * aligned with the 6 settings in data/config/LunaSettings.csv (Default Preset, Show Refit Screen Button,
     * Auto-Recommend Hullmods, Allow Black Market Purchases by Default, Smart Weapon Groups by Default,
     * Remember Fits per Ship Type).
     */
    private static void overlayLunaSettings(AutofitProfile profile) {
        try {
            if (Global.getSettings() == null || Global.getSettings().getModManager() == null) return;
            if (!Global.getSettings().getModManager().isModEnabled("lunalib")) return;

            Class<?> lunaClass = Class.forName("lunalib.lunaSettings.LunaSettings");
            final MethodHandle getBoolean = SafeInvoke.staticStringString(lunaClass, "getBoolean", Boolean.class, boolean.class);
            final MethodHandle getString = SafeInvoke.staticStringString(lunaClass, "getString", String.class);
            if (getBoolean == null || getString == null) {
                log.warn("CustomAutofit: LunaLib detected but LunaSettings getBoolean/getString not found; continuing with JSON config");
                return;
            }

            String presetStr = (String) SafeInvoke.call(getString, MOD_ID, "default_preset");
            if (presetStr != null && !presetStr.trim().isEmpty()) {
                profile.setPreset(FitPreset.fromString(presetStr, profile.getPreset()));
            }

            Boolean showDirectBtn = (Boolean) SafeInvoke.call(getBoolean, MOD_ID, "show_direct_refit_button");
            if (showDirectBtn != null) profile.setShowDirectRefitButton(showDirectBtn);

            Boolean autoMeta = (Boolean) SafeInvoke.call(getBoolean, MOD_ID, "allow_auto_meta_hullmods");
            if (autoMeta != null) profile.setAutoMetaHullmods(autoMeta);

            Boolean allowBm = (Boolean) SafeInvoke.call(getBoolean, MOD_ID, "allow_black_market");
            if (allowBm != null) profile.setAllowBlackMarket(allowBm);

            Boolean weaponGroups = (Boolean) SafeInvoke.call(getBoolean, MOD_ID, "auto_weapon_groups");
            if (weaponGroups != null) profile.setAutoWeaponGroups(weaponGroups);

            Boolean rememberFits = (Boolean) SafeInvoke.call(getBoolean, MOD_ID, "remember_saved_fits");
            if (rememberFits != null) profile.setRememberSavedFits(rememberFits);
        } catch (Throwable t) {
            log.warn("CustomAutofit: LunaLib detected but reading LunaSettings failed; continuing with JSON config", t);
        }
    }
}
