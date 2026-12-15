package com.example.metalworks.network;

import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/** Server -> client: the whole currency table (it is small), so tooltips can show names and values. */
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
            buf.writeVarInt(c.taxPercent);
            buf.writeDouble(c.drift);
            for (int m = 0; m < Currency.metals(); m++) {
                for (int s = 0; s < Currency.sizes(); s++) {
                    buf.writeDouble(c.values[m][s]);
                    buf.writeUtf(c.names[m][s] == null ? "" : c.names[m][s], 32);
                }
            }
        }
    }

    public static SyncCurrenciesPacket decode(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<Currency> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Currency c = new Currency(buf.readUUID(), buf.readUtf(32), null, buf.readUtf(64), buf.readVarInt());
            c.drift = buf.readDouble();
            for (int m = 0; m < Currency.metals(); m++) {
                for (int s = 0; s < Currency.sizes(); s++) {
                    c.values[m][s] = buf.readDouble();
                    String name = buf.readUtf(32);
                    c.names[m][s] = name.isEmpty() ? null : name;
                }
            }
            list.add(c);
        }
        return new SyncCurrenciesPacket(list);
    }

    public static void handle(SyncCurrenciesPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> CurrencyCache.replace(msg.currencies));
        context.setPacketHandled(true);
    }
}
