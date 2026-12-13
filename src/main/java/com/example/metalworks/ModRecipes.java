package com.example.metalworks;

import com.example.metalworks.recipe.StandardDieRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModRecipes {
    private ModRecipes() {}

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, Metalworks.MOD_ID);

    public static final RegistryObject<RecipeSerializer<StandardDieRecipe>> STANDARD_DIE =
            SERIALIZERS.register("standard_die", () -> new SimpleCraftingRecipeSerializer<>(StandardDieRecipe::new));
}
