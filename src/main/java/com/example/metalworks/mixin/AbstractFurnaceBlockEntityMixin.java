package com.example.metalworks.mixin;

import com.example.metalworks.FurnaceHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks the furnace tick. All logic is in {@link FurnaceHooks}.
 *
 * <p>The target is listed under both its Mojang name (dev environment) and its SRG name (a normal Forge install),
 * so no refmap / MixinGradle plugin is needed. Only one of the two names exists at runtime; Mixin only requires
 * that at least one injection applies.
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class AbstractFurnaceBlockEntityMixin {

    @Inject(method = {"serverTick", "m_155013_"}, at = @At("HEAD"))
    private static void metalworks$head(Level level, BlockPos pos, BlockState state,
                                        AbstractFurnaceBlockEntity furnace, CallbackInfo ci) {
        FurnaceHooks.head(level, furnace);
    }

    @Inject(method = {"serverTick", "m_155013_"}, at = @At("RETURN"))
    private static void metalworks$return(Level level, BlockPos pos, BlockState state,
                                          AbstractFurnaceBlockEntity furnace, CallbackInfo ci) {
        FurnaceHooks.ret(level, pos, furnace);
    }
}
