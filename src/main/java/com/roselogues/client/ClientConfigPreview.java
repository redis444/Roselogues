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
    private static EditBox colorBox;
    private static SoundEvent snd;
    private static float pitch = 1f, vol = 0.65f;
    private static int step = 2, notesLeft = 0, ticks = 0;

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post e) {
        voiceBtn = null; colorBtn = null; colorBox = null;
        Screen s = e.getScreen();
        if (!s.getClass().getName().contains("Config")) return;
        String t = s.getTitle().getString().toLowerCase(Locale.ROOT);
        List<AbstractWidget> list = new ArrayList<>();
        walk(s, list, 0);
        boolean isVoice = t.contains("voice") || t.contains("\u0433\u043e\u043b\u043e\u0441");
        boolean isSub = t.contains("subtitle") || t.contains("\u0441\u0443\u0431\u0442\u0438\u0442\u0440");
        AbstractWidget done = null;
        for (AbstractWidget w : list) {
            String m = w.getMessage().getString().toLowerCase(Locale.ROOT);
            if (w.getY() >= s.height - 40 && (m.contains("done") || m.contains("save") || m.contains("\u0433\u043e\u0442\u043e\u0432\u043e"))) done = w;
            if (w instanceof EditBox eb && (eb.getValue().trim().startsWith("#") || isSub)) colorBox = eb;
            if (m.contains("voice") || m.contains("\u0433\u043e\u043b\u043e\u0441")) isVoice = true;
        }
        if (isVoice) {
            boolean ru = Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ru");
            int x = done != null ? Math.min(s.width - 84, done.getX() + done.getWidth() + 8) : s.width / 2 + 108;
            int y = done != null ? done.getY() : s.height - 28;
            voiceBtn = Button.builder(Component.literal(ru ? "\u25b6 \u0413\u043e\u043b\u043e\u0441" : "\u25b6 Voice"), b -> play(s)).bounds(x, y, 76, 20).build();
            e.addListener(voiceBtn);
        }
        if (colorBox != null) {
            EditBox b = colorBox;
            colorBtn = Button.builder(Component.empty(), btn -> b.setValue(String.format("#%02X%02X%02X", 90 + RND.nextInt(166), 90 + RND.nextInt(166), 90 + RND.nextInt(166))))
                    .bounds(Math.max(4, b.getX() - 24), b.getY(), 20, b.getHeight()).build();
            e.addListener(colorBtn);
        }
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post e) {
        if (colorBtn == null || colorBox == null) return;
        colorBtn.setX(Math.max(4, colorBox.getX() - 24));
        colorBtn.setY(colorBox.getY());
        String hex = colorBox.getValue().trim().replace("#", "");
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