package com.example.metalworks.villager;

import com.example.metalworks.MetalworksConfig;
import com.example.metalworks.currency.Coins;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Villagers who stand near each other trade coins while they gossip: a villager with more coins hands a few to a
 * neighbour with fewer. Coins only move (nothing is created), a villager never takes a currency other than the one
 * it is locked into, and an unlocked villager adopts the currency of the first coins it is handed.
 */
final class Gossip {
    private Gossip() {}

    static void run(ServerLevel level) {
        List<? extends Villager> found = level.getEntities(EntityType.VILLAGER,
                v -> v.isAlive() && !v.isBaby() && !v.isTrading());
        if (found.size() < 2) return;
        List<Villager> pool = new ArrayList<>(found);
        Collections.shuffle(pool);

        RandomSource random = level.getRandom();
        double radiusSq = MetalworksConfig.GOSSIP_RADIUS * MetalworksConfig.GOSSIP_RADIUS;
        int budget = MetalworksConfig.GOSSIP_VILLAGERS_PER_RUN;

        for (Villager giver : pool) {
            if (budget-- <= 0) break;
            if (random.nextDouble() > MetalworksConfig.GOSSIP_CHANCE || Trades.isChanger(giver)) continue;
            List<ItemStack> coins = Purse.coins(giver);
            if (coins.isEmpty()) continue;

            Villager friend = null;
            double best = radiusSq;
            for (Villager other : pool) {
                if (other == giver) continue;
                double d = other.distanceToSqr(giver);
                if (d <= best) {
                    best = d;
                    friend = other;
                }
            }
            if (friend == null || Purse.count(giver) <= Purse.count(friend)) continue;

            ItemStack stack = coins.get(random.nextInt(coins.size()));
            UUID currency = Coins.currencyId(stack);
            UUID friendLock = Purse.lock(friend);
            if (friendLock != null && !friendLock.equals(currency)) continue;

            int n = 1 + random.nextInt(Math.max(1, (stack.getCount() + 1) / 2));
            ItemStack gift = stack.copy();
            gift.setCount(n);
            if (Purse.remove(giver, gift, n)) {
                Purse.add(friend, gift);
                if (friendLock == null) Purse.setLock(friend, currency);
            }
        }
    }
}
