package com.example.metalworks.recipe;

import com.example.metalworks.ModItems;
import com.example.metalworks.ModRecipes;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.item.CoinDieItem;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Engraves a die for the built-in Standard currency: a Blank Die plus 1-4 iron nuggets in any arrangement
 * (1 = dime, 2 = quarter, 3 = half, 4 = full). Dies for player currencies come from /currency die instead.
 */
public class StandardDieRecipe extends CustomRecipe {
    public StandardDieRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    private static CoinSize sizeFor(CraftingContainer container) {
        int dies = 0, nuggets = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (s.isEmpty()) continue;
            if (s.is(ModItems.MINTING_DIE.get())) dies++;
            else if (s.is(Items.IRON_NUGGET)) nuggets++;
            else return null;
        }
        if (dies != 1 || nuggets < 1 || nuggets > 4) return null;
        return CoinSize.values()[nuggets - 1];
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        return sizeFor(container) != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess access) {
        CoinSize size = sizeFor(container);
        return size == null ? ItemStack.EMPTY : CoinDieItem.create(null, size);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.STANDARD_DIE.get();
    }
}
