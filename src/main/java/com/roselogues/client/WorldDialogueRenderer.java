package com.roselogues.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.roselogues.RoseloguesMod;
import com.roselogues.config.RoseloguesConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID, value = Dist.CLIENT)
public class WorldDialogueRenderer {

    private record ScreenPos(float x, float y) {}
    private record LosCacheEntry(boolean visible, long expiresAtMs) {}

    private static final Map<UUID, ScreenPos> projectedPositions = new HashMap<>();
    private static final Map<UUID, LosCacheEntry> losCache = new HashMap<>();
    private static final Vector4f tempVec = new Vector4f();
    private static final Matrix4f combinedMatrix = new Matrix4f();

    private static Field toolHighlightTimerField = null;
    private static boolean toolTimerChecked = false;

    public static void clearCache() {
        projectedPositions.clear();
        losCache.clear();
    }

    private static boolean checkLineOfSightCached(Player viewer, Player target, long nowMs) {
        UUID targetUuid = target.getUUID();
        LosCacheEntry cached = losCache.get(targetUuid);
        if (cached != null && nowMs < cached.expiresAtMs) {
            return cached.visible;
        }
        boolean visible = viewer.hasLineOfSight(target);
        losCache.put(targetUuid, new LosCacheEntry(visible, nowMs + 150L));
        return visible;
    }

    private static boolean isItemNameVisible(Minecraft mc) {
        if (!toolTimerChecked) {
            toolTimerChecked = true;
            try {
                toolHighlightTimerField = ObfuscationReflectionHelper.findField(Gui.class, "f_92990_");
            } catch (Exception ignored) {
                try {
                    Field f = Gui.class.getDeclaredField("toolHighlightTimer");
                    f.setAccessible(true);
                    toolHighlightTimerField = f;
                } catch (Exception ignored2) {}
            }
        }
        if (toolHighlightTimerField != null && mc.gui != null) {
            try {
                return toolHighlightTimerField.getInt(mc.gui) > 0;
            } catch (Exception ignored) {}
        }
        return false;
    }

    private static int getDynamicBottomOffset(Minecraft mc) {
        int barHeight = 39;
        if (mc.gui instanceof ForgeGui forgeGui) {
            barHeight = Math.max(forgeGui.leftHeight, forgeGui.rightHeight);
        }
        if (mc.gameMode != null && !mc.gameMode.canHurtPlayer()) {
            barHeight = 25;
        }
        int itemNameShift = isItemNameVisible(mc) ? 14 : 0;
        return barHeight + 36 + itemNameShift + RoseloguesConfig.CLIENT.ownSubtitleOffsetY.get();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        projectedPositions.clear();
        if (!ClientDialogueHandler.hasWorldDialogues() || !RoseloguesConfig.CLIENT.enableWorldSubtitles.get()) {
            if (!losCache.isEmpty()) losCache.clear();
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        float partialTick = event.getPartialTick();

        PoseStack poseStack = event.getPoseStack();
        combinedMatrix.set(event.getProjectionMatrix()).mul(poseStack.last().pose());

        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        double maxDist = RoseloguesConfig.CLIENT.worldSubtitleDistance.get();
        double maxDistSq = maxDist * maxDist;
        double heightMult = RoseloguesConfig.CLIENT.worldSubtitleHeight.get();
        long nowMs = System.currentTimeMillis();

        for (Player player : mc.level.players()) {
            if (player == mc.player) continue;
            if (ClientDialogueHandler.getCachedWorldLines(player.getUUID(), mc) == null) continue;
            if (player.distanceToSqr(mc.player) > maxDistSq) continue;
            if (!checkLineOfSightCached(mc.player, player, nowMs)) continue;

            double px = player.xo + (player.getX() - player.xo) * partialTick - camPos.x;
            double py = player.yo + (player.getY() - player.yo) * partialTick + player.getBbHeight() * heightMult - camPos.y;
            double pz = player.zo + (player.getZ() - player.zo) * partialTick - camPos.z;

            tempVec.set((float) px, (float) py, (float) pz, 1.0f);
            tempVec.mul(combinedMatrix);

            if (tempVec.w <= 0.05f) continue;

            float ndcX = tempVec.x / tempVec.w;
            float ndcY = tempVec.y / tempVec.w;

            if (ndcX < -1.2f || ndcX > 1.2f || ndcY < -1.2f || ndcY > 1.2f) continue;

            float sx = (ndcX * 0.5f + 0.5f) * screenWidth;
            float sy = (0.5f - ndcY * 0.5f) * screenHeight;
            projectedPositions.put(player.getUUID(), new ScreenPos(sx, sy));
        }
    }

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) return;

        String ownText = ClientDialogueHandler.getOwnVisibleText();
        if (ownText == null && projectedPositions.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        GuiGraphics guiGraphics = event.getGuiGraphics();
        Font font = mc.font;

        if (ownText != null) {
            int alpha = ClientDialogueHandler.getOwnAlpha();
            if (alpha > 4) {
                int color = ((alpha & 0xFF) << 24) | 0xFFFFFF;
                int centerX = mc.getWindow().getGuiScaledWidth() / 2;
                int bottomY = mc.getWindow().getGuiScaledHeight() - getDynamicBottomOffset(mc);
                guiGraphics.drawCenteredString(font, ownText, centerX, bottomY, color);
            }
        }

        if (!projectedPositions.isEmpty()) {
            PoseStack poseStack = guiGraphics.pose();
            float scale = RoseloguesConfig.CLIENT.worldSubtitleScale.get().floatValue();

            for (Map.Entry<UUID, ScreenPos> entry : projectedPositions.entrySet()) {
                UUID uuid = entry.getKey();
                List<FormattedCharSequence> lines = ClientDialogueHandler.getCachedWorldLines(uuid, mc);
                if (lines == null || lines.isEmpty()) continue;

                int alpha = ClientDialogueHandler.getWorldAlpha(uuid);
                if (alpha <= 4) continue;
                int color = ((alpha & 0xFF) << 24) | 0xFFFFFF;

                ScreenPos pos = entry.getValue();
                int lineCount = Math.min(lines.size(), 3);
                int startY = -((lineCount - 1) * 5);

                poseStack.pushPose();
                poseStack.translate(pos.x, pos.y, 0.0f);
                if (scale != 1.0f) {
                    poseStack.scale(scale, scale, 1.0f);
                }

                for (int i = 0; i < lineCount; i++) {
                    guiGraphics.drawCenteredString(font, lines.get(i), 0, startY + i * 10, color);
                }

                poseStack.popPose();
            }
        }
    }
}
