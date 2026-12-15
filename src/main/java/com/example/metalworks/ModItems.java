package com.example.metalworks;

import com.example.metalworks.item.AlloyIngotItem;
import com.example.metalworks.item.CoinDieItem;
import com.example.metalworks.item.CoinItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    private ModItems() {}

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, Metalworks.MOD_ID);

    public static final RegistryObject<Item> RAW_NICKEL = ITEMS.register("raw_nickel",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> RAW_MANGANESE = ITEMS.register("raw_manganese",
            () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> NICKEL_INGOT = ITEMS.register("nickel_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> MANGANESE_INGOT = ITEMS.register("manganese_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SILVER_INGOT = ITEMS.register("silver_ingot",
            () -> new Item(new Item.Properties()));
    /** Smelting ore drops these, not whole ingots: 9 nuggets make an ingot. */
    public static final RegistryObject<Item> SILVER_NUGGET = ITEMS.register("silver_nugget",
            () -> new Item(new Item.Properties()));

    /** Any mixed-metal ingot; composition stored in NBT. */
    public static final RegistryObject<Item> ALLOY_INGOT = ITEMS.register("alloy_ingot",
            () -> new AlloyIngotItem(new Item.Properties()));

    /** Every coin: metal/alloy, size and currency all live in NBT. */
    public static final RegistryObject<Item> COIN = ITEMS.register("coin",
            () -> new CoinItem(new Item.Properties()));

    /** A blank die. Engrave it (command or crafting) to get a {@link #COIN_DIE}. */
    public static final RegistryObject<Item> MINTING_DIE = ITEMS.register("minting_die",
            () -> new Item(new Item.Properties().stacksTo(16)));

    /** An engraved die with durability: strikes one coin size for one currency. */
    public static final RegistryObject<Item> COIN_DIE = ITEMS.register("coin_die",
            () -> new CoinDieItem(new Item.Properties().durability(MetalworksConfig.DIE_DURABILITY)));
}
