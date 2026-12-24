package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.physics.BlockMass;
import dev.ryanhcode.sable.api.physics.mass.MassTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MassTracker.class, remap = false)
abstract class MassTrackerMixin {
    @WrapOperation(method = "build", at = @At(value = "INVOKE",
        target = "Ldev/ryanhcode/sable/physics/config/block_properties/PhysicsBlockPropertyHelper;getMass("
            + "Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)D"))
    private static double aerospace$inertialMass(BlockGetter level, BlockPos pos, BlockState state, Operation<Double> original) {
        return BlockMass.inertia(state, original.call(level, pos, state));
    }
}
