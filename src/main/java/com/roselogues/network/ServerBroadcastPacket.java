package com.roselogues.network;

import com.roselogues.RoseloguesMod;
import com.roselogues.client.ClientDialogueHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

public record ServerBroadcastPacket(String key, UUID speakerUuid, String voiceType, float voicePitch,
                                    String personality, ResourceLocation targetId, int phraseIndex) implements CustomPacketPayload {

    public static final Type<ServerBroadcastPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RoseloguesMod.MOD_ID, "broadcast"));

    public static final StreamCodec<FriendlyByteBuf, ServerBroadcastPacket> STREAM_CODEC = StreamCodec.of(
            (buf, msg) -> {
                buf.writeUtf(msg.key, 64);
                buf.writeUUID(msg.speakerUuid);
                buf.writeUtf(msg.voiceType != null ? msg.voiceType : "auto", 32);
                buf.writeFloat(msg.voicePitch);
                buf.writeUtf(msg.personality != null ? msg.personality : "default", 32);
                buf.writeBoolean(msg.targetId != null);
                if (msg.targetId != null) buf.writeResourceLocation(msg.targetId);
                buf.writeVarInt(msg.phraseIndex);
            },
            buf -> {
                String k = buf.readUtf(64);
                UUID id = buf.readUUID();
                String vt = buf.readUtf(32);
                float vp = buf.readFloat();
                String pers = buf.readUtf(32);
                ResourceLocation tid = buf.readBoolean() ? buf.readResourceLocation() : null;
                int idx = buf.readVarInt();
                return new ServerBroadcastPacket(k, id, vt, vp, pers, tid, idx);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerBroadcastPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDialogueHandler.onBroadcastReceived(
                msg.key, msg.speakerUuid, msg.voiceType, msg.voicePitch,
                msg.personality, msg.targetId, msg.phraseIndex
        ));
    }
}