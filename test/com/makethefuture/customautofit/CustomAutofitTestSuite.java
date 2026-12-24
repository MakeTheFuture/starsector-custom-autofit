package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONObject;

public class CustomAutofitTestSuite {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean condition, String detail) {
        if (condition) {
            passed++;
            System.out.println("  [PASS] " + name);
        } else {
            failed++;
            System.out.println("  [FAIL] " + name + " -> " + detail);
        }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== Running CustomAutofit Unit Tests ===");
        testProfileJsonRoundTrip();
        testHullmodPlannerLogisticsCapAndExclusions();
        testHullmodPlannerAutoMetaAndFallback();
        testWeaponPlannerRangeCoherenceAndBalance();
        testWeaponPlannerSafetyOverridesAndInventory();
        testFluxPlannerSustainBurstBalanced();
        testFluxPlannerPhaseCarrierAndPostMaxMods();
        testFluxPlannerEdgeCasesAndInvariants();
        testExclusivePresetStateMachine();
        testDecisionReportFormattingAndCredits();
        testHullmodPlannerDetailedReasons();
        testHullmodCatalogHelper();
        testSpecializedPresetMetadataAndRadioExclusivity();
        testSpecializedBrawlerPreset();
        testSpecializedSniperPreset();
        testSpecializedMissileBoatPreset();
        testSpecializedPdEscortPreset();
        testSpecializedGlassCannonPreset();
        testSpecializedScrapperZeroSpendPreset();
        testVanillaAutofitListRestored();
        testDryRunPreviewSnapshot();
        testApplySpendConfirmationGuard();
        testV131SandboxSafetyAndPreviewHolders();
        testV140WeaponGroupPlanner();
        testV140OfficerSkillAdvisor();
        testV140FighterRolePreferenceAndPresetScoring();
        testV140HullRecipeStore();
        testV140PreviewFluxModsAndGraphicalSlots();
        testV140CrossPlatformRefitAndLeanSettings();
        testV141WeaponGroupOrderKineticFirst();
        testV141DirectRefitDelegatePassesRealCoreUI();
        testV142SummaryPopupRemovedAndPlainWording();
        testV143PhantomLockedHullmodsAndNewSettings();
        testV144PreviewZoomPan();
        testV144BuiltInWeaponGroups();
        testV145HullmodTagFilter();
        testV146ApplyParityAndUiFixes();
        testV146UiScalingAudit();
        WeaponSymmetryTest.main(new String[0]);

        System.out.println("=== Summary: " + passed + " passed, " + failed + " failed ===");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static List<String[]> parseCsv(String text) {
        List<String[]> rows = new ArrayList<String[]>();
        for (String line : text.split("\r?\n")) {
            if (line.trim().isEmpty()) continue;
            List<String> cols = new ArrayList<String>();
            StringBuilder cur = new StringBuilder();
            boolean inQ = false;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == '"') inQ = !inQ;
                else if (c == ',' && !inQ) { cols.add(cur.toString()); cur.setLength(0); }
                else cur.append(c);
            }
            cols.add(cur.toString());
            rows.add(cols.toArray(new String[0]));
        }
        return rows;
    }

    private static void testV143PhantomLockedHullmodsAndNewSettings() throws Exception {
        System.out.println("-- v1.4.3 phantom locked hullmods, new settings, icon --");

        // ---- Phantom locked hullmods are filtered before / during planning and preview ----
        HullmodPlanner planner = new HullmodPlanner();
        AutofitProfile profile = new AutofitProfile();
        profile.setKeepVanillaBaseline(false);
        profile.setAutoMetaHullmods(false);
        Map<String, HullmodPlanner.HullmodInfo> catalog = new HashMap<String, HullmodPlanner.HullmodInfo>();
        catalog.put("targetingunit", new HullmodPlanner.HullmodInfo("targetingunit", 15, false, false, false, false, true, true));
        catalog.put("heavyarmor", new HullmodPlanner.HullmodInfo("heavyarmor", 30, false, false, false, false, true, false));
        HullmodPlanner.ShipHullContext ship = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.CRUISER, false, true, 0, false, 100, 60,
                Collections.<String>emptySet(), 0);
        HullmodPlanner.HullmodPlanResult res = planner.plan(ship, profile,
                Arrays.asList("heavyarmor", "targetingunit", "ghost_mod_not_in_catalog"),
                Collections.<String>emptyList(), catalog);
        check("Locked heavyarmor is never installed", !res.hullmodsToInstall.contains("heavyarmor"), "" + res.hullmodsToInstall);
        check("Unlocked targetingunit is still installed", res.hullmodsToInstall.contains("targetingunit"), "" + res.hullmodsToInstall);
        boolean anyNotUnlocked = false;
        for (HullmodPlanner.SkippedHullmodReason sk : res.skippedUserHullmods) {
            if (sk.reason.contains("Not unlocked")) anyNotUnlocked = true;
        }
        check("No 'Not unlocked' line is produced for phantom selections", !anyNotUnlocked && res.skippedUserHullmods.isEmpty(),
                "skipped=" + res.skippedUserHullmods.size());
        check("Phantom ids are reported as ignored (heavyarmor + unknown id)",
                res.ignoredLockedHullmods.size() == 2 && res.ignoredLockedHullmods.contains("heavyarmor")
                        && res.ignoredLockedHullmods.contains("ghost_mod_not_in_catalog"), "" + res.ignoredLockedHullmods);
        check("isUnlocked requires a catalog entry that is available",
                HullmodPlanner.isUnlocked("targetingunit", catalog) && !HullmodPlanner.isUnlocked("heavyarmor", catalog)
                        && !HullmodPlanner.isUnlocked("nope", catalog) && !HullmodPlanner.isUnlocked("x", null), "isUnlocked");

        // Preview snapshot goes through the same planner, so a phantom selection must not appear as skipped.
        profile.setSelectedHullmods(new LinkedHashSet<String>(Arrays.asList("heavyarmor", "targetingunit")));
        HullmodPlanner.HullmodPlanResult previewPlan = planner.plan(ship, profile,
                new ArrayList<String>(profile.getSelectedHullmods()), Collections.<String>emptyList(), catalog);
        check("Preview-style plan for a profile holding heavyarmor installs 1 and skips 0",
                previewPlan.installedDetails.size() == 1 && previewPlan.skippedUserHullmods.isEmpty(),
                "installed=" + previewPlan.installedDetails.size() + " skipped=" + previewPlan.skippedUserHullmods.size());

        List<String> kept = HullmodPlanner.filterToUnlocked(
                Arrays.asList("heavyarmor", "targetingunit", "targetingunit", "", null, "safetyoverrides"),
                Arrays.asList("safetyoverrides", "targetingunit"));
        check("filterToUnlocked keeps unlocked ids once, in selection order",
                kept.equals(Arrays.asList("targetingunit", "safetyoverrides")), "" + kept);
        check("filterToUnlocked with no unlocked set keeps nothing",
                HullmodPlanner.filterToUnlocked(Arrays.asList("heavyarmor"), null).isEmpty(), "non-empty");

        AutofitProfile sel = new AutofitProfile();
        sel.setSelectedHullmods(new LinkedHashSet<String>(Arrays.asList("heavyarmor", "targetingunit", "blast_doors")));
        List<String> removed = sel.sanitizeSelectedHullmods(Arrays.asList("targetingunit", "blast_doors"));
        check("sanitizeSelectedHullmods removes only the locked id",
                removed.equals(Collections.singletonList("heavyarmor"))
                        && sel.getSelectedHullmods().equals(new LinkedHashSet<String>(Arrays.asList("targetingunit", "blast_doors"))),
                removed + " / " + sel.getSelectedHullmods());
        check("sanitizeSelectedHullmods(null) leaves the selection alone",
                sel.sanitizeSelectedHullmods(null).isEmpty() && sel.getSelectedHullmods().size() == 2, "changed");

        // Saved per-hull fits: locked ids never come back
        HullRecipeStore.clearFallbackForTests();
        HullRecipeStore.saveRecipe("hammerhead", FitPreset.BRAWLER, FighterRolePreference.AUTO,
                new LinkedHashSet<String>(Arrays.asList("heavyarmor", "targetingunit")));
        HullRecipeStore.HullRecipe loaded = HullRecipeStore.loadRecipeFor("hammerhead", new AutofitProfile(), Arrays.asList("targetingunit"));
        check("Saved fit recall drops locked hullmods but keeps preset",
                loaded != null && loaded.preset == FitPreset.BRAWLER
                        && loaded.selectedHullmods.equals(Collections.singleton("targetingunit")),
                loaded == null ? "null" : "" + loaded.selectedHullmods);

        // ---- New profile fields ----
        AutofitProfile fresh = new AutofitProfile();
        check("autoWeaponGroups defaults to true", fresh.isAutoWeaponGroups(), "false");
        check("rememberSavedFits defaults to true", fresh.isRememberSavedFits(), "false");
        fresh.setAutoWeaponGroups(false);
        fresh.setRememberSavedFits(false);
        AutofitProfile copy = fresh.copy();
        check("copy() carries both new fields", !copy.isAutoWeaponGroups() && !copy.isRememberSavedFits(), "lost");
        JSONObject json = ProfileStore.toJson(fresh);
        check("JSON saves both new fields", json.has("autoWeaponGroups") && !json.getBoolean("autoWeaponGroups")
                && json.has("rememberSavedFits") && !json.getBoolean("rememberSavedFits"), json.toString());
        AutofitProfile reloaded = new AutofitProfile();
        ProfileStore.applyJson(reloaded, new JSONObject(json.toString()));
        check("JSON load restores both new fields", !reloaded.isAutoWeaponGroups() && !reloaded.isRememberSavedFits(), "not restored");
        AutofitProfile untouched = new AutofitProfile();
        ProfileStore.applyJson(untouched, new JSONObject("{\"preset\":\"BURST\"}"));
        check("Old settings files without the new keys keep both on", untouched.isAutoWeaponGroups() && untouched.isRememberSavedFits(), "off");

        // ---- Behaviour gates ----
        check("Smart Weapon Groups run for the player when on", WeaponGroupPlanner.shouldOrganize(new AutofitProfile(), true), "off");
        check("Smart Weapon Groups skipped when the setting is off", !WeaponGroupPlanner.shouldOrganize(fresh, true), "on");
        check("Smart Weapon Groups never run for non-player ships", !WeaponGroupPlanner.shouldOrganize(new AutofitProfile(), false), "on");
        HullRecipeStore.saveRecipe("heron", FitPreset.SUSTAIN, FighterRolePreference.BOMBERS, Collections.singleton("targetingunit"));
        check("Saved fits load when Remember Fits is on",
                HullRecipeStore.loadRecipeFor("heron", new AutofitProfile(), Arrays.asList("targetingunit")) != null, "null");
        check("Saved fits are not auto-loaded when Remember Fits is off",
                HullRecipeStore.loadRecipeFor("heron", fresh, Arrays.asList("targetingunit")) == null, "loaded");
        AutofitProfile used = new AutofitProfile();
        used.setPreset(FitPreset.BURST);
        used.setFighterRolePreference(FighterRolePreference.BOMBERS);
        used.setSelectedHullmods(Collections.singleton("targetingunit"));
        used.startFresh(FitPreset.SUSTAIN);
        check("startFresh uses the default preset, Auto fighters and no hullmods",
                used.getPreset() == FitPreset.SUSTAIN && used.getFighterRolePreference() == FighterRolePreference.AUTO
                        && used.getSelectedHullmods().isEmpty(), "preset=" + used.getPreset());
        String plugin = readText("src/com/makethefuture/customautofit/CustomAutofitPlugin.java");
        check("Plugin wires both settings", plugin.contains("WeaponGroupPlanner.shouldOrganize(activeProfile, player)")
                && plugin.contains("modalProfile.isRememberSavedFits()") && plugin.contains("startFresh(ProfileStore.loadDefaultPreset())")
                && plugin.contains("activeProfile.isRememberSavedFits() && hullId"), "wiring missing");
        String store = readText("src/com/makethefuture/customautofit/ProfileStore.java");
        check("LunaLib overlay reads both new settings", store.contains("\"auto_weapon_groups\"") && store.contains("\"remember_saved_fits\"")
                && !store.contains("5 lean v1.4.0") && store.contains("the 6 settings"), "overlay");

        // ---- LunaSettings.csv: 6 settings, valid columns, plain language ----
        List<String[]> rows = parseCsv(readText("release/CustomAutofit/data/config/LunaSettings.csv"));
        String[] expectedIds = {"default_preset", "show_direct_refit_button", "allow_auto_meta_hullmods", "allow_black_market",
                "auto_weapon_groups", "remember_saved_fits"};
        int found = 0;
        boolean columnsOk = true;
        boolean plain = true;
        Set<String> ids = new HashSet<String>();
        for (int i = 1; i < rows.size(); i++) {
            String[] r = rows.get(i);
            if (r.length != 10) columnsOk = false;
            if (r.length < 10) continue;
            if (!"custom_autofit".equals(r[0]) || r[1].isEmpty() || r[2].isEmpty() || r[3].isEmpty() || r[6].trim().isEmpty()) columnsOk = false;
            if (!ids.add(r[1])) columnsOk = false;
            String d = r[6].toLowerCase();
            for (String bad : new String[] {"hull recipe", "toggle", "json", "boolean", "override", "fallback", "itu/dtc", "dry-run", "api", "persistent"}) {
                if (d.contains(bad)) plain = false;
            }
            for (String id : expectedIds) if (id.equals(r[1])) found++;
        }
        check("LunaSettings.csv has a 10-column header", rows.get(0).length == 10 && rows.get(0)[1].equals("fieldID")
                && rows.get(0)[6].equals("fieldDescription"), "header");
        check("LunaSettings.csv has all 6 settings", found == 6, "found " + found);
        check("Every LunaSettings.csv row has valid columns and unique ids", columnsOk, "columns");
        check("LunaSettings.csv descriptions are plain language", plain, "jargon");
        String csvText = readText("release/CustomAutofit/data/config/LunaSettings.csv");
        check("auto_weapon_groups row matches spec",
                csvText.contains("custom_autofit,auto_weapon_groups,Smart Weapon Groups by Default,Boolean,true,,\"Automatically organizes fitted weapons into balanced weapon groups (Kinetic, HE/Energy, Missiles, and PD on autofire) when applying a fit.\""), "row");
        check("remember_saved_fits row matches spec",
                csvText.contains("custom_autofit,remember_saved_fits,Remember Fits per Ship Type,Boolean,true,,\"Automatically recalls your last used preset, fighter role, and hullmod selections for each ship hull when reopening Custom Autofit.\""), "row");
        String defaults = readText("release/CustomAutofit/data/config/custom_autofit_defaults.json");
        JSONObject dj = new JSONObject(defaults);
        check("custom_autofit_defaults.json enables both new settings", dj.optBoolean("autoWeaponGroups", false) && dj.optBoolean("rememberSavedFits", false), defaults);
        AutofitProfile fromDefaults = new AutofitProfile();
        ProfileStore.applyJson(fromDefaults, dj);
        check("defaults JSON loads cleanly into a profile", fromDefaults.isAutoWeaponGroups() && fromDefaults.isRememberSavedFits(), "profile");

        // ---- Version + icon ----
        check("mod_info.json is version 1.4.7", readText("release/CustomAutofit/mod_info.json").contains("\"version\": \"1.4.7\""), "version");
        check("README header is v1.4.7", readText("release/CustomAutofit/README.md").startsWith("# Custom Autofit (v1.4.7)"), "readme");
        java.awt.image.BufferedImage i64 = javax.imageio.ImageIO.read(new java.io.File("assets/icon.png"));
        java.awt.image.BufferedImage i256 = javax.imageio.ImageIO.read(new java.io.File("assets/icon_256.png"));
        check("assets/icon.png is 64x64", i64 != null && i64.getWidth() == 64 && i64.getHeight() == 64, "size");
        check("assets/icon_256.png is 256x256", i256 != null && i256.getWidth() == 256 && i256.getHeight() == 256, "size");
        String buildSh = readText("tools/build.sh");
        check("build.sh copies assets/icon.png to both icon locations",
                buildSh.contains("cp assets/icon.png $R/icon.png") && buildSh.contains("cp assets/icon.png $R/graphics/icons/custom_autofit_icon.png"), "build.sh");
    }

    private static String readText(String path) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(path)), java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void testV142SummaryPopupRemovedAndPlainWording() throws Exception {
        System.out.println("-- v1.4.2 popup removed + plain wording --");
        boolean hasPopupMethod = false;
        for (java.lang.reflect.Method m : CustomAutofitPickerOverlay.class.getDeclaredMethods()) {
            if (m.getName().equals("showSummaryPopup")) hasPopupMethod = true;
        }
        check("showSummaryPopup(...) removed from picker overlay", !hasPopupMethod, "still present");
        boolean hasProfilePopup = false;
        for (java.lang.reflect.Method m : AutofitProfile.class.getDeclaredMethods()) {
            if (m.getName().toLowerCase().contains("popup")) hasProfilePopup = true;
        }
        check("AutofitProfile has no popup setting", !hasProfilePopup, "popup accessor present");
        boolean cbPopupField = false;
        for (java.lang.reflect.Field f : CustomAutofitPickerOverlay.class.getDeclaredFields()) {
            if (f.getName().toLowerCase().contains("popup")) cbPopupField = true;
        }
        check("Picker overlay has no Popup Log checkbox/field", !cbPopupField, "popup field present");
        for (java.lang.reflect.Method m : CustomAutofitPickerOverlay.PickerCallback.class.getDeclaredMethods()) {
            if (m.getName().equals("onApply")) {
                check("onApply takes 8 args (no showPopup flag)", m.getParameterTypes().length == 8, "" + m.getParameterTypes().length);
            }
        }
        String json = ProfileStore.toJson(new AutofitProfile()).toString();
        check("Saved profile JSON has no showSummaryPopup", !json.contains("showSummaryPopup"), json);

        String csv = readText("release/CustomAutofit/data/config/LunaSettings.csv");
        String defaults = readText("release/CustomAutofit/data/config/custom_autofit_defaults.json");
        check("LunaSettings.csv has no show_popup_log", !csv.contains("show_popup_log"), "present");
        check("custom_autofit_defaults.json has no showSummaryPopup", !defaults.contains("showSummaryPopup"), "present");
        int settings = 0;
        for (String id : new String[] {"default_preset", "show_direct_refit_button", "allow_auto_meta_hullmods", "allow_black_market", "auto_weapon_groups", "remember_saved_fits"}) {
            if (csv.contains("," + id + ",")) settings++;
        }
        check("LunaSettings.csv keeps exactly the 6 clean settings", settings == 6, "found " + settings);

        String lower = csv.toLowerCase();
        check("LunaSettings.csv uses no developer jargon",
                !lower.contains("hull recipe") && !lower.contains("toggle") && !lower.contains("ecm/dtc") && !lower.contains("itu/dtc"), csv);

        String overlaySrc = readText("src/com/makethefuture/customautofit/CustomAutofitPickerOverlay.java");
        check("Preview header uses plain wording (no dry-run)",
                PickerText.PREVIEW_HEADING.contains("nothing changes until Apply") && overlaySrc.contains("PickerText.PREVIEW_HINT")
                        && !overlaySrc.contains("Instant dry-run"), "header");
        String injector = readText("src/com/makethefuture/customautofit/RefitButtonInjector.java");
        check("Direct button uses vanilla Orbitron 20 font + C2_MENU cut style",
                injector.contains("setButtonFontOrbitron20()") && injector.contains("CutStyle.C2_MENU")
                        && !injector.contains("setButtonFontVictor14()"), "font");
        check("Direct button never imports java.lang.reflect", !injector.contains("import java.lang.reflect"), "import");
        check("Presets spell out Integrated Targeting Unit instead of ITU/DTC",
                !FitPreset.SNIPER.getTooltipDescription().contains("ITU/DTC")
                        && FitPreset.SNIPER.getTooltipDescription().contains("Integrated Targeting Unit"),
                FitPreset.SNIPER.getTooltipDescription());
        check("Scrapper tooltip has no 'Overrides'", !FitPreset.SCRAPPER.getTooltipDescription().contains("Overrides"),
                FitPreset.SCRAPPER.getTooltipDescription());
    }

    private static void testProfileJsonRoundTrip() throws Exception {
        System.out.println("-- ProfileStore JSON round-trip --");
        AutofitProfile orig = new AutofitProfile();
        orig.setCustomSolverEnabled(true);
        orig.setPreset(FitPreset.SUSTAIN);
        orig.setKeepVanillaBaseline(false);
        orig.setAutoMetaHullmods(true);
        orig.setRangeBandTolerance(180f);
        orig.setSelectedHullmods(new LinkedHashSet<String>(Arrays.asList("targetingunit", "hardenedshieldemitter")));
        orig.setExcludedHullmods(new LinkedHashSet<String>(Arrays.asList("safetyoverrides")));

        JSONObject json = ProfileStore.toJson(orig);
        AutofitProfile loaded = new AutofitProfile();
        ProfileStore.applyJson(loaded, json);

        check("Preset round-trip", loaded.getPreset() == FitPreset.SUSTAIN, "got " + loaded.getPreset());
        check("Baseline toggle round-trip", !loaded.isKeepVanillaBaseline(), "expected false");
        check("Range tolerance round-trip", Math.abs(loaded.getRangeBandTolerance() - 180f) < 0.01f, "got " + loaded.getRangeBandTolerance());
        check("Selected hullmods round-trip", loaded.getSelectedHullmods().contains("targetingunit") && loaded.getSelectedHullmods().size() == 2, "got " + loaded.getSelectedHullmods());
        check("Excluded hullmods round-trip", loaded.getExcludedHullmods().contains("safetyoverrides"), "got " + loaded.getExcludedHullmods());
    }

    private static Map<String, HullmodPlanner.HullmodInfo> buildSampleCatalog() {
        Map<String, HullmodPlanner.HullmodInfo> cat = new HashMap<String, HullmodPlanner.HullmodInfo>();
        cat.put("targetingunit", new HullmodPlanner.HullmodInfo("targetingunit", 15, false, false, false, false, true, true));
        cat.put("dedicated_targeting_core", new HullmodPlanner.HullmodInfo("dedicated_targeting_core", 15, false, false, false, false, true, true));
        cat.put("hardenedshieldemitter", new HullmodPlanner.HullmodInfo("hardenedshieldemitter", 15, false, false, true, true, true, true));
        cat.put("heavyarmor", new HullmodPlanner.HullmodInfo("heavyarmor", 20, false, false, false, false, true, true));
        cat.put("safetyoverrides", new HullmodPlanner.HullmodInfo("safetyoverrides", 20, false, false, false, false, true, true));
        cat.put("expanded_deck_crew", new HullmodPlanner.HullmodInfo("expanded_deck_crew", 12, false, false, false, false, true, true));
        cat.put("hardened_subsystems", new HullmodPlanner.HullmodInfo("hardened_subsystems", 5, false, false, false, false, true, true));
        // Logistics hullmods
        cat.put("solar_shielding", new HullmodPlanner.HullmodInfo("solar_shielding", 8, true, false, false, false, true, true));
        cat.put("insulatedengine", new HullmodPlanner.HullmodInfo("insulatedengine", 8, true, false, false, false, true, true));
        cat.put("efficiency_overhaul", new HullmodPlanner.HullmodInfo("efficiency_overhaul", 10, true, false, false, false, true, true));
        return cat;
    }

    private static void testHullmodPlannerLogisticsCapAndExclusions() {
        System.out.println("-- HullmodPlanner logistics cap & mutual exclusions --");
        HullmodPlanner planner = new HullmodPlanner();
        Map<String, HullmodPlanner.HullmodInfo> cat = buildSampleCatalog();

        // Cruiser with 1 existing non-built-in logistics mod: can only add 1 more logistics mod (total <= 2)
        HullmodPlanner.ShipHullContext cruiser = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.CRUISER, false, true, 0, false,
                140, 140, Collections.singleton("augmentedengines"), 1
        );
        AutofitProfile profile = new AutofitProfile();
        profile.setAutoMetaHullmods(false);
        profile.setKeepVanillaBaseline(false);
        profile.setExcludedHullmods(Collections.singleton("heavyarmor"));

        List<String> userSelected = Arrays.asList("safetyoverrides", "targetingunit", "solar_shielding", "insulatedengine", "heavyarmor");
        HullmodPlanner.HullmodPlanResult res = planner.plan(cruiser, profile, userSelected, null, cat);

        check("SO installed", res.hullmodsToInstall.contains("safetyoverrides"), "list=" + res.hullmodsToInstall);
        check("ITU blocked by SO mutual exclusion", !res.hullmodsToInstall.contains("targetingunit"), "list=" + res.hullmodsToInstall);
        check("1st extra logistics mod allowed", res.hullmodsToInstall.contains("solar_shielding"), "list=" + res.hullmodsToInstall);
        check("2nd extra logistics mod blocked by 2-mod cap", !res.hullmodsToInstall.contains("insulatedengine"), "list=" + res.hullmodsToInstall);
        check("Final logistics count == 2", res.finalLogisticsCount == 2, "got " + res.finalLogisticsCount);
        check("Excluded hullmod never installed", !res.hullmodsToInstall.contains("heavyarmor"), "list=" + res.hullmodsToInstall);
        check("OP budget invariant", res.remainingOP >= 0 && res.totalOPSpent + res.remainingOP == 140, "spent=" + res.totalOPSpent);

        // Phase ship must block shield-only hullmods
        HullmodPlanner.ShipHullContext phaseShip = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.CRUISER, true, false, 0, false,
                120, 120, Collections.<String>emptySet(), 0
        );
        HullmodPlanner.HullmodPlanResult phaseRes = planner.plan(phaseShip, profile, Arrays.asList("hardenedshieldemitter", "targetingunit"), null, cat);
        check("Phase ship blocks Hardened Shields", !phaseRes.hullmodsToInstall.contains("hardenedshieldemitter"), "list=" + phaseRes.hullmodsToInstall);
        check("Phase ship allows ITU", phaseRes.hullmodsToInstall.contains("targetingunit"), "list=" + phaseRes.hullmodsToInstall);
    }

    private static void testHullmodPlannerAutoMetaAndFallback() {
        System.out.println("-- HullmodPlanner auto-meta & ITU->DTC fallback --");
        HullmodPlanner planner = new HullmodPlanner();
        Map<String, HullmodPlanner.HullmodInfo> cat = buildSampleCatalog();
        // Make ITU unavailable -> cruiser should auto-fallback to DTC!
        cat.put("targetingunit", new HullmodPlanner.HullmodInfo("targetingunit", 15, false, false, false, false, true, false));

        HullmodPlanner.ShipHullContext capital = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.CAPITAL, false, true, 0, false,
                250, 250, Collections.<String>emptySet(), 0
        );
        AutofitProfile profile = new AutofitProfile();
        profile.setAutoMetaHullmods(true);
        profile.setKeepVanillaBaseline(false);

        HullmodPlanner.HullmodPlanResult capRes = planner.plan(capital, profile, Collections.<String>emptyList(), null, cat);
        check("Capital falls back to DTC when ITU locked", capRes.hullmodsToInstall.contains("dedicated_targeting_core"), "list=" + capRes.hullmodsToInstall);

        // Carrier with 3 fighter bays should auto-recommend Expanded Deck Crew
        HullmodPlanner.ShipHullContext carrier = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.CRUISER, false, true, 3, true,
                130, 130, Collections.<String>emptySet(), 0
        );
        HullmodPlanner.HullmodPlanResult carRes = planner.plan(carrier, profile, Collections.<String>emptyList(), null, cat);
        check("Carrier gets Expanded Deck Crew", carRes.hullmodsToInstall.contains("expanded_deck_crew"), "list=" + carRes.hullmodsToInstall);
        check("Pure carrier skips ITU/DTC", !carRes.hullmodsToInstall.contains("dedicated_targeting_core"), "list=" + carRes.hullmodsToInstall);

        // Fragile Subsystems frigate gets Hardened Subsystems
        HullmodPlanner.ShipHullContext frigate = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.FRIGATE, false, true, 0, false,
                55, 55, Collections.singleton("fragile_subsystems"), 0
        );
        HullmodPlanner.HullmodPlanResult frigRes = planner.plan(frigate, profile, Collections.<String>emptyList(), null, cat);
        check("Fragile frigate gets Hardened Subsystems", frigRes.hullmodsToInstall.contains("hardened_subsystems"), "list=" + frigRes.hullmodsToInstall);
    }

    private static void testWeaponPlannerRangeCoherenceAndBalance() {
        System.out.println("-- WeaponPlanner range coherence, kinetic/HE balance & PD --");
        WeaponPlanner planner = new WeaponPlanner();
        WeaponPlanner.ShipWeaponContext cruiser = new WeaponPlanner.ShipWeaponContext(
                HullmodPlanner.HullSizeCategory.CRUISER, 140, 110, 450f, 30, false, true, false, false
        );

        List<WeaponPlanner.SlotSpec> slots = Arrays.asList(
                new WeaponPlanner.SlotSpec("WS01", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null),
                new WeaponPlanner.SlotSpec("WS02", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null),
                new WeaponPlanner.SlotSpec("WS03", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.POINT_DEFENSE, false, 135f, null),
                new WeaponPlanner.SlotSpec("WS04", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.MISSILE, true, 0f, null)
        );
        Set<String> mainSlots = new HashSet<String>(Arrays.asList("WS01", "WS02"));
        Set<String> pdSlots = new HashSet<String>(Arrays.asList("WS03"));
        Set<String> missileSlots = new HashSet<String>(Arrays.asList("WS04"));

        List<WeaponPlanner.WeaponCandidate> inv = Arrays.asList(
                // Good 900u kinetic medium (Hypervelocity Driver style)
                new WeaponPlanner.WeaponCandidate("hvd#0", "hvd", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.KINETIC,
                        false, false, false, false, false, 950f, 180f, 220f, 150f, 0.83f, 10f, 0f, false, false, 2, mainSlots),
                // Good 900u HE medium (Heavy Mauler style)
                new WeaponPlanner.WeaponCandidate("mauler#0", "mauler", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE,
                        false, false, false, false, false, 950f, 175f, 210f, 145f, 0.82f, 10f, 0f, false, false, 2, mainSlots),
                // Short-range brawler outlier (400u)
                new WeaponPlanner.WeaponCandidate("acg#0", "acg", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE,
                        false, false, false, false, false, 400f, 210f, 240f, 190f, 0.90f, 10f, 0f, false, false, 2, mainSlots),
                // PD small
                new WeaponPlanner.WeaponCandidate("vulcan#0", "vulcan", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.DamageCategory.FRAGMENTATION,
                        false, false, true, false, false, 450f, 110f, 110f, 40f, 0.36f, 4f, 0f, false, false, 2, pdSlots),
                // Non-PD small
                new WeaponPlanner.WeaponCandidate("railgun#0", "railgun", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.DamageCategory.KINETIC,
                        false, false, false, false, false, 700f, 115f, 140f, 100f, 0.87f, 5f, 0f, false, false, 2, pdSlots),
                // Strike missile (Typhoon Reaper) vs sustained missile (Pilum)
                new WeaponPlanner.WeaponCandidate("reaper#0", "reaper", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE,
                        true, false, false, false, true, 1200f, 120f, 500f, 0f, 0f, 10f, 0f, false, false, 1, missileSlots),
                new WeaponPlanner.WeaponCandidate("pilum#0", "pilum", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE,
                        true, false, false, false, false, 2500f, 160f, 160f, 0f, 0f, 10f, 0f, false, false, 1, missileSlots)
        );

        AutofitProfile balanced = new AutofitProfile();
        balanced.setPreset(FitPreset.BALANCED);
        WeaponPlanner.WeaponPlanResult res = planner.plan(cruiser, slots, inv, balanced);

        WeaponPlanner.WeaponCandidate w1 = res.assignments.get("WS01");
        WeaponPlanner.WeaponCandidate w2 = res.assignments.get("WS02");
        WeaponPlanner.WeaponCandidate w3 = res.assignments.get("WS03");
        check("Both primary slots filled", w1 != null && w2 != null, "w1=" + w1 + ", w2=" + w2);
        Set<String> mainIds = new HashSet<String>(Arrays.asList(w1.weaponId, w2.weaponId));
        check("Kinetic + HE balance achieved (hvd + mauler)", mainIds.contains("hvd") && mainIds.contains("mauler"), "got " + mainIds);
        check("Short-range outlier rejected on ITU cruiser", !mainIds.contains("acg"), "got " + mainIds);
        check("PD slot gets PD weapon (vulcan)", w3 != null && "vulcan".equals(w3.weaponId), "got " + (w3 != null ? w3.weaponId : "null"));
        check("OP reserve left for vents/caps", res.totalOPSpent <= 110 - planner.computeFluxReserveOP(cruiser, FitPreset.BALANCED) + 0.01f, "spent=" + res.totalOPSpent);

        // Burst preset should pick strike missile (reaper)
        AutofitProfile burst = new AutofitProfile();
        burst.setPreset(FitPreset.BURST);
        WeaponPlanner.WeaponPlanResult burstRes = planner.plan(cruiser, slots, inv, burst);
        WeaponPlanner.WeaponCandidate bm = burstRes.assignments.get("WS04");
        check("Burst preset picks strike missile (reaper)", bm != null && "reaper".equals(bm.weaponId), "got " + (bm != null ? bm.weaponId : "null"));
    }

    private static void testWeaponPlannerSafetyOverridesAndInventory() {
        System.out.println("-- WeaponPlanner Safety Overrides & inventory quantities --");
        WeaponPlanner planner = new WeaponPlanner();
        WeaponPlanner.ShipWeaponContext soCruiser = new WeaponPlanner.ShipWeaponContext(
                HullmodPlanner.HullSizeCategory.CRUISER, 120, 90, 350f, 30, true, false, false, false
        );
        check("SO target range == 450", Math.abs(planner.computeTargetRange(soCruiser, FitPreset.BALANCED) - 450f) < 0.01f, "got " + planner.computeTargetRange(soCruiser, FitPreset.BALANCED));

        List<WeaponPlanner.SlotSpec> slots = Arrays.asList(
                new WeaponPlanner.SlotSpec("WS01", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null),
                new WeaponPlanner.SlotSpec("WS02", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null)
        );
        Set<String> both = new HashSet<String>(Arrays.asList("WS01", "WS02"));
        List<WeaponPlanner.WeaponCandidate> inv = Arrays.asList(
                // Only 1 copy of free cargo ACG, plus 2 copies of paid market ACG
                new WeaponPlanner.WeaponCandidate("acg#cargo", "acg", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE,
                        false, false, false, false, false, 450f, 220f, 250f, 180f, 0.82f, 10f, 0f, false, false, 1, both),
                new WeaponPlanner.WeaponCandidate("acg#market", "acg", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE,
                        false, false, false, false, false, 450f, 220f, 250f, 180f, 0.82f, 10f, 5000f, false, false, 2, both)
        );
        WeaponPlanner.WeaponPlanResult res = planner.plan(soCruiser, slots, inv, new AutofitProfile());
        check("First slot uses free cargo copy", "acg#cargo".equals(res.assignments.get("WS01").candidateKey), "got " + res.assignments.get("WS01").candidateKey);
        check("Second slot uses market copy after cargo depleted", "acg#market".equals(res.assignments.get("WS02").candidateKey), "got " + res.assignments.get("WS02").candidateKey);
    }

    private static void testFluxPlannerSustainBurstBalanced() {
        System.out.println("-- FluxPlanner Sustain / Burst / Balanced --");
        FluxPlanner planner = new FluxPlanner();
        // Cruiser with 35 unused OP, max 30 vents, max 30 caps
        FluxPlanner.FluxContext warship = new FluxPlanner.FluxContext(
                35, 0, 0, 30, 30, 400f, 8000f, 650f, 100f, 1.0f, false, false, false, 18, 18
        );

        FluxPlanner.FluxPlanResult sustain = planner.plan(warship, FitPreset.SUSTAIN);
        check("Sustain maxes vents first (30 vents, 5 caps)", sustain.ventsToAdd == 30 && sustain.capsToAdd == 5,
                "v=" + sustain.ventsToAdd + ", c=" + sustain.capsToAdd);
        check("Sustain does not add Distributor when OP < 18", sustain.postMaxFluxHullmods.isEmpty(), "mods=" + sustain.postMaxFluxHullmods);

        FluxPlanner.FluxPlanResult burst = planner.plan(warship, FitPreset.BURST);
        check("Burst maxes caps first (30 caps, 5 vents)", burst.capsToAdd == 30 && burst.ventsToAdd == 5,
                "v=" + burst.ventsToAdd + ", c=" + burst.capsToAdd);

        FluxPlanner.FluxPlanResult balanced = planner.plan(warship, FitPreset.BALANCED);
        check("Balanced warship favors vents > caps", balanced.ventsToAdd > balanced.capsToAdd,
                "v=" + balanced.ventsToAdd + ", c=" + balanced.capsToAdd);
        check("Balanced spends full 35 OP", balanced.totalOPSpent == 35 && balanced.remainingOP == 0,
                "spent=" + balanced.totalOPSpent);
    }

    private static void testFluxPlannerPhaseCarrierAndPostMaxMods() {
        System.out.println("-- FluxPlanner phase ship, carrier & post-max Flux Distributor/Coil --");
        FluxPlanner planner = new FluxPlanner();

        // Phase cruiser in Balanced preset should prioritize capacitors first (~65/35)
        FluxPlanner.FluxContext phase = new FluxPlanner.FluxContext(
                30, 0, 0, 30, 30, 300f, 9000f, 200f, 0f, 1.0f, true, false, false, 18, 18
        );
        FluxPlanner.FluxPlanResult phaseRes = planner.plan(phase, FitPreset.BALANCED);
        check("Balanced phase ship favors caps > vents", phaseRes.capsToAdd > phaseRes.ventsToAdd,
                "v=" + phaseRes.ventsToAdd + ", c=" + phaseRes.capsToAdd);

        // Pure carrier with low weapon flux in Balanced preset should favor caps > vents
        FluxPlanner.FluxContext carrier = new FluxPlanner.FluxContext(
                20, 0, 0, 30, 30, 350f, 7000f, 80f, 80f, 1.0f, false, true, false, 18, 18
        );
        FluxPlanner.FluxPlanResult carRes = planner.plan(carrier, FitPreset.BALANCED);
        check("Balanced pure carrier favors caps > vents", carRes.capsToAdd > carRes.ventsToAdd,
                "v=" + carRes.ventsToAdd + ", c=" + carRes.capsToAdd);

        // Frigate with abundant OP (40 OP, maxVents=10, maxCaps=10, distCost=8, coilCost=8)
        FluxPlanner.FluxContext richFrigate = new FluxPlanner.FluxContext(
                40, 0, 0, 10, 10, 150f, 2500f, 250f, 50f, 1.0f, false, false, false, 8, 8
        );
        FluxPlanner.FluxPlanResult richRes = planner.plan(richFrigate, FitPreset.SUSTAIN);
        check("Rich frigate maxes both vents (10) & caps (10)", richRes.ventsToAdd == 10 && richRes.capsToAdd == 10,
                "v=" + richRes.ventsToAdd + ", c=" + richRes.capsToAdd);
        check("Post-max Flux Distributor & Coil added only after maxing vents/caps",
                richRes.postMaxFluxHullmods.contains("fluxdistributor") && richRes.postMaxFluxHullmods.contains("fluxcoil"),
                "mods=" + richRes.postMaxFluxHullmods);
        check("Rich frigate OP accounting exact (10+10+8+8=36, rem=4)", richRes.totalOPSpent == 36 && richRes.remainingOP == 4,
                "spent=" + richRes.totalOPSpent + ", rem=" + richRes.remainingOP);
    }

    private static void testFluxPlannerEdgeCasesAndInvariants() {
        System.out.println("-- FluxPlanner edge cases & OP invariants --");
        FluxPlanner planner = new FluxPlanner();
        int[] opCases = {0, 1, 5, 17, 50, 120};
        for (FitPreset preset : FitPreset.values()) {
            for (int op : opCases) {
                FluxPlanner.FluxContext ctx = new FluxPlanner.FluxContext(
                        op, 2, 3, 10, 10, 200f, 3000f, 300f, 40f, 2.0f, false, false, true, 8, 8
                );
                FluxPlanner.FluxPlanResult r = planner.plan(ctx, preset);
                boolean ok = r.ventsToAdd >= 0 && r.capsToAdd >= 0
                        && (2 + r.ventsToAdd <= 10)
                        && (3 + r.capsToAdd <= 10)
                        && r.totalOPSpent <= op
                        && r.remainingOP >= 0
                        && (r.totalOPSpent + r.remainingOP == op);
                if (!ok) {
                    check("Invariant preset=" + preset + " op=" + op, false,
                            "v=" + r.ventsToAdd + " c=" + r.capsToAdd + " spent=" + r.totalOPSpent + " rem=" + r.remainingOP);
                    return;
                }
            }
        }
        check("All 18 preset x OP edge cases satisfy OP & max-vent/cap invariants", true, "");
    }

    private static void testExclusivePresetStateMachine() {
        System.out.println("-- Mutually exclusive preset state machine --");
        // Switching Sustain -> Burst (both checked while Sustain was last active)
        check("Sustain -> Burst switches to Burst",
                FitPreset.resolveExclusive(true, true, false, FitPreset.SUSTAIN) == FitPreset.BURST,
                "got=" + FitPreset.resolveExclusive(true, true, false, FitPreset.SUSTAIN));
        // Switching Burst -> Balanced
        check("Burst -> Balanced switches to Balanced",
                FitPreset.resolveExclusive(false, true, true, FitPreset.BURST) == FitPreset.BALANCED,
                "got=" + FitPreset.resolveExclusive(false, true, true, FitPreset.BURST));
        // Switching Balanced -> Sustain
        check("Balanced -> Sustain switches to Sustain",
                FitPreset.resolveExclusive(true, false, true, FitPreset.BALANCED) == FitPreset.SUSTAIN,
                "got=" + FitPreset.resolveExclusive(true, false, true, FitPreset.BALANCED));
        // All unchecked falls back to lastActive (or BALANCED if null)
        check("All unchecked keeps lastActive (Sustain)",
                FitPreset.resolveExclusive(false, false, false, FitPreset.SUSTAIN) == FitPreset.SUSTAIN,
                "got=" + FitPreset.resolveExclusive(false, false, false, FitPreset.SUSTAIN));
        check("All unchecked with null lastActive falls back to Balanced",
                FitPreset.resolveExclusive(false, false, false, null) == FitPreset.BALANCED,
                "got=" + FitPreset.resolveExclusive(false, false, false, null));
        // All 3 checked resolves deterministically to a newly checked preset (!= lastActive)
        check("All 3 checked when Balanced was active picks Sustain deterministically",
                FitPreset.resolveExclusive(true, true, true, FitPreset.BALANCED) == FitPreset.SUSTAIN,
                "got=" + FitPreset.resolveExclusive(true, true, true, FitPreset.BALANCED));
        // Exactly 1 checked always returns that preset
        check("Single checked (Burst) returns Burst",
                FitPreset.resolveExclusive(false, true, false, FitPreset.SUSTAIN) == FitPreset.BURST,
                "got=" + FitPreset.resolveExclusive(false, true, false, FitPreset.SUSTAIN));
    }

    private static void testDecisionReportFormattingAndCredits() {
        System.out.println("-- AutofitDecisionReport formatting, grouping & credit totals --");
        AutofitDecisionReport report = new AutofitDecisionReport();
        report.setHeader("ISS Enterprise (Eagle-class)", "Cruiser", "Sustain", "Custom Autofit", true);
        report.setOpSummary(132, 135);
        report.setPreservedSpecialHullmods(2);

        report.addInstalledHullmod("targetingunit", "Integrated Targeting Unit", 15, "User-selected");
        report.addInstalledHullmod("hardenedshieldemitter", "Hardened Shields", 15, "User-selected");
        report.addSkippedHullmod("safetyoverrides", "Safety Overrides", "Conflicts with targeting hullmod");

        report.addFittedWeapon("Heavy Needler", "Medium Ballistic", 12, AutofitDecisionReport.ItemSource.MARKET, 9000);
        report.addFittedWeapon("Heavy Needler", "Medium Ballistic", 12, AutofitDecisionReport.ItemSource.MARKET, 9000);
        report.addFittedWeapon("Hypervelocity Driver", "Medium Ballistic", 10, AutofitDecisionReport.ItemSource.CARGO, 0);
        report.addFittedWeapon("Phase Lance", "Medium Energy", 12, AutofitDecisionReport.ItemSource.STORAGE, 0);
        report.addFittedWeapon("Reaper-class Torpedo", "Small Missile", 5, AutofitDecisionReport.ItemSource.BLACK_MARKET, 4500);
        report.addFittedFighter("Broadsword Wing", "Bay", 8, AutofitDecisionReport.ItemSource.STORAGE, 0);

        report.setFluxSummary(28, 30, 10, 30, 620f, 180f, 880f, 12000f);

        check("Cargo count == 1", report.getCountBySource(AutofitDecisionReport.ItemSource.CARGO) == 1,
                "got=" + report.getCountBySource(AutofitDecisionReport.ItemSource.CARGO));
        check("Storage count == 2 (weapon + fighter)", report.getCountBySource(AutofitDecisionReport.ItemSource.STORAGE) == 2,
                "got=" + report.getCountBySource(AutofitDecisionReport.ItemSource.STORAGE));
        check("Market count == 2 & Market credits == 18,000",
                report.getCountBySource(AutofitDecisionReport.ItemSource.MARKET) == 2
                        && report.getCreditsBySource(AutofitDecisionReport.ItemSource.MARKET) == 18000,
                "cnt=" + report.getCountBySource(AutofitDecisionReport.ItemSource.MARKET)
                        + " cr=" + report.getCreditsBySource(AutofitDecisionReport.ItemSource.MARKET));
        check("Black Market count == 1 & credits == 4,500",
                report.getCountBySource(AutofitDecisionReport.ItemSource.BLACK_MARKET) == 1
                        && report.getCreditsBySource(AutofitDecisionReport.ItemSource.BLACK_MARKET) == 4500,
                "cr=" + report.getCreditsBySource(AutofitDecisionReport.ItemSource.BLACK_MARKET));
        check("Grand total credits == 22,500", report.getTotalCreditsSpent() == 22500,
                "got=" + report.getTotalCreditsSpent());

        String summary = report.formatCompactSummary();
        check("Summary groups 2x Heavy Needler with 18,000 cr",
                summary.contains("2x Heavy Needler (Medium Ballistic, 12 OP ea) - Bought from Market (18,000 cr)"),
                summary);
        check("Summary lists Cargo, Storage, Black Market, and skipped hullmod reason",
                summary.contains("1x Hypervelocity Driver") && summary.contains("- Cargo")
                        && summary.contains("1x Broadsword Wing") && summary.contains("- Storage")
                        && summary.contains("Bought from Black Market (4,500 cr)")
                        && summary.contains("Skipped Safety Overrides: Conflicts with targeting hullmod"),
                summary);
        check("Summary shows total credits 22,500 cr & 0 SP spent",
                summary.contains("Total Credits Spent: 22,500 cr") && summary.contains("0 SP spent"),
                summary);
        String tooltip = report.formatCompactTooltip();
        check("Compact tooltip summarizes ship, preset, credits, and vents/caps",
                tooltip.contains("ISS Enterprise") && tooltip.contains("Sustain")
                        && tooltip.contains("22,500 cr") && tooltip.contains("Vents 28/30"),
                tooltip);
    }

    private static void testHullmodPlannerDetailedReasons() {
        System.out.println("-- HullmodPlanner detailed skip & source reasons --");
        HullmodPlanner planner = new HullmodPlanner();
        AutofitProfile profile = new AutofitProfile();
        profile.setAutoMetaHullmods(false);
        profile.setKeepVanillaBaseline(false);

        Map<String, HullmodPlanner.HullmodInfo> catalog = new HashMap<String, HullmodPlanner.HullmodInfo>();
        catalog.put("targetingunit", new HullmodPlanner.HullmodInfo("targetingunit", 15, false, false, false, false, true, true));
        catalog.put("safetyoverrides", new HullmodPlanner.HullmodInfo("safetyoverrides", 15, false, false, false, false, true, true));
        catalog.put("heavyarmor", new HullmodPlanner.HullmodInfo("heavyarmor", 30, false, false, false, false, true, true));
        catalog.put("locked_mod", new HullmodPlanner.HullmodInfo("locked_mod", 10, false, false, false, false, true, false));

        HullmodPlanner.ShipHullContext ship = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.CRUISER, false, true, 0, false, 100, 25,
                Collections.<String>emptySet(), 0
        );

        HullmodPlanner.HullmodPlanResult res = planner.plan(
                ship, profile,
                Arrays.asList("targetingunit", "safetyoverrides", "heavyarmor", "locked_mod"),
                Collections.<String>emptyList(),
                catalog
        );

        check("1 hullmod installed with User-selected tag",
                res.installedDetails.size() == 1 && "User-selected".equals(res.installedDetails.get(0).sourceTag),
                "installed=" + res.installedDetails.size());
        check("2 user hullmods skipped with exact reasons (locked hullmod is ignored, not reported)",
                res.skippedUserHullmods.size() == 2,
                "skipped=" + res.skippedUserHullmods.size());
        check("Skip reasons capture SO conflict and Insufficient OP; locked_mod is ignored silently",
                res.skippedUserHullmods.get(0).reason.contains("Conflicts")
                        && res.skippedUserHullmods.get(1).reason.contains("Insufficient OP")
                        && res.ignoredLockedHullmods.equals(Collections.singletonList("locked_mod")),
                "r0=" + res.skippedUserHullmods.get(0).reason + " r1=" + res.skippedUserHullmods.get(1).reason
                        + " ignored=" + res.ignoredLockedHullmods);
    }

    private static void testHullmodCatalogHelper() {
        System.out.println("-- HullmodCatalogHelper description templates & sorting --");
        String formatted = HullmodCatalogHelper.formatDescriptionTemplate(
                "Increases weapon range by %s/%s/%s/%s%% and costs %s OP.",
                new String[]{"10", "20", "40", "60", "15"}
        );
        check("Formats %s and %% cleanly",
                "Increases weapon range by 10/20/40/60% and costs 15 OP.".equals(formatted),
                "got=" + formatted);

        String clipped = HullmodCatalogHelper.summarizeOneLine("Line one\n\nLine   two   is very long here", 20);
        check("summarizeOneLine collapses whitespace and truncates cleanly",
                clipped.equals("Line one Line two...") && clipped.length() <= 20,
                "got=" + clipped);

        Set<String> tags = new LinkedHashSet<String>(Arrays.asList("Shields", "Defensive", "Logistics"));
        check("formatUiTags sorts alphabetically",
                "Defensive, Logistics, Shields".equals(HullmodCatalogHelper.formatUiTags(tags)),
                "got=" + HullmodCatalogHelper.formatUiTags(tags));

        List<HullmodCatalogHelper.PickerEntry> entries = new ArrayList<HullmodCatalogHelper.PickerEntry>();
        entries.add(new HullmodCatalogHelper.PickerEntry("z_incompat", "Zebra Mod", "", 10, "", "", "", false, "No shields", false, false));
        entries.add(new HullmodCatalogHelper.PickerEntry("b_compat", "Beta Mod", "", 10, "", "", "", true, "", false, false));
        entries.add(new HullmodCatalogHelper.PickerEntry("a_selected", "Gamma Mod", "", 10, "", "", "", true, "", false, false));
        HullmodCatalogHelper.sortEntries(entries, new HashSet<String>(Collections.singletonList("a_selected")));
        check("sortEntries puts compatible selected first, then compatible alphabetical, then incompatible",
                "a_selected".equals(entries.get(0).id)
                        && "b_compat".equals(entries.get(1).id)
                        && "z_incompat".equals(entries.get(2).id),
                entries.get(0).id + "," + entries.get(1).id + "," + entries.get(2).id);
    }

    private static void testSpecializedPresetMetadataAndRadioExclusivity() {
        check("Core presets count is 3", FitPreset.CORE_PRESETS.size() == 3, "size=" + FitPreset.CORE_PRESETS.size());
        check("Specialized presets count is 6", FitPreset.SPECIALIZED_PRESETS.size() == 6, "size=" + FitPreset.SPECIALIZED_PRESETS.size());

        // Parsing all 9 LunaLib / display labels
        check("Parse Brawler", FitPreset.fromString("Brawler", FitPreset.BALANCED) == FitPreset.BRAWLER, "");
        check("Parse Sniper / Kite", FitPreset.fromString("Sniper / Kite", FitPreset.BALANCED) == FitPreset.SNIPER, "");
        check("Parse Missile Boat", FitPreset.fromString("Missile Boat", FitPreset.BALANCED) == FitPreset.MISSILE_BOAT, "");
        check("Parse PD Escort", FitPreset.fromString("PD Escort", FitPreset.BALANCED) == FitPreset.PD_ESCORT, "");
        check("Parse Glass Cannon", FitPreset.fromString("Glass Cannon", FitPreset.BALANCED) == FitPreset.GLASS_CANNON, "");
        check("Parse Scrapper (0 cr)", FitPreset.fromString("Scrapper (0 cr)", FitPreset.BALANCED) == FitPreset.SCRAPPER, "");

        // 9-way radio polling: clicking a new preset switches to it
        Map<FitPreset, Boolean> states = new LinkedHashMap<FitPreset, Boolean>();
        for (FitPreset p : FitPreset.values()) states.put(p, false);
        states.put(FitPreset.BALANCED, true);
        states.put(FitPreset.BRAWLER, true);
        check("9-way poll switches BALANCED -> BRAWLER",
                FitPreset.pollRadioSelection(states, FitPreset.BALANCED) == FitPreset.BRAWLER, "");

        // Clicking the already-active preset (making all false) keeps currentActive selected
        states.put(FitPreset.BALANCED, false);
        states.put(FitPreset.BRAWLER, false);
        check("9-way poll prevents 0 selected",
                FitPreset.pollRadioSelection(states, FitPreset.BRAWLER) == FitPreset.BRAWLER, "");

        // Vanilla 3-checkbox resolveExclusive does NOT clobber an active Specialized preset
        check("resolveExclusive preserves specialized preset when all 3 core boxes unchecked",
                FitPreset.resolveExclusive(false, false, false, FitPreset.SNIPER) == FitPreset.SNIPER, "");
        check("resolveExclusive switches to core preset when user ticks a core box",
                FitPreset.resolveExclusive(true, false, false, FitPreset.SNIPER) == FitPreset.SUSTAIN, "");
    }

    private static void testSpecializedBrawlerPreset() {
        WeaponPlanner wp = new WeaponPlanner();
        WeaponPlanner.ShipWeaponContext ship = new WeaponPlanner.ShipWeaponContext(
                HullmodPlanner.HullSizeCategory.CRUISER, 120, 100, 400f, 30, false, false, false, false
        );
        float range = wp.computeTargetRange(ship, FitPreset.BRAWLER);
        check("Brawler target range is 450-600u", range >= 450f && range <= 600f, "range=" + range);

        WeaponPlanner.SlotSpec slot = new WeaponPlanner.SlotSpec("s1", WeaponPlanner.SlotSize.MEDIUM,
                WeaponPlanner.SlotRole.PRIMARY, true, 0f, null);
        WeaponPlanner.WeaponCandidate closeKinetic = new WeaponPlanner.WeaponCandidate(
                "k1", "chaingun", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.KINETIC,
                false, false, false, false, false, 500f, 320f, 380f, 250f, 0.8f, 10f, 0f, false, false, 2, null);
        WeaponPlanner.WeaponCandidate longBeam = new WeaponPlanner.WeaponCandidate(
                "b1", "graviton", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.ENERGY,
                false, true, false, false, false, 1000f, 160f, 160f, 120f, 0.75f, 10f, 0f, false, false, 2, null);

        AutofitProfile prof = new AutofitProfile();
        prof.setPreset(FitPreset.BRAWLER);
        WeaponPlanner.WeaponPlanResult wres = wp.plan(ship, Collections.singletonList(slot),
                Arrays.asList(longBeam, closeKinetic), prof);
        check("Brawler picks close-in kinetic over long-range beam",
                wres.assignments.get("s1") == closeKinetic, "picked=" + wres.assignments.get("s1"));

        // HullmodPlanner: Brawler does not auto-force ITU on cruiser
        HullmodPlanner hp = new HullmodPlanner();
        HullmodPlanner.ShipHullContext hctx = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.CRUISER, false, true, 0, false, 120, 120,
                Collections.<String>emptySet(), 0);
        Map<String, HullmodPlanner.HullmodInfo> cat = new HashMap<String, HullmodPlanner.HullmodInfo>();
        cat.put(HullmodPlanner.ID_ITU, new HullmodPlanner.HullmodInfo(HullmodPlanner.ID_ITU, 15, false, false, false, false, true, true));
        HullmodPlanner.HullmodPlanResult hres = hp.plan(hctx, prof, Collections.<String>emptyList(), Collections.<String>emptyList(), cat);
        check("Brawler skips auto-ITU", !hres.hullmodsToInstall.contains(HullmodPlanner.ID_ITU), hres.hullmodsToInstall.toString());

        // FluxPlanner: 70/30 vents/caps
        FluxPlanner fp = new FluxPlanner();
        FluxPlanner.FluxContext fctx = new FluxPlanner.FluxContext(
                20, 0, 0, 30, 30, 300f, 6000f, 200f, 50f, 1f, false, false, false, 0, 0);
        FluxPlanner.FluxPlanResult fres = fp.plan(fctx, FitPreset.BRAWLER);
        check("Brawler flux is 70/30 vents/caps (14v/6c for 20 OP)",
                fres.ventsToAdd == 14 && fres.capsToAdd == 6, fres.ventsToAdd + "v/" + fres.capsToAdd + "c");
    }

    private static void testSpecializedSniperPreset() {
        WeaponPlanner wp = new WeaponPlanner();
        WeaponPlanner.ShipWeaponContext ship = new WeaponPlanner.ShipWeaponContext(
                HullmodPlanner.HullSizeCategory.DESTROYER, 80, 70, 250f, 20, false, true, false, false
        );
        float range = wp.computeTargetRange(ship, FitPreset.SNIPER);
        check("Sniper target range is >= 950u", range >= 950f, "range=" + range);

        // HullmodPlanner: Sniper recommends ITU & Advanced Optics even on a Destroyer
        HullmodPlanner hp = new HullmodPlanner();
        HullmodPlanner.ShipHullContext hctx = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.DESTROYER, false, true, 0, false, 80, 80,
                Collections.<String>emptySet(), 0);
        Map<String, HullmodPlanner.HullmodInfo> cat = new HashMap<String, HullmodPlanner.HullmodInfo>();
        cat.put(HullmodPlanner.ID_ITU, new HullmodPlanner.HullmodInfo(HullmodPlanner.ID_ITU, 8, false, false, false, false, true, true));
        cat.put(HullmodPlanner.ID_ADVANCED_OPTICS, new HullmodPlanner.HullmodInfo(HullmodPlanner.ID_ADVANCED_OPTICS, 10, false, false, false, false, true, true));
        AutofitProfile prof = new AutofitProfile();
        prof.setPreset(FitPreset.SNIPER);
        HullmodPlanner.HullmodPlanResult hres = hp.plan(hctx, prof, Collections.<String>emptyList(), Collections.<String>emptyList(), cat);
        check("Sniper recommends ITU on Destroyer", hres.hullmodsToInstall.contains(HullmodPlanner.ID_ITU), hres.hullmodsToInstall.toString());
        check("Sniper recommends Advanced Optics", hres.hullmodsToInstall.contains(HullmodPlanner.ID_ADVANCED_OPTICS), hres.hullmodsToInstall.toString());

        // FluxPlanner: vents-first
        FluxPlanner fp = new FluxPlanner();
        FluxPlanner.FluxContext fctx = new FluxPlanner.FluxContext(
                25, 0, 0, 20, 20, 250f, 4000f, 200f, 50f, 1f, false, false, false, 0, 0);
        FluxPlanner.FluxPlanResult fres = fp.plan(fctx, FitPreset.SNIPER);
        check("Sniper flux is vents-first (20v/5c)", fres.ventsToAdd == 20 && fres.capsToAdd == 5, fres.ventsToAdd + "v/" + fres.capsToAdd + "c");
    }

    private static void testSpecializedMissileBoatPreset() {
        HullmodPlanner hp = new HullmodPlanner();
        HullmodPlanner.ShipHullContext hctx = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.CRUISER, false, true, 0, false, 130, 130,
                Collections.<String>emptySet(), 0);
        Map<String, HullmodPlanner.HullmodInfo> cat = new HashMap<String, HullmodPlanner.HullmodInfo>();
        cat.put(HullmodPlanner.ID_MISSILE_RACKS, new HullmodPlanner.HullmodInfo(HullmodPlanner.ID_MISSILE_RACKS, 20, false, false, false, false, true, true));
        cat.put(HullmodPlanner.ID_ECCM, new HullmodPlanner.HullmodInfo(HullmodPlanner.ID_ECCM, 15, false, false, false, false, true, true));
        AutofitProfile prof = new AutofitProfile();
        prof.setPreset(FitPreset.MISSILE_BOAT);
        HullmodPlanner.HullmodPlanResult hres = hp.plan(hctx, prof, Collections.<String>emptyList(), Collections.<String>emptyList(), cat);
        check("Missile Boat recommends Expanded Missile Racks", hres.hullmodsToInstall.contains(HullmodPlanner.ID_MISSILE_RACKS), hres.hullmodsToInstall.toString());
        check("Missile Boat recommends ECCM Package", hres.hullmodsToInstall.contains(HullmodPlanner.ID_ECCM), hres.hullmodsToInstall.toString());

        // WeaponPlanner: fills missile slot before primary slot when OP is tight
        WeaponPlanner wp = new WeaponPlanner();
        WeaponPlanner.ShipWeaponContext ship = new WeaponPlanner.ShipWeaponContext(
                HullmodPlanner.HullSizeCategory.DESTROYER, 60, 22, 200f, 15, false, false, false, false);
        WeaponPlanner.SlotSpec primary = new WeaponPlanner.SlotSpec("p1", WeaponPlanner.SlotSize.MEDIUM,
                WeaponPlanner.SlotRole.PRIMARY, true, 0f, null);
        WeaponPlanner.SlotSpec missile = new WeaponPlanner.SlotSpec("m1", WeaponPlanner.SlotSize.MEDIUM,
                WeaponPlanner.SlotRole.MISSILE, true, 0f, null);
        WeaponPlanner.WeaponCandidate gun = new WeaponPlanner.WeaponCandidate(
                "g1", "autocannon", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.KINETIC,
                false, false, false, false, false, 700f, 200f, 220f, 180f, 0.9f, 10f, 0f, false, false, 1,
                Collections.singleton("p1"));
        WeaponPlanner.WeaponCandidate msl = new WeaponPlanner.WeaponCandidate(
                "m1c", "typhoon", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE,
                true, false, false, false, true, 1200f, 150f, 600f, 0f, 0f, 12f, 0f, false, false, 1,
                Collections.singleton("m1"));
        WeaponPlanner.WeaponPlanResult wres = wp.plan(ship, Arrays.asList(primary, missile), Arrays.asList(gun, msl), prof);
        check("Missile Boat prioritizes missile slot first under tight OP",
                wres.assignments.get("m1") == msl, "assignments=" + wres.assignments.keySet());

        // FluxPlanner: caps-first
        FluxPlanner fp = new FluxPlanner();
        FluxPlanner.FluxContext fctx = new FluxPlanner.FluxContext(
                25, 0, 0, 20, 20, 250f, 4000f, 150f, 50f, 1f, false, false, false, 0, 0);
        FluxPlanner.FluxPlanResult fres = fp.plan(fctx, FitPreset.MISSILE_BOAT);
        check("Missile Boat flux is caps-first (5v/20c)", fres.capsToAdd == 20 && fres.ventsToAdd == 5, fres.ventsToAdd + "v/" + fres.capsToAdd + "c");
    }

    private static void testSpecializedPdEscortPreset() {
        HullmodPlanner hp = new HullmodPlanner();
        HullmodPlanner.ShipHullContext hctx = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.DESTROYER, false, true, 0, false, 80, 80,
                Collections.<String>emptySet(), 0);
        Map<String, HullmodPlanner.HullmodInfo> cat = new HashMap<String, HullmodPlanner.HullmodInfo>();
        cat.put(HullmodPlanner.ID_PD_AI, new HullmodPlanner.HullmodInfo(HullmodPlanner.ID_PD_AI, 6, false, false, false, false, true, true));
        AutofitProfile prof = new AutofitProfile();
        prof.setPreset(FitPreset.PD_ESCORT);
        HullmodPlanner.HullmodPlanResult hres = hp.plan(hctx, prof, Collections.<String>emptyList(), Collections.<String>emptyList(), cat);
        check("PD Escort recommends Integrated PD AI", hres.hullmodsToInstall.contains(HullmodPlanner.ID_PD_AI), hres.hullmodsToInstall.toString());

        // WeaponPlanner: puts PD/flak in small/medium primary slots
        WeaponPlanner wp = new WeaponPlanner();
        WeaponPlanner.ShipWeaponContext ship = new WeaponPlanner.ShipWeaponContext(
                HullmodPlanner.HullSizeCategory.DESTROYER, 80, 60, 250f, 20, false, false, false, false);
        WeaponPlanner.SlotSpec medSlot = new WeaponPlanner.SlotSpec("m1", WeaponPlanner.SlotSize.MEDIUM,
                WeaponPlanner.SlotRole.PRIMARY, false, 0f, null);
        WeaponPlanner.WeaponCandidate flak = new WeaponPlanner.WeaponCandidate(
                "f1", "flak", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.FRAGMENTATION,
                false, false, true, false, false, 700f, 150f, 150f, 100f, 0.67f, 8f, 0f, false, false, 1, null);
        WeaponPlanner.WeaponCandidate rail = new WeaponPlanner.WeaponCandidate(
                "r1", "hvd", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.KINETIC,
                false, false, false, false, false, 1000f, 180f, 200f, 200f, 1.1f, 10f, 0f, false, false, 1, null);
        WeaponPlanner.WeaponPlanResult wres = wp.plan(ship, Collections.singletonList(medSlot), Arrays.asList(rail, flak), prof);
        check("PD Escort picks Flak PD in medium slot", wres.assignments.get("m1") == flak, "picked=" + wres.assignments.get("m1"));

        // FluxPlanner: 65/35 vents/caps
        FluxPlanner fp = new FluxPlanner();
        FluxPlanner.FluxContext fctx = new FluxPlanner.FluxContext(
                20, 0, 0, 20, 20, 250f, 4000f, 150f, 50f, 1f, false, false, false, 0, 0);
        FluxPlanner.FluxPlanResult fres = fp.plan(fctx, FitPreset.PD_ESCORT);
        check("PD Escort flux is 65/35 vents/caps (13v/7c)", fres.ventsToAdd == 13 && fres.capsToAdd == 7, fres.ventsToAdd + "v/" + fres.capsToAdd + "c");
    }

    private static void testSpecializedGlassCannonPreset() {
        WeaponPlanner wp = new WeaponPlanner();
        WeaponPlanner.ShipWeaponContext ship = new WeaponPlanner.ShipWeaponContext(
                HullmodPlanner.HullSizeCategory.CRUISER, 120, 100, 400f, 30, false, false, false, false);
        float gcReserve = wp.computeFluxReserveOP(ship, FitPreset.GLASS_CANNON);
        float balReserve = wp.computeFluxReserveOP(ship, FitPreset.BALANCED);
        check("Glass Cannon flux reserve is <= 5% of maxOP", gcReserve <= ship.maxOP * 0.05f && gcReserve < balReserve,
                "gc=" + gcReserve + ", bal=" + balReserve);

        // FluxPlanner: 50/50 on leftover OP
        FluxPlanner fp = new FluxPlanner();
        FluxPlanner.FluxContext fctx = new FluxPlanner.FluxContext(
                10, 0, 0, 30, 30, 400f, 8000f, 900f, 100f, 1f, false, false, false, 0, 0);
        FluxPlanner.FluxPlanResult fres = fp.plan(fctx, FitPreset.GLASS_CANNON);
        check("Glass Cannon flux splits leftover OP 50/50 (5v/5c)", fres.ventsToAdd == 5 && fres.capsToAdd == 5,
                fres.ventsToAdd + "v/" + fres.capsToAdd + "c");
    }

    private static void testSpecializedScrapperZeroSpendPreset() {
        WeaponPlanner wp = new WeaponPlanner();
        WeaponPlanner.ShipWeaponContext ship = new WeaponPlanner.ShipWeaponContext(
                HullmodPlanner.HullSizeCategory.CRUISER, 120, 100, 400f, 30, false, false, false, false);
        WeaponPlanner.SlotSpec slot = new WeaponPlanner.SlotSpec("s1", WeaponPlanner.SlotSize.LARGE,
                WeaponPlanner.SlotRole.PRIMARY, true, 0f, null);
        WeaponPlanner.WeaponCandidate paidSupergun = new WeaponPlanner.WeaponCandidate(
                "paid1", "plasma", WeaponPlanner.SlotSize.LARGE, WeaponPlanner.DamageCategory.ENERGY,
                false, false, false, false, false, 800f, 600f, 900f, 400f, 0.67f, 25f, 18000f, false, false, 1, null);
        WeaponPlanner.WeaponCandidate freeCargoGun = new WeaponPlanner.WeaponCandidate(
                "free1", "mark9", WeaponPlanner.SlotSize.LARGE, WeaponPlanner.DamageCategory.KINETIC,
                false, false, false, false, false, 800f, 280f, 320f, 220f, 0.78f, 18f, 0f, false, false, 1, null);

        AutofitProfile prof = new AutofitProfile();
        prof.setPreset(FitPreset.SCRAPPER);
        WeaponPlanner.WeaponPlanResult wres = wp.plan(ship, Collections.singletonList(slot),
                Arrays.asList(paidSupergun, freeCargoGun), prof);
        check("Scrapper rejects paid market weapon and picks free cargo weapon",
                wres.assignments.get("s1") == freeCargoGun, "picked=" + wres.assignments.get("s1"));

        // Report formatting check for Specialized category + Scrapper note
        AutofitDecisionReport rep = new AutofitDecisionReport();
        rep.setHeader("Hammerhead", "Destroyer", FitPreset.SCRAPPER.getDisplayName(), FitPreset.SCRAPPER.getCategoryLabel(),
                "Custom Autofit", true);
        rep.addNote("Scrapper (Zero-Spend): Market buying disabled");
        String summary = rep.formatCompactSummary();
        check("Report shows Specialized category", summary.contains("[Specialized]"), summary);
        check("Report shows Scrapper zero-spend note", summary.contains("Scrapper (Zero-Spend): Market buying disabled"), summary);
    }

    private static void testVanillaAutofitListRestored() throws Exception {
        System.out.println("-- v1.2.1 vanilla autofit checkbox list restored --");
        // No custom option-id constants remain on the plugin
        boolean hasOptConst = false;
        for (java.lang.reflect.Field f : CustomAutofitPlugin.class.getDeclaredFields()) {
            if (f.getName().startsWith("OPT_")) hasOptConst = true;
        }
        check("Plugin declares no custom OPT_* checkbox ids", !hasOptConst, "OPT_ constant still present");

        // Entry point for the custom solver is the overlay-driven method
        boolean hasRun = false;
        for (java.lang.reflect.Method m : CustomAutofitPlugin.class.getDeclaredMethods()) {
            if (m.getName().equals("runCustomFitFromOverlay")) hasRun = true;
        }
        check("runCustomFitFromOverlay(...) exists", hasRun, "missing");

        // PickerCallback exposes the vanilla Spend Free OP hook
        boolean hasSpend = false;
        for (java.lang.reflect.Method m : CustomAutofitPickerOverlay.PickerCallback.class.getDeclaredMethods()) {
            if (m.getName().equals("onSpendFreeOp")) hasSpend = true;
        }
        check("PickerCallback.onSpendFreeOp() removed in v1.4.0", !hasSpend, "still present");

        // Live plugin: option list identical to vanilla CoreAutofitPlugin, quick action text fixed
        try {
            CustomAutofitPlugin custom = new CustomAutofitPlugin(null);
            com.fs.starfarer.api.plugins.impl.CoreAutofitPlugin vanilla = new com.fs.starfarer.api.plugins.impl.CoreAutofitPlugin(null);
            List<String> a = new ArrayList<String>();
            for (com.fs.starfarer.api.plugins.AutofitPlugin.AutofitOption o : custom.getOptions()) a.add(o.id + "|" + o.text + "|" + o.checked);
            List<String> b = new ArrayList<String>();
            for (com.fs.starfarer.api.plugins.AutofitPlugin.AutofitOption o : vanilla.getOptions()) b.add(o.id + "|" + o.text + "|" + o.checked);
            check("getOptions() identical to vanilla (" + a.size() + " options)", a.equals(b), a + " vs " + b);
            check("getQuickActionText() is 'Hullmods & Fit...'", "Hullmods & Fit...".equals(custom.getQuickActionText()), custom.getQuickActionText());
            check("Quick action tooltip mentions Custom Autofit screen", custom.getQuickActionTooltip().contains("Custom Autofit"), "tooltip");
        } catch (Throwable t) {
            check("Instantiate CustomAutofitPlugin headless", false, String.valueOf(t));
        }
    }

    private static void testDryRunPreviewSnapshot() {
        System.out.println("-- v1.3.0 AutofitPreviewSnapshot dry-run preview --");
        HullmodPlanner hp = new HullmodPlanner();
        WeaponPlanner wp = new WeaponPlanner();
        FluxPlanner fp = new FluxPlanner();

        Map<String, HullmodPlanner.HullmodInfo> catalog = new LinkedHashMap<String, HullmodPlanner.HullmodInfo>();
        catalog.put(HullmodPlanner.ID_ITU, new HullmodPlanner.HullmodInfo(HullmodPlanner.ID_ITU, 15, false, false, false, false, true, true));
        catalog.put(HullmodPlanner.ID_ADVANCED_OPTICS, new HullmodPlanner.HullmodInfo(HullmodPlanner.ID_ADVANCED_OPTICS, 10, false, false, false, false, true, true));
        catalog.put("hardenedshieldemitter", new HullmodPlanner.HullmodInfo("hardenedshieldemitter", 15, false, false, false, true, true, true));

        HullmodPlanner.ShipHullContext hullCtx = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.CRUISER, false, true, 0, false,
                140, 140, new LinkedHashSet<String>(), 0
        );

        List<WeaponPlanner.SlotSpec> slots = Arrays.asList(
                new WeaponPlanner.SlotSpec("w1", WeaponPlanner.SlotSize.LARGE, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null),
                new WeaponPlanner.SlotSpec("w2", WeaponPlanner.SlotSize.LARGE, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null),
                new WeaponPlanner.SlotSpec("w3", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, false, 0f, null),
                new WeaponPlanner.SlotSpec("w4", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.POINT_DEFENSE, false, 90f, null)
        );

        Set<String> allLarge = new LinkedHashSet<String>(Arrays.asList("w1", "w2"));
        Set<String> allMed = new LinkedHashSet<String>(Collections.singletonList("w3"));
        Set<String> allSmall = new LinkedHashSet<String>(Collections.singletonList("w4"));

        WeaponPlanner.WeaponCandidate cargoGun = new WeaponPlanner.WeaponCandidate(
                "cargo_large", "mark9", WeaponPlanner.SlotSize.LARGE, WeaponPlanner.DamageCategory.KINETIC,
                false, false, false, false, false, 800f, 300f, 340f, 240f, 0.80f, 18f, 0f, false, false, 2, allLarge);
        WeaponPlanner.WeaponCandidate marketSniper = new WeaponPlanner.WeaponCandidate(
                "mkt_sniper", "hil", WeaponPlanner.SlotSize.LARGE, WeaponPlanner.DamageCategory.ENERGY,
                false, true, false, false, false, 1100f, 450f, 450f, 350f, 0.78f, 22f, 12000f, false, false, 2, allLarge);
        WeaponPlanner.WeaponCandidate bmSupergun = new WeaponPlanner.WeaponCandidate(
                "bm_plasma", "plasma", WeaponPlanner.SlotSize.LARGE, WeaponPlanner.DamageCategory.ENERGY,
                false, false, false, false, false, 700f, 620f, 900f, 520f, 0.84f, 28f, 18000f, true, false, 2, allLarge);
        WeaponPlanner.WeaponCandidate medGun = new WeaponPlanner.WeaponCandidate(
                "mkt_med", "heavymauler", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE,
                false, false, false, false, false, 1000f, 200f, 260f, 160f, 0.80f, 12f, 4500f, false, false, 2, allMed);
        WeaponPlanner.WeaponCandidate pdGun = new WeaponPlanner.WeaponCandidate(
                "cargo_pd", "vulcan", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.DamageCategory.FRAGMENTATION,
                false, false, true, false, false, 450f, 90f, 90f, 40f, 0.44f, 4f, 0f, false, false, 2, allSmall);

        List<WeaponPlanner.WeaponCandidate> candidates = Arrays.asList(cargoGun, marketSniper, bmSupergun, medGun, pdGun);
        Map<String, String> names = new LinkedHashMap<String, String>();
        names.put("mark9", "Mark IX Autocannon");
        names.put("hil", "High Intensity Laser");
        names.put("plasma", "Plasma Cannon");
        names.put("heavymauler", "Heavy Mauler");
        names.put("vulcan", "Vulcan Cannon");

        Map<String, AutofitDecisionReport.ItemSource> sources = new LinkedHashMap<String, AutofitDecisionReport.ItemSource>();
        sources.put("cargo_large", AutofitDecisionReport.ItemSource.CARGO);
        sources.put("mkt_sniper", AutofitDecisionReport.ItemSource.MARKET);
        sources.put("bm_plasma", AutofitDecisionReport.ItemSource.BLACK_MARKET);
        sources.put("mkt_med", AutofitDecisionReport.ItemSource.MARKET);
        sources.put("cargo_pd", AutofitDecisionReport.ItemSource.CARGO);

        // 1. Balanced preview with Market + Black Market enabled
        AutofitProfile balProf = new AutofitProfile();
        balProf.setPreset(FitPreset.BALANCED);
        balProf.setSelectedHullmods(Collections.singleton("hardenedshieldemitter"));
        AutofitPreviewSnapshot bal = AutofitPreviewSnapshot.computePureDryRun(
                hp, wp, fp, hullCtx, catalog, slots, candidates, names, sources,
                500f, 10000f, 150f, 30, 30, 15, 15, balProf, true, true, true);

        check("Balanced preview OP math exact (used + free == maxOP)",
                bal.usedOP + bal.freeOP == bal.maxOP && bal.usedOP == (bal.hullmodsOP + bal.weaponsOP + bal.fightersOP + bal.ventsOP + bal.capacitorsOP),
                "used=" + bal.usedOP + ", free=" + bal.freeOP + ", max=" + bal.maxOP);
        check("Balanced preview includes selected hullmod", bal.hullmodsOP >= 15 && !bal.plannedHullmods.isEmpty(), "hullmodsOP=" + bal.hullmodsOP);
        check("Balanced preview fits weapons and vents/caps", bal.totalWeaponCount >= 3 && (bal.vents + bal.capacitors) > 0,
                "weps=" + bal.totalWeaponCount + ", v=" + bal.vents + ", c=" + bal.capacitors);
        check("Balanced preview does not mutate input hullCtx.existingHullmods", hullCtx.existingHullmods.isEmpty(),
                "mutated=" + hullCtx.existingHullmods);

        // 2. Sniper preview recommends range hullmods and picks long-range weapons
        AutofitProfile sniperProf = new AutofitProfile();
        sniperProf.setPreset(FitPreset.SNIPER);
        AutofitPreviewSnapshot sniper = AutofitPreviewSnapshot.computePureDryRun(
                hp, wp, fp, hullCtx, catalog, slots, candidates, names, sources,
                500f, 10000f, 150f, 30, 30, 15, 15, sniperProf, true, false, true);
        check("Sniper preview OP math exact", sniper.usedOP + sniper.freeOP == sniper.maxOP, "used=" + sniper.usedOP);
        check("Sniper preview estimates positive Market cost when buying HIL/Mauler",
                sniper.totalCost == sniper.marketCost + sniper.blackMarketCost && sniper.blackMarketCost == 0,
                "mkt=" + sniper.marketCost + ", bm=" + sniper.blackMarketCost);

        // 3. Glass Cannon preview allows heavy weapon flux (over-fluxed status detected cleanly)
        AutofitProfile gcProf = new AutofitProfile();
        gcProf.setPreset(FitPreset.GLASS_CANNON);
        AutofitPreviewSnapshot gc = AutofitPreviewSnapshot.computePureDryRun(
                hp, wp, fp, hullCtx, catalog, slots, candidates, names, sources,
                300f, 8000f, 100f, 30, 30, 15, 15, gcProf, true, true, true);
        check("Glass Cannon preview OP math exact", gc.usedOP + gc.freeOP == gc.maxOP, "used=" + gc.usedOP);
        check("Glass Cannon preview evaluates FluxHealth accurately",
                gc.fluxHealth == AutofitPreviewSnapshot.evaluateFluxHealth(gc.fluxDissipation, gc.weaponFluxPerSec),
                "diss=" + gc.fluxDissipation + ", wepFlux=" + gc.weaponFluxPerSec + ", health=" + gc.fluxHealth);

        // 4. Scrapper preview forces 0 cr cost even when buyMarket & buyBlackMarket flags are true
        AutofitProfile scrapProf = new AutofitProfile();
        scrapProf.setPreset(FitPreset.SCRAPPER);
        AutofitPreviewSnapshot scrap = AutofitPreviewSnapshot.computePureDryRun(
                hp, wp, fp, hullCtx, catalog, slots, candidates, names, sources,
                500f, 10000f, 150f, 30, 30, 15, 15, scrapProf, true, true, true);
        check("Scrapper preview forces 0 cr total cost", scrap.totalCost == 0 && scrap.marketCost == 0 && scrap.blackMarketCost == 0,
                "cost=" + scrap.totalCost);
        check("Scrapper preview sets scrapperZeroSpend flag", scrap.scrapperZeroSpend, "flag=false");
        check("Scrapper preview still fits free cargo weapons", scrap.totalWeaponCount >= 2, "weps=" + scrap.totalWeaponCount);

        // 5. FluxHealth boundary checks
        check("FluxHealth COMFORTABLE when dissipation >= weapon flux",
                AutofitPreviewSnapshot.evaluateFluxHealth(600f, 550f) == AutofitPreviewSnapshot.FluxHealth.COMFORTABLE, "expected COMFORTABLE");
        check("FluxHealth SLIGHTLY_OVER when dissipation is 85% of weapon flux",
                AutofitPreviewSnapshot.evaluateFluxHealth(850f, 1000f) == AutofitPreviewSnapshot.FluxHealth.SLIGHTLY_OVER, "expected SLIGHTLY_OVER");
        check("FluxHealth HEAVILY_OVER when dissipation is 60% of weapon flux",
                AutofitPreviewSnapshot.evaluateFluxHealth(600f, 1000f) == AutofitPreviewSnapshot.FluxHealth.HEAVILY_OVER, "expected HEAVILY_OVER");

        // 6. PickerCallback.computePreview and RefitButtonInjector class checks
        boolean hasComputePreview = false;
        for (java.lang.reflect.Method m : CustomAutofitPickerOverlay.PickerCallback.class.getDeclaredMethods()) {
            if (m.getName().equals("computePreview")) hasComputePreview = true;
        }
        check("PickerCallback.computePreview(...) exists", hasComputePreview, "missing");
        check("RefitButtonInjector implements EveryFrameScript",
                com.fs.starfarer.api.EveryFrameScript.class.isAssignableFrom(RefitButtonInjector.class), "not EveryFrameScript");
    }

    private static void testApplySpendConfirmationGuard() {
        System.out.println("-- v1.3.0 Apply button 2-click spend confirmation guard --");
        AutofitPreviewSnapshot.ApplySpendGuard guard = new AutofitPreviewSnapshot.ApplySpendGuard();

        // 0 cr executes immediately on 1st click
        guard.reset(0);
        check("0 cr label shows Apply Custom Autofit (0 cr)",
                "Apply Custom Autofit (0 cr)".equals(guard.getButtonLabel(0)), guard.getButtonLabel(0));
        check("0 cr executes immediately on 1st click", guard.onApplyClicked(0), "expected immediate true");
        check("0 cr does not stay armed", !guard.isPendingSpendConfirm(), "still armed");

        // >0 cr arms on 1st click, executes on 2nd click
        guard.reset(12500);
        check(">0 cr initial label shows Apply & Buy (12,500 cr)",
                "Apply & Buy (12,500 cr)".equals(guard.getButtonLabel(12500)), guard.getButtonLabel(12500));
        check(">0 cr 1st click does NOT execute yet (arms)", !guard.onApplyClicked(12500), "expected false on 1st click");
        check(">0 cr isPendingSpendConfirm == true after 1st click", guard.isPendingSpendConfirm(), "not armed");
        check(">0 cr armed label shows Confirm Spend (12,500 cr)",
                "Confirm Spend (12,500 cr)".equals(guard.getButtonLabel(12500)), guard.getButtonLabel(12500));
        check(">0 cr 2nd click executes", guard.onApplyClicked(12500), "expected true on 2nd click");
        check(">0 cr disarms after 2nd click", !guard.isPendingSpendConfirm(), "still armed");

        // Auto-reset on any config change
        guard.reset(8000);
        check("Arm 8,000 cr", !guard.onApplyClicked(8000) && guard.isPendingSpendConfirm(), "arm failed");
        guard.reset(4500); // simulates preset/hullmod/toggle change
        check("Config change resets pendingSpendConfirm to false", !guard.isPendingSpendConfirm(), "did not reset");
        check("After reset, label returns to Apply & Buy (4,500 cr)",
                "Apply & Buy (4,500 cr)".equals(guard.getButtonLabel(4500)), guard.getButtonLabel(4500));
        check("After reset, 1st click arms again instead of executing", !guard.onApplyClicked(4500), "executed prematurely");
    }

    private static void testV131SandboxSafetyAndPreviewHolders() throws Exception {
        System.out.println("-- v1.3.1 ScriptClassLoader safety + rebuildable-panel holders + MethodHandle helper --");

        // 1. No mod class may link java.lang.reflect.* or java.io.File (Starsector's ScriptClassLoader rejects them)
        String[] classes = {
            "CustomAutofitModPlugin", "CustomAutofitCampaignPlugin", "CustomAutofitPlugin", "CustomAutofitPickerOverlay",
            "CustomAutofitPickerOverlay$PickerCallback", "RefitButtonInjector", "DirectRefitDelegate", "SafeInvoke",
            "ProfileStore", "AutofitProfile", "AutofitPreviewSnapshot", "AutofitDecisionReport", "HullmodCatalogHelper", "HullmodTagFilter",
            "HullmodPlanner", "WeaponPlanner", "FluxPlanner", "FitPreset", "PickerText",
            "WeaponGroupPlanner", "OfficerSkillAdvisor", "FighterRolePreference", "HullRecipeStore"
        };
        boolean anyBlocked = false;
        StringBuilder offenders = new StringBuilder();
        for (String c : classes) {
            java.io.InputStream in = CustomAutofitTestSuite.class.getResourceAsStream("/com/makethefuture/customautofit/" + c + ".class");
            if (in == null) {
                offenders.append(c).append("(missing) ");
                anyBlocked = true;
                continue;
            }
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            String raw = new String(bos.toByteArray(), "ISO-8859-1");
            if (raw.contains("java/lang/reflect/") && !raw.contains("java/lang/reflect/AnnotatedElement")) {
                offenders.append(c).append(" ");
                anyBlocked = true;
            }
            if (raw.contains("java/io/File") && !raw.contains("java/io/FileNotFound")) {
                offenders.append(c).append("(io.File) ");
                anyBlocked = true;
            }
        }
        check("No mod class links java.lang.reflect.* / java.io.File", !anyBlocked, offenders.toString());

        // 2. SafeInvoke MethodHandle helper works on public methods and tolerates missing ones
        java.lang.invoke.MethodHandle len = SafeInvoke.virtual(String.class, "length", int.class);
        check("SafeInvoke.virtual resolves String.length", len != null, "null handle");
        Object l = SafeInvoke.call(len, "hello");
        check("SafeInvoke.call returns result", Integer.valueOf(5).equals(l), String.valueOf(l));
        check("SafeInvoke.virtual returns null for missing method", SafeInvoke.virtual(String.class, "nope", int.class) == null, "expected null");
        check("SafeInvoke.call(null handle) is null-safe", SafeInvoke.call(null, "x") == null, "expected null");
        java.lang.invoke.MethodHandle valueOf = SafeInvoke.staticStringString(Boolean.class, "nonexistent", Boolean.class, boolean.class);
        check("SafeInvoke.staticStringString returns null for missing method", valueOf == null, "expected null");
        java.lang.invoke.MethodHandle ctor = SafeInvoke.constructor(StringBuilder.class, String.class);
        check("SafeInvoke.constructor resolves StringBuilder(String)", ctor != null && "ab".contentEquals((CharSequence) SafeInvoke.call(ctor, "ab")), "ctor failed");
        check("SafeInvoke.classOrNull returns null for unknown class", SafeInvoke.classOrNull("com.nope.Missing") == null, "expected null");
        check("RefitButtonInjector uses unobfuscated FleetMember/Ship/HullVariantSpec (zero hardcoded obfuscated class names)",
                "com.fs.starfarer.campaign.fleet.FleetMember".equals(RefitButtonInjector.FLEET_MEMBER_CLASS)
                        && "com.fs.starfarer.combat.entities.Ship".equals(RefitButtonInjector.SHIP_CLASS)
                        && "com.fs.starfarer.loading.specs.HullVariantSpec".equals(RefitButtonInjector.VARIANT_SPEC_CLASS),
                "unexpected base classes");

        // 3. Every rebuilt region of the picker overlay is wrapped in its own removable holder panel
        java.util.Set<String> fields = new java.util.HashSet<String>();
        for (java.lang.reflect.Field f : CustomAutofitPickerOverlay.class.getDeclaredFields()) fields.add(f.getName());
        check("Overlay has previewHolder/listHolder/applyHolder (no ghosted labels on rebuild)",
                fields.contains("previewHolder") && fields.contains("listHolder") && fields.contains("applyHolder"), fields.toString());
    }


    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    private static void testV144PreviewZoomPan() throws Exception {
        System.out.println("-- v1.4.4 ship preview zoom / pan (PreviewViewportState) --");
        PreviewViewportState v = new PreviewViewportState();
        check("Viewport starts at zoom 1, pan 0,0", v.getZoom() == 1f && v.getPanX() == 0f && v.getPanY() == 0f && !v.isDragging(), "init");
        check("MIN_ZOOM 1.0 and MAX_ZOOM 5.0", PreviewViewportState.MIN_ZOOM == 1f && PreviewViewportState.MAX_ZOOM == 5f, "limits");
        v.setExtents(400f, 200f, 360f, 120f);

        v.zoomAt(-3, 0f, 0f);
        check("Zooming out at 1.0x stays at 1.0x", v.getZoom() == 1f && v.getPanX() == 0f, "zoom=" + v.getZoom());
        v.zoomAt(1, 0f, 0f);
        check("One wheel notch in multiplies zoom by 1.20", near(v.getZoom(), 1.2f), "zoom=" + v.getZoom());
        v.zoomAt(1, 0f, 0f);
        check("Two notches in = 1.44x", near(v.getZoom(), 1.44f), "zoom=" + v.getZoom());
        v.zoomAt(-1, 0f, 0f);
        check("A notch out undoes a notch in", near(v.getZoom(), 1.2f), "zoom=" + v.getZoom());
        v.zoomAt(100, 0f, 0f);
        check("Zoom in is clamped to MAX_ZOOM", v.getZoom() == PreviewViewportState.MAX_ZOOM, "zoom=" + v.getZoom());
        v.zoomAt(-100, 0f, 0f);
        check("Zoom out is clamped to MIN_ZOOM and re-centres", v.getZoom() == 1f && v.getPanX() == 0f && v.getPanY() == 0f, "zoom=" + v.getZoom() + " pan=" + v.getPanX());
        check("Zoom 1.0 is not 'zoomed in'", !v.isZoomedIn(), "zoomedIn");

        // Cursor anchored: the ship point under the cursor must not move on screen
        v.reset();
        v.setExtents(400f, 200f, 360f, 120f);
        float cdx = 120f, cdy = 30f;
        v.zoomAt(2, cdx, cdy);
        float z1 = v.getZoom();
        float shipPx = (cdx - v.getPanX()) / z1, shipPy = (cdy - v.getPanY()) / z1;
        check("First cursor-anchored zoom keeps the point under the cursor (ship point = cursor at 1.0x)", near(shipPx, cdx) && near(shipPy, cdy), shipPx + "," + shipPy);
        float beforeX = (-80f - v.getPanX()) / v.getZoom(), beforeY = (40f - v.getPanY()) / v.getZoom();
        v.zoomAt(2, -80f, 40f);
        float afterX = (-80f - v.getPanX()) / v.getZoom(), afterY = (40f - v.getPanY()) / v.getZoom();
        check("Second zoom elsewhere keeps that ship point stationary under the cursor", near(afterX, beforeX) && near(afterY, beforeY), afterX + " vs " + beforeX);
        PreviewViewportState right = new PreviewViewportState();
        right.setExtents(400f, 200f, 360f, 120f);
        right.zoomAt(1, 100f, 0f);
        check("Zooming toward a cursor right of centre pans the ship left", right.getPanX() < 0f, "pan=" + right.getPanX());

        // Pan & clamp
        v.reset();
        v.setExtents(400f, 200f, 360f, 120f);
        v.beginDrag(10f, 10f);
        v.dragTo(60f, 40f);
        check("Dragging at 1.0x never moves the ship (pan stays centred)", v.getPanX() == 0f && v.getPanY() == 0f, v.getPanX() + "," + v.getPanY());
        v.endDrag();
        v.zoomAt(5, 0f, 0f);
        check("5 notches in is 1.2^5 zoom", near(v.getZoom(), (float) Math.pow(1.2, 5)), "zoom=" + v.getZoom());
        v.beginDrag(0f, 0f);
        v.dragTo(30f, -20f);
        check("Drag delta applies to pan (right/up positive)", near(v.getPanX(), 30f) && near(v.getPanY(), -20f), v.getPanX() + "," + v.getPanY());
        v.dragTo(25f, -10f);
        check("Second drag step is relative to the last cursor position", near(v.getPanX(), 25f) && near(v.getPanY(), -10f), v.getPanX() + "," + v.getPanY());
        v.dragTo(100000f, 100000f);
        check("Pan X is clamped to maxPanX", near(v.getPanX(), v.maxPanX()) && v.maxPanX() > 0f, v.getPanX() + " max " + v.maxPanX());
        check("Pan Y is clamped to maxPanY", near(v.getPanY(), v.maxPanY()) && v.maxPanY() > 0f, v.getPanY() + " max " + v.maxPanY());
        check("Ship can never be dragged fully out of view",
                v.getPanX() - v.getZoom() * 180f < 200f && v.getPanY() - v.getZoom() * 60f < 100f, "pan too large");
        v.dragTo(-100000f, -100000f);
        check("Pan clamps on the negative side too", near(v.getPanX(), -v.maxPanX()) && near(v.getPanY(), -v.maxPanY()), v.getPanX() + "," + v.getPanY());
        v.endDrag();
        v.dragTo(0f, 0f);
        check("Cursor movement without a drag does not pan", near(v.getPanX(), -v.maxPanX()), "pan");
        v.zoomAt(-100, 0f, 0f);
        check("Zooming back out to 1.0x resets the pan to centre", v.getZoom() == 1f && v.getPanX() == 0f && v.getPanY() == 0f, v.getPanX() + "," + v.getPanY());

        // Double click / reset
        v.reset();
        v.setExtents(400f, 200f, 360f, 120f);
        v.zoomAt(4, 50f, 10f);
        check("Zoomed in before reset", v.isZoomedIn(), "zoom");
        boolean first = v.onLeftDown(100f, 100f, 1000L);
        check("First click starts a drag, not a reset", !first && v.isDragging() && v.isZoomedIn(), "first");
        v.endDrag();
        boolean slow = v.onLeftDown(100f, 100f, 1400L);
        check("Second click after >300 ms is not a double click", !slow && v.isZoomedIn(), "slow");
        v.endDrag();
        boolean far = v.onLeftDown(120f, 100f, 1500L);
        check("Second click >6 px away is not a double click", !far && v.isZoomedIn(), "far");
        v.endDrag();
        boolean dbl = v.onLeftDown(122f, 101f, 1700L);
        check("Two clicks within 300 ms and 6 px reset the view", dbl && v.getZoom() == 1f && v.getPanX() == 0f && v.getPanY() == 0f && !v.isDragging(), "dbl");
        v.zoomAt(3, 10f, 10f);
        v.beginDrag(1f, 1f);
        v.reset();
        check("reset() restores 1.0 / 0 / 0 and ends any drag", v.getZoom() == 1f && v.getPanX() == 0f && v.getPanY() == 0f && !v.isDragging(), "reset");

        // Hit test + scissor
        check("contains(): inside, edges and outside", PreviewViewportState.contains(10f, 20f, 100f, 50f, 60f, 40f)
                && PreviewViewportState.contains(10f, 20f, 100f, 50f, 10f, 20f) && PreviewViewportState.contains(10f, 20f, 100f, 50f, 110f, 70f)
                && !PreviewViewportState.contains(10f, 20f, 100f, 50f, 9f, 40f) && !PreviewViewportState.contains(10f, 20f, 100f, 50f, 60f, 71f), "contains");
        int[] s1 = PreviewViewportState.scissorRect(100f, 50f, 300f, 150f, 1f);
        check("Scissor at 1.0x is the frame interior (1 px inset)", s1[0] == 101 && s1[1] == 51 && s1[2] == 298 && s1[3] == 148, java.util.Arrays.toString(s1));
        int[] s2 = PreviewViewportState.scissorRect(100.5f, 50.25f, 300f, 150f, 2f);
        check("Scissor on a 2.0x HiDPI display uses framebuffer pixels (edges rounded inward)",
                s2[0] == 203 && s2[1] == 103 && s2[2] == 596 && s2[3] == 295, java.util.Arrays.toString(s2));
        int[] s3 = PreviewViewportState.scissorRect(0f, 0f, 1f, 1f, 1f);
        check("Scissor of a tiny panel never has negative size", s3[2] == 0 && s3[3] == 0, java.util.Arrays.toString(s3));
        int[] inter = PreviewViewportState.intersectScissor(new int[] {0, 0, 100, 100}, new int[] {50, 60, 100, 100});
        check("Scissor intersection narrows to the overlap", inter[0] == 50 && inter[1] == 60 && inter[2] == 50 && inter[3] == 40, java.util.Arrays.toString(inter));
        int[] none = PreviewViewportState.intersectScissor(new int[] {0, 0, 10, 10}, new int[] {20, 20, 10, 10});
        check("Disjoint scissors intersect to empty", none[2] == 0 && none[3] == 0, java.util.Arrays.toString(none));

        // Source wiring
        String overlay = readText("src/com/makethefuture/customautofit/CustomAutofitPickerOverlay.java");
        check("Overlay handles wheel / LMB / RMB preview input before consuming mouse events",
                overlay.contains("handlePreviewInput(event)") && overlay.contains("isMouseScrollEvent()") && overlay.contains("isRMBDownEvent()")
                        && overlay.indexOf("handlePreviewInput(event)) continue") < overlay.indexOf("event.isMouseDownEvent() || event.isMouseUpEvent()"), "wiring");
        check("Overlay clips preview with glScissor using getScreenScaleMult and restores GL_SCISSOR_BIT",
                overlay.contains("GL11.glScissor(") && overlay.contains("getScreenScaleMult()") && overlay.contains("GL11.GL_SCISSOR_BIT"), "scissor");
        check("Overlay draws ship at baseScale * zoom around the panned centre",
                overlay.contains("baseScale * zoom") && overlay.contains("previewView.getPanX()"), "scale");
        check("Preview hint wording has no developer jargon", PickerText.PREVIEW_HINT.equals("Scroll: Zoom  |  Drag: Pan  |  Right-click: Reset"), "hint");
    }

    private static void testV144BuiltInWeaponGroups() throws Exception {
        System.out.println("-- v1.4.4 Smart Weapon Groups include built-in weapons (twin Thermal Pulse Cannons) --");
        com.fs.starfarer.api.combat.WeaponAPI.WeaponType BAL = com.fs.starfarer.api.combat.WeaponAPI.WeaponType.BALLISTIC;
        com.fs.starfarer.api.combat.WeaponAPI.WeaponType ENE = com.fs.starfarer.api.combat.WeaponAPI.WeaponType.ENERGY;
        com.fs.starfarer.api.combat.WeaponAPI.WeaponType MIS = com.fs.starfarer.api.combat.WeaponAPI.WeaponType.MISSILE;
        com.fs.starfarer.api.combat.DamageType KIN = com.fs.starfarer.api.combat.DamageType.KINETIC;
        com.fs.starfarer.api.combat.DamageType HE = com.fs.starfarer.api.combat.DamageType.HIGH_EXPLOSIVE;
        com.fs.starfarer.api.combat.DamageType FRAG = com.fs.starfarer.api.combat.DamageType.FRAGMENTATION;
        com.fs.starfarer.api.combat.DamageType ENDMG = com.fs.starfarer.api.combat.DamageType.ENERGY;
        // Onslaught-like: kinetic gun, HE gun, missile, PD, and two identical built-in Thermal Pulse Cannons
        List<WeaponGroupPlanner.WeaponSlotInfo> onslaught = Arrays.asList(
                new WeaponGroupPlanner.WeaponSlotInfo("WS 001", BAL, KIN, false, false, 15, "mark9", false),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 002", BAL, HE, false, false, 14, "hveldriver", false),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 003", MIS, HE, false, true, 12, "harpoon", false),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 004", BAL, FRAG, true, false, 4, "vulcan", false),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 010", ENE, ENDMG, false, false, 0, "tpc", true),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 011", ENE, ENDMG, false, false, 0, "tpc", true)
        );
        List<WeaponGroupPlanner.PlannedGroup> g = WeaponGroupPlanner.plan(onslaught);
        int tpcGroups = 0;
        WeaponGroupPlanner.PlannedGroup tpcGroup = null;
        for (WeaponGroupPlanner.PlannedGroup pg : g) {
            if (pg.slotIds.contains("WS 010") || pg.slotIds.contains("WS 011")) {
                tpcGroups++;
                tpcGroup = pg;
            }
        }
        check("Twin built-in Thermal Pulse Cannons land in exactly ONE group", tpcGroups == 1, "groups=" + tpcGroups);
        check("Both tpc slots are in that same group", tpcGroup != null && tpcGroup.slotIds.contains("WS 010") && tpcGroup.slotIds.contains("WS 011"), String.valueOf(tpcGroup));
        check("tpc group is LINKED autofire", tpcGroup != null && tpcGroup.type == com.fs.starfarer.api.loading.WeaponGroupType.LINKED && tpcGroup.autofire, String.valueOf(tpcGroup));
        check("Still only 4 tactical groups (Kinetic, HE/Energy, Missiles, PD) - no trailing 5th / 6th group", g.size() == 4, "size=" + g.size());
        check("Kinetic, Missile and PD groups are unchanged by the built-ins",
                g.get(0).slotIds.equals(Arrays.asList("WS 001")) && g.get(2).slotIds.equals(Arrays.asList("WS 003"))
                        && g.get(3).slotIds.equals(Arrays.asList("WS 004")) && g.get(3).autofire, g.toString());
        check("Every fitted slot appears in exactly one group", countSlots(g) == 6, "slots=" + countSlots(g));

        // Identical weapons are adjacent even when the slot order interleaves them with a different weapon
        List<WeaponGroupPlanner.WeaponSlotInfo> interleaved = Arrays.asList(
                new WeaponGroupPlanner.WeaponSlotInfo("WS 001", ENE, ENDMG, false, false, 0, "tpc", true),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 002", BAL, HE, false, false, 14, "hveldriver", false),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 003", ENE, ENDMG, false, false, 0, "tpc", true)
        );
        List<WeaponGroupPlanner.PlannedGroup> ig = WeaponGroupPlanner.plan(interleaved);
        check("Identical weapons are kept side by side in the group (tpc, tpc, then the other weapon)",
                ig.size() == 1 && ig.get(0).slotIds.equals(Arrays.asList("WS 001", "WS 003", "WS 002")), ig.toString());

        // Duplicate slot ids are only planned once; the legacy 6-arg constructor still works
        List<WeaponGroupPlanner.WeaponSlotInfo> dup = Arrays.asList(
                new WeaponGroupPlanner.WeaponSlotInfo("WS 001", BAL, KIN, false, false, 10),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 001", BAL, KIN, false, false, 10),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 002", BAL, KIN, false, false, 10)
        );
        check("Duplicate slot ids are planned once", countSlots(WeaponGroupPlanner.plan(dup)) == 2, "dup");
        String planner = readText("src/com/makethefuture/customautofit/WeaponGroupPlanner.java");
        check("applyToVariant reads hull built-in weapons", planner.contains("getBuiltInWeapons()") && planner.contains("builtInSlot"), "built-ins");
    }

    private static int countSlots(List<WeaponGroupPlanner.PlannedGroup> groups) {
        int n = 0;
        for (WeaponGroupPlanner.PlannedGroup pg : groups) n += pg.slotIds.size();
        return n;
    }


    private static HullmodCatalogHelper.PickerEntry tagEntry(String id, boolean applicable, boolean builtIn, String... tags) {
        return new HullmodCatalogHelper.PickerEntry(id, id, "", 10, "", "", "", applicable, applicable ? "" : "No", builtIn, false,
                java.util.Arrays.asList(tags));
    }

    private static List<String> pillLabels(List<HullmodTagFilter.Pill> pills) {
        List<String> out = new ArrayList<String>();
        for (HullmodTagFilter.Pill p : pills) out.add(p.text());
        return out;
    }

    private static List<String> ids(List<HullmodCatalogHelper.PickerEntry> list) {
        List<String> out = new ArrayList<String>();
        for (HullmodCatalogHelper.PickerEntry e : list) out.add(e.id);
        return out;
    }

    private static boolean noOverlap(HullmodTagFilter.Slot[] slots, float gap) {
        for (int i = 1; i < slots.length; i++) {
            if (slots[i].row == slots[i - 1].row && slots[i].x < slots[i - 1].x + slots[i - 1].width + gap - 0.01f) return false;
        }
        return true;
    }

    private static void testV145HullmodTagFilter() throws Exception {
        System.out.println("-- v1.4.5 vanilla-style hullmod tag filter (HullmodTagFilter) --");
        List<HullmodCatalogHelper.PickerEntry> es = new ArrayList<HullmodCatalogHelper.PickerEntry>();
        es.add(tagEntry("heavyarmor", true, false, "Defenses"));
        es.add(tagEntry("hardenedshields", true, false, "Defenses", "Shields"));
        es.add(tagEntry("unstable_injector", true, false, "Engines"));
        es.add(tagEntry("auxiliarythrusters", true, false, "Engines"));
        es.add(tagEntry("expanded_deck_crew", true, false, "Logistics"));
        es.add(tagEntry("ballistic_rangefinder", true, false, "Weapons"));
        es.add(tagEntry("safetyoverrides", true, false, "Special", "Weapons"));
        es.add(tagEntry("converted_hangar", true, false, "Requires Dock", "Special"));
        es.add(tagEntry("zeta_modded", true, false, "Zeta Tech"));
        es.add(tagEntry("alpha_modded", true, false, "alpha tech", "Engines"));
        es.add(tagEntry("incompat_engine", false, false, "Engines", "Incompatible Only"));
        es.add(tagEntry("builtin_defense", true, true, "Defenses"));
        es.add(tagEntry("untagged", true, false));
        Set<String> none = new HashSet<String>();

        // Tag collection + vanilla ordering
        List<HullmodTagFilter.Pill> tp = HullmodTagFilter.collectTagPills(es, false);
        List<String> labels = new ArrayList<String>();
        for (HullmodTagFilter.Pill p : tp) labels.add(p.label);
        check("Tag pills follow vanilla order then modded alphabetically",
                labels.equals(Arrays.asList("Defenses", "Engines", "Logistics", "Weapons", "Special", "Requires Dock",
                        "alpha tech", "Shields", "Zeta Tech")), "labels=" + labels);
        check("Vanilla order constant is Defenses, Engines, Logistics, Weapons, Special, Requires Dock",
                Arrays.asList(HullmodTagFilter.VANILLA_TAG_ORDER).equals(
                        Arrays.asList("Defenses", "Engines", "Logistics", "Weapons", "Special", "Requires Dock")), "order");
        check("Tag pill counts (Defenses 3 incl. built-in, Engines 3, Weapons 2, Special 2)",
                pillLabels(tp).containsAll(Arrays.asList("Defenses (3)", "Engines (3)", "Logistics (1)", "Weapons (2)",
                        "Special (2)", "Requires Dock (1)", "Shields (1)")), "pills=" + pillLabels(tp));
        check("Untagged hullmods never create a pill", !labels.contains("") && tp.size() == 9, "size=" + tp.size());
        check("Incompatible-only tag is hidden while Show Incompatible is off", !labels.contains("Incompatible Only"), "labels=" + labels);

        // Full pill row: All, Selected, tags
        List<HullmodTagFilter.Pill> row = HullmodTagFilter.buildPills(es, false, none);
        check("Pill row starts with All (N) then Selected (M)",
                row.get(0).text().equals("All (12)") && row.get(1).text().equals("Selected (0)"), "row=" + pillLabels(row));
        check("All pill filter id is the ALL sentinel and Selected pill id is the SELECTED sentinel",
                row.get(0).filterId.equals(HullmodTagFilter.ALL) && row.get(1).filterId.equals(HullmodTagFilter.SELECTED), "ids");

        // Empty / degenerate inputs
        check("No entries -> no tag pills, All (0)", HullmodTagFilter.collectTagPills(new ArrayList<HullmodCatalogHelper.PickerEntry>(), true).isEmpty()
                && HullmodTagFilter.buildPills(null, false, null).get(0).text().equals("All (0)"), "empty");
        List<HullmodCatalogHelper.PickerEntry> blankTags = new ArrayList<HullmodCatalogHelper.PickerEntry>();
        blankTags.add(tagEntry("blanky", true, false, "", "   ", "Engines", "engines", " ENGINES "));
        List<HullmodTagFilter.Pill> bt = HullmodTagFilter.collectTagPills(blankTags, false);
        check("Blank tags are ignored and duplicate spellings count once per hullmod",
                bt.size() == 1 && bt.get(0).text().equals("Engines (1)"), "pills=" + pillLabels(bt));
        check("Legacy PickerEntry constructor derives tags from the summary",
                new HullmodCatalogHelper.PickerEntry("x", "X", "", 1, "Defenses, Engines", "", "", true, "", false, false).uiTags
                        .equals(Arrays.asList("Defenses", "Engines")), "legacy");

        // Filtering: All
        check("All shows every visible hullmod (incompatible hidden)", ids(HullmodTagFilter.filter(es, false, none, HullmodTagFilter.ALL)).size() == 12
                && !ids(HullmodTagFilter.filter(es, false, none, HullmodTagFilter.ALL)).contains("incompat_engine"), "all");
        check("All with Show Incompatible includes the incompatible mod", HullmodTagFilter.filter(es, true, none, HullmodTagFilter.ALL).size() == 13, "all+incompat");
        check("null / blank filter behaves as All", HullmodTagFilter.filter(es, false, none, null).size() == 12
                && HullmodTagFilter.filter(es, false, none, "  ").size() == 12, "null");

        // Filtering: tags, case-insensitive and trimmed
        List<String> eng = ids(HullmodTagFilter.filter(es, false, none, "Engines"));
        check("Engines filter returns the 3 compatible engine hullmods",
                eng.size() == 3 && eng.contains("unstable_injector") && eng.contains("auxiliarythrusters") && eng.contains("alpha_modded"), "eng=" + eng);
        check("Tag filter is case-insensitive", HullmodTagFilter.filter(es, false, none, "eNgInEs").size() == 3, "case");
        check("Tag filter is trimmed", HullmodTagFilter.filter(es, false, none, "  engines\t").size() == 3, "trim");
        check("Tag filter by normalized pill id works", HullmodTagFilter.filter(es, false, none, tp.get(1).filterId).size() == 3, "id");
        check("Multi-tag hullmod shows under each of its tags",
                ids(HullmodTagFilter.filter(es, false, none, "Special")).contains("safetyoverrides")
                        && ids(HullmodTagFilter.filter(es, false, none, "Weapons")).contains("safetyoverrides"), "multi");
        check("Requires Dock filter matches the multi-word tag", ids(HullmodTagFilter.filter(es, false, none, "requires dock")).equals(
                Arrays.asList("converted_hangar")), "dock");
        check("Modded tag filter works", ids(HullmodTagFilter.filter(es, false, none, "ZETA TECH")).equals(Arrays.asList("zeta_modded")), "zeta");
        check("Filtering preserves the incoming (sorted) list order",
                ids(HullmodTagFilter.filter(es, false, none, "Defenses")).equals(Arrays.asList("heavyarmor", "hardenedshields", "builtin_defense")), "order");

        // Selected
        Set<String> sel = new HashSet<String>(Arrays.asList("unstable_injector", "heavyarmor", "incompat_engine", "builtin_defense", "not_in_list"));
        check("Selected (M) counts only ticked, installable hullmods (not built-in / incompatible / unknown ids)",
                HullmodTagFilter.countSelected(es, sel) == 2, "n=" + HullmodTagFilter.countSelected(es, sel));
        check("Selected filter shows only the ticked hullmods",
                new HashSet<String>(ids(HullmodTagFilter.filter(es, false, sel, HullmodTagFilter.SELECTED)))
                        .equals(new HashSet<String>(Arrays.asList("unstable_injector", "heavyarmor"))), "selected");
        check("Selected pill text reflects the selection", HullmodTagFilter.buildPills(es, false, sel).get(1).text().equals("Selected (2)"), "text");
        sel.add("zeta_modded");
        check("Ticking a hullmod raises Selected (M) by one", HullmodTagFilter.countSelected(es, sel) == 3, "n=" + HullmodTagFilter.countSelected(es, sel));
        sel.remove("unstable_injector");
        sel.remove("heavyarmor");
        sel.remove("zeta_modded");
        check("Unticking down to zero gives Selected (0) and an empty (not crashing) list",
                HullmodTagFilter.countSelected(es, sel) == 0 && HullmodTagFilter.filter(es, false, sel, HullmodTagFilter.SELECTED).isEmpty(), "zero");
        check("Selected stays active when empty (list shows 'No hullmods selected.')",
                HullmodTagFilter.SELECTED.equals(HullmodTagFilter.resolveActive(es, false, sel, HullmodTagFilter.SELECTED)), "stay");
        check("Selected counts handle null selection", HullmodTagFilter.countSelected(es, null) == 0, "null sel");
        check("A modded tag literally named 'Selected' or 'All' does not collide with the sentinel pills",
                !HullmodTagFilter.SELECTED.equals(HullmodTagFilter.normalizeFilter("Selected")) && !HullmodTagFilter.ALL.equals(HullmodTagFilter.normalizeFilter("All")), "collide");

        // Show Incompatible on/off recalculates counts
        List<HullmodTagFilter.Pill> off = HullmodTagFilter.buildPills(es, false, none);
        List<HullmodTagFilter.Pill> on = HullmodTagFilter.buildPills(es, true, none);
        check("Show Incompatible raises All (12 -> 13)", off.get(0).count == 12 && on.get(0).count == 13, off.get(0).text() + " -> " + on.get(0).text());
        check("Show Incompatible raises Engines (3 -> 4) and reveals the incompatible-only tag",
                pillLabels(on).contains("Engines (4)") && pillLabels(on).contains("Incompatible Only (1)") && !pillLabels(off).contains("Incompatible Only (1)"),
                "on=" + pillLabels(on));
        check("countTag/countAll agree with the pills", HullmodTagFilter.countTag(es, true, "engines") == 4 && HullmodTagFilter.countAll(es, true) == 13, "counts");

        // Fallback to All when the active tag becomes empty
        check("Active tag with matches stays active", HullmodTagFilter.resolveActive(es, true, none, "Incompatible Only").equals("incompatible only"), "stay tag");
        check("Active tag falls back to All when Show Incompatible turns off and it has no matches",
                HullmodTagFilter.ALL.equals(HullmodTagFilter.resolveActive(es, false, none, "Incompatible Only")), "fallback");
        check("filter() applies the same fallback (no empty list from a vanished tag)",
                HullmodTagFilter.filter(es, false, none, "Incompatible Only").size() == 12, "filter fallback");
        check("Unknown tag falls back to All", HullmodTagFilter.ALL.equals(HullmodTagFilter.resolveActive(es, false, none, "Nonexistent")), "unknown");
        check("With Show Incompatible on, the incompatible-only tag filters to its hullmod",
                ids(HullmodTagFilter.filter(es, true, none, "Incompatible Only")).equals(Arrays.asList("incompat_engine")), "incompat tag");

        // Layout / wrapping
        HullmodTagFilter.Slot[] one = HullmodTagFilter.layout(new float[]{60f, 70f, 80f}, 300f, 4f);
        check("Pills that fit stay on one row (cost = one 24px row)", HullmodTagFilter.rowCount(one) == 1 && one[0].x == 0f && near(one[1].x, 64f) && near(one[2].x, 138f), "one row");
        HullmodTagFilter.Slot[] two = HullmodTagFilter.layout(new float[]{100f, 100f, 100f, 100f}, 320f, 4f);
        check("Overflowing pills wrap onto a second row starting at x=0",
                HullmodTagFilter.rowCount(two) == 2 && two[2].row == 0 && two[3].row == 1 && two[3].x == 0f, "rows=" + HullmodTagFilter.rowCount(two));
        boolean within = true;
        HullmodTagFilter.Slot[] many = HullmodTagFilter.layout(new float[]{90f, 120f, 75f, 130f, 400f, 60f, 88f, 99f}, 300f, 4f);
        for (HullmodTagFilter.Slot sl : many) if (sl.x + sl.width > 300.01f) within = false;
        check("No slot ever extends past the bar width (oversized pill is clamped)", within && many[4].width == 300f, "within=" + within);
        check("Empty layout has zero rows", HullmodTagFilter.rowCount(HullmodTagFilter.layout(new float[0], 300f, 4f)) == 0, "empty layout");
        check("Slots on the same row never overlap", noOverlap(many, 4f), "overlap");

        // Wiring
        String overlaySrc = readText("src/com/makethefuture/customautofit/CustomAutofitPickerOverlay.java");
        check("Overlay builds the filter bar via HullmodTagFilter and polls it",
                overlaySrc.contains("rebuildFilterBar()") && overlaySrc.contains("HullmodTagFilter.filter(") && overlaySrc.contains("filterButtons")
                        && overlaySrc.contains("refreshFilterAfterSelectionChange"), "wiring");
        check("Overlay shows 'No hullmods selected.' for an empty Selected filter", overlaySrc.contains("No hullmods selected."), "empty note");
        check("Overlay passes the spec's UI tags into each picker entry", overlaySrc.contains("spec.getUITags()\n            );"), "tags passed");
        check("Filter bar pills reuse the preset-button area-checkbox style", overlaySrc.contains("tt.addAreaCheckbox(pill.text()"), "style");
    }


    private static Object proxyOf(Class<?> iface, final java.util.Map<String, Object> answers) {
        return java.lang.reflect.Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[] { iface },
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                        if (answers.containsKey(m.getName())) {
                            Object v = answers.get(m.getName());
                            if (v instanceof java.util.Map && a != null && a.length == 1) return ((java.util.Map<?, ?>) v).get(a[0]);
                            return v;
                        }
                        if (m.getName().equals("hashCode")) return Integer.valueOf(3);
                        if (m.getName().equals("equals")) return Boolean.valueOf(p == a[0]);
                        Class<?> rt = m.getReturnType();
                        if (rt == boolean.class) return Boolean.FALSE;
                        if (rt == int.class) return Integer.valueOf(0);
                        if (rt == float.class) return Float.valueOf(0f);
                        return null;
                    }
                });
    }

    private static void testV146ApplyParityAndUiFixes() throws Exception {
        System.out.println("-- v1.4.6 Apply/preview parity, live delegate, picker layout, Refit button placement --");

        // (1) The native refit delegate must be created as a LIVE delegate (preview flag false) so syncUIWithVariant works.
        Object[] args = RefitButtonInjector.nativeDelegateArgs("ship", "variant", "panel");
        check("Native delegate args = (ship, variant, panel, previewFlag)", args.length == 4 && "ship".equals(args[0])
                && "variant".equals(args[1]) && "panel".equals(args[2]), "len=" + args.length);
        check("Native delegate preview flag is FALSE (vanilla createUI uses false; true makes syncUIWithVariant a no-op)",
                Boolean.FALSE.equals(args[3]), String.valueOf(args[3]));
        String injector = readText("src/com/makethefuture/customautofit/RefitButtonInjector.java");
        check("Injector no longer passes Boolean.TRUE to the native delegate", !injector.contains("Boolean.TRUE"), "still TRUE");

        // (2) Strip First removes exactly the removable, non-S-mod, non-perma, non-built-in hullmods - unlocked or not
        java.util.Map<String, Object> v = new java.util.HashMap<String, Object>();
        v.put("getNonBuiltInHullmods", new java.util.ArrayList<String>(Arrays.asList(
                "fluxbreakers", "expanded_missile_racks", "integrated_targeting_unit", "converted_hangar", "smod_one", "perma_one")));
        v.put("getSMods", new LinkedHashSet<String>(Collections.singletonList("smod_one")));
        v.put("getPermaMods", new LinkedHashSet<String>(Collections.singletonList("perma_one")));
        com.fs.starfarer.api.combat.ShipVariantAPI variant = (com.fs.starfarer.api.combat.ShipVariantAPI)
                proxyOf(com.fs.starfarer.api.combat.ShipVariantAPI.class, v);
        java.util.Map<String, Object> canMap = new java.util.HashMap<String, Object>();
        for (String id : new String[] { "fluxbreakers", "expanded_missile_racks", "integrated_targeting_unit", "smod_one", "perma_one" }) {
            canMap.put(id, Boolean.TRUE);
        }
        canMap.put("converted_hangar", Boolean.FALSE); // needs a dock
        java.util.Map<String, Object> d = new java.util.HashMap<String, Object>();
        d.put("isPlayerCampaignRefit", Boolean.TRUE);
        d.put("canAddRemoveHullmodInPlayerCampaignRefit", canMap);
        com.fs.starfarer.api.plugins.AutofitPlugin.AutofitPluginDelegate delegate =
                (com.fs.starfarer.api.plugins.AutofitPlugin.AutofitPluginDelegate)
                        proxyOf(com.fs.starfarer.api.plugins.AutofitPlugin.AutofitPluginDelegate.class, d);
        // getAvailableHullmods deliberately empty: the installed mods are all "not unlocked"
        List<String> removals = CustomAutofitPlugin.computeStripRemovals(variant, delegate);
        check("Strip removes installed hullmods even when they are not unlocked (vanilla rule)",
                removals.containsAll(Arrays.asList("fluxbreakers", "expanded_missile_racks", "integrated_targeting_unit")), removals.toString());
        check("Strip keeps S-mods, perma-mods and hullmods the refit rules forbid removing here",
                !removals.contains("smod_one") && !removals.contains("perma_one") && !removals.contains("converted_hangar") && removals.size() == 3,
                removals.toString());
        String plugin = readText("src/com/makethefuture/customautofit/CustomAutofitPlugin.java");
        int occurrences = plugin.split("computeStripRemovals\\(current, delegate\\)", -1).length - 1;
        check("doFit and the dry-run preview share computeStripRemovals (Apply == Preview for Strip First)", occurrences == 2, "uses=" + occurrences);
        check("Preview keeps un-removable hullmods when stripping (same as Apply)", plugin.contains("Kept on ship (cannot be removed here)"), "missing");
        check("Decision-report capacity includes Flux Coil / Distributor bonuses (log no longer says 16,000 for 17,800)",
                plugin.contains("fluxCoilBonus(repSize)") && plugin.contains("+ coilBonus"), "missing");

        // (3) DirectRefitDelegate fallback uses the vanilla removal rule, not the "unlocked" test
        String direct = readText("src/com/makethefuture/customautofit/DirectRefitDelegate.java");
        check("DirectRefitDelegate.canAddRemove uses canBeAddedOrRemovedNow and not knowsHullMod",
                direct.contains("canBeAddedOrRemovedNow") && !direct.contains("knowsHullMod"), "rule");
        check("DirectRefitDelegate syncs the ShipDisplay as well as the RefitPanel", direct.contains("syncDisplayWithVariant"), "sync");

        // (4) Active-preset description can never exceed its two-line box
        boolean allFit = true;
        StringBuilder bad = new StringBuilder();
        for (FitPreset p : FitPreset.values()) {
            for (float w = 300f; w <= 760f; w += 20f) {
                String line = PickerText.activePresetLine(p, w);
                int budget = (int) Math.floor(PickerText.charsPerLine(w) * PickerText.ACTIVE_LINES * 0.9f);
                if (line.length() > budget + 3 || !line.startsWith("Active (")) {
                    allFit = false;
                    bad.append(p).append("@").append(w).append(" ");
                }
            }
        }
        check("Every preset description fits 2 lines at every picker width (never overlaps Cargo/Storage row)", allFit, bad.toString());
        String longText = "Active (Specialized): Missile Boat - Fills every missile slot first with the strongest missiles; recommends Expanded Missile Racks & ECCM Package; capacitors first.";
        String clamped = PickerText.clampToLines(longText, 40, 2);
        check("clampToLines truncates at a word boundary with ...", clamped.endsWith("...") && clamped.length() <= 72 && !clamped.contains("  "), clamped);
        check("clampToLines leaves short text alone", "Active (Core): Burst".equals(PickerText.clampToLines("Active (Core): Burst", 40, 2)), "changed");
        check("Wide window shows Missile Boat in full", PickerText.activePresetLine(FitPreset.MISSILE_BOAT, 640f).endsWith("capacitors first."),
                PickerText.activePresetLine(FitPreset.MISSILE_BOAT, 640f));
        String overlay = readText("src/com/makethefuture/customautofit/CustomAutofitPickerOverlay.java");
        check("Overlay reserves a fixed-height box for the active preset line", overlay.contains("ACTIVE_DESC_H") && overlay.contains("activeDescRow"), "box");

        // (5) Preview subtitle fits with margin
        float hintW = PickerText.PREVIEW_HINT.length() * PickerText.AVG_CHAR_W;
        check("Preview hint fits a 380 px column with margin", hintW < 330f && !PickerText.PREVIEW_HINT.contains("Nothing"), "w=" + hintW);
        check("Preview heading carries the 'nothing changes until Apply' reassurance", PickerText.PREVIEW_HEADING.contains("nothing changes until Apply"), PickerText.PREVIEW_HEADING);

        // (6) Custom Autofit button placement: same cut style as vanilla (BL_TR in vanilla R.class), 4 px column gap
        check("Column gap is 4 px like vanilla", near(RefitButtonInjector.COLUMN_GAP, 4f), "gap");
        check("Button X aligns with the Next w/ free OP column when known",
                near(RefitButtonInjector.computeButtonRelX(100f, 150f, 190f, Float.valueOf(344f)), 244f), "x");
        check("Button X falls back to Autofit right edge + 4 px",
                near(RefitButtonInjector.computeButtonRelX(100f, 150f, 190f, null), 244f), "x");
        check("Next w/ free OP label recognised with or without space",
                RefitButtonInjector.isNextFreeOpButtonText("Next w/ free OP") && RefitButtonInjector.isNextFreeOpButtonText("Next w/free OP")
                        && !RefitButtonInjector.isNextFreeOpButtonText("Autofit... [V]") && !RefitButtonInjector.isNextFreeOpButtonText(null), "label");
        check("Custom Autofit button uses vanilla C2_MENU cut style and zero left inset", injector.contains("CutStyle.C2_MENU") && injector.contains("btn.getPosition().inTL(0f, 0f)"), "cut+inset");
    }

    private static void testV140WeaponGroupPlanner() {
        System.out.println("-- v1.4.0 Smart Weapon Group Assignment (WeaponGroupPlanner) --");
        List<WeaponGroupPlanner.WeaponSlotInfo> mixed = Arrays.asList(
                new WeaponGroupPlanner.WeaponSlotInfo("WS 001", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.BALLISTIC, com.fs.starfarer.api.combat.DamageType.KINETIC, false, false, 10),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 002", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.BALLISTIC, com.fs.starfarer.api.combat.DamageType.KINETIC, false, false, 10),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 003", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.ENERGY, com.fs.starfarer.api.combat.DamageType.HIGH_EXPLOSIVE, false, false, 12),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 004", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.MISSILE, com.fs.starfarer.api.combat.DamageType.HIGH_EXPLOSIVE, false, true, 12),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 005", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.MISSILE, com.fs.starfarer.api.combat.DamageType.HIGH_EXPLOSIVE, false, true, 12),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 006", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.BALLISTIC, com.fs.starfarer.api.combat.DamageType.FRAGMENTATION, true, false, 4),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 007", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.ENERGY, com.fs.starfarer.api.combat.DamageType.FRAGMENTATION, true, false, 4)
        );
        List<WeaponGroupPlanner.PlannedGroup> groups = WeaponGroupPlanner.plan(mixed);
        check("Mixed warship produces 4 clean tactical groups", groups.size() == 4, "size=" + groups.size());
        check("Group 1 is Kinetic LINKED AUTOFIRE ON",
                groups.get(0).slotIds.size() == 2 && groups.get(0).type == com.fs.starfarer.api.loading.WeaponGroupType.LINKED && groups.get(0).autofire,
                groups.get(0).label);
        check("Group 2 is HE/Energy Strike LINKED AUTOFIRE ON",
                groups.get(1).slotIds.size() == 1 && groups.get(1).type == com.fs.starfarer.api.loading.WeaponGroupType.LINKED && groups.get(1).autofire,
                groups.get(1).label);
        check("Group 3 is heavy Missiles ALTERNATING manual",
                groups.get(2).slotIds.size() == 2 && groups.get(2).type == com.fs.starfarer.api.loading.WeaponGroupType.ALTERNATING && !groups.get(2).autofire,
                groups.get(2).label);
        check("Group 4 is Point Defense LINKED AUTOFIRE ON",
                groups.get(3).slotIds.size() == 2 && groups.get(3).type == com.fs.starfarer.api.loading.WeaponGroupType.LINKED && groups.get(3).autofire,
                groups.get(3).label);

        // Small swarmer missiles stay LINKED and empty kinetic group is omitted
        List<WeaponGroupPlanner.WeaponSlotInfo> swarmer = Arrays.asList(
                new WeaponGroupPlanner.WeaponSlotInfo("WS 001", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.MISSILE, com.fs.starfarer.api.combat.DamageType.FRAGMENTATION, false, true, 4),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 002", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.MISSILE, com.fs.starfarer.api.combat.DamageType.FRAGMENTATION, false, true, 4),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 003", com.fs.starfarer.api.combat.WeaponAPI.WeaponType.BALLISTIC, com.fs.starfarer.api.combat.DamageType.FRAGMENTATION, true, false, 4)
        );
        List<WeaponGroupPlanner.PlannedGroup> swGroups = WeaponGroupPlanner.plan(swarmer);
        check("Swarmer ship compacts to 2 groups (no empty groups)", swGroups.size() == 2, "size=" + swGroups.size());
        check("Small <=6 OP swarmers fire LINKED", swGroups.get(0).type == com.fs.starfarer.api.loading.WeaponGroupType.LINKED, swGroups.get(0).type.name());
        check("PD group still has autofire ON", swGroups.get(1).autofire, "autofire=false");
    }

    private static void testV140OfficerSkillAdvisor() {
        System.out.println("-- v1.4.0 Officer Skill Awareness (OfficerSkillAdvisor) --");
        Map<String, Integer> tess = new LinkedHashMap<String, Integer>();
        tess.put("gunnery_implants", 1);
        tess.put("energy_weapon_mastery", 1);
        OfficerSkillAdvisor.Recommendation recTess = OfficerSkillAdvisor.analyzeSkills("Tess Armitage", tess);
        check("Tess Armitage recommends SNIPER", recTess != null && recTess.primaryPreset == FitPreset.SNIPER, String.valueOf(recTess != null ? recTess.primaryPreset : null));

        Map<String, Integer> brann = new LinkedHashMap<String, Integer>();
        brann.put("impact_mitigation", 1);
        brann.put("polarized_armor", 1);
        brann.put("helmsmanship", 1);
        OfficerSkillAdvisor.Recommendation recBrann = OfficerSkillAdvisor.analyzeSkills("Brann Kessler", brann);
        check("Brann Kessler recommends BRAWLER", recBrann != null && recBrann.primaryPreset == FitPreset.BRAWLER, String.valueOf(recBrann != null ? recBrann.primaryPreset : null));

        Map<String, Integer> hale = new LinkedHashMap<String, Integer>();
        hale.put("point_defense", 1);
        hale.put("ordnance_expert", 1);
        OfficerSkillAdvisor.Recommendation recHale = OfficerSkillAdvisor.analyzeSkills("Hale Okoro", hale);
        check("Hale Okoro recommends PD_ESCORT", recHale != null && recHale.primaryPreset == FitPreset.PD_ESCORT, String.valueOf(recHale != null ? recHale.primaryPreset : null));

        Map<String, Integer> mira = new LinkedHashMap<String, Integer>();
        mira.put("missile_specialization", 1);
        mira.put("target_analysis", 1);
        OfficerSkillAdvisor.Recommendation recMira = OfficerSkillAdvisor.analyzeSkills("Mira Vance", mira);
        check("Mira Vance recommends MISSILE_BOAT", recMira != null && recMira.primaryPreset == FitPreset.MISSILE_BOAT, String.valueOf(recMira != null ? recMira.primaryPreset : null));
        check("Officer tooltip note mentions name & skills",
                recMira != null && recMira.formatTooltipNote().contains("Mira Vance") && recMira.formatTooltipNote().contains("Missile Specialization"),
                recMira != null ? recMira.formatTooltipNote() : "null");
        check("Officer preview line concise and ASCII-safe",
                recMira != null && recMira.formatPreviewLine().contains("Pilot *: Mira Vance"),
                recMira != null ? recMira.formatPreviewLine() : "null");
        check("No combat skills returns null recommendation",
                OfficerSkillAdvisor.analyzeSkills("Empty", Collections.<String, Integer>emptyMap()) == null, "expected null");
    }

    private static void testV140FighterRolePreferenceAndPresetScoring() {
        System.out.println("-- v1.4.0 Preset-Aware Fighters & FighterRolePreference --");
        float pdInterceptor = FighterRolePreference.scoreWingRole(
                com.fs.starfarer.api.loading.WingRole.INTERCEPTOR, FitPreset.PD_ESCORT, FighterRolePreference.AUTO, 0, 3, 0, 0);
        float pdBomber = FighterRolePreference.scoreWingRole(
                com.fs.starfarer.api.loading.WingRole.BOMBER, FitPreset.PD_ESCORT, FighterRolePreference.AUTO, 0, 3, 0, 0);
        check("PD Escort strongly prefers Interceptors over Bombers", pdInterceptor > pdBomber + 80f,
                "int=" + pdInterceptor + " bomb=" + pdBomber);

        float burstBomber = FighterRolePreference.scoreWingRole(
                com.fs.starfarer.api.loading.WingRole.BOMBER, FitPreset.BURST, FighterRolePreference.AUTO, 0, 3, 0, 0);
        float burstInterceptor = FighterRolePreference.scoreWingRole(
                com.fs.starfarer.api.loading.WingRole.INTERCEPTOR, FitPreset.BURST, FighterRolePreference.AUTO, 0, 3, 0, 0);
        check("Burst strongly prefers Bombers over Interceptors", burstBomber > burstInterceptor + 60f,
                "bomb=" + burstBomber + " int=" + burstInterceptor);

        // Balanced carrier mix: after 2 bombers on a 3-bay carrier, 3rd bay favors escort fighter
        float mixEscort = FighterRolePreference.scoreWingRole(
                com.fs.starfarer.api.loading.WingRole.FIGHTER, FitPreset.BALANCED, FighterRolePreference.AUTO, 2, 3, 0, 2);
        float mixBomber = FighterRolePreference.scoreWingRole(
                com.fs.starfarer.api.loading.WingRole.BOMBER, FitPreset.BALANCED, FighterRolePreference.AUTO, 2, 3, 0, 2);
        check("Balanced 3-bay carrier adds escort wing after 2 bombers", mixEscort > mixBomber + 50f,
                "esc=" + mixEscort + " bomb=" + mixBomber);

        // Explicit carrier-only override beats preset
        float overrideIntOnBurst = FighterRolePreference.scoreWingRole(
                com.fs.starfarer.api.loading.WingRole.INTERCEPTOR, FitPreset.BURST, FighterRolePreference.INTERCEPTORS, 0, 3, 0, 0);
        float overrideBombOnBurst = FighterRolePreference.scoreWingRole(
                com.fs.starfarer.api.loading.WingRole.BOMBER, FitPreset.BURST, FighterRolePreference.INTERCEPTORS, 0, 3, 0, 0);
        check("Explicit INTERCEPTORS override beats BOMBER even on Burst preset", overrideIntOnBurst > overrideBombOnBurst + 100f,
                "int=" + overrideIntOnBurst + " bomb=" + overrideBombOnBurst);
        check("FighterRolePreference.fromString parses case-insensitively",
                FighterRolePreference.fromString("bombers", FighterRolePreference.AUTO) == FighterRolePreference.BOMBERS, "parse failed");
    }

    private static void testV140HullRecipeStore() {
        System.out.println("-- v1.4.0 Hull-Class Recipe Memory (HullRecipeStore) --");
        HullRecipeStore.clearFallbackForTests();
        Set<String> mods = new LinkedHashSet<String>(Arrays.asList("targetingunit", "hardenedshieldemitter"));
        HullRecipeStore.saveRecipe("hammerhead", FitPreset.BRAWLER, FighterRolePreference.AUTO, mods);
        HullRecipeStore.saveRecipe("heron", FitPreset.PD_ESCORT, FighterRolePreference.INTERCEPTORS, Collections.singleton("expanded_deck_crew"));

        HullRecipeStore.HullRecipe hh = HullRecipeStore.loadRecipe("hammerhead");
        HullRecipeStore.HullRecipe hr = HullRecipeStore.loadRecipe("heron");
        check("Hammerhead recipe restored with preset & hullmods",
                hh != null && hh.preset == FitPreset.BRAWLER && hh.selectedHullmods.contains("targetingunit") && hh.selectedHullmods.size() == 2,
                hh != null ? hh.preset.name() : "null");
        check("Heron recipe restored independently with fighter role",
                hr != null && hr.preset == FitPreset.PD_ESCORT && hr.fighterRole == FighterRolePreference.INTERCEPTORS
                        && hr.selectedHullmods.contains("expanded_deck_crew"),
                hr != null ? hr.fighterRole.name() : "null");
        check("Unknown hull returns null recipe", HullRecipeStore.loadRecipe("nonexistent_hull") == null, "expected null");
    }

    private static void testV140PreviewFluxModsAndGraphicalSlots() {
        System.out.println("-- v1.4.0 Flux Distributor/Coil preview math & graphical slot map --");
        check("Flux Distributor Destroyer bonus is +60",
                Math.abs(AutofitPreviewSnapshot.fluxDistributorBonus(HullmodPlanner.HullSizeCategory.DESTROYER) - 60f) < 0.01f, "wrong bonus");
        check("Flux Coil Adjunct Capital bonus is +3000",
                Math.abs(AutofitPreviewSnapshot.fluxCoilBonus(HullmodPlanner.HullSizeCategory.CAPITAL) - 3000f) < 0.01f, "wrong bonus");
        check("Single-click Apply label for 0 cr",
                "Apply Custom Autofit (0 cr)".equals(AutofitPreviewSnapshot.formatApplyButtonLabel(0)),
                AutofitPreviewSnapshot.formatApplyButtonLabel(0));
        check("Single-click Apply label for 360 cr",
                "Apply & Buy (360 cr)".equals(AutofitPreviewSnapshot.formatApplyButtonLabel(360)),
                AutofitPreviewSnapshot.formatApplyButtonLabel(360));

        // Verify computePureDryRun factors Flux Distributor into fluxDissipation and populates plannedSlotWeapons
        HullmodPlanner hp = new HullmodPlanner();
        WeaponPlanner wp = new WeaponPlanner();
        FluxPlanner fp = new FluxPlanner();
        HullmodPlanner.ShipHullContext ctx = new HullmodPlanner.ShipHullContext(
                HullmodPlanner.HullSizeCategory.DESTROYER, false, true, 0, false,
                100, 100, new LinkedHashSet<String>(), 0);
        Map<String, HullmodPlanner.HullmodInfo> cat = new HashMap<String, HullmodPlanner.HullmodInfo>();
        cat.put("fluxdistributor", new HullmodPlanner.HullmodInfo("fluxdistributor", 12, false, false, false, false, true, true));
        List<WeaponPlanner.SlotSpec> slots = Collections.singletonList(
                new WeaponPlanner.SlotSpec("WS 001", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null));
        List<WeaponPlanner.WeaponCandidate> cands = Collections.singletonList(
                new WeaponPlanner.WeaponCandidate("c1", "heavymortar", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE,
                        false, false, false, false, false, 700f, 180f, 180f, 120f, 0.67f, 8f, 0f, false, false, 1,
                        new LinkedHashSet<String>(Collections.singletonList("WS 001"))));
        AutofitProfile prof = new AutofitProfile();
        prof.setPreset(FitPreset.SUSTAIN);
        prof.setAutoMetaHullmods(false);
        prof.setSelectedHullmods(Collections.singleton("fluxdistributor"));

        AutofitPreviewSnapshot snap = AutofitPreviewSnapshot.computePureDryRun(
                hp, wp, fp, ctx, cat, slots, cands,
                Collections.singletonMap("heavymortar", "Heavy Mortar"),
                Collections.singletonMap("c1", AutofitDecisionReport.ItemSource.CARGO),
                250f, 5000f, 50f, 20, 20, 12, 12, prof, false, false, true);
        float expectedDiss = 250f + snap.vents * 10f + 60f;
        check("Dry-run preview dissipation includes +60 Flux Distributor bonus",
                Math.abs(snap.fluxDissipation - expectedDiss) < 0.01f,
                "got=" + snap.fluxDissipation + ", expected=" + expectedDiss);
        check("Dry-run preview populates plannedSlotWeapons for graphical ship preview",
                "heavymortar".equals(snap.plannedSlotWeapons.get("WS 001")),
                String.valueOf(snap.plannedSlotWeapons));
    }

    private static void testV140CrossPlatformRefitAndLeanSettings() throws Exception {
        System.out.println("-- v1.4.0 Cross-Platform RefitButtonInjector + DirectRefitDelegate + Lean Settings --");
        check("Vanilla Autofit button detector matches 'Autofit... [V]'",
                RefitButtonInjector.isVanillaAutofitButtonText("Autofit... [V]"), "did not match");
        check("Vanilla Autofit button detector rejects 'Custom Autofit...'",
                !RefitButtonInjector.isVanillaAutofitButtonText("Custom Autofit..."), "falsely matched");
        check("Delegate probe list includes single letters & ZKM patterns",
                RefitButtonInjector.buildDelegateProbeNames().contains("J")
                        && RefitButtonInjector.buildDelegateProbeNames().contains("A")
                        && RefitButtonInjector.buildDelegateProbeNames().contains("OoOO"),
                "missing probes");
        check("DirectRefitDelegate implements AutofitPluginDelegate",
                com.fs.starfarer.api.plugins.AutofitPlugin.AutofitPluginDelegate.class.isAssignableFrom(DirectRefitDelegate.class),
                "not AutofitPluginDelegate");

        // Verify AutofitProfile & ProfileStore JSON roundtrip for new v1.4.0 fields
        AutofitProfile p = new AutofitProfile();
        p.setShowDirectRefitButton(false);
        p.setAllowBlackMarket(false);
        p.setFighterRolePreference(FighterRolePreference.INTERCEPTORS);
        JSONObject json = ProfileStore.toJson(p);
        AutofitProfile restored = new AutofitProfile();
        ProfileStore.applyJson(restored, json);
        check("ProfileStore JSON roundtrips showDirectRefitButton, allowBlackMarket, fighterRolePreference",
                !restored.isShowDirectRefitButton() && !restored.isAllowBlackMarket()
                        && restored.getFighterRolePreference() == FighterRolePreference.INTERCEPTORS,
                "roundtrip mismatch");

        // Verify CustomAutofitPickerOverlay has shipPreviewPanel and removed btnSpendOp
        Set<String> ovFields = new HashSet<String>();
        for (java.lang.reflect.Field f : CustomAutofitPickerOverlay.class.getDeclaredFields()) ovFields.add(f.getName());
        check("Overlay has shipPreviewPanel and removed btnSpendOp",
                ovFields.contains("shipPreviewPanel") && !ovFields.contains("btnSpendOp"),
                ovFields.toString());
    }

    private static void testV141WeaponGroupOrderKineticFirst() {
        System.out.println("-- v1.4.1 Smart Weapon Group order: Kinetic first, then HE (Hammerhead regression) --");
        com.fs.starfarer.api.combat.WeaponAPI.WeaponType BAL = com.fs.starfarer.api.combat.WeaponAPI.WeaponType.BALLISTIC;
        com.fs.starfarer.api.combat.WeaponAPI.WeaponType MIS = com.fs.starfarer.api.combat.WeaponAPI.WeaponType.MISSILE;
        com.fs.starfarer.api.combat.DamageType KIN = com.fs.starfarer.api.combat.DamageType.KINETIC;
        com.fs.starfarer.api.combat.DamageType HE = com.fs.starfarer.api.combat.DamageType.HIGH_EXPLOSIVE;
        // Heavy Mortar (HE) is listed BEFORE Arbalest + 2x Railgun (Kinetic), as in the live Hammerhead slot order.
        List<WeaponGroupPlanner.WeaponSlotInfo> hammerhead = Arrays.asList(
                new WeaponGroupPlanner.WeaponSlotInfo("WS 001", BAL, HE, false, false, 12),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 002", BAL, KIN, false, false, 10),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 003", BAL, KIN, false, false, 10),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 004", BAL, KIN, false, false, 10),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 005", MIS, HE, false, true, 8),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 006", MIS, HE, false, true, 8),
                new WeaponGroupPlanner.WeaponSlotInfo("WS 007", BAL, com.fs.starfarer.api.combat.DamageType.FRAGMENTATION, true, false, 4));
        List<WeaponGroupPlanner.PlannedGroup> g = WeaponGroupPlanner.plan(hammerhead);
        check("Hammerhead-style fit yields 4 groups", g.size() == 4, "size=" + g.size());
        check("Group 1 = Kinetic (Arbalest + Railguns), not the HE mortar",
                g.get(0).label.startsWith("Kinetic") && g.get(0).slotIds.equals(Arrays.asList("WS 002", "WS 003", "WS 004")),
                g.get(0).label + " " + g.get(0).slotIds);
        check("Group 2 = HE / Energy Strike (Heavy Mortar)",
                g.get(1).label.startsWith("HE") && g.get(1).slotIds.equals(Arrays.asList("WS 001")),
                g.get(1).label + " " + g.get(1).slotIds);
        check("Group 3 = Missiles", g.get(2).slotIds.equals(Arrays.asList("WS 005", "WS 006")), g.get(2).slotIds.toString());
        check("Group 4 = Point Defense with Autofire ON", g.get(3).autofire && g.get(3).slotIds.equals(Arrays.asList("WS 007")),
                g.get(3).label + " autofire=" + g.get(3).autofire);
        // Kinetic + HE only: Kinetic is still Group 1 even when HE slots come first
        List<WeaponGroupPlanner.PlannedGroup> two = WeaponGroupPlanner.plan(Arrays.asList(
                new WeaponGroupPlanner.WeaponSlotInfo("A", BAL, HE, false, false, 12),
                new WeaponGroupPlanner.WeaponSlotInfo("B", BAL, KIN, false, false, 10)));
        check("Kinetic=Group 1, HE=Group 2 when only those two are present",
                two.size() == 2 && two.get(0).slotIds.equals(Arrays.asList("B")) && two.get(1).slotIds.equals(Arrays.asList("A")), two.toString());
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> iface, java.lang.reflect.InvocationHandler h) {
        return (T) java.lang.reflect.Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[] { iface }, h);
    }

    private static Object defaultFor(Class<?> rt) {
        if (rt == boolean.class) return Boolean.FALSE;
        if (rt == float.class) return Float.valueOf(0f);
        if (rt == int.class) return Integer.valueOf(0);
        if (rt == double.class) return Double.valueOf(0);
        if (rt == long.class) return Long.valueOf(0);
        return null;
    }

    private static com.fs.starfarer.api.campaign.econ.SubmarketAPI fakeSubmarket(final String specId, final boolean pluginThrows,
            final com.fs.starfarer.api.campaign.CoreUIAPI[] seenUi, final int[] enabledCalls, final int[] tradeModeCalls) {
        final com.fs.starfarer.api.campaign.CargoAPI cargo = proxy(com.fs.starfarer.api.campaign.CargoAPI.class,
                new java.lang.reflect.InvocationHandler() {
                    public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                        if (m.getName().equals("getStacksCopy")) return new ArrayList<Object>();
                        return defaultFor(m.getReturnType());
                    }
                });
        final com.fs.starfarer.api.campaign.SubmarketPlugin plugin = proxy(com.fs.starfarer.api.campaign.SubmarketPlugin.class,
                new java.lang.reflect.InvocationHandler() {
                    public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                        if (m.getName().equals("isEnabled")) {
                            enabledCalls[0]++;
                            com.fs.starfarer.api.campaign.CoreUIAPI ui = (com.fs.starfarer.api.campaign.CoreUIAPI) a[0];
                            seenUi[0] = ui;
                            if (pluginThrows) throw new IllegalStateException("modded submarket exploded");
                            ui.getTradeMode(); // vanilla plugins do this; NPE when ui == null
                            return Boolean.TRUE;
                        }
                        return defaultFor(m.getReturnType());
                    }
                });
        return proxy(com.fs.starfarer.api.campaign.econ.SubmarketAPI.class, new java.lang.reflect.InvocationHandler() {
            public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                String n = m.getName();
                if (n.equals("getSpecId")) return specId;
                if (n.equals("getCargo")) return cargo;
                if (n.equals("getPlugin")) return plugin;
                if (n.equals("getTariff")) return Float.valueOf(0.3f);
                return defaultFor(m.getReturnType());
            }
        });
    }

    private static com.fs.starfarer.api.campaign.econ.MarketAPI fakeMarket(final List<com.fs.starfarer.api.campaign.econ.SubmarketAPI> subs) {
        return proxy(com.fs.starfarer.api.campaign.econ.MarketAPI.class, new java.lang.reflect.InvocationHandler() {
            public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                if (m.getName().equals("getSubmarketsCopy")) return new ArrayList<com.fs.starfarer.api.campaign.econ.SubmarketAPI>(subs);
                return defaultFor(m.getReturnType());
            }
        });
    }

    private static void testV141DirectRefitDelegatePassesRealCoreUI() {
        System.out.println("-- v1.4.1 DirectRefitDelegate passes real CoreUIAPI to submarket.getPlugin().isEnabled(ui) --");
        final int[] tradeModeCalls = new int[1];
        com.fs.starfarer.api.campaign.CoreUIAPI ui = proxy(com.fs.starfarer.api.campaign.CoreUIAPI.class,
                new java.lang.reflect.InvocationHandler() {
                    public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                        if (m.getName().equals("getTradeMode")) {
                            tradeModeCalls[0]++;
                            return com.fs.starfarer.api.campaign.CampaignUIAPI.CoreUITradeMode.OPEN;
                        }
                        if (m.getName().equals("hashCode")) return Integer.valueOf(7);
                        if (m.getName().equals("equals")) return Boolean.valueOf(p == a[0]);
                        return defaultFor(m.getReturnType());
                    }
                });

        // (a) real CoreUI is passed through for weapons and for fighters; plugin's ui.getTradeMode() works
        com.fs.starfarer.api.campaign.CoreUIAPI[] seen = new com.fs.starfarer.api.campaign.CoreUIAPI[1];
        int[] enabled = new int[1];
        List<com.fs.starfarer.api.campaign.econ.SubmarketAPI> subs = new ArrayList<com.fs.starfarer.api.campaign.econ.SubmarketAPI>();
        subs.add(fakeSubmarket("open_market", false, seen, enabled, tradeModeCalls));
        DirectRefitDelegate d = new DirectRefitDelegate(null, null, null, null, ui);
        check("resolveCoreUI returns the injected CoreUIAPI", d.resolveCoreUI() == ui, "wrong ui");
        List<com.fs.starfarer.api.plugins.AutofitPlugin.AvailableWeapon> w = new ArrayList<com.fs.starfarer.api.plugins.AutofitPlugin.AvailableWeapon>();
        d.collectWeaponsFromMarket(fakeMarket(subs), w);
        check("Weapons: submarket isEnabled(ui) invoked once with the non-null CoreUIAPI", enabled[0] == 1 && seen[0] == ui, "calls=" + enabled[0] + " ui=" + seen[0]);
        check("Weapons: plugin's ui.getTradeMode() ran without NPE", tradeModeCalls[0] == 1, "tradeModeCalls=" + tradeModeCalls[0]);
        List<com.fs.starfarer.api.plugins.AutofitPlugin.AvailableFighter> f = new ArrayList<com.fs.starfarer.api.plugins.AutofitPlugin.AvailableFighter>();
        d.collectFightersFromMarket(fakeMarket(subs), f);
        check("Fighters: isEnabled(ui) invoked again with the same non-null CoreUIAPI", enabled[0] == 2 && seen[0] == ui && tradeModeCalls[0] == 2,
                "calls=" + enabled[0] + " tm=" + tradeModeCalls[0]);

        // (b) a throwing modded submarket never breaks the preview, and later submarkets are still processed
        com.fs.starfarer.api.campaign.CoreUIAPI[] seen2 = new com.fs.starfarer.api.campaign.CoreUIAPI[1];
        int[] enabled2 = new int[1];
        int[] enabled3 = new int[1];
        List<com.fs.starfarer.api.campaign.econ.SubmarketAPI> subs2 = new ArrayList<com.fs.starfarer.api.campaign.econ.SubmarketAPI>();
        subs2.add(fakeSubmarket("modded_weird_market", true, seen2, enabled2, new int[1]));
        subs2.add(fakeSubmarket("black_market", false, new com.fs.starfarer.api.campaign.CoreUIAPI[1], enabled3, new int[1]));
        boolean threw = false;
        try {
            d.collectWeaponsFromMarket(fakeMarket(subs2), new ArrayList<com.fs.starfarer.api.plugins.AutofitPlugin.AvailableWeapon>());
            d.collectFightersFromMarket(fakeMarket(subs2), new ArrayList<com.fs.starfarer.api.plugins.AutofitPlugin.AvailableFighter>());
        } catch (Throwable t) {
            threw = true;
        }
        check("Throwing modded submarket is swallowed (no exception)", !threw, "threw");
        check("Submarket after the throwing one is still processed", enabled3[0] == 2, "calls=" + enabled3[0]);

        // (c) with no CoreUI available, isEnabled(null) is never called for unusual submarkets
        DirectRefitDelegate noUi = new DirectRefitDelegate(null, null, null, null, null);
        check("resolveCoreUI is null-safe when no CoreUI and no sector", noUi.resolveCoreUI() == null, "expected null");
        com.fs.starfarer.api.campaign.CoreUIAPI[] seen4 = new com.fs.starfarer.api.campaign.CoreUIAPI[1];
        int[] enabled4 = new int[1];
        List<com.fs.starfarer.api.campaign.econ.SubmarketAPI> subs4 = new ArrayList<com.fs.starfarer.api.campaign.econ.SubmarketAPI>();
        subs4.add(fakeSubmarket("modded_weird_market", false, seen4, enabled4, new int[1]));
        subs4.add(fakeSubmarket("open_market", false, seen4, enabled4, new int[1]));
        noUi.collectWeaponsFromMarket(fakeMarket(subs4), new ArrayList<com.fs.starfarer.api.plugins.AutofitPlugin.AvailableWeapon>());
        noUi.collectFightersFromMarket(fakeMarket(subs4), new ArrayList<com.fs.starfarer.api.plugins.AutofitPlugin.AvailableFighter>());
        check("coreUI == null: isEnabled(null) is never invoked", enabled4[0] == 0 && seen4[0] == null, "calls=" + enabled4[0]);

        // (d) the Refit button injector hands CoreUIAPI to the delegate constructor
        boolean ctorHasUi = false;
        for (java.lang.reflect.Constructor<?> c : DirectRefitDelegate.class.getDeclaredConstructors()) {
            for (Class<?> pt : c.getParameterTypes()) if (pt == com.fs.starfarer.api.campaign.CoreUIAPI.class) ctorHasUi = true;
        }
        check("DirectRefitDelegate constructor takes a CoreUIAPI", ctorHasUi, "no CoreUIAPI param");
    }


    // ===================================================================================================================
    // v1.4.6 UI scaling audit: 100% / 125% / 150% on 1920x1080 and 2560x1440 (all geometry in LOGICAL UI units)
    // ===================================================================================================================

    /** Minimal AngelCode BMFont reader (xadvance table) for the real Starsector fonts, so text-fit tests use true glyph widths. */
    private static final class BmFont {
        final java.util.Map<Integer, Integer> adv = new HashMap<Integer, Integer>();
        int lineHeight = 15;

        static BmFont load(String name) {
            String dir = System.getenv("STARSECTOR_DIR");
            if (dir == null || dir.isEmpty()) dir = "/workspace/starsector-linux/starsector";
            java.io.File f = new java.io.File(dir + "/graphics/fonts/" + name + ".fnt");
            if (!f.isFile()) return null;
            BmFont font = new BmFont();
            try {
                for (String line : java.nio.file.Files.readAllLines(f.toPath(), java.nio.charset.StandardCharsets.ISO_8859_1)) {
                    if (line.startsWith("char ")) {
                        int id = fieldInt(line, "id=");
                        font.adv.put(Integer.valueOf(id), Integer.valueOf(fieldInt(line, "xadvance=")));
                    } else if (line.startsWith("common ")) {
                        font.lineHeight = fieldInt(line, "lineHeight=");
                    }
                }
            } catch (java.io.IOException e) {
                return null;
            }
            return font;
        }

        private static int fieldInt(String line, String key) {
            int i = line.indexOf(key) + key.length();
            int j = i;
            while (j < line.length() && (Character.isDigit(line.charAt(j)) || line.charAt(j) == '-')) j++;
            return Integer.parseInt(line.substring(i, j));
        }

        float width(String text) {
            float w = 0f;
            for (int i = 0; i < text.length(); i++) {
                Integer a = adv.get(Integer.valueOf(text.charAt(i)));
                w += a != null ? a.intValue() : 8;
            }
            return w;
        }

        /** Greedy word wrap like Starsector's label wrapping; returns the number of lines needed for maxW. */
        int lines(String text, float maxW) {
            int lines = 1;
            float x = 0f;
            float space = width(" ");
            for (String word : text.split(" ")) {
                float ww = width(word);
                if (x > 0f && x + space + ww > maxW) {
                    lines++;
                    x = ww;
                } else {
                    x += (x > 0f ? space : 0f) + ww;
                }
            }
            return lines;
        }
    }

    /** {name, physical width, physical height, scale}. */
    private static final float[][] SCALE_CASES = {
        {1920f, 1080f, 1.0f}, {1920f, 1080f, 1.25f}, {1920f, 1080f, 1.5f},
        {2560f, 1440f, 1.0f}, {2560f, 1440f, 1.25f}, {2560f, 1440f, 1.5f},
        {1280f, 768f, 1.0f}, {1280f, 720f, 1.0f}
    };

    private static String caseName(float[] c) {
        return (int) c[0] + "x" + (int) c[1] + " @" + Math.round(c[2] * 100f) + "%";
    }

    private static boolean near(float a, float b, float eps) {
        return Math.abs(a - b) <= eps;
    }

    private static void testV146UiScalingAudit() throws Exception {
        System.out.println("-- v1.4.6 UI scaling audit (100% / 125% / 150%, 1920x1080 + 2560x1440) --");
        BmFont small = BmFont.load("insignia15LTaa");      // Fonts.DEFAULT_SMALL (settings.json defaultFont)
        BmFont large = BmFont.load("insignia21LTaa");      // widest plausible heading font (conservative)
        BmFont btnFont = BmFont.load("orbitron12");        // widest plausible default button font (orbitron12condensed is narrower)
        BmFont orb20 = BmFont.load("orbitron20aa");        // vanilla Refit button font
        boolean fonts = small != null && large != null && orb20 != null && btnFont != null;
        check("Starsector bitmap fonts located for exact text-width checks (STARSECTOR_DIR or /workspace/starsector-linux)", fonts, "fonts missing");

        // ---- logical screen sizes follow the documented physical / scale rule ----
        float[][] expectLogical = {{1920f, 1080f}, {1536f, 864f}, {1280f, 720f}, {2560f, 1440f}, {2048f, 1152f}, {1706.6666f, 960f}, {1280f, 768f}, {1280f, 720f}};
        for (int i = 0; i < SCALE_CASES.length; i++) {
            float[] c = SCALE_CASES[i];
            float lw = c[0] / c[2];
            float lh = c[1] / c[2];
            check("Logical size " + caseName(c) + " = " + expectLogical[i][0] + " x " + expectLogical[i][1],
                    near(lw, expectLogical[i][0], 0.01f) && near(lh, expectLogical[i][1], 0.01f), lw + "x" + lh);
        }

        for (float[] c : SCALE_CASES) {
            float scale = c[2];
            float sw = c[0] / scale;
            float sh = c[1] / scale;
            String nm = caseName(c);
            for (int carrierI = 0; carrierI < 2; carrierI++) {
                boolean carrier = carrierI == 1;
                PickerLayout L = PickerLayout.compute(sw, sh, scale, carrier);
                String tag = nm + (carrier ? " carrier" : " non-carrier");

                // --- modal size, clamping and margins ---
                float left = L.dialogX;
                float right = sw - L.dialogX - L.dialogW;
                float top = L.dialogY;
                float bottom = sh - L.dialogY - L.dialogH;
                float snapTol = 1f / scale;
                check("[" + tag + "] modal is " + (int) L.dialogW + "x" + (int) L.dialogH + " inside " + sw + "x" + sh + " with >=30px margin on all 4 sides",
                        left >= 30f - snapTol && right >= 30f - snapTol && top >= 30f - snapTol && bottom >= 30f - snapTol
                                && L.dialogW <= 1180f && L.dialogH <= 700f,
                        "L" + left + " R" + right + " T" + top + " B" + bottom);
                check("[" + tag + "] modal is centred within one physical pixel",
                        Math.abs(left - right) <= snapTol + 0.01f && Math.abs(top - bottom) <= snapTol + 0.01f, "L" + left + " R" + right + " T" + top + " B" + bottom);
                float px = L.dialogX * scale;
                float py = L.dialogY * scale;
                check("[" + tag + "] modal origin lies on a whole physical pixel (no half-pixel text blur)",
                        near(px, Math.round(px), 0.002f) && near(py, Math.round(py), 0.002f), px + "," + py);
                check("[" + tag + "] modal width and height are whole logical units", L.dialogW == Math.floor(L.dialogW) && L.dialogH == Math.floor(L.dialogH), L.dialogW + "x" + L.dialogH);
                if (sw >= 1240f && sh >= 760f) {
                    check("[" + tag + "] big screens get the full 1180x700 window", L.dialogW == 1180f && L.dialogH == 700f, L.dialogW + "x" + L.dialogH);
                }
                if (sh < 740f && sw >= 1240f) {
                    check("[" + tag + "] 720-high screens get 1180x660 (30px top/bottom)", L.dialogW == 1180f && L.dialogH == 660f, L.dialogW + "x" + L.dialogH);
                }

                // --- column geometry ---
                check("[" + tag + "] left + gap + right columns fill the inner width exactly",
                        near(L.leftW + PickerLayout.COL_GAP + L.rightW, L.innerW, 0.001f) && near(L.rightX, PickerLayout.PAD + L.leftW + PickerLayout.COL_GAP, 0.001f), "cols");
                check("[" + tag + "] divider is centred in the column gap",
                        near(L.dividerX, PickerLayout.PAD + L.leftW + PickerLayout.COL_GAP / 2f, 0.001f)
                                && L.dividerX > PickerLayout.PAD + L.leftW && L.dividerX < L.rightX, "divider " + L.dividerX);
                check("[" + tag + "] right column ends exactly at the right padding", near(L.rightX + L.rightW, L.dialogW - PickerLayout.PAD, 0.001f), "rightEdge");

                // --- vertical stacking, left column: header -> filter bar -> hullmod list -> footer ---
                for (int rows = 1; rows <= 3; rows++) {
                    float listTop = L.listTopY(rows);
                    float listH = L.listHeight(rows);
                    check("[" + tag + "] " + rows + "-row filter bar sits below the left header (no overlap) and above the list",
                            L.filterTopY >= L.columnsTopY + L.leftHeaderH && listTop >= L.filterTopY + rows * 24f - 0.001f, "top " + listTop);
                    check("[" + tag + "] hullmod list with " + rows + " filter row(s) is >= 176px (4 rows) tall and ends above the footer",
                            listH >= 176f && listTop + listH <= L.contentBottomY() + 0.001f && L.contentBottomY() <= L.dialogH - 56f, "listH " + listH);
                }

                // --- right column: heading, ship preview, stats ---
                check("[" + tag + "] ship preview box sits below the preview heading and above the stats pane",
                        L.shipPreviewTopY >= L.columnsTopY + PickerLayout.PREVIEW_HEADER_H
                                && L.previewTopY >= L.shipPreviewTopY + PickerLayout.SHIP_PREVIEW_H, "y " + L.shipPreviewTopY + "/" + L.previewTopY);
                check("[" + tag + "] preview stats pane is >= 300px tall and ends above the footer (no overflow)",
                        L.previewH >= 300f && L.previewTopY + L.previewH <= L.contentBottomY() + 0.001f, "previewH " + L.previewH);
                check("[" + tag + "] preview stats have an 8px left inset and keep the scroll bar clear on the right",
                        PickerLayout.PREVIEW_PAD_L >= 6f && PickerLayout.PREVIEW_PAD_L <= 10f
                                && near(PickerLayout.PREVIEW_PAD_L + L.previewElementW, L.rightW, 0.001f)
                                && near(L.previewHeadingW + PickerLayout.SCROLLBAR_W, L.previewElementW, 0.001f), "pad");

                // --- left column rows ---
                check("[" + tag + "] 3 preset buttons + 2 gaps fill the left row exactly and fit the column",
                        near(L.presetBtnW * 3f + PickerLayout.PRESET_GAP * 2f, L.leftRowW, 0.01f) && L.leftRowW <= L.leftW, "presetW " + L.presetBtnW);
                float[] tw = PickerLayout.toggleWidths(L.leftRowW);
                float sum = 0f;
                for (float v : tw) sum += v;
                check("[" + tag + "] 5 toggles sum to the row width (no overflow, no overlap)", near(sum, L.leftRowW, 0.01f) && tw[4] > 0f, "sum " + sum);
                float statusRight = L.statusW;
                float clearLeft = L.leftRowW - PickerLayout.CLEAR_FROM_RIGHT;
                float clearRight = clearLeft + PickerLayout.CLEAR_BTN_W;
                float incLeft = L.leftRowW - PickerLayout.INCOMPAT_W;
                check("[" + tag + "] action row: status < Clear Selected < Show Incompatible, none overlapping, all inside the column",
                        statusRight <= clearLeft - 4f && clearRight <= incLeft - 4f && incLeft + PickerLayout.INCOMPAT_W <= L.leftW + 0.001f, "s" + statusRight + " c" + clearLeft + "-" + clearRight + " i" + incLeft);
                float footerRowW = L.innerW - 6f;
                float applyR = PickerLayout.APPLY_W;
                float saveL = PickerLayout.APPLY_W + PickerLayout.FOOTER_GAP;
                float saveR = saveL + PickerLayout.SAVE_W;
                float cancelL = footerRowW - PickerLayout.CANCEL_W;
                check("[" + tag + "] footer: Apply | Save | Cancel do not overlap and stay inside the window",
                        applyR < saveL && saveR + 20f < cancelL && footerRowW <= L.innerW && cancelL + PickerLayout.CANCEL_W <= L.innerW, "a" + applyR + " s" + saveL + "-" + saveR + " c" + cancelL);

                // --- exact text fits (real Starsector bitmap fonts) ---
                if (fonts) {
                    for (FitPreset p : FitPreset.values()) {
                        String lbl = "* " + p.getButtonLabel();
                        check("[" + tag + "] preset button '" + p.getButtonLabel() + "' fits even in the 21pt font (" + large.width(lbl) + " of " + L.presetBtnW + ")",
                                large.width(lbl) + 24f <= L.presetBtnW, "w " + large.width(lbl));
                        String line = PickerText.activePresetLine(p, L.leftRowW);
                        int ln = small.lines(line, L.leftRowW - 8f);
                        check("[" + tag + "] active-preset description for " + p.getButtonLabel() + " wraps to <= 2 lines (32px box holds 2x" + small.lineHeight + ")",
                                ln <= PickerText.ACTIVE_LINES && PickerText.ACTIVE_LINES * small.lineHeight + 2 <= 32, "lines " + ln);
                    }
                    String[] tg = {"Cargo", "Storage", "Market", "Black Mkt", "Strip First"};
                    for (int t = 0; t < tg.length; t++) {
                        check("[" + tag + "] toggle '" + tg[t] + "' (box + label) fits its slot: " + (small.width(tg[t]) + 24f) + " <= " + tw[t],
                                small.width(tg[t]) + 24f <= tw[t], "w");
                    }
                    float worst = 0f;
                    final BmFont sf = small;
                    for (int[] v : new int[][] {{0, 0, 0, 0, 0}, {12, 45, 2, 123, 150}, {30, 999, 2, 999, 999}, {99, 9999, 2, 999, 999}}) {
                        String st = PickerText.statusLine(v[0], v[1], v[2], 2, v[3], v[4], L.statusW - 8f, new PickerText.Measurer() {
                            @Override public float width(String t) { return sf.width(t); }
                        });
                        worst = Math.max(worst, small.width(st));
                    }
                    check("[" + tag + "] worst-case 'Selected: X (Y OP) | Logistics: A/B | Compatible: C/D' (" + worst + "px) fits one line before Clear Selected (" + L.statusW + ")",
                            worst <= L.statusW - 8f, "w " + worst);
                    check("[" + tag + "] 'Clear Selected' and 'Show Incompatible' fit their controls",
                            btnFont.width("Clear Selected") + 12f <= PickerLayout.CLEAR_BTN_W && small.width("Show Incompatible") + 24f <= PickerLayout.INCOMPAT_W,
                            btnFont.width("Clear Selected") + " / " + small.width("Show Incompatible"));
                    check("[" + tag + "] Apply / Save / Cancel labels fit their buttons with padding (Orbitron 12, widest default button font)",
                            btnFont.width("Apply & Buy (1,234,567 cr)") + 16f <= PickerLayout.APPLY_W && btnFont.width("Apply Custom Autofit (0 cr)") + 16f <= PickerLayout.APPLY_W
                                    && btnFont.width("Save Selections Only") + 16f <= PickerLayout.SAVE_W && btnFont.width("Cancel (Esc)") + 16f <= PickerLayout.CANCEL_W,
                            btnFont.width("Apply & Buy (1,234,567 cr)") + "/" + btnFont.width("Save Selections Only") + "/" + btnFont.width("Cancel (Esc)"));
                    check("[" + tag + "] right column heading + zoom/pan hint fit inside the column (21pt font worst case)",
                            large.width(PickerText.PREVIEW_HEADING) + 8f <= L.rightW && large.width(PickerText.PREVIEW_HINT) + 8f <= L.rightW,
                            large.width(PickerText.PREVIEW_HEADING) + "/" + large.width(PickerText.PREVIEW_HINT) + " of " + L.rightW);

                    // tag filter pills: 8 vanilla tags + modded tags wrap onto <= 3 rows, never overlap or leave the bar
                    String[] pills = {"All (123)", "Selected (12)", "Defenses (45)", "Engines (30)", "Logistics (20)", "Weapons (22)", "Special (15)", "Requires Dock (9)"};
                    for (int modded = 0; modded <= 4; modded += 2) {
                        java.util.List<String> names = new ArrayList<String>(Arrays.asList(pills));
                        if (modded >= 2) { names.add("Carriers (3)"); names.add("Fleet Control (7)"); }
                        if (modded >= 4) { names.add("Phase Ships (5)"); names.add("Industrial Planning (2)"); }
                        float[] ws = new float[names.size()];
                        for (int k = 0; k < ws.length; k++) ws[k] = (float) Math.ceil(small.width(names.get(k))) + 18f;
                        HullmodTagFilter.Slot[] slots = HullmodTagFilter.layout(ws, L.leftRowW, 4f);
                        int rowsUsed = HullmodTagFilter.rowCount(slots);
                        boolean clean = true;
                        for (int a = 0; a < slots.length; a++) {
                            if (slots[a].x < 0f || slots[a].x + slots[a].width > L.leftRowW + 0.02f) clean = false;
                            for (int b = a + 1; b < slots.length; b++) {
                                if (slots[a].row == slots[b].row && slots[a].x < slots[b].x + slots[b].width && slots[b].x < slots[a].x + slots[a].width) clean = false;
                            }
                        }
                        check("[" + tag + "] " + names.size() + " filter pills wrap onto " + rowsUsed + " row(s) without overlap / overflow"
                                + (modded == 0 ? " (2 rows max for the standard tags)" : ""),
                                clean && rowsUsed <= (modded == 0 ? 2 : 3) && L.listHeight(rowsUsed) >= 176f, "rows " + rowsUsed);
                    }
                }
            }

            // --- ship preview scissor (physical framebuffer pixels) for the real picker geometry ---
            PickerLayout L = PickerLayout.compute(sw, sh, scale, false);
            float panelX = L.dialogX + L.rightX;
            float panelTopFromTop = L.dialogY + L.shipPreviewTopY;
            float panelW = L.rightW;
            float panelH = PickerLayout.SHIP_PREVIEW_H;
            float panelY = sh - panelTopFromTop - panelH; // UI y grows upward
            int[] sc = PreviewViewportState.scissorRect(panelX, panelY, panelW, panelH, scale);
            float idealX0 = (panelX + 1f) * scale;
            float idealX1 = (panelX + panelW - 1f) * scale;
            float idealY0 = (panelY + 1f) * scale;
            float idealY1 = (panelY + panelH - 1f) * scale;
            check("[" + nm + "] scissor " + Arrays.toString(sc) + " never leaves the frame interior (rounded inward)",
                    sc[0] >= idealX0 - 0.002f && sc[0] + sc[2] <= idealX1 + 0.002f && sc[1] >= idealY0 - 0.002f && sc[1] + sc[3] <= idealY1 + 0.002f,
                    Arrays.toString(sc));
            check("[" + nm + "] scissor loses less than 1 physical pixel per side versus the ideal interior",
                    sc[0] - idealX0 < 1f && idealX1 - (sc[0] + sc[2]) < 1f && sc[1] - idealY0 < 1f && idealY1 - (sc[1] + sc[3]) < 1f, Arrays.toString(sc));
            check("[" + nm + "] scissor is inside the framebuffer and non-empty",
                    sc[0] >= 0 && sc[1] >= 0 && sc[0] + sc[2] <= Math.round(c[0]) && sc[1] + sc[3] <= Math.round(c[1]) && sc[2] > 0 && sc[3] > 0, Arrays.toString(sc));
            int expectW = (int) Math.floor(idealX1 + 0.001f) - (int) Math.ceil(idealX0 - 0.001f);
            check("[" + nm + "] scissor width is " + expectW + " physical px = (panel width - 2) * scale rounded inward",
                    sc[2] == expectW && Math.abs(sc[2] - (panelW - 2f) * scale) < 2f, "w " + sc[2]);
            float eff = PreviewViewportState.effectiveScale(scale, c[0], sw);
            check("[" + nm + "] effective scissor scale equals getScreenScaleMult() when physical/logical agree", near(eff, scale, 0.0001f), "eff " + eff);

            // --- zoom anchored on the cursor and drag pan, with the cursor in logical coordinates (physical / scale) ---
            float cursorPhysX = (panelX + panelW * 0.8f) * scale;
            float cursorPhysY = (panelY + panelH * 0.3f) * scale;
            float curX = cursorPhysX / scale;
            float curY = cursorPhysY / scale;
            float cdx = curX - (panelX + panelW * 0.5f);
            float cdy = curY - (panelY + panelH * 0.5f);
            PreviewViewportState pv = new PreviewViewportState();
            pv.setExtents(panelW, panelH, 300f, 120f);
            float shipPtBeforeX = (cdx - pv.getPanX()) / pv.getZoom();
            float shipPtBeforeY = (cdy - pv.getPanY()) / pv.getZoom();
            pv.zoomAt(2, cdx, cdy);
            float shipPtAfterX = (cdx - pv.getPanX()) / pv.getZoom();
            float shipPtAfterY = (cdy - pv.getPanY()) / pv.getZoom();
            check("[" + nm + "] wheel zoom keeps the ship point under the cursor fixed (logical coords)",
                    pv.getZoom() > 1.4f && near(shipPtBeforeX, shipPtAfterX, 0.01f) && near(shipPtBeforeY, shipPtAfterY, 0.01f),
                    shipPtBeforeX + "/" + shipPtAfterX + " " + shipPtBeforeY + "/" + shipPtAfterY);
            pv.zoomAt(4, cdx, cdy);
            float panX0 = pv.getPanX();
            float panY0 = pv.getPanY();
            pv.onLeftDown(curX, curY, 10000L);
            pv.dragTo(curX - 12f / scale, curY + 9f / scale); // mouse moved 12 / 9 physical px
            check("[" + nm + "] dragging 12x9 physical px pans by 12/" + scale + " x 9/" + scale + " logical units",
                    near(pv.getPanX() - panX0, -12f / scale, 0.01f) || pv.getPanX() == -pv.maxPanX(),
                    "dx " + (pv.getPanX() - panX0) + " dy " + (pv.getPanY() - panY0));
            pv.endDrag();
            check("[" + nm + "] a cursor on the panel centre hits, 0.5 logical px outside does not",
                    PreviewViewportState.contains(panelX, panelY, panelW, panelH, panelX + panelW * 0.5f, panelY + panelH * 0.5f)
                            && !PreviewViewportState.contains(panelX, panelY, panelW, panelH, panelX - 0.5f, panelY + 10f)
                            && !PreviewViewportState.contains(panelX, panelY, panelW, panelH, panelX + 10f, panelY + panelH + 0.5f), "contains");

            // --- Refit button: all in logical units, so identical at every scale ---
            float parentX = (sw - 1100f) * 0.5f;       // fractional at 150% on 2560 (e.g. 303.33)
            float parentY = (sh - 640f) * 0.5f;
            float vanillaX = parentX + 188f;
            float nextX = parentX + 392.3333f;
            float relX = RefitButtonInjector.computeButtonRelX(parentX, vanillaX, 190f, Float.valueOf(nextX));
            check("[" + nm + "] Custom Autofit button x = Next w/free OP x exactly (relX + parentX == nextX)", near(parentX + relX, nextX, 0.0005f), "x " + (parentX + relX));
            float relX2 = RefitButtonInjector.computeButtonRelX(parentX, vanillaX, 190f, null);
            check("[" + nm + "] fallback x = Autofit right edge + 4px column gap", near(parentX + relX2, vanillaX + 190f + 4f, 0.0005f), "x " + (parentX + relX2));
        }

        // ---- Refit button width / label ----
        check("Refit button keeps vanilla's 190px width (Autofit / Next w/free OP column)", RefitButtonInjector.computeButtonWidth(190f) == 190f, "190");
        check("Refit button follows a vanilla width between 186 and 260", RefitButtonInjector.computeButtonWidth(200f) == 200f && RefitButtonInjector.computeButtonWidth(186f) == 186f
                && RefitButtonInjector.computeButtonWidth(260f) == 260f, "range");
        check("Refit button falls back to 190 for a too-narrow (label would clip) or oversized vanilla width",
                RefitButtonInjector.computeButtonWidth(150f) == 190f && RefitButtonInjector.computeButtonWidth(185.9f) == 190f
                        && RefitButtonInjector.computeButtonWidth(300f) == 190f && RefitButtonInjector.computeButtonWidth(0f) == 190f, "fallback");
        if (fonts) {
            float label = orb20.width("Custom Autofit... [B]");
            check("'Custom Autofit... [B]' (" + label + "px in Orbitron 20) fits the narrowest allowed button with >= 20px of padding",
                    label + 20f <= RefitButtonInjector.MIN_BTN_W && label + 20f <= RefitButtonInjector.computeButtonWidth(190f), "label " + label);
            check("'Custom Autofit... [B]' is wider than vanilla 'Autofit... [V]' but not wider than 'Next w/free OP' + 40px",
                    label > orb20.width("Autofit... [V]") && label <= orb20.width("Next w/free OP") + 40f, "label " + label);
        }

        // ---- scissor helpers ----
        check("effectiveScale: documented scale wins when physical/logical agree (1.5x on 2560: 1706.67)", near(PreviewViewportState.effectiveScale(1.5f, 2560f, 1706.6666f), 1.5f, 1e-4f), "eff");
        check("effectiveScale: a truncated logical size (1706) does not move the scale by a pixel", near(PreviewViewportState.effectiveScale(1.5f, 2560f, 1706f), 1.5f, 1e-4f), "eff");
        check("effectiveScale: a wildly disagreeing scale (1.25 reported, 1.92 real) uses the real ratio", near(PreviewViewportState.effectiveScale(1.25f, 1920f, 1000f), 1.92f, 1e-4f), "eff");
        check("effectiveScale: invalid inputs fall back to 1.0", PreviewViewportState.effectiveScale(0f, 0f, 0f) == 1f && PreviewViewportState.effectiveScale(-1f, 1920f, 0f) == 1f, "fallback");
        int[] r125 = PreviewViewportState.scissorRect(222.4f, 100.8f, 473f, 148f, 1.25f);
        float rx0 = (222.4f + 1f) * 1.25f;
        float rx1 = (222.4f + 473f - 1f) * 1.25f;
        check("scissor at 1.25x of a fractional panel is rounded inward on both edges (old floor/ceil leaked up to 2 px)",
                r125[0] >= rx0 - 0.002f && r125[0] + r125[2] <= rx1 + 0.002f && r125[0] - rx0 < 1f && rx1 - (r125[0] + r125[2]) < 1f, Arrays.toString(r125));
        int[] r15 = PreviewViewportState.scissorRect(263.3333f, 96f, 473f, 148f, 1.5f);
        check("scissor at 1.5x rounds the half-pixel left/bottom edges up and the right/top edges down", r15[0] == 397 && r15[2] == 706 && r15[1] == 146 && r15[3] == 218, Arrays.toString(r15));
        check("snap() puts a 1.25x half-pixel origin on a whole physical pixel", near(PickerLayout.snap(222.5f / 1.25f, 1.25f) * 1.25f, 223f, 0.001f)
                && PickerLayout.snap(370f, 1f) == 370f && near(PickerLayout.snap(263.3333f, 1.5f) * 1.5f, 395f, 0.001f), "snap");

        // ---- source wiring ----
        String overlaySrc = readText("src/com/makethefuture/customautofit/CustomAutofitPickerOverlay.java");
        check("Overlay derives its window geometry from PickerLayout and snaps the window origin (no inMid on the dialog)",
                overlaySrc.contains("PickerLayout.compute(") && overlaySrc.contains("inTL(layout.dialogX, layout.dialogY)") && !overlaySrc.contains("addComponent(dialogPanel).inMid()"), "layout wiring");
        check("Overlay scissor uses PreviewViewportState.effectiveScale(getScreenScaleMult(), pixels, logical)",
                overlaySrc.contains("PreviewViewportState.effectiveScale(") && overlaySrc.contains("getScreenScaleMult()") && overlaySrc.contains("getScreenWidthPixels()"), "scissor wiring");
        check("Overlay preview stats use the 8px left inset and scroll-bar-safe heading width (no rightW - 14f, no inTL(0,0) for the stats)",
                overlaySrc.contains("PickerLayout.PREVIEW_PAD_L") && overlaySrc.contains("layout.previewHeadingW") && !overlaySrc.contains("rightW - 14f")
                        && !overlaySrc.contains("previewHolder.addUIElement(previewElement).inTL(0f, 0f)"), "inset wiring");
        check("Overlay status line goes through PickerText.statusLine (single-line fallback)", overlaySrc.contains("PickerText.statusLine(") && !overlaySrc.contains("\"Selected: \" + selCount"), "status wiring");
        String injectorSrc = readText("src/com/makethefuture/customautofit/RefitButtonInjector.java");
        check("Injector sizes the button with computeButtonWidth(vanilla width) and positions it with inBL(relX, relY) + inTL(0,0)",
                injectorSrc.contains("computeButtonWidth(vPos.getWidth())") && injectorSrc.contains("inBL(relX, relY)") && injectorSrc.contains("btn.getPosition().inTL(0f, 0f)"), "injector wiring");
    }

}
