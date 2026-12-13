package com.example.metalworks.item;

import com.example.metalworks.MetalworksConfig;
import com.example.metalworks.ModItems;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyCache;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * An engraved die: it strikes one coin size for one currency, and wears out.
 * NBT: Currency (UUID, absent = Standard) and Size (CoinSize ordinal). Created by the /currency die command
 * (owner only) or, for the Standard currency, by the standard_die crafting recipe.
 */
public class CoinDieItem extends Item {
    public CoinDieItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(@Nullable Currency currency, CoinSize size) {
        ItemStack stack = new ItemStack(ModItems.COIN_DIE.get());
        CompoundTag tag = stack.getOrCreateTag();
        if (currency != null && !currency.isStandard()) tag.putUUID(Coins.TAG_CURRENCY, currency.id);
        tag.putInt(Coins.TAG_SIZE, size.ordinal());
        return stack;
    }

    public static CoinSize size(ItemStack stack) {
        CompoundTag t = stack.getTag();
        if (t != null && t.contains(Coins.TAG_SIZE, Tag.TAG_ANY_NUMERIC)) return CoinSize.byOrdinal(t.getInt(Coins.TAG_SIZE));
        return CoinSize.FULL;
    }

    /** null = the Standard currency. */
    @Nullable
    public static UUID currencyId(ItemStack stack) {
        return Coins.currencyId(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(size(stack).displayName + " Die");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        UUID id = currencyId(stack);
        if (id == null) {
            tooltip.add(Component.literal("Standard currency").withStyle(ChatFormatting.GRAY));
        } else {
            Currency cur = CurrencyCache.get(id);
            if (cur != null) {
                tooltip.add(Component.literal(cur.name).withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.literal("Issued by " + cur.ownerName).withStyle(ChatFormatting.GRAY));
            } else {
                tooltip.add(Component.literal("Unknown currency").withStyle(ChatFormatting.RED));
            }
        }
        CoinSize size = size(stack);
        tooltip.add(Component.literal("Strikes " + size.perIngot + " coins per ingot").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal("Wear per press: " + size.dieWear + " / " + MetalworksConfig.DIE_DURABILITY)
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
