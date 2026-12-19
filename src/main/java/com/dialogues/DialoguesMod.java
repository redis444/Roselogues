package com.dialogues;

import com.dialogues.client.ClientDialogueHandler;
import com.dialogues.client.WorldDialogueRenderer;
import com.dialogues.config.DialoguesConfig;
import com.dialogues.config.PhraseManager;
import com.dialogues.network.ModNetwork;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

@Mod(DialoguesMod.MOD_ID)
public class DialoguesMod {
    public static final String MOD_ID = "dialogues";

    private static void migrateLegacyRoseloguesConfig() {
        try {
            Path cfgDir = FMLPaths.CONFIGDIR.get();
            for (String suffix : new String[]{"-client.toml", "-common.toml"}) {
                Path oldFile = cfgDir.resolve("roselogues" + suffix);
                Path newFile = cfgDir.resolve("dialogues" + suffix);
                if (Files.isRegularFile(oldFile) && !Files.exists(newFile)) {
                    String content = Files.readString(oldFile, StandardCharsets.UTF_8);
                    content = content.replace("roselogues", "dialogues");
                    Files.writeString(newFile, content, StandardCharsets.UTF_8); Files.deleteIfExists(oldFile);
                }
            }
            Path oldSounds = cfgDir.resolve("roselogues").resolve("sounds");
            Path newSounds = cfgDir.resolve("dialogues").resolve("sounds");
            if (Files.isDirectory(oldSounds)) {
                Files.createDirectories(newSounds);
                try (Stream<Path> stream = Files.list(oldSounds)) {
                    stream.filter(Files::isRegularFile).forEach(src -> {
                        try {
                            Path dst = newSounds.resolve(src.getFileName().toString());
                            if (!Files.exists(dst)) Files.copy(src, dst);
                        } catch (Exception ignored) {}
                    });
                }
            }
        } catch (Exception ignored) {}
    }

    public DialoguesMod(IEventBus modEventBus, ModContainer modContainer) {
        migrateLegacyRoseloguesConfig();
        PhraseManager.loadDefaults();
        modContainer.registerConfig(ModConfig.Type.COMMON, DialoguesConfig.COMMON_SPEC, "dialogues-common.toml");
        modContainer.registerConfig(ModConfig.Type.CLIENT, DialoguesConfig.CLIENT_SPEC, "dialogues-client.toml");

        modEventBus.addListener(ModNetwork::register);
        modEventBus.addListener(this::onConfigLoad);
        modEventBus.addListener(this::onConfigReload);
    }

    private void onConfigLoad(final ModConfigEvent.Loading event) { handleConfigSync(event.getConfig());
        try (java.util.stream.Stream<java.nio.file.Path> s = java.nio.file.Files.list(FMLPaths.CONFIGDIR.get())) {
            s.filter(p -> p.getFileName().toString().startsWith("dialogues-") && p.getFileName().toString().endsWith(".bak"))
             .forEach(p -> { try { java.nio.file.Files.deleteIfExists(p); } catch (Exception ignored) {} });
        } catch (Exception ignored) {} }
    private void onConfigReload(final ModConfigEvent.Reloading event) { handleConfigSync(event.getConfig()); }

    private void handleConfigSync(ModConfig modConfig) {
        if (modConfig == null) return;
        Object spec = modConfig.getSpec();
        if (spec == DialoguesConfig.COMMON_SPEC) {
            try {
                var loaded = modConfig.getLoadedConfig(); var cfg = loaded != null ? loaded.config() : null;
                if (cfg != null && cfg.contains("general.oreBlocks")) {
                    Object oldOres = cfg.get("general.oreBlocks");
                    if (oldOres instanceof List<?> list) {
                        List<String> migrated = new ArrayList<>();
                        for (Object o : list) if (o instanceof String s && !s.isBlank()) migrated.add(s);
                        if (!migrated.isEmpty()) DialoguesConfig.COMMON.valuableOres.set(migrated);
                    }
                    cfg.remove("general.oreBlocks");
                }
            } catch (Throwable ignored) {}
            DialoguesConfig.COMMON.refreshCaches();
        } else if (spec == DialoguesConfig.CLIENT_SPEC) {
            DialoguesConfig.CLIENT.refreshCaches();
            PhraseManager.syncFromConfig();
            if (FMLEnvironment.dist == Dist.CLIENT) {
                WorldDialogueRenderer.refreshRenderCache();
                ClientDialogueHandler.syncVoiceToServer();
            }
        }
    }
}