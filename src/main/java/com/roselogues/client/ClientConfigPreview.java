package com.roselogues.client;

import com.roselogues.RoseloguesMod;
import com.roselogues.config.RoseloguesConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.awt.Color;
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
    private static final String RU_COLOR_LABEL = "\u0426\u0432\u0435\u0442: ";

    private static boolean reflectionChecked = false;
    private static Class<?> configScreenClass = null;
    private static Class<?> configItemClass = null;
    private static Field valueHolderField = null;
    private static Method holderGetMethod = null;
    private static Method holderSetMethod = null;
    private static Field specValueField = null;

    private static Button activeColorButton = null;
    private static boolean activeIsRu = false;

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
            for (Method m : iConfigValueClass.getMethods()) {
                if (m.getName().equals("set") && m.getParameterCount() == 1) {
                    holderSetMethod = m;
                    break;
                }
            }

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

    private static Component buildColorButtonLabel(boolean isRu, int rgb) {
        String prefix = isRu ? RU_COLOR_LABEL : "Color: ";
        return Component.literal(prefix)
                .append(Component.literal("\u25a0").withStyle(Style.EMPTY.withColor(rgb)));
    }

    private static int parseHexOrDefault(String raw, int fallback) {
        if (!RoseloguesConfig.Client.isValidHex(raw)) return fallback;
        String clean = raw.trim();
        if (clean.startsWith("#")) clean = clean.substring(1);
        try {
            return Integer.parseInt(clean, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        activeColorButton = null;
        if (!CONFIGURED_LOADED) return;
        ensureReflection();

        Screen screen = event.getScreen();
        if (configScreenClass == null || !configScreenClass.isInstance(screen)) return;

        String titleLower = screen.getTitle().getString().toLowerCase(Locale.ROOT);
        if (!titleLower.contains("roselogues")) return;
        if (!titleLower.contains("audio") || !titleLower.contains("display")) return;

        Minecraft mc = Minecraft.getInstance();
        String langCode = mc.getLanguageManager().getSelected();
        boolean isRu = langCode != null && langCode.equalsIgnoreCase("ru_ru");
        activeIsRu = isRu;

        int voiceBtnWidth = isRu ? 116 : 96;
        int voiceBtnX = screen.width - voiceBtnWidth - 8;
        event.addListener(Button.builder(Component.literal(isRu ? RU_PREVIEW_LABEL : "Voice Preview"), btn -> triggerPreview(screen))
                .bounds(voiceBtnX, 6, voiceBtnWidth, 20)
                .build());

        int colorBtnWidth = isRu ? 64 : 68;
        int colorBtnX = voiceBtnX - colorBtnWidth - 4;
        Button colorBtn = Button.builder(buildColorButtonLabel(isRu, RoseloguesConfig.CLIENT.getSubtitleRgb()), btn -> {
                    int rgb = randomizeColor(screen);
                    btn.setMessage(buildColorButtonLabel(isRu, rgb));
                })
                .bounds(colorBtnX, 6, colorBtnWidth, 20)
                .build();
        activeColorButton = colorBtn;
        event.addListener(colorBtn);
        syncColorButtonFromScreen(screen);
    }
    @SubscribeEvent
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Post event) {
        if (activeColorButton != null) {
            syncColorButtonFromScreen(event.getScreen());
        }
    }

    @SubscribeEvent
    public static void onKeyReleased(ScreenEvent.KeyReleased.Post event) {
        if (activeColorButton != null) {
            syncColorButtonFromScreen(event.getScreen());
        }
    }

    private static void syncColorButtonFromScreen(Screen screen) {
        if (activeColorButton == null || configItemClass == null || valueHolderField == null || specValueField == null) return;
        try {
            for (GuiEventListener child : screen.children()) {
                if (child instanceof ContainerEventHandler listHandler) {
                    for (GuiEventListener item : listHandler.children()) {
                        if (!configItemClass.isInstance(item)) continue;
                        Object holder = valueHolderField.get(item);
                        if (holder == null || !specValueField.getDeclaringClass().isInstance(holder)) continue;
                        Object specVal = specValueField.get(holder);
                        if (specVal == RoseloguesConfig.CLIENT.subtitleColor) {
                            String currentHex = null;
                            if (item instanceof ContainerEventHandler itemHandler) {
                                for (GuiEventListener sub : itemHandler.children()) {
                                    if (sub instanceof EditBox box) {
                                        currentHex = box.getValue();
                                        break;
                                    }
                                }
                            }
                            if ((currentHex == null || currentHex.isEmpty()) && holderGetMethod != null) {
                                Object val = holderGetMethod.invoke(holder);
                                if (val != null) currentHex = val.toString();
                            }
                            int rgb = parseHexOrDefault(currentHex, RoseloguesConfig.CLIENT.getSubtitleRgb());
                            activeColorButton.setMessage(buildColorButtonLabel(activeIsRu, rgb));
                            return;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private static int randomizeColor(Screen screen) {
        float hue = ThreadLocalRandom.current().nextFloat();
        float sat = 0.45f + ThreadLocalRandom.current().nextFloat() * 0.50f;
        float bri = 0.88f + ThreadLocalRandom.current().nextFloat() * 0.12f;
        int rgb = Color.HSBtoRGB(hue, sat, bri) & 0xFFFFFF;
        String hex = String.format(Locale.ROOT, "#%06X", rgb);

        if (configItemClass != null && valueHolderField != null && holderSetMethod != null && specValueField != null) {
            try {
                for (GuiEventListener child : screen.children()) {
                    if (child instanceof ContainerEventHandler listHandler) {
                        for (GuiEventListener item : listHandler.children()) {
                            if (!configItemClass.isInstance(item)) continue;
                            Object holder = valueHolderField.get(item);
                            if (holder == null || !specValueField.getDeclaringClass().isInstance(holder)) continue;
                            Object specVal = specValueField.get(holder);
                            if (specVal == RoseloguesConfig.CLIENT.subtitleColor) {
                                holderSetMethod.invoke(holder, hex);
                                if (item instanceof ContainerEventHandler itemHandler) {
                                    for (GuiEventListener sub : itemHandler.children()) {
                                        if (sub instanceof EditBox box) {
                                            box.setValue(hex);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        return rgb;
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
