package com.example.metalworks.client;

import com.example.metalworks.Alloys;
import com.example.metalworks.ModItems;
import com.example.metalworks.Metalworks;
import com.example.metalworks.currency.Coins;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "metalworks", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    public static void init() {
        // Model predicate "metalworks:size": picks the dime / quarter / half / full coin sprite.
        // Item property functions are clamped to 0..1, so sizes are encoded as 0.25 / 0.5 / 0.75 / 1.0.
        ItemProperties.register(ModItems.COIN.get(), Metalworks.id("size"),
                (stack, level, entity, seed) -> (Coins.size(stack).ordinal() + 1) / 4.0f);
    }

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> {
            if (tintIndex != 0) return -1;
            int[] c = Alloys.composition(stack);
            if (c == null) return 0xFFFFFF;
            return Alloys.tint(c) | 0xFF000000;
        }, ModItems.ALLOY_INGOT.get(), ModItems.COIN.get());
    }
}
