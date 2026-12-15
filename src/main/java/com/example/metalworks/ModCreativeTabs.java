package com.example.metalworks;

import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.item.CoinDieItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
    private ModCreativeTabs() {}

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Metalworks.MOD_ID);

    public static final RegistryObject<CreativeModeTab> MAIN = CREATIVE_MODE_TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.metalworks"))
                    .icon(() -> new ItemStack(ModItems.SILVER_INGOT.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModBlocks.NICKEL_ORE.get());
                        output.accept(ModBlocks.DEEPSLATE_NICKEL_ORE.get());
                        output.accept(ModBlocks.MANGANESE_ORE.get());
                        output.accept(ModBlocks.DEEPSLATE_MANGANESE_ORE.get());
                        output.accept(ModBlocks.COIN_PRESS.get());
                        output.accept(ModItems.RAW_NICKEL.get());
                        output.accept(ModItems.RAW_MANGANESE.get());
                        output.accept(ModItems.NICKEL_INGOT.get());
                        output.accept(ModItems.MANGANESE_INGOT.get());
                        output.accept(ModItems.SILVER_INGOT.get());
                        output.accept(ModItems.SILVER_NUGGET.get());
                        output.accept(ModItems.ALLOY_INGOT.get());
                        output.accept(ModItems.MINTING_DIE.get());
                        for (CoinSize size : CoinSize.values()) {
                            output.accept(CoinDieItem.create(null, size));
                            output.accept(CoinDieItem.createFor(Currency.BRITISH_ID, size));
                        }
                        for (Metal metal : Metal.values()) {
                            output.accept(Coins.create(Alloys.pure(metal), null, CoinSize.FULL, 1));
                        }
                    })
                    .build());
}
