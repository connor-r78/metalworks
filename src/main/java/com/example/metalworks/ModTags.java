package com.example.metalworks;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public final class ModTags {
    private ModTags() {}

    /** Ores that have a chance to yield silver when smelted. */
    public static final TagKey<Item> SILVER_BEARING = ItemTags.create(Metalworks.id("silver_bearing"));
}
