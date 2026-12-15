package com.example.metalworks.recipe;

import com.example.metalworks.ModItems;
import com.example.metalworks.ModRecipes;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Currency;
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

import java.util.UUID;

/**
 * Engraves a die for one of the two built-in currencies: a Blank Die plus 1-4 nuggets in any arrangement.
 * Iron nuggets make a US die, gold nuggets a British one (1 = dime, 2 = quarter, 3 = half, 4 = full).
 * Dies for player currencies come from /currency die instead.
 */
public class StandardDieRecipe extends CustomRecipe {
    public StandardDieRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    private record Result(UUID currency, CoinSize size) {}

    private static Result resultFor(CraftingContainer container) {
        int dies = 0, iron = 0, gold = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (s.isEmpty()) continue;
            if (s.is(ModItems.MINTING_DIE.get())) dies++;
            else if (s.is(Items.IRON_NUGGET)) iron++;
            else if (s.is(Items.GOLD_NUGGET)) gold++;
            else return null;
        }
        int nuggets = iron + gold;
        if (dies != 1 || nuggets < 1 || nuggets > 4 || (iron > 0 && gold > 0)) return null;
        return new Result(gold > 0 ? Currency.BRITISH_ID : Currency.STANDARD_ID, CoinSize.values()[nuggets - 1]);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        return resultFor(container) != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess access) {
        Result r = resultFor(container);
        return r == null ? ItemStack.EMPTY : CoinDieItem.createFor(r.currency(), r.size());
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
