package com.roselogues.client;

import com.roselogues.RoseloguesMod;
import com.roselogues.config.RoseloguesConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID, value = Dist.CLIENT)
public class ClientConfigPreview {

    private static final boolean CONFIGURED_LOADED = ModList.get().isLoaded("configured");
    private static final UUID FALLBACK_UUID = UUID.randomUUID();
    private static final String RU_PREVIEW_LABEL = "\u041f\u0440\u043e\u0441\u043b\u0443\u0448\u0430\u0442\u044c \u0433\u043e\u043b\u043e\u0441";

    private static boolean reflectionChecked = false;
    private static Class<?> configScreenClass = null;
    private static Class<?> configItemClass = null;
    private static Field valueHolderField = null;
    private static Method holderGetMethod = null;
    private static Field specValueField = null;

    private static void ensureReflection() {
        if (reflectionChecked) return;
        reflectionChecked = true;
        try {
            configScreenClass = Class.forName("com.mrcrayfish.configured.client.screen.ConfigScreen");
        } catch (Exception ignored) {
            return;
        }
        try {
            configItemClass = Class.forName("com.mrcrayfish.configured.client.screen.ConfigScreen$ConfigItem");
            Class<?> iConfigValueClass = Class.forName("com.mrcrayfish.configured.api.IConfigValue");
            for (Field f : configItemClass.getDeclaredFields()) {
                if (iConfigValueClass.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    valueHolderField = f;
                    break;
                }
            }
            holderGetMethod = iConfigValueClass.getMethod("get");

            Class<?> forgeValueClass = Class.forName("com.mrcrayfish.configured.impl.forge.ForgeValue");
            for (Field f : forgeValueClass.getDeclaredFields()) {
                if (ForgeConfigSpec.ConfigValue.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    specValueField = f;
                    break;
                }
            }
        } catch (Exception ignored) {}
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
        Component label = Component.literal(isRu ? RU_PREVIEW_LABEL : "Voice Preview");

        int btnWidth = isRu ? 116 : 96;
        event.addListener(Button.builder(label, btn -> triggerPreview(screen))
                .bounds(screen.width - btnWidth - 8, 6, btnWidth, 20)
                .build());
    }

    private static void triggerPreview(Screen screen) {
        String voiceType = RoseloguesConfig.CLIENT.voiceType.get().name().toLowerCase(Locale.ROOT);
        float voicePitch = RoseloguesConfig.CLIENT.voicePitch.get().floatValue();
        float voiceVol = RoseloguesConfig.CLIENT.voiceVolume.get().floatValue();
        int typingSpeed = RoseloguesConfig.CLIENT.typingSpeedTicks.get();
        int everyN = RoseloguesConfig.CLIENT.soundEveryNChars.get();

        if (configItemClass != null && valueHolderField != null && holderGetMethod != null && specValueField != null) {
            try {
                for (GuiEventListener child : screen.children()) {
                    if (child instanceof ContainerEventHandler listHandler) {
                        for (GuiEventListener item : listHandler.children()) {
                            if (!configItemClass.isInstance(item)) continue;
                            Object holder = valueHolderField.get(item);
                            if (holder == null || !specValueField.getDeclaringClass().isInstance(holder)) continue;

                            Object specVal = specValueField.get(holder);
                            Object liveVal = holderGetMethod.invoke(holder);
                            if (liveVal == null) continue;

                            if (specVal == RoseloguesConfig.CLIENT.voiceType) {
                                voiceType = liveVal.toString().toLowerCase(Locale.ROOT);
                            } else if (specVal == RoseloguesConfig.CLIENT.voicePitch && liveVal instanceof Number n) {
                                voicePitch = n.floatValue();
                            } else if (specVal == RoseloguesConfig.CLIENT.voiceVolume && liveVal instanceof Number n) {
                                voiceVol = n.floatValue();
                            } else if (specVal == RoseloguesConfig.CLIENT.typingSpeedTicks && liveVal instanceof Number n) {
                                typingSpeed = n.intValue();
                            } else if (specVal == RoseloguesConfig.CLIENT.soundEveryNChars && liveVal instanceof Number n) {
                                everyN = n.intValue();
                            }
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
        long stepMs = Math.max(1, typingSpeed * everyN) * 50L;

        SoundManager soundManager = mc.getSoundManager();
        soundManager.stop(sound.getLocation(), SoundSource.MASTER);

        for (int i = 0; i < 5; i++) {
            float pitch = basePitch + ThreadLocalRandom.current().nextFloat() * 0.12f;
            long delayMs = i * stepMs;
            if (delayMs == 0L) {
                soundManager.play(SimpleSoundInstance.forUI(sound, pitch, volume));
            } else {
                Executor delayed = CompletableFuture.delayedExecutor(delayMs, TimeUnit.MILLISECONDS, mc);
                CompletableFuture.runAsync(() -> soundManager.play(SimpleSoundInstance.forUI(sound, pitch, volume)), delayed);
            }
        }
    }
}
