package com.roselogues.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.roselogues.RoseloguesMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID, value = Dist.CLIENT)
public class WorldDialogueRenderer {

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderLivingEvent.Post<?, ?> event) {
        if (!(event.getEntity() instanceof Player player)) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || player == mc.player) return;

        String text = ClientDialogueHandler.getVisibleWorldText(player.getUUID());
        if (text == null || text.isEmpty()) return;

        if (player.distanceToSqr(mc.player) > 256.0) return;

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int packedLight = event.getPackedLight();
        Font font = mc.font;

        poseStack.pushPose();
        poseStack.translate(0.0, player.getBbHeight() * 0.55, 0.0);
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        poseStack.scale(-0.022f, -0.022f, 0.022f);

        List<FormattedCharSequence> lines = font.split(Component.literal(text), 140);
        int lineCount = Math.min(lines.size(), 3);
        float startY = -((lineCount - 1) * 5.0f);

        for (int i = 0; i < lineCount; i++) {
            FormattedCharSequence line = lines.get(i);
            float xOffset = -font.width(line) / 2.0f;
            font.drawInBatch(
                    line,
                    xOffset,
                    startY + i * 10.0f,
                    0xFFFFFFFF,
                    true,
                    poseStack.last().pose(),
                    buffer,
                    Font.DisplayMode.NORMAL,
                    0,
                    packedLight
            );
        }

        poseStack.popPose();
    }
}
