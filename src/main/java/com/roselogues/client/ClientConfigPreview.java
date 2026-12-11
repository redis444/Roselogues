package com.roselogues.client;

import com.roselogues.RoseloguesMod;
import com.roselogues.config.RoseloguesConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID, value = Dist.CLIENT)
public class ClientConfigPreview {

    private static final boolean CONFIGURED_LOADED = ModList.get().isLoaded("configured");
    private static final UUID FALLBACK_UUID = UUID.randomUUID();

    private static boolean reflectionChecked = false;
    private static Class<?> configScreenClass = null;
    private static Field activeFolderField = null;
    private static Method getEntriesMethod = null;
    private static Method getValueMethod = null;
    private static Method getNameMethod = null;

    private static void ensureReflection() {
        if (reflectionChecked) return;
        reflectionChecked = true;
        try {
            configScreenClass = Class.forName("com.mrcrayfish.configured.client.screen.ConfigScreen");
            for (Field f : configScreenClass.getDeclaredFields()) {
                if (f.getType().getName().endsWith("FolderEntry")) {
                    f.setAccessible(true);
                    activeFolderField = f;
                    break;
                }
            }
            if (activeFolderField != null) {
                getEntriesMethod = activeFolderField.getType().getMethod("getEntries");
            }
            Class<?> valueEntryClass = Class.forName("com.mrcrayfish.configured.api.ValueEntry");
            getValueMethod = valueEntryClass.getMethod("getValue");
            Class<?> entryClass = Class.forName("com.mrcrayfish.configured.api.IConfigEntry");
            getNameMethod = entryClass.getMethod("getEntryName");
        } catch (Exception ignored) {
            configScreenClass = null;
        }
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!CONFIGURED_LOADED) return;
        ensureReflection();

        Screen screen = event.getScreen();
        if (configScreenClass == null || !configScreenClass.isInstance(screen)) return;
        if (!screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("roselogues")) return;

        Minecraft mc = Minecraft.getInstance();
        String langCode = mc.getLanguageManager().getSelected();
        boolean isRu = langCode != null && langCode.equalsIgnoreCase("ru_ru");
        Component label = Component.literal(isRu ? "Прослушать голос" : "Voice Preview");

        int btnWidth = isRu ? 116 : 96;
        event.addListener(Button.builder(label, btn -> triggerPreview(screen))
                .bounds(screen.width - btnWidth - 8, 6, btnWidth, 20)
                .build());
    }

    private static void triggerPreview(Screen screen) {
        String voiceType = RoseloguesConfig.CLIENT.voiceType.get();
        float voicePitch = RoseloguesConfig.CLIENT.voicePitch.get().floatValue();
        float voiceVol = RoseloguesConfig.CLIENT.voiceVolume.get().floatValue();
        int typingSpeed = RoseloguesConfig.CLIENT.typingSpeedTicks.get();
        int everyN = RoseloguesConfig.CLIENT.soundEveryNChars.get();

        if (activeFolderField != null && getEntriesMethod != null && getValueMethod != null && getNameMethod != null) {
            try {
                Object folder = activeFolderField.get(screen);
                if (folder != null && getEntriesMethod.invoke(folder) instanceof Collection<?> entries) {
                    for (Object entry : entries) {
                        if (entry == null) continue;
                        Object nameObj = getNameMethod.invoke(entry);
                        if (!(nameObj instanceof String name)) continue;
                        Object val = getValueMethod.invoke(entry);
                        if (val == null) continue;

                        switch (name) {
                            case "voiceType" -> voiceType = val.toString();
                            case "voicePitch" -> { if (val instanceof Number n) voicePitch = n.floatValue(); }
                            case "voiceVolume" -> { if (val instanceof Number n) voiceVol = n.floatValue(); }
                            case "typingSpeedTicks" -> { if (val instanceof Number n) typingSpeed = n.intValue(); }
                            case "soundEveryNChars" -> { if (val instanceof Number n) everyN = n.intValue(); }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        Minecraft mc = Minecraft.getInstance();
        UUID uuid = mc.player != null ? mc.player.getUUID() : FALLBACK_UUID;
        SoundEvent sound = ClientDialogueHandler.getPreviewSound(uuid, voiceType);

        float cleanPitch = (Float.isNaN(voicePitch) || Float.isInfinite(voicePitch)) ? 0.0f : voicePitch;
        float basePitch = cleanPitch > 0.0f
                ? Math.max(0.5f, Math.min(1.5f, cleanPitch))
                : ClientDialogueHandler.getPreviewDefaultPitch(uuid, voiceType);
        float volume = Math.max(0.15f, Math.min(1.0f, voiceVol));
        int stepTicks = Math.max(1, typingSpeed * everyN);

        SoundManager soundManager = mc.getSoundManager();
        soundManager.stop(sound.getLocation(), SoundSource.MASTER);
        for (int i = 0; i < 5; i++) {
            float pitch = basePitch + ThreadLocalRandom.current().nextFloat() * 0.12f;
            soundManager.playDelayed(SimpleSoundInstance.forUI(sound, pitch, volume), i * stepTicks);
        }
    }
}
