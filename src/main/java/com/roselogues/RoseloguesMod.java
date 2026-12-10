package com.roselogues;

import com.roselogues.config.PhraseManager;
import com.roselogues.network.ModNetwork;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

@Mod(RoseloguesMod.MOD_ID)
public class RoseloguesMod {
    public static final String MOD_ID = "roselogues";

    public RoseloguesMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        modEventBus.addListener(this::commonSetup);

        PhraseManager.load();
        MinecraftForge.EVENT_BUS.addListener(this::onAddReloadListeners);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModNetwork::register);
    }

    private void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener((ResourceManagerReloadListener) manager -> PhraseManager.load());
    }
}