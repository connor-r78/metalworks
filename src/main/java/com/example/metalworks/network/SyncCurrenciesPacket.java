package com.example.metalworks.network;

import com.example.metalworks.Metal;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Server -> client: the whole currency table (it is tiny), so tooltips can show names and values. */
public class SyncCurrenciesPacket {
    private final List<Currency> currencies;

    public SyncCurrenciesPacket(Collection<Currency> currencies) {
        this.currencies = new ArrayList<>(currencies);
    }

    public static void encode(SyncCurrenciesPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.currencies.size());
        for (Currency c : msg.currencies) {
            buf.writeUUID(c.id);
            buf.writeUtf(c.name, 32);
            buf.writeUtf(c.ownerName == null ? "" : c.ownerName, 64);
            buf.writeVarInt(c.values.length);
            for (int v : c.values) buf.writeVarInt(v);
            buf.writeVarInt(c.taxPercent);
        }
    }

    public static SyncCurrenciesPacket decode(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<Currency> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            UUID id = buf.readUUID();
            String name = buf.readUtf(32);
            String owner = buf.readUtf(64);
            int[] values = new int[buf.readVarInt()];
            for (int j = 0; j < values.length; j++) values[j] = buf.readVarInt();
            int tax = buf.readVarInt();
            list.add(new Currency(id, name, null, owner, values, tax));
        }
        return new SyncCurrenciesPacket(list);
    }

    public static void handle(SyncCurrenciesPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> CurrencyCache.replace(msg.currencies));
        context.setPacketHandled(true);
    }
}
