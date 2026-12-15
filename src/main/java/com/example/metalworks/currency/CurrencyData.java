package com.example.metalworks.currency;

import com.example.metalworks.Metal;
import com.example.metalworks.MetalworksConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Every player-made currency in the world, saved with the overworld. */
public class CurrencyData extends SavedData {
    private static final String NAME = "metalworks_currencies";

    private final Map<UUID, Currency> currencies = new LinkedHashMap<>();
    /** The British system. Not saved with the other currencies, only its drift is. */
    private final Currency british = Currency.createBritish();

    public static CurrencyData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(CurrencyData::load, CurrencyData::new, NAME);
    }

    /** A built-in currency for null / their fixed ids; otherwise a player currency (null if it doesn't exist). */
    public Currency get(UUID id) {
        if (id == null || Currency.STANDARD_ID.equals(id)) return Currency.standard();
        if (Currency.BRITISH_ID.equals(id)) return british;
        return currencies.get(id);
    }

    public Currency british() {
        return british;
    }

    /** Everything a client needs to price coins: the British system plus every player currency. */
    public List<Currency> syncList() {
        List<Currency> out = new ArrayList<>();
        out.add(british);
        out.addAll(currencies.values());
        return out;
    }

    /** By name: us/standard, sterling/british, or a player currency. Null if unknown. */
    public Currency lookup(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.equals("us") || n.equals("standard")) return Currency.standard();
        if (n.equals("sterling") || n.equals("british")) return british;
        return findByName(name);
    }

    public Collection<Currency> all() {
        return currencies.values();
    }

    public List<Currency> ownedBy(UUID owner) {
        List<Currency> out = new ArrayList<>();
        for (Currency c : currencies.values()) {
            if (owner.equals(c.owner)) out.add(c);
        }
        return out;
    }

    /** Case-insensitive lookup; names are unique across the whole world. */
    public Currency findByName(String name) {
        for (Currency c : currencies.values()) {
            if (c.name.equalsIgnoreCase(name)) return c;
        }
        return null;
    }

    public Currency create(UUID owner, String ownerName, String name) {
        Currency c = new Currency(UUID.randomUUID(), name, owner, ownerName, MetalworksConfig.DEFAULT_TAX_PERCENT);
        currencies.put(c.id, c);
        setDirty();
        return c;
    }

    /** Once a day: every player currency's floating rate takes a small random step. */
    public void driftDaily(RandomSource random) {
        List<Currency> all = syncList();
        for (Currency c : all) {
            double step = (random.nextDouble() * 2.0 - 1.0) * MetalworksConfig.DRIFT_STEP;
            c.drift = Math.max(1.0 - MetalworksConfig.DRIFT_MAX, Math.min(1.0 + MetalworksConfig.DRIFT_MAX, c.drift * (1.0 + step)));
        }
        setDirty();
    }

    public static boolean isValidName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return name.matches("[A-Za-z0-9_-]{2,16}") && !List.of("standard", "us", "sterling", "british").contains(n);
    }

    public static Metal parseMetal(String s) {
        for (Metal m : Metal.values()) {
            if (m.name().equalsIgnoreCase(s)) return m;
        }
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Currency c : currencies.values()) list.add(c.save());
        tag.put("currencies", list);
        tag.putDouble("britishDrift", british.drift);
        return tag;
    }

    public static CurrencyData load(CompoundTag tag) {
        CurrencyData data = new CurrencyData();
        if (tag.contains("britishDrift", Tag.TAG_ANY_NUMERIC)) data.british.drift = tag.getDouble("britishDrift");
        ListTag list = tag.getList("currencies", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            if (!t.hasUUID("id")) continue;
            Currency c = Currency.load(t);
            data.currencies.put(c.id, c);
        }
        return data;
    }
}
