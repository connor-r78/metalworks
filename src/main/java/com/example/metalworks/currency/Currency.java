package com.example.metalworks.currency;

import com.example.metalworks.Metal;
import com.example.metalworks.MetalworksConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.UUID;

/**
 * A currency: a name, an owner, a face value for every (metal, size) coin, optional denomination names, a sales tax.
 *
 * <p>Two currencies are built in and have no owner: the US system (cents) and the British pre-decimal system (pence).
 * A coin's <b>face value</b> comes from its PRIMARY metal and size only (see Coins).
 *
 * <p><b>Worth</b> (what villagers and changers honour, in US cents) = min(face x rate, ideal worth of that
 * denomination). The <b>rate</b> is the currency's average backing (total ideal worth / total face value over all
 * its coins) times a slowly drifting factor. So a currency can be worth less than its metal but never more, and
 * token coins (face above their metal) are simply capped at their metal.
 */
public final class Currency {
    /** The US system: also the baseline every other currency is measured against. */
    public static final UUID STANDARD_ID = new UUID(0L, 1L);
    public static final UUID BRITISH_ID = new UUID(0L, 2L);
    private static final int M = Metal.values().length;
    private static final int S = CoinSize.values().length;
    private static final Currency STANDARD = createStandard();

    public final UUID id;
    public final String name;
    /** null for the built-in currencies and for client-side copies. */
    public final UUID owner;
    public String ownerName;
    /** values[metal][size]: face value of one coin, in this currency's units. */
    public final double[][] values = new double[M][S];
    /** names[metal][size]: optional denomination name ("farthing"); null = generic. */
    public final String[][] names = new String[M][S];
    /** perIngot[metal][size]: coins struck from one ingot. Defaults to CoinSize.perIngot; a currency may override a denomination. */
    public final int[][] perIngot = new int[M][S];
    public int taxPercent;
    /** Floating-rate factor, moved a little each day. */
    public double drift = 1.0;

    public Currency(UUID id, String name, UUID owner, String ownerName, int taxPercent) {
        this.id = id;
        this.name = name;
        this.owner = owner;
        this.ownerName = ownerName;
        this.taxPercent = taxPercent;
        for (int m = 0; m < M; m++) {
            for (int s = 0; s < S; s++) {
                values[m][s] = Metal.values()[m].value * CoinSize.values()[s].fraction();
                perIngot[m][s] = CoinSize.values()[s].perIngot;
            }
        }
    }

    private static void name(Currency c, Metal m, CoinSize s, String label) {
        c.names[m.ordinal()][s.ordinal()] = label;
    }

    private static void set(Currency c, Metal m, double dime, double quarter, double half, double full) {
        double[] row = c.values[m.ordinal()];
        row[CoinSize.DIME.ordinal()] = dime;
        row[CoinSize.QUARTER.ordinal()] = quarter;
        row[CoinSize.HALF.ordinal()] = half;
        row[CoinSize.FULL.ordinal()] = full;
    }

    private static Currency createStandard() {
        Currency c = new Currency(STANDARD_ID, "US", null, "", 0);
        name(c, Metal.COPPER, CoinSize.HALF, "Half Cent");
        name(c, Metal.COPPER, CoinSize.FULL, "Cent");
        name(c, Metal.NICKEL, CoinSize.FULL, "Nickel");
        name(c, Metal.SILVER, CoinSize.DIME, "Dime");
        name(c, Metal.SILVER, CoinSize.QUARTER, "Quarter");
        name(c, Metal.SILVER, CoinSize.HALF, "Half Dollar");
        name(c, Metal.SILVER, CoinSize.FULL, "Dollar");
        name(c, Metal.GOLD, CoinSize.DIME, "Gold Dollar");
        name(c, Metal.GOLD, CoinSize.QUARTER, "Quarter Eagle");
        name(c, Metal.GOLD, CoinSize.HALF, "Half Eagle");
        name(c, Metal.GOLD, CoinSize.FULL, "Eagle");
        return c;
    }

    /**
     * The British pre-decimal system, in pence. A fresh instance each time, because its floating-rate drift is saved
     * per world (see CurrencyData). 4 farthings = 2 halfpennies = 1 penny; 6 pennies = 1 sixpence;
     * 5 sixpences = 2.5 shillings = 1 crown.
     */
    public static Currency createBritish() {
        Currency c = new Currency(BRITISH_ID, "Sterling", null, "", 0);
        set(c, Metal.COPPER, 0.125, 0.25, 0.5, 1);
        set(c, Metal.IRON, 0.25, 0.5, 1, 2);
        set(c, Metal.NICKEL, 1, 3, 6, 12);
        set(c, Metal.MANGANESE, 3, 6, 12, 24);
        set(c, Metal.SILVER, 3, 6, 12, 30);
        set(c, Metal.GOLD, 126, 252, 504, 1260);
        // Metal content, in coins per ingot. Sterling coins are real money, not tokens: silver is proportional to face,
        // so a half crown holds half the silver of a US dollar (50 cents' worth against 100). Gold is the same scale
        // (a two guinea holds as much gold as an eagle, a guinea half, a half guinea a quarter). A five guinea would be
        // 2.5 eagles, which is 1.6 coins per ingot; coins per ingot must be whole, so it is 2 (two eagles' worth).
        int[] silverPerIngot = { 80, 40, 20, 8 };   // threepence, sixpence, shilling, half crown
        int[] goldPerIngot = { 16, 8, 4, 2 };       // half guinea, guinea, two guinea, five guinea
        for (CoinSize size : CoinSize.values()) {
            c.perIngot[Metal.SILVER.ordinal()][size.ordinal()] = silverPerIngot[size.ordinal()];
            c.perIngot[Metal.GOLD.ordinal()][size.ordinal()] = goldPerIngot[size.ordinal()];
        }
        name(c, Metal.COPPER, CoinSize.DIME, "Half Farthing");
        name(c, Metal.COPPER, CoinSize.QUARTER, "Farthing");
        name(c, Metal.COPPER, CoinSize.HALF, "Halfpenny");
        name(c, Metal.COPPER, CoinSize.FULL, "Penny");
        name(c, Metal.SILVER, CoinSize.DIME, "Threepence");
        name(c, Metal.SILVER, CoinSize.QUARTER, "Sixpence");
        name(c, Metal.SILVER, CoinSize.HALF, "Shilling");
        name(c, Metal.SILVER, CoinSize.FULL, "Half Crown");
        name(c, Metal.GOLD, CoinSize.DIME, "Half Guinea");
        name(c, Metal.GOLD, CoinSize.QUARTER, "Guinea");
        name(c, Metal.GOLD, CoinSize.HALF, "Two Guinea");
        name(c, Metal.GOLD, CoinSize.FULL, "Five Guinea");
        return c;
    }

    /** The US system. */
    public static Currency standard() {
        return STANDARD;
    }

    /** True only for the US system (the baseline: rate 1, no drift). */
    public boolean isStandard() {
        return STANDARD_ID.equals(id);
    }

    /** True for the US and British systems: no owner, no tax. */
    public boolean isBuiltIn() {
        return STANDARD_ID.equals(id) || BRITISH_ID.equals(id);
    }

    public double face(int metal, CoinSize size) {
        return values[metal][size.ordinal()];
    }

    public String denomName(int metal, CoinSize size) {
        return names[metal][size.ordinal()];
    }

    /**
     * Legal fineness (parts per thousand of the primary metal) for a coin of this currency and metal; below it the coin is
     * debased. US silver and gold are .900; Sterling silver is sterling (.925) and Sterling gold is crown gold (22 carat,
     * .916). Everything else (and every player currency) uses MetalworksConfig.MIN_PRIMARY_SHARE.
     */
    public static int minFineness(@org.jetbrains.annotations.Nullable UUID currency, int metal) {
        boolean noble = metal == Metal.SILVER.ordinal() || metal == Metal.GOLD.ordinal();
        if (noble && (currency == null || STANDARD_ID.equals(currency))) return 900;
        if (BRITISH_ID.equals(currency)) {
            if (metal == Metal.SILVER.ordinal()) return 925;
            if (metal == Metal.GOLD.ordinal()) return 916;
        }
        return (int) Math.round(MetalworksConfig.MIN_PRIMARY_SHARE * 1000);
    }

    /**
     * The alloy a mint of this currency strikes a coin of this metal from: silver and gold are cut with copper to the legal
     * fineness (crown gold is 11:1, so .917), nickel coinage is 75/25 cupronickel, everything else is pure.
     */
    public int[] standardComposition(int metal) {
        int[] c = new int[M];
        int cu = Metal.COPPER.ordinal();
        if (metal == Metal.NICKEL.ordinal()) {
            c[cu] = 750;
            c[metal] = 250;
        } else if (metal == Metal.SILVER.ordinal() || metal == Metal.GOLD.ordinal()) {
            int fine = BRITISH_ID.equals(id) && metal == Metal.GOLD.ordinal() ? 917 : minFineness(id, metal);
            c[metal] = Math.min(1000, fine);
            c[cu] = 1000 - c[metal];
        } else {
            c[metal] = 1000;
        }
        return c;
    }

    /** Coins struck from one ingot of this metal in this currency. */
    public int perIngot(int metal, CoinSize size) {
        return perIngot[metal][size.ordinal()];
    }

    /** Same, for a coin of this composition (debased coins with no primary metal use the size default). */
    public int perIngotFor(int[] composition, CoinSize size) {
        int m = Coins.primaryOf(composition, id);
        return m < 0 ? size.perIngot : perIngot(m, size);
    }

    /** Standard cents of metal in one pure coin of this denomination in THIS currency (an ingot = 4 full Standard coins). */
    public double metalWorth(int metal, CoinSize size) {
        return Metal.values()[metal].value * 4.0 / perIngot(metal, size);
    }

    /** Ideal worth (US cents) of a pure coin of this metal and size. */
    public static double ideal(int metal, CoinSize size) {
        return STANDARD.values[metal][size.ordinal()];
    }

    /** US cents per unit of this currency before drift: total ideal worth / total face value over all its coins. */
    public double backing() {
        double ideal = 0, face = 0;
        for (int m = 0; m < M; m++) {
            for (int s = 0; s < S; s++) {
                double f = values[m][s];
                if (f > 0) {
                    ideal += metalWorth(m, CoinSize.values()[s]);
                    face += f;
                }
            }
        }
        return face <= 0 ? 1.0 : ideal / face;
    }

    public double rate() {
        return isStandard() ? 1.0 : backing() * drift;
    }

    /** What villagers and the changer honor for one coin of this denomination, in US cents. */
    public double worth(int metal, CoinSize size) {
        double f = values[metal][size.ordinal()];
        if (f <= 0) return 0;
        return Math.min(f * rate(), metalWorth(metal, size) * MetalworksConfig.MAX_PREMIUM);
    }

    // ---- persistence ----

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("name", name);
        if (owner != null) tag.putUUID("owner", owner);
        tag.putString("ownerName", ownerName == null ? "" : ownerName);
        tag.putInt("tax", taxPercent);
        tag.putDouble("drift", drift);
        ListTag vals = new ListTag();
        ListTag nms = new ListTag();
        for (int m = 0; m < M; m++) {
            for (int s = 0; s < S; s++) {
                vals.add(DoubleTag.valueOf(values[m][s]));
                nms.add(StringTag.valueOf(names[m][s] == null ? "" : names[m][s]));
            }
        }
        tag.put("values", vals);
        tag.put("names", nms);
        return tag;
    }

    public static Currency load(CompoundTag tag) {
        Currency c = new Currency(tag.getUUID("id"), tag.getString("name"),
                tag.hasUUID("owner") ? tag.getUUID("owner") : null,
                tag.getString("ownerName"), tag.getInt("tax"));
        if (tag.contains("drift", Tag.TAG_ANY_NUMERIC)) c.drift = tag.getDouble("drift");
        ListTag vals = tag.getList("values", Tag.TAG_DOUBLE);
        ListTag nms = tag.getList("names", Tag.TAG_STRING);
        for (int m = 0; m < M; m++) {
            for (int s = 0; s < S; s++) {
                int i = m * S + s;
                if (i < vals.size() && vals.getDouble(i) > 0) c.values[m][s] = vals.getDouble(i);
                if (i < nms.size()) {
                    String n = nms.getString(i);
                    c.names[m][s] = n.isEmpty() ? null : n;
                }
            }
        }
        return c;
    }

    public static int metals() {
        return M;
    }

    public static int sizes() {
        return S;
    }
}