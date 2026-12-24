package com.makethefuture.customautofit;

import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.CoreUIAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.loading.FighterWingSpecAPI;
import com.fs.starfarer.api.loading.WeaponSlotAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.plugins.AutofitPlugin.AutofitPluginDelegate;
import com.fs.starfarer.api.plugins.AutofitPlugin.AvailableFighter;
import com.fs.starfarer.api.plugins.AutofitPlugin.AvailableWeapon;
import com.fs.starfarer.api.util.Misc;

/**
 * Pure public-API fallback AutofitPluginDelegate used when Starsector's internal obfuscated delegate class
 * cannot be resolved by name (e.g. different obfuscation seed between Windows / Linux / macOS builds).
 * Uses only public Starsector APIs plus an optional MethodHandle to refitPanel.syncWithCurrentVariant().
 */
final class DirectRefitDelegate implements AutofitPluginDelegate {

    private final ShipAPI ship;
    private final FleetMemberAPI member;
    private final Object refitPanel;
    private final MethodHandle syncWithCurrentVariant;
    /** Real CoreUIAPI of the open campaign screen; submarket plugins call coreUI.getTradeMode() inside isEnabled(coreUI). */
    private final CoreUIAPI coreUI;
    /** Optional ShipDisplay panel + its syncWithVariant(HullVariantSpec) handle (what vanilla's delegate calls). */
    private final Object shipDisplay;
    private final MethodHandle syncDisplayWithVariant;

    DirectRefitDelegate(ShipAPI ship, FleetMemberAPI member, Object refitPanel, MethodHandle syncWithCurrentVariant,
                        CoreUIAPI coreUI) {
        this(ship, member, refitPanel, syncWithCurrentVariant, coreUI, null, null);
    }

    DirectRefitDelegate(ShipAPI ship, FleetMemberAPI member, Object refitPanel, MethodHandle syncWithCurrentVariant,
                        CoreUIAPI coreUI, Object shipDisplay, MethodHandle syncDisplayWithVariant) {
        this.shipDisplay = shipDisplay;
        this.syncDisplayWithVariant = syncDisplayWithVariant;
        this.coreUI = coreUI;
        this.ship = ship;
        this.member = member;
        this.refitPanel = refitPanel;
        this.syncWithCurrentVariant = syncWithCurrentVariant;
    }

    @Override
    public ShipAPI getShip() {
        return ship;
    }

    @Override
    public FleetMemberAPI getFleetMember() {
        return member;
    }

    @Override
    public FactionAPI getFaction() {
        return Global.getSector() != null ? Global.getSector().getPlayerFaction() : null;
    }

    @Override
    public MarketAPI getMarket() {
        try {
            if (Global.getSector() == null || Global.getSector().getCampaignUI() == null) return null;
            InteractionDialogAPI dialog = Global.getSector().getCampaignUI().getCurrentInteractionDialog();
            if (dialog != null && dialog.getInteractionTarget() != null) {
                return dialog.getInteractionTarget().getMarket();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Override
    public boolean isAllowSlightRandomization() {
        return false;
    }

    @Override
    public boolean isPlayerCampaignRefit() {
        return true;
    }

    /**
     * Same rule as vanilla's refit delegate (ModPickerDialogV3.canInstallGivenMarket): whether the hullmod's effect allows
     * adding/removing it right now (dock / market requirements). It is NOT an "unlocked" test - vanilla lets you remove any
     * installed hullmod, including ones whose modspec you have not unlocked. Adding is still limited to unlocked hullmods
     * by getAvailableHullmods(), which the planners consult.
     */
    @Override
    public boolean canAddRemoveHullmodInPlayerCampaignRefit(String modId) {
        if (modId == null) return false;
        try {
            com.fs.starfarer.api.loading.HullModSpecAPI spec = Misc.getMod(modId);
            if (spec == null) return false;
            if (spec.getEffect() == null) return true;
            CoreUIAPI ui = resolveCoreUI();
            MarketAPI market = getMarket();
            return spec.getEffect().canBeAddedOrRemovedNow(ship, market, ui != null ? ui.getTradeMode() : null);
        } catch (Throwable t) {
            return true;
        }
    }

    @Override
    public List<String> getAvailableHullmods() {
        FactionAPI faction = getFaction();
        if (faction == null) return new ArrayList<String>();
        return new ArrayList<String>(faction.getKnownHullMods());
    }

    @Override
    public boolean isPriority(WeaponSpecAPI weapon) {
        return false;
    }

    @Override
    public boolean isPriority(FighterWingSpecAPI wing) {
        return false;
    }

    @Override
    public void syncUIWithVariant(ShipVariantAPI variant) {
        try {
            if (member != null && variant != null) {
                member.setVariant(variant, false, true);
                member.updateStats();
            }
        } catch (Throwable ignored) {
        }
        if (shipDisplay != null && syncDisplayWithVariant != null && variant != null) {
            SafeInvoke.call(syncDisplayWithVariant, shipDisplay, variant);
        }
        if (refitPanel != null && syncWithCurrentVariant != null) {
            SafeInvoke.call(syncWithCurrentVariant, refitPanel);
        }
    }

    @Override
    public void clearWeaponSlot(WeaponSlotAPI slot, ShipVariantAPI variant) {
        if (slot == null || variant == null) return;
        String existing = variant.getWeaponId(slot.getId());
        if (existing != null && !existing.isEmpty()) {
            variant.clearSlot(slot.getId());
            CargoAPI playerCargo = getPlayerCargo();
            if (playerCargo != null) {
                playerCargo.addWeapons(existing, 1);
            }
        }
    }

    @Override
    public void fitWeaponInSlot(WeaponSlotAPI slot, AvailableWeapon weapon, ShipVariantAPI variant) {
        if (slot == null || weapon == null || variant == null || weapon.getQuantity() <= 0) return;
        clearWeaponSlot(slot, variant);
        if (consumeFromSource(weapon.getSource(), weapon.getSubmarket(), weapon.getPrice(), weapon.getId(), true)) {
            weapon.setQuantity(weapon.getQuantity() - 1);
            variant.addWeapon(slot.getId(), weapon.getId());
        }
    }

    @Override
    public void clearFighterSlot(int index, ShipVariantAPI variant) {
        if (variant == null || index < 0) return;
        String existing = variant.getWingId(index);
        if (existing != null && !existing.isEmpty()) {
            variant.setWingId(index, null);
            CargoAPI playerCargo = getPlayerCargo();
            if (playerCargo != null) {
                playerCargo.addFighters(existing, 1);
            }
        }
    }

    @Override
    public void fitFighterInSlot(int index, AvailableFighter fighter, ShipVariantAPI variant) {
        if (variant == null || fighter == null || index < 0 || fighter.getQuantity() <= 0) return;
        clearFighterSlot(index, variant);
        if (consumeFromSource(fighter.getSource(), fighter.getSubmarket(), fighter.getPrice(), fighter.getId(), false)) {
            fighter.setQuantity(fighter.getQuantity() - 1);
            variant.setWingId(index, fighter.getId());
        }
    }

    @Override
    public List<AvailableWeapon> getAvailableWeapons() {
        List<AvailableWeapon> out = new ArrayList<AvailableWeapon>();
        CargoAPI playerCargo = getPlayerCargo();
        if (playerCargo != null) {
            collectWeaponsFromCargo(playerCargo, null, 0f, out);
        }
        collectWeaponsFromMarket(getMarket(), out);
        return out;
    }

    @Override
    public List<AvailableFighter> getAvailableFighters() {
        List<AvailableFighter> out = new ArrayList<AvailableFighter>();
        CargoAPI playerCargo = getPlayerCargo();
        if (playerCargo != null) {
            collectFightersFromCargo(playerCargo, null, 0f, out);
        }
        collectFightersFromMarket(getMarket(), out);
        return out;
    }

    /** Resolves the live CoreUIAPI: the one handed in by RefitButtonInjector, else the campaign UI's current core UI. */
    CoreUIAPI resolveCoreUI() {
        if (coreUI != null) return coreUI;
        try {
            if (Global.getSector() != null && Global.getSector().getCampaignUI() != null) {
                return Global.getSector().getCampaignUI().getCore2();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * True if the player may buy from this non-storage submarket. Passes the real CoreUIAPI to isEnabled(ui) because
     * vanilla plugins call ui.getTradeMode() (NPE with null). Without a CoreUI we never call isEnabled(null); only the
     * plain Open and Black Market are trusted. Any exception from a modded submarket means "not available".
     */
    private boolean isSubmarketBuyable(SubmarketAPI sub) {
        try {
            if (sub.getPlugin() == null) return false;
            CoreUIAPI ui = resolveCoreUI();
            if (ui != null) {
                return sub.getPlugin().isEnabled(ui);
            }
            String id = sub.getSpecId();
            return Submarkets.SUBMARKET_OPEN.equals(id) || Submarkets.SUBMARKET_BLACK.equals(id);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Adds weapons from the market's storage (free, if accessible) and enabled submarkets (priced). Never throws. */
    void collectWeaponsFromMarket(MarketAPI market, List<AvailableWeapon> out) {
        if (market == null) return;
        List<SubmarketAPI> subs;
        try {
            subs = market.getSubmarketsCopy();
        } catch (Throwable ignored) {
            return;
        }
        if (subs == null) return;
        for (SubmarketAPI sub : subs) {
            try {
                if (sub == null || sub.getCargo() == null) continue;
                if (Submarkets.SUBMARKET_STORAGE.equals(sub.getSpecId())) {
                    if (Misc.playerHasStorageAccess(market)) {
                        collectWeaponsFromCargo(sub.getCargo(), sub, 0f, out);
                    }
                } else if (isSubmarketBuyable(sub)) {
                    collectWeaponsFromCargo(sub.getCargo(), sub, 1f + sub.getTariff(), out);
                }
            } catch (Throwable ignored) {
                // A modded or unusual submarket must never break the preview.
            }
        }
    }

    /** Fighter-wing counterpart of collectWeaponsFromMarket. Never throws. */
    void collectFightersFromMarket(MarketAPI market, List<AvailableFighter> out) {
        if (market == null) return;
        List<SubmarketAPI> subs;
        try {
            subs = market.getSubmarketsCopy();
        } catch (Throwable ignored) {
            return;
        }
        if (subs == null) return;
        for (SubmarketAPI sub : subs) {
            try {
                if (sub == null || sub.getCargo() == null) continue;
                if (Submarkets.SUBMARKET_STORAGE.equals(sub.getSpecId())) {
                    if (Misc.playerHasStorageAccess(market)) {
                        collectFightersFromCargo(sub.getCargo(), sub, 0f, out);
                    }
                } else if (isSubmarketBuyable(sub)) {
                    collectFightersFromCargo(sub.getCargo(), sub, 1f + sub.getTariff(), out);
                }
            } catch (Throwable ignored) {
                // A modded or unusual submarket must never break the preview.
            }
        }
    }

    private void collectWeaponsFromCargo(CargoAPI cargo, SubmarketAPI sub, float priceMult, List<AvailableWeapon> out) {
        for (CargoStackAPI stack : cargo.getStacksCopy()) {
            if (stack == null || !stack.isWeaponStack() || stack.getSize() < 1f) continue;
            WeaponSpecAPI spec = stack.getWeaponSpecIfWeapon();
            if (spec == null) continue;
            int qty = (int) stack.getSize();
            float price = (priceMult > 0f) ? Math.round(spec.getBaseValue() * priceMult) : 0f;
            out.add(new SimpleAvailableWeapon(spec, cargo, sub, price, qty));
        }
    }

    private void collectFightersFromCargo(CargoAPI cargo, SubmarketAPI sub, float priceMult, List<AvailableFighter> out) {
        for (CargoStackAPI stack : cargo.getStacksCopy()) {
            if (stack == null || !stack.isFighterWingStack() || stack.getSize() < 1f) continue;
            FighterWingSpecAPI spec = stack.getFighterWingSpecIfWing();
            if (spec == null) continue;
            int qty = (int) stack.getSize();
            float price = (priceMult > 0f) ? Math.round(spec.getBaseValue() * priceMult) : 0f;
            out.add(new SimpleAvailableFighter(spec, cargo, sub, price, qty));
        }
    }

    private boolean consumeFromSource(CargoAPI source, SubmarketAPI sub, float price, String itemId, boolean isWeapon) {
        if (source == null || itemId == null) return false;
        if (price > 0f && sub != null && !Submarkets.SUBMARKET_STORAGE.equals(sub.getSpecId())) {
            CargoAPI playerCargo = getPlayerCargo();
            if (playerCargo == null || playerCargo.getCredits().get() < price) {
                return false;
            }
            playerCargo.getCredits().subtract(price);
        }
        if (isWeapon) {
            source.removeWeapons(itemId, 1);
        } else {
            source.removeFighters(itemId, 1);
        }
        return true;
    }

    private CargoAPI getPlayerCargo() {
        CampaignFleetAPI fleet = Global.getSector() != null ? Global.getSector().getPlayerFleet() : null;
        return fleet != null ? fleet.getCargo() : null;
    }

    private static final class SimpleAvailableWeapon implements AvailableWeapon {
        private final WeaponSpecAPI spec;
        private final CargoAPI source;
        private final SubmarketAPI submarket;
        private final float price;
        private int quantity;

        SimpleAvailableWeapon(WeaponSpecAPI spec, CargoAPI source, SubmarketAPI submarket, float price, int quantity) {
            this.spec = spec;
            this.source = source;
            this.submarket = submarket;
            this.price = price;
            this.quantity = quantity;
        }

        @Override public String getId() { return spec.getWeaponId(); }
        @Override public WeaponSpecAPI getSpec() { return spec; }
        @Override public float getPrice() { return price; }
        @Override public CargoAPI getSource() { return source; }
        @Override public SubmarketAPI getSubmarket() { return submarket; }
        @Override public int getQuantity() { return quantity; }
        @Override public void setQuantity(int quantity) { this.quantity = Math.max(0, quantity); }
        @Override public float getOPCost(MutableCharacterStatsAPI stats, MutableShipStatsAPI shipStats) {
            return spec.getOrdnancePointCost(stats, shipStats);
        }
    }

    private static final class SimpleAvailableFighter implements AvailableFighter {
        private final FighterWingSpecAPI spec;
        private final CargoAPI source;
        private final SubmarketAPI submarket;
        private final float price;
        private int quantity;

        SimpleAvailableFighter(FighterWingSpecAPI spec, CargoAPI source, SubmarketAPI submarket, float price, int quantity) {
            this.spec = spec;
            this.source = source;
            this.submarket = submarket;
            this.price = price;
            this.quantity = quantity;
        }

        @Override public String getId() { return spec.getId(); }
        @Override public FighterWingSpecAPI getWingSpec() { return spec; }
        @Override public float getPrice() { return price; }
        @Override public CargoAPI getSource() { return source; }
        @Override public SubmarketAPI getSubmarket() { return submarket; }
        @Override public int getQuantity() { return quantity; }
        @Override public void setQuantity(int quantity) { this.quantity = Math.max(0, quantity); }
    }
}
