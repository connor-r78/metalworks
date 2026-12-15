package com.example.metalworks.villager;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * By the time a trade event fires, the coins have already been taken from the payment slots, and their exact
 * composition is gone. So we remember what the two payment slots held at the end of the previous tick and work out
 * what a trade consumed by comparing.
 */
final class TradeSnapshots {
    private TradeSnapshots() {}

    private static final Map<UUID, ItemStack[]> SNAP = new HashMap<>();

    static void record(ServerPlayer player) {
        if (player.containerMenu instanceof MerchantMenu menu) {
            SNAP.put(player.getUUID(), new ItemStack[] {
                    menu.getSlot(0).getItem().copy(), menu.getSlot(1).getItem().copy() });
        } else {
            SNAP.remove(player.getUUID());
        }
    }

    static void forget(ServerPlayer player) {
        SNAP.remove(player.getUUID());
    }

    /** The stacks the trade just took (real NBT), and the snapshot is moved forward for the next trade. */
    static List<ItemStack> consumed(ServerPlayer player) {
        List<ItemStack> out = new ArrayList<>();
        ItemStack[] before = SNAP.get(player.getUUID());
        if (before == null || !(player.containerMenu instanceof MerchantMenu menu)) return out;
        for (int i = 0; i < 2; i++) {
            ItemStack b = before[i];
            ItemStack now = menu.getSlot(i).getItem();
            if (!b.isEmpty()) {
                int used;
                if (now.isEmpty()) used = b.getCount();
                else if (ItemStack.isSameItemSameTags(b, now)) used = b.getCount() - now.getCount();
                else used = 0;
                if (used > 0) {
                    ItemStack c = b.copy();
                    c.setCount(used);
                    out.add(c);
                }
            }
            before[i] = now.copy();
        }
        return out;
    }
}
