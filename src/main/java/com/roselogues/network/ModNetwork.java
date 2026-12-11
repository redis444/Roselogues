package com.roselogues.network;

import com.roselogues.RoseloguesMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class ModNetwork {
    private static final String PROTOCOL_VERSION = "2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RoseloguesMod.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(ClientSayPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .decoder(ClientSayPacket::decode)
                .encoder(ClientSayPacket::encode)
                .consumerMainThread(ClientSayPacket::handle)
                .add();

        CHANNEL.messageBuilder(ServerBroadcastPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .decoder(ServerBroadcastPacket::decode)
                .encoder(ServerBroadcastPacket::encode)
                .consumerMainThread(ServerBroadcastPacket::handle)
                .add();

        CHANNEL.messageBuilder(ClientVoiceSyncPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .decoder(ClientVoiceSyncPacket::decode)
                .encoder(ClientVoiceSyncPacket::encode)
                .consumerMainThread(ClientVoiceSyncPacket::handle)
                .add();
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }

    public static void sendToPlayer(ServerPlayer player, ServerBroadcastPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
