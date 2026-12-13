package com.example.metalworks.block;

import com.example.metalworks.Alloys;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyData;
import com.example.metalworks.item.CoinDieItem;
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
 * Right-click with an ingot (pure or alloy) in the main hand and an engraved coin die in the off-hand.
 * The die decides the coin size and the currency; the coins keep the ingot's composition.
 * The press itself does not check who you are: whoever holds a die can use it (dies can be lent or sold),
 * but only a currency's owner can engrave dies for it.
 */
public class CoinPressBlock extends Block {
    public CoinPressBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;

        ItemStack ingot = player.getItemInHand(hand);
        int[] composition = Alloys.ingotComposition(ingot);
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
        if (currencyId != null) {
            Currency currency = CurrencyData.get(player.getServer()).get(currencyId);
            if (currency == null) {
                player.displayClientMessage(Component.literal("This die's currency no longer exists"), true);
                return InteractionResult.FAIL;
            }
        }

        CoinSize size = CoinDieItem.size(die);
        ItemStack coins = Coins.create(composition, currencyId, size, size.perIngot);

        if (!player.getAbilities().instabuild) ingot.shrink(1);
        die.hurtAndBreak(size.dieWear, player, p -> p.broadcastBreakEvent(InteractionHand.OFF_HAND));

        if (!player.getInventory().add(coins)) {
            Containers.dropItemStack(level, player.getX(), player.getY(), player.getZ(), coins);
        }
        level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6f, 1.5f);
        return InteractionResult.SUCCESS;
    }
}
