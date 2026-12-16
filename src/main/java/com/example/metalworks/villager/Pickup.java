package com.example.metalworks.villager;

import com.example.metalworks.Alloys;
import com.example.metalworks.Metalworks;
import com.example.metalworks.MetalworksConfig;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyData;
import com.example.metalworks.item.CoinItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * Villagers pick up coins lying on the ground and put them in their purse. Coins only move (the item entity is removed as
 * they go into the purse), and the same currency rules as everywhere else apply: a locked villager only takes coins of its
 * currency; an unlocked one takes its biome's currency or a player's currency (and locks into it); the Money Changer only
 * takes player-currency coins, which become its stock. Debased coins are left lying (they are not money).
 */
final class Pickup {
    private Pickup() {}

    static void run(ServerLevel level) {
        List<? extends Villager> villagers = level.getEntities(EntityType.VILLAGER,
                v -> v.isAlive() && !v.isBaby() && !v.isTrading());
        if (villagers.isEmpty()) return;
        CurrencyData data = CurrencyData.get(level.getServer());
        double r = MetalworksConfig.PICKUP_RADIUS;

        for (Villager v : villagers) {
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, v.getBoundingBox().inflate(r, 0.5, r),
                    e -> e.isAlive() && !e.hasPickUpDelay() && e.getItem().getItem() instanceof CoinItem);
            for (ItemEntity e : items) {
                if (!e.isAlive()) continue;   // another villager already took it this pass
                ItemStack stack = e.getItem();
                UUID currency = accepts(v, data, stack);
                if (currency == null) {
                    Metalworks.LOGGER.debug("Villager {} at {} ignored a coin: {}", v.getId(), v.blockPosition(), why(v, data, stack));
                    continue;
                }
                Purse.add(v, stack.copy());
                if (!Trades.isChanger(v) && Purse.lock(v) == null) Purse.setLock(v, currency);
                e.discard();
            }
        }
    }

    /** Human-readable reason a coin was refused (debug log only). */
    private static String why(Villager v, CurrencyData data, ItemStack coin) {
        if (Alloys.composition(coin) == null) return "not a real coin (price template)";
        if (Coins.primary(coin) < 0) return "debased (below its currency's legal purity)";
        Currency c = data.get(Coins.currencyId(coin));
        if (c == null) return "its currency no longer exists";
        if (Trades.isChanger(v)) return "the Money Changer only takes player-currency coins (coin is " + c.name + ")";
        UUID lock = Purse.lock(v);
        Currency locked = lock == null ? null : data.get(lock);
        if (locked != null) return "villager is locked to " + locked.name + ", coin is " + c.name;
        Currency home = data.get(Trades.homeCurrencyId(v));
        return "villager is unlocked and its biome currency is " + (home == null ? "unknown" : home.name)
                + ", coin is " + c.name + " (national currencies can't poach)";
    }

    /** The coin's currency if this villager will take it, else null. */
    private static UUID accepts(Villager v, CurrencyData data, ItemStack coin) {
        if (Alloys.composition(coin) == null || Coins.primary(coin) < 0) return null;   // templates and debased coins
        UUID id = Coins.currencyId(coin);
        Currency c = data.get(id);
        if (c == null) return null;
        if (Trades.isChanger(v)) return c.isBuiltIn() ? null : id;
        UUID lock = Purse.lock(v);
        if (lock != null) return lock.equals(id) ? id : null;
        return !c.isBuiltIn() || id.equals(Trades.homeCurrencyId(v)) ? id : null;
    }
}