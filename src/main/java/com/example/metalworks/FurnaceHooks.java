package com.example.metalworks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import java.util.Arrays;

/**
 * Alloying and remelting, called from the furnace mixin (kept out of the mixin package because mixin
 * classes can't be referenced directly).
 *
 * <p>Vanilla refuses to smelt into an output slot that holds a different item. So before the tick we lift a
 * differing output stack out of the slot, let vanilla smelt into the empty slot, then mix the two stacks into an
 * alloy before the tick ends. Players and hoppers never see the slot empty.
 *
 * <p>Furnace inputs: ores and raws (-> one pure ingot), pure ingots and alloy ingots (remelted; alloy ingots keep
 * their composition).
 */
public final class FurnaceHooks {
    private FurnaceHooks() {}

    private static final class State {
        ItemStack lifted = ItemStack.EMPTY;
        ItemStack inputBefore = ItemStack.EMPTY;
        int[] inputComp;
        int outBefore;
    }

    private static final ThreadLocal<State> STATE = new ThreadLocal<>();

    public static void head(Level level, AbstractFurnaceBlockEntity furnace) {
        STATE.remove();
        if (level.isClientSide) return;

        State s = new State();
        ItemStack input = furnace.getItem(0);
        ItemStack out = furnace.getItem(2);
        s.inputBefore = input.copy();
        s.inputComp = input.isEmpty() ? null : Alloys.smeltComposition(input);
        s.outBefore = out.getCount();

        if (s.inputComp != null && !out.isEmpty() && out.getCount() < out.getMaxStackSize()
                && needsMerge(out, input, s.inputComp)) {
            s.lifted = out.copy();
            furnace.setItem(2, ItemStack.EMPTY);
        }
        STATE.set(s);
    }

    public static void ret(Level level, BlockPos pos, AbstractFurnaceBlockEntity furnace) {
        State s = STATE.get();
        STATE.remove();
        if (s == null || !(level instanceof ServerLevel serverLevel)) return;

        boolean smelted = false;
        ItemStack out = furnace.getItem(2);

        if (!s.lifted.isEmpty()) {
            if (out.isEmpty()) {
                furnace.setItem(2, s.lifted);                 // nothing finished this tick: put it back
            } else {
                smelted = true;
                attachComposition(out, s);
                ItemStack mixed = Alloys.merge(s.lifted, out);
                if (mixed != null) {
                    furnace.setItem(2, mixed);
                } else {                                      // unexpected item: never lose anything
                    Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, s.lifted);
                }
            }
        } else if (s.inputComp != null && out.getCount() > s.outBefore) {
            smelted = true;
            attachComposition(out, s);
        }

        // Silver byproduct: a few pure nuggets, from ores and raws only (not remelted ingots).
        if (smelted && !s.inputBefore.isEmpty()
                && Metal.ofIngot(s.inputBefore.getItem()) == null
                && (s.inputBefore.is(ModTags.SILVER_BEARING) || Metal.ofOre(s.inputBefore.getItem()) != null)
                && serverLevel.getRandom().nextFloat() < MetalworksConfig.SILVER_BYPRODUCT_CHANCE) {
            Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    new ItemStack(ModItems.SILVER_NUGGET.get(), MetalworksConfig.SILVER_NUGGETS_MIN
                            + serverLevel.getRandom().nextInt(MetalworksConfig.SILVER_NUGGETS_MAX - MetalworksConfig.SILVER_NUGGETS_MIN + 1)));
        }
    }

    /** Remelting an alloy ingot: the recipe result is a bare alloy ingot, so copy the input's composition onto it. */
    private static void attachComposition(ItemStack out, State s) {
        if (out.is(ModItems.ALLOY_INGOT.get()) && Alloys.composition(out) == null && s.inputComp != null) {
            Alloys.setComposition(out, s.inputComp);
        }
    }

    /** True if smelting this input into the current output would mix metals (or must carry alloy NBT). */
    private static boolean needsMerge(ItemStack out, ItemStack input, int[] inputComp) {
        int[] outComp = Alloys.ingotComposition(out);
        if (outComp == null) return false;                    // output isn't an ingot: leave vanilla alone
        if (out.is(ModItems.ALLOY_INGOT.get()) || input.is(ModItems.ALLOY_INGOT.get())) return true;
        return !Arrays.equals(outComp, inputComp);            // pure vs pure: only if the metals differ
    }
}
