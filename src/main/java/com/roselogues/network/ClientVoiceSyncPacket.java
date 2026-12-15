package com.roselogues.network;

import com.roselogues.RoseloguesMod;
import com.roselogues.server.ServerDialogueHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ClientVoiceSyncPacket(String voiceType, float voicePitch, String personality) implements CustomPacketPayload {

    public static final Type<ClientVoiceSyncPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RoseloguesMod.MOD_ID, "voice_sync"));

    public static final StreamCodec<FriendlyByteBuf, ClientVoiceSyncPacket> STREAM_CODEC = StreamCodec.of(
            (buf, msg) -> {
                buf.writeUtf(msg.voiceType != null ? msg.voiceType : "auto", 32);
                buf.writeFloat(msg.voicePitch);
                buf.writeUtf(msg.personality != null ? msg.personality : "default", 32);
            },
            buf -> new ClientVoiceSyncPacket(buf.readUtf(32), buf.readFloat(), buf.readUtf(32))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ClientVoiceSyncPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sender) {
                ServerDialogueHandler.updatePlayerProfile(sender, msg.voiceType, msg.voicePitch, msg.personality);
            }
        });
    }
}