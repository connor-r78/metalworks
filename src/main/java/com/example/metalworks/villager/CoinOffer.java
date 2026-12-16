package com.example.metalworks.villager;

import com.example.metalworks.Alloys;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.item.CoinItem;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.ArrayList;
import java.util.List;

/**
 * A trade priced as an AMOUNT, not as particular coins: any coins of the offer's currency whose worth adds up to
 * the price pay for it, spread over the two payment slots in any mix (one eagle, or a half eagle and ten half
 * dollars). The villager keeps whatever change is left over, so {@link #take} removes only the coins needed to
 * reach the price (least overpayment, then fewest coins) and the rest stay in the slots.
 *
 * <p>Some villager offers have a second, non-coin cost (an enchanted book trade wants a book as well). Then one
 * slot must hold that item and the other holds the coins.
 *
 * <p><b>The displayed cost.</b> The trade list and the vanilla "click a trade to fill the slots" feature both read
 * {@link #getCostA()} / {@link #getCostB()}. Here those return the cheapest payment the trading player can make
 * from the coins in their inventory (real stacks, so the fill finds them). If they can't pay, they return the
 * plain template price instead. Matching in {@link #satisfiedBy} never uses them.
 */
public final class CoinOffer extends MerchantOffer {
    private final AbstractVillager merchant;
    private final Currency currency;
    private final double price;
    private final ItemStack extra;
    private final ItemStack templateA;
    private final ItemStack templateB;
    /** A denomination that can't be used as payment (the changer's own result coin), or -1. */
    private final int skipMetal;
    private final CoinSize skipSize;

    private long planTick = Long.MIN_VALUE;
    private ItemStack planA;
    private ItemStack planB;

    /**
     * @param price    what the coins must add up to, in Standard cents (sales tax included)
     * @param extra    the non-coin second cost, or ItemStack.EMPTY
     * @param templateA the price shown when the player can't pay (see Coins.template)
     * @param templateB likewise for the second slot (usually the same as {@code extra})
     */
    public CoinOffer(AbstractVillager merchant, Currency currency, double price, ItemStack extra,
                     ItemStack templateA, ItemStack templateB, ItemStack result,
                     int uses, int maxUses, int xp, int skipMetal, CoinSize skipSize) {
        super(templateA.copy(), templateB.copy(), result, uses, maxUses, xp, 0.0f);
        this.merchant = merchant;
        this.currency = currency;
        this.price = price;
        this.extra = extra.copy();
        this.templateA = templateA.copy();
        this.templateB = templateB.copy();
        this.skipMetal = skipMetal;
        this.skipSize = skipSize;
        this.planA = this.templateA.copy();
        this.planB = this.templateB.copy();
    }

    public double price() {
        return price;
    }

    public Currency currency() {
        return currency;
    }

    /** The plain price, used when the snapshot of what the player paid is missing. */
    public ItemStack templateA() {
        return templateA.copy();
    }

    public ItemStack templateB() {
        return templateB.copy();
    }

    // ------------------------------------------------------------------ what counts as payment

    /** A real coin of this offer's currency that is money (not too debased) and isn't the skipped denomination. */
    private boolean payable(ItemStack s) {
        if (s.isEmpty() || !(s.getItem() instanceof CoinItem) || Alloys.composition(s) == null) return false;
        if (!Coins.currencyId(s).equals(currency.id)) return false;
        int m = Coins.primary(s);
        if (m < 0) return false;
        if (m == skipMetal && Coins.size(s) == skipSize) return false;
        return Coins.worth(s, currency) > 0;
    }

    /** Vanilla's rule for a required item: same item, and every tag in the requirement present in the offered one. */
    private static boolean matches(ItemStack required, ItemStack offered) {
        if (required.isEmpty() || offered.isEmpty()) return false;
        return ItemStack.isSameItem(offered, required)
                && (!required.hasTag() || (offered.hasTag() && NbtUtils.compareNbt(required.getTag(), offered.getTag(), false)));
    }

    /** Coins to take out of slot A and slot B for these two stacks, or null if they don't pay. Order doesn't matter. */
    private PayPlan.Use use(ItemStack a, ItemStack b) {
        if (price <= 0) return null;
        if (extra.isEmpty()) {
            if (a.isEmpty() && b.isEmpty()) return null;
            double wA = 0, wB = 0;
            if (!a.isEmpty()) {
                if (!payable(a)) return null;
                wA = Coins.worth(a, currency);
            }
            if (!b.isEmpty()) {
                if (!payable(b)) return null;
                wB = Coins.worth(b, currency);
            }
            return PayPlan.consume(wA, a.getCount(), wB, b.getCount(), price);
        }
        // coins in one slot, the fixed item in the other
        boolean coinsInA;
        if (matches(extra, b) && payable(a)) coinsInA = true;
        else if (matches(extra, a) && payable(b)) coinsInA = false;
        else return null;
        ItemStack coins = coinsInA ? a : b;
        ItemStack item = coinsInA ? b : a;
        if (item.getCount() < extra.getCount()) return null;
        PayPlan.Use u = PayPlan.consume(Coins.worth(coins, currency), coins.getCount(), 0, 0, price);
        if (u == null) return null;
        return coinsInA ? new PayPlan.Use(u.fromA(), extra.getCount()) : new PayPlan.Use(extra.getCount(), u.fromA());
    }

    @Override
    public boolean satisfiedBy(ItemStack a, ItemStack b) {
        return use(a, b) != null;
    }

    @Override
    public boolean take(ItemStack a, ItemStack b) {
        PayPlan.Use u = use(a, b);
        if (u == null) return false;
        if (u.fromA() > 0) a.shrink(u.fromA());
        if (u.fromB() > 0) b.shrink(u.fromB());
        return true;
    }

    // ------------------------------------------------------------------ the displayed / suggested payment

    /** Can this player pay, with the coins in their inventory? (used to decide which changer offers to list) */
    public boolean canBePaidBy(Player player) {
        return plan(player) != null;
    }

    private PayPlan.Plan plan(Player player) {
        List<ItemStack> kinds = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        collect(player, kinds, counts);
        return PayPlan.cheapest(groups(kinds, counts), price, !extra.isEmpty());
    }

    private void collect(Player player, List<ItemStack> kinds, List<Integer> counts) {
        for (ItemStack s : player.getInventory().items) {
            if (!payable(s)) continue;
            int at = -1;
            for (int i = 0; i < kinds.size(); i++) {
                if (ItemStack.isSameItemSameTags(kinds.get(i), s)) {
                    at = i;
                    break;
                }
            }
            if (at < 0) {
                kinds.add(s);
                counts.add(s.getCount());
            } else {
                counts.set(at, counts.get(at) + s.getCount());
            }
        }
    }

    private List<PayPlan.Group> groups(List<ItemStack> kinds, List<Integer> counts) {
        List<PayPlan.Group> out = new ArrayList<>();
        for (int i = 0; i < kinds.size(); i++) {
            ItemStack k = kinds.get(i);
            out.add(new PayPlan.Group(Coins.worth(k, currency), Math.min(PayPlan.SLOT, counts.get(i)), Coins.intrinsic(k, currency)));
        }
        return out;
    }

    private static ItemStack copyOf(ItemStack s, int count) {
        ItemStack c = s.copy();
        c.setCount(count);
        return c;
    }

    private long now() {
        return merchant.level().getGameTime();
    }

    /**
     * Works out the cheapest payment from the trading player's inventory. Autofill asks for cost A and then cost B
     * while it is moving coins (which changes the inventory), so B reuses the plan A just made in the same tick.
     */
    private void replan() {
        planTick = now();
        planA = templateA.copy();
        planB = templateB.copy();
        Player player = merchant.getTradingPlayer();
        if (player == null) return;
        List<ItemStack> kinds = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        collect(player, kinds, counts);
        PayPlan.Plan p = PayPlan.cheapest(groups(kinds, counts), price, !extra.isEmpty());
        if (p == null) return;
        planA = copyOf(kinds.get(p.a()), p.countA());
        if (p.b() >= 0) planB = copyOf(kinds.get(p.b()), p.countB());
        else planB = extra.isEmpty() ? ItemStack.EMPTY : extra.copy();
    }

    @Override
    public synchronized ItemStack getBaseCostA() {
        replan();
        return planA.copy();
    }

    @Override
    public synchronized ItemStack getCostA() {
        replan();
        return planA.copy();
    }

    @Override
    public synchronized ItemStack getCostB() {
        if (planTick != now()) replan();
        return planB.copy();
    }
}
