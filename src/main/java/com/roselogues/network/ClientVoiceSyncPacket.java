package com.roselogues.network;

import com.roselogues.server.ServerDialogueHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ClientVoiceSyncPacket {
    private final String voiceType;
    private final float voicePitch;

    public ClientVoiceSyncPacket(String voiceType, float voicePitch) {
        this.voiceType = voiceType != null ? voiceType : "auto";
        this.voicePitch = voicePitch;
    }

    public static void encode(ClientVoiceSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.voiceType, 32);
        buf.writeFloat(msg.voicePitch);
    }

    public static ClientVoiceSyncPacket decode(FriendlyByteBuf buf) {
        return new ClientVoiceSyncPacket(buf.readUtf(32), buf.readFloat());
    }

    public static void handle(ClientVoiceSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null) {
                ServerDialogueHandler.updatePlayerVoice(sender.getUUID(), msg.voiceType, msg.voicePitch);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
