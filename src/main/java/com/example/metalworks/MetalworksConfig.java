package com.example.metalworks;

/** All the balance knobs in one place. */
public final class MetalworksConfig {
    private MetalworksConfig() {}

    // ---- metals & smelting ----

    /** Chance (0..1) that smelting a silver-bearing ore also drops silver nuggets. */
    public static final float SILVER_BYPRODUCT_CHANCE = 0.30f;
    public static final int SILVER_NUGGETS_MIN = 1, SILVER_NUGGETS_MAX = 3;

    /**
     * Value of a FULL coin of each pure metal in the Standard (US) currency, in cents.
     * This is also the "ideal" worth every other currency is capped by. One ingot = 4 full coins.
     */
    public static final double IRON_VALUE = 2, COPPER_VALUE = 1, GOLD_VALUE = 1000,
            NICKEL_VALUE = 5, MANGANESE_VALUE = 25, SILVER_VALUE = 100;

    // ---- coins ----

    /** Durability of an engraved coin die. Each press uses CoinSize.dieWear points. */
    public static final int DIE_DURABILITY = 512;

    /**
     * Default fineness: a coin's primary metal must make up at least this share of it to count as money (the built-in
     * currencies set their own, see Currency.minFineness). Below it the coin is
     * "debased" and worthless as currency (it can still be melted). 0.80 caps how far a mint can water down coins.
     */
    public static final double MIN_PRIMARY_SHARE = 0.80;

    // ---- economy ----

    /** One emerald, in cents. Only the Money Changer deals in emeralds. (1 emerald = 1 silver ingot.) */
    public static final int EMERALD_UNITS = 400;

    /** The Money Changer's cut on every currency transaction (0.05 = 5%). */
    public static final double CHANGER_FEE = 0.05;

    /**
     * The Money Changer's cut when it swaps coins of ONE currency up or down (10 dollars for
     * an eagle, 1 eagle for 10 dollars). 0 = exact change; the 5% above still applies when converting between currencies or to emeralds.
     */
    public static final double CHANGER_SAME_CURRENCY_FEE = 0.0;

    /**
     * Built-in currencies only: the Money Changer swaps named denominations of DIFFERENT metals at exact face value
     * (1 silver dollar = 1 gold dollar, 10 cents = 1 dime, 5 cents = 1 nickel, 21 sixpence = 1 half guinea ...).
     * Set false to keep change within one metal.
     */
    public static final boolean CHANGER_CROSS_METAL = true;

    /**
     * A cross-metal swap is only offered if both sides fit in this many coins (at most 64, one slot).
     * Lower it (say 25) to hide silly offers such as 1 sixpence -> 48 half farthings.
     */
    public static final int CHANGER_CROSS_METAL_MAX_COUNT = 64;

    /**
     * Villagers and changers never value a coin above (its ideal Standard worth) x this.
     * 1.0 = a currency can be worth LESS than its metal, never more, so nobody can print value.
     */
    public static final double MAX_PREMIUM = 1.0;

    /** Currencies float against each other: each day a currency's rate wobbles by up to this much, within +-DRIFT_MAX. */
    public static final double DRIFT_STEP = 0.015, DRIFT_MAX = 0.20;

    /** Sales tax a new currency starts with, and the most an owner may set (percent, added on top of prices). */
    public static final int DEFAULT_TAX_PERCENT = 5, MAX_TAX_PERCENT = 25;

    public static final int MAX_CURRENCIES_PER_PLAYER = 3;
    public static final double MAX_COIN_VALUE = 10_000_000;

    /** How many offers the Money Changer lists at once. */
    public static final int CHANGER_MAX_OFFERS = 14;

    /** How many same-currency change offers (up and down) the Money Changer adds on top of those. */
    public static final int CHANGER_MAX_EXCHANGE_OFFERS = 16;

    // ---- which currency a villager uses ----

    /**
     * Villager biome types whose villagers use the British system by default; every other type (and any modded type)
     * uses the US system. Valid names: plains, desert, savanna, snow, taiga, jungle, swamp.
     */
    public static final java.util.Set<String> BRITISH_VILLAGER_TYPES = java.util.Set.of("plains", "taiga", "snow", "swamp");

    // ---- villager gossip ----

    /** Every this many ticks, some villagers hand coins to a neighbour (within GOSSIP_RADIUS blocks). */
    public static final int GOSSIP_INTERVAL_TICKS = 200;
    public static final double GOSSIP_RADIUS = 6.0, GOSSIP_CHANCE = 0.35;
    public static final int GOSSIP_VILLAGERS_PER_RUN = 24;

    // ---- coins on the ground ----

    /** Every this many ticks, villagers look for coins lying within PICKUP_RADIUS blocks and put them in their purse. */
    public static final int PICKUP_INTERVAL_TICKS = 10;
    public static final double PICKUP_RADIUS = 3;
}