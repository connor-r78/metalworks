package com.example.metalworks.currency;

import com.example.metalworks.Metal;
import com.example.metalworks.MetalworksConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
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

    public static CurrencyData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(CurrencyData::load, CurrencyData::new, NAME);
    }

    public Currency get(UUID id) {
        return id == null ? Currency.standard() : currencies.get(id);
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
        Currency c = new Currency(UUID.randomUUID(), name, owner, ownerName,
                Currency.defaultValues(), MetalworksConfig.DEFAULT_TAX_PERCENT);
        currencies.put(c.id, c);
        setDirty();
        return c;
    }

    public static boolean isValidName(String name) {
        return name.matches("[A-Za-z0-9_-]{2,16}") && !name.toLowerCase(Locale.ROOT).equals("standard");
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
        return tag;
    }

    public static CurrencyData load(CompoundTag tag) {
        CurrencyData data = new CurrencyData();
        ListTag list = tag.getList("currencies", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Currency c = Currency.load(list.getCompound(i));
            if (c.id != null) data.currencies.put(c.id, c);
        }
        return data;
    }
}
