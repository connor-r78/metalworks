package com.example.metalworks;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Alloy maths. A composition is an int[] of parts-per-thousand per {@link Metal}. */
public final class Alloys {
    private Alloys() {}

    private static final int N = Metal.values().length;
    public static final String NBT_COMPOSITION = "Composition";

    /** Composition of an alloy ingot, coin, or pure metal ingot; null for anything else. */
    public static int[] composition(ItemStack stack) {
        if (stack.is(ModItems.ALLOY_INGOT.get()) || stack.is(ModItems.COIN.get())) {
            CompoundTag tag = stack.getTag();
            if (tag == null || !tag.contains(NBT_COMPOSITION, Tag.TAG_LIST)) return null;
            ListTag list = tag.getList(NBT_COMPOSITION, Tag.TAG_INT);
            if (list.size() != N) return null;
            int[] c = new int[N];
            for (int i = 0; i < N; i++) c[i] = list.getInt(i);
            return c;
        }
        Metal m = Metal.ofIngot(stack.getItem());
        if (m == null) return null;
        int[] c = new int[N];
        c[m.ordinal()] = 1000;
        return c;
    }

    /** Like {@link #composition} but only for things that can be minted (ingots, not coins). */
    public static int[] ingotComposition(ItemStack stack) {
        return stack.is(ModItems.COIN.get()) ? null : composition(stack);
    }

    /** Composition of 100% of one metal. */
    public static int[] pure(Metal m) {
        int[] c = new int[N];
        c[m.ordinal()] = 1000;
        return c;
    }

    /**
     * What a furnace input melts down to: ores/raws and pure ingots give their metal, alloy ingots give their
     * own composition. Null if the item isn't a metal source.
     */
    public static int[] smeltComposition(ItemStack stack) {
        if (stack.is(ModItems.ALLOY_INGOT.get())) return composition(stack);
        Metal m = Metal.ofSmeltable(stack.getItem());
        return m == null ? null : pure(m);
    }

    public static void setComposition(ItemStack stack, int[] c) {
        ListTag list = new ListTag();
        for (int v : c) list.add(IntTag.valueOf(v));
        stack.getOrCreateTag().put(NBT_COMPOSITION, list);
    }

    public static int pureIndex(int[] c) {
        for (int i = 0; i < c.length; i++) if (c[i] >= 1000) return i;
        return -1;
    }

    /** An ingot stack for this composition: a plain metal ingot if pure, otherwise an alloy ingot. */
    public static ItemStack ingot(int[] c, int count) {
        int pure = pureIndex(c);
        if (pure >= 0) return new ItemStack(Metal.values()[pure].ingot(), count);
        ItemStack s = new ItemStack(ModItems.ALLOY_INGOT.get(), count);
        setComposition(s, c);
        return s;
    }

    /**
     * Mixes two stacks of ingots into one stack. Each ingot counts equally, so
     * 1 silver + 1 copper gives two ingots of 50% silver / 50% copper.
     * Returns null if either stack isn't an ingot.
     */
    public static ItemStack merge(ItemStack a, ItemStack b) {
        int[] ca = ingotComposition(a), cb = ingotComposition(b);
        if (ca == null || cb == null) return null;
        int total = a.getCount() + b.getCount();
        long[] sum = new long[N];
        for (int i = 0; i < N; i++) sum[i] = (long) ca[i] * a.getCount() + (long) cb[i] * b.getCount();

        // largest-remainder rounding so the result always sums to exactly 1000
        int[] out = new int[N];
        long[] rem = new long[N];
        int assigned = 0;
        for (int i = 0; i < N; i++) {
            out[i] = (int) (sum[i] / total);
            rem[i] = sum[i] % total;
            assigned += out[i];
        }
        for (int left = 1000 - assigned; left > 0; left--) {
            int best = 0;
            for (int i = 1; i < N; i++) if (rem[i] > rem[best]) best = i;
            out[best]++;
            rem[best] = -1;
        }
        return ingot(out, total);
    }

    /** Average colour of the metals, used to tint the grey alloy texture. */
    public static int tint(int[] c) {
        double r = 0, g = 0, b = 0;
        for (int i = 0; i < N; i++) {
            int col = Metal.values()[i].color;
            double w = c[i] / 1000.0;
            r += w * ((col >> 16) & 0xFF);
            g += w * ((col >> 8) & 0xFF);
            b += w * (col & 0xFF);
        }
        return ((int) Math.round(r) << 16) | ((int) Math.round(g) << 8) | (int) Math.round(b);
    }

    private static String percent(int permille) {
        String s = String.format("%.1f", permille / 10.0);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    /** Lore lines, largest share first, each in its metal's colour. */
    public static List<Component> loreLines(int[] c) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < N; i++) if (c[i] > 0) order.add(i);
        order.sort((x, y) -> c[y] - c[x]);
        List<Component> lines = new ArrayList<>();
        for (int i : order) {
            Metal m = Metal.values()[i];
            lines.add(Component.literal(m.displayName + ": " + percent(c[i]) + "%")
                    .withStyle(s -> s.withColor(m.color).withItalic(false)));
        }
        return lines;
    }

    public static Component name(int[] c, boolean coin) {
        int pure = pureIndex(c);
        String base = coin ? "Coin" : "Alloy Ingot";
        if (pure >= 0 && coin) return Component.literal(Metal.values()[pure].displayName + " Coin");
        return Component.literal(coin ? "Alloy Coin" : base);
    }
}
