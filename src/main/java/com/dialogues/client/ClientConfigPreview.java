package com.dialogues.client;

import com.dialogues.DialoguesMod;
import com.dialogues.config.DialoguesConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

@EventBusSubscriber(modid = DialoguesMod.MOD_ID, value = Dist.CLIENT)
public class ClientConfigPreview {

    private static final Random RND = new Random();
    private static final UUID FALLBACK_UUID = UUID.randomUUID();
    private static Button voiceBtn, colorBtn, folderBtn;
    private static AbstractSliderButton voiceSlider;
    private static AbstractWidget origVoiceWidget;
    private static SoundEvent snd;
    private static float pitch = 1f, vol = 0.65f;
    private static int step = 2, notesLeft = 0, ticks = 0;
    private static String savedOggBeforeEdit = "";
    private static String pendingOggSelection = "";
    private static boolean oggDirty = false;
    private static List<String> cachedOggs = List.of();

    @SubscribeEvent
    public static void onClosing(ScreenEvent.Closing e) {
        if (e.getScreen().getClass().getName().contains("ConfigurationScreen") && oggDirty) {
            applyOggToRuntime(savedOggBeforeEdit);
            oggDirty = false;
        }
    }

    private static void applyOggToRuntime(String fileName) {
        String clean = (fileName == null) ? "" : fileName;
        CustomVoiceSoundManager.setSelectedCustomFile(clean);
        if (Minecraft.getInstance().getConnection() != null) {
            byte[] b = clean.isEmpty() ? null : CustomVoiceSoundManager.loadLocalOggBytes(clean);
            com.dialogues.network.ModNetwork.sendToServer(new com.dialogues.network.ClientCustomSoundPacket(b != null ? b : new byte[0]));
        }
    }

    private static AbstractWidget findOriginalVoiceWidget(Screen s) {
        List<AbstractWidget> list = new ArrayList<>();
        walk(s, list, 0);
        for (AbstractWidget w : list) {
            if (w == voiceSlider || w == voiceBtn || w == folderBtn || w == colorBtn) continue;
            String msg = w.getMessage().getString().toUpperCase(Locale.ROOT);
            for (DialoguesConfig.VoiceType vt : DialoguesConfig.VoiceType.values()) {
                if (msg.equals(vt.name()) || msg.endsWith(": " + vt.name())) {
                    return w;
                }
            }
        }
        return null;
    }

    private static void syncSliderToCurrentState() {
        if (voiceSlider == null) return;
        DialoguesConfig.VoiceType[] constants = DialoguesConfig.VoiceType.values();
        int total = constants.length + cachedOggs.size();
        int idx = DialoguesConfig.CLIENT.voiceType.get().ordinal();
        if (!pendingOggSelection.isEmpty()) {
            int found = cachedOggs.indexOf(pendingOggSelection);
            if (found >= 0) idx = constants.length + found;
        }
        double norm = total <= 1 ? 0.0 : (double) Math.min(idx, total - 1) / (double) (total - 1);
        try {
            java.lang.reflect.Field valField = AbstractSliderButton.class.getDeclaredField("value");
            valField.setAccessible(true);
            valField.setDouble(voiceSlider, norm);
        } catch (Throwable ignored) {}
        if (idx < constants.length) {
            voiceSlider.setMessage(Component.literal(constants[idx].name()));
        } else {
            String nm = cachedOggs.get(idx - constants.length);
            if (nm.endsWith(".ogg")) nm = nm.substring(0, nm.length() - 4);
            voiceSlider.setMessage(Component.literal("OGG: " + nm));
        }
    }
    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post e) {
        voiceBtn = null; colorBtn = null; folderBtn = null; voiceSlider = null; origVoiceWidget = null;
        Screen s = e.getScreen();
        if (!s.getClass().getName().contains("ConfigurationScreen")) return;
        String title = s.getTitle().getString().toLowerCase(Locale.ROOT);
        if (!title.contains("dialogues")) return;

        int gt = title.lastIndexOf('>');
        String section = gt >= 0 ? title.substring(gt + 1).trim() : title;
        boolean isVoice = section.equals("voice") || section.equals("\u0433\u043e\u043b\u043e\u0441");
        boolean isSub = section.equals("subtitles") || section.equals("\u0441\u0443\u0431\u0442\u0438\u0442\u0440\u044b");

        if (isVoice) {
            CustomVoiceSoundManager.invalidateOggCache();
            cachedOggs = CustomVoiceSoundManager.listLocalOggFiles();
            voiceBtn = Button.builder(Component.translatable("dialogues.gui.preview_voice"), b -> play()).bounds(8, 6, 72, 20).build();
            e.addListener(voiceBtn);

            origVoiceWidget = findOriginalVoiceWidget(s);
            if (origVoiceWidget != null) {
                origVoiceWidget.visible = false;
                origVoiceWidget.active = false;
                DialoguesConfig.VoiceType[] constants = DialoguesConfig.VoiceType.values();
                int total = constants.length + cachedOggs.size();
                savedOggBeforeEdit = CustomVoiceSoundManager.getSelectedCustomFile();
                pendingOggSelection = savedOggBeforeEdit;
                oggDirty = false;
                int initIdx = DialoguesConfig.CLIENT.voiceType.get().ordinal();
                if (!savedOggBeforeEdit.isEmpty()) {
                    int found = cachedOggs.indexOf(savedOggBeforeEdit);
                    if (found >= 0) initIdx = constants.length + found;
                }
                double normInit = total <= 1 ? 0.0 : (double) Math.min(initIdx, total - 1) / (double) (total - 1);
                voiceSlider = new AbstractSliderButton(origVoiceWidget.getX(), origVoiceWidget.getY(), origVoiceWidget.getWidth(), origVoiceWidget.getHeight(), Component.empty(), normInit) {
                    private int getIdx() {
                        return total <= 1 ? 0 : Math.max(0, Math.min(total - 1, (int) Math.round(this.value * (total - 1))));
                    }
                    @Override
                    protected void updateMessage() {
                        int idx = getIdx();
                        if (idx < constants.length) setMessage(Component.literal(constants[idx].name()));
                        else {
                            String nm = cachedOggs.get(idx - constants.length);
                            if (nm.endsWith(".ogg")) nm = nm.substring(0, nm.length() - 4);
                            setMessage(Component.literal("OGG: " + nm));
                        }
                    }
                    @Override
                    protected void applyValue() {
                        int idx = getIdx();
                        if (idx < constants.length) {
                            DialoguesConfig.CLIENT.voiceType.set(constants[idx]);
                            pendingOggSelection = "";
                            oggDirty = !savedOggBeforeEdit.isEmpty();
                            applyOggToRuntime("");
                        } else {
                            String chosen = cachedOggs.get(idx - constants.length);
                            pendingOggSelection = chosen;
                            oggDirty = !chosen.equals(savedOggBeforeEdit);
                            applyOggToRuntime(chosen);
                            if (DialoguesConfig.CLIENT.voiceType.get() == DialoguesConfig.VoiceType.AUTO && constants.length > 1) {
                                DialoguesConfig.CLIENT.voiceType.set(constants[1]);
                                DialoguesConfig.CLIENT.voiceType.set(constants[0]);
                            }
                        }
                    }
                    { updateMessage(); }
                };
                e.addListener(voiceSlider);
                folderBtn = Button.builder(Component.empty(), b -> {
                    CustomVoiceSoundManager.openSoundsFolder();
                    CustomVoiceSoundManager.invalidateOggCache();
                }).bounds(origVoiceWidget.getX() - 24, origVoiceWidget.getY(), 20, origVoiceWidget.getHeight()).build();
                e.addListener(folderBtn);
            }
        }
        if (isSub) {
            colorBtn = Button.builder(Component.empty(), btn -> {}).bounds(-100, -100, 20, 20).build();
            e.addListener(colorBtn);
        }
    }
    private static EditBox findHexBox(Screen s) {
        List<AbstractWidget> list = new ArrayList<>();
        walk(s, list, 0);
        for (AbstractWidget w : list) {
            if (w instanceof EditBox eb && eb.getValue().trim().startsWith("#")) return eb;
        }
        return null;
    }

    @SubscribeEvent
    public static void onMousePre(ScreenEvent.MouseButtonPressed.Pre e) {
        if (e.getButton() != 0) return;
        double mx = e.getMouseX(), my = e.getMouseY();
        if (colorBtn != null && colorBtn.visible && colorBtn.isMouseOver(mx, my)) {
            EditBox box = findHexBox(e.getScreen());
            if (box != null) {
                int rgb = Color.HSBtoRGB(RND.nextFloat(), 0.45f + RND.nextFloat() * 0.50f, 0.88f + RND.nextFloat() * 0.12f) & 0xFFFFFF;
                box.setValue(String.format(Locale.ROOT, "#%06X", rgb));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
                e.setCanceled(true);
            }
        } else if (voiceBtn != null && voiceBtn.isMouseOver(mx, my)) {
            play();
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Post e) {
        if (!e.getScreen().getClass().getName().contains("ConfigurationScreen")) return;
        for (GuiEventListener child : e.getScreen().children()) {
            if (child instanceof Button btn && btn.active && btn.visible && btn.isMouseOver(e.getMouseX(), e.getMouseY())) {
                String msg = btn.getMessage().getString().toLowerCase(Locale.ROOT);
                if (msg.contains("done") || msg.contains("save") || msg.contains("apply") || msg.contains("\u0433\u043e\u0442\u043e\u0432\u043e") || msg.contains("\u043f\u0440\u0438\u043c\u0435\u043d\u0438\u0442\u044c")) {
                    if (oggDirty) {
                        savedOggBeforeEdit = pendingOggSelection;
                        applyOggToRuntime(savedOggBeforeEdit);
                        oggDirty = false;
                    }
                } else if (msg.contains("undo") || msg.contains("\u043e\u0442\u043c\u0435\u043d")) {
                    pendingOggSelection = savedOggBeforeEdit;
                    oggDirty = false;
                    applyOggToRuntime(savedOggBeforeEdit);
                    syncSliderToCurrentState();
                } else if (msg.contains("reset") || msg.contains("\u0441\u0431\u0440\u043e\u0441")) {
                    pendingOggSelection = "";
                    oggDirty = !savedOggBeforeEdit.isEmpty();
                    applyOggToRuntime("");
                    syncSliderToCurrentState();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post e) {
        Screen s = e.getScreen();
        GuiGraphics g = e.getGuiGraphics();
        if (voiceSlider != null) {
            AbstractWidget latest = findOriginalVoiceWidget(s);
            if (latest != null) {
                origVoiceWidget = latest;
                if (origVoiceWidget.visible || origVoiceWidget.active) {
                    origVoiceWidget.visible = false;
                    origVoiceWidget.active = false;
                    syncSliderToCurrentState();
                }
            }
            if (origVoiceWidget != null) {
                voiceSlider.setX(origVoiceWidget.getX());
                voiceSlider.setY(origVoiceWidget.getY());
                boolean vis = origVoiceWidget.getY() >= 32 && origVoiceWidget.getY() <= s.height - 36;
                voiceSlider.visible = vis;
                voiceSlider.active = vis;
                if (folderBtn != null) {
                    folderBtn.setX(voiceSlider.getX() - 24);
                    folderBtn.setY(voiceSlider.getY());
                    folderBtn.visible = vis;
                    folderBtn.active = vis;
                    if (vis) {
                        int ix = folderBtn.getX() + 4;
                        int iy = folderBtn.getY() + 5;
                        g.fill(ix, iy, ix + 5, iy + 2, 0xFFE6B800);
                        g.fill(ix, iy + 2, ix + 12, iy + 10, 0xFFFFD633);
                        g.fill(ix + 1, iy + 3, ix + 11, iy + 9, 0xFFFFE066);
                        if (folderBtn.isMouseOver(e.getMouseX(), e.getMouseY())) {
                            g.renderTooltip(Minecraft.getInstance().font, List.of(
                                    Component.translatable("dialogues.gui.custom_sounds").withStyle(ChatFormatting.GOLD).getVisualOrderText(),
                                    Component.translatable("dialogues.gui.custom_sounds.desc").withStyle(ChatFormatting.GRAY).getVisualOrderText()
                            ), e.getMouseX(), e.getMouseY());
                        }
                    }
                }
            }
        }
        if (colorBtn == null) return;
        EditBox box = findHexBox(s);
        if (box == null || box.getY() < 32 || box.getY() > s.height - 36) {
            colorBtn.visible = false;
            return;
        }
        colorBtn.visible = true;
        colorBtn.setX(Math.max(4, box.getX() - 24));
        colorBtn.setY(box.getY());
        String hex = box.getValue().trim().replace("#", "");
        if (hex.length() == 3) hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
        int rgb = 0xFFFFFF;
        try { if (hex.length() == 6) rgb = Integer.parseInt(hex, 16) & 0xFFFFFF; } catch (Exception ignored) {}
        g.fill(colorBtn.getX() + 3, colorBtn.getY() + 3, colorBtn.getX() + 17, colorBtn.getY() + 17, 0xFF000000 | rgb);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        if (notesLeft <= 0 || snd == null || ++ticks < step) return;
        ticks = 0; notesLeft--;
        float p = Math.max(0.5f, Math.min(2f, pitch + (RND.nextFloat() - 0.5f) * 0.16f));
        Minecraft mc = Minecraft.getInstance();
        UUID uid = mc.player != null ? mc.player.getUUID() : FALLBACK_UUID;
        if (!CustomVoiceSoundManager.tryPlayCustomVoice(mc, uid, null, p, vol)) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(snd, p, vol));
        }
    }

    private static void play() {
        String vt = DialoguesConfig.CLIENT.voiceType.get().name();
        Minecraft mc = Minecraft.getInstance();
        UUID uid = mc.player != null ? mc.player.getUUID() : FALLBACK_UUID;
        snd = ClientDialogueHandler.getPreviewSound(uid, vt);
        float rawP = DialoguesConfig.CLIENT.voicePitch.get().floatValue();
        pitch = rawP > 0.0f ? Math.max(0.5f, Math.min(1.5f, rawP)) : ClientDialogueHandler.getPreviewDefaultPitch(uid, vt);
        vol = Math.max(0.05f, Math.min(2f, DialoguesConfig.CLIENT.voiceVolume.get().floatValue()));
        step = Math.max(1, Math.min(6, DialoguesConfig.CLIENT.typingSpeedTicks.get() * DialoguesConfig.CLIENT.soundEveryNChars.get()));
        notesLeft = 5; ticks = step;
    }

    private static void walk(GuiEventListener r, List<AbstractWidget> out, int d) {
        if (r == null || d > 5) return;
        if (r instanceof AbstractWidget w) out.add(w);
        if (r instanceof ContainerEventHandler c) for (GuiEventListener ch : c.children()) walk(ch, out, d + 1);
    }
}