package com.dialogues.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public class ModNetwork {
    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar("6").optional();
        registrar.playToClient(ServerBroadcastPacket.TYPE, ServerBroadcastPacket.STREAM_CODEC, ServerBroadcastPacket::handle);
        registrar.playToServer(ClientVoiceSyncPacket.TYPE, ClientVoiceSyncPacket.STREAM_CODEC, ClientVoiceSyncPacket::handle);
        registrar.playToServer(ClientCustomSoundPacket.TYPE, ClientCustomSoundPacket.STREAM_CODEC, ClientCustomSoundPacket::handle);
        registrar.playToClient(ServerCustomSoundPacket.TYPE, ServerCustomSoundPacket.STREAM_CODEC, ServerCustomSoundPacket::handle);
        registrar.playToServer(ThoughtRequestPacket.TYPE, ThoughtRequestPacket.STREAM_CODEC, ThoughtRequestPacket::handle);
    }
    public static void sendToServer(CustomPacketPayload packet) { PacketDistributor.sendToServer(packet); }
    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload packet) { PacketDistributor.sendToPlayer(player, packet); }
}