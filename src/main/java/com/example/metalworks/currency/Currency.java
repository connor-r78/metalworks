package com.example.metalworks.currency;

import com.example.metalworks.Metal;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A currency: a name, an owner, the owner's relative value for each metal, and a sales tax.
 * The built-in {@link #standard()} currency has no owner and uses the default metal values.
 *
 * <p><b>Face value</b> of a coin = (sum of metal share x this currency's value for that metal) x size fraction.<br>
 * <b>Exchange rate</b> = (sum of default metal values) / (sum of this currency's metal values), so one unit of
 * any currency is worth that many Standard units. Scaling every metal up uniformly therefore changes nothing
 * (no free inflation); only <i>relative</i> values matter.
 */
public final class Currency {
    private static final int N = Metal.values().length;
    private static final Currency STANDARD = new Currency(null, "Standard", null, "", defaultValues(), 0);

    /** null for the Standard currency. */
    public final UUID id;
    public final String name;
    /** null for the Standard currency and for client-side copies. */
    public final UUID owner;
    public String ownerName;
    /** Value of each metal (index = Metal ordinal), always >= 1. */
    public final int[] values;
    public int taxPercent;

    /** Coins collected as sales tax while the owner was offline. Server side only. */
    private final List<ItemStack> treasury = new ArrayList<>();

    public Currency(UUID id, String name, UUID owner, String ownerName, int[] values, int taxPercent) {
        this.id = id;
        this.name = name;
        this.owner = owner;
        this.ownerName = ownerName;
        this.values = new int[N];
        int[] def = defaultValues();
        for (int i = 0; i < N; i++) {
            this.values[i] = values != null && i < values.length && values[i] > 0 ? values[i] : def[i];
        }
        this.taxPercent = taxPercent;
    }

    public static Currency standard() {
        return STANDARD;
    }

    public static int[] defaultValues() {
        Metal[] metals = Metal.values();
        int[] v = new int[metals.length];
        for (int i = 0; i < v.length; i++) v[i] = metals[i].value;
        return v;
    }

    public boolean isStandard() {
        return id == null;
    }

    /** Face value of ONE FULL coin with this composition (parts per thousand per metal). */
    public double unitValue(int[] composition) {
        double v = 0;
        for (int i = 0; i < N && i < composition.length; i++) v += composition[i] / 1000.0 * values[i];
        return v;
    }

    /** How many Standard units one unit of this currency is worth. */
    public double rate() {
        long base = 0, mine = 0;
        Metal[] metals = Metal.values();
        for (int i = 0; i < N; i++) {
            base += metals[i].value;
            mine += values[i];
        }
        return mine <= 0 ? 1.0 : (double) base / mine;
    }

    // ---- treasury (sales tax collected while the owner was away) ----

    public void addToTreasury(ItemStack stack) {
        if (stack.isEmpty()) return;
        for (ItemStack held : treasury) {
            if (ItemStack.isSameItemSameTags(held, stack) && held.getCount() < held.getMaxStackSize()) {
                int move = Math.min(stack.getCount(), held.getMaxStackSize() - held.getCount());
                held.grow(move);
                stack.shrink(move);
                if (stack.isEmpty()) return;
            }
        }
        treasury.add(stack.copy());
    }

    public List<ItemStack> drainTreasury() {
        List<ItemStack> out = new ArrayList<>(treasury);
        treasury.clear();
        return out;
    }

    public int treasuryCount() {
        int n = 0;
        for (ItemStack s : treasury) n += s.getCount();
        return n;
    }

    // ---- persistence ----

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (id != null) tag.putUUID("id", id);
        tag.putString("name", name);
        if (owner != null) tag.putUUID("owner", owner);
        tag.putString("ownerName", ownerName == null ? "" : ownerName);
        tag.putIntArray("values", values);
        tag.putInt("tax", taxPercent);
        ListTag list = new ListTag();
        for (ItemStack s : treasury) list.add(s.save(new CompoundTag()));
        tag.put("treasury", list);
        return tag;
    }

    public static Currency load(CompoundTag tag) {
        Currency c = new Currency(
                tag.hasUUID("id") ? tag.getUUID("id") : null,
                tag.getString("name"),
                tag.hasUUID("owner") ? tag.getUUID("owner") : null,
                tag.getString("ownerName"),
                tag.getIntArray("values"),
                tag.getInt("tax"));
        ListTag list = tag.getList("treasury", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ItemStack s = ItemStack.of(list.getCompound(i));
            if (!s.isEmpty()) c.treasury.add(s);
        }
        return c;
    }
}
