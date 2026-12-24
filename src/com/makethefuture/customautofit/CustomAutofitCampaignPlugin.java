package com.makethefuture.customautofit;

import com.fs.starfarer.api.PluginPick;
import com.fs.starfarer.api.campaign.BaseCampaignPlugin;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.plugins.AutofitPlugin;

/**
 * Transient campaign plugin that overrides the Refit-screen AutofitPlugin for player ships
 * without affecting NPC fleet generation (DefaultFleetInflater).
 */
public class CustomAutofitCampaignPlugin extends BaseCampaignPlugin {

    public static final String PLUGIN_ID = "custom_autofit_campaign_plugin";

    @Override
    public String getId() {
        return PLUGIN_ID;
    }

    @Override
    public boolean isTransient() {
        return true;
    }

    @Override
    public PluginPick<AutofitPlugin> pickAutofitPlugin(FleetMemberAPI member) {
        PersonAPI commander = member != null ? member.getFleetCommanderForStats() : null;
        return new PluginPick<AutofitPlugin>(new CustomAutofitPlugin(commander), PickPriority.MOD_GENERAL);
    }
}
