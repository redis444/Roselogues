package com.dialogues.network;

import com.dialogues.DialoguesMod;
import com.dialogues.client.CustomVoiceSoundManager;
import com.dialogues.server.ServerDialogueHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ClientCustomSoundPacket(byte[] oggData) implements CustomPacketPayload {
    public static final Type<ClientCustomSoundPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(DialoguesMod.MOD_ID, "client_custom_sound"));
    public static final StreamCodec<FriendlyByteBuf, ClientCustomSoundPacket> STREAM_CODEC = StreamCodec.of(
            (buf, msg) -> buf.writeByteArray(msg.oggData != null && msg.oggData.length <= CustomVoiceSoundManager.MAX_FILE_BYTES ? msg.oggData : new byte[0]),
            buf -> new ClientCustomSoundPacket(buf.readByteArray(CustomVoiceSoundManager.MAX_FILE_BYTES))
    );
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(ClientCustomSoundPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer sender) ServerDialogueHandler.updatePlayerCustomSound(sender, msg.oggData); });
    }
}