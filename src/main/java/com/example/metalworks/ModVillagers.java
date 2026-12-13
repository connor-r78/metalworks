package com.example.metalworks;

import com.google.common.collect.ImmutableSet;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The Money Changer villager. Its job site is the Coin Press. */
public final class ModVillagers {
    private ModVillagers() {}

    public static final DeferredRegister<PoiType> POI_TYPES =
            DeferredRegister.create(ForgeRegistries.POI_TYPES, Metalworks.MOD_ID);
    public static final DeferredRegister<VillagerProfession> PROFESSIONS =
            DeferredRegister.create(ForgeRegistries.VILLAGER_PROFESSIONS, Metalworks.MOD_ID);

    public static final RegistryObject<PoiType> MONEY_CHANGER_POI = POI_TYPES.register("money_changer_poi",
            () -> new PoiType(ImmutableSet.copyOf(ModBlocks.COIN_PRESS.get().getStateDefinition().getPossibleStates()), 1, 1));

    public static final RegistryObject<VillagerProfession> MONEY_CHANGER = PROFESSIONS.register("money_changer",
            () -> new VillagerProfession("money_changer",
                    holder -> holder.value() == MONEY_CHANGER_POI.get(),
                    holder -> holder.value() == MONEY_CHANGER_POI.get(),
                    ImmutableSet.of(), ImmutableSet.of(), SoundEvents.VILLAGER_WORK_ARMORER));
}
