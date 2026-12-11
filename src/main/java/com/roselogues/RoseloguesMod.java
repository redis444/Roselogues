package com.roselogues;

import com.roselogues.client.ClientDialogueHandler;
import com.roselogues.config.PhraseManager;
import com.roselogues.config.RoseloguesConfig;
import com.roselogues.network.ModNetwork;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(RoseloguesMod.MOD_ID)
public class RoseloguesMod {
    public static final String MOD_ID = "roselogues";

    public RoseloguesMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        PhraseManager.loadDefaults();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, RoseloguesConfig.COMMON_SPEC, "roselogues-common.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, RoseloguesConfig.CLIENT_SPEC, "roselogues-client.toml");

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::onConfigLoad);
        modEventBus.addListener(this::onConfigReload);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModNetwork::register);
    }

    private void onConfigLoad(final ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == RoseloguesConfig.CLIENT_SPEC) {
            PhraseManager.syncFromConfig();
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientDialogueHandler::syncVoiceToServer);
        }
    }

    private void onConfigReload(final ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == RoseloguesConfig.CLIENT_SPEC) {
            PhraseManager.syncFromConfig();
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientDialogueHandler::syncVoiceToServer);
        }
    }
}
