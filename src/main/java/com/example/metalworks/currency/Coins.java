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
 * Everything about a coin stack. NBT: Composition (int list, see Alloys), Currency (UUID, absent = Standard),
 * Size (CoinSize ordinal, absent = FULL).
 */
public final class Coins {
    private Coins() {}

    public static final String TAG_CURRENCY = "Currency";
    public static final String TAG_SIZE = "Size";

    public static boolean isCoin(ItemStack stack) {
        return stack.getItem() instanceof CoinItem;
    }

    @Nullable
    public static UUID currencyId(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.hasUUID(TAG_CURRENCY) ? t.getUUID(TAG_CURRENCY) : null;
    }

    public static CoinSize size(ItemStack stack) {
        CompoundTag t = stack.getTag();
        if (t != null && t.contains(TAG_SIZE, Tag.TAG_ANY_NUMERIC)) return CoinSize.byOrdinal(t.getInt(TAG_SIZE));
        return CoinSize.FULL;
    }

    public static ItemStack create(int[] composition, @Nullable UUID currency, CoinSize size, int count) {
        ItemStack stack = new ItemStack(ModItems.COIN.get(), count);
        Alloys.setComposition(stack, composition);
        CompoundTag tag = stack.getOrCreateTag();
        if (currency != null) tag.putUUID(TAG_CURRENCY, currency);
        tag.putInt(TAG_SIZE, size.ordinal());
        return stack;
    }

    /** Server-side: the coin's currency, or null if it was issued by a currency that no longer exists. */
    @Nullable
    public static Currency resolve(ItemStack stack, MinecraftServer server) {
        UUID id = currencyId(stack);
        return id == null ? Currency.standard() : CurrencyData.get(server).get(id);
    }

    /** Client-side: the coin's currency from the synced cache (null until the server has sent it). */
    @Nullable
    public static Currency resolveClient(ItemStack stack) {
        return CurrencyCache.get(currencyId(stack));
    }

    /** Face value of ONE coin in its own currency's units. */
    public static double faceValue(ItemStack stack, Currency currency) {
        int[] c = Alloys.composition(stack);
        return c == null ? 0 : currency.unitValue(c) * size(stack).fraction();
    }

    /**
     * Worth of ONE coin in Standard units: face value x the currency's exchange rate, but never more than the
     * coin's metal content (see {@link MetalworksConfig#MAX_PREMIUM}). Used by villagers and the money changer.
     */
    public static double standardUnits(ItemStack stack, Currency currency) {
        int[] c = Alloys.composition(stack);
        if (c == null) return 0;
        double fromFace = faceValue(stack, currency) * currency.rate();
        double metalContent = Currency.standard().unitValue(c) * size(stack).fraction();
        return Math.min(fromFace, metalContent * MetalworksConfig.MAX_PREMIUM);
    }

    /** 3 -> "3", 3.5 -> "3.5", 0.1 -> "0.1", 12.345 -> "12.35". */
    public static String format(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "");
            if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    public static Component displayName(ItemStack stack) {
        int[] c = Alloys.composition(stack);
        if (c == null) return Component.translatable("item.metalworks.coin");
        int pure = Alloys.pureIndex(c);
        String metal = pure >= 0 ? Metal.values()[pure].displayName : "Alloy";
        return Component.literal(metal + " " + size(stack).displayName);
    }

    /** Tooltip lines: currency + issuer, composition, value. Client-side. */
    public static void appendTooltip(ItemStack stack, List<Component> tooltip, TooltipFlag flag) {
        int[] c = Alloys.composition(stack);
        if (c == null) return;
        UUID id = currencyId(stack);
        Currency cur = resolveClient(stack);
        if (id != null) {
            if (cur != null) {
                tooltip.add(Component.literal(cur.name).withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.literal("Issued by " + cur.ownerName).withStyle(ChatFormatting.GRAY));
            } else {
                tooltip.add(Component.literal("Unknown currency").withStyle(ChatFormatting.RED));
            }
        }
        tooltip.addAll(Alloys.loreLines(c));
        if (cur != null) {
            tooltip.add(Component.literal("Value: " + format(faceValue(stack, cur))).withStyle(ChatFormatting.GOLD));
            if (flag.isAdvanced()) {
                double emeralds = standardUnits(stack, cur) / MetalworksConfig.EMERALD_UNITS;
                tooltip.add(Component.literal("Worth " + format(emeralds) + " emeralds")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }
}
