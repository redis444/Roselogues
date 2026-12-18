package com.dialogues.network;

import com.dialogues.DialoguesMod;
import com.dialogues.server.ServerDialogueHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.UUID;

public record ThoughtRequestPacket(String category, ResourceLocation targetId, UUID allyUuid) implements CustomPacketPayload {
    public static final Type<ThoughtRequestPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(DialoguesMod.MOD_ID, "thought_request"));
    public static final StreamCodec<FriendlyByteBuf, ThoughtRequestPacket> STREAM_CODEC = StreamCodec.of(
            (buf, msg) -> {
                buf.writeUtf(msg.category != null ? msg.category : "thought_item", 32);
                buf.writeBoolean(msg.targetId != null);
                if (msg.targetId != null) buf.writeResourceLocation(msg.targetId);
                buf.writeBoolean(msg.allyUuid != null);
                if (msg.allyUuid != null) buf.writeUUID(msg.allyUuid);
            },
            buf -> {
                String cat = buf.readUtf(32);
                ResourceLocation id = buf.readBoolean() ? buf.readResourceLocation() : null;
                UUID ally = buf.readBoolean() ? buf.readUUID() : null;
                return new ThoughtRequestPacket(cat, id, ally);
            }
    );
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(ThoughtRequestPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer sender) ServerDialogueHandler.handleThoughtRequest(sender, msg.category, msg.targetId, msg.allyUuid); });
    }
}