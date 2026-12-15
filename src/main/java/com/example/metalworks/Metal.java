package com.example.metalworks;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** The metals that can appear in an alloy. Declaration order = index in the composition list. */
public enum Metal {
    IRON("Iron", 0xECECEC, MetalworksConfig.IRON_VALUE, () -> Items.IRON_INGOT),
    COPPER("Copper", 0xE88A68, MetalworksConfig.COPPER_VALUE, () -> Items.COPPER_INGOT),
    GOLD("Gold", 0xFFEC50, MetalworksConfig.GOLD_VALUE, () -> Items.GOLD_INGOT),
    NICKEL("Nickel", 0xD6DED0, MetalworksConfig.NICKEL_VALUE, () -> ModItems.NICKEL_INGOT.get()),
    MANGANESE("Manganese", 0xC87AAA, MetalworksConfig.MANGANESE_VALUE, () -> ModItems.MANGANESE_INGOT.get()),
    SILVER("Silver", 0xE8F0FA, MetalworksConfig.SILVER_VALUE, () -> ModItems.SILVER_INGOT.get());

    public final String displayName;
    /** RGB used to tint alloy ingots/coins and colour the lore. */
    public final int color;
    public final double value;
    private final Supplier<Item> ingot;

    Metal(String displayName, int color, double value, Supplier<Item> ingot) {
        this.displayName = displayName;
        this.color = color;
        this.value = value;
        this.ingot = ingot;
    }

    public Item ingot() {
        return ingot.get();
    }

    public static Metal ofIngot(Item item) {
        for (Metal m : values()) {
            if (m.ingot() == item) return m;
        }
        return null;
    }

    private static Map<Item, Metal> ores;
    private static Map<Item, Metal> smeltables;

    /** Which metal smelting this ore/raw item produces, or null. Does not include pure ingots. */
    public static Metal ofOre(Item item) {
        ensureMaps();
        return ores.get(item);
    }

    /**
     * Metal produced by putting this item in a furnace input: ores, raws, <b>and pure ingots</b>.
     * Pure ingots can be remelted into the output (or alloyed with whatever is already there).
     */
    public static Metal ofSmeltable(Item item) {
        ensureMaps();
        return smeltables.get(item);
    }

    private static void ensureMaps() {
        if (ores != null) return;
        Map<Item, Metal> o = new HashMap<>();
        o.put(Items.IRON_ORE, IRON); o.put(Items.DEEPSLATE_IRON_ORE, IRON); o.put(Items.RAW_IRON, IRON);
        o.put(Items.COPPER_ORE, COPPER); o.put(Items.DEEPSLATE_COPPER_ORE, COPPER); o.put(Items.RAW_COPPER, COPPER);
        o.put(Items.GOLD_ORE, GOLD); o.put(Items.DEEPSLATE_GOLD_ORE, GOLD); o.put(Items.RAW_GOLD, GOLD);
        o.put(ModBlocks.NICKEL_ORE.get().asItem(), NICKEL);
        o.put(ModBlocks.DEEPSLATE_NICKEL_ORE.get().asItem(), NICKEL);
        o.put(ModItems.RAW_NICKEL.get(), NICKEL);
        o.put(ModBlocks.MANGANESE_ORE.get().asItem(), MANGANESE);
        o.put(ModBlocks.DEEPSLATE_MANGANESE_ORE.get().asItem(), MANGANESE);
        o.put(ModItems.RAW_MANGANESE.get(), MANGANESE);
        ores = o;

        Map<Item, Metal> s = new HashMap<>(o);
        for (Metal m : values()) {
            s.put(m.ingot(), m);
        }
        smeltables = s;
    }
}
