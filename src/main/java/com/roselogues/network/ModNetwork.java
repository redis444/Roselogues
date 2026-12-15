package com.roselogues.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public class ModNetwork {

    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar("5");
        registrar.playToClient(ServerBroadcastPacket.TYPE, ServerBroadcastPacket.STREAM_CODEC, ServerBroadcastPacket::handle);
        registrar.playToServer(ClientVoiceSyncPacket.TYPE, ClientVoiceSyncPacket.STREAM_CODEC, ClientVoiceSyncPacket::handle);
    }

    public static void sendToServer(CustomPacketPayload packet) {
        PacketDistributor.sendToServer(packet);
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload packet) {
        PacketDistributor.sendToPlayer(player, packet);
    }
}