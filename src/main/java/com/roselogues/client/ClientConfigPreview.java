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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID, value = Dist.CLIENT)
public class ClientConfigPreview {

    private record VoiceData(SoundEvent sound, float basePitch) {}

    private static final List<VoiceData> VOICES = List.of(
            new VoiceData(SoundEvents.NOTE_BLOCK_HARP.get(), 0.72f),
            new VoiceData(SoundEvents.NOTE_BLOCK_FLUTE.get(), 0.65f),
            new VoiceData(SoundEvents.NOTE_BLOCK_GUITAR.get(), 0.78f),
            new VoiceData(SoundEvents.NOTE_BLOCK_XYLOPHONE.get(), 0.62f),
            new VoiceData(SoundEvents.NOTE_BLOCK_BANJO.get(), 0.70f),
            new VoiceData(SoundEvents.NOTE_BLOCK_BASS.get(), 0.82f)
    );

    private static final Map<String, VoiceData> NAMED_VOICES = Map.of(
            "harp", VOICES.get(0),
            "flute", VOICES.get(1),
            "guitar", VOICES.get(2),
            "xylophone", VOICES.get(3),
            "banjo", VOICES.get(4),
            "bass", VOICES.get(5)
    );

    private static boolean reflectionReady = false;
    private static Class<?> configScreenClass = null;
    private static Field activeFolderField = null;
    private static Method getEntriesMethod = null;
    private static Method getValueMethod = null;
    private static Method getNameMethod = null;

    private static void initReflection() {
        if (reflectionReady) return;
        reflectionReady = true;
        if (!ModList.get().isLoaded("configured")) return;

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
        if (!ModList.get().isLoaded("configured")) return;
        initReflection();

        Screen screen = event.getScreen();
        if (configScreenClass == null || !configScreenClass.isInstance(screen)) return;

        String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
        if (!title.contains("roselogues")) return;

        Minecraft mc = Minecraft.getInstance();
        String langCode = mc.getLanguageManager().getSelected();
        boolean isRu = langCode != null && langCode.equalsIgnoreCase("ru_ru");
        Component label = Component.literal(isRu ? "Прослушать голос" : "Voice Preview");

        int btnWidth = isRu ? 116 : 96;
        Button previewBtn = Button.builder(label, btn -> triggerPreview(screen))
                .bounds(screen.width - btnWidth - 8, 6, btnWidth, 20)
                .build();
        event.addListener(previewBtn);
    }

    private static void triggerPreview(Screen screen) {
        String voiceType = RoseloguesConfig.CLIENT.voiceType.get();
        float voicePitch = RoseloguesConfig.CLIENT.voicePitch.get().floatValue();
        float voiceVol = RoseloguesConfig.CLIENT.voiceVolume.get().floatValue();

        try {
            if (activeFolderField != null && getEntriesMethod != null && getValueMethod != null && getNameMethod != null) {
                Object folder = activeFolderField.get(screen);
                if (folder != null && getEntriesMethod.invoke(folder) instanceof Collection<?> entries) {
                    for (Object entry : entries) {
                        if (entry == null) continue;
                        Object nameObj = getNameMethod.invoke(entry);
                        if (!(nameObj instanceof String name)) continue;
                        if ("voiceType".equals(name)) {
                            Object val = getValueMethod.invoke(entry);
                            if (val != null) voiceType = val.toString();
                        } else if ("voicePitch".equals(name)) {
                            Object val = getValueMethod.invoke(entry);
                            if (val instanceof Number num) voicePitch = num.floatValue();
                        } else if ("voiceVolume".equals(name)) {
                            Object val = getValueMethod.invoke(entry);
                            if (val instanceof Number num) voiceVol = num.floatValue();
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        Minecraft mc = Minecraft.getInstance();
        String chosen = voiceType != null ? voiceType.toLowerCase(Locale.ROOT).trim() : "auto";
        VoiceData data = NAMED_VOICES.get(chosen);
        if (data == null) {
            UUID uuid = mc.player != null ? mc.player.getUUID() : UUID.randomUUID();
            data = VOICES.get(Math.floorMod(uuid.hashCode(), VOICES.size()));
        }

        float cleanPitch = (Float.isNaN(voicePitch) || Float.isInfinite(voicePitch)) ? 0.0f : voicePitch;
        float basePitch = cleanPitch > 0.0f ? Math.max(0.5f, Math.min(1.5f, cleanPitch)) : data.basePitch();
        float volume = Math.max(0.15f, Math.min(1.0f, voiceVol));

        SoundManager soundManager = mc.getSoundManager();
        RandomSource random = RandomSource.create();
        for (int i = 0; i < 5; i++) {
            float pitch = basePitch + ThreadLocalRandom.current().nextFloat() * 0.12f;
            SimpleSoundInstance instance = (mc.level != null && mc.player != null)
                    ? new SimpleSoundInstance(data.sound(), SoundSource.PLAYERS, volume, pitch, random, false, 0,
                            SimpleSoundInstance.Attenuation.LINEAR, mc.player.getX(), mc.player.getY(), mc.player.getZ(), false)
                    : SimpleSoundInstance.forUI(data.sound(), pitch, volume);
            soundManager.playDelayed(instance, i * 2);
        }
    }
}
