package com.example.metalworks;

/** All the balance knobs in one place. */
public final class MetalworksConfig {
    private MetalworksConfig() {}

    // ---- metals & smelting ----

    /** Chance (0..1) that smelting a silver-bearing ore also produces a (pure) silver ingot. */
    public static final float SILVER_BYPRODUCT_CHANCE = 0.12f;

    /** Base value of each metal in the built-in Standard currency (one FULL coin of that pure metal). */
    public static final int IRON_VALUE = 2, COPPER_VALUE = 1, GOLD_VALUE = 64,
            NICKEL_VALUE = 4, MANGANESE_VALUE = 6, SILVER_VALUE = 16;

    // ---- dies ----

    /** Durability of an engraved coin die. Each press uses CoinSize.dieWear points. */
    public static final int DIE_DURABILITY = 512;

    // ---- economy ----

    /** What one emerald is worth, in "units" (1 unit = one FULL pure copper coin in the Standard currency). */
    public static final int EMERALD_UNITS = 128;

    /**
     * Villagers and the money changer never value a coin above (its metal content at Standard values) x this.
     * 1.0 = a currency can be worth LESS than its metal, never more. Without a cap, an owner could set copper
     * to 100 and turn one copper ingot into several emeralds.
     */
    public static final double MAX_PREMIUM = 1.0;

    /** Spread the money changer keeps when buying or selling coins for emeralds (0.06 = 6%). */
    public static final double CHANGER_FEE = 0.06;

    /** Whether the money changer will also make change (resize) for custom-currency coins. */
    public static final boolean CHANGER_RESIZES_CUSTOM_COINS = true;

    /** Sales tax a new currency starts with, and the most an owner may set (percent, charged on top of the price). */
    public static final int DEFAULT_TAX_PERCENT = 5, MAX_TAX_PERCENT = 25;

    /** How many currencies one player may found. */
    public static final int MAX_CURRENCIES_PER_PLAYER = 3;

    /** Highest value a player may give a single metal in their currency. */
    public static final int MAX_METAL_VALUE = 100_000;
}
