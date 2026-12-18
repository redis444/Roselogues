package com.dialogues.network;

import com.dialogues.DialoguesMod;
import com.dialogues.client.CustomVoiceSoundManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.UUID;

public record ServerCustomSoundPacket(UUID playerUuid, byte[] oggData) implements CustomPacketPayload {
    public static final Type<ServerCustomSoundPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(DialoguesMod.MOD_ID, "server_custom_sound"));
    public static final StreamCodec<FriendlyByteBuf, ServerCustomSoundPacket> STREAM_CODEC = StreamCodec.of(
            (buf, msg) -> {
                buf.writeUUID(msg.playerUuid);
                buf.writeByteArray(msg.oggData != null && msg.oggData.length <= CustomVoiceSoundManager.MAX_FILE_BYTES ? msg.oggData : new byte[0]);
            },
            buf -> new ServerCustomSoundPacket(buf.readUUID(), buf.readByteArray(CustomVoiceSoundManager.MAX_FILE_BYTES))
    );
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(ServerCustomSoundPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> CustomVoiceSoundManager.setRemoteOgg(msg.playerUuid, msg.oggData));
    }
}