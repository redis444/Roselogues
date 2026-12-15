package com.roselogues.client;

import com.roselogues.RoseloguesMod;
import com.roselogues.config.RoseloguesConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import java.util.*;

@EventBusSubscriber(modid = RoseloguesMod.MOD_ID, value = Dist.CLIENT)
public class ClientConfigPreview {
    private static final Random RND = new Random();
    private static Button voiceBtn, colorBtn;
    private static SoundEvent snd;
    private static float pitch = 1f, vol = 0.65f;
    private static int step = 2, notesLeft = 0, ticks = 0;

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post e) {
        voiceBtn = null; colorBtn = null;
        Screen s = e.getScreen();
        if (!s.getClass().getName().contains("Config")) return;
        String title = s.getTitle().getString().toLowerCase(Locale.ROOT);
        if (!title.contains("roselogues")) return;

        int gt = title.lastIndexOf('>');
        String section = gt >= 0 ? title.substring(gt + 1).trim() : title;
        boolean isVoice = section.equals("voice") || section.equals("\u0433\u043e\u043b\u043e\u0441");
        boolean isSub = section.equals("subtitles") || section.equals("\u0441\u0443\u0431\u0442\u0438\u0442\u0440\u044b");

        List<AbstractWidget> list = new ArrayList<>();
        walk(s, list, 0);
        AbstractWidget rightMostBottom = null;
        for (AbstractWidget w : list) {
            if (w.getY() >= s.height - 40 && (rightMostBottom == null || w.getX() > rightMostBottom.getX())) rightMostBottom = w;
        }

        if (isVoice) {
            boolean ru = Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ru");
            int y = rightMostBottom != null ? rightMostBottom.getY() : s.height - 26;
            int x = rightMostBottom != null ? Math.min(s.width - 78, rightMostBottom.getX() + rightMostBottom.getWidth() + 6) : s.width - 82;
            voiceBtn = Button.builder(Component.literal(ru ? "\u25b6 \u0413\u043e\u043b\u043e\u0441" : "\u25b6 Voice"), b -> play(s)).bounds(x, y, 72, 20).build();
            e.addListener(voiceBtn);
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
                box.setValue(String.format("#%02X%02X%02X", 90 + RND.nextInt(166), 90 + RND.nextInt(166), 90 + RND.nextInt(166)));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
                e.setCanceled(true);
            }
        } else if (voiceBtn != null && voiceBtn.isMouseOver(mx, my)) {
            play(e.getScreen());
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post e) {
        if (colorBtn == null) return;
        Screen s = e.getScreen();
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
        GuiGraphics g = e.getGuiGraphics();
        g.fill(colorBtn.getX() + 3, colorBtn.getY() + 3, colorBtn.getX() + 17, colorBtn.getY() + 17, 0xFF000000 | rgb);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        if (notesLeft <= 0 || snd == null || ++ticks < step) return;
        ticks = 0; notesLeft--;
        float p = Math.max(0.5f, Math.min(2f, pitch + (RND.nextFloat() - 0.5f) * 0.16f));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(snd, p, vol));
    }

    private static void play(Screen s) {
        String vt = RoseloguesConfig.CLIENT.voiceType.get().name();
        List<AbstractWidget> list = new ArrayList<>();
        walk(s, list, 0);
        for (AbstractWidget w : list) {
            String low = w.getMessage().getString().toLowerCase(Locale.ROOT);
            for (String v : new String[]{"harp", "flute", "guitar", "xylophone", "banjo", "bass", "auto"})
                if (low.equals(v) || low.endsWith(": " + v) || low.endsWith(" " + v)) vt = v;
        }
        if ("auto".equalsIgnoreCase(vt)) {
            String[] pool = {"harp", "flute", "guitar", "xylophone", "banjo", "bass"};
            vt = pool[Minecraft.getInstance().player != null ? Math.abs(Minecraft.getInstance().player.getUUID().hashCode()) % pool.length : 0];
        }
        snd = (switch (vt.toLowerCase(Locale.ROOT)) {
            case "flute" -> SoundEvents.NOTE_BLOCK_FLUTE; case "guitar" -> SoundEvents.NOTE_BLOCK_GUITAR;
            case "xylophone" -> SoundEvents.NOTE_BLOCK_XYLOPHONE; case "banjo" -> SoundEvents.NOTE_BLOCK_BANJO;
            case "bass" -> SoundEvents.NOTE_BLOCK_BASS; default -> SoundEvents.NOTE_BLOCK_HARP;
        }).value();
        pitch = Math.max(0.5f, Math.min(2f, RoseloguesConfig.CLIENT.voicePitch.get().floatValue()));
        vol = Math.max(0.05f, Math.min(2f, RoseloguesConfig.CLIENT.voiceVolume.get().floatValue()));
        step = Math.max(1, Math.min(6, RoseloguesConfig.CLIENT.typingSpeedTicks.get()));
        notesLeft = 6; ticks = step;
    }

    private static void walk(GuiEventListener r, List<AbstractWidget> out, int d) {
        if (r == null || d > 5) return;
        if (r instanceof AbstractWidget w) out.add(w);
        if (r instanceof ContainerEventHandler c) for (GuiEventListener ch : c.children()) walk(ch, out, d + 1);
    }
}