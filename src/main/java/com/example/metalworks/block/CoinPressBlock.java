package com.example.metalworks.block;

import com.example.metalworks.Alloys;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyData;
import com.example.metalworks.item.CoinDieItem;
import com.example.metalworks.item.CoinItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.UUID;

/**
 * <b>Minting:</b> right-click with an ingot (pure or alloy) in the main hand and an engraved coin die in the off-hand.
 * The die decides the size and the currency; the coins keep the ingot's composition. Whoever holds a die can use it,
 * but only a currency's owner can engrave dies for it.
 *
 * <p><b>Melting:</b> right-click with a stack of coins in the main hand. Every full ingot's worth of coins
 * (4 full / 8 half / 16 quarter / 40 dime) turns back into one ingot with the coins' composition.
 */
public class CoinPressBlock extends Block {
    public CoinPressBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);

        if (held.getItem() instanceof CoinItem) return melt(level, pos, player, held);

        int[] composition = Alloys.ingotComposition(held);
        if (composition == null) return InteractionResult.PASS;

        ItemStack die = player.getOffhandItem();
        if (!(die.getItem() instanceof CoinDieItem)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal(
                        "Hold an engraved coin die in your off-hand (see /currency die, or craft a Standard die)"), true);
            }
            return InteractionResult.FAIL;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;

        UUID currencyId = CoinDieItem.currencyId(die);
        Currency currency = CurrencyData.get(player.getServer()).get(currencyId);
        if (currency == null) {
            player.displayClientMessage(Component.literal("This die's currency no longer exists"), true);
            return InteractionResult.FAIL;
        }

        CoinSize size = CoinDieItem.size(die);
        ItemStack coins = Coins.create(composition, currencyId, size, currency.perIngotFor(composition, size));

        if (!player.getAbilities().instabuild) held.shrink(1);
        die.hurtAndBreak(size.dieWear, player, p -> p.broadcastBreakEvent(InteractionHand.OFF_HAND));

        give(level, player, coins);
        level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6f, 1.5f);
        return InteractionResult.SUCCESS;
    }

    private InteractionResult melt(Level level, BlockPos pos, Player player, ItemStack coins) {
        int[] composition = Alloys.composition(coins);
        if (composition == null) return InteractionResult.PASS;           // a price template, not a real coin

        Currency cur = level.isClientSide ? Coins.resolveClient(coins) : Coins.resolve(coins, player.getServer());
        int perIngot = cur == null ? Coins.size(coins).perIngot : cur.perIngotFor(composition, Coins.size(coins));
        int ingots = coins.getCount() / perIngot;
        if (ingots < 1) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("Melting needs " + perIngot
                        + " coins of this size for each ingot"), true);
            }
            return InteractionResult.FAIL;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;

        coins.shrink(ingots * perIngot);
        give(level, player, Alloys.ingot(composition, ingots));
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7f, 1.0f);
        return InteractionResult.SUCCESS;
    }

    private static void give(Level level, Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            Containers.dropItemStack(level, player.getX(), player.getY(), player.getZ(), stack);
        }
    }
}