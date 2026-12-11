package com.roselogues.network;

import com.roselogues.client.ClientDialogueHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public class ServerBroadcastPacket {
    private final String key;
    private final String speakerName;
    private final UUID speakerUuid;
    private final String voiceType;
    private final float voicePitch;

    public ServerBroadcastPacket(String key, String speakerName, UUID speakerUuid, String voiceType, float voicePitch) {
        this.key = key;
        this.speakerName = speakerName;
        this.speakerUuid = speakerUuid;
        this.voiceType = voiceType != null ? voiceType : "auto";
        this.voicePitch = voicePitch;
    }

    public static void encode(ServerBroadcastPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.key, 64);
        buf.writeUtf(msg.speakerName, 64);
        buf.writeUUID(msg.speakerUuid);
        buf.writeUtf(msg.voiceType, 32);
        buf.writeFloat(msg.voicePitch);
    }

    public static ServerBroadcastPacket decode(FriendlyByteBuf buf) {
        return new ServerBroadcastPacket(
                buf.readUtf(64),
                buf.readUtf(64),
                buf.readUUID(),
                buf.readUtf(32),
                buf.readFloat()
        );
    }

    public static void handle(ServerBroadcastPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientDialogueHandler.onBroadcastReceived(
                        msg.key, msg.speakerName, msg.speakerUuid, msg.voiceType, msg.voicePitch
                )
        ));
        ctx.get().setPacketHandled(true);
    }
}
