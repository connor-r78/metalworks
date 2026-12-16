package com.example.metalworks.villager;

import com.example.metalworks.Metalworks;
import com.example.metalworks.MetalworksConfig;
import com.example.metalworks.ModVillagers;
import com.example.metalworks.currency.CurrencyData;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.item.CoinItem;
import com.example.metalworks.network.ModNetwork;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.BasicItemListing;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.event.village.VillagerTradesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;


@Mod.EventBusSubscriber(modid = Metalworks.MOD_ID)
public final class VillagerEvents {
    private VillagerEvents() {}

    private static final Map<UUID, AbstractVillager> ACTIVE_MERCHANTS =
        new ConcurrentHashMap<>();

    /**
     * Sneak + right-click a villager with an empty hand: a currency owner collects the sales tax it owes them.
     * (Sneaking doesn't open the trade window, so this never fights with trading.)
     */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof AbstractVillager villager)) return;
        if (event.getEntity().isSecondaryUseActive() && event.getEntity().getMainHandItem().isEmpty()) {
            if (!event.getLevel().isClientSide() && event.getEntity() instanceof ServerPlayer player) {
                MinecraftServer server = player.getServer();
                if (server != null && !CurrencyData.get(server).ownedBy(player.getUUID()).isEmpty()) {
                    Trades.collectTax(player, villager);
                    event.setCancellationResult(InteractionResult.SUCCESS);
                    event.setCanceled(true);
                }
            }
            return;
        }
        // The Money Changer keeps its specialized stock-based exchange offers in the vanilla merchant menu.
        if (Trades.isChanger(villager)) return;
    }

    /** The trade window just opened (offers are sent to the client right after this event). */
    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(event.getContainer() instanceof MerchantMenu)) return;

        AbstractVillager merchant = Trades.merchantOf(player);
        if (merchant != null) {
            ACTIVE_MERCHANTS.put(player.getUUID(), merchant);
            Trades.open(player, merchant);
        }
    }

    /** Fires on close, logout and walking away: the villager gets its real offers back. */
    @SubscribeEvent
    public static void onClose(PlayerContainerEvent.Close event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(event.getContainer() instanceof MerchantMenu menu)) return;

        AbstractVillager merchant = ACTIVE_MERCHANTS.remove(player.getUUID());

        if (merchant != null) {
            Trades.close(player, merchant, menu.getOffers());
        } else {
            TradeSnapshots.forget(player);
        }
    }


    @SubscribeEvent
    public static void onTrade(TradeWithVillagerEvent event) {
        if (event.getEntity() instanceof ServerPlayer buyer) {
            Trades.onTrade(buyer, event.getAbstractVillager(), event.getMerchantOffer());
        }
    }

    /** A villager loading after a crash mid-trade gets its real offers back. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof AbstractVillager v) Trades.recover(v);
    }

    /** Never save the temporary coin offers into the world. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof AbstractVillager v) {
                    Trades.restoreOffers(v.getOffers());
                    Purse.takeStash(v);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.side.isServer() && event.player instanceof ServerPlayer player) {
            TradeSnapshots.record(player);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        long time = level.getGameTime();
        if (time % MetalworksConfig.GOSSIP_INTERVAL_TICKS == 0) Gossip.run(level);
        if (time % MetalworksConfig.PICKUP_INTERVAL_TICKS == 0) Pickup.run(level);
        if (level.dimension() == Level.OVERWORLD && time % 24000L == 0L) {
            // the floating exchange rates take their daily step
            CurrencyData.get(level.getServer()).driftDaily(level.getRandom());
            ModNetwork.syncAll(level.getServer());
        }
    }

    // ------------------------------------------------------------------ the Money Changer's fixed stock

    /** Money Changer offers are generated dynamically by Trades when its merchant menu opens. */
    @SubscribeEvent
    public static void onTrades(VillagerTradesEvent event) {
        if (event.getType() != ModVillagers.MONEY_CHANGER.get()) return;
        // Vanilla requires at least one profession offer before it will open the merchant screen.
        // Trades.open() removes this harmless placeholder and generates the real exchange offers.
        Int2ObjectMap<List<ItemListing>> trades = event.getTrades();
        List<ItemListing> levelOne = trades.get(1);
        if (levelOne == null) {
            levelOne = new ArrayList<>();
            trades.put(1, levelOne);
        }
        levelOne.add(new BasicItemListing(new ItemStack(Items.EMERALD), new ItemStack(Items.EMERALD), 1, 1, 0.0f));
    }
}