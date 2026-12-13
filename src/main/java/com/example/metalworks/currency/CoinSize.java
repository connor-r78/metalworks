package com.example.metalworks.currency;

import java.util.Locale;

/**
 * The four coin sizes (they match the dime/quarter/half/full sprites).
 * An ingot is worth the same whichever size it is struck into:
 * perIngot * (hundredths / 100) = 4 full coins for every size.
 */
public enum CoinSize {
    DIME("Dime", 10, 40, 6),
    QUARTER("Quarter", 25, 16, 3),
    HALF("Half", 50, 8, 2),
    FULL("Coin", 100, 4, 1);

    public final String displayName;
    /** Face value as a percentage of a FULL coin of the same metal. */
    public final int hundredths;
    /** Coins produced by pressing one ingot. */
    public final int perIngot;
    /** Die durability used by one press (small coins mean many more strikes). */
    public final int dieWear;

    CoinSize(String displayName, int hundredths, int perIngot, int dieWear) {
        this.displayName = displayName;
        this.hundredths = hundredths;
        this.perIngot = perIngot;
        this.dieWear = dieWear;
    }

    public double fraction() {
        return hundredths / 100.0;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static CoinSize byOrdinal(int i) {
        CoinSize[] v = values();
        return i >= 0 && i < v.length ? v[i] : FULL;
    }

    /** Accepts dime / quarter / half / full (also "coin" or "dollar" for the biggest). */
    public static CoinSize parse(String s) {
        String k = s.toLowerCase(Locale.ROOT);
        for (CoinSize c : values()) {
            if (c.id().equals(k) || c.displayName.toLowerCase(Locale.ROOT).equals(k)) return c;
        }
        if (k.equals("dollar")) return FULL;
        return null;
    }
}
