package com.example.metalworks.item;

import com.example.metalworks.Alloys;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class AlloyIngotItem extends Item {
    public AlloyIngotItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        int[] c = Alloys.composition(stack);
        if (c != null) return Alloys.name(c, false);
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        int[] c = Alloys.composition(stack);
        if (c != null) {
            tooltip.addAll(Alloys.loreLines(c));
        }
    }
}
