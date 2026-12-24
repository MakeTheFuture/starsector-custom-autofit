package com.makethefuture.customautofit;

import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.log4j.Logger;
import org.lwjgl.opengl.GL11;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.CoreUIAPI;
import com.fs.starfarer.api.combat.HullModEffect;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.loading.WeaponSlotAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.impl.campaign.ids.HullMods;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.loading.HullModSpecAPI;
import com.fs.starfarer.api.plugins.AutofitPlugin.AutofitPluginDelegate;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.BaseTooltipCreator;
import com.fs.starfarer.api.ui.ButtonAPI;
import com.fs.starfarer.api.ui.ButtonAPI.UICheckboxSize;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI.TooltipLocation;
import com.fs.starfarer.api.util.Misc;

/**
 * Two-column interactive overlay for Custom Autofit:
 * - Left column (~58%): Core & Specialized Presets (9-way single-select), inventory/behavior toggles,
 *   and scrollable Unlocked Hullmods picker with icons, OP costs, tags, descriptions, and tooltips.
 * - Right column (~40%): Scrollable Live Build Preview (instant dry-run with zero ship mutation and
 *   zero credits spent) showing OP breakdown, Vents/Caps, Flux Dissipation vs. Weapon Flux/s,
 *   estimated credit cost, planned/skipped hullmods, and grouped planned weapons & fighters.
 * - Opaque GL11 dark full-screen scrim + solid dark panel fill + inset panes + vertical divider.
 */
public class CustomAutofitPickerOverlay {

    private static final Logger log = Logger.getLogger(CustomAutofitPickerOverlay.class);
    private static final int KEY_ESCAPE = 1; // LWJGL Keyboard.KEY_ESCAPE

    private static volatile boolean openInstance = false;

    public static boolean isOpen() {
        return openInstance;
    }

    public interface PickerCallback {
        void onApply(FitPreset preset,
                     FighterRolePreference fighterRole,
                     Set<String> selectedHullmods,
                     boolean useCargo,
                     boolean useStorage,
                     boolean buyMarket,
                     boolean buyBlackMarket,
                     boolean stripBeforeFit);

        void onSaveOnly(FitPreset preset,
                        FighterRolePreference fighterRole,
                        Set<String> selectedHullmods,
                        boolean useCargo,
                        boolean useStorage,
                        boolean buyMarket,
                        boolean buyBlackMarket,
                        boolean stripBeforeFit);

        /** Pure dry-run preview calculation with zero ship mutation and zero credits spent. */
        AutofitPreviewSnapshot computePreview(FitPreset preset,
                                              FighterRolePreference fighterRole,
                                              Set<String> selectedHullmods,
                                              boolean useCargo,
                                              boolean useStorage,
                                              boolean buyMarket,
                                              boolean buyBlackMarket,
                                              boolean stripBeforeFit);
    }

    private final CoreUIAPI coreUI;
    private final ShipVariantAPI currentVariant;
    private final AutofitPluginDelegate delegate;
    private final PickerCallback callback;

    private FitPreset selectedPreset;
    private FighterRolePreference selectedFighterRole = FighterRolePreference.AUTO;
    private final boolean isCarrier;
    private final OfficerSkillAdvisor.Recommendation officerRec;
    private final Set<String> selectedHullmods = new LinkedHashSet<String>();
    private boolean useCargo;
    private boolean useStorage;
    private boolean buyMarket;
    private boolean buyBlackMarket;
    private boolean stripBeforeFit;
    private boolean showIncompatible = false;

    private final List<HullmodCatalogHelper.PickerEntry> allEntries = new ArrayList<HullmodCatalogHelper.PickerEntry>();
    private final Map<String, HullmodCatalogHelper.PickerEntry> entryById = new LinkedHashMap<String, HullmodCatalogHelper.PickerEntry>();
    private final Map<String, ButtonAPI> hullmodCheckboxes = new LinkedHashMap<String, ButtonAPI>();
    private final Map<FitPreset, ButtonAPI> presetButtons = new LinkedHashMap<FitPreset, ButtonAPI>();
    private final Map<FighterRolePreference, ButtonAPI> fighterRoleButtons = new LinkedHashMap<FighterRolePreference, ButtonAPI>();

    private CustomPanelAPI overlayPanel;
    private CustomPanelAPI dialogPanel;
    // Each rebuildable region lives inside its OWN holder CustomPanelAPI that is a direct child of its parent.
    // Rebuilding removes the whole holder (never the scroller-wrapped TooltipMakerAPI, which is NOT a direct child
    // when the tooltip has a scroller), so old labels can never survive underneath the new ones.
    private CustomPanelAPI listHolder;
    private CustomPanelAPI filterHolder;
    private CustomPanelAPI shipPreviewPanel;
    /** Zoom / pan of the graphical ship preview (scroll wheel zoom, left-drag pan, right-click reset). */
    private final PreviewViewportState previewView = new PreviewViewportState();
    private CustomPanelAPI previewHolder;
    private CustomPanelAPI applyHolder;
    private AutofitPreviewSnapshot currentSnapshot;
    private TooltipMakerAPI listElement;
    private TooltipMakerAPI previewElement;

    private ButtonAPI cbCargo;
    private ButtonAPI cbStorage;
    private ButtonAPI cbMarket;
    private ButtonAPI cbBlackMarket;
    private ButtonAPI cbStrip;

    // Vanilla-style tag filter bar (All / Selected / Defenses / Engines / ...) between the heading and the list
    private final Map<String, ButtonAPI> filterButtons = new LinkedHashMap<String, ButtonAPI>();
    private String activeFilter = HullmodTagFilter.ALL;
    private float filterTopY;
    private float filterBarH;
    private static final float FILTER_PILL_H = 22f;
    private static final float FILTER_ROW_PITCH = 24f;
    private static final float FILTER_PILL_GAP = 4f;

    private ButtonAPI btnClear;
    private ButtonAPI btnShowIncompat;
    private CustomPanelAPI footerBtnRow;
    private TooltipMakerAPI applyBtnElement;
    private ButtonAPI btnApply;
    private ButtonAPI btnSave;
    private ButtonAPI btnCancel;

    private int currentPreviewCredits = 0;
    private final float applyW = PickerLayout.APPLY_W;

    private LabelAPI activePresetLabel;
    private float activeDescW = 520f;
    /** Height of the fixed active-preset description box: two DEFAULT_SMALL lines plus a little air. */
    private static final float ACTIVE_DESC_H = 32f;
    private LabelAPI statusLabel;

    private PickerLayout layout;
    private float screenW;
    private float screenH;
    private float dialogW;
    private float dialogH;
    private float innerW;
    private float leftW;
    private float rightW;
    private float rightX;
    private float dividerX;
    private float titleH;
    private float leftHeaderH;
    private float footerH;
    private float listTopY;
    private float listH;
    private float shipPreviewTopY;
    private float shipPreviewH = 148f;
    private float previewTopY;
    private float previewH;
    private final float pad = 16f;
    private final float colGap = 24f;

    private boolean closed = false;

    public static boolean open(ShipVariantAPI currentVariant,
                               AutofitPluginDelegate delegate,
                               AutofitProfile profile,
                               boolean useCargo,
                               boolean useStorage,
                               boolean buyMarket,
                               boolean buyBlackMarket,
                               boolean stripBeforeFit,
                               PickerCallback callback) {
        try {
            if (Global.getSector() == null || Global.getSector().getCampaignUI() == null) return false;
            CoreUIAPI core = Global.getSector().getCampaignUI().getCore2();
            if (core == null) return false;

            CustomAutofitPickerOverlay overlay = new CustomAutofitPickerOverlay(
                    core, currentVariant, delegate, profile,
                    useCargo, useStorage, buyMarket, buyBlackMarket, stripBeforeFit, callback
            );
            overlay.show();
            return true;
        } catch (Throwable t) {
            log.warn("CustomAutofit: failed to open Hullmod Picker UI overlay", t);
            return false;
        }
    }

    private CustomAutofitPickerOverlay(CoreUIAPI coreUI,
                                       ShipVariantAPI currentVariant,
                                       AutofitPluginDelegate delegate,
                                       AutofitProfile profile,
                                       boolean useCargo,
                                       boolean useStorage,
                                       boolean buyMarket,
                                       boolean buyBlackMarket,
                                       boolean stripBeforeFit,
                                       PickerCallback callback) {
        this.coreUI = coreUI;
        this.currentVariant = currentVariant;
        this.delegate = delegate;
        this.callback = callback;

        this.selectedPreset = profile != null ? profile.getPreset() : FitPreset.BALANCED;
        this.selectedFighterRole = profile != null ? profile.getFighterRolePreference() : FighterRolePreference.AUTO;
        this.isCarrier = (currentVariant != null && currentVariant.getHullSpec() != null
                && currentVariant.getHullSpec().getFighterBays() > 0);
        PersonAPI captain = null;
        try {
            FleetMemberAPI member = delegate != null ? delegate.getFleetMember() : null;
            if (member != null) captain = member.getCaptain();
        } catch (Throwable ignored) {
        }
        this.officerRec = OfficerSkillAdvisor.analyze(captain);

        if (profile != null) {
            this.selectedHullmods.addAll(profile.getSelectedHullmods());
        }
        this.useCargo = useCargo;
        this.useStorage = useStorage;
        this.buyMarket = buyMarket;
        this.buyBlackMarket = buyBlackMarket;
        this.stripBeforeFit = stripBeforeFit;

        buildCatalogEntries(profile);

        // Only hullmods that actually have a checkbox in this window can stay selected. Anything left over from
        // another save or an older config is dropped so it can't be applied, previewed or counted.
        Set<String> visibleUnlocked = new LinkedHashSet<String>(entryById.keySet());
        if (delegate != null && delegate.getAvailableHullmods() != null) {
            visibleUnlocked.retainAll(new LinkedHashSet<String>(delegate.getAvailableHullmods()));
        }
        selectedHullmods.retainAll(visibleUnlocked);
    }

    private void buildCatalogEntries(AutofitProfile profile) {
        allEntries.clear();
        entryById.clear();

        Set<String> excluded = profile != null ? profile.getExcludedHullmods() : new LinkedHashSet<String>();
        Set<String> unlockedIds = new LinkedHashSet<String>();
        if (delegate != null && delegate.getAvailableHullmods() != null) {
            unlockedIds.addAll(delegate.getAvailableHullmods());
        }
        if (Global.getSector() != null && Global.getSector().getPlayerFaction() != null) {
            unlockedIds.addAll(Global.getSector().getPlayerFaction().getKnownHullMods());
        }

        HullSize hullSize = currentVariant != null ? currentVariant.getHullSize() : HullSize.CRUISER;
        ShipAPI ship = delegate != null ? delegate.getShip() : null;

        Set<String> builtInOrSMod = new LinkedHashSet<String>();
        if (currentVariant != null) {
            builtInOrSMod.addAll(currentVariant.getHullSpec().getBuiltInMods());
            builtInOrSMod.addAll(currentVariant.getSMods());
            builtInOrSMod.addAll(currentVariant.getPermaMods());
        }

        for (String id : unlockedIds) {
            if (id == null || id.isEmpty() || excluded.contains(id)) continue;
            HullModSpecAPI spec = Misc.getMod(id);
            if (spec == null) continue;
            if (spec.isHidden() || spec.isHiddenEverywhere()) continue;
            if (spec.hasTag(Tags.HULLMOD_DMOD)) continue;

            HullModEffect effect = spec.getEffect();
            if (effect != null && ship != null) {
                try {
                    if (!effect.showInRefitScreenModPickerFor(ship)) continue;
                } catch (Throwable ignored) {
                }
            }

            boolean applicable = true;
            String unapplicableReason = "";
            if (delegate != null && delegate.isPlayerCampaignRefit()
                    && !delegate.canAddRemoveHullmodInPlayerCampaignRefit(id)) {
                applicable = false;
                unapplicableReason = "Cannot be installed at this location (requires dock / spaceport)";
            }

            if (applicable && effect != null && ship != null) {
                ShipVariantAPI orig = ship.getVariant();
                try {
                    ship.setVariantForHullmodCheckOnly(currentVariant);
                    applicable = effect.isApplicableToShip(ship);
                    if (!applicable) {
                        String reason = effect.getUnapplicableReason(ship);
                        unapplicableReason = (reason != null && !reason.trim().isEmpty())
                                ? reason.trim()
                                : "Incompatible with this ship hull";
                    }
                } catch (Throwable t) {
                    applicable = false;
                    unapplicableReason = "Incompatible with this ship hull";
                } finally {
                    if (orig != null) {
                        try {
                            ship.setVariantForHullmodCheckOnly(orig);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }

            String fullDesc = resolveHullmodDescription(spec, effect, hullSize, ship);
            String shortDesc = HullmodCatalogHelper.summarizeOneLine(fullDesc, 92);
            String tagsSummary = HullmodCatalogHelper.formatUiTags(spec.getUITags());
            int opCost = spec.getCostFor(hullSize);
            boolean isBuiltIn = builtInOrSMod.contains(id);
            boolean isLogistics = spec.hasUITag(HullMods.TAG_UI_LOGISTICS);

            HullmodCatalogHelper.PickerEntry entry = new HullmodCatalogHelper.PickerEntry(
                    id,
                    spec.getDisplayName(),
                    spec.getSpriteName(),
                    opCost,
                    tagsSummary,
                    shortDesc,
                    fullDesc,
                    applicable,
                    unapplicableReason,
                    isBuiltIn,
                    isLogistics,
                    spec.getUITags()
            );
            allEntries.add(entry);
            entryById.put(id, entry);
        }

        HullmodCatalogHelper.sortEntries(allEntries, selectedHullmods);
    }

    private String resolveHullmodDescription(HullModSpecAPI spec, HullModEffect effect, HullSize hullSize, ShipAPI ship) {
        String raw = "";
        try {
            raw = spec.getDescription(hullSize);
        } catch (Throwable ignored) {
        }
        if (raw == null || raw.isEmpty()) return "";

        String[] params = new String[16];
        if (effect != null) {
            for (int i = 0; i < params.length; i++) {
                String p = null;
                try {
                    p = effect.getDescriptionParam(i, hullSize, ship);
                } catch (Throwable ignored) {
                }
                if (p == null) {
                    try {
                        p = effect.getDescriptionParam(i, hullSize);
                    } catch (Throwable ignored) {
                    }
                }
                params[i] = p;
            }
        }
        return HullmodCatalogHelper.formatDescriptionTemplate(raw, params);
    }

    private void show() {
        screenW = Global.getSettings().getScreenWidth();
        screenH = Global.getSettings().getScreenHeight();
        // Layout is computed in LOGICAL UI units (getScreenWidth/Height already divide by the UI scale); see PickerLayout.
        layout = PickerLayout.compute(screenW, screenH, uiScale(), isCarrier);

        dialogW = layout.dialogW;
        dialogH = layout.dialogH;
        innerW = layout.innerW;
        leftW = layout.leftW;
        rightW = layout.rightW;
        rightX = layout.rightX;
        dividerX = layout.dividerX;

        titleH = PickerLayout.TITLE_H;
        leftHeaderH = layout.leftHeaderH;
        footerH = PickerLayout.FOOTER_H;

        BaseCustomUIPanelPlugin overlayPlugin = new BaseCustomUIPanelPlugin() {
            @Override
            public void renderBelow(float alphaMult) {
                if (closed) return;
                renderOpaqueModalBackdrop(alphaMult);
            }

            @Override
            public void advance(float amount) {
                if (closed) return;
                pollInteractiveControls();
            }

            @Override
            public void processInput(List<InputEventAPI> events) {
                if (closed || events == null) return;
                for (InputEventAPI event : events) {
                    if (event.isConsumed()) continue;
                    if (event.isKeyDownEvent() && event.getEventValue() == KEY_ESCAPE) {
                        event.consume();
                        close();
                        return;
                    }
                    // Ship preview zoom / pan must see the mouse before the modal overlay swallows it
                    if (handlePreviewInput(event)) continue;
                    if (event.isMouseDownEvent() || event.isMouseUpEvent() || event.isMouseScrollEvent() || event.isMouseMoveEvent()) {
                        event.consume();
                    }
                }
            }
        };

        overlayPanel = Global.getSettings().createCustom((float) Math.ceil(screenW), (float) Math.ceil(screenH), overlayPlugin);
        dialogPanel = overlayPanel.createCustomPanel(dialogW, dialogH, new BaseCustomUIPanelPlugin());
        // Origin snapped to a whole physical pixel (1.25x would otherwise centre the window on a half pixel and blur the text)
        overlayPanel.addComponent(dialogPanel).inTL(layout.dialogX, layout.dialogY);

        // ==================== FULL-WIDTH TITLE BAR ====================
        TooltipMakerAPI titleBar = dialogPanel.createUIElement(innerW, titleH, false);
        String shipTitle = currentVariant != null ? currentVariant.getHullSpec().getHullNameWithDashClass() : "Ship";
        String hullSizeLabel = formatHullSize(currentVariant != null ? currentVariant.getHullSize() : HullSize.CRUISER);
        int maxOP = currentVariant != null ? currentVariant.getHullSpec().getOrdnancePoints(null) : 0;

        titleBar.addSectionHeading("Custom Autofit  -  " + shipTitle + " (" + hullSizeLabel + ", " + maxOP + " Base OP)",
                Misc.getTextColor(), Misc.getDarkPlayerColor(), Alignment.MID, innerW, 0f);
        dialogPanel.addUIElement(titleBar).inTL(pad, pad);

        float columnsTopY = pad + titleH + 6f;

        // ==================== LEFT COLUMN: PRESETS, TOGGLES & HULLMODS ====================
        TooltipMakerAPI leftHeader = dialogPanel.createUIElement(leftW, leftHeaderH, false);
        leftHeader.setParaFont(Fonts.DEFAULT_SMALL);

        float leftRowW = layout.leftRowW;

        // --- Core Presets ---
        leftHeader.addPara("Core Presets (Recommended for most ships):", Misc.getBrightPlayerColor(), 0f);
        float presetBtnW = layout.presetBtnW;
        CustomPanelAPI coreRow = dialogPanel.createCustomPanel(leftRowW, 24f, null);
        addPresetButton(coreRow, 0f, presetBtnW, FitPreset.BALANCED, false);
        addPresetButton(coreRow, presetBtnW + 6f, presetBtnW, FitPreset.SUSTAIN, false);
        addPresetButton(coreRow, (presetBtnW + 6f) * 2f, presetBtnW, FitPreset.BURST, false);
        leftHeader.addCustom(coreRow, 3f);

        // --- Specialized Presets ---
        leftHeader.addPara("Specialized / Out-There Presets (hover for trade-offs):", Misc.getHighlightColor(), 6f);
        CustomPanelAPI specRow1 = dialogPanel.createCustomPanel(leftRowW, 24f, null);
        addPresetButton(specRow1, 0f, presetBtnW, FitPreset.BRAWLER, true);
        addPresetButton(specRow1, presetBtnW + 6f, presetBtnW, FitPreset.SNIPER, true);
        addPresetButton(specRow1, (presetBtnW + 6f) * 2f, presetBtnW, FitPreset.MISSILE_BOAT, true);
        leftHeader.addCustom(specRow1, 3f);

        CustomPanelAPI specRow2 = dialogPanel.createCustomPanel(leftRowW, 24f, null);
        addPresetButton(specRow2, 0f, presetBtnW, FitPreset.PD_ESCORT, true);
        addPresetButton(specRow2, presetBtnW + 6f, presetBtnW, FitPreset.GLASS_CANNON, true);
        addPresetButton(specRow2, (presetBtnW + 6f) * 2f, presetBtnW, FitPreset.SCRAPPER, true);
        leftHeader.addCustom(specRow2, 3f);

        // --- Active Preset Live Description ---
        // Fixed two-line box: the label is re-texted when the preset changes, and a re-wrapped label used to grow past
        // its one-line slot and print over the Cargo / Storage / Market row below it.
        activeDescW = leftRowW;
        CustomPanelAPI activeDescRow = dialogPanel.createCustomPanel(leftRowW, ACTIVE_DESC_H, null);
        TooltipMakerAPI activeDescTt = activeDescRow.createUIElement(leftRowW, ACTIVE_DESC_H, false);
        activeDescTt.setParaFont(Fonts.DEFAULT_SMALL);
        activePresetLabel = activeDescTt.addPara(formatActivePresetLine(selectedPreset), Misc.getTextColor(), 0f);
        activeDescRow.addUIElement(activeDescTt).inTL(0f, 0f);
        leftHeader.addCustom(activeDescRow, 5f);

        // --- Inventory & Behavior Toggles (proportional 5-item bar) ---
        CustomPanelAPI togglesRow = dialogPanel.createCustomPanel(leftRowW, 22f, null);
        float[] tw = PickerLayout.toggleWidths(leftRowW);
        float wCargo = tw[0];
        float wStorage = tw[1];
        float wMarket = tw[2];
        float wBlack = tw[3];
        float wStrip = tw[4];
        float tx = 0f;
        cbCargo = addSmallToggle(togglesRow, tx, wCargo, "Cargo", "toggle:cargo", useCargo); tx += wCargo;
        cbStorage = addSmallToggle(togglesRow, tx, wStorage, "Storage", "toggle:storage", useStorage); tx += wStorage;
        cbMarket = addSmallToggle(togglesRow, tx, wMarket, "Market", "toggle:market", buyMarket); tx += wMarket;
        cbBlackMarket = addSmallToggle(togglesRow, tx, wBlack, "Black Mkt", "toggle:blackmarket", buyBlackMarket); tx += wBlack;
        cbStrip = addSmallToggle(togglesRow, tx, wStrip, "Strip First", "toggle:strip", stripBeforeFit); tx += wStrip;
        leftHeader.addCustom(togglesRow, 5f);

        // --- Carrier-only Fighter Role Override Row (hidden on non-carriers) ---
        if (isCarrier) {
            CustomPanelAPI fighterRow = dialogPanel.createCustomPanel(leftRowW, 22f, null);
            float lblW = 68f;
            TooltipMakerAPI fLbl = fighterRow.createUIElement(lblW, 22f, false);
            fLbl.setParaFont(Fonts.DEFAULT_SMALL);
            fLbl.addPara("Fighters:", Misc.getBrightPlayerColor(), 3f);
            fighterRow.addUIElement(fLbl).inTL(0f, 0f);

            FighterRolePreference[] roles = FighterRolePreference.values();
            float fGap = 5f;
            float fBtnW = (leftRowW - lblW - fGap * (roles.length - 1)) / roles.length;
            float fx = lblW;
            for (FighterRolePreference role : roles) {
                addFighterRoleButton(fighterRow, fx, fBtnW, role);
                fx += fBtnW + fGap;
            }
            leftHeader.addCustom(fighterRow, 4f);
        }

        // --- Action Bar & Hullmods Heading ---
        CustomPanelAPI actionsRow = dialogPanel.createCustomPanel(leftRowW, 24f, null);
        TooltipMakerAPI statusTT = actionsRow.createUIElement(layout.statusW, 24f, false);
        statusTT.setParaFont(Fonts.DEFAULT_SMALL);
        statusLabel = statusTT.addPara("", Misc.getHighlightColor(), 4f);
        actionsRow.addUIElement(statusTT).inTL(0f, 0f);

        TooltipMakerAPI clearTT = actionsRow.createUIElement(PickerLayout.CLEAR_BTN_W + 2f, 24f, false);
        btnClear = clearTT.addButton("Clear Selected", "action:clear",
                Misc.getBasePlayerColor(), Misc.getDarkPlayerColor(), Alignment.MID,
                com.fs.starfarer.api.ui.CutStyle.NONE, PickerLayout.CLEAR_BTN_W, 22f, 0f);
        actionsRow.addUIElement(clearTT).inTL(leftRowW - PickerLayout.CLEAR_FROM_RIGHT, 0f);

        TooltipMakerAPI incompatTT = actionsRow.createUIElement(PickerLayout.INCOMPAT_W + 2f, 24f, false);
        btnShowIncompat = incompatTT.addCheckbox(PickerLayout.INCOMPAT_W, 20f, "Show Incompatible", "action:incompat",
                UICheckboxSize.TINY, 1f);
        btnShowIncompat.setChecked(showIncompatible);
        actionsRow.addUIElement(incompatTT).inTL(leftRowW - PickerLayout.INCOMPAT_W, 0f);

        leftHeader.addCustom(actionsRow, 5f);
        leftHeader.addSectionHeading("Unlocked Hullmods (hover for details)",
                Misc.getTextColor(), Misc.getDarkPlayerColor(), Alignment.LMID, leftRowW, 4f);

        dialogPanel.addUIElement(leftHeader).inTL(pad, columnsTopY);

        // --- Scrollable Hullmod List ---
        filterTopY = columnsTopY + leftHeaderH + 2f;
        rebuildFilterBar();   // also positions the list (listTopY / listH) just below the filter pills
        rebuildHullmodList();

        // ==================== RIGHT COLUMN: LIVE BUILD PREVIEW ====================
        float previewHeaderH = 38f;
        TooltipMakerAPI rightHeader = dialogPanel.createUIElement(rightW, previewHeaderH, false);
        rightHeader.addSectionHeading(PickerText.PREVIEW_HEADING,
                Misc.getTextColor(), Misc.getDarkPlayerColor(), Alignment.MID, rightW, 0f);
        rightHeader.setParaFont(Fonts.DEFAULT_SMALL);
        rightHeader.addPara(PickerText.PREVIEW_HINT,
                Misc.getGrayColor(), 3f);
        dialogPanel.addUIElement(rightHeader).inTL(rightX, columnsTopY);

        shipPreviewTopY = columnsTopY + previewHeaderH + 2f;
        shipPreviewPanel = dialogPanel.createCustomPanel(rightW, shipPreviewH, new BaseCustomUIPanelPlugin() {
            @Override
            public void render(float alphaMult) {
                if (closed) return;
                renderGraphicalShipPreview(alphaMult);
            }
        });
        dialogPanel.addComponent(shipPreviewPanel).inTL(rightX, shipPreviewTopY);

        previewTopY = shipPreviewTopY + shipPreviewH + 6f;
        previewH = layout.previewH;
        refreshLivePreview();

        // ==================== FOOTER ACTION BUTTONS ====================
        float footerRowW = innerW - 6f;
        TooltipMakerAPI footer = dialogPanel.createUIElement(innerW, footerH, false);
        footerBtnRow = dialogPanel.createCustomPanel(footerRowW, 32f, null);

        float saveW = PickerLayout.SAVE_W;
        float cancelW = PickerLayout.CANCEL_W;
        float gap = PickerLayout.FOOTER_GAP;

        rebuildApplyButton();

        TooltipMakerAPI tSave = footerBtnRow.createUIElement(saveW, 32f, false);
        btnSave = tSave.addButton("Save Selections Only", "action:save",
                Misc.getBasePlayerColor(), Misc.getDarkPlayerColor(), Alignment.MID,
                com.fs.starfarer.api.ui.CutStyle.BL_TR, saveW, 30f, 0f);
        footerBtnRow.addUIElement(tSave).inTL(applyW + gap, 0f);

        TooltipMakerAPI tCancel = footerBtnRow.createUIElement(cancelW, 32f, false);
        btnCancel = tCancel.addButton("Cancel (Esc)", "action:cancel",
                Misc.getNegativeHighlightColor(), Misc.getDarkPlayerColor(), Alignment.MID,
                com.fs.starfarer.api.ui.CutStyle.BL_TR, cancelW, 30f, 0f);
        footerBtnRow.addUIElement(tCancel).inTL(footerRowW - cancelW, 0f);

        footer.addCustom(footerBtnRow, 4f);
        dialogPanel.addUIElement(footer).inBL(pad, pad - 2f);

        updateStatusLabel();

        openInstance = true;
        coreUI.addComponent(overlayPanel).inTL(0f, 0f);
        coreUI.bringComponentToTop(overlayPanel);
    }

    /**
     * Renders an opaque full-screen dark scrim, solid dark dialog fill, recessed left & right scroll
     * pane backgrounds, vertical column divider, and crisp Starsector border so Refit never bleeds through.
     */
    private void renderOpaqueModalBackdrop(float alphaMult) {
        if (dialogPanel == null) return;
        PositionAPI dPos = dialogPanel.getPosition();
        if (dPos == null) return;

        float dx = dPos.getX();
        float dy = dPos.getY();
        float dw = dPos.getWidth();
        float dh = dPos.getHeight();

        Color border = Misc.getBasePlayerColor();
        float br = border.getRed() / 255f;
        float bg = border.getGreen() / 255f;
        float bb = border.getBlue() / 255f;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        // 1. Full-screen dark scrim
        GL11.glColor4f(0.01f, 0.02f, 0.04f, 0.80f * alphaMult);
        drawFilledRect(0f, 0f, (float) Math.ceil(screenW), (float) Math.ceil(screenH));

        // 2. Drop shadow around dialog
        GL11.glColor4f(0.0f, 0.0f, 0.0f, 0.55f * alphaMult);
        drawFilledRect(dx - 5f, dy - 5f, dw + 10f, dh + 10f);

        // 3. Solid opaque Starsector dark panel background
        GL11.glColor4f(0.04f, 0.07f, 0.11f, 0.985f * alphaMult);
        drawFilledRect(dx, dy, dw, dh);

        // 4. Recessed dark inset behind the left hullmod scroll list (strictly inside pad..dividerX-12)
        float listBottomY = dy + dh - listTopY - listH;
        GL11.glColor4f(0.02f, 0.04f, 0.07f, 0.98f * alphaMult);
        drawFilledRect(dx + pad, listBottomY - 2f, leftW, listH + 4f);
        GL11.glLineWidth(1f);
        GL11.glColor4f(br, bg, bb, 0.35f * alphaMult);
        drawBorderRect(dx + pad, listBottomY - 2f, leftW, listH + 4f);

        // 5. Recessed dark inset behind the right Live Build Preview scroll pane (strictly inside dividerX+12..dw-pad)
        float prevBottomY = dy + dh - previewTopY - previewH;
        GL11.glColor4f(0.02f, 0.04f, 0.07f, 0.98f * alphaMult);
        drawFilledRect(dx + rightX, prevBottomY - 2f, rightW, previewH + 4f);
        GL11.glColor4f(br, bg, bb, 0.42f * alphaMult);
        drawBorderRect(dx + rightX, prevBottomY - 2f, rightW, previewH + 4f);

        // 6. Crisp vertical divider between Left and Right columns
        float colTopScreenY = dy + dh - (pad + titleH + 6f);
        float colBotScreenY = dy + footerH + pad + 4f;
        GL11.glColor4f(br, bg, bb, 0.45f * alphaMult);
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex2f(dx + dividerX, colBotScreenY);
        GL11.glVertex2f(dx + dividerX, colTopScreenY);
        GL11.glEnd();

        // 7. Subtle horizontal divider above footer
        GL11.glColor4f(br, bg, bb, 0.35f * alphaMult);
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex2f(dx + pad, dy + footerH + pad);
        GL11.glVertex2f(dx + dw - pad, dy + footerH + pad);
        GL11.glEnd();

        // 8. Crisp outer border
        GL11.glLineWidth(1.5f);
        GL11.glColor4f(br, bg, bb, 0.85f * alphaMult);
        drawBorderRect(dx, dy, dw, dh);

        GL11.glPopAttrib();
    }

    private void drawFilledRect(float x, float y, float w, float h) {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(x, y);
        GL11.glVertex2f(x + w, y);
        GL11.glVertex2f(x + w, y + h);
        GL11.glVertex2f(x, y + h);
        GL11.glEnd();
    }

    private void drawBorderRect(float x, float y, float w, float h) {
        GL11.glBegin(GL11.GL_LINE_LOOP);
        GL11.glVertex2f(x, y);
        GL11.glVertex2f(x + w, y);
        GL11.glVertex2f(x + w, y + h);
        GL11.glVertex2f(x, y + h);
        GL11.glEnd();
    }

    /**
     * Polls all buttons and checkboxes each frame and refreshes Live Build Preview immediately on any change.
     */
    private void pollInteractiveControls() {
        boolean previewDirty = false;

        // 1. Poll 9-way mutually exclusive preset radio buttons
        FitPreset clickedPreset = null;
        for (Map.Entry<FitPreset, ButtonAPI> e : presetButtons.entrySet()) {
            FitPreset preset = e.getKey();
            ButtonAPI btn = e.getValue();
            if (btn.isChecked() && preset != selectedPreset) {
                clickedPreset = preset;
                break;
            }
        }
        if (clickedPreset != null) {
            selectedPreset = clickedPreset;
            for (Map.Entry<FitPreset, ButtonAPI> e : presetButtons.entrySet()) {
                e.getValue().setChecked(e.getKey() == selectedPreset);
            }
            if (activePresetLabel != null) {
                activePresetLabel.setText(formatActivePresetLine(selectedPreset));
            }
            previewDirty = true;
        } else {
            ButtonAPI activeBtn = presetButtons.get(selectedPreset);
            if (activeBtn != null && !activeBtn.isChecked()) {
                activeBtn.setChecked(true);
            }
        }

        // 1b. Poll carrier-only fighter role buttons
        if (isCarrier && !fighterRoleButtons.isEmpty()) {
            FighterRolePreference clickedRole = null;
            for (Map.Entry<FighterRolePreference, ButtonAPI> e : fighterRoleButtons.entrySet()) {
                if (e.getValue().isChecked() && e.getKey() != selectedFighterRole) {
                    clickedRole = e.getKey();
                    break;
                }
            }
            if (clickedRole != null) {
                selectedFighterRole = clickedRole;
                for (Map.Entry<FighterRolePreference, ButtonAPI> e : fighterRoleButtons.entrySet()) {
                    e.getValue().setChecked(e.getKey() == selectedFighterRole);
                }
                previewDirty = true;
            } else {
                ButtonAPI activeRoleBtn = fighterRoleButtons.get(selectedFighterRole);
                if (activeRoleBtn != null && !activeRoleBtn.isChecked()) {
                    activeRoleBtn.setChecked(true);
                }
            }
        }

        // 2. Poll inventory & behavior toggles
        if (cbCargo != null && cbCargo.isChecked() != useCargo) {
            useCargo = cbCargo.isChecked();
            previewDirty = true;
        }
        if (cbStorage != null && cbStorage.isChecked() != useStorage) {
            useStorage = cbStorage.isChecked();
            previewDirty = true;
        }
        if (cbMarket != null && cbMarket.isChecked() != buyMarket) {
            buyMarket = cbMarket.isChecked();
            previewDirty = true;
        }
        if (cbBlackMarket != null && cbBlackMarket.isChecked() != buyBlackMarket) {
            buyBlackMarket = cbBlackMarket.isChecked();
            previewDirty = true;
        }
        if (cbStrip != null && cbStrip.isChecked() != stripBeforeFit) {
            stripBeforeFit = cbStrip.isChecked();
            previewDirty = true;
        }

        // 3. Poll Show Incompatible toggle
        if (btnShowIncompat != null && btnShowIncompat.isChecked() != showIncompatible) {
            showIncompatible = btnShowIncompat.isChecked();
            rebuildFilterBar();   // tag counts change with Show Incompatible; a now-empty tag falls back to All
            rebuildHullmodList();
        }

        // 3b. Poll the tag filter pills (mutually exclusive; filtering never touches the selection or the preview)
        if (!filterButtons.isEmpty()) {
            String clickedFilter = null;
            for (Map.Entry<String, ButtonAPI> e : filterButtons.entrySet()) {
                if (e.getValue().isChecked() && !e.getKey().equals(activeFilter)) {
                    clickedFilter = e.getKey();
                    break;
                }
            }
            if (clickedFilter != null) {
                activeFilter = clickedFilter;
                rebuildFilterBar();
                rebuildHullmodList();
            } else {
                ButtonAPI activeFilterBtn = filterButtons.get(activeFilter);
                if (activeFilterBtn != null && !activeFilterBtn.isChecked()) {
                    activeFilterBtn.setChecked(true);
                }
            }
        }

        // 4. Poll Clear Selected action button
        if (btnClear != null && btnClear.isChecked()) {
            btnClear.setChecked(false);
            clearSelectedHullmods();
            refreshFilterAfterSelectionChange(true);
            previewDirty = true;
        }

        // 5. Poll hullmod checkboxes
        boolean selectionChanged = false;
        for (Map.Entry<String, ButtonAPI> e : hullmodCheckboxes.entrySet()) {
            String modId = e.getKey();
            HullmodCatalogHelper.PickerEntry pe = entryById.get(modId);
            if (pe == null || !pe.applicable || pe.alreadyBuiltInOrSMod) continue;
            boolean checked = e.getValue().isChecked();
            boolean wasSelected = selectedHullmods.contains(modId);
            if (checked && !wasSelected) {
                selectedHullmods.add(modId);
                selectionChanged = true;
            } else if (!checked && wasSelected) {
                selectedHullmods.remove(modId);
                selectionChanged = true;
            }
        }
        if (selectionChanged) {
            updateStatusLabel();
            refreshFilterAfterSelectionChange(false);
            previewDirty = true;
        }

        if (previewDirty) {
            refreshLivePreview();
        }

        // 6. Poll footer action buttons
        if (btnCancel != null && btnCancel.isChecked()) {
            btnCancel.setChecked(false);
            close();
            return;
        }
        if (btnSave != null && btnSave.isChecked()) {
            btnSave.setChecked(false);
            close();
            if (callback != null) {
                callback.onSaveOnly(selectedPreset, selectedFighterRole, new LinkedHashSet<String>(selectedHullmods),
                        useCargo, useStorage, buyMarket, buyBlackMarket, stripBeforeFit);
            }
            return;
        }
        if (btnApply != null && btnApply.isChecked()) {
            btnApply.setChecked(false);
            close();
            if (callback != null) {
                callback.onApply(selectedPreset, selectedFighterRole, new LinkedHashSet<String>(selectedHullmods),
                        useCargo, useStorage, buyMarket, buyBlackMarket, stripBeforeFit);
            }
        }
    }

    private void refreshLivePreview() {
        if (previewHolder != null) {
            dialogPanel.removeComponent(previewHolder);
            previewHolder = null;
        }
        previewElement = null;

        previewHolder = dialogPanel.createCustomPanel(rightW, previewH, null);
        dialogPanel.addComponent(previewHolder).inTL(rightX, previewTopY);
        previewElement = previewHolder.createUIElement(layout.previewElementW, previewH, true);
        previewElement.setParaFont(Fonts.DEFAULT_SMALL);

        AutofitPreviewSnapshot snap = null;
        if (callback != null) {
            snap = callback.computePreview(selectedPreset, selectedFighterRole, new LinkedHashSet<String>(selectedHullmods),
                    useCargo, useStorage, buyMarket, buyBlackMarket, stripBeforeFit);
        }

        currentSnapshot = snap;
        currentPreviewCredits = (snap != null && (snap.errorNote == null || snap.errorNote.isEmpty()))
                ? snap.totalCost : 0;
        rebuildApplyButton();

        if (officerRec != null) {
            previewElement.addPara(officerRec.formatPreviewLine(), new Color(255, 215, 70), 2f);
        }

        if (snap == null) {
            previewElement.addPara("Preview unavailable.", Misc.getGrayColor(), 6f);
            previewHolder.addUIElement(previewElement).inTL(PickerLayout.PREVIEW_PAD_L, 0f);
            return;
        }

        if (snap.errorNote != null && !snap.errorNote.isEmpty()) {
            previewElement.addPara(snap.errorNote, Misc.getNegativeHighlightColor(), 6f);
            previewHolder.addUIElement(previewElement).inTL(PickerLayout.PREVIEW_PAD_L, 0f);
            return;
        }

        float pPad = 4f;

        // 1. OP Summary
        Color opColor = snap.freeOP == 0 ? Misc.getPositiveHighlightColor() : Misc.getHighlightColor();
        previewElement.addPara(
                "Ordnance Points:  %s / %s OP   (Free: %s OP)",
                pPad, Misc.getTextColor(), opColor,
                String.valueOf(snap.usedOP), String.valueOf(snap.maxOP), String.valueOf(snap.freeOP));
        previewElement.addPara(
                "Hullmods: " + snap.hullmodsOP + "  |  Weapons: " + snap.weaponsOP
                        + "  |  Fighters: " + snap.fightersOP
                        + "  |  Vents+Caps: " + (snap.ventsOP + snap.capacitorsOP),
                Misc.getGrayColor(), 2f);

        // 2. Flux & Mobility Snapshot
        previewElement.addSectionHeading("Flux & Mobility", Misc.getTextColor(), Misc.getDarkPlayerColor(),
                Alignment.LMID, layout.previewHeadingW, 6f);
        previewElement.addPara(
                "Vents: %s/%s   |   Capacitors: %s/%s   |   Cap: %s",
                4f, Misc.getTextColor(), Misc.getBrightPlayerColor(),
                String.valueOf(snap.vents), String.valueOf(snap.maxVents),
                String.valueOf(snap.capacitors), String.valueOf(snap.maxCapacitors),
                String.valueOf(Math.round(snap.fluxCapacity)));

        Color fluxColor;
        String fluxVerdict;
        if (snap.fluxHealth == AutofitPreviewSnapshot.FluxHealth.COMFORTABLE) {
            fluxColor = Misc.getPositiveHighlightColor();
            fluxVerdict = "Flux-Neutral";
        } else if (snap.fluxHealth == AutofitPreviewSnapshot.FluxHealth.SLIGHTLY_OVER) {
            fluxColor = Misc.getHighlightColor();
            fluxVerdict = "Slightly Over-Fluxed";
        } else {
            fluxColor = Misc.getNegativeHighlightColor();
            fluxVerdict = "Over-Fluxed";
        }

        previewElement.addPara(
                "Dissipation: %s/s  vs  Weapon Flux: %s/s  [%s]",
                2f, Misc.getTextColor(), fluxColor,
                String.valueOf(Math.round(snap.fluxDissipation)),
                String.valueOf(Math.round(snap.weaponFluxPerSec)),
                fluxVerdict);

        // 3. Estimated Credit Cost
        previewElement.addSectionHeading("Estimated Cost", Misc.getTextColor(), Misc.getDarkPlayerColor(),
                Alignment.LMID, layout.previewHeadingW, 6f);
        if (snap.totalCost <= 0) {
            previewElement.addPara("Total Cost: %s", 4f, Misc.getTextColor(),
                    Misc.getPositiveHighlightColor(), "0 cr");
        } else {
            StringBuilder costDetail = new StringBuilder();
            if (snap.marketCost > 0) {
                costDetail.append("Market: ").append(AutofitPreviewSnapshot.formatCredits(snap.marketCost));
            }
            if (snap.blackMarketCost > 0) {
                if (costDetail.length() > 0) costDetail.append("  |  ");
                costDetail.append("Black Mkt: ").append(AutofitPreviewSnapshot.formatCredits(snap.blackMarketCost));
            }
            previewElement.addPara("Total Cost: %s   (" + costDetail.toString() + ")",
                    4f, Misc.getTextColor(), Misc.getHighlightColor(),
                    AutofitPreviewSnapshot.formatCredits(snap.totalCost));
        }
        if (snap.scrapperZeroSpend) {
            previewElement.addPara("Scrapper: Market & Black Market buying disabled.",
                    Misc.getPositiveHighlightColor(), 2f);
        }

        // 4. Planned Hullmods
        previewElement.addSectionHeading("Planned Hullmods (" + snap.plannedHullmods.size() + ")",
                Misc.getTextColor(), Misc.getDarkPlayerColor(), Alignment.LMID, layout.previewHeadingW, 6f);
        if (snap.plannedHullmods.isEmpty()) {
            previewElement.addPara("None (built-in / S-mods preserved).", Misc.getGrayColor(), 3f);
        } else {
            for (AutofitPreviewSnapshot.PlannedHullmod hm : snap.plannedHullmods) {
                String tag = hm.keptExisting ? "[Kept]" : (hm.userSelected ? "[Selected]" : "[Auto]");
                Color tagCol = hm.userSelected ? Misc.getPositiveHighlightColor()
                        : (hm.keptExisting ? Misc.getGrayColor() : Misc.getBrightPlayerColor());
                previewElement.addPara(
                        "  - " + hm.name + " (" + hm.opCost + " OP)  %s",
                        2f, Misc.getTextColor(), tagCol, tag);
            }
        }
        if (!snap.skippedHullmods.isEmpty()) {
            for (AutofitPreviewSnapshot.SkippedHullmod sk : snap.skippedHullmods) {
                previewElement.addPara(
                        "  x " + sk.name + " - " + sk.reason,
                        Misc.getNegativeHighlightColor(), 2f);
            }
        }

        // 5. Planned Weapons
        previewElement.addSectionHeading("Planned Weapons (" + snap.totalWeaponCount + "/" + snap.openWeaponSlots + " slots)",
                Misc.getTextColor(), Misc.getDarkPlayerColor(), Alignment.LMID, layout.previewHeadingW, 6f);
        if (snap.plannedWeapons.isEmpty()) {
            previewElement.addPara("No weapons fitted (check Cargo/Storage/Market toggles).",
                    Misc.getGrayColor(), 3f);
        } else {
            for (AutofitPreviewSnapshot.GroupedItem item : snap.plannedWeapons) {
                Color srcCol = getSourceColor(item.source);
                previewElement.addPara(
                        "  " + item.count + "x " + item.name + " (" + item.slotSize + ", " + item.getTotalOp() + " OP)  %s",
                        2f, Misc.getTextColor(), srcCol, item.formatSourceTag());
            }
        }

        // 6. Planned Fighters (if ship has bays or fighters)
        if (snap.openFighterBays > 0 || !snap.plannedFighters.isEmpty()) {
            previewElement.addSectionHeading("Planned Fighters (" + snap.totalFighterCount + "/" + snap.openFighterBays + " bays)",
                    Misc.getTextColor(), Misc.getDarkPlayerColor(), Alignment.LMID, layout.previewHeadingW, 6f);
            if (snap.plannedFighters.isEmpty()) {
                previewElement.addPara("No fighter wings fitted.", Misc.getGrayColor(), 3f);
            } else {
                for (AutofitPreviewSnapshot.GroupedItem item : snap.plannedFighters) {
                    Color srcCol = getSourceColor(item.source);
                    previewElement.addPara(
                            "  " + item.count + "x " + item.name + " (" + item.getTotalOp() + " OP)  %s",
                            2f, Misc.getTextColor(), srcCol, item.formatSourceTag());
                }
            }
        }

        previewElement.addSpacer(8f);
        previewHolder.addUIElement(previewElement).inTL(PickerLayout.PREVIEW_PAD_L, 0f);
    }

    private void rebuildApplyButton() {
        if (footerBtnRow == null) return;
        if (applyHolder != null) {
            footerBtnRow.removeComponent(applyHolder);
            applyHolder = null;
        }
        applyBtnElement = null;
        btnApply = null;
        String label = AutofitPreviewSnapshot.formatApplyButtonLabel(currentPreviewCredits);
        Color btnColor = currentPreviewCredits <= 0
                ? Misc.getPositiveHighlightColor()
                : Misc.getHighlightColor();
        applyHolder = footerBtnRow.createCustomPanel(applyW, 32f, null);
        footerBtnRow.addComponent(applyHolder).inTL(0f, 0f);
        applyBtnElement = applyHolder.createUIElement(applyW, 32f, false);
        btnApply = applyBtnElement.addButton(label, "action:apply",
                btnColor, Misc.getDarkPlayerColor(), Alignment.MID,
                com.fs.starfarer.api.ui.CutStyle.BL_TR, applyW, 30f, 0f);
        applyHolder.addUIElement(applyBtnElement).inTL(0f, 0f);
    }

    private Color getSourceColor(AutofitDecisionReport.ItemSource src) {
        if (src == null) return Misc.getGrayColor();
        switch (src) {
            case CARGO:
            case STORAGE:
                return Misc.getPositiveHighlightColor();
            case MARKET:
            case BLACK_MARKET:
                return Misc.getHighlightColor();
            default:
                return Misc.getGrayColor();
        }
    }

    private void clearSelectedHullmods() {
        selectedHullmods.clear();
        for (Map.Entry<String, ButtonAPI> e : hullmodCheckboxes.entrySet()) {
            HullmodCatalogHelper.PickerEntry pe = entryById.get(e.getKey());
            if (pe != null && !pe.alreadyBuiltInOrSMod) {
                e.getValue().setChecked(false);
            }
        }
        updateStatusLabel();
    }

    private void addPresetButton(CustomPanelAPI row, float x, float width, final FitPreset preset, boolean specialized) {
        TooltipMakerAPI tt = row.createUIElement(width, 24f, false);
        boolean recommended = officerRec != null && officerRec.isRecommended(preset);
        Color gold = new Color(255, 215, 70);
        Color baseColor = recommended ? gold : (specialized ? Misc.getHighlightColor() : Misc.getBasePlayerColor());
        Color bgColor = Misc.getDarkPlayerColor();
        Color brightColor = recommended ? gold : (specialized ? Misc.getHighlightColor() : Misc.getBrightPlayerColor());

        String btnLabel = recommended ? ("* " + preset.getButtonLabel()) : preset.getButtonLabel();
        ButtonAPI btn = tt.addAreaCheckbox(btnLabel, "preset:" + preset.name(),
                baseColor, bgColor, brightColor, width, 22f, 0f);
        btn.setChecked(selectedPreset == preset);
        tt.addTooltipToPrevious(createPresetTooltipCreator(preset), TooltipLocation.BELOW);
        row.addUIElement(tt).inTL(x, 0f);
        presetButtons.put(preset, btn);
    }

    private void addFighterRoleButton(CustomPanelAPI row, float x, float width, final FighterRolePreference role) {
        TooltipMakerAPI tt = row.createUIElement(width, 22f, false);
        ButtonAPI btn = tt.addAreaCheckbox(role.getDisplayName(), "frole:" + role.name(),
                Misc.getBasePlayerColor(), Misc.getDarkPlayerColor(), Misc.getBrightPlayerColor(),
                width, 20f, 0f);
        btn.setChecked(selectedFighterRole == role);
        tt.addTooltipToPrevious(new BaseTooltipCreator() {
            @Override public float getTooltipWidth(Object tooltipParam) { return 320f; }
            @Override public void createTooltip(TooltipMakerAPI tooltip, boolean expanded, Object tooltipParam) {
                tooltip.addPara("Fighters: " + role.getDisplayName(), Misc.getHighlightColor(), 0f);
                tooltip.addPara(role.getDescription(), Misc.getTextColor(), 4f);
            }
        }, TooltipLocation.BELOW);
        row.addUIElement(tt).inTL(x, 0f);
        fighterRoleButtons.put(role, btn);
    }

    private BaseTooltipCreator createPresetTooltipCreator(final FitPreset preset) {
        return new BaseTooltipCreator() {
            @Override
            public float getTooltipWidth(Object tooltipParam) {
                return 380f;
            }

            @Override
            public void createTooltip(TooltipMakerAPI tooltip, boolean expanded, Object tooltipParam) {
                Color titleColor = preset.isSpecialized() ? Misc.getHighlightColor() : Misc.getBrightPlayerColor();
                tooltip.addPara(preset.getDisplayName() + "  [" + preset.getCategoryLabel() + " Preset]", titleColor, 0f);
                tooltip.addPara(preset.getTooltipDescription(), Misc.getTextColor(), 6f);
                if (officerRec != null && officerRec.isRecommended(preset)) {
                    tooltip.addPara("* " + officerRec.formatTooltipNote(), new Color(255, 215, 70), 6f);
                }
                if (preset == FitPreset.GLASS_CANNON) {
                    tooltip.addPara("Trade-off: Very little flux capacity and dissipation — best for ships you pilot yourself or reckless officers.",
                            Misc.getNegativeHighlightColor(), 6f);
                } else if (preset == FitPreset.SCRAPPER) {
                    tooltip.addPara("Zero credits: Market & Black Market buying is switched off while fitting.",
                            Misc.getPositiveHighlightColor(), 6f);
                } else if (!preset.isSpecialized()) {
                    tooltip.addPara("Recommended everyday preset for most ships.",
                            Misc.getPositiveHighlightColor(), 6f);
                }
            }
        };
    }

    private ButtonAPI addSmallToggle(CustomPanelAPI row, float x, float width, String label, String data, boolean checked) {
        TooltipMakerAPI tt = row.createUIElement(width, 22f, false);
        ButtonAPI cb = tt.addCheckbox(width - 2f, 20f, label, data, UICheckboxSize.TINY, 0f);
        cb.setChecked(checked);
        row.addUIElement(tt).inTL(x, 0f);
        return cb;
    }

    private String formatActivePresetLine(FitPreset preset) {
        return PickerText.activePresetLine(preset, activeDescW);
    }

    /**
     * Rebuilds the compact tag pill bar (own holder panel, never the scroll list) and re-positions the list below it.
     * Pills: All (N), Selected (M), then only the vanilla/modded UI tags that a visible hullmod carries.
     * One 22px row normally; wraps onto extra rows only if the pills do not fit leftW.
     *
     * @return true when the hullmod list must be rebuilt (bar height or active filter changed)
     */
    private boolean rebuildFilterBar() {
        float oldTop = listTopY;
        float oldH = listH;
        String oldFilter = activeFilter;

        if (filterHolder != null) {
            dialogPanel.removeComponent(filterHolder);
            filterHolder = null;
        }
        filterButtons.clear();

        activeFilter = HullmodTagFilter.resolveActive(allEntries, showIncompatible, selectedHullmods, activeFilter);
        List<HullmodTagFilter.Pill> pills = HullmodTagFilter.buildPills(allEntries, showIncompatible, selectedHullmods);

        float[] widths = new float[pills.size()];
        for (int i = 0; i < widths.length; i++) {
            widths[i] = measurePillWidth(pills.get(i).text());
        }
        float barW = leftW - 6f;
        HullmodTagFilter.Slot[] slots = HullmodTagFilter.layout(widths, barW, FILTER_PILL_GAP);
        int rows = Math.max(1, HullmodTagFilter.rowCount(slots));
        filterBarH = rows * FILTER_ROW_PITCH;

        filterHolder = dialogPanel.createCustomPanel(leftW, filterBarH, null);
        dialogPanel.addComponent(filterHolder).inTL(pad, filterTopY);
        for (int i = 0; i < pills.size(); i++) {
            HullmodTagFilter.Pill pill = pills.get(i);
            HullmodTagFilter.Slot slot = slots[i];
            TooltipMakerAPI tt = filterHolder.createUIElement(slot.width, FILTER_ROW_PITCH, false);
            ButtonAPI btn = tt.addAreaCheckbox(pill.text(), "filter:" + pill.filterId,
                    Misc.getBasePlayerColor(), Misc.getDarkPlayerColor(), Misc.getBrightPlayerColor(),
                    slot.width, FILTER_PILL_H, 0f);
            btn.setChecked(pill.filterId.equals(activeFilter));
            filterHolder.addUIElement(tt).inTL(slot.x, slot.row * FILTER_ROW_PITCH);
            filterButtons.put(pill.filterId, btn);
        }

        listTopY = layout.listTopY(rows);
        listH = layout.listHeight(rows);
        return !activeFilter.equals(oldFilter) || listTopY != oldTop || listH != oldH;
    }

    private float measurePillWidth(String text) {
        float w;
        try {
            w = Global.getSettings().computeStringWidth(text, Fonts.DEFAULT_SMALL);
        } catch (Throwable t) {
            w = text.length() * 6.5f;
        }
        return (float) Math.ceil(w) + 18f;
    }

    /** Selection changed: refresh Selected (M); rebuild the list only if it would otherwise be stale/empty. */
    private void refreshFilterAfterSelectionChange(boolean listMustRefreshIfSelectedFilter) {
        boolean listStale = rebuildFilterBar();
        if (HullmodTagFilter.SELECTED.equals(activeFilter)) {
            if (listMustRefreshIfSelectedFilter || HullmodTagFilter.countSelected(allEntries, selectedHullmods) == 0) {
                listStale = true;
            }
        }
        if (listStale) {
            rebuildHullmodList();
        }
    }

    private void rebuildHullmodList() {
        if (listHolder != null) {
            dialogPanel.removeComponent(listHolder);
            listHolder = null;
        }
        listElement = null;
        hullmodCheckboxes.clear();

        HullmodCatalogHelper.sortEntries(allEntries, selectedHullmods);

        listHolder = dialogPanel.createCustomPanel(leftW, listH, null);
        dialogPanel.addComponent(listHolder).inTL(pad, listTopY);
        listElement = listHolder.createUIElement(leftW, listH, true);
        float rowW = leftW - 22f;
        float rowH = 44f;

        int shown = 0;
        activeFilter = HullmodTagFilter.resolveActive(allEntries, showIncompatible, selectedHullmods, activeFilter);
        List<HullmodCatalogHelper.PickerEntry> visibleEntries =
                HullmodTagFilter.filter(allEntries, showIncompatible, selectedHullmods, activeFilter);
        for (final HullmodCatalogHelper.PickerEntry entry : visibleEntries) {
            shown++;

            CustomPanelAPI row = dialogPanel.createCustomPanel(rowW, rowH, null);

            // 1. Checkbox (left)
            TooltipMakerAPI cbTT = row.createUIElement(24f, rowH, false);
            ButtonAPI cb = cbTT.addCheckbox(20f, 20f, "", "mod:" + entry.id, UICheckboxSize.SMALL, 10f);
            boolean isChecked = entry.alreadyBuiltInOrSMod || selectedHullmods.contains(entry.id);
            cb.setChecked(isChecked);
            if (!entry.applicable || entry.alreadyBuiltInOrSMod) {
                cb.setEnabled(false);
            }
            row.addUIElement(cbTT).inTL(2f, 0f);
            hullmodCheckboxes.put(entry.id, cb);

            // 2. Hullmod icon
            TooltipMakerAPI iconTT = row.createUIElement(34f, rowH, false);
            try {
                if (entry.spriteName != null && !entry.spriteName.isEmpty()) {
                    iconTT.addImage(entry.spriteName, 30f, 30f, 6f);
                }
            } catch (Throwable ignored) {
            }
            row.addUIElement(iconTT).inTL(26f, 0f);

            // 3. Name, OP, Tags, and 1-line description
            float textW = rowW - 68f;
            TooltipMakerAPI textTT = row.createUIElement(textW, rowH, false);
            textTT.setParaFont(Fonts.DEFAULT_SMALL);

            Color titleColor;
            String badge = "";
            if (entry.alreadyBuiltInOrSMod) {
                titleColor = Misc.getPositiveHighlightColor();
                badge = "  [Built-In / S-Mod]";
            } else if (!entry.applicable) {
                titleColor = Misc.getNegativeHighlightColor();
                badge = "  [Incompatible]";
            } else {
                titleColor = Misc.getBrightPlayerColor();
            }

            String opTag = entry.alreadyBuiltInOrSMod ? "0 OP" : (entry.opCost + " OP");
            String tagsSuffix = !entry.tagsSummary.isEmpty() ? ("  |  " + entry.tagsSummary) : "";
            textTT.addPara(entry.displayName + " (" + opTag + ")" + tagsSuffix + badge, titleColor, 2f);

            String secondLine = entry.applicable
                    ? entry.shortDescription
                    : ("Cannot install: " + entry.unapplicableReason);
            Color secondColor = entry.applicable ? Misc.getGrayColor() : Misc.getNegativeHighlightColor();
            textTT.addPara(secondLine, secondColor, 1f);

            textTT.addTooltipToPrevious(createHullmodTooltipCreator(entry), TooltipLocation.RIGHT);
            row.addUIElement(textTT).inTL(64f, 0f);

            listElement.addCustom(row, 2f);
        }

        if (shown == 0) {
            String emptyNote = HullmodTagFilter.SELECTED.equals(activeFilter)
                    ? "No hullmods selected."
                    : (HullmodTagFilter.ALL.equals(activeFilter)
                        ? "No unlocked compatible hullmods found for this ship."
                        : "No hullmods with this tag.");
            listElement.addPara(emptyNote, Misc.getGrayColor(), 10f);
        }

        listHolder.addUIElement(listElement).inTL(0f, 0f);
    }

    private BaseTooltipCreator createHullmodTooltipCreator(final HullmodCatalogHelper.PickerEntry entry) {
        return new BaseTooltipCreator() {
            @Override
            public float getTooltipWidth(Object tooltipParam) {
                return 420f;
            }

            @Override
            public void createTooltip(TooltipMakerAPI tooltip, boolean expanded, Object tooltipParam) {
                tooltip.addPara(entry.displayName + " (" + entry.opCost + " OP)", Misc.getBrightPlayerColor(), 0f);
                if (!entry.tagsSummary.isEmpty()) {
                    tooltip.addPara("Tags: " + entry.tagsSummary, Misc.getHighlightColor(), 3f);
                }
                if (entry.alreadyBuiltInOrSMod) {
                    tooltip.addPara("Already built-in or S-modded on this hull (preserved automatically).",
                            Misc.getPositiveHighlightColor(), 4f);
                } else if (!entry.applicable) {
                    tooltip.addPara("Incompatible: " + entry.unapplicableReason,
                            Misc.getNegativeHighlightColor(), 4f);
                }
                if (entry.fullDescription != null && !entry.fullDescription.isEmpty()) {
                    tooltip.addPara(entry.fullDescription, Misc.getTextColor(), 6f);
                }
            }
        };
    }

    private void updateStatusLabel() {
        if (statusLabel == null) return;
        int selCount = 0;
        int selOp = 0;
        int logiCount = 0;
        for (String id : selectedHullmods) {
            HullmodCatalogHelper.PickerEntry entry = entryById.get(id);
            if (entry != null && entry.applicable && !entry.alreadyBuiltInOrSMod) {
                selCount++;
                selOp += entry.opCost;
                if (entry.logistics) logiCount++;
            }
        }
        int compatTotal = 0;
        for (HullmodCatalogHelper.PickerEntry e : allEntries) {
            if (e.applicable && !e.alreadyBuiltInOrSMod) compatTotal++;
        }
        String text = PickerText.statusLine(selCount, selOp, logiCount, HullmodPlanner.MAX_LOGISTICS_MODS,
                compatTotal, allEntries.size(), layout != null ? layout.statusW - 8f : 360f, new PickerText.Measurer() {
                    @Override
                    public float width(String t) {
                        try {
                            return Global.getSettings().computeStringWidth(t, Fonts.DEFAULT_SMALL);
                        } catch (Throwable ex) {
                            return t.length() * PickerText.AVG_CHAR_W;
                        }
                    }
                });
        statusLabel.setText(text);
    }

    private void close() {
        if (closed) return;
        closed = true;
        openInstance = false;
        try {
            if (coreUI != null && overlayPanel != null) {
                coreUI.removeComponent(overlayPanel);
            }
        } catch (Throwable t) {
            log.warn("CustomAutofit: error removing picker overlay", t);
        }
    }

    /**
     * Renders the framed Live Graphical Ship Preview box at the top of the right-hand preview column:
     * dark blueprint backdrop + subtle grid + ship hull sprite scaled to fit + every planned weapon
     * drawn at its real WeaponSlotAPI coordinates & angle. Restores all shared SpriteAPI state after drawing.
     */
    /**
     * Logical-to-physical factor for glScissor. Global.getSettings().getScreenScaleMult() (1.0 / 1.25 / 1.5 ...), cross-checked
     * against physicalPixels / logicalPixels so a rounded logical size can never leave the scissor off by a pixel.
     */
    private static float uiScale() {
        try {
            float mult = Global.getSettings().getScreenScaleMult();
            return PreviewViewportState.effectiveScale(mult,
                    Global.getSettings().getScreenWidthPixels(), Global.getSettings().getScreenWidth());
        } catch (Throwable t) {
            return 1f;
        }
    }

    private void renderGraphicalShipPreview(float alphaMult) {
        if (shipPreviewPanel == null) return;
        PositionAPI pos = shipPreviewPanel.getPosition();
        if (pos == null) return;

        float x = pos.getX();
        float y = pos.getY();
        float w = pos.getWidth();
        float h = pos.getHeight();

        // 1. Blueprint background, grid lines (static, never zoomed)
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL11.glColor4f(0.025f, 0.055f, 0.090f, 0.98f * alphaMult);
        drawFilledRect(x, y, w, h);

        GL11.glLineWidth(1f);
        GL11.glColor4f(0.11f, 0.24f, 0.34f, 0.28f * alphaMult);
        float gridStep = 24f;
        GL11.glBegin(GL11.GL_LINES);
        for (float gx = x + gridStep; gx < x + w - 2f; gx += gridStep) {
            GL11.glVertex2f(gx, y + 1f);
            GL11.glVertex2f(gx, y + h - 1f);
        }
        for (float gy = y + gridStep; gy < y + h - 2f; gy += gridStep) {
            GL11.glVertex2f(x + 1f, gy);
            GL11.glVertex2f(x + w - 1f, gy);
        }
        GL11.glEnd();

        float cx = x + w * 0.5f;
        float cy = y + h * 0.5f;
        GL11.glColor4f(0.18f, 0.42f, 0.56f, 0.32f * alphaMult);
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex2f(cx, y + 4f);
        GL11.glVertex2f(cx, y + h - 4f);
        GL11.glVertex2f(x + 4f, cy);
        GL11.glVertex2f(x + w - 4f, cy);
        GL11.glEnd();
        GL11.glPopAttrib();

        // 2. Ship + weapons, clipped strictly to the inside of the frame (so a zoomed hull never bleeds out)
        float scissorScale = uiScale();
        int[] sc = PreviewViewportState.scissorRect(x, y, w, h, scissorScale);
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT | GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(sc[0], sc[1], sc[2], sc[3]);
            renderPreviewShipContent(alphaMult, x, y, w, h, cx, cy);
        } finally {
            GL11.glPopAttrib();
        }

        // 3. Crisp frame always drawn on top
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glLineWidth(1f);
        GL11.glColor4f(0.28f, 0.62f, 0.78f, 0.85f * alphaMult);
        drawBorderRect(x, y, w, h);
        GL11.glPopAttrib();
    }

    /**
     * Mouse input for the ship preview, called from the overlay's processInput before it swallows mouse events:
     * wheel = zoom toward the cursor, left drag = pan, right click / double click = reset. Returns true when the
     * event was used (and consumed).
     */
    private boolean handlePreviewInput(InputEventAPI event) {
        if (shipPreviewPanel == null || event == null) return false;
        PositionAPI pos = shipPreviewPanel.getPosition();
        if (pos == null) return false;
        float mx = event.getX();
        float my = event.getY();

        // Releasing the button ends a drag even when the cursor has left the preview box
        if (event.isLMBUpEvent()) {
            if (previewView.isDragging()) {
                previewView.endDrag();
                event.consume();
                return true;
            }
            return false;
        }
        if (event.isMouseMoveEvent()) {
            if (previewView.isDragging()) {
                previewView.dragTo(mx, my);
            }
            return false;
        }
        boolean inside = PreviewViewportState.contains(pos.getX(), pos.getY(), pos.getWidth(), pos.getHeight(), mx, my);
        if (!inside) return false;

        if (event.isMouseScrollEvent()) {
            int notches = Integer.signum(event.getEventValue());
            if (notches != 0) {
                previewView.zoomAt(notches, mx - (pos.getX() + pos.getWidth() * 0.5f),
                        my - (pos.getY() + pos.getHeight() * 0.5f));
            }
            event.consume();
            return true;
        }
        if (event.isRMBDownEvent()) {
            previewView.reset();
            event.consume();
            return true;
        }
        if (event.isLMBDownEvent()) {
            previewView.onLeftDown(mx, my, System.currentTimeMillis());
            event.consume();
            return true;
        }
        return false;
    }

    /** Hull sprite + live planned weapon sprites, scaled by fit-to-box * zoom and shifted by the pan. */
    private void renderPreviewShipContent(float alphaMult, float x, float y, float w, float h, float cx, float cy) {
        if (currentVariant == null || currentVariant.getHullSpec() == null || Global.getSettings() == null) {
            return;
        }
        ShipHullSpecAPI hull = currentVariant.getHullSpec();
        String hullSpriteName = hull.getSpriteName();
        if (hullSpriteName == null || hullSpriteName.isEmpty()) return;

        SpriteAPI hullSprite;
        try {
            hullSprite = Global.getSettings().getSprite(hullSpriteName);
        } catch (Throwable t) {
            return;
        }
        if (hullSprite == null) return;

        float origW = hullSprite.getWidth();
        float origH = hullSprite.getHeight();
        float origAngle = hullSprite.getAngle();
        float origAlpha = hullSprite.getAlphaMult();
        if (origW <= 1f || origH <= 1f) return;

        float padBox = 14f;
        float baseScale = Math.min((w - padBox * 2f) / origW, (h - padBox * 2f) / origH);
        baseScale = Math.max(0.12f, Math.min(1.25f, baseScale));

        previewView.setExtents(w, h, origW * baseScale, origH * baseScale);
        float zoom = previewView.getZoom();
        float scale = baseScale * zoom;
        float shipCx = cx + previewView.getPanX();
        float shipCy = cy + previewView.getPanY();

        try {
            hullSprite.setSize(origW * scale, origH * scale);
            hullSprite.setAngle(0f);
            hullSprite.setAlphaMult(alphaMult);
            hullSprite.renderAtCenter(shipCx, shipCy);
        } finally {
            hullSprite.setSize(origW, origH);
            hullSprite.setAngle(origAngle);
            hullSprite.setAlphaMult(origAlpha);
        }

        // Ship-local slot coordinates are relative to the hull's "center" point (from the .ship file), which is
        // generally NOT the geometric centre of the hull sprite. Shift the weapon origin accordingly.
        float[] shipCenterOffset = hullCenterOffsetFromSpriteCenter(hull, origW, origH);
        float originX = shipCx + shipCenterOffset[0] * scale;
        float originY = shipCy + shipCenterOffset[1] * scale;

        // Draw planned weapons at their actual ship-local WeaponSlotAPI positions and angles
        if (currentSnapshot == null || currentSnapshot.plannedSlotWeapons == null
                || currentSnapshot.plannedSlotWeapons.isEmpty()) {
            return;
        }

        float cullMargin = 64f * scale;
        for (Map.Entry<String, String> entry : currentSnapshot.plannedSlotWeapons.entrySet()) {
            WeaponSlotAPI slot = hull.getWeaponSlot(entry.getKey());
            if (slot == null || slot.isHidden() || slot.isDecorative() || slot.getLocation() == null) continue;
            WeaponSpecAPI wepSpec;
            try {
                wepSpec = Global.getSettings().getWeaponSpec(entry.getValue());
            } catch (Throwable t) {
                continue;
            }
            if (wepSpec == null) continue;

            // Starsector ship-local: +X = forward (nose -> +Y screen up), +Y = port (left -> -X screen left)
            float wx = originX - slot.getLocation().y * scale;
            float wy = originY + slot.getLocation().x * scale;
            // Skip weapons that are entirely outside the frame (the scissor clips the partly visible ones)
            if (wx < x - cullMargin || wx > x + w + cullMargin || wy < y - cullMargin || wy > y + h + cullMargin) continue;

            float angle = slot.getAngle();
            String underSpriteName = slot.isHardpoint()
                    ? wepSpec.getHardpointUnderSpriteName()
                    : wepSpec.getTurretUnderSpriteName();
            String mainSpriteName = slot.isHardpoint()
                    ? wepSpec.getHardpointSpriteName()
                    : wepSpec.getTurretSpriteName();

            renderWeaponLayer(underSpriteName, wx, wy, scale, angle, alphaMult);
            renderWeaponLayer(mainSpriteName, wx, wy, scale, angle, alphaMult);
        }
    }

    private final Map<String, float[]> hullCenterOffsetCache = new LinkedHashMap<String, float[]>();

    /**
     * Offset (in sprite pixels, +x = screen right, +y = screen up) from the hull sprite's geometric centre
     * to the hull's ship-local origin, read from the "center" entry of the hull's .ship file
     * ([x from left, y from bottom] in sprite pixels). Falls back to (0, 0) when unavailable.
     */
    private float[] hullCenterOffsetFromSpriteCenter(ShipHullSpecAPI hull, float spriteW, float spriteH) {
        float[] zero = new float[] {0f, 0f};
        if (hull == null || Global.getSettings() == null) return zero;
        String key = hull.getHullId() + "|" + spriteW + "x" + spriteH;
        float[] cached = hullCenterOffsetCache.get(key);
        if (cached != null) return cached;
        float[] result = zero;
        try {
            String path = hull.getShipFilePath();
            if (path != null && !path.isEmpty()) {
                // getShipFilePath() may be absolute or relative depending on the mod/platform; the loader wants
                // a path relative to the game/mod data roots, so try the bare file name under data/hulls first.
                String base = path.replace('\\', '/');
                base = base.substring(base.lastIndexOf('/') + 1);
                org.json.JSONObject json;
                try {
                    json = Global.getSettings().loadJSON("data/hulls/" + base, true);
                } catch (Throwable first) {
                    json = Global.getSettings().loadJSON(path);
                }
                org.json.JSONArray center = json.optJSONArray("center");
                if (center != null && center.length() >= 2) {
                    float csx = (float) center.getDouble(0);
                    float csy = (float) center.getDouble(1);
                    result = new float[] {csx - spriteW * 0.5f, csy - spriteH * 0.5f};
                    log.info("CustomAutofit: preview hull center for " + hull.getHullId() + " = (" + csx + ", " + csy
                            + ") sprite " + spriteW + "x" + spriteH + " -> offset (" + result[0] + ", " + result[1] + ")");
                }
            }
        } catch (Throwable t) {
            log.warn("CustomAutofit: could not read hull center for preview (" + hull.getHullId() + "): " + t);
        }
        hullCenterOffsetCache.put(key, result);
        return result;
    }

    private void renderWeaponLayer(String spriteName, float wx, float wy, float scale, float angle, float alphaMult) {
        if (spriteName == null || spriteName.isEmpty() || Global.getSettings() == null) return;
        SpriteAPI sp;
        try {
            sp = Global.getSettings().getSprite(spriteName);
        } catch (Throwable t) {
            return;
        }
        if (sp == null) return;
        float ow = sp.getWidth();
        float oh = sp.getHeight();
        float oa = sp.getAngle();
        float oal = sp.getAlphaMult();
        if (ow <= 0.5f || oh <= 0.5f) return;
        try {
            sp.setSize(ow * scale, oh * scale);
            sp.setAngle(angle);
            sp.setAlphaMult(alphaMult);
            sp.renderAtCenter(wx, wy);
        } finally {
            sp.setSize(ow, oh);
            sp.setAngle(oa);
            sp.setAlphaMult(oal);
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
}
