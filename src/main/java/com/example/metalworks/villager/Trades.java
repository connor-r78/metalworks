package com.example.metalworks.villager;

import com.example.metalworks.Alloys;
import com.example.metalworks.Metal;
import com.example.metalworks.MetalworksConfig;
import com.example.metalworks.ModVillagers;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyData;
import com.example.metalworks.item.CoinItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Villagers deal in coins, not emeralds (only the Money Changer uses emeralds).
 *
 * <p>When a trade window opens, every emerald-priced offer is swapped for a coin-priced one in the villager's
 * currency; when it closes the real offers are put back. Prices are coin <i>templates</i> (see Coins), so any purity
 * of the right primary metal and size pays. Offers where the villager buys from you pay out coins from its own
 * purse, never from nothing. Paid coins go into the purse, minus sales tax for the currency's owner.
 */
public final class Trades {
    private Trades() {}

    public enum Kind { SELL, BUY, CHANGER }

    private record Link(Kind kind, MerchantOffer original, Currency currency) {}

    private record Quote(int metal, CoinSize size, int count) {}

    private static final Map<MerchantOffer, Link> LINKS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final int BIG = 1_000_000;

    // ------------------------------------------------------------------ helpers

    /** Temporary offers have a price multiplier of exactly 0 and coins on one side; no vanilla offer does. */
    public static boolean isMarked(MerchantOffer o) {
        return o.getPriceMultiplier() == 0.0f
                && (o.getCostA().getItem() instanceof CoinItem || o.getResult().getItem() instanceof CoinItem);
    }

    public static boolean isChanger(AbstractVillager v) {
        return v instanceof Villager villager
                && villager.getVillagerData().getProfession() == ModVillagers.MONEY_CHANGER.get();
    }

    /** The merchant currently trading with this player (the menu itself doesn't say). */
    public static AbstractVillager merchantOf(ServerPlayer player) {
        List<AbstractVillager> list = player.level().getEntitiesOfClass(AbstractVillager.class,
                player.getBoundingBox().inflate(16.0), v -> v.getTradingPlayer() == player);
        return list.isEmpty() ? null : list.get(0);
    }

    private static ItemStack copyOf(ItemStack stack, int count) {
        ItemStack c = stack.copy();
        c.setCount(count);
        return c;
    }

    // ------------------------------------------------------------------ open / close

    public static void open(ServerPlayer player, AbstractVillager v) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        MerchantOffers offers = v.getOffers();
        restoreOffers(offers);
        offers.removeIf(o -> isMarked(o) && !LINKS.containsKey(o));

        CurrencyData data = CurrencyData.get(server);
        ItemStack held = player.getMainHandItem();
        boolean coin = held.getItem() instanceof CoinItem && Alloys.composition(held) != null && Coins.primary(held) >= 0;

        // Built-in US/UK money changers are currency exchanges, not inventory-holding merchants.
        // Custom currencies still use a purse so their finite stock remains meaningful.
        if (!isChanger(v) || hasCustomCurrencyPurse(v, data)) Purse.setStash(v, offers.createTag());
        if (isChanger(v)) openChanger(v, offers, data, held, coin);
        else openShop(player, v, offers, data, held, coin, server);
    }

    
    
    public static void close(ServerPlayer player, AbstractVillager v, MerchantOffers offers) {
        restoreOffers(offers);

        if (isChanger(v)) {
            offers.add(new MerchantOffer(
                    new ItemStack(Items.EMERALD),
                    ItemStack.EMPTY,
                    new ItemStack(Items.EMERALD),
                    0, 1, 0, 0.0f
            ));
        }

        Purse.takeStash(v);
        TradeSnapshots.forget(player);
    }



    /** Puts the real offers back and drops the temporary ones. Offers added meanwhile (level-ups) are kept. */
    public static void restoreOffers(MerchantOffers offers) {
        for (int i = offers.size() - 1; i >= 0; i--) {
            MerchantOffer o = offers.get(i);
            Link link = LINKS.remove(o);
            if (link == null) {
                if (isMarked(o)) offers.remove(i);
            } else if (link.original() != null) {
                offers.set(i, link.original());
            } else {
                offers.remove(i);
            }
        }
    }

    /** After a crash while a window was open: put the villager's real offers back from the saved copy. */
    public static void recover(AbstractVillager v) {
        CompoundTag stash = Purse.takeStash(v);
        if (stash == null) return;
        MerchantOffers real = new MerchantOffers(stash);
        MerchantOffers offers = v.getOffers();
        offers.clear();
        offers.addAll(real);
    }

    // ------------------------------------------------------------------ ordinary villagers

    /** The currency an unlocked villager uses: British for some biome types, US for the rest (see MetalworksConfig). */
    public static UUID homeCurrencyId(AbstractVillager v) {
        if (v instanceof Villager villager) {
            ResourceLocation key = BuiltInRegistries.VILLAGER_TYPE.getKey(villager.getVillagerData().getType());
            if (key != null && MetalworksConfig.BRITISH_VILLAGER_TYPES.contains(key.getPath())) return Currency.BRITISH_ID;
        }
        return Currency.STANDARD_ID;
    }

    private static void openShop(ServerPlayer player, AbstractVillager v, MerchantOffers offers, CurrencyData data,
                                 ItemStack held, boolean coin, MinecraftServer server) {
        UUID lockId = Purse.lock(v);
        Currency locked = lockId == null ? null : data.get(lockId);
        Currency home = data.get(homeCurrencyId(v));
        if (home == null) home = Currency.standard();
        Currency heldCur = coin ? Coins.resolve(held, server) : null;
        // A player's own currency can claim a villager nobody has paid yet. The two national currencies can't poach
        // each other's villagers: an unlocked villager keeps to the currency of its biome.
        Currency cur = locked != null ? locked : (heldCur != null && heldCur.owner != null) ? heldCur : home;

        if (heldCur != null && !heldCur.id.equals(cur.id)) {
            player.displayClientMessage(Component.literal("This villager deals in " + cur.name)
                    .withStyle(ChatFormatting.YELLOW), true);
        }
        for (Currency mine : data.ownedBy(player.getUUID())) {
            double owed = Purse.owed(v, mine.id);
            if (owed > 0.0001) {
                player.displayClientMessage(Component.literal("This villager owes you " + Coins.format(owed) + " in "
                        + mine.name + " sales tax. Sneak + right-click with an empty hand to collect what it can pay.")
                        .withStyle(ChatFormatting.GOLD), false);
            }
        }
        int prefMetal = -1;
        CoinSize prefSize = CoinSize.FULL;
        if (coin && heldCur != null && heldCur.id.equals(cur.id)) {
            prefMetal = Coins.primary(held);
            prefSize = Coins.size(held);
        }
        double tax = cur.isStandard() || cur.owner == null ? 0.0 : cur.taxPercent / 100.0;

        List<MerchantOffer> originals = new ArrayList<>(offers);
        for (int i = 0; i < originals.size(); i++) {
            MerchantOffer o = originals.get(i);
            ItemStack a = o.getCostA();
            ItemStack r = o.getResult();
            MerchantOffer replacement = null;
            Kind kind = null;
            if (a.is(Items.EMERALD) && !r.isEmpty()) {
                replacement = sell(o, cur, prefMetal, prefSize, tax);
                kind = Kind.SELL;
            } else if (r.is(Items.EMERALD) && !a.isEmpty() && !a.is(Items.EMERALD)) {
                replacement = buy(v, o, cur, data, player.getRandom());
                kind = Kind.BUY;
            }
            if (replacement != null) {
                offers.set(i, replacement);
                LINKS.put(replacement, new Link(kind, o, cur));
            }
        }
    }

    /** The villager sells goods: the price is coins of its currency, plus the owner's sales tax. */
    private static MerchantOffer sell(MerchantOffer o, Currency cur, int prefMetal, CoinSize prefSize, double tax) {
        ItemStack a = o.getCostA();
        ItemStack b = o.getCostB();
        double base = a.getCount() * (double) MetalworksConfig.EMERALD_UNITS * (1.0 + tax);
        Quote q = quote(cur, base, prefMetal, prefSize, b.isEmpty() ? 128 : 64);
        if (q == null) return null;
        ItemStack costA = Coins.template(cur.id, q.metal(), q.size(), Math.min(q.count(), 64));
        ItemStack costB = q.count() > 64 ? Coins.template(cur.id, q.metal(), q.size(), q.count() - 64) : b.copy();
        return new MerchantOffer(costA, costB, o.getResult().copy(), o.getUses(), o.getMaxUses(), o.getXp(), 0.0f);
    }

    /** The villager buys goods: it pays with coins from its own purse, or the offer is greyed out. */
    private static MerchantOffer buy(AbstractVillager v, MerchantOffer o, Currency cur, CurrencyData data, RandomSource random) {
        double target = o.getResult().getCount() * (double) MetalworksConfig.EMERALD_UNITS;
        ItemStack pay = pickPayout(v, data, target, false, random);
        ItemStack result = pay;
        if (result == null) {
            Quote q = quote(cur, target, -1, CoinSize.FULL, 64);
            result = q == null ? Coins.template(cur.id, Metal.SILVER.ordinal(), CoinSize.FULL, 1)
                    : Coins.template(cur.id, q.metal(), q.size(), Math.min(q.count(), 64));
        }
        int uses = pay != null ? o.getUses() : o.getMaxUses();
        return new MerchantOffer(o.getCostA().copy(), o.getCostB().copy(), result, uses, o.getMaxUses(), o.getXp(), 0.0f);
    }

    /**
     * Coins worth about `target` Standard cents from the purse: one stack type, enough coins to pay at least 80%.
     * Random for ordinary villagers; the changer (gresham = true) hands out the worst money it holds first.
     */
    private static ItemStack pickPayout(AbstractVillager v, CurrencyData data, double target, boolean gresham, RandomSource random) {
        record Cand(ItemStack stack, int n, double key) {}
        List<Cand> cands = new ArrayList<>();
        for (ItemStack s : Purse.coins(v)) {
            Currency c = data.get(Coins.currencyId(s));
            if (c == null) continue;
            double w = Coins.worth(s, c);
            if (w <= 0) continue;
            int n = Math.min((int) Math.floor(target / w + 1e-9), Math.min(64, s.getCount()));
            if (n < 1 || n * w < target * 0.8) continue;
            cands.add(new Cand(s, n, Coins.metalPerWorth(s, c)));
        }
        if (cands.isEmpty()) return null;
        Cand pick = cands.get(random.nextInt(cands.size()));
        if (gresham) {
            for (Cand c : cands) if (c.key() < pick.key()) pick = c;
        }
        return copyOf(pick.stack(), pick.n());
    }

    // ------------------------------------------------------------------ pricing

    /** The coin denomination and count that pays `base` Standard cents with the least overpayment. */
    private static Quote quote(Currency cur, double base, int prefMetal, CoinSize prefSize, int maxCount) {
        if (prefMetal >= 0) {
            Quote q = fit(cur, base, prefMetal, prefSize, maxCount);
            // use the coin the player is holding, unless that would be a big overpayment
            if (q != null && q.count() * cur.worth(prefMetal, prefSize) - base <= 0.25 * base) return q;
        }
        Quote best = null;
        double bestOver = Double.MAX_VALUE;
        for (int m = 0; m < Currency.metals(); m++) {
            for (CoinSize s : CoinSize.values()) {
                Quote q = fit(cur, base, m, s, maxCount);
                if (q == null) continue;
                double over = q.count() * cur.worth(m, s) - base;
                if (best == null || over < bestOver - 1e-9
                        || (Math.abs(over - bestOver) <= 1e-9 && q.count() < best.count())) {
                    best = q;
                    bestOver = over;
                }
            }
        }
        return best;
    }

    private static Quote fit(Currency cur, double base, int metal, CoinSize size, int maxCount) {
        double w = cur.worth(metal, size);
        if (w <= 0) return null;
        int count = Math.max(1, (int) Math.ceil(base / w - 1e-9));
        return count > maxCount ? null : new Quote(metal, size, count);
    }

    // ------------------------------------------------------------------ the Money Changer

    /**
     * Built-in US and Sterling exchanges are generated on demand and do not use a purse. Player-created currencies
     * retain their finite purse-based stock. Same-currency denomination changes use face value; cross-currency
     * exchanges apply the configured changer fee.
     */
    private static void openChanger(AbstractVillager v, MerchantOffers offers, CurrencyData data, ItemStack held, boolean coin) {
        // Remove the menu-opening placeholder and any old saved ingot trades (including old minting offers).
        offers.removeIf(o -> (o.getCostA().is(Items.EMERALD) && o.getCostB().isEmpty() && o.getResult().is(Items.EMERALD))
                || isMetalIngot(o.getCostA()) || isMetalIngot(o.getCostB()) || isMetalIngot(o.getResult()));

        // Built-in US and Sterling coins are issued on demand, not drawn from a purse.
        // Include all named adjacent denominations of one metal (so common change such as $1 <-> 2 half-dollars
        // is always present) plus every exact face-value swap between named denominations of DIFFERENT metals
        // (1 silver dollar = 1 gold dollar, 10 cents = 1 dime, 21 sixpence = 1 half guinea ...),
        // regardless of the changer's history.
        Currency sterling = data.get(Currency.BRITISH_ID);
        MerchantOffers builtIn = new MerchantOffers();
        addBuiltInDenominationOffers(builtIn, Currency.standard(), Integer.MAX_VALUE);
        addBuiltInDenominationOffers(builtIn, sterling, Integer.MAX_VALUE);
        // That table is long, so the offers that spend the coin the player is holding come first.
        if (coin) heldFirst(builtIn, held);
        offers.addAll(builtIn);
        // Cross-currency exchange is built from the coin the player is holding (nothing is offered without one).
        if (coin) addHeldCoinExchanges(offers, data, held);
        // The configured cap applies to custom purse-based offers, not the built-in exchange table.
        int added = 0;

        // Player-created currencies retain finite stock and therefore continue to use the purse.
        double net = 1.0 - MetalworksConfig.CHANGER_FEE;
        double emerald = MetalworksConfig.EMERALD_UNITS;
        Map<String, ItemStack> bestPerDenomination = new LinkedHashMap<>();
        for (ItemStack s : Purse.coins(v)) {
            UUID currencyId = Coins.currencyId(s);
            if (Currency.STANDARD_ID.equals(currencyId) || Currency.BRITISH_ID.equals(currencyId)) continue;
            Currency c = data.get(currencyId);
            if (c == null || Coins.worth(s, c) <= 0) continue;
            String key = denomination(s);
            ItemStack have = bestPerDenomination.get(key);
            if (have == null || Coins.intrinsic(s, c) < Coins.intrinsic(have, c)) bestPerDenomination.put(key, s);
        }
        List<ItemStack> stock = new ArrayList<>(bestPerDenomination.values());
        stock.sort(Comparator.comparingDouble(s -> Coins.metalPerWorth(s, data.get(Coins.currencyId(s)))));

        Currency heldCur = coin ? data.get(Coins.currencyId(held)) : null;
        double wH = heldCur == null ? 0 : Coins.worth(held, heldCur);
        boolean haveHeld = wH > 0;

        for (ItemStack t : stock) {
            if (added >= MetalworksConfig.CHANGER_MAX_OFFERS) break;
            double wT = Coins.worth(t, data.get(Coins.currencyId(t)));
            int limit = Math.min(64, t.getCount());

            // emeralds -> custom-currency coins
            int e = Math.max(1, (int) Math.ceil(wT / (emerald * net) - 1e-9));
            int m = Math.min((int) Math.floor(e * emerald * net / wT + 1e-9), limit);
            if (m >= 1) {
                e = Math.max(1, (int) Math.ceil(m * wT / (emerald * net) - 1e-9));
                if (e <= 64) {
                    addChanger(offers, new ItemStack(Items.EMERALD, e), copyOf(t, m));
                    added++;
                }
            }
            // held custom coin -> stocked coins of the same custom currency
            if (haveHeld && !heldCur.isBuiltIn() && Coins.currencyId(held).equals(Coins.currencyId(t))
                    && !denomination(held).equals(denomination(t))) {
                int n = Math.max(1, (int) Math.ceil(wT / wH - 1e-9));
                int mm = Math.min((int) Math.floor(n * wH / wT + 1e-9), limit);
                if (mm >= 1) {
                    n = Math.max(1, (int) Math.ceil(mm * wT / wH - 1e-9));
                    if (n <= 64) {
                        addChanger(offers, heldTemplate(held, n), copyOf(t, mm));
                        added++;
                    }
                }
            }
        }
        // held custom coin -> emeralds
        if (haveHeld && !heldCur.isBuiltIn()) {
            int lastEmeralds = 0;
            int[] counts = { (int) Math.ceil(emerald / (wH * net) - 1e-9), 64 };
            for (int n : counts) {
                if (n < 1 || n > 64) continue;
                int em = (int) Math.floor(n * wH * net / emerald + 1e-9);
                if (em < 1 || em == lastEmeralds) continue;
                lastEmeralds = em;
                addChanger(offers, heldTemplate(held, n), new ItemStack(Items.EMERALD, em));
            }
        }
    }

    private record Denom(int metal, CoinSize size, double face) {}

    /**
     * Generate exact face-value conversions between named denominations of a built-in currency, no fee:
     * <ul>
     *   <li>adjacent denominations of the SAME metal (4 farthings = 1 penny, 2 half dollars = 1 dollar), and</li>
     *   <li>any two denominations of DIFFERENT metals whose faces divide exactly into stacks of at most
     *       {@link MetalworksConfig#CHANGER_CROSS_METAL_MAX_COUNT} (1 silver dollar = 1 gold dollar,
     *       10 cents = 1 dime, 5 cents = 1 nickel, 21 sixpence = 1 half guinea).</li>
     * </ul>
     * Every swap is offered in both directions. The payment is a template (any purity of that coin pays); the
     * payout is a pure coin.
     */
    private static int addBuiltInDenominationOffers(MerchantOffers offers, Currency currency, int maxOffers) {
        if (currency == null || maxOffers <= 0) return 0;
        List<Denom> denoms = new ArrayList<>();
        for (int metal = 0; metal < Currency.metals(); metal++) {
            for (CoinSize size : CoinSize.values()) {
                double face = currency.face(metal, size);
                if (face > 0 && currency.denomName(metal, size) != null) {
                    denoms.add(new Denom(metal, size, face));
                }
            }
        }
        denoms.sort(Comparator.comparingInt(Denom::metal)
                .thenComparingDouble(Denom::face)
                .thenComparingInt(d -> d.size().ordinal()));

        int added = 0;
        // Same metal: neighbours only.
        for (int i = 0; i + 1 < denoms.size() && added < maxOffers; i++) {
            Denom low = denoms.get(i);
            Denom high = denoms.get(i + 1);
            if (low.metal() != high.metal()) continue;
            int[] r = exactRatio(low.face(), high.face(), 64);
            if (r == null) continue;
            added += addSwap(offers, currency, low, r[0], high, r[1]);
        }

        // Different metals: every exact pair, cheapest coin first.
        if (MetalworksConfig.CHANGER_CROSS_METAL) {
            List<Denom> byFace = new ArrayList<>(denoms);
            byFace.sort(Comparator.comparingDouble(Denom::face)
                    .thenComparingInt(Denom::metal)
                    .thenComparingInt(d -> d.size().ordinal()));
            for (int i = 0; i < byFace.size() && added < maxOffers; i++) {
                for (int j = i + 1; j < byFace.size() && added < maxOffers; j++) {
                    Denom low = byFace.get(i);
                    Denom high = byFace.get(j);
                    if (low.metal() == high.metal()) continue;
                    int[] r = exactRatio(low.face(), high.face(), MetalworksConfig.CHANGER_CROSS_METAL_MAX_COUNT);
                    if (r == null) continue;
                    added += addSwap(offers, currency, low, r[0], high, r[1]);
                }
            }
        }
        return added;
    }

    /**
     * The smallest whole counts {low, high} with low x lowFace == high x highFace and both at most maxCount
     * (a payment slot and a result slot hold 64), or null if there are none.
     */
    private static int[] exactRatio(double lowFace, double highFace, int maxCount) {
        int cap = Math.min(maxCount, 64);
        for (int n = 1; n <= cap; n++) {
            int m = (int) Math.round(n * lowFace / highFace);
            if (m < 1 || m > cap) continue;
            if (Math.abs(n * lowFace - m * highFace) <= 1e-7) return new int[] { n, m };
        }
        return null;
    }

    /** Adds `lowCount` low coins -> `highCount` high coins and back again. Returns the number of offers added (2). */
    private static int addSwap(MerchantOffers offers, Currency currency, Denom low, int lowCount,
                               Denom high, int highCount) {
        addChanger(offers, Coins.template(currency.id, low.metal(), low.size(), lowCount),
                Coins.create(Alloys.pure(Metal.values()[high.metal()]), currency.id, high.size(), highCount));
        addChanger(offers, Coins.template(currency.id, high.metal(), high.size(), highCount),
                Coins.create(Alloys.pure(Metal.values()[low.metal()]), currency.id, low.size(), lowCount));
        return 2;
    }

    /** Stable sort: offers that are paid with the held coin's denomination (currency, metal, size) come first. */
    private static void heldFirst(List<MerchantOffer> offers, ItemStack held) {
        UUID currency = Coins.currencyId(held);
        int metal = Coins.primary(held);
        CoinSize size = Coins.size(held);
        offers.sort(Comparator.comparingInt((MerchantOffer o) -> {
            ItemStack pay = o.getBaseCostA();
            return Coins.currencyId(pay).equals(currency) && Coins.primary(pay) == metal && Coins.size(pay) == size
                    ? 0 : 1;
        }));
    }

    /**
     * Cross-currency exchange for the coin the player is holding, whatever its currency (US, Sterling or a player's
     * own): the changer offers it for the same-metal coin of each built-in currency that isn't its own. The payout is
     * the same size if that currency strikes one, else its nearest denomination of that metal by worth. The rate is
     * worth-based with the changer fee, and the best whole-coin ratio (at most 64 each way) is the one offered.
     * With no coin in hand there is no exchange.
     */
    private static void addHeldCoinExchanges(MerchantOffers offers, CurrencyData data, ItemStack held) {
        UUID sourceId = Coins.currencyId(held);
        Currency source = builtIn(data, sourceId);
        int metal = Coins.primary(held);
        CoinSize size = Coins.size(held);
        if (source == null || metal < 0) return;
        double sourceWorth = source.worth(metal, size);
        if (sourceWorth <= 0) return;

        for (UUID targetId : new UUID[] { Currency.STANDARD_ID, Currency.BRITISH_ID }) {
            if (targetId.equals(sourceId)) continue;
            Currency target = builtIn(data, targetId);
            if (target == null) continue;
            CoinSize targetSize = matchingSize(target, metal, size, sourceWorth);
            if (targetSize == null) continue;
            addCurrencyExchange(offers, held, source, target, metal, targetSize);
        }
    }

    private static Currency builtIn(CurrencyData data, UUID id) {
        return Currency.STANDARD_ID.equals(id) ? Currency.standard() : data.get(id);
    }

    /** The target's named coin of this metal: this size if it has one, else the size nearest in worth. Null if none. */
    private static CoinSize matchingSize(Currency target, int metal, CoinSize size, double worth) {
        if (target.denomName(metal, size) != null && target.worth(metal, size) > 0) return size;
        CoinSize best = null;
        double bestGap = Double.MAX_VALUE;
        for (CoinSize s : CoinSize.values()) {
            if (target.denomName(metal, s) == null) continue;
            double w = target.worth(metal, s);
            if (w <= 0) continue;
            double gap = Math.abs(w - worth);
            if (gap < bestGap) {
                best = s;
                bestGap = gap;
            }
        }
        return best;
    }

    /**
     * One offer: n of the player's coin for m pure target coins, the n that loses the least to rounding. The payment is
     * the exact coin in hand (so its real metal content is known and a debased coin can't pass as a full one). m is
     * capped twice: by worth (minus the fee), and by metal, so the payout never holds more metal than was paid in,
     * which would let a player melt the profit at the press whenever a currency's rate drifts below its metal.
     */
    private static void addCurrencyExchange(MerchantOffers offers, ItemStack held, Currency source, Currency target,
                                            int metal, CoinSize targetSize) {
        double sourceWorth = source.worth(metal, Coins.size(held));
        double targetWorth = target.worth(metal, targetSize);
        double paidMetal = Coins.intrinsic(held, source);
        double payoutMetal = target.metalWorth(metal, targetSize);
        double net = 1.0 - MetalworksConfig.CHANGER_FEE;
        if (sourceWorth <= 0 || targetWorth <= 0 || paidMetal <= 0 || payoutMetal <= 0 || net <= 0) return;
        int bestN = 0, bestM = 0;
        double bestEfficiency = 0;
        for (int n = 1; n <= 64; n++) {
            int byWorth = (int) Math.floor(n * sourceWorth * net / targetWorth + 1e-9);
            int byMetal = (int) Math.floor(n * paidMetal / payoutMetal + 1e-9);
            int m = Math.min(byWorth, byMetal);
            if (m < 1 || m > 64) continue;
            double efficiency = m * targetWorth / (n * sourceWorth);
            if (efficiency > bestEfficiency + 1e-9) {
                bestN = n;
                bestM = m;
                bestEfficiency = efficiency;
            }
        }
        if (bestN == 0) return;
        addChanger(offers, copyOf(held, bestN),
                Coins.create(Alloys.pure(Metal.values()[metal]), target.id, targetSize, bestM));
    }

    private static boolean isMetalIngot(ItemStack stack) {
        return !stack.isEmpty() && Metal.ofIngot(stack.getItem()) != null;
    }

    private static boolean hasCustomCurrencyPurse(AbstractVillager villager, CurrencyData data) {
        // A purse is needed only for player-created currency stock. Built-in US/UK denomination exchanges
        // are generated on demand and never read from or written to the villager's purse.
        for (ItemStack stack : Purse.coins(villager)) {
            UUID id = Coins.currencyId(stack);
            if (!Currency.STANDARD_ID.equals(id) && !Currency.BRITISH_ID.equals(id)) return true;
        }
        return false;
    }

    private static boolean isBuiltInCurrency(ItemStack coin) {
        UUID id = Coins.currencyId(coin);
        return Currency.STANDARD_ID.equals(id) || Currency.BRITISH_ID.equals(id);
    }

    private static String denomination(ItemStack coin) {
        return Coins.currencyId(coin) + "/" + Coins.primary(coin) + "/" + Coins.size(coin).ordinal();
    }

    private static ItemStack heldTemplate(ItemStack held, int count) {
        return Coins.template(Coins.currencyId(held), Coins.primary(held), Coins.size(held), count);
    }

    private static void addChanger(MerchantOffers offers, ItemStack cost, ItemStack result) {
        MerchantOffer o = new MerchantOffer(cost, ItemStack.EMPTY, result, 0, BIG, 0, 0.0f);
        offers.add(o);
        LINKS.put(o, new Link(Kind.CHANGER, null, null));
    }

    // ------------------------------------------------------------------ after a trade

    public static void onTrade(ServerPlayer buyer, AbstractVillager v, MerchantOffer offer) {
        Link link = LINKS.get(offer);
        if (link == null) return;
        if (link.original() != null) link.original().increaseUses();     // one shared stock
        MinecraftServer server = buyer.getServer();
        if (server == null) return;

        List<ItemStack> paid = TradeSnapshots.consumed(buyer);
        switch (link.kind()) {
            case SELL -> sold(buyer, v, offer, link.currency(), paid, server);
            case BUY -> Purse.remove(v, offer.getResult(), offer.getResult().getCount());
            case CHANGER -> {
                for (ItemStack s : paid) {
                    if (s.getItem() instanceof CoinItem && Alloys.composition(s) != null
                            && !isBuiltInCurrency(s)) Purse.add(v, s);
                }
                if (offer.getResult().getItem() instanceof CoinItem && !isBuiltInCurrency(offer.getResult())) {
                    Purse.remove(v, offer.getResult(), offer.getResult().getCount());
                }
            }
        }
    }

    /**
     * Coins paid for goods all go into the villager's purse. If the currency has an owner, the villager also writes
     * down the sales tax it now owes them; the owner has to come and collect it (see collectTax).
     */
    private static void sold(ServerPlayer buyer, AbstractVillager v, MerchantOffer offer, Currency cur,
                             List<ItemStack> paid, MinecraftServer server) {
        List<ItemStack> coins = new ArrayList<>();
        for (ItemStack s : paid) {
            if (s.getItem() instanceof CoinItem && Alloys.composition(s) != null) coins.add(s);
        }
        if (coins.isEmpty()) {
            // The snapshot was stale (rare): assume ideal pure coins of the priced denomination.
            for (ItemStack cost : List.of(offer.getCostA(), offer.getCostB())) {
                int m = Coins.primary(cost);
                if (cost.getItem() instanceof CoinItem && m >= 0) {
                    coins.add(Coins.create(Alloys.pure(Metal.values()[m]), cur.id, Coins.size(cost), cost.getCount()));
                }
            }
        }
        double faceTotal = 0;
        for (ItemStack s : coins) faceTotal += s.getCount() * Coins.faceValue(s, cur);

        if (cur.owner != null && cur.taxPercent > 0 && faceTotal > 0) {
            double rate = cur.taxPercent / 100.0;
            double tax = faceTotal * rate / (1.0 + rate);
            Purse.addOwed(v, cur.id, tax);
            buyer.displayClientMessage(Component.literal("Includes " + Coins.format(tax) + " in sales tax, owed to "
                    + cur.ownerName).withStyle(ChatFormatting.GRAY), true);
        }
        for (ItemStack s : coins) {
            if (!s.isEmpty()) Purse.add(v, s);
        }
        if (Purse.lock(v) == null) Purse.setLock(v, cur.id);
    }

    /**
     * A currency owner collects, in person, the sales tax this villager owes them. The villager pays only with coins
     * it actually holds, biggest first, and only whole coins that fit: the payment is rounded DOWN. Whatever it can't
     * cover stays owed, so a villager stuck holding only big coins pays nothing until small change reaches it.
     */
    public static void collectTax(ServerPlayer owner, AbstractVillager v) {
        MinecraftServer server = owner.getServer();
        if (server == null) return;
        boolean anyOwed = false;
        for (Currency c : CurrencyData.get(server).ownedBy(owner.getUUID())) {
            double owed = Purse.owed(v, c.id);
            if (owed <= 1e-9) continue;
            anyOwed = true;

            List<ItemStack> usable = new ArrayList<>();
            for (ItemStack s : Purse.coins(v)) {
                if (Coins.currencyId(s).equals(c.id) && Coins.faceValue(s, c) > 0) usable.add(s);
            }
            usable.sort(Comparator.comparingDouble((ItemStack s) -> -Coins.faceValue(s, c))
                    .thenComparingDouble(s -> Coins.intrinsic(s, c)));

            double remaining = owed;
            int coinsPaid = 0;
            for (ItemStack s : usable) {
                double face = Coins.faceValue(s, c);
                int n = Math.min((int) Math.floor(remaining / face + 1e-9), s.getCount());
                if (n < 1) continue;
                ItemStack pay = copyOf(s, n);
                if (Purse.remove(v, pay, n)) {
                    remaining -= n * face;
                    coinsPaid += n;
                    if (!owner.getInventory().add(pay)) owner.drop(pay, false);
                }
            }
            Purse.setOwed(v, c.id, Math.max(0, remaining));

            String message = coinsPaid == 0
                    ? "The villager owes you " + Coins.format(owed) + " in " + c.name + " but has no coin small enough to pay it."
                    : "Collected " + coinsPaid + " " + c.name + " coins worth " + Coins.format(owed - remaining)
                            + (remaining > 1e-9 ? "; " + Coins.format(remaining) + " is still owed." : ".");
            owner.displayClientMessage(Component.literal(message).withStyle(ChatFormatting.GOLD), false);
        }
        if (!anyOwed) {
            owner.displayClientMessage(Component.literal("This villager owes you nothing.").withStyle(ChatFormatting.GRAY), true);
        }
    }
}