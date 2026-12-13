package com.example.metalworks.villager;

import com.example.metalworks.Alloys;
import com.example.metalworks.MetalworksConfig;
import com.example.metalworks.ModVillagers;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyData;
import com.example.metalworks.item.CoinItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Lets coins pay for villager trades.
 *
 * <p>When a player right-clicks a villager while holding a coin, we temporarily append offers priced in <i>that</i>
 * coin (same currency, composition and size) next to the villager's normal ones, and remove them again when the trade
 * window closes. They are marked with a price multiplier of exactly 0 and a coin cost, which no vanilla offer has.
 *
 * <ul>
 *   <li><b>Ordinary villagers:</b> every offer that costs emeralds gets a coin copy. Its price is the emerald price
 *       converted at {@link MetalworksConfig#EMERALD_UNITS} per emerald, converted into the coin's currency, plus the
 *       currency's sales tax. Stock is shared with the original offer, and the tax is paid to the currency's owner.</li>
 *   <li><b>Money changers:</b> make change between neighbouring sizes and buy coins for emeralds.</li>
 * </ul>
 */
public final class TradeInjector {
    private TradeInjector() {}

    private static final int MAX_USES = 1_000_000;

    private static final Map<MerchantOffer, MerchantOffer> INJECTED_TO_ORIGINAL =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<MerchantOffer, MerchantOffer> ORIGINAL_TO_INJECTED =
            Collections.synchronizedMap(new WeakHashMap<>());

    public static boolean isInjected(MerchantOffer offer) {
        return offer.getPriceMultiplier() == 0.0f && offer.getCostA().getItem() instanceof CoinItem;
    }

    public static void strip(MerchantOffers offers) {
        offers.removeIf(TradeInjector::isInjected);
    }

    // ------------------------------------------------------------------ building the offers

    public static void inject(AbstractVillager villager, ServerPlayer player, ItemStack held) {
        MinecraftServer server = player.getServer();
        if (server == null) return;

        MerchantOffers offers = villager.getOffers();
        strip(offers);

        Currency currency = Coins.resolve(held, server);
        int[] composition = Alloys.composition(held);
        if (currency == null || composition == null) return;
        double perCoin = Coins.standardUnits(held, currency);        // Standard units in ONE coin
        if (perCoin <= 0) return;

        List<MerchantOffer> added = new ArrayList<>();
        boolean changer = villager instanceof Villager v
                && v.getVillagerData().getProfession() == ModVillagers.MONEY_CHANGER.get();
        if (changer) {
            addChangerOffers(added, held, currency, composition, perCoin);
        } else {
            addPurchaseOffers(added, offers, held, currency, perCoin);
        }
        offers.addAll(added);
    }

    private static ItemStack coinsLike(ItemStack held, int count) {
        ItemStack c = held.copy();
        c.setCount(count);
        return c;
    }

    private static void addPurchaseOffers(List<MerchantOffer> out, MerchantOffers originals, ItemStack held,
                                          Currency currency, double perCoin) {
        double tax = currency.isStandard() ? 0.0 : currency.taxPercent / 100.0;
        int stack = held.getMaxStackSize();

        for (MerchantOffer original : originals) {
            ItemStack costA = original.getCostA();                  // includes reputation / demand adjustments
            if (!costA.is(Items.EMERALD) || original.getResult().isEmpty()) continue;
            ItemStack costB = original.getCostB();

            double units = costA.getCount() * (double) MetalworksConfig.EMERALD_UNITS * (1.0 + tax);
            int coins = (int) Math.ceil(units / perCoin - 1e-9);
            if (coins < 1) coins = 1;

            ItemStack newA, newB = costB.copy();
            if (coins <= stack) {
                newA = coinsLike(held, coins);
            } else if (costB.isEmpty() && coins <= 2 * stack) {     // spill into the second payment slot
                newA = coinsLike(held, stack);
                newB = coinsLike(held, coins - stack);
            } else {
                continue;                                           // too expensive for this coin: use bigger coins
            }

            MerchantOffer copy = new MerchantOffer(newA, newB, original.getResult().copy(),
                    original.getUses(), original.getMaxUses(), original.getXp(), 0.0f);
            INJECTED_TO_ORIGINAL.put(copy, original);
            ORIGINAL_TO_INJECTED.put(original, copy);
            out.add(copy);
        }
    }

    private static void addChangerOffers(List<MerchantOffer> out, ItemStack held, Currency currency,
                                         int[] composition, double perCoin) {
        CoinSize size = Coins.size(held);

        // Make change: swap for the neighbouring sizes at exactly equal face value.
        if (currency.isStandard() || MetalworksConfig.CHANGER_RESIZES_CUSTOM_COINS) {
            CoinSize[] sizes = CoinSize.values();
            for (int step : new int[] {-1, 1}) {
                int idx = size.ordinal() + step;
                if (idx < 0 || idx >= sizes.length) continue;
                CoinSize target = sizes[idx];
                int g = gcd(size.hundredths, target.hundredths);
                int give = target.hundredths / g;                    // coins of the held size
                int get = size.hundredths / g;                       // coins of the target size
                ItemStack result = Coins.create(composition, Coins.currencyId(held), target, get);
                out.add(new MerchantOffer(coinsLike(held, give), ItemStack.EMPTY, result, 0, MAX_USES, 0, 0.0f));
            }
        }

        // Sell coins for emeralds (the changer keeps a small spread).
        double net = perCoin * (1.0 - MetalworksConfig.CHANGER_FEE);
        int[] counts = { (int) Math.ceil(MetalworksConfig.EMERALD_UNITS / net), held.getMaxStackSize() };
        int lastEmeralds = 0;
        for (int n : counts) {
            if (n < 1 || n > held.getMaxStackSize()) continue;
            int emeralds = (int) Math.floor(n * net / MetalworksConfig.EMERALD_UNITS + 1e-9);
            if (emeralds < 1 || emeralds == lastEmeralds) continue;
            lastEmeralds = emeralds;
            out.add(new MerchantOffer(coinsLike(held, n), ItemStack.EMPTY,
                    new ItemStack(Items.EMERALD, emeralds), 0, MAX_USES, 0, 0.0f));
        }
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }

    // ------------------------------------------------------------------ after a trade

    public static void onTrade(ServerPlayer buyer, MerchantOffer offer) {
        MerchantOffer original = INJECTED_TO_ORIGINAL.get(offer);
        if (original != null) {
            original.increaseUses();                // one shared stock: the coin copy and the emerald offer
            payTax(buyer, offer);
            return;
        }
        MerchantOffer injected = ORIGINAL_TO_INJECTED.get(offer);
        if (injected != null) injected.increaseUses();
    }

    /** The currency's owner receives tax/(1+tax) of the coins that were just spent. */
    private static void payTax(ServerPlayer buyer, MerchantOffer offer) {
        ItemStack a = offer.getCostA();
        ItemStack b = offer.getCostB();
        if (!(a.getItem() instanceof CoinItem)) return;

        MinecraftServer server = buyer.getServer();
        if (server == null || Coins.currencyId(a) == null) return;      // Standard currency: no owner, no tax
        CurrencyData data = CurrencyData.get(server);
        Currency currency = data.get(Coins.currencyId(a));
        if (currency == null || currency.owner == null || currency.taxPercent <= 0) return;

        int spent = a.getCount() + (ItemStack.isSameItemSameTags(a, b) ? b.getCount() : 0);
        double rate = currency.taxPercent / 100.0;
        double exact = spent * rate / (1.0 + rate);
        // Unbiased rounding, so small trades still pay the owner their fair share over time.
        int taxCoins = Math.min(spent, (int) Math.floor(exact + buyer.getRandom().nextDouble()));
        if (taxCoins <= 0) return;

        ServerPlayer owner = server.getPlayerList().getPlayer(currency.owner);
        int remaining = taxCoins;
        while (remaining > 0) {
            int n = Math.min(remaining, a.getMaxStackSize());
            remaining -= n;
            ItemStack payout = coinsLike(a, n);
            if (owner != null) owner.getInventory().add(payout);
            if (!payout.isEmpty()) currency.addToTreasury(payout);   // owner offline or inventory full
        }
        data.setDirty();

        Component what = Coins.displayName(a);
        if (owner != null) {
            owner.displayClientMessage(Component.literal("+" + taxCoins + " " + what.getString() + " sales tax from "
                    + buyer.getGameProfile().getName()).withStyle(ChatFormatting.GOLD), true);
        }
        buyer.displayClientMessage(Component.literal("Paid " + spent + " coins (" + taxCoins + " sales tax to "
                + currency.ownerName + ")").withStyle(ChatFormatting.GRAY), true);
    }
}
