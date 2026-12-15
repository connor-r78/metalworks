package com.example.metalworks.villager;

import java.util.List;

/**
 * The arithmetic of paying a price in coins, with no Minecraft types so it can be tested on its own.
 *
 * <p>A price is a number of Standard cents. Coins are worth whatever {@code Coins.worth} says. A trade has two
 * payment slots, so a payment is at most two kinds of coin. The villager keeps any change: paying more than the
 * price is allowed, it just isn't refunded, so both searches below minimise the overpayment first.
 */
final class PayPlan {
    private PayPlan() {}

    /** Most coins one payment slot can hold. */
    static final int SLOT = 64;
    private static final double EPS = 1e-6;

    /** A kind of coin the player carries: what one is worth, how many (up to a slot), and its metal content. */
    record Group(double worth, int count, double intrinsic) {}

    /** Take {@code countA} of group {@code a} and, if {@code b >= 0}, {@code countB} of group {@code b}. */
    record Plan(int a, int countA, int b, int countB, double over) {}

    /** How many coins to take out of payment slot A and slot B. */
    record Use(int fromA, int fromB) {}

    /** Coins of worth {@code w} needed to reach {@code price}; more than a slot holds comes back as MAX_VALUE. */
    private static int need(double price, double w) {
        double k = Math.ceil(price / w - 1e-9);
        if (k < 1) k = 1;
        return k > SLOT ? Integer.MAX_VALUE : (int) k;
    }

    /**
     * The best way to pay {@code price} from the coins carried: least overpayment, then fewest coins, then the
     * least metal handed over (so the worst money goes first). With {@code oneKind} only a single kind of coin is
     * considered (the other slot belongs to a fixed item). Null if the price can't be reached.
     */
    static Plan cheapest(List<Group> groups, double price, boolean oneKind) {
        Plan best = null;
        double bestMetal = 0;
        int n = groups.size();
        for (int i = 0; i < n; i++) {
            Group g = groups.get(i);
            if (g.worth() <= 0 || g.count() <= 0) continue;
            int k = need(price, g.worth());
            if (k > Math.min(SLOT, g.count())) continue;
            Plan p = new Plan(i, k, -1, 0, k * g.worth() - price);
            double metal = k * g.intrinsic();
            if (best == null || better(p, metal, best, bestMetal)) {
                best = p;
                bestMetal = metal;
            }
        }
        if (oneKind) return best;
        for (int i = 0; i < n; i++) {
            Group gi = groups.get(i);
            if (gi.worth() <= 0 || gi.count() <= 0) continue;
            for (int j = i + 1; j < n; j++) {
                Group gj = groups.get(j);
                if (gj.worth() <= 0 || gj.count() <= 0) continue;
                int maxI = Math.min(SLOT, gi.count());
                int maxJ = Math.min(SLOT, gj.count());
                for (int ki = 1; ki <= maxI; ki++) {
                    double rest = price - ki * gi.worth();
                    if (rest <= EPS) break;                  // i alone already pays: that is a single-kind plan
                    int kj = need(rest, gj.worth());
                    if (kj > maxJ) continue;
                    Plan p = new Plan(i, ki, j, kj, ki * gi.worth() + kj * gj.worth() - price);
                    double metal = ki * gi.intrinsic() + kj * gj.intrinsic();
                    if (best == null || better(p, metal, best, bestMetal)) {
                        best = p;
                        bestMetal = metal;
                    }
                }
            }
        }
        return best;
    }

    private static boolean better(Plan p, double metal, Plan q, double qMetal) {
        if (Math.abs(p.over() - q.over()) > EPS) return p.over() < q.over();
        int coinsP = p.countA() + p.countB();
        int coinsQ = q.countA() + q.countB();
        if (coinsP != coinsQ) return coinsP < coinsQ;
        return metal < qMetal - EPS;
    }

    /**
     * What a trade takes out of the two payment slots: whichever counts reach {@code price} with the least
     * overpayment, then the fewest coins. Everything else stays in the slots. A slot with nothing in it has
     * worth 0 and count 0. Null if the slots don't add up to the price.
     */
    static Use consume(double wA, int countA, double wB, int countB, double price) {
        Use best = null;
        double bestOver = 0;
        int bestCoins = 0;
        for (int ka = 0; ka <= countA; ka++) {
            double rest = price - ka * wA;
            int kb;
            if (rest <= EPS) {
                kb = 0;
            } else if (wB > 0) {
                kb = (int) Math.ceil(rest / wB - 1e-9);
                if (kb < 0) kb = 0;
            } else {
                continue;
            }
            if (kb > countB || ka + kb == 0) continue;
            double over = ka * wA + kb * wB - price;
            if (over < -EPS) continue;
            int coins = ka + kb;
            if (best == null || over < bestOver - EPS || (Math.abs(over - bestOver) <= EPS && coins < bestCoins)) {
                best = new Use(ka, kb);
                bestOver = over;
                bestCoins = coins;
            }
        }
        return best;
    }
}
