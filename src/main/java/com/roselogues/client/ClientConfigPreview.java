package com.roselogues.client;

import com.roselogues.RoseloguesMod;
import com.roselogues.config.RoseloguesConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.widget.ExtendedSlider;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

@EventBusSubscriber(modid = RoseloguesMod.MOD_ID, value = Dist.CLIENT)
public class ClientConfigPreview {

    private static final boolean CONFIGURED_LOADED = ModList.get().isLoaded("configured");
    private static final UUID FALLBACK_UUID = UUID.randomUUID();
    private static final Random RNG = new Random();

    private record TrackedOverlay(Object holder, GuiEventListener parentItem, AbstractWidget anchor, AbstractWidget overlay, int rightMargin, int targetWidth, int listTop, int listBottom) {}
    private record NumRange(double min, double max, double step, boolean isInt) {}

    private static boolean initDone = false;
    private static Class<?> configScreenClass = null;
    private static Class<?> configItemClass = null;
    private static Class<?> editListScreenClass = null;
    private static Field stringEntryHolderField = null;
    private static Method stringHolderGetMethod = null;
    private static Field itemHolderField = null;
    private static Method holderGetMethod = null;
    private static Method holderSetMethod = null;

    private static final Map<Object, NumRange> KNOWN_RANGES = new IdentityHashMap<>();
    private static final List<TrackedOverlay> overlays = new ArrayList<>();
    private static java.lang.ref.WeakReference<Screen> trackedScreenRef = null; private static ContainerEventHandler activeListHandler = null;
    private static Button activeColorButton = null;
    private static AbstractWidget activeColorWidget = null;
    private static Object activeColorHolder = null;
    private static long voiceCooldownMs = 0L;

    private static SoundEvent previewSound = null;
    private static float previewBasePitch = 1.0f;
    private static float previewVolume = 0.65f;
    private static int previewStepTicks = 2;
    private static int previewNotesLeft = 0;
    private static int previewTickCounter = 0;

    private static void setup() {
        if (KNOWN_RANGES.isEmpty()) {
            KNOWN_RANGES.put(RoseloguesConfig.CLIENT.voicePitch, new NumRange(0.0, 1.5, 0.05, false));
            KNOWN_RANGES.put(RoseloguesConfig.CLIENT.voiceVolume, new NumRange(0.0, 2.0, 0.05, false));
            KNOWN_RANGES.put(RoseloguesConfig.CLIENT.typingSpeedTicks, new NumRange(1, 10, 1, true));
            KNOWN_RANGES.put(RoseloguesConfig.CLIENT.soundEveryNChars, new NumRange(1, 10, 1, true));
            KNOWN_RANGES.put(RoseloguesConfig.CLIENT.stayDurationTicks, new NumRange(5, 200, 1, true));
            KNOWN_RANGES.put(RoseloguesConfig.CLIENT.ownSubtitleOffsetY, new NumRange(-50, 100, 1, true));
            KNOWN_RANGES.put(RoseloguesConfig.CLIENT.worldSubtitleHeight, new NumRange(0.0, 1.5, 0.02, false));
            KNOWN_RANGES.put(RoseloguesConfig.CLIENT.worldSubtitleScale, new NumRange(0.5, 2.0, 0.05, false));
            KNOWN_RANGES.put(RoseloguesConfig.CLIENT.worldSubtitleDistance, new NumRange(4, 64, 1, true));
            KNOWN_RANGES.put(RoseloguesConfig.COMMON.hearRadius, new NumRange(1.0, 64.0, 1.0, false));
            KNOWN_RANGES.put(RoseloguesConfig.COMMON.globalCombatCooldownMs, new NumRange(0, 30000, 500, true));
            KNOWN_RANGES.put(RoseloguesConfig.COMMON.globalPeaceCooldownMs, new NumRange(0, 30000, 500, true));
            KNOWN_RANGES.put(RoseloguesConfig.COMMON.globalReplyCooldownMs, new NumRange(0, 30000, 500, true));
            KNOWN_RANGES.put(RoseloguesConfig.COMMON.maxBanterTurns, new NumRange(2, 4, 1, true));
            KNOWN_RANGES.put(RoseloguesConfig.COMMON.replyDelayMinMs, new NumRange(500, 6000, 100, true));
            KNOWN_RANGES.put(RoseloguesConfig.COMMON.replyDelayMaxMs, new NumRange(500, 10000, 100, true));
            for (var v : RoseloguesConfig.COMMON.triggerChances.values()) KNOWN_RANGES.put(v, new NumRange(0.0, 1.0, 0.05, false));
            for (var e : RoseloguesConfig.COMMON.triggerCooldowns.entrySet()) KNOWN_RANGES.put(e.getValue(), new NumRange(0, "solo_idle".equals(e.getKey()) ? 90000 : 60000, 1000, true));
        }
        if (initDone) return;
        initDone = true;
        try {
            configScreenClass = Class.forName("com.mrcrayfish.configured.client.screen.ConfigScreen");
            configItemClass = Class.forName("com.mrcrayfish.configured.client.screen.ConfigScreen$ConfigItem");
            editListScreenClass = Class.forName("com.mrcrayfish.configured.client.screen.EditListScreen");
            Class<?> entryCls = Class.forName("com.mrcrayfish.configured.client.screen.EditListScreen$StringEntry");
            for (Field f : entryCls.getDeclaredFields()) {
                if (f.getType().getName().endsWith("StringHolder")) { f.setAccessible(true); stringEntryHolderField = f; break; }
            }
            Class<?> holderCls = Class.forName("com.mrcrayfish.configured.client.screen.EditListScreen$StringHolder");
            for (Method m : holderCls.getDeclaredMethods()) {
                if (m.getReturnType() == String.class && m.getParameterCount() == 0) { m.setAccessible(true); stringHolderGetMethod = m; break; }
            }
            Class<?> iVal = Class.forName("com.mrcrayfish.configured.api.IConfigValue");
            for (Field f : configItemClass.getDeclaredFields()) {
                if (iVal.isAssignableFrom(f.getType())) { f.setAccessible(true); itemHolderField = f; break; }
            }
            holderGetMethod = iVal.getMethod("get");
            for (Method m : iVal.getMethods()) {
                if (m.getName().equals("set") && m.getParameterCount() == 1) { holderSetMethod = m; break; }
            }
        } catch (Exception ignored) {}
    }

    private static Object getSpecValue(Object holder) {
        if (holder == null) return null;
        for (Field f : holder.getClass().getDeclaredFields()) {
            if (ModConfigSpec.ConfigValue.class.isAssignableFrom(f.getType())) {
                try { f.setAccessible(true); return f.get(holder); } catch (Exception ignored) {}
            }
        }
        return null;
    }

    private static AbstractWidget findMainWidget(Object item) {
        if (item instanceof ContainerEventHandler handler) {
            for (GuiEventListener child : handler.children()) {
                if (child instanceof AbstractWidget w && w.getWidth() >= 30) return w;
            }
        }
        return null;
    }

    private static Component buildColorIcon(int rgb) {
        return Component.literal("\u25a0").withStyle(Style.EMPTY.withColor(rgb));
    }

    private static int parseHexOrDefault(String raw, int fallback) {
        if (!RoseloguesConfig.Client.isValidHex(raw)) return fallback;
        String clean = raw.trim();
        if (clean.startsWith("#")) clean = clean.substring(1);
        try { return Integer.parseInt(clean, 16) & 0xFFFFFF; } catch (NumberFormatException e) { return fallback; }
    }

    private static void clearTrackedState() {
        overlays.clear();
        trackedScreenRef = null; activeListHandler = null;
        activeColorButton = null;
        activeColorWidget = null;
        activeColorHolder = null;
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) { if (!overlays.isEmpty() || activeListHandler != null) clearTrackedState(); } @SubscribeEvent public static void onScreenClosing(ScreenEvent.Closing event) {
        if (configScreenClass != null && configScreenClass.isInstance(event.getScreen())) {
            clearTrackedState();
        }
    }
    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        clearTrackedState();
        if (!CONFIGURED_LOADED) return;
        setup();

        Screen screen = event.getScreen();
        String titleLower = screen.getTitle().getString().toLowerCase(Locale.ROOT);
        if (configScreenClass == null || !configScreenClass.isInstance(screen)) return;
        if (!titleLower.contains("roselogues")) return;
        if (configItemClass == null || itemHolderField == null || holderGetMethod == null || holderSetMethod == null) return;

        boolean isVoiceTab = titleLower.contains("voice") || titleLower.contains("\u0433\u043e\u043b\u043e\u0441"); if (!isVoiceTab) { try { for (GuiEventListener child : screen.children()) { if (child instanceof ContainerEventHandler lh) { for (GuiEventListener item : lh.children()) { if (configItemClass.isInstance(item) && getSpecValue(itemHolderField.get(item)) == RoseloguesConfig.CLIENT.voiceType) { isVoiceTab = true; break; } } } if (isVoiceTab) break; } } catch (Exception ignored) {} } if (isVoiceTab) {
            EditBox searchBox = null;
            for (GuiEventListener child : screen.children()) {
                if (child instanceof EditBox eb && eb.getY() < 45) { searchBox = eb; break; }
            }
            if (searchBox != null) {
                int btnW = 58;
                int newSearchW = Math.max(80, searchBox.getWidth() - btnW - 4);
                searchBox.setWidth(newSearchW);
                event.addListener(Button.builder(Component.translatable("roselogues.gui.preview_voice"), btn -> startPreview(screen))
                        .bounds(searchBox.getX() + newSearchW + 4, searchBox.getY() - 1, btnW, 20)
                        .build());
            }
        }

        int listTop = 56;
        int listBottom = screen.height - 36;

        try {
            for (GuiEventListener child : screen.children()) {
                if (!(child instanceof ContainerEventHandler listHandler)) continue;
                trackedScreenRef = new java.lang.ref.WeakReference<>(screen); activeListHandler = listHandler;
                for (GuiEventListener item : listHandler.children()) {
                    if (!configItemClass.isInstance(item)) continue;
                    Object holder = itemHolderField.get(item);
                    if (holder == null) continue;

                    Object current = holderGetMethod.invoke(holder);
                    Object specVal = getSpecValue(holder);
                    AbstractWidget mainW = findMainWidget(item);
                    if (mainW == null) continue;

                    if (current instanceof Enum<?> currentEnum) {
                        Enum<?>[] constants = currentEnum.getDeclaringClass().getEnumConstants();
                        if (constants != null && constants.length >= 2) {
                            mainW.visible = false;
                            mainW.active = false;
                            int sliderWidth = mainW.getWidth();
                            int rightEdge = mainW.getX() + sliderWidth;

                            ExtendedSlider slider = new ExtendedSlider(
                                    rightEdge - sliderWidth, mainW.getY(), sliderWidth, mainW.getHeight(),
                                    Component.empty(), Component.empty(),
                                    0, constants.length - 1, currentEnum.ordinal(), 1, 0, false
                            ) {
                                @Override
                                protected void updateMessage() {
                                    int idx = Math.max(0, Math.min(constants.length - 1, this.getValueInt()));
                                    setMessage(Component.literal(constants[idx].name()));
                                }
                                @Override
                                protected void applyValue() {
                                    int idx = Math.max(0, Math.min(constants.length - 1, this.getValueInt()));
                                    try { holderSetMethod.invoke(holder, constants[idx]); } catch (Exception ignored) {}
                                }
                            };
                            event.addListener(slider);
                            overlays.add(new TrackedOverlay(holder, item, mainW, slider, 0, sliderWidth, listTop, listBottom));
                        }
                    } else if (current instanceof Number currentNum && specVal != null && KNOWN_RANGES.containsKey(specVal)) {
                        NumRange r = KNOWN_RANGES.get(specVal);
                        int precision = r.isInt ? 0 : 2;
                        mainW.visible = false;
                        mainW.active = false;
                        int sliderWidth = mainW.getWidth();
                        int rightEdge = mainW.getX() + sliderWidth;

                        ExtendedSlider slider = new ExtendedSlider(
                                rightEdge - sliderWidth, mainW.getY(), sliderWidth, mainW.getHeight(),
                                Component.empty(), Component.empty(),
                                r.min, Math.max(r.max, currentNum.doubleValue()), currentNum.doubleValue(), r.step, precision, true
                        ) {
                            @Override
                            protected void applyValue() {
                                try {
                                    if (r.isInt) {
                                        int val = (int) Math.round(this.getValue());
                                        holderSetMethod.invoke(holder, val);
                                        if (mainW instanceof EditBox eb) eb.setValue(Integer.toString(val));
                                    } else {
                                        double val = Math.round(this.getValue() * 100.0) / 100.0;
                                        holderSetMethod.invoke(holder, val);
                                        if (mainW instanceof EditBox eb) eb.setValue(String.format(Locale.ROOT, "%.2f", val));
                                    }
                                } catch (Exception ignored) {}
                            }
                        };
                        event.addListener(slider);
                        overlays.add(new TrackedOverlay(holder, item, mainW, slider, 0, sliderWidth, listTop, listBottom));
                    } else if (specVal == RoseloguesConfig.CLIENT.subtitleColor) {
                        String initVal = (mainW instanceof EditBox eb) ? eb.getValue() : String.valueOf(current);
                        int initRgb = parseHexOrDefault(initVal, RoseloguesConfig.CLIENT.getSubtitleRgb());
                        Button colorBtn = Button.builder(buildColorIcon(initRgb), btn -> {
                                    int rgb = randomizeColor();
                                    btn.setMessage(buildColorIcon(rgb));
                                })
                                .bounds(mainW.getX() - 24, mainW.getY(), 20, mainW.getHeight()).build();
                        activeColorButton = colorBtn;
                        activeColorWidget = mainW;
                        activeColorHolder = holder;
                        event.addListener(colorBtn);
                        overlays.add(new TrackedOverlay(holder, item, mainW, colorBtn, mainW.getWidth() + 4, 20, listTop, listBottom));
                    }
                }
            }
        } catch (Exception ignored) {}
    }
        @SubscribeEvent
    public static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        if (overlays.isEmpty()) return; if (trackedScreenRef == null || trackedScreenRef.get() != event.getScreen()) { clearTrackedState(); return; }
        List<? extends GuiEventListener> currentListChildren = (activeListHandler != null) ? activeListHandler.children() : List.of();
        Screen screen = event.getScreen();
        int topBound = 48;
        int botBound = screen.height - 34;

        int lastVisibleY = -1000;
        for (int i = 0; i < overlays.size(); i++) {
            TrackedOverlay t = overlays.get(i);
            int idx = currentListChildren.indexOf(t.parentItem);
            int y = t.anchor.getY();

            boolean strictlyIncreasing = (y - lastVisibleY) >= 18;
            boolean inBounds = idx >= 0 && strictlyIncreasing && y >= topBound && (y + 20) <= botBound;

            int rightEdge = t.anchor.getX() + t.anchor.getWidth();
            t.overlay.setX(rightEdge - t.rightMargin - t.targetWidth);
            t.overlay.setY(y);
            t.overlay.visible = inBounds;
            t.overlay.active = inBounds;

            if (inBounds) {
                lastVisibleY = y;
            }
        }
        if (activeColorButton != null && activeColorWidget != null && activeColorButton.visible) {
            String curHex = null;
            if (activeColorWidget instanceof EditBox eb) curHex = eb.getValue();
            else if (activeColorHolder != null && holderGetMethod != null) {
                try { Object v = holderGetMethod.invoke(activeColorHolder); if (v != null) curHex = v.toString(); } catch (Exception ignored) {}
            }
            int rgb = parseHexOrDefault(curHex, RoseloguesConfig.CLIENT.getSubtitleRgb());
            activeColorButton.setMessage(buildColorIcon(rgb));
        }
    }
    private static int randomizeColor() {
        float hue = RNG.nextFloat();
        float sat = 0.45f + RNG.nextFloat() * 0.50f;
        float bri = 0.88f + RNG.nextFloat() * 0.12f;
        int rgb = Color.HSBtoRGB(hue, sat, bri) & 0xFFFFFF;
        String hex = String.format(Locale.ROOT, "#%06X", rgb);

        if (activeColorWidget instanceof EditBox eb) eb.setValue(hex);
        if (activeColorHolder != null && holderSetMethod != null) {
            try { holderSetMethod.invoke(activeColorHolder, hex); } catch (Exception ignored) {}
        }
        return rgb;
    }

    private static void startPreview(Screen screen) {
        long now = System.currentTimeMillis();
        if (now < voiceCooldownMs) return;
        voiceCooldownMs = now + 1500L;

        String voiceType = RoseloguesConfig.CLIENT.voiceType.get().name().toLowerCase(Locale.ROOT);
        float voicePitch = RoseloguesConfig.CLIENT.voicePitch.get().floatValue();
        float voiceVol = RoseloguesConfig.CLIENT.voiceVolume.get().floatValue();
        int typingSpeed = RoseloguesConfig.CLIENT.typingSpeedTicks.get();
        int everyN = RoseloguesConfig.CLIENT.soundEveryNChars.get();

        if (configItemClass != null && itemHolderField != null && holderGetMethod != null) {
            try {
                for (GuiEventListener child : screen.children()) {
                    if (child instanceof ContainerEventHandler listHandler) {
                        for (GuiEventListener item : listHandler.children()) {
                            if (!configItemClass.isInstance(item)) continue;
                            Object holder = itemHolderField.get(item);
                            Object specVal = getSpecValue(holder);
                            Object liveVal = holderGetMethod.invoke(holder);
                            if (liveVal == null) continue;

                            if (liveVal instanceof RoseloguesConfig.VoiceType vt) voiceType = vt.name().toLowerCase(Locale.ROOT);
                            else if (specVal == RoseloguesConfig.CLIENT.voicePitch && liveVal instanceof Number n) voicePitch = n.floatValue();
                            else if (specVal == RoseloguesConfig.CLIENT.voiceVolume && liveVal instanceof Number n) voiceVol = n.floatValue();
                            else if (specVal == RoseloguesConfig.CLIENT.typingSpeedTicks && liveVal instanceof Number n) typingSpeed = n.intValue();
                            else if (specVal == RoseloguesConfig.CLIENT.soundEveryNChars && liveVal instanceof Number n) everyN = n.intValue();
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        Minecraft mc = Minecraft.getInstance();
        UUID uuid = mc.player != null ? mc.player.getUUID() : FALLBACK_UUID;
        previewSound = ClientDialogueHandler.getPreviewSound(uuid, voiceType);
        float cleanPitch = (Float.isNaN(voicePitch) || Float.isInfinite(voicePitch)) ? 0.0f : voicePitch;
        previewBasePitch = cleanPitch > 0.0f ? Math.max(0.5f, Math.min(1.5f, cleanPitch)) : ClientDialogueHandler.getPreviewDefaultPitch(uuid, voiceType);
        previewVolume = Math.max(0.0f, Math.min(2.0f, voiceVol));
        previewStepTicks = Math.max(1, typingSpeed * everyN);
        previewNotesLeft = 5;
        previewTickCounter = 0;

        SoundManager soundManager = mc.getSoundManager();
        soundManager.stop(previewSound.getLocation(), SoundSource.MASTER);
    }

        @SubscribeEvent
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Post event) {
        if (overlays.isEmpty() || holderGetMethod == null) return; if (trackedScreenRef == null || trackedScreenRef.get() != event.getScreen()) { clearTrackedState(); return; }
        for (TrackedOverlay ov : overlays) {
            if (ov.overlay().visible && ov.overlay() instanceof ExtendedSlider fs) {
                try {
                    Object val = holderGetMethod.invoke(ov.holder());
                    if (val instanceof Enum<?> e && fs.getValueInt() != e.ordinal()) fs.setValue(e.ordinal());
                    else if (val instanceof Number n && Math.abs(fs.getValue() - n.doubleValue()) > 0.0001) fs.setValue(n.doubleValue());
                } catch (Exception ignored) {}
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (previewNotesLeft <= 0 || previewSound == null) return;
        if (previewVolume <= 0.001f) { previewNotesLeft = 0; return; }
        if (previewTickCounter <= 0) {
            float pitch = previewBasePitch + RNG.nextFloat() * 0.12f;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(previewSound, pitch, previewVolume));
            previewNotesLeft--;
            previewTickCounter = previewStepTicks;
        } else {
            previewTickCounter--;
        }
    }
    @SubscribeEvent
    public static void onEditListRenderPost(ScreenEvent.Render.Post event) {
        if (!CONFIGURED_LOADED) return;
        setup();
        Screen screen = event.getScreen();
        if (editListScreenClass == null || !editListScreenClass.isInstance(screen)) return;
        if (stringEntryHolderField == null || stringHolderGetMethod == null) return;
        int mx = event.getMouseX();
        int my = event.getMouseY();
        if (my < 48 || my > screen.height - 34) return;
        Minecraft mc = Minecraft.getInstance();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof ContainerEventHandler listHandler) {
                for (GuiEventListener entry : listHandler.children()) {
                    if (entry instanceof ContainerEventHandler rowHandler) {
                        AbstractWidget firstBtn = null;
                        for (GuiEventListener w : rowHandler.children()) {
                            if (w instanceof AbstractWidget aw) { firstBtn = aw; break; }
                        }
                        if (firstBtn != null && my >= firstBtn.getY() - 2 && my <= firstBtn.getY() + 22) {
                            try {
                                Object holder = stringEntryHolderField.get(entry);
                                if (holder != null && stringHolderGetMethod.invoke(holder) instanceof String full && !full.isEmpty()) {
                                    event.getGuiGraphics().renderTooltip(mc.font, mc.font.split(Component.literal(full), 240), mx, my);
                                    return;
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                }
            }
        }
    }
}