package com.roselogues;

import com.roselogues.client.ClientDialogueHandler;
import com.roselogues.client.WorldDialogueRenderer;
import com.roselogues.config.PhraseManager;
import com.roselogues.config.RoseloguesConfig;
import com.roselogues.network.ModNetwork;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(RoseloguesMod.MOD_ID)
public class RoseloguesMod {
    public static final String MOD_ID = "roselogues";

    public RoseloguesMod(IEventBus modEventBus, ModContainer modContainer) {
        PhraseManager.loadDefaults();
        modContainer.registerConfig(ModConfig.Type.COMMON, RoseloguesConfig.COMMON_SPEC, "roselogues-common.toml");
        modContainer.registerConfig(ModConfig.Type.CLIENT, RoseloguesConfig.CLIENT_SPEC, "roselogues-client.toml");

        if (FMLEnvironment.dist == Dist.CLIENT) {
            modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        }

        modEventBus.addListener(ModNetwork::register);
        modEventBus.addListener(this::onConfigLoad);
        modEventBus.addListener(this::onConfigReload);
    }

    private void onConfigLoad(final ModConfigEvent.Loading event) {
        handleConfigSync(event.getConfig());
    }

    private void onConfigReload(final ModConfigEvent.Reloading event) {
        handleConfigSync(event.getConfig());
    }

    private void handleConfigSync(ModConfig modConfig) {
        if (modConfig == null) return;
        Object spec = modConfig.getSpec();
        if (spec == RoseloguesConfig.COMMON_SPEC) {
            RoseloguesConfig.COMMON.refreshCaches();
        } else if (spec == RoseloguesConfig.CLIENT_SPEC) {
            RoseloguesConfig.CLIENT.refreshCaches();
            PhraseManager.syncFromConfig();
            if (FMLEnvironment.dist == Dist.CLIENT) {
                WorldDialogueRenderer.refreshRenderCache();
                ClientDialogueHandler.syncVoiceToServer();
            }
        }
    }
}