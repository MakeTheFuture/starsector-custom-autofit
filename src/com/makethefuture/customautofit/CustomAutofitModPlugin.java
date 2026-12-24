package com.makethefuture.customautofit;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.Global;

/**
 * Entry point for Custom Autofit mod.
 * Registers the transient CustomAutofitCampaignPlugin and RefitButtonInjector on every game load.
 */
public class CustomAutofitModPlugin extends BaseModPlugin {

    private static final Logger log = Logger.getLogger(CustomAutofitModPlugin.class);

    @Override
    public void onApplicationLoad() {
        ProfileStore.reloadFromDiskAndLuna();
        log.info("CustomAutofit: loaded successfully");
    }

    @Override
    public void onGameLoad(boolean newGame) {
        ProfileStore.reloadFromDiskAndLuna();
        if (Global.getSector() != null) {
            Global.getSector().unregisterPlugin(CustomAutofitCampaignPlugin.PLUGIN_ID);
            Global.getSector().registerPlugin(new CustomAutofitCampaignPlugin());
            if (!Global.getSector().hasTransientScript(RefitButtonInjector.class)) {
                Global.getSector().addTransientScript(new RefitButtonInjector());
            }
            log.info("CustomAutofit: registered transient CustomAutofitCampaignPlugin and RefitButtonInjector");
        }
    }
}
