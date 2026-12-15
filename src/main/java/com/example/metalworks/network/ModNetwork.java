package com.example.metalworks.network;

import com.example.metalworks.Metalworks;
import com.example.metalworks.currency.CurrencyData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    private ModNetwork() {}

    private static final String PROTOCOL = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            Metalworks.id("main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    public static void register() {
        CHANNEL.registerMessage(0, SyncCurrenciesPacket.class,
                SyncCurrenciesPacket::encode, SyncCurrenciesPacket::decode, SyncCurrenciesPacket::handle);
    }

    public static void syncTo(ServerPlayer player) {
        CurrencyData data = CurrencyData.get(player.getServer());
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SyncCurrenciesPacket(data.syncList()));
    }

    /** Call after any change to a currency (created, values, tax). */
    public static void syncAll(MinecraftServer server) {
        CurrencyData data = CurrencyData.get(server);
        CHANNEL.send(PacketDistributor.ALL.noArg(), new SyncCurrenciesPacket(data.syncList()));
    }
}
