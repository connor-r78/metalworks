package com.example.metalworks.villager;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A villager's money, stored in its persistent entity data: the currency it has locked into, and a purse of coins.
 * Coins only ever move: players pay them in, villagers pay them out and hand them to each other. Nothing creates them.
 */
public final class Purse {
    private Purse() {}

    private static final String ROOT = "metalworks";
    private static final String LOCK = "Currency";
    private static final String COINS = "Purse";
    private static final String STASH = "Stash";
    private static final String OWED = "Owed";

    private static CompoundTag root(AbstractVillager v) {
        CompoundTag data = v.getPersistentData();
        if (!data.contains(ROOT, Tag.TAG_COMPOUND)) data.put(ROOT, new CompoundTag());
        return data.getCompound(ROOT);
    }

    /** The currency this villager deals in, or null if it hasn't locked into one yet. */
    @Nullable
    public static UUID lock(AbstractVillager v) {
        CompoundTag r = root(v);
        return r.hasUUID(LOCK) ? r.getUUID(LOCK) : null;
    }

    public static void setLock(AbstractVillager v, UUID currency) {
        root(v).putUUID(LOCK, currency);
    }

    /** Copies of the purse's stacks. */
    public static List<ItemStack> coins(AbstractVillager v) {
        ListTag list = root(v).getList(COINS, Tag.TAG_COMPOUND);
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            ItemStack s = ItemStack.of(list.getCompound(i));
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static void write(AbstractVillager v, List<ItemStack> stacks) {
        ListTag list = new ListTag();
        for (ItemStack s : stacks) {
            if (!s.isEmpty()) list.add(s.save(new CompoundTag()));
        }
        root(v).put(COINS, list);
    }

    public static int count(AbstractVillager v) {
        int n = 0;
        for (ItemStack s : coins(v)) n += s.getCount();
        return n;
    }

    public static void add(AbstractVillager v, ItemStack incoming) {
        if (incoming.isEmpty()) return;
        List<ItemStack> stacks = coins(v);
        ItemStack rest = incoming.copy();
        for (ItemStack s : stacks) {
            if (ItemStack.isSameItemSameTags(s, rest) && s.getCount() < s.getMaxStackSize()) {
                int move = Math.min(rest.getCount(), s.getMaxStackSize() - s.getCount());
                s.grow(move);
                rest.shrink(move);
                if (rest.isEmpty()) break;
            }
        }
        if (!rest.isEmpty()) stacks.add(rest);
        write(v, stacks);
    }

    /** Removes `count` coins identical to `like` (same item and NBT). Returns false if the purse doesn't hold that many. */
    public static boolean remove(AbstractVillager v, ItemStack like, int count) {
        List<ItemStack> stacks = coins(v);
        int need = count;
        for (ItemStack s : stacks) {
            if (ItemStack.isSameItemSameTags(s, like)) need -= Math.min(need, s.getCount());
        }
        if (need > 0) return false;
        need = count;
        for (ItemStack s : stacks) {
            if (need > 0 && ItemStack.isSameItemSameTags(s, like)) {
                int take = Math.min(need, s.getCount());
                s.shrink(take);
                need -= take;
            }
        }
        stacks.removeIf(ItemStack::isEmpty);
        write(v, stacks);
        return true;
    }

    // ---- sales tax this villager owes to currency owners (in that currency's own face units) ----

    public static double owed(AbstractVillager v, UUID currency) {
        ListTag list = root(v).getList(OWED, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            if (t.hasUUID("Currency") && t.getUUID("Currency").equals(currency)) return t.getDouble("Amount");
        }
        return 0;
    }

    public static void setOwed(AbstractVillager v, UUID currency, double amount) {
        ListTag list = root(v).getList(OWED, Tag.TAG_COMPOUND);
        ListTag out = new ListTag();
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            if (t.hasUUID("Currency") && t.getUUID("Currency").equals(currency)) {
                found = true;
                if (amount > 1e-9) {
                    t.putDouble("Amount", amount);
                    out.add(t);
                }
            } else {
                out.add(t);
            }
        }
        if (!found && amount > 1e-9) {
            CompoundTag t = new CompoundTag();
            t.putUUID("Currency", currency);
            t.putDouble("Amount", amount);
            out.add(t);
        }
        root(v).put(OWED, out);
    }

    public static void addOwed(AbstractVillager v, UUID currency, double amount) {
        setOwed(v, currency, owed(v, currency) + amount);
    }

    // ---- crash safety: a copy of the real offers is kept while coin-priced ones are on show ----

    public static void setStash(AbstractVillager v, CompoundTag offers) {
        root(v).put(STASH, offers);
    }

    @Nullable
    public static CompoundTag takeStash(AbstractVillager v) {
        CompoundTag r = root(v);
        if (!r.contains(STASH, Tag.TAG_COMPOUND)) return null;
        CompoundTag stash = r.getCompound(STASH);
        r.remove(STASH);
        return stash;
    }
}
