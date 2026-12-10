package com.roselogues.network;

import com.roselogues.server.ServerDialogueHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ClientSayPacket {
    private final String key;

    public ClientSayPacket(String key) {
        this.key = key;
    }

    public static void encode(ClientSayPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.key, 64);
    }

    public static ClientSayPacket decode(FriendlyByteBuf buf) {
        return new ClientSayPacket(buf.readUtf(64));
    }

    public static void handle(ClientSayPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null) {
                ServerDialogueHandler.handleClientRequest(sender, msg.key);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}