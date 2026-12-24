package com.makethefuture.customautofit;

import java.awt.Color;
import java.lang.invoke.MethodHandle;
import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.CoreUIAPI;
import com.fs.starfarer.api.campaign.CoreUITabId;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.plugins.AutofitPlugin.AutofitPluginDelegate;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.BaseTooltipCreator;
import com.fs.starfarer.api.ui.ButtonAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.CutStyle;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI.TooltipLocation;
import com.fs.starfarer.api.ui.UIComponentAPI;
import com.fs.starfarer.api.ui.UIPanelAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * Cross-platform transient EveryFrameScript that mounts a direct "Custom Autofit..." button onto
 * Starsector's Refit screen (CoreUITabId.REFIT) without modifying vanilla Autofit... [V].
 *
 * v1.4.0: ZERO hardcoded obfuscated class names and ZERO java.lang.reflect!
 * - Discovers the Refit panel dynamically at runtime by walking UIPanelAPI.getChildrenCopy2() to find
 *   the "Autofit..." ButtonAPI and matching its ancestor's unobfuscated getMember() -> FleetMember method.
 * - Discovers the ShipDisplay child panel dynamically by matching unobfuscated getShip() -> Ship and
 *   getCurrentVariant() -> HullVariantSpec via MethodHandles.
 * - Discovers Starsector's native AutofitPluginDelegate dynamically by probing com.fs.starfarer.coreui.refit.auto.*
 *   (and accepting any delegate class observed via CustomAutofitPlugin), with a pure public-API
 *   DirectRefitDelegate fallback so it works across Windows, Linux, macOS, and future patches.
 */
public class RefitButtonInjector implements EveryFrameScript {

    private static final Logger log = Logger.getLogger(RefitButtonInjector.class);

    // Only unobfuscated Starsector core classes (identical across Windows, Linux, macOS)
    static final String FLEET_MEMBER_CLASS = "com.fs.starfarer.campaign.fleet.FleetMember";
    static final String SHIP_CLASS = "com.fs.starfarer.combat.entities.Ship";
    static final String VARIANT_SPEC_CLASS = "com.fs.starfarer.loading.specs.HullVariantSpec";
    static final String AUTO_PACKAGE = "com.fs.starfarer.coreui.refit.auto.";

    private static final int MAX_SEARCH_DEPTH = 14;
    private static final float REVALIDATE_SECONDS = 0.5f;

    /** Vanilla Refit buttons (Autofit..., Strip, Weapon groups..., Undo) are 190 x 25 (R.class in starfarer_obf.jar). */
    private static final float BTN_W = 190f;
    private static final float BTN_H = 26f;
    /** Narrowest button that still shows "Custom Autofit... [B]" (Orbitron 20 label is ~162 logical px wide) with side padding. */
    static final float MIN_BTN_W = 186f;
    static final float MAX_BTN_W = 260f;

    /** Set to true once the direct Refit button has successfully mounted on this session. */
    private static volatile boolean attachedOnSession = false;

    /** Optional native delegate class observed from vanilla AutofitPlugin.doFit / doQuickAction. */
    private static volatile Class<?> observedDelegateClass = null;

    public static boolean isAttachedOnSession() {
        return attachedOnSession;
    }

    public static void registerObservedDelegateClass(Class<?> cls) {
        if (cls != null && AutofitPluginDelegate.class.isAssignableFrom(cls)
                && cls != DirectRefitDelegate.class) {
            observedDelegateClass = cls;
        }
    }

    /**
     * Gap in logical px between Refit button columns (vanilla: Weapon groups / Autofit / Custom column pitch).
     */
    static final float COLUMN_GAP = 4f;

    /**
     * Constructor arguments for Starsector's native refit delegate (ShipAPI, HullVariantSpec, RefitPanel, boolean).
     * The last argument is the delegate's PREVIEW flag. Vanilla's Autofit dialog passes false for the delegate it
     * applies with (createUI) and true only for the throw-away delegate that renders its own preview (updatePreview).
     * A preview delegate skips every ShipDisplay / RefitPanel sync (syncUIWithVariant is a no-op) and edits the
     * variant directly, so passing true made Apply leave the Refit screen showing the old loadout (v1.4.5 bug).
     */
    static Object[] nativeDelegateArgs(Object ship, Object variant, Object refitPanel) {
        return new Object[] { ship, variant, refitPanel, Boolean.FALSE };
    }

    /** X (relative to the Refit panel) of the Custom Autofit button: the Next w/ free OP column when known, else Autofit's right edge + COLUMN_GAP. */
    static float computeButtonRelX(float parentX, float autofitX, float autofitW, Float nextColumnX) {
        if (nextColumnX != null) return nextColumnX.floatValue() - parentX;
        return (autofitX - parentX) + autofitW + COLUMN_GAP;
    }

    /**
     * Width of our button: the vanilla Autofit button's width (so the row looks native) when that is wide enough for the label,
     * else the default BTN_W. All in logical UI units, so identical at 100% / 125% / 150% scaling.
     */
    static float computeButtonWidth(float vanillaWidth) {
        if (vanillaWidth >= MIN_BTN_W && vanillaWidth <= MAX_BTN_W) return vanillaWidth;
        return BTN_W;
    }

    /** True for vanilla's "Next w/ free OP" label (spacing / case tolerant). */
    static boolean isNextFreeOpButtonText(String text) {
        if (text == null) return false;
        String norm = text.trim().toLowerCase().replace(" ", "");
        return norm.startsWith("nextw/");
    }

    /** Pure helper used by runtime and unit tests to recognize the vanilla Autofit button label. */
    static boolean isVanillaAutofitButtonText(String text) {
        if (text == null) return false;
        String norm = text.trim().toLowerCase();
        return norm.startsWith("autofit") && !norm.contains("custom");
    }

    private UIPanelAPI mountedParent;
    private Object mountedRefitPanel;
    private CoreUIAPI mountedCoreUI;
    private CustomPanelAPI buttonContainer;
    private ButtonAPI customAutofitButton;
    private boolean unexpectedErrorLogged = false;
    private boolean attachLogged = false;
    private boolean notFoundLogged = false;
    private float sinceValidate = 0f;

    // Unobfuscated API classes resolved lazily once
    private boolean baseClassesResolved = false;
    private Class<?> fleetMemberClass;
    private Class<?> shipClass;
    private Class<?> variantSpecClass;

    // Dynamically discovered runtime handles (no hardcoded obfuscated class names)
    private Class<?> discoveredRefitClass;
    private MethodHandle getMemberHandle;
    private MethodHandle syncWithCurrentVariantHandle;

    private Class<?> discoveredDisplayClass;
    private MethodHandle getShipHandle;
    private MethodHandle getCurrentVariantHandle;
    private MethodHandle syncDisplayWithVariantHandle;

    private boolean delegateProbeDone = false;
    private MethodHandle nativeDelegateCtor;

    @Override
    public boolean isDone() {
        return false;
    }

    @Override
    public boolean runWhilePaused() {
        return true;
    }

    @Override
    public void advance(float amount) {
        try {
            if (Global.getSector() == null || Global.getSector().getCampaignUI() == null) {
                unmountButton();
                return;
            }

            if (!ProfileStore.getProfile().isShowDirectRefitButton()) {
                attachedOnSession = false;
                unmountButton();
                return;
            }

            CampaignUIAPI campaignUI = Global.getSector().getCampaignUI();
            CoreUITabId tab = campaignUI.getCurrentCoreTab();

            if (tab != CoreUITabId.REFIT || CustomAutofitPickerOverlay.isOpen()) {
                unmountButton();
                return;
            }

            resolveBaseClasses();
            if (fleetMemberClass == null || shipClass == null || variantSpecClass == null) {
                unmountButton();
                return;
            }

            // Click polling is cheap and happens every frame
            if (customAutofitButton != null && customAutofitButton.isChecked()) {
                customAutofitButton.setChecked(false);
                handleButtonClick(mountedRefitPanel);
                return;
            }

            // Tree search only when not mounted, or every REVALIDATE_SECONDS to follow ship/tab rebuilds
            sinceValidate += amount;
            if (buttonContainer != null && sinceValidate < REVALIDATE_SECONDS) {
                return;
            }
            sinceValidate = 0f;

            CoreUIAPI coreUI = campaignUI.getCore2();
            if (coreUI == null) {
                unmountButton();
                return;
            }

            DiscoveryResult found = discoverRefitPanel(coreUI);
            if (found == null || found.refitPanel == null) {
                if (!notFoundLogged) {
                    notFoundLogged = true;
                    log.warn("CustomAutofit: Refit tab is open but could not dynamically locate Refit panel under CoreUI; "
                            + "keeping Autofit... -> Hullmods & Fit... fallback active.");
                }
                unmountButton();
                return;
            }

            if (buttonContainer == null || mountedRefitPanel != found.refitPanel
                    || !isStillChildOf(mountedParent, buttonContainer)) {
                unmountButton();
                mountButton(coreUI, found.refitPanel, found.vanillaAutofitButton);
            }
        } catch (Throwable t) {
            if (!unexpectedErrorLogged) {
                unexpectedErrorLogged = true;
                log.warn("CustomAutofit: RefitButtonInjector encountered an unexpected error; falling back to Autofit -> Hullmods & Fit", t);
            }
            unmountButton();
        }
    }

    private void resolveBaseClasses() {
        if (baseClassesResolved) return;
        baseClassesResolved = true;
        fleetMemberClass = SafeInvoke.classOrNull(FLEET_MEMBER_CLASS);
        shipClass = SafeInvoke.classOrNull(SHIP_CLASS);
        variantSpecClass = SafeInvoke.classOrNull(VARIANT_SPEC_CLASS);
        if (fleetMemberClass == null || shipClass == null || variantSpecClass == null) {
            log.warn("CustomAutofit: core Starsector classes not found (member=" + (fleetMemberClass != null)
                    + " ship=" + (shipClass != null) + " variant=" + (variantSpecClass != null) + ")");
        }
    }

    private boolean isStillChildOf(UIPanelAPI parent, UIComponentAPI child) {
        if (parent == null || child == null) return false;
        try {
            List<UIComponentAPI> kids = parent.getChildrenCopy2();
            return kids != null && kids.contains(child);
        } catch (Throwable t) {
            return false;
        }
    }

    private static final class DiscoveryResult {
        final Object refitPanel;
        final ButtonAPI vanillaAutofitButton;

        DiscoveryResult(Object refitPanel, ButtonAPI vanillaAutofitButton) {
            this.refitPanel = refitPanel;
            this.vanillaAutofitButton = vanillaAutofitButton;
        }
    }

    /**
     * Dynamically discovers the Refit panel from CoreUI by walking UIPanelAPI.getChildrenCopy2().
     * 1. Finds the vanilla "Autofit..." ButtonAPI and walks up its ancestor chain for getMember() -> FleetMember.
     * 2. Fallback: matches any UIPanelAPI with getMember() -> FleetMember and syncWithCurrentVariant().
     */
    private DiscoveryResult discoverRefitPanel(UIComponentAPI root) {
        ArrayDeque<Object[]> queue = new ArrayDeque<Object[]>();
        Map<Object, Object> parentOf = new IdentityHashMap<Object, Object>();
        queue.add(new Object[] { root, Integer.valueOf(0) });

        ButtonAPI autofitBtn = null;
        Object structuralRefitPanel = null;

        while (!queue.isEmpty()) {
            Object[] item = queue.poll();
            Object node = item[0];
            int depth = ((Integer) item[1]).intValue();

            if (node instanceof ButtonAPI && autofitBtn == null) {
                try {
                    String txt = ((ButtonAPI) node).getText();
                    if (isVanillaAutofitButtonText(txt)) {
                        autofitBtn = (ButtonAPI) node;
                    }
                } catch (Throwable ignored) {
                }
            }

            if (structuralRefitPanel == null && node instanceof UIPanelAPI && matchesRefitPanelClass(node.getClass())) {
                structuralRefitPanel = node;
            }

            if (autofitBtn != null && structuralRefitPanel != null) {
                break;
            }

            if (depth >= MAX_SEARCH_DEPTH || !(node instanceof UIPanelAPI)) continue;
            List<UIComponentAPI> kids;
            try {
                kids = ((UIPanelAPI) node).getChildrenCopy2();
            } catch (Throwable t) {
                continue;
            }
            if (kids == null) continue;
            for (UIComponentAPI kid : kids) {
                if (kid != null && !parentOf.containsKey(kid)) {
                    parentOf.put(kid, node);
                    queue.add(new Object[] { kid, Integer.valueOf(depth + 1) });
                }
            }
        }

        // Prefer ancestor of the "Autofit..." button that matches getMember() -> FleetMember
        if (autofitBtn != null) {
            Object cur = parentOf.get(autofitBtn);
            while (cur != null) {
                if (matchesRefitPanelClass(cur.getClass())) {
                    return new DiscoveryResult(cur, autofitBtn);
                }
                cur = parentOf.get(cur);
            }
        }

        if (structuralRefitPanel != null) {
            return new DiscoveryResult(structuralRefitPanel, autofitBtn);
        }
        return null;
    }

    private boolean matchesRefitPanelClass(Class<?> cls) {
        if (cls == null) return false;
        if (cls == discoveredRefitClass) return true;

        MethodHandle mhMember = SafeInvoke.virtual(cls, "getMember", fleetMemberClass);
        if (mhMember == null) return false;

        MethodHandle mhSync = SafeInvoke.virtual(cls, "syncWithCurrentVariant", void.class);
        if (mhSync == null) return false;

        discoveredRefitClass = cls;
        getMemberHandle = mhMember;
        syncWithCurrentVariantHandle = mhSync;
        delegateProbeDone = false;
        nativeDelegateCtor = null;
        return true;
    }

    /** Dynamically locates the ShipDisplay child panel inside refitPanel (has getShip() & getCurrentVariant()). */
    private Object discoverShipDisplay(Object refitPanel) {
        if (!(refitPanel instanceof UIPanelAPI)) return null;
        ArrayDeque<Object[]> queue = new ArrayDeque<Object[]>();
        queue.add(new Object[] { refitPanel, Integer.valueOf(0) });
        while (!queue.isEmpty()) {
            Object[] item = queue.poll();
            Object node = item[0];
            int depth = ((Integer) item[1]).intValue();

            if (node != refitPanel && matchesShipDisplayClass(node.getClass())) {
                return node;
            }
            if (depth >= 8 || !(node instanceof UIPanelAPI)) continue;
            List<UIComponentAPI> kids;
            try {
                kids = ((UIPanelAPI) node).getChildrenCopy2();
            } catch (Throwable t) {
                continue;
            }
            if (kids == null) continue;
            for (UIComponentAPI kid : kids) {
                if (kid != null) queue.add(new Object[] { kid, Integer.valueOf(depth + 1) });
            }
        }
        return null;
    }

    private boolean matchesShipDisplayClass(Class<?> cls) {
        if (cls == null) return false;
        if (cls == discoveredDisplayClass) return true;

        MethodHandle mhShip = SafeInvoke.virtual(cls, "getShip", shipClass);
        if (mhShip == null) return false;

        MethodHandle mhVariant = SafeInvoke.virtual(cls, "getCurrentVariant", variantSpecClass);
        if (mhVariant == null) return false;

        discoveredDisplayClass = cls;
        getShipHandle = mhShip;
        getCurrentVariantHandle = mhVariant;
        syncDisplayWithVariantHandle = SafeInvoke.virtual(cls, "syncWithVariant", void.class, variantSpecClass);
        return true;
    }

    /**
     * Dynamically probes com.fs.starfarer.coreui.refit.auto.* for Starsector's native AutofitPluginDelegate
     * constructor (ShipAPI, HullVariantSpec, refitPanelClass, boolean) without hardcoding any obfuscated name.
     */
    private MethodHandle resolveNativeDelegateCtor() {
        if (discoveredRefitClass == null || variantSpecClass == null) return null;

        if (observedDelegateClass != null) {
            MethodHandle h = SafeInvoke.constructor(observedDelegateClass, ShipAPI.class, variantSpecClass, discoveredRefitClass, boolean.class);
            if (h != null) return h;
        }

        if (delegateProbeDone) return nativeDelegateCtor;
        delegateProbeDone = true;

        List<String> candidates = buildDelegateProbeNames();
        for (String simpleName : candidates) {
            Class<?> cls = SafeInvoke.classOrNull(AUTO_PACKAGE + simpleName);
            if (cls == null || !AutofitPluginDelegate.class.isAssignableFrom(cls)) continue;
            MethodHandle ctor = SafeInvoke.constructor(cls, ShipAPI.class, variantSpecClass, discoveredRefitClass, boolean.class);
            if (ctor != null) {
                nativeDelegateCtor = ctor;
                log.info("CustomAutofit: dynamically resolved native AutofitPluginDelegate (" + cls.getName() + ").");
                return nativeDelegateCtor;
            }
        }
        log.info("CustomAutofit: using pure-API DirectRefitDelegate fallback for direct Refit button.");
        return null;
    }

    static List<String> buildDelegateProbeNames() {
        java.util.ArrayList<String> names = new java.util.ArrayList<String>(80);
        for (char c = 'A'; c <= 'Z'; c++) names.add(String.valueOf(c));
        for (char c = 'a'; c <= 'z'; c++) names.add(String.valueOf(c));
        String[] zkmCommon = {
                "Objectsuper", "super", "void", "OoOO", "oOOO", "O0OO", "o000", "O000",
                "ooOO", "o0OO", "Oo00", "O0o0", "new", "class", "if", "do", "for",
                "int", "float", "String", "return", "while", "try", "byte", "short"
        };
        for (String s : zkmCommon) names.add(s);
        return names;
    }

    /** Breadth-first search below root (depth limited) for vanilla's "Next w/ free OP" button, or null. */
    private ButtonAPI findNextFreeOpButton(UIPanelAPI root) {
        try {
            ArrayDeque<Object[]> queue = new ArrayDeque<Object[]>();
            queue.add(new Object[] { root, Integer.valueOf(0) });
            while (!queue.isEmpty()) {
                Object[] item = queue.poll();
                Object node = item[0];
                int depth = ((Integer) item[1]).intValue();
                if (node instanceof ButtonAPI) {
                    try {
                        if (isNextFreeOpButtonText(((ButtonAPI) node).getText())) return (ButtonAPI) node;
                    } catch (Throwable ignored) {
                    }
                }
                if (depth >= MAX_SEARCH_DEPTH || !(node instanceof UIPanelAPI)) continue;
                List<UIComponentAPI> kids = ((UIPanelAPI) node).getChildrenCopy2();
                if (kids == null) continue;
                for (UIComponentAPI kid : kids) {
                    if (kid != null) queue.add(new Object[] { kid, Integer.valueOf(depth + 1) });
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void mountButton(CoreUIAPI coreUI, Object refitPanel, ButtonAPI vanillaAutofit) {
        try {
            UIPanelAPI targetParent = (refitPanel instanceof UIPanelAPI) ? (UIPanelAPI) refitPanel : coreUI;
            PositionAPI parentPos = targetParent.getPosition();

            float relX;
            float relY;
            float btnW = BTN_W;
            float btnH = BTN_H;
            String placement;
            PositionAPI vPos = vanillaAutofit != null ? vanillaAutofit.getPosition() : null;
            if (vPos != null && parentPos != null && vPos.getWidth() > 20f && vPos.getHeight() > 10f) {
                // Same row as vanilla "Autofit... [V]", immediately to its right
                btnH = vPos.getHeight();
                // Match the vanilla button width exactly so the Orbitron 20 label is not squeezed.
                btnW = computeButtonWidth(vPos.getWidth());
                Float nextX = null;
                ButtonAPI nextBtn = findNextFreeOpButton(targetParent);
                if (nextBtn != null && nextBtn.getPosition() != null) {
                    PositionAPI nPos = nextBtn.getPosition();
                    // Same column as vanilla "Next w/ free OP" (directly under our button), on the Autofit row
                    if (nPos.getWidth() > 20f && nPos.getX() > vPos.getX() + 20f) nextX = Float.valueOf(nPos.getX());
                }
                relX = computeButtonRelX(parentPos.getX(), vPos.getX(), vPos.getWidth(), nextX);
                relY = (vPos.getY() - parentPos.getY());
                placement = "right of vanilla Autofit button";
            } else {
                relX = 306f;
                relY = 6f;
                placement = "fallback bottom area";
            }

            CustomPanelAPI container = Global.getSettings().createCustom(btnW, btnH, null);
            TooltipMakerAPI tt = container.createUIElement(btnW, btnH, false);
            Color base = Misc.getBrightPlayerColor();
            Color bg = Misc.getDarkPlayerColor();
            tt.setButtonFontOrbitron20(); // vanilla Refit buttons use graphics/fonts/orbitron20aa.fnt
            ButtonAPI btn = tt.addButton("Custom Autofit...", "ca_direct_refit_btn", base, bg,
                    Alignment.MID, CutStyle.C2_MENU, btnW, btnH, 0f);
            btn.setShortcut(48, true); // LWJGL Keyboard.KEY_B
            // Zero out TooltipMakerAPI's default left margin so the button's left edge aligns pixel-for-pixel with Next w/free OP.
            btn.getPosition().inTL(0f, 0f);
            tt.addTooltipToPrevious(new BaseTooltipCreator() {
                @Override
                public float getTooltipWidth(Object tooltipParam) {
                    return 340f;
                }

                @Override
                public void createTooltip(TooltipMakerAPI tooltip, boolean expanded, Object tooltipParam) {
                    FitPreset p = ProfileStore.getProfile().getPreset();
                    tooltip.addPara("Open the Custom Autofit window directly for this ship.", Misc.getHighlightColor(), 0f);
                    tooltip.addPara("Active preset: " + p.getDisplayNameWithCategory(), Misc.getBrightPlayerColor(), 4f);
                    tooltip.addPara("Inspect the live ship & weapon preview, browse all unlocked hullmods, "
                            + "check officer recommendations, and apply in one click.", Misc.getTextColor(), 4f);
                }
            }, TooltipLocation.ABOVE);
            container.addUIElement(tt).inTL(0f, 0f);

            targetParent.addComponent(container).inBL(relX, relY);

            mountedParent = targetParent;
            mountedRefitPanel = refitPanel;
            mountedCoreUI = coreUI;
            buttonContainer = container;
            customAutofitButton = btn;
            attachedOnSession = true;

            if (!attachLogged) {
                attachLogged = true;
                log.info("CustomAutofit: direct 'Custom Autofit...' button attached (" + placement
                        + ", refitClass=" + refitPanel.getClass().getSimpleName() + ").");
            }
        } catch (Throwable t) {
            if (!unexpectedErrorLogged) {
                unexpectedErrorLogged = true;
                log.warn("CustomAutofit: failed to mount direct Refit button", t);
            }
            unmountButton();
        }
    }

    private void unmountButton() {
        if (mountedParent != null && buttonContainer != null) {
            try {
                mountedParent.removeComponent(buttonContainer);
            } catch (Throwable ignored) {
            }
        }
        mountedParent = null;
        mountedRefitPanel = null;
        mountedCoreUI = null;
        buttonContainer = null;
        customAutofitButton = null;
    }

    private void handleButtonClick(Object refitPanel) {
        if (refitPanel == null) return;
        try {
            Object shipDisplay = discoverShipDisplay(refitPanel);
            if (shipDisplay == null) {
                showFallbackNotice("Could not find the ship on the Refit screen.");
                return;
            }

            Object shipObj = SafeInvoke.call(getShipHandle, shipDisplay);
            Object variantObj = SafeInvoke.call(getCurrentVariantHandle, shipDisplay);
            Object memberObj = SafeInvoke.call(getMemberHandle, refitPanel);

            if (!(shipObj instanceof ShipAPI) || !(variantObj instanceof ShipVariantAPI)) {
                showFallbackNotice("No ship is selected for refitting.");
                return;
            }

            ShipAPI ship = (ShipAPI) shipObj;
            ShipVariantAPI currentVariant = (ShipVariantAPI) variantObj;
            FleetMemberAPI member = (memberObj instanceof FleetMemberAPI) ? (FleetMemberAPI) memberObj : null;

            AutofitPluginDelegate delegate = null;
            MethodHandle ctor = resolveNativeDelegateCtor();
            if (ctor != null) {
                Object delegateObj = SafeInvoke.call(ctor, nativeDelegateArgs(ship, currentVariant, refitPanel));
                if (delegateObj instanceof AutofitPluginDelegate) {
                    delegate = (AutofitPluginDelegate) delegateObj;
                }
            }
            if (delegate == null) {
                delegate = new DirectRefitDelegate(ship, member, refitPanel, syncWithCurrentVariantHandle, resolveCoreUI(),
                        shipDisplay, syncDisplayWithVariantHandle);
            }

            PersonAPI commander = (Global.getSector() != null && Global.getSector().getPlayerPerson() != null)
                    ? Global.getSector().getPlayerPerson() : null;
            CustomAutofitPlugin plugin = new CustomAutofitPlugin(commander);
            plugin.openPickerDirectly(currentVariant, delegate);
        } catch (Throwable t) {
            log.warn("CustomAutofit: error opening overlay from direct Refit button", t);
            showFallbackNotice("Custom Autofit could not open for this ship.");
        }
    }

    /** The CoreUIAPI that was current when the button mounted, else the campaign UI's live core UI (never null if the campaign UI is up). */
    private CoreUIAPI resolveCoreUI() {
        if (mountedCoreUI != null) return mountedCoreUI;
        try {
            if (Global.getSector() != null && Global.getSector().getCampaignUI() != null) {
                return Global.getSector().getCampaignUI().getCore2();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void showFallbackNotice(String detail) {
        try {
            if (Global.getSector() != null && Global.getSector().getCampaignUI() != null) {
                Global.getSector().getCampaignUI().showMessageDialog(
                        detail + "\n\nPlease open Autofit... [V] and click 'Hullmods & Fit... [Q]' instead."
                );
            }
        } catch (Throwable ignored) {
        }
    }
}
