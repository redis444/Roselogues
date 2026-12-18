package com.dialogues.client;

import com.dialogues.DialoguesMod;
import com.dialogues.config.DialoguesConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.List;

@EventBusSubscriber(modid = DialoguesMod.MOD_ID, value = Dist.CLIENT)
public class MultiplayerBadgeRenderer {

    @SubscribeEvent
    public static void onRenderMultiplayerScreen(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof JoinMultiplayerScreen screen)) return;
        if (!DialoguesConfig.CLIENT.allowNetworkCustomVoices.get()) return;

        ServerSelectionList serverList = null;
        for (GuiEventListener child : screen.children()) {
            if (child instanceof ServerSelectionList ssl) {
                serverList = ssl;
                break;
            }
        }
        if (serverList == null) return;

        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int mx = event.getMouseX();
        int my = event.getMouseY();

        int listTop = serverList.getY();
        int listBottom = serverList.getBottom();
        int rowLeft = serverList.getRowLeft();
        int rowWidth = serverList.getRowWidth();
        int scroll = (int) serverList.getScrollAmount();

        Component badge = Component.translatable("dialogues.gui.server_badge").withStyle(ChatFormatting.GOLD);
        int badgeW = mc.font.width(badge);

        List<ServerSelectionList.Entry> entries = serverList.children();
        for (int i = 0; i < entries.size(); i++) {
            ServerSelectionList.Entry entry = entries.get(i);
            if (!(entry instanceof ServerSelectionList.OnlineServerEntry) && !(entry instanceof ServerSelectionList.NetworkServerEntry)) continue;

            int rowTop = listTop + 4 - scroll + i * 36;
            int rowBottom = rowTop + 36;
            if (rowBottom < listTop || rowTop > listBottom) continue;

            int bx = rowLeft + rowWidth - badgeW - 6;
            int by = rowTop + 22;

            if (by >= listTop && (by + 9) <= listBottom) {
                g.fill(bx - 3, by - 1, bx + badgeW + 2, by + 9, 0x90000000);
                g.drawString(mc.font, badge, bx, by, 0xFFFFAA00, true);

                if (mx >= bx - 3 && mx <= bx + badgeW + 2 && my >= by - 1 && my <= by + 9) {
                    g.renderTooltip(
                            mc.font,
                            List.of(
                                    Component.translatable("dialogues.gui.server_badge.tip1").withStyle(ChatFormatting.GOLD).getVisualOrderText(),
                                    Component.translatable("dialogues.gui.server_badge.tip2").withStyle(ChatFormatting.GRAY).getVisualOrderText()
                            ),
                            mx,
                            my
                    );
                }
            }
        }
    }
}