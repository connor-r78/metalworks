package com.example.metalworks.villager;

import com.example.metalworks.Alloys;
import com.example.metalworks.Metal;
import com.example.metalworks.Metalworks;
import com.example.metalworks.MetalworksConfig;
import com.example.metalworks.ModVillagers;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.item.CoinItem;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.BasicItemListing;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.event.village.VillagerTradesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = Metalworks.MOD_ID)
public final class VillagerEvents {
    private VillagerEvents() {}

    /**
     * The trade window just opened (offers are sent to the client right after this event). Vanilla has already
     * applied this player's reputation prices, so we convert those. Any leftover temporary offers (e.g. after a
     * crash) are removed first; then, if the player holds a coin, the coin-priced offers are added.
     */
    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getContainer() instanceof MerchantMenu menu)) return;
        TradeInjector.strip(menu.getOffers());

        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof CoinItem) || Alloys.composition(held) == null) return;

        // The menu doesn't say which merchant it belongs to; the one currently trading with this player does.
        List<AbstractVillager> merchants = player.level().getEntitiesOfClass(AbstractVillager.class,
                player.getBoundingBox().inflate(12.0), v -> v.getTradingPlayer() == player);
        if (!merchants.isEmpty()) TradeInjector.inject(merchants.get(0), player, held);
    }

    /** Remove the temporary offers when the window closes (also fires on logout and walking away). */
    @SubscribeEvent
    public static void onClose(PlayerContainerEvent.Close event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getContainer() instanceof MerchantMenu menu) {
            TradeInjector.strip(menu.getOffers());
        }
    }

    /** Safety net: never save temporary offers into the world. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof AbstractVillager v) TradeInjector.strip(v.getOffers());
            }
        }
    }

    /** Keeps the emerald offer and its coin copy sharing one stock, and pays the currency owner's sales tax. */
    @SubscribeEvent
    public static void onTrade(TradeWithVillagerEvent event) {
        if (event.getEntity() instanceof ServerPlayer buyer) {
            TradeInjector.onTrade(buyer, event.getMerchantOffer());
        }
    }

    // ------------------------------------------------------------------ Money Changer's own stock

    /** Emeralds -> Standard coins, with the changer's spread. (Player currencies can never be bought here.) */
    @SubscribeEvent
    public static void onTrades(VillagerTradesEvent event) {
        if (event.getType() != ModVillagers.MONEY_CHANGER.get()) return;
        Int2ObjectMap<List<ItemListing>> trades = event.getTrades();

        add(trades, 1, buy(1, Metal.IRON, CoinSize.FULL));
        add(trades, 1, buy(1, Metal.SILVER, CoinSize.HALF));
        add(trades, 2, buy(1, Metal.SILVER, CoinSize.QUARTER));
        add(trades, 2, buy(1, Metal.SILVER, CoinSize.FULL));
        add(trades, 3, buy(2, Metal.GOLD, CoinSize.FULL));
        add(trades, 3, buy(1, Metal.GOLD, CoinSize.HALF));
        add(trades, 4, buy(4, Metal.GOLD, CoinSize.FULL));
        add(trades, 5, buy(8, Metal.GOLD, CoinSize.FULL));
    }

    private static void add(Int2ObjectMap<List<ItemListing>> trades, int level, ItemListing listing) {
        List<ItemListing> list = trades.get(level);
        if (list == null) {
            list = new ArrayList<>();
            trades.put(level, list);
        }
        list.add(listing);
    }

    private static ItemListing buy(int emeralds, Metal metal, CoinSize size) {
        double unit = metal.value * size.fraction();
        int count = (int) Math.floor(emeralds * (double) MetalworksConfig.EMERALD_UNITS
                * (1.0 - MetalworksConfig.CHANGER_FEE) / unit);
        count = Math.max(1, Math.min(64, count));
        ItemStack coins = Coins.create(Alloys.pure(metal), null, size, count);
        return new BasicItemListing(new ItemStack(Items.EMERALD, emeralds), coins, 16, 2, 0.05f);
    }
}
