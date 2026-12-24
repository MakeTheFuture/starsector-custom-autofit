package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.combat.ShieldAPI.ShieldType;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI.ShipTypeHints;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.combat.WeaponAPI.AIHints;
import com.fs.starfarer.api.combat.WeaponAPI.DerivedWeaponStatsAPI;
import com.fs.starfarer.api.combat.WeaponAPI.WeaponSize;
import com.fs.starfarer.api.combat.WeaponAPI.WeaponType;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.HullMods;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.loading.FighterWingSpecAPI;
import com.fs.starfarer.api.loading.HullModSpecAPI;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.loading.WeaponGroupSpec;
import com.fs.starfarer.api.loading.WeaponSlotAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.loading.WingRole;
import com.fs.starfarer.api.plugins.impl.CoreAutofitPlugin;
import com.fs.starfarer.api.util.Misc;

/**
 * Custom Autofit plugin extending CoreAutofitPlugin.
 * - Exposes native AutofitOption checkboxes (with mutually exclusive Sustain/Burst/Balanced preset resolution)
 * - Wires the native Quick Action button ("Hullmods & Fit...") to open the full scrollable unlocked-hullmod
 *   icon picker UI (no goal variant required!)
 * - Runs the 3-stage meta solver (Hullmods -> Fighters & Weapons -> Vents/Caps) without ever auto-spending S-mods
 * - Tracks every decision in AutofitDecisionReport (starsector.log summary, hover tooltips, and saved text log)
 */
public class CustomAutofitPlugin extends CoreAutofitPlugin {

    private static final Logger log = Logger.getLogger(CustomAutofitPlugin.class);

    /** True only while the Custom Meta Autofit solver is running (invoked from the picker overlay). */
    private boolean customFitRequested = false;

    private final HullmodPlanner hullmodPlanner = new HullmodPlanner();
    private final WeaponPlanner weaponPlanner = new WeaponPlanner();
    private final FluxPlanner fluxPlanner = new FluxPlanner();

    private AutofitProfile activeProfile;

    public CustomAutofitPlugin(PersonAPI fleetCommander) {
        super(fleetCommander);
        this.activeProfile = ProfileStore.reloadFromDiskAndLuna();
    }

    private AutofitOption findOption(String id) {
        if (id == null || options == null) return null;
        for (AutofitOption opt : options) {
            if (id.equals(opt.id)) return opt;
        }
        return null;
    }

    private void setOptionChecked(String id, boolean checked) {
        AutofitOption opt = findOption(id);
        if (opt != null) {
            opt.checked = checked;
        }
    }

    /** Pure vanilla Select autofit goal variant checkbox list (no custom options appended). */
    @Override
    public List<AutofitOption> getOptions() {
        return super.getOptions();
    }

    private boolean useVanillaQuickAction() {
        return RefitButtonInjector.isAttachedOnSession()
                && activeProfile != null
                && activeProfile.isShowDirectRefitButton();
    }

    @Override
    public String getQuickActionText() {
        if (useVanillaQuickAction()) {
            return super.getQuickActionText();
        }
        return "Hullmods & Fit...";
    }

    @Override
    public String getQuickActionTooltip() {
        if (useVanillaQuickAction()) {
            return super.getQuickActionTooltip();
        }
        FitPreset p = activeProfile != null ? activeProfile.getPreset() : FitPreset.BALANCED;
        return "Open the full Custom Autofit screen for this ship - no goal variant required!\n\n" +
                "Browse ALL unlocked hullmods (vanilla & modded) with icons, OP costs, descriptions, and compatibility checks, " +
                "pick from 9 presets (3 Core + 6 Specialized; currently " + p.getDisplayNameWithCategory() + "), " +
                "choose which inventories to pull from, and preview the whole build before you apply it.\n\n" +
                "Selecting a vanilla goal variant and clicking Confirm still runs the normal vanilla autofit.";
    }

    @Override
    public boolean isQuickActionEnabled(ShipVariantAPI currentVariant) {
        if (useVanillaQuickAction()) {
            return super.isQuickActionEnabled(currentVariant);
        }
        return currentVariant != null;
    }

    @Override
    public void doQuickAction(final ShipVariantAPI current, final AutofitPluginDelegate delegate) {
        if (delegate != null) {
            RefitButtonInjector.registerObservedDelegateClass(delegate.getClass());
        }
        if (useVanillaQuickAction()) {
            super.doQuickAction(current, delegate);
            return;
        }
        openPickerDirectly(current, delegate);
    }

    /** Direct entry point called by RefitButtonInjector (and fallback doQuickAction). */
    public void openPickerDirectly(final ShipVariantAPI current, final AutofitPluginDelegate delegate) {
        if (delegate != null) {
            RefitButtonInjector.registerObservedDelegateClass(delegate.getClass());
        }
        if (delegate != null && delegate.isPlayerCampaignRefit()) {
            final String hullId = (current != null && current.getHullSpec() != null)
                    ? current.getHullSpec().getBaseHullId() : null;
            AutofitProfile modalProfile = activeProfile.copy();
            Set<String> unlockedIds = delegate.getAvailableHullmods() != null
                    ? new LinkedHashSet<String>(delegate.getAvailableHullmods())
                    : null;
            if (modalProfile.isRememberSavedFits()) {
                HullRecipeStore.HullRecipe savedRecipe = HullRecipeStore.loadRecipeFor(hullId, modalProfile, unlockedIds);
                if (savedRecipe != null) {
                    modalProfile.setPreset(savedRecipe.preset);
                    modalProfile.setFighterRolePreference(savedRecipe.fighterRole);
                    modalProfile.setSelectedHullmods(savedRecipe.selectedHullmods);
                }
            } else {
                // "Remember Fits per Ship Type" is off: start fresh from the Default Preset with nothing ticked.
                modalProfile.startFresh(ProfileStore.loadDefaultPreset());
            }
            // Never carry hullmods that are not unlocked into the window (they have no checkbox to untick).
            modalProfile.sanitizeSelectedHullmods(unlockedIds);

            boolean initBlackMarket = isChecked(BUY_FROM_BLACK_MARKET) && modalProfile.isAllowBlackMarket();
            boolean opened = CustomAutofitPickerOverlay.open(
                    current,
                    delegate,
                    modalProfile,
                    isChecked(USE_FROM_CARGO),
                    isChecked(USE_FROM_STORAGE),
                    isChecked(BUY_FROM_MARKET),
                    initBlackMarket,
                    isChecked(STRIP),
                    new CustomAutofitPickerOverlay.PickerCallback() {
                        @Override
                        public void onApply(FitPreset preset, FighterRolePreference fighterRole,
                                            Set<String> selectedHullmods,
                                            boolean useCargo, boolean useStorage, boolean buyMarket,
                                            boolean buyBlackMarket, boolean stripBeforeFit) {
                            applyPickerSelections(hullId, preset, fighterRole, selectedHullmods, useCargo, useStorage,
                                    buyMarket, buyBlackMarket, stripBeforeFit);
                            runCustomFitFromOverlay(current, delegate);
                        }

                        @Override
                        public void onSaveOnly(FitPreset preset, FighterRolePreference fighterRole,
                                               Set<String> selectedHullmods,
                                               boolean useCargo, boolean useStorage, boolean buyMarket,
                                               boolean buyBlackMarket, boolean stripBeforeFit) {
                            applyPickerSelections(hullId, preset, fighterRole, selectedHullmods, useCargo, useStorage,
                                    buyMarket, buyBlackMarket, stripBeforeFit);
                        }

                        @Override
                        public AutofitPreviewSnapshot computePreview(
                                FitPreset preset,
                                FighterRolePreference fighterRole,
                                Set<String> selectedHullmods,
                                boolean pUseCargo,
                                boolean pUseStorage,
                                boolean pBuyMarket,
                                boolean pBuyBlackMarket,
                                boolean pStripBeforeFit) {
                            return computeDryRunPreview(current, delegate, preset, fighterRole, selectedHullmods,
                                    pUseCargo, pUseStorage, pBuyMarket, pBuyBlackMarket, pStripBeforeFit);
                        }
                    }
            );
            if (opened) {
                return;
            }
        }

        // Fallback (e.g. mission refit / simulator where CoreUIAPI isn't active): run direct fit immediately
        runCustomFitFromOverlay(current, delegate);
    }

    /** Runs vanilla 'Spend free OP' (pure CoreAutofitPlugin behavior). */
    private void runVanillaSpendFreeOp(ShipVariantAPI current, AutofitPluginDelegate delegate) {
        try {
            super.doQuickAction(current, delegate);
        } catch (Throwable t) {
            log.error("CustomAutofit: error during vanilla Spend free OP", t);
            showSafeMessageDialog("Custom Autofit encountered an error while spending free OP:\n" + t.getMessage());
        }
    }

    /** Runs the 3-stage Custom Meta Autofit solver (only entry point for the custom solver). */
    public void runCustomFitFromOverlay(ShipVariantAPI current, AutofitPluginDelegate delegate) {
        customFitRequested = true;
        try {
            doFit(current, null, 0, delegate);
        } catch (Throwable t) {
            log.error("CustomAutofit: error during direct Custom Meta Fit", t);
            showSafeMessageDialog("Custom Autofit encountered an error while applying the fit:\n" + t.getMessage());
        } finally {
            customFitRequested = false;
        }
    }

    private void applyPickerSelections(String hullId, FitPreset preset, FighterRolePreference fighterRole,
                                       Set<String> selectedHullmods,
                                       boolean useCargo, boolean useStorage, boolean buyMarket,
                                       boolean buyBlackMarket, boolean stripBeforeFit) {
        activeProfile.setPreset(preset);
        activeProfile.setFighterRolePreference(fighterRole);
        activeProfile.setSelectedHullmods(selectedHullmods);

        if (activeProfile.isRememberSavedFits() && hullId != null && !hullId.isEmpty()) {
            HullRecipeStore.saveRecipe(hullId, preset, fighterRole, activeProfile.getSelectedHullmods());
        }

        // Inventory toggles live on the vanilla autofit options (shared with vanilla doFit)
        setOptionChecked(USE_FROM_CARGO, useCargo);
        setOptionChecked(USE_FROM_STORAGE, useStorage);
        setOptionChecked(BUY_FROM_MARKET, buyMarket);
        setOptionChecked(BUY_FROM_BLACK_MARKET, buyBlackMarket);
        setOptionChecked(STRIP, stripBeforeFit);
        ProfileStore.saveToCommon(activeProfile);
    }

    private String getHullmodDisplayName(String modId) {
        try {
            if (Global.getSettings() != null) {
                HullModSpecAPI spec = Global.getSettings().getHullModSpec(modId);
                if (spec != null && spec.getDisplayName() != null && !spec.getDisplayName().isEmpty()) {
                    return spec.getDisplayName();
                }
            }
        } catch (Throwable ignored) {
        }
        return modId;
    }

    @Override
    public void doFit(ShipVariantAPI current, ShipVariantAPI target, int maxSMods, AutofitPluginDelegate delegate) {
        if (random == null) {
            random = new Random();
        }

        if (delegate != null) {
            RefitButtonInjector.registerObservedDelegateClass(delegate.getClass());
        }

        // Pure vanilla autofit (goal variant + Confirm) unless the custom solver was explicitly requested
        if (!customFitRequested) {
            super.doFit(current, target, maxSMods, delegate);
            return;
        }

        // Persist picker selections on top-level player refit
        if (!fittingModule && delegate.isPlayerCampaignRefit()) {
            ProfileStore.saveToCommon(activeProfile);
        }

        boolean player = fleetCommander != null && fleetCommander.isPlayer();

        if (!fittingModule) {
            fittedWeapons.clear();
            fittedFighters.clear();
            availableMods = new LinkedHashSet<String>(delegate.getAvailableHullmods());
        }

        AutofitDecisionReport report = !fittingModule ? new AutofitDecisionReport() : null;
        boolean strip = isChecked(STRIP);

        if (report != null) {
            String shipName = buildShipDisplayName(current, delegate);
            String hullSizeStr = formatHullSize(current.getHullSize());
            String modeStr;
            if (target == null) {
                modeStr = "Custom Autofit";
            } else if (activeProfile.isKeepVanillaBaseline()) {
                String tName = target.getDisplayName() != null && !target.getDisplayName().isEmpty()
                        ? target.getDisplayName() : target.getHullVariantId();
                modeStr = "Goal variant: " + tName;
            } else {
                modeStr = "Custom Autofit (no goal variant)";
            }
            FitPreset activePreset = activeProfile.getPreset();
            report.setHeader(shipName, hullSizeStr, activePreset.getDisplayName(), activePreset.getCategoryLabel(), modeStr, strip);
            if (activePreset == FitPreset.SCRAPPER) {
                report.addNote("Scrapper (Zero-Spend): Market buying disabled");
            }
        }

        current.setMayAutoAssignWeapons(false);
        if (target != null && target.getStationModules() != null) {
            current.getStationModules().putAll(target.getStationModules());
        }

        // Handle multi-module ships cleanly (exact vanilla invariant)
        int modIndex = 0;
        for (String slotId : current.getStationModules().keySet()) {
            ShipVariantAPI moduleCurrent = current.getModuleVariant(slotId);
            boolean forceClone = false;
            if (moduleCurrent == null && target != null) {
                forceClone = true;
                moduleCurrent = target.getModuleVariant(slotId);
            }
            if (moduleCurrent == null) continue;
            if (moduleCurrent.isStockVariant() || forceClone) {
                moduleCurrent = moduleCurrent.clone();
                moduleCurrent.setSource(VariantSource.REFIT);
                if (!forceClone) {
                    moduleCurrent.setHullVariantId(moduleCurrent.getHullVariantId() + "_" + modIndex);
                }
            }
            modIndex++;
            ShipVariantAPI moduleTarget = target != null ? target.getModuleVariant(slotId) : null;

            fittingModule = true;
            doFit(moduleCurrent, moduleTarget, 0, delegate);
            fittingModule = false;

            current.setModuleVariant(slotId, moduleCurrent);
        }

        current.setSource(VariantSource.REFIT);
        slotsToSkip.clear();
        baysToSkip.clear();

        // Strip if enabled (preserves existing S-mods and built-in hullmods)
        if (strip) {
            stripWeapons(current, delegate);
            stripFighters(current, delegate);
            current.setNumFluxCapacitors(0);
            current.setNumFluxVents(0);
            if (delegate.isPlayerCampaignRefit()) {
                for (String modId : computeStripRemovals(current, delegate)) {
                    current.removeMod(modId);
                }
            } else {
                current.clearHullMods();
            }
            if (!fittingModule) {
                delegate.syncUIWithVariant(current);
            }
        } else {
            slotsToSkip.addAll(current.getFittedWeaponSlots());
            for (String keptSlotId : current.getFittedWeaponSlots()) {
                if (report != null) {
                    WeaponSpecAPI ws = current.getWeaponSpec(keptSlotId);
                    if (ws != null) {
                        int op = Math.round(ws.getOrdnancePointCost(stats, current.getStatsForOpCosts()));
                        report.addFittedWeapon(ws.getWeaponName(), formatWeaponSize(ws.getSize()), op,
                                AutofitDecisionReport.ItemSource.KEPT_ON_SHIP, 0);
                    }
                }
            }
            for (int i = 0; i < 20; i++) {
                String wingId = current.getWingId(i);
                if (wingId != null && !wingId.isEmpty()) {
                    baysToSkip.add(i);
                    if (report != null) {
                        FighterWingSpecAPI fw = current.getWing(i);
                        if (fw != null) {
                            int op = Math.round(fw.getOpCost(current.getStatsForOpCosts()));
                            report.addFittedFighter(fw.getWingName(), "Bay", op,
                                    AutofitDecisionReport.ItemSource.KEPT_ON_SHIP, 0);
                        }
                    }
                }
            }
        }

        if (report != null) {
            Set<String> special = new LinkedHashSet<String>();
            special.addAll(current.getHullSpec().getBuiltInMods());
            special.addAll(current.getSMods());
            special.addAll(current.getPermaMods());
            report.setPreservedSpecialHullmods(special.size());
        }

        // ==================== STAGE 1: HULLMODS ====================
        if (!fittingModule) {
            applyPlannedHullmods(current, target, delegate, report);
            refreshMemberStats(delegate);
        }

        // Enforce Scrapper / Zero-Spend market lock (0 credits spent)
        boolean scrapperZeroSpend = (activeProfile.getPreset() == FitPreset.SCRAPPER);
        boolean origBuyMarket = isChecked(BUY_FROM_MARKET);
        boolean origBuyBlackMarket = isChecked(BUY_FROM_BLACK_MARKET);
        if (scrapperZeroSpend) {
            setOptionChecked(BUY_FROM_MARKET, false);
            setOptionChecked(BUY_FROM_BLACK_MARKET, false);
        }
        try {
            // ==================== STAGE 1.5: FIGHTERS ====================
            if (current.getHullSpec().getFighterBays() > 0) {
                applyPlannedFighters(current, target, delegate, report);
            }

            // ==================== STAGE 2: WEAPONS ====================
            applyPlannedWeapons(current, target, delegate, report);
            refreshMemberStats(delegate);
        } finally {
            if (scrapperZeroSpend) {
                setOptionChecked(BUY_FROM_MARKET, origBuyMarket);
                setOptionChecked(BUY_FROM_BLACK_MARKET, origBuyBlackMarket);
            }
        }

        // ==================== STAGE 3: VENTS & CAPACITORS ====================
        applyPlannedFlux(current, delegate, report);

        // Weapon groups & UI sync
        if (target != null && target.getDisplayName() != null) {
            current.setVariantDisplayName(target.getDisplayName());
        } else if (current.getDisplayName() == null || current.getDisplayName().trim().isEmpty()) {
            current.setVariantDisplayName("Custom " + activeProfile.getPreset().getDisplayName());
        }

        // "Smart Weapon Groups by Default" (LunaLib). When it is off the player's own groups are left alone:
        // with a vanilla goal variant its groups are used, without one the ship's current groups are kept.
        boolean organizeGroups = WeaponGroupPlanner.shouldOrganize(activeProfile, player);
        boolean keepExistingGroups = player && !organizeGroups && target == null;
        if (keepExistingGroups) {
            // Only drop weapon slots that no longer hold a weapon after the fit; everything else stays as it was.
            List<WeaponGroupSpec> existingGroups = new ArrayList<WeaponGroupSpec>(current.getWeaponGroups());
            current.getWeaponGroups().clear();
            for (WeaponGroupSpec group : existingGroups) {
                WeaponGroupSpec kept = new WeaponGroupSpec(group.getType());
                kept.setAutofireOnByDefault(group.isAutofireOnByDefault());
                for (String slotId : group.getSlots()) {
                    if (current.getWeaponId(slotId) != null) {
                        kept.addSlot(slotId);
                    }
                }
                if (!kept.getSlots().isEmpty()) {
                    current.addWeaponGroup(kept);
                }
            }
        } else {
            current.getWeaponGroups().clear();
            if (target != null) {
                for (WeaponGroupSpec group : target.getWeaponGroups()) {
                    WeaponGroupSpec copy = new WeaponGroupSpec(group.getType());
                    copy.setAutofireOnByDefault(group.isAutofireOnByDefault());
                    for (String slotId : group.getSlots()) {
                        if (current.getWeaponId(slotId) != null) {
                            copy.addSlot(slotId);
                        }
                    }
                    if (!copy.getSlots().isEmpty()) {
                        current.addWeaponGroup(copy);
                    }
                }
            }
        }

        if (organizeGroups) {
            // Regroup for the player: groups copied from the planned target variant are in planner/slot order,
            // which could put HE ahead of Kinetic. Smart Weapon Groups guarantees Kinetic, HE, Missiles, PD order.
            WeaponGroupPlanner.applyToVariant(current);
        } else if (!player) {
            current.getWeaponGroups().clear();
        }

        refreshMemberStats(delegate);
        if (!fittingModule) {
            delegate.syncUIWithVariant(current);
        }

        // ==================== FINALIZE REPORT & DISPLAY ====================
        if (report != null) {
            int maxOP = current.getHullSpec().getOrdnancePoints(stats);
            int usedOP = current.computeOPCost(stats);
            report.setOpSummary(usedOP, maxOP);

            ProfileStore.saveLastReport(report);

            // Quiet decision summary: written to starsector.log only (no popup window).
            log.info("CustomAutofit decision summary:\n" + report.formatCompactSummary());
        }
    }

    /**
     * Hullmods that "Strip First" removes in a player campaign refit: every non-built-in hullmod except S-mods and
     * perma-mods that the refit rules allow to be removed right now. Like vanilla, this does NOT depend on whether the
     * hullmod's modspec is unlocked. Shared by doFit and the dry-run preview so both always agree.
     */
    static List<String> computeStripRemovals(ShipVariantAPI current, AutofitPluginDelegate delegate) {
        List<String> out = new ArrayList<String>();
        for (String modId : new ArrayList<String>(current.getNonBuiltInHullmods())) {
            if (current.getSMods().contains(modId) || current.getPermaMods().contains(modId)) continue;
            if (delegate.canAddRemoveHullmodInPlayerCampaignRefit(modId)) out.add(modId);
        }
        return out;
    }

    private void showSafeMessageDialog(String message) {
        if (message == null || message.trim().isEmpty()) return;
        try {
            if (Global.getSector() != null && Global.getSector().getCampaignUI() != null) {
                CampaignUIAPI ui = Global.getSector().getCampaignUI();
                ui.showMessageDialog(message);
            }
        } catch (Throwable t) {
            log.warn("CustomAutofit: could not show error message dialog", t);
        }
    }

    private void refreshMemberStats(AutofitPluginDelegate delegate) {
        try {
            FleetMemberAPI member = delegate.getFleetMember();
            if (member != null) {
                member.updateStats();
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyPlannedHullmods(ShipVariantAPI current, ShipVariantAPI target,
                                      AutofitPluginDelegate delegate, AutofitDecisionReport report) {
        ShipHullSpecAPI hull = current.getHullSpec();
        HullmodPlanner.HullSizeCategory sizeCat = toHullSizeCategory(current.getHullSize());
        boolean isPhase = hull.isPhase();
        boolean hasShield = hull.getShieldType() != null && hull.getShieldType() != ShieldType.NONE;
        int fighterBays = hull.getFighterBays();
        EnumSet<ShipTypeHints> hints = hull.getHints();
        boolean isPureCarrier = fighterBays >= 2 && hints != null && hints.contains(ShipTypeHints.CARRIER);

        int maxOP = hull.getOrdnancePoints(stats);
        int unusedOP = Math.max(0, maxOP - current.computeOPCost(stats));

        Set<String> existing = new LinkedHashSet<String>(current.getHullMods());
        int existingLogi = 0;
        for (String id : current.getNonBuiltInHullmods()) {
            HullModSpecAPI spec = Misc.getMod(id);
            if (spec != null && spec.hasUITag(HullMods.TAG_UI_LOGISTICS)) {
                existingLogi++;
            }
        }

        HullmodPlanner.ShipHullContext shipCtx = new HullmodPlanner.ShipHullContext(
                sizeCat, isPhase, hasShield, fighterBays, isPureCarrier,
                maxOP, unusedOP, existing, existingLogi
        );

        List<String> userSelected = HullmodPlanner.filterToUnlocked(activeProfile.getSelectedHullmods(), availableMods);
        List<String> vanillaBaseline = new ArrayList<String>();
        if (target != null) {
            for (String id : target.getNonBuiltInHullmods()) {
                vanillaBaseline.add(id);
            }
        }

        Set<String> candidateIds = new LinkedHashSet<String>();
        candidateIds.addAll(userSelected);
        candidateIds.addAll(vanillaBaseline);
        candidateIds.add(HullmodPlanner.ID_ITU);
        candidateIds.add(HullmodPlanner.ID_DTC);
        candidateIds.add(HullmodPlanner.ID_EXPANDED_DECK_CREW);
        candidateIds.add(HullmodPlanner.ID_HARDENED_SUBSYSTEMS);
        candidateIds.add(HullmodPlanner.ID_MISSILE_RACKS);
        candidateIds.add(HullmodPlanner.ID_ECCM);
        candidateIds.add(HullmodPlanner.ID_PD_AI);
        candidateIds.add(HullmodPlanner.ID_ADVANCED_OPTICS);

        Map<String, HullmodPlanner.HullmodInfo> catalog = new HashMap<String, HullmodPlanner.HullmodInfo>();
        ShipAPI ship = delegate.getShip();
        for (String id : candidateIds) {
            HullModSpecAPI spec = Misc.getMod(id);
            if (spec == null) continue;
            boolean available = availableMods != null && availableMods.contains(id);
            if (delegate.isPlayerCampaignRefit() && !delegate.canAddRemoveHullmodInPlayerCampaignRefit(id)) {
                available = false;
            }
            boolean applicable = true;
            if (ship != null && spec.getEffect() != null) {
                ShipVariantAPI orig = ship.getVariant();
                try {
                    ship.setVariantForHullmodCheckOnly(current);
                    applicable = spec.getEffect().isApplicableToShip(ship);
                } catch (Throwable t) {
                    applicable = false;
                } finally {
                    if (orig != null) ship.setVariantForHullmodCheckOnly(orig);
                }
            }
            boolean logistics = spec.hasUITag(HullMods.TAG_UI_LOGISTICS);
            boolean phaseOnly = spec.hasTag(HullMods.TAG_PHASE);
            boolean nonPhaseOnly = spec.hasTag(HullMods.TAG_NON_PHASE);
            boolean shieldOnly = spec.hasTag(Tags.HULLMOD_REQ_SHIELDS) || spec.hasTag(Tags.HULLMOD_SHIELDS) || isKnownShieldHullmod(id);
            int cost = spec.getCostFor(current.getHullSize());

            catalog.put(id, new HullmodPlanner.HullmodInfo(
                    id, cost, logistics, phaseOnly, nonPhaseOnly, shieldOnly, applicable, available
            ));
        }

        HullmodPlanner.HullmodPlanResult plan = hullmodPlanner.plan(
                shipCtx, activeProfile, userSelected, vanillaBaseline, catalog
        );

        for (HullmodPlanner.PlannedHullmod pm : plan.installedDetails) {
            int opLeft = Math.max(0, maxOP - current.computeOPCost(stats));
            float spent = addModIfPossible(pm.id, delegate, current, opLeft);
            if (report != null) {
                if (spent >= 0f && current.hasHullMod(pm.id)) {
                    report.addInstalledHullmod(pm.id, getHullmodDisplayName(pm.id), Math.round(spent), pm.sourceTag);
                } else {
                    report.addSkippedHullmod(pm.id, getHullmodDisplayName(pm.id), "Rejected by ship refit rules");
                }
            }
        }

        if (report != null) {
            for (HullmodPlanner.SkippedHullmodReason sk : plan.skippedUserHullmods) {
                report.addSkippedHullmod(sk.id, getHullmodDisplayName(sk.id), sk.reason);
            }
        }
    }

    private void applyPlannedFighters(ShipVariantAPI current, ShipVariantAPI target,
                                      AutofitPluginDelegate delegate, AutofitDecisionReport report) {
        int numBays = Global.getSettings().computeNumFighterBays(current);
        if (numBays <= 0) return;

        int maxOP = current.getHullSpec().getOrdnancePoints(stats);
        FitPreset activePreset = activeProfile.getPreset();
        FighterRolePreference fighterRolePref = activeProfile.getFighterRolePreference();
        int existingEscorts = 0;
        int existingBombers = 0;
        for (int b = 0; b < numBays; b++) {
            FighterWingSpecAPI keptW = current.getWing(b);
            if (keptW != null) {
                WingRole kr = FighterRolePreference.resolveWingRole(keptW);
                if (kr == WingRole.BOMBER) existingBombers++;
                else if (FighterRolePreference.isEscortRole(kr)) existingEscorts++;
            }
        }
        for (int bay = 0; bay < numBays; bay++) {
            if (baysToSkip.contains(bay)) continue;
            if (current.getWingId(bay) != null) continue;

            int opLeft = Math.max(0, maxOP - current.computeOPCost(stats));
            if (opLeft <= 0) break;

            List<AvailableFighter> fighters = getFighters(delegate);
            String desiredWingId = (target != null && activeProfile.isKeepVanillaBaseline()) ? target.getWingId(bay) : null;

            AvailableFighter best = null;
            float bestScore = Float.NEGATIVE_INFINITY;

            for (AvailableFighter af : fighters) {
                if (af.getQuantity() <= 0 || af.getWingSpec() == null) continue;
                FighterWingSpecAPI spec = af.getWingSpec();
                float opCost = spec.getOpCost(current.getStatsForOpCosts());
                if (opCost > opLeft) continue;

                WingRole wingRole = FighterRolePreference.resolveWingRole(spec);
                float score = opCost * 1.5f
                        + FighterRolePreference.scoreWingRole(wingRole, activePreset, fighterRolePref,
                                bay, numBays, existingEscorts, existingBombers);
                if (desiredWingId != null && desiredWingId.equals(af.getId())) {
                    score += 80f;
                }
                if (delegate.isPriority(spec)) {
                    score += 18f;
                }
                // Strongly prefer free Cargo/Storage over Market/Black Market
                AutofitDecisionReport.ItemSource src = classifyFighterSource(af);
                if (activeProfile.getPreset() == FitPreset.SCRAPPER
                        && (src == AutofitDecisionReport.ItemSource.MARKET
                        || src == AutofitDecisionReport.ItemSource.BLACK_MARKET
                        || af.getPrice() > 0f)) {
                    continue;
                }
                if (src == AutofitDecisionReport.ItemSource.CARGO || src == AutofitDecisionReport.ItemSource.STORAGE) {
                    score += 22f;
                } else if (src == AutofitDecisionReport.ItemSource.BLACK_MARKET) {
                    score -= 6f;
                }

                if (score > bestScore) {
                    bestScore = score;
                    best = af;
                }
            }

            if (best != null) {
                delegate.fitFighterInSlot(bay, best, current);
                fittedFighters.put(current.getHullVariantId() + "_" + bay, best);
                WingRole chosenRole = FighterRolePreference.resolveWingRole(best.getWingSpec());
                if (chosenRole == WingRole.BOMBER) existingBombers++;
                else if (FighterRolePreference.isEscortRole(chosenRole)) existingEscorts++;
                if (report != null) {
                    int op = Math.round(best.getWingSpec().getOpCost(current.getStatsForOpCosts()));
                    AutofitDecisionReport.ItemSource src = classifyFighterSource(best);
                    int price = (src == AutofitDecisionReport.ItemSource.MARKET || src == AutofitDecisionReport.ItemSource.BLACK_MARKET)
                            ? Math.round(best.getPrice()) : 0;
                    report.addFittedFighter(best.getWingSpec().getWingName(), "Bay", op, src, price);
                }
            }
        }
    }

    private boolean isKnownShieldHullmod(String id) {
        return HullMods.HARDENED_SHIELDS.equals(id)
                || HullMods.STABILIZEDSHIELDEMITTER.equals(id)
                || HullMods.EXTENDED_SHIELDS.equals(id)
                || HullMods.FRONT_SHIELD_CONVERSION.equals(id)
                || HullMods.OMNI_SHIELD_CONVERSION.equals(id)
                || HullMods.ACCELERATED_SHIELDS.equals(id)
                || "frontemitter".equals(id)
                || "adaptiveshields".equals(id);
    }

    private void applyPlannedWeapons(ShipVariantAPI current, ShipVariantAPI target,
                                     AutofitPluginDelegate delegate, AutofitDecisionReport report) {
        ShipHullSpecAPI hull = current.getHullSpec();
        List<WeaponSlotAPI> mountableSlots = new ArrayList<WeaponSlotAPI>();
        int forwardNonMissileSlots = 0;

        for (WeaponSlotAPI slot : hull.getAllWeaponSlotsCopy()) {
            if (slot.isDecorative() || slot.isBuiltIn() || slot.isHidden()
                    || slot.isSystemSlot() || slot.isStationModule()) continue;
            if (slotsToSkip.contains(slot.getId())) continue;
            mountableSlots.add(slot);
            if (slot.getWeaponType() != WeaponType.MISSILE && Math.abs(slot.getAngle()) <= 60f) {
                forwardNonMissileSlots++;
            }
        }
        if (mountableSlots.isEmpty()) return;

        Map<String, WeaponSlotAPI> slotMap = new LinkedHashMap<String, WeaponSlotAPI>();
        List<WeaponPlanner.SlotSpec> slotSpecs = new ArrayList<WeaponPlanner.SlotSpec>();
        for (WeaponSlotAPI slot : mountableSlots) {
            slotMap.put(slot.getId(), slot);
            String targetWepId = target != null ? target.getWeaponId(slot.getId()) : null;
            WeaponSpecAPI targetWepSpec = (targetWepId != null && target != null) ? target.getWeaponSpec(slot.getId()) : null;
            WeaponPlanner.SlotRole role = classifySlotRole(slot, targetWepSpec, forwardNonMissileSlots);
            slotSpecs.add(new WeaponPlanner.SlotSpec(
                    slot.getId(),
                    toSlotSize(slot.getSlotSize()),
                    role,
                    slot.isHardpoint(),
                    slot.getAngle(),
                    targetWepId,
                    slot.getLocation() != null ? slot.getLocation().x : Float.NaN,
                    slot.getLocation() != null ? slot.getLocation().y : Float.NaN,
                    slot.getArc(),
                    slot.getWeaponType() != null ? slot.getWeaponType().name() : ""
            ));
        }

        List<AvailableWeapon> availableWeapons = getWeapons(delegate);
        if (availableWeapons.isEmpty()) return;

        Map<String, AvailableWeapon> candidateToAvailable = new HashMap<String, AvailableWeapon>();
        List<WeaponPlanner.WeaponCandidate> candidates = new ArrayList<WeaponPlanner.WeaponCandidate>();

        int idx = 0;
        for (AvailableWeapon aw : availableWeapons) {
            if (aw.getQuantity() <= 0 || aw.getSpec() == null) continue;
            WeaponSpecAPI spec = aw.getSpec();
            DerivedWeaponStatsAPI ds = spec.getDerivedStats();
            if (ds == null) continue;

            Set<String> compat = new HashSet<String>();
            for (WeaponSlotAPI slot : mountableSlots) {
                if (slot.weaponFits(spec)) {
                    compat.add(slot.getId());
                }
            }
            if (compat.isEmpty()) continue;

            String key = aw.getId() + "#" + (idx++);
            candidateToAvailable.put(key, aw);

            EnumSet<AIHints> aiHints = spec.getAIHints();
            boolean purePD = aiHints != null && aiHints.contains(AIHints.PD) && !aiHints.contains(AIHints.PD_ALSO);
            boolean pdAlso = aiHints != null && aiHints.contains(AIHints.PD_ALSO);
            boolean strike = aiHints != null && aiHints.contains(AIHints.STRIKE);
            boolean isBlackMarket = aw.getSubmarket() != null && aw.getSubmarket().getPlugin() != null
                    && aw.getSubmarket().getPlugin().isBlackMarket();

            float opCost = aw.getOPCost(stats, delegate.getShip() != null ? delegate.getShip().getMutableStats() : null);

            candidates.add(new WeaponPlanner.WeaponCandidate(
                    key,
                    aw.getId(),
                    toSlotSize(spec.getSize()),
                    toDamageCategory(spec.getDamageType()),
                    spec.getType() == WeaponType.MISSILE,
                    spec.isBeam(),
                    purePD,
                    pdAlso,
                    strike,
                    spec.getMaxRange(),
                    ds.getSustainedDps(),
                    Math.max(ds.getDps(), ds.getSustainedDps()),
                    ds.getSustainedFluxPerSecond(),
                    ds.getFluxPerDam(),
                    opCost,
                    aw.getPrice(),
                    isBlackMarket,
                    delegate.isPriority(spec),
                    aw.getQuantity(),
                    compat
            ));
        }

        int maxOP = hull.getOrdnancePoints(stats);
        int unusedOP = Math.max(0, maxOP - current.computeOPCost(stats));
        boolean hasSO = current.hasHullMod(HullMods.SAFETYOVERRIDES);
        boolean hasRangeMod = current.hasHullMod(HullMods.INTEGRATED_TARGETING_UNIT)
                || current.hasHullMod(HullMods.DEDICATED_TARGETING_CORE)
                || current.hasHullMod(HullMods.ADVANCED_TARGETING_CORE);

        WeaponPlanner.ShipWeaponContext shipCtx = new WeaponPlanner.ShipWeaponContext(
                toHullSizeCategory(current.getHullSize()),
                maxOP,
                unusedOP,
                hull.getFluxDissipation(),
                getMaxVents(current.getHullSize()),
                hasSO,
                hasRangeMod,
                hull.isPhase(),
                hull.getFighterBays() >= 2
        );

        WeaponPlanner.WeaponPlanResult result = weaponPlanner.plan(shipCtx, slotSpecs, candidates, activeProfile);

        for (Map.Entry<String, WeaponPlanner.WeaponCandidate> entry : result.assignments.entrySet()) {
            WeaponSlotAPI slot = slotMap.get(entry.getKey());
            AvailableWeapon aw = candidateToAvailable.get(entry.getValue().candidateKey);
            if (slot == null || aw == null || aw.getQuantity() <= 0) continue;

            int opLeft = Math.max(0, maxOP - current.computeOPCost(stats));
            float opCost = aw.getOPCost(stats, delegate.getShip() != null ? delegate.getShip().getMutableStats() : null);
            if (opCost > opLeft) continue;

            delegate.fitWeaponInSlot(slot, aw, current);
            fittedWeapons.put(current.getHullVariantId() + "_" + slot.getId(), aw);

            if (report != null) {
                AutofitDecisionReport.ItemSource src = classifyWeaponSource(aw);
                int price = (src == AutofitDecisionReport.ItemSource.MARKET || src == AutofitDecisionReport.ItemSource.BLACK_MARKET)
                        ? Math.round(aw.getPrice()) : 0;
                String slotDesc = formatWeaponSize(slot.getSlotSize()) + " " + formatWeaponType(slot.getWeaponType());
                report.addFittedWeapon(aw.getSpec().getWeaponName(), slotDesc, Math.round(opCost), src, price);
            }
        }
    }

    private void applyPlannedFlux(ShipVariantAPI current, AutofitPluginDelegate delegate, AutofitDecisionReport report) {
        ShipHullSpecAPI hull = current.getHullSpec();
        int maxOP = hull.getOrdnancePoints(stats);
        int unusedOP = Math.max(0, maxOP - current.computeOPCost(stats));

        int maxVents = getMaxVents(current.getHullSize());
        int maxCaps = getMaxCaps(current.getHullSize());

        float totalWeaponFlux = 0f;
        for (String slotId : current.getFittedWeaponSlots()) {
            WeaponSpecAPI wspec = current.getWeaponSpec(slotId);
            if (wspec != null && wspec.getDerivedStats() != null) {
                totalWeaponFlux += wspec.getDerivedStats().getSustainedFluxPerSecond();
            }
        }

        float shieldUpkeep = 0f;
        if (hull.getShieldType() != null && hull.getShieldType() != ShieldType.NONE && hull.getShieldSpec() != null) {
            shieldUpkeep = hull.getShieldSpec().getUpkeepCost();
        }

        boolean hasSO = current.hasHullMod(HullMods.SAFETYOVERRIDES);
        float dissMult = hasSO ? 2.0f : 1.0f;
        if (delegate.getShip() != null && delegate.getShip().getMutableStats() != null) {
            float liveMult = delegate.getShip().getMutableStats().getFluxDissipation().getModifiedValue()
                    / Math.max(1f, hull.getFluxDissipation() + current.getNumFluxVents() * 10f);
            if (liveMult > 0.5f && liveMult < 4.0f) {
                dissMult = liveMult;
            }
        }

        if (unusedOP > 0) {
            int distCost = getPostMaxModCost(HullMods.FLUX_DISTRIBUTOR, current, delegate);
            int coilCost = getPostMaxModCost(HullMods.FLUX_COIL, current, delegate);

            FluxPlanner.FluxContext fluxCtx = new FluxPlanner.FluxContext(
                    unusedOP,
                    current.getNumFluxVents(),
                    current.getNumFluxCapacitors(),
                    maxVents,
                    maxCaps,
                    hull.getFluxDissipation(),
                    hull.getFluxCapacity(),
                    totalWeaponFlux,
                    shieldUpkeep,
                    dissMult,
                    hull.isPhase(),
                    hull.getFighterBays() >= 2,
                    hasSO,
                    distCost,
                    coilCost
            );

            FluxPlanner.FluxPlanResult plan = fluxPlanner.plan(fluxCtx, activeProfile.getPreset());

            if (plan.ventsToAdd > 0) {
                addVents(plan.ventsToAdd, current, maxVents);
            }
            if (plan.capsToAdd > 0) {
                addCapacitors(plan.capsToAdd, current, maxCaps);
            }
            for (String modId : plan.postMaxFluxHullmods) {
                int opLeft = Math.max(0, maxOP - current.computeOPCost(stats));
                float spent = addModIfPossible(modId, delegate, current, opLeft);
                if (report != null && spent >= 0f && current.hasHullMod(modId)) {
                    report.addInstalledHullmod(modId, getHullmodDisplayName(modId), Math.round(spent), "Leftover OP");
                }
            }

            // Safely spend any tiny residual OP on vents/caps if not maxed (never exceeding maxOP)
            int residual = Math.max(0, maxOP - current.computeOPCost(stats));
            if (residual > 0) {
                if (hull.isPhase() || activeProfile.getPreset() == FitPreset.BURST || activeProfile.getPreset() == FitPreset.MISSILE_BOAT) {
                    int addedC = addCapacitors(residual, current, maxCaps);
                    residual -= addedC;
                    if (residual > 0) addVents(residual, current, maxVents);
                } else {
                    int addedV = addVents(residual, current, maxVents);
                    residual -= addedV;
                    if (residual > 0) addCapacitors(residual, current, maxCaps);
                }
            }
        }

        if (report != null) {
            HullmodPlanner.HullSizeCategory repSize = toHullSizeCategory(current.getHullSize());
            float distBonus = current.hasHullMod(HullMods.FLUX_DISTRIBUTOR)
                    ? AutofitPreviewSnapshot.fluxDistributorBonus(repSize) : 0f;
            float coilBonus = current.hasHullMod(HullMods.FLUX_COIL)
                    ? AutofitPreviewSnapshot.fluxCoilBonus(repSize) : 0f;
            float effDiss = (hull.getFluxDissipation() + current.getNumFluxVents() * 10f + distBonus) * dissMult;
            float cap = hull.getFluxCapacity() + current.getNumFluxCapacitors() * 200f + coilBonus;
            report.setFluxSummary(
                    current.getNumFluxVents(), maxVents,
                    current.getNumFluxCapacitors(), maxCaps,
                    totalWeaponFlux, shieldUpkeep,
                    effDiss, cap
            );
        }
    }

    private AutofitDecisionReport.ItemSource classifyWeaponSource(AvailableWeapon aw) {
        if (aw == null || aw.getSubmarket() == null) {
            return AutofitDecisionReport.ItemSource.CARGO;
        }
        if (aw.getPrice() <= 0f) {
            return AutofitDecisionReport.ItemSource.STORAGE;
        }
        if (aw.getSubmarket().getPlugin() != null && aw.getSubmarket().getPlugin().isBlackMarket()) {
            return AutofitDecisionReport.ItemSource.BLACK_MARKET;
        }
        return AutofitDecisionReport.ItemSource.MARKET;
    }

    private AutofitDecisionReport.ItemSource classifyFighterSource(AvailableFighter af) {
        if (af == null || af.getSubmarket() == null) {
            return AutofitDecisionReport.ItemSource.CARGO;
        }
        if (af.getPrice() <= 0f) {
            return AutofitDecisionReport.ItemSource.STORAGE;
        }
        if (af.getSubmarket().getPlugin() != null && af.getSubmarket().getPlugin().isBlackMarket()) {
            return AutofitDecisionReport.ItemSource.BLACK_MARKET;
        }
        return AutofitDecisionReport.ItemSource.MARKET;
    }

    private String buildShipDisplayName(ShipVariantAPI current, AutofitPluginDelegate delegate) {
        String hullName = current.getHullSpec().getHullNameWithDashClass();
        try {
            FleetMemberAPI member = delegate.getFleetMember();
            if (member != null && member.getShipName() != null && !member.getShipName().trim().isEmpty()) {
                return member.getShipName() + " (" + hullName + ")";
            }
        } catch (Throwable ignored) {
        }
        return hullName;
    }

    private int getPostMaxModCost(String modId, ShipVariantAPI current, AutofitPluginDelegate delegate) {
        if (fittingModule) return -1;
        if (current.hasHullMod(modId)) return -1;
        if (activeProfile.getExcludedHullmods().contains(modId)) return -1;
        if (availableMods == null || !availableMods.contains(modId)) return -1;
        if (delegate.isPlayerCampaignRefit() && !delegate.canAddRemoveHullmodInPlayerCampaignRefit(modId)) return -1;
        HullModSpecAPI spec = Misc.getMod(modId);
        if (spec == null) return -1;
        return spec.getCostFor(current.getHullSize());
    }

    private WeaponPlanner.SlotRole classifySlotRole(WeaponSlotAPI slot, WeaponSpecAPI targetWepSpec, int forwardNonMissileSlots) {
        if (slot.getWeaponType() == WeaponType.MISSILE) {
            return WeaponPlanner.SlotRole.MISSILE;
        }
        if (slot.getSlotSize() == WeaponSize.SMALL && forwardNonMissileSlots > 0) {
            if (Math.abs(slot.getAngle()) > 60f) {
                return WeaponPlanner.SlotRole.POINT_DEFENSE;
            }
            if (targetWepSpec != null && targetWepSpec.getAIHints() != null
                    && targetWepSpec.getAIHints().contains(AIHints.PD)
                    && !targetWepSpec.getAIHints().contains(AIHints.PD_ALSO)) {
                return WeaponPlanner.SlotRole.POINT_DEFENSE;
            }
        }
        return WeaponPlanner.SlotRole.PRIMARY;
    }

    private HullmodPlanner.HullSizeCategory toHullSizeCategory(HullSize size) {
        if (size == null) return HullmodPlanner.HullSizeCategory.CRUISER;
        switch (size) {
            case FRIGATE: return HullmodPlanner.HullSizeCategory.FRIGATE;
            case DESTROYER: return HullmodPlanner.HullSizeCategory.DESTROYER;
            case CRUISER: return HullmodPlanner.HullSizeCategory.CRUISER;
            case CAPITAL_SHIP: return HullmodPlanner.HullSizeCategory.CAPITAL;
            default: return HullmodPlanner.HullSizeCategory.FRIGATE;
        }
    }

    private WeaponPlanner.SlotSize toSlotSize(WeaponSize size) {
        if (size == null) return WeaponPlanner.SlotSize.SMALL;
        switch (size) {
            case LARGE: return WeaponPlanner.SlotSize.LARGE;
            case MEDIUM: return WeaponPlanner.SlotSize.MEDIUM;
            default: return WeaponPlanner.SlotSize.SMALL;
        }
    }

    private WeaponPlanner.DamageCategory toDamageCategory(DamageType type) {
        if (type == null) return WeaponPlanner.DamageCategory.ENERGY;
        switch (type) {
            case KINETIC: return WeaponPlanner.DamageCategory.KINETIC;
            case HIGH_EXPLOSIVE: return WeaponPlanner.DamageCategory.HIGH_EXPLOSIVE;
            case FRAGMENTATION: return WeaponPlanner.DamageCategory.FRAGMENTATION;
            default: return WeaponPlanner.DamageCategory.ENERGY;
        }
    }

    private static String formatHullSize(HullSize size) {
        if (size == null) return "Ship";
        switch (size) {
            case FRIGATE: return "Frigate";
            case DESTROYER: return "Destroyer";
            case CRUISER: return "Cruiser";
            case CAPITAL_SHIP: return "Capital";
            default: return "Ship";
        }
    }

    private static String formatWeaponSize(WeaponSize size) {
        if (size == null) return "Small";
        switch (size) {
            case LARGE: return "Large";
            case MEDIUM: return "Medium";
            default: return "Small";
        }
    }

    private static String formatWeaponType(WeaponType type) {
        if (type == null) return "";
        switch (type) {
            case BALLISTIC: return "Ballistic";
            case ENERGY: return "Energy";
            case MISSILE: return "Missile";
            case HYBRID: return "Hybrid";
            case COMPOSITE: return "Composite";
            case SYNERGY: return "Synergy";
            case UNIVERSAL: return "Universal";
            default: return "";
        }
    }

    /**
     * Pure dry-run preview of the 3-stage solver (Hullmods -> Fighters & Weapons -> Vents & Caps).
     * NEVER mutates current, delegate, or credits.
     */
    public AutofitPreviewSnapshot computeDryRunPreview(
            ShipVariantAPI current,
            AutofitPluginDelegate delegate,
            FitPreset preset,
            Set<String> selectedHullmods,
            boolean useCargo,
            boolean useStorage,
            boolean buyMarket,
            boolean buyBlackMarket,
            boolean stripBeforeFit) {
        return computeDryRunPreview(current, delegate, preset, FighterRolePreference.AUTO,
                selectedHullmods, useCargo, useStorage, buyMarket, buyBlackMarket, stripBeforeFit);
    }

    public AutofitPreviewSnapshot computeDryRunPreview(
            ShipVariantAPI current,
            AutofitPluginDelegate delegate,
            FitPreset preset,
            FighterRolePreference fighterRolePref,
            Set<String> selectedHullmods,
            boolean useCargo,
            boolean useStorage,
            boolean buyMarket,
            boolean buyBlackMarket,
            boolean stripBeforeFit) {
        if (current == null || current.getHullSpec() == null || delegate == null) {
            return AutofitPreviewSnapshot.error(preset, "No ship selected.");
        }
        try {
            FitPreset effPreset = preset != null ? preset : FitPreset.BALANCED;
            boolean scrapper = (effPreset == FitPreset.SCRAPPER);
            boolean effBuyMarket = !scrapper && buyMarket;
            boolean effBuyBlackMarket = !scrapper && buyBlackMarket;

            AutofitProfile previewProfile = activeProfile != null ? activeProfile.copy() : new AutofitProfile();
            previewProfile.setPreset(effPreset);
            previewProfile.setSelectedHullmods(selectedHullmods != null ? selectedHullmods : new LinkedHashSet<String>());

            ShipHullSpecAPI hull = current.getHullSpec();
            int maxOP = hull.getOrdnancePoints(stats);
            int maxVents = getMaxVents(current.getHullSize());
            int maxCaps = getMaxCaps(current.getHullSize());

            int hullmodsOP = 0;
            int weaponsOP = 0;
            int fightersOP = 0;
            int vents = 0;
            int caps = 0;
            int marketCost = 0;
            int blackMarketCost = 0;
            float totalWeaponFlux = 0f;

            Set<String> virtualMods = new LinkedHashSet<String>();
            virtualMods.addAll(hull.getBuiltInMods());
            virtualMods.addAll(current.getSMods());
            virtualMods.addAll(current.getPermaMods());

            List<AutofitPreviewSnapshot.PlannedHullmod> plannedHullmods = new ArrayList<AutofitPreviewSnapshot.PlannedHullmod>();
            List<AutofitPreviewSnapshot.SkippedHullmod> skippedHullmods = new ArrayList<AutofitPreviewSnapshot.SkippedHullmod>();
            Map<String, AutofitPreviewSnapshot.GroupedItem> groupedWeapons = new LinkedHashMap<String, AutofitPreviewSnapshot.GroupedItem>();
            Map<String, AutofitPreviewSnapshot.GroupedItem> groupedFighters = new LinkedHashMap<String, AutofitPreviewSnapshot.GroupedItem>();
            Map<String, String> plannedSlotWeapons = new LinkedHashMap<String, String>();

            Set<String> keptSlots = new HashSet<String>();
            Set<Integer> keptBays = new HashSet<Integer>();
            int keptWeaponCount = 0;
            int keptFighterCount = 0;

            // Track stripped weapons/fighters so when stripBeforeFit && useCargo they are virtually available in Cargo
            Map<String, Integer> strippedWeaponCounts = new LinkedHashMap<String, Integer>();
            Map<String, WeaponSpecAPI> strippedWeaponSpecs = new HashMap<String, WeaponSpecAPI>();
            Map<String, Integer> strippedFighterCounts = new LinkedHashMap<String, Integer>();
            Map<String, FighterWingSpecAPI> strippedFighterSpecs = new HashMap<String, FighterWingSpecAPI>();

            int existingLogi = 0;
            if (!stripBeforeFit) {
                for (String id : current.getNonBuiltInHullmods()) {
                    if (virtualMods.contains(id)) continue;
                    virtualMods.add(id);
                    HullModSpecAPI spec = Misc.getMod(id);
                    int op = spec != null ? spec.getCostFor(current.getHullSize()) : 0;
                    hullmodsOP += op;
                    if (spec != null && spec.hasUITag(HullMods.TAG_UI_LOGISTICS)) {
                        existingLogi++;
                    }
                    plannedHullmods.add(new AutofitPreviewSnapshot.PlannedHullmod(
                            id, getHullmodDisplayName(id), op,
                            selectedHullmods != null && selectedHullmods.contains(id),
                            true, "Kept on ship"));
                }
                for (String slotId : current.getFittedWeaponSlots()) {
                    WeaponSlotAPI slot = hull.getWeaponSlot(slotId);
                    if (slot != null && slot.isBuiltIn()) continue;
                    keptSlots.add(slotId);
                    WeaponSpecAPI ws = current.getWeaponSpec(slotId);
                    if (ws != null) {
                        plannedSlotWeapons.put(slotId, ws.getWeaponId());
                        int op = Math.round(ws.getOrdnancePointCost(stats, current.getStatsForOpCosts()));
                        weaponsOP += op;
                        keptWeaponCount++;
                        if (ws.getDerivedStats() != null) {
                            totalWeaponFlux += ws.getDerivedStats().getSustainedFluxPerSecond();
                        }
                        AutofitPreviewSnapshot.addGroupedItem(groupedWeapons, ws.getWeaponName(),
                                formatWeaponSize(ws.getSize()), op,
                                AutofitDecisionReport.ItemSource.KEPT_ON_SHIP, 0);
                    }
                }
                for (int i = 0; i < 20; i++) {
                    String wingId = current.getWingId(i);
                    if (wingId != null && !wingId.isEmpty()) {
                        keptBays.add(i);
                        FighterWingSpecAPI fw = current.getWing(i);
                        if (fw != null) {
                            int op = Math.round(fw.getOpCost(current.getStatsForOpCosts()));
                            fightersOP += op;
                            keptFighterCount++;
                            AutofitPreviewSnapshot.addGroupedItem(groupedFighters, fw.getWingName(),
                                    "Bay", op, AutofitDecisionReport.ItemSource.KEPT_ON_SHIP, 0);
                        }
                    }
                }
                vents = Math.min(maxVents, Math.max(0, current.getNumFluxVents()));
                caps = Math.min(maxCaps, Math.max(0, current.getNumFluxCapacitors()));
            } else {
                // Hullmods that Strip First cannot remove (dock-only mods away from port) stay on the ship, exactly as in doFit
                if (delegate.isPlayerCampaignRefit()) {
                    Set<String> removed = new LinkedHashSet<String>(computeStripRemovals(current, delegate));
                    for (String id : current.getNonBuiltInHullmods()) {
                        if (removed.contains(id) || virtualMods.contains(id)) continue;
                        virtualMods.add(id);
                        HullModSpecAPI spec = Misc.getMod(id);
                        int op = spec != null ? spec.getCostFor(current.getHullSize()) : 0;
                        hullmodsOP += op;
                        if (spec != null && spec.hasUITag(HullMods.TAG_UI_LOGISTICS)) {
                            existingLogi++;
                        }
                        plannedHullmods.add(new AutofitPreviewSnapshot.PlannedHullmod(
                                id, getHullmodDisplayName(id), op,
                                selectedHullmods != null && selectedHullmods.contains(id),
                                true, "Kept on ship (cannot be removed here)"));
                    }
                }
                // Collect non-built-in currently mounted weapons/fighters that stripping returns to Cargo
                for (String slotId : current.getFittedWeaponSlots()) {
                    WeaponSlotAPI slot = hull.getWeaponSlot(slotId);
                    if (slot != null && slot.isBuiltIn()) continue;
                    WeaponSpecAPI ws = current.getWeaponSpec(slotId);
                    if (ws != null) {
                        String wid = ws.getWeaponId();
                        Integer c = strippedWeaponCounts.get(wid);
                        strippedWeaponCounts.put(wid, c != null ? c + 1 : 1);
                        strippedWeaponSpecs.put(wid, ws);
                    }
                }
                for (int i = 0; i < 20; i++) {
                    String wingId = current.getWingId(i);
                    if (wingId != null && !wingId.isEmpty()) {
                        FighterWingSpecAPI fw = current.getWing(i);
                        if (fw != null) {
                            Integer c = strippedFighterCounts.get(wingId);
                            strippedFighterCounts.put(wingId, c != null ? c + 1 : 1);
                            strippedFighterSpecs.put(wingId, fw);
                        }
                    }
                }
            }

            // Built-in weapon flux still counts toward total weapon flux
            for (WeaponSlotAPI slot : hull.getAllWeaponSlotsCopy()) {
                if (slot.isBuiltIn()) {
                    WeaponSpecAPI ws = current.getWeaponSpec(slot.getId());
                    if (ws != null && ws.getDerivedStats() != null) {
                        totalWeaponFlux += ws.getDerivedStats().getSustainedFluxPerSecond();
                    }
                }
            }

            int remainingOP = Math.max(0, maxOP - (hullmodsOP + weaponsOP + fightersOP + vents + caps));

            // ==================== STAGE 1: HULLMODS DRY-RUN ====================
            Set<String> availMods = new LinkedHashSet<String>();
            if (delegate.getAvailableHullmods() != null) {
                availMods.addAll(delegate.getAvailableHullmods());
            }

            HullmodPlanner.HullSizeCategory sizeCat = toHullSizeCategory(current.getHullSize());
            boolean isPhase = hull.isPhase();
            boolean hasShield = hull.getShieldType() != null && hull.getShieldType() != ShieldType.NONE;
            int fighterBays = hull.getFighterBays();
            EnumSet<ShipTypeHints> hints = hull.getHints();
            boolean isPureCarrier = fighterBays >= 2 && hints != null && hints.contains(ShipTypeHints.CARRIER);

            HullmodPlanner.ShipHullContext hullCtx = new HullmodPlanner.ShipHullContext(
                    sizeCat, isPhase, hasShield, fighterBays, isPureCarrier,
                    maxOP, remainingOP, virtualMods, existingLogi
            );

            List<String> userSelectedList = HullmodPlanner.filterToUnlocked(previewProfile.getSelectedHullmods(), availMods);
            Set<String> candidateIds = new LinkedHashSet<String>();
            candidateIds.addAll(userSelectedList);
            candidateIds.add(HullmodPlanner.ID_ITU);
            candidateIds.add(HullmodPlanner.ID_DTC);
            candidateIds.add(HullmodPlanner.ID_EXPANDED_DECK_CREW);
            candidateIds.add(HullmodPlanner.ID_HARDENED_SUBSYSTEMS);
            candidateIds.add(HullmodPlanner.ID_MISSILE_RACKS);
            candidateIds.add(HullmodPlanner.ID_ECCM);
            candidateIds.add(HullmodPlanner.ID_PD_AI);
            candidateIds.add(HullmodPlanner.ID_ADVANCED_OPTICS);

            Map<String, HullmodPlanner.HullmodInfo> catalog = new HashMap<String, HullmodPlanner.HullmodInfo>();
            ShipAPI ship = delegate.getShip();
            for (String id : candidateIds) {
                HullModSpecAPI spec = Misc.getMod(id);
                if (spec == null) continue;
                boolean available = availMods.contains(id);
                if (delegate.isPlayerCampaignRefit() && !delegate.canAddRemoveHullmodInPlayerCampaignRefit(id)) {
                    available = false;
                }
                boolean applicable = true;
                if (ship != null && spec.getEffect() != null) {
                    ShipVariantAPI orig = ship.getVariant();
                    try {
                        ship.setVariantForHullmodCheckOnly(current);
                        applicable = spec.getEffect().isApplicableToShip(ship);
                    } catch (Throwable t) {
                        applicable = false;
                    } finally {
                        if (orig != null) ship.setVariantForHullmodCheckOnly(orig);
                    }
                }
                boolean logistics = spec.hasUITag(HullMods.TAG_UI_LOGISTICS);
                boolean phaseOnly = spec.hasTag(HullMods.TAG_PHASE);
                boolean nonPhaseOnly = spec.hasTag(HullMods.TAG_NON_PHASE);
                boolean shieldOnly = spec.hasTag(Tags.HULLMOD_REQ_SHIELDS) || spec.hasTag(Tags.HULLMOD_SHIELDS) || isKnownShieldHullmod(id);
                int opCost = spec.getCostFor(current.getHullSize());
                catalog.put(id, new HullmodPlanner.HullmodInfo(
                        id, opCost, logistics, phaseOnly, nonPhaseOnly, shieldOnly, applicable, available));
            }

            HullmodPlanner.HullmodPlanResult modPlan = hullmodPlanner.plan(
                    hullCtx, previewProfile, userSelectedList, new ArrayList<String>(), catalog);
            Set<String> userSelSet = new LinkedHashSet<String>(userSelectedList);

            for (HullmodPlanner.PlannedHullmod pm : modPlan.installedDetails) {
                if (pm.opCost <= remainingOP && !virtualMods.contains(pm.id)) {
                    remainingOP -= pm.opCost;
                    hullmodsOP += pm.opCost;
                    virtualMods.add(pm.id);
                    plannedHullmods.add(new AutofitPreviewSnapshot.PlannedHullmod(
                            pm.id, getHullmodDisplayName(pm.id), pm.opCost,
                            userSelSet.contains(pm.id), false, pm.sourceTag));
                }
            }
            for (HullmodPlanner.SkippedHullmodReason sk : modPlan.skippedUserHullmods) {
                skippedHullmods.add(new AutofitPreviewSnapshot.SkippedHullmod(
                        sk.id, getHullmodDisplayName(sk.id), sk.reason));
            }

            // ==================== STAGE 1.5: FIGHTERS DRY-RUN ====================
            int numBays = Global.getSettings().computeNumFighterBays(current);
            int fittedFightersCount = keptFighterCount;
            if (numBays > 0 && remainingOP > 0) {
                List<AvailableFighter> rawFighters = delegate.getAvailableFighters();
                Map<AvailableFighter, Integer> remainingFighterQty = new LinkedHashMap<AvailableFighter, Integer>();
                if (rawFighters != null) {
                    for (AvailableFighter af : rawFighters) {
                        if (af == null || af.getQuantity() <= 0 || af.getWingSpec() == null) continue;
                        AutofitDecisionReport.ItemSource src = classifyFighterSource(af);
                        if (!isSourceAllowed(src, useCargo, useStorage, effBuyMarket, effBuyBlackMarket, scrapper, af.getPrice())) {
                            continue;
                        }
                        remainingFighterQty.put(af, af.getQuantity());
                    }
                }
                Map<String, Integer> virtualStrippedFighters = new LinkedHashMap<String, Integer>();
                if (stripBeforeFit && useCargo) {
                    virtualStrippedFighters.putAll(strippedFighterCounts);
                }

                FighterRolePreference effFighterRole = fighterRolePref != null ? fighterRolePref : FighterRolePreference.AUTO;
                int prevExistingEscorts = 0;
                int prevExistingBombers = 0;
                for (Integer kb : keptBays) {
                    FighterWingSpecAPI keptW = current.getWing(kb.intValue());
                    if (keptW != null) {
                        WingRole kr = FighterRolePreference.resolveWingRole(keptW);
                        if (kr == WingRole.BOMBER) prevExistingBombers++;
                        else if (FighterRolePreference.isEscortRole(kr)) prevExistingEscorts++;
                    }
                }

                for (int bay = 0; bay < numBays; bay++) {
                    if (keptBays.contains(bay)) continue;
                    if (remainingOP <= 0) break;

                    AvailableFighter bestAf = null;
                    String bestStrippedId = null;
                    float bestScore = Float.NEGATIVE_INFINITY;

                    for (Map.Entry<AvailableFighter, Integer> e : remainingFighterQty.entrySet()) {
                        if (e.getValue() <= 0) continue;
                        AvailableFighter af = e.getKey();
                        FighterWingSpecAPI spec = af.getWingSpec();
                        float opCost = spec.getOpCost(current.getStatsForOpCosts());
                        if (opCost > remainingOP) continue;
                        WingRole wr = FighterRolePreference.resolveWingRole(spec);
                        float score = opCost * 1.5f + (delegate.isPriority(spec) ? 18f : 0f)
                                + FighterRolePreference.scoreWingRole(wr, effPreset, effFighterRole,
                                        bay, numBays, prevExistingEscorts, prevExistingBombers);
                        AutofitDecisionReport.ItemSource src = classifyFighterSource(af);
                        if (src == AutofitDecisionReport.ItemSource.CARGO || src == AutofitDecisionReport.ItemSource.STORAGE) {
                            score += 22f;
                        } else if (src == AutofitDecisionReport.ItemSource.BLACK_MARKET) {
                            score -= 6f;
                        }
                        if (score > bestScore) {
                            bestScore = score;
                            bestAf = af;
                            bestStrippedId = null;
                        }
                    }

                    for (Map.Entry<String, Integer> e : virtualStrippedFighters.entrySet()) {
                        if (e.getValue() <= 0) continue;
                        FighterWingSpecAPI spec = strippedFighterSpecs.get(e.getKey());
                        if (spec == null) continue;
                        float opCost = spec.getOpCost(current.getStatsForOpCosts());
                        if (opCost > remainingOP) continue;
                        WingRole wr = FighterRolePreference.resolveWingRole(spec);
                        float score = opCost * 1.5f + (delegate.isPriority(spec) ? 18f : 0f) + 22f
                                + FighterRolePreference.scoreWingRole(wr, effPreset, effFighterRole,
                                        bay, numBays, prevExistingEscorts, prevExistingBombers);
                        if (score > bestScore) {
                            bestScore = score;
                            bestAf = null;
                            bestStrippedId = e.getKey();
                        }
                    }

                    if (bestAf != null) {
                        FighterWingSpecAPI spec = bestAf.getWingSpec();
                        WingRole chosenR = FighterRolePreference.resolveWingRole(spec);
                        if (chosenR == WingRole.BOMBER) prevExistingBombers++;
                        else if (FighterRolePreference.isEscortRole(chosenR)) prevExistingEscorts++;
                        int op = Math.round(spec.getOpCost(current.getStatsForOpCosts()));
                        remainingOP -= op;
                        fightersOP += op;
                        fittedFightersCount++;
                        remainingFighterQty.put(bestAf, remainingFighterQty.get(bestAf) - 1);
                        AutofitDecisionReport.ItemSource src = classifyFighterSource(bestAf);
                        int price = (src == AutofitDecisionReport.ItemSource.MARKET || src == AutofitDecisionReport.ItemSource.BLACK_MARKET)
                                ? Math.round(bestAf.getPrice()) : 0;
                        if (src == AutofitDecisionReport.ItemSource.MARKET) marketCost += price;
                        else if (src == AutofitDecisionReport.ItemSource.BLACK_MARKET) blackMarketCost += price;
                        AutofitPreviewSnapshot.addGroupedItem(groupedFighters, spec.getWingName(), "Bay", op, src, price);
                    } else if (bestStrippedId != null) {
                        FighterWingSpecAPI spec = strippedFighterSpecs.get(bestStrippedId);
                        WingRole chosenR = FighterRolePreference.resolveWingRole(spec);
                        if (chosenR == WingRole.BOMBER) prevExistingBombers++;
                        else if (FighterRolePreference.isEscortRole(chosenR)) prevExistingEscorts++;
                        int op = Math.round(spec.getOpCost(current.getStatsForOpCosts()));
                        remainingOP -= op;
                        fightersOP += op;
                        fittedFightersCount++;
                        virtualStrippedFighters.put(bestStrippedId, virtualStrippedFighters.get(bestStrippedId) - 1);
                        AutofitPreviewSnapshot.addGroupedItem(groupedFighters, spec.getWingName(), "Bay", op,
                                AutofitDecisionReport.ItemSource.CARGO, 0);
                    }
                }
            }

            // ==================== STAGE 2: WEAPONS DRY-RUN ====================
            List<WeaponSlotAPI> mountableSlots = new ArrayList<WeaponSlotAPI>();
            int forwardNonMissileSlots = 0;
            for (WeaponSlotAPI slot : hull.getAllWeaponSlotsCopy()) {
                if (slot.isDecorative() || slot.isBuiltIn() || slot.isHidden()
                        || slot.isSystemSlot() || slot.isStationModule()) continue;
                if (keptSlots.contains(slot.getId())) continue;
                mountableSlots.add(slot);
                if (slot.getWeaponType() != WeaponType.MISSILE && Math.abs(slot.getAngle()) <= 60f) {
                    forwardNonMissileSlots++;
                }
            }

            int fittedWeaponsCount = keptWeaponCount;
            if (!mountableSlots.isEmpty() && remainingOP > 0) {
                List<WeaponPlanner.SlotSpec> slotSpecs = new ArrayList<WeaponPlanner.SlotSpec>();
                for (WeaponSlotAPI slot : mountableSlots) {
                    WeaponPlanner.SlotRole role = classifySlotRole(slot, null, forwardNonMissileSlots);
                    slotSpecs.add(new WeaponPlanner.SlotSpec(
                            slot.getId(),
                            toSlotSize(slot.getSlotSize()),
                            role,
                            slot.isHardpoint(),
                            slot.getAngle(),
                            null,
                            slot.getLocation() != null ? slot.getLocation().x : Float.NaN,
                            slot.getLocation() != null ? slot.getLocation().y : Float.NaN,
                            slot.getArc(),
                            slot.getWeaponType() != null ? slot.getWeaponType().name() : ""
                    ));
                }

                List<WeaponPlanner.WeaponCandidate> candidates = new ArrayList<WeaponPlanner.WeaponCandidate>();
                Map<String, WeaponSpecAPI> keyToSpec = new HashMap<String, WeaponSpecAPI>();
                Map<String, AutofitDecisionReport.ItemSource> keyToSource = new HashMap<String, AutofitDecisionReport.ItemSource>();
                Map<String, Integer> keyToPrice = new HashMap<String, Integer>();

                int idx = 0;
                List<AvailableWeapon> rawWeapons = delegate.getAvailableWeapons();
                if (rawWeapons != null) {
                    for (AvailableWeapon aw : rawWeapons) {
                        if (aw == null || aw.getQuantity() <= 0 || aw.getSpec() == null) continue;
                        AutofitDecisionReport.ItemSource src = classifyWeaponSource(aw);
                        if (!isSourceAllowed(src, useCargo, useStorage, effBuyMarket, effBuyBlackMarket, scrapper, aw.getPrice())) {
                            continue;
                        }
                        WeaponSpecAPI spec = aw.getSpec();
                        DerivedWeaponStatsAPI ds = spec.getDerivedStats();
                        if (ds == null) continue;

                        Set<String> compat = new HashSet<String>();
                        for (WeaponSlotAPI slot : mountableSlots) {
                            if (slot.weaponFits(spec)) compat.add(slot.getId());
                        }
                        if (compat.isEmpty()) continue;

                        String key = aw.getId() + "#" + (idx++);
                        keyToSpec.put(key, spec);
                        keyToSource.put(key, src);
                        int price = (src == AutofitDecisionReport.ItemSource.MARKET || src == AutofitDecisionReport.ItemSource.BLACK_MARKET)
                                ? Math.round(aw.getPrice()) : 0;
                        keyToPrice.put(key, price);

                        EnumSet<AIHints> aiHints = spec.getAIHints();
                        boolean purePD = aiHints != null && aiHints.contains(AIHints.PD) && !aiHints.contains(AIHints.PD_ALSO);
                        boolean pdAlso = aiHints != null && aiHints.contains(AIHints.PD_ALSO);
                        boolean strike = aiHints != null && aiHints.contains(AIHints.STRIKE);
                        boolean isBM = (src == AutofitDecisionReport.ItemSource.BLACK_MARKET);
                        float opCost = aw.getOPCost(stats, ship != null ? ship.getMutableStats() : null);

                        candidates.add(new WeaponPlanner.WeaponCandidate(
                                key, aw.getId(), toSlotSize(spec.getSize()), toDamageCategory(spec.getDamageType()),
                                spec.getType() == WeaponType.MISSILE, spec.isBeam(),
                                purePD, pdAlso, strike, spec.getMaxRange(),
                                ds.getSustainedDps(), Math.max(ds.getDps(), ds.getSustainedDps()),
                                ds.getSustainedFluxPerSecond(), ds.getFluxPerDam(),
                                opCost, aw.getPrice(), isBM, delegate.isPriority(spec),
                                aw.getQuantity(), compat
                        ));
                    }
                }

                // Include weapons stripped from ship as virtual Cargo items
                if (stripBeforeFit && useCargo) {
                    for (Map.Entry<String, Integer> e : strippedWeaponCounts.entrySet()) {
                        WeaponSpecAPI spec = strippedWeaponSpecs.get(e.getKey());
                        if (spec == null || spec.getDerivedStats() == null) continue;
                        DerivedWeaponStatsAPI ds = spec.getDerivedStats();
                        Set<String> compat = new HashSet<String>();
                        for (WeaponSlotAPI slot : mountableSlots) {
                            if (slot.weaponFits(spec)) compat.add(slot.getId());
                        }
                        if (compat.isEmpty()) continue;

                        String key = e.getKey() + "#stripped#" + (idx++);
                        keyToSpec.put(key, spec);
                        keyToSource.put(key, AutofitDecisionReport.ItemSource.CARGO);
                        keyToPrice.put(key, 0);

                        EnumSet<AIHints> aiHints = spec.getAIHints();
                        boolean purePD = aiHints != null && aiHints.contains(AIHints.PD) && !aiHints.contains(AIHints.PD_ALSO);
                        boolean pdAlso = aiHints != null && aiHints.contains(AIHints.PD_ALSO);
                        boolean strike = aiHints != null && aiHints.contains(AIHints.STRIKE);
                        float opCost = spec.getOrdnancePointCost(stats, ship != null ? ship.getMutableStats() : null);

                        candidates.add(new WeaponPlanner.WeaponCandidate(
                                key, e.getKey(), toSlotSize(spec.getSize()), toDamageCategory(spec.getDamageType()),
                                spec.getType() == WeaponType.MISSILE, spec.isBeam(),
                                purePD, pdAlso, strike, spec.getMaxRange(),
                                ds.getSustainedDps(), Math.max(ds.getDps(), ds.getSustainedDps()),
                                ds.getSustainedFluxPerSecond(), ds.getFluxPerDam(),
                                opCost, 0f, false, delegate.isPriority(spec),
                                e.getValue(), compat
                        ));
                    }
                }

                if (!candidates.isEmpty()) {
                    boolean hasSO = virtualMods.contains(HullMods.SAFETYOVERRIDES);
                    boolean hasRangeMod = virtualMods.contains(HullMods.INTEGRATED_TARGETING_UNIT)
                            || virtualMods.contains(HullMods.DEDICATED_TARGETING_CORE)
                            || virtualMods.contains(HullMods.ADVANCED_TARGETING_CORE);

                    WeaponPlanner.ShipWeaponContext shipCtx = new WeaponPlanner.ShipWeaponContext(
                            sizeCat, maxOP, remainingOP, hull.getFluxDissipation(), maxVents,
                            hasSO, hasRangeMod, isPhase, fighterBays >= 2
                    );

                    WeaponPlanner.WeaponPlanResult wepPlan = weaponPlanner.plan(shipCtx, slotSpecs, candidates, previewProfile);
                    for (Map.Entry<String, WeaponPlanner.WeaponCandidate> entry : wepPlan.assignments.entrySet()) {
                        WeaponPlanner.WeaponCandidate cand = entry.getValue();
                        WeaponSpecAPI spec = keyToSpec.get(cand.candidateKey);
                        if (spec == null) continue;
                        int op = Math.round(cand.opCost);
                        if (op > remainingOP) continue;
                        remainingOP -= op;
                        weaponsOP += op;
                        fittedWeaponsCount++;
                        totalWeaponFlux += cand.sustainedFluxPerSec;
                        plannedSlotWeapons.put(entry.getKey(), spec.getWeaponId());

                        AutofitDecisionReport.ItemSource src = keyToSource.get(cand.candidateKey);
                        int price = keyToPrice.containsKey(cand.candidateKey) ? keyToPrice.get(cand.candidateKey) : 0;
                        if (src == AutofitDecisionReport.ItemSource.MARKET) marketCost += price;
                        else if (src == AutofitDecisionReport.ItemSource.BLACK_MARKET) blackMarketCost += price;

                        AutofitPreviewSnapshot.addGroupedItem(groupedWeapons, spec.getWeaponName(),
                                formatWeaponSize(spec.getSize()), op, src, price);
                    }
                }
            }

            // ==================== STAGE 3: VENTS & CAPACITORS DRY-RUN ====================
            float shieldUpkeep = 0f;
            if (hasShield && hull.getShieldSpec() != null) {
                shieldUpkeep = hull.getShieldSpec().getUpkeepCost();
            }
            boolean hasSO = virtualMods.contains(HullMods.SAFETYOVERRIDES);
            float dissMult = hasSO ? 2.0f : 1.0f;

            if (remainingOP > 0) {
                int distCost = (!virtualMods.contains(HullMods.FLUX_DISTRIBUTOR) && availMods.contains(HullMods.FLUX_DISTRIBUTOR))
                        ? getModCostSafe(HullMods.FLUX_DISTRIBUTOR, current.getHullSize()) : -1;
                int coilCost = (!virtualMods.contains(HullMods.FLUX_COIL) && availMods.contains(HullMods.FLUX_COIL))
                        ? getModCostSafe(HullMods.FLUX_COIL, current.getHullSize()) : -1;

                FluxPlanner.FluxContext fluxCtx = new FluxPlanner.FluxContext(
                        remainingOP, vents, caps, maxVents, maxCaps,
                        hull.getFluxDissipation(), hull.getFluxCapacity(),
                        totalWeaponFlux, shieldUpkeep, dissMult,
                        isPhase, fighterBays >= 2, hasSO, distCost, coilCost
                );
                FluxPlanner.FluxPlanResult fluxPlan = fluxPlanner.plan(fluxCtx, effPreset);

                int addV = Math.min(fluxPlan.ventsToAdd, Math.min(maxVents - vents, remainingOP));
                vents += addV;
                remainingOP -= addV;

                int addC = Math.min(fluxPlan.capsToAdd, Math.min(maxCaps - caps, remainingOP));
                caps += addC;
                remainingOP -= addC;

                for (String modId : fluxPlan.postMaxFluxHullmods) {
                    int cost = HullMods.FLUX_DISTRIBUTOR.equals(modId) ? distCost : coilCost;
                    if (cost >= 0 && cost <= remainingOP && !virtualMods.contains(modId)) {
                        remainingOP -= cost;
                        hullmodsOP += cost;
                        virtualMods.add(modId);
                        plannedHullmods.add(new AutofitPreviewSnapshot.PlannedHullmod(
                                modId, getHullmodDisplayName(modId), cost, false, false, "Leftover OP"));
                    }
                }

                if (remainingOP > 0) {
                    if (isPhase || effPreset == FitPreset.BURST || effPreset == FitPreset.MISSILE_BOAT) {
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

            // Include built-in weapons in graphical preview map as well
            for (WeaponSlotAPI slot : hull.getAllWeaponSlotsCopy()) {
                if (slot != null && slot.isBuiltIn()) {
                    String builtInId = current.getWeaponId(slot.getId());
                    if (builtInId != null && !builtInId.isEmpty()) {
                        plannedSlotWeapons.put(slot.getId(), builtInId);
                    }
                }
            }

            int usedOP = hullmodsOP + weaponsOP + fightersOP + vents + caps;
            float fluxDistBonus = virtualMods.contains(HullMods.FLUX_DISTRIBUTOR)
                    ? AutofitPreviewSnapshot.fluxDistributorBonus(sizeCat) : 0f;
            float fluxCoilBonus = virtualMods.contains(HullMods.FLUX_COIL)
                    ? AutofitPreviewSnapshot.fluxCoilBonus(sizeCat) : 0f;
            float effDiss = (hull.getFluxDissipation() + vents * 10f + fluxDistBonus) * dissMult;
            float effCap = hull.getFluxCapacity() + caps * 200f + fluxCoilBonus;

            return new AutofitPreviewSnapshot(
                    effPreset,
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
                    shieldUpkeep,
                    marketCost,
                    blackMarketCost,
                    plannedHullmods,
                    skippedHullmods,
                    new ArrayList<AutofitPreviewSnapshot.GroupedItem>(groupedWeapons.values()),
                    new ArrayList<AutofitPreviewSnapshot.GroupedItem>(groupedFighters.values()),
                    fittedWeaponsCount,
                    mountableSlots.size() + keptSlots.size(),
                    fittedFightersCount,
                    Math.max(0, numBays),
                    plannedSlotWeapons,
                    null
            );
        } catch (Throwable t) {
            log.warn("CustomAutofit: dry-run preview failed", t);
            return AutofitPreviewSnapshot.error(preset, "Preview unavailable: " + t.getMessage());
        }
    }

    private boolean isSourceAllowed(AutofitDecisionReport.ItemSource src,
                                    boolean useCargo, boolean useStorage,
                                    boolean effBuyMarket, boolean effBuyBlackMarket,
                                    boolean scrapper, float price) {
        if (scrapper && (price > 0f
                || src == AutofitDecisionReport.ItemSource.MARKET
                || src == AutofitDecisionReport.ItemSource.BLACK_MARKET)) {
            return false;
        }
        switch (src) {
            case CARGO: return useCargo;
            case STORAGE: return useStorage;
            case MARKET: return effBuyMarket;
            case BLACK_MARKET: return effBuyBlackMarket;
            default: return true;
        }
    }

    private int getModCostSafe(String modId, HullSize size) {
        HullModSpecAPI spec = Misc.getMod(modId);
        return spec != null ? spec.getCostFor(size) : -1;
    }
}
