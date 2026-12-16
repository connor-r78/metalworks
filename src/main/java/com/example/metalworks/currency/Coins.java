package com.example.metalworks.currency;

import com.example.metalworks.Alloys;
import com.example.metalworks.Metal;
import com.example.metalworks.MetalworksConfig;
import com.example.metalworks.ModItems;
import com.example.metalworks.item.CoinItem;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Everything about a coin stack. NBT: Composition (see Alloys), Currency (UUID, always set), Size (CoinSize ordinal),
 * Primary (ordinal of the dominant metal, or -1 if it is too debased to be money).
 *
 * <p>A "template" is a coin stack WITHOUT Composition: only Currency + Size + Primary. It is what trade prices use,
 * and because the trade system matches NBT as a subset, a template is satisfied by ANY coin of that currency, size and
 * primary metal, whatever its exact purity. (So players naturally pay with their most debased coins: Gresham's law.)
 */
public final class Coins {
    private Coins() {}

    public static final String TAG_CURRENCY = "Currency";
    public static final String TAG_SIZE = "Size";
    public static final String TAG_PRIMARY = "Primary";

    public static boolean isCoin(ItemStack stack) {
        return stack.getItem() instanceof CoinItem;
    }

    /** The coin's currency; coins with no tag (old saves, creative) count as Standard. */
    public static UUID currencyId(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.hasUUID(TAG_CURRENCY) ? t.getUUID(TAG_CURRENCY) : Currency.STANDARD_ID;
    }

    public static CoinSize size(ItemStack stack) {
        CompoundTag t = stack.getTag();
        if (t != null && t.contains(TAG_SIZE, Tag.TAG_ANY_NUMERIC)) return CoinSize.byOrdinal(t.getInt(TAG_SIZE));
        return CoinSize.FULL;
    }

    /** Which metal this composition counts as in the default (player-currency) standard, else -1 (not money). */
    public static int primaryOf(int[] composition) {
        return primaryOf(composition, null);
    }

    /**
     * Which metal a coin of this composition counts as in this currency, else -1 (debased, not money). A coin must meet
     * the currency's legal fineness for its metal (see Currency.minFineness); a 75/25 copper-nickel alloy (+-1%)
     * counts as nickel coinage in every currency.
     */
    public static int primaryOf(int[] composition, @Nullable UUID currency) {
        int cu = Metal.COPPER.ordinal(), ni = Metal.NICKEL.ordinal();
        if (Math.abs(composition[cu] - 750) <= 10 && Math.abs(composition[ni] - 250) <= 10) return ni;
        for (int i = 0; i < composition.length; i++) {
            if (composition[i] >= Currency.minFineness(currency, i)) return i;
        }
        return -1;
    }

    public static int primary(ItemStack stack) {
        CompoundTag t = stack.getTag();
        if (t != null && t.contains(TAG_PRIMARY, Tag.TAG_ANY_NUMERIC)) return t.getInt(TAG_PRIMARY);
        int[] c = Alloys.composition(stack);
        return c == null ? -1 : primaryOf(c, currencyId(stack));
    }

    public static ItemStack create(int[] composition, @Nullable UUID currency, CoinSize size, int count) {
        ItemStack stack = new ItemStack(ModItems.COIN.get(), count);
        Alloys.setComposition(stack, composition);
        CompoundTag tag = stack.getOrCreateTag();
        tag.putUUID(TAG_CURRENCY, currency == null ? Currency.STANDARD_ID : currency);
        tag.putInt(TAG_SIZE, size.ordinal());
        tag.putInt(TAG_PRIMARY, primaryOf(composition, currency == null ? Currency.STANDARD_ID : currency));
        return stack;
    }

    /** A price/requirement stack: matches any coin of this currency, size and primary metal. */
    public static ItemStack template(UUID currency, int metal, CoinSize size, int count) {
        ItemStack stack = new ItemStack(ModItems.COIN.get(), count);
        CompoundTag tag = stack.getOrCreateTag();
        tag.putUUID(TAG_CURRENCY, currency);
        tag.putInt(TAG_SIZE, size.ordinal());
        tag.putInt(TAG_PRIMARY, metal);
        return stack;
    }

    /** Server-side: the coin's currency, or null if the currency no longer exists. */
    @Nullable
    public static Currency resolve(ItemStack stack, MinecraftServer server) {
        return CurrencyData.get(server).get(currencyId(stack));
    }

    /** Client-side: from the synced cache (null until the server has sent it). */
    @Nullable
    public static Currency resolveClient(ItemStack stack) {
        return CurrencyCache.get(currencyId(stack));
    }

    /** Face value of ONE coin in its currency's own units (0 if it is too debased to be money). */
    public static double faceValue(ItemStack stack, Currency currency) {
        int m = primary(stack);
        return m < 0 ? 0 : currency.face(m, size(stack));
    }

    /** What villagers and changers honour for ONE coin, in Standard cents. */
    public static double worth(ItemStack stack, Currency currency) {
        int m = primary(stack);
        return m < 0 ? 0 : currency.worth(m, size(stack));
    }

    /** The metal actually inside ONE coin, valued at Standard prices (an ingot is 4 full Standard coins). */
    public static double intrinsic(ItemStack stack) {
        return intrinsic(stack, null);
    }

    /** As above, using the currency's own coins-per-ingot where it overrides the size default. */
    public static double intrinsic(ItemStack stack, @Nullable Currency currency) {
        CoinSize size = size(stack);
        int[] c = Alloys.composition(stack);
        if (c == null) {
            int m = primary(stack);
            return m < 0 ? 0 : (currency == null ? Currency.ideal(m, size) : currency.metalWorth(m, size));
        }
        double ingotValue = 0;
        for (int i = 0; i < c.length; i++) ingotValue += c[i] / 1000.0 * 4.0 * Metal.values()[i].value;
        return ingotValue / (currency == null ? size.perIngot : currency.perIngotFor(c, size));
    }

    /** Gresham ordering key: metal content per honoured cent. Lower = worse money = spent first. */
    public static double metalPerWorth(ItemStack stack, Currency currency) {
        double w = worth(stack, currency);
        return w <= 0 ? Double.MAX_VALUE : intrinsic(stack, currency) / w;
    }

    public static String format(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "");
            if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    public static Component displayName(ItemStack stack) {
        return displayName(stack, resolveClient(stack));
    }

    public static Component displayName(ItemStack stack, @Nullable Currency currency) {
        int m = primary(stack);
        CoinSize size = size(stack);
        if (m < 0) {
            return Component.literal(Alloys.composition(stack) == null ? "Coin" : "Debased " + size.displayName);
        }
        String custom = currency == null ? null : currency.denomName(m, size);
        if (custom != null) return Component.literal(custom);
        return Component.literal(Metal.values()[m].displayName + " " + size.displayName);
    }

    /** Tooltip lines: currency + issuer, composition, value. Client-side. */
    public static void appendTooltip(ItemStack stack, List<Component> tooltip, TooltipFlag flag) {
        Currency cur = resolveClient(stack);
        UUID id = currencyId(stack);
        if (!Currency.STANDARD_ID.equals(id)) {
            if (cur != null) {
                tooltip.add(Component.literal(cur.name).withStyle(ChatFormatting.GOLD));
                if (cur.ownerName != null && !cur.ownerName.isEmpty()) {
                    tooltip.add(Component.literal("Issued by " + cur.ownerName).withStyle(ChatFormatting.GRAY));
                }
            } else {
                tooltip.add(Component.literal("Unknown currency").withStyle(ChatFormatting.RED));
            }
        }
        int[] c = Alloys.composition(stack);
        if (c == null) {
            tooltip.add(Component.literal("Any purity accepted").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.addAll(Alloys.loreLines(c));
        int m = primary(stack);
        if (m < 0) {
            int best = 0;
            for (int i = 1; i < c.length; i++) if (c[i] > c[best]) best = i;
            tooltip.add(Component.literal("Too debased to be money (needs "
                    + Math.round(Currency.minFineness(id, best) / 10.0) + "% " + Metal.values()[best].displayName
                    + ", or 75/25 cupronickel)").withStyle(ChatFormatting.RED));
        } else if (cur != null) {
            tooltip.add(Component.literal("Value: " + format(faceValue(stack, cur))).withStyle(ChatFormatting.GOLD));
            if (flag.isAdvanced()) {
                tooltip.add(Component.literal("Worth " + format(worth(stack, cur) / MetalworksConfig.EMERALD_UNITS)
                        + " emeralds, holds " + format(intrinsic(stack, cur) / MetalworksConfig.EMERALD_UNITS) + " in metal")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }
}