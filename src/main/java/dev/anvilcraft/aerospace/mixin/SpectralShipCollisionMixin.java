package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.mixin.accessor.SpectralCollisionAccess;
import dev.dubhe.anvilcraft.entity.FallingSpectralBlockEntity;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SubLevelEntityCollision.class, remap = false)
abstract class SpectralShipCollisionMixin {
    @ModifyReturnValue(method = "getSubLevelEntityCollisionShape", at = @At("RETURN"))
    private static VoxelShape aerospace$spectralPassage(
        VoxelShape shape, @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) BlockState state
    ) {
        return entity instanceof FallingSpectralBlockEntity && !shape.isEmpty() && SpectralCollisionAccess.aerospace$ignores(state)
            ? Shapes.empty() : shape;
    }
}
