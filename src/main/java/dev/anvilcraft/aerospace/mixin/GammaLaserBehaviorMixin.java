package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.LaserBeam;
import dev.anvilcraft.aerospace.compat.MovingLaser;
import dev.dubhe.anvilcraft.api.laser.GammaLaserBehavior;
import dev.dubhe.anvilcraft.api.laser.ILaserComponentOwner;
import dev.dubhe.anvilcraft.block.RubyPrismBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GammaLaserBehavior.class, remap = false)
abstract class GammaLaserBehaviorMixin {
    @WrapOperation(method = "onHitBlock", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/laser/GammaLaserEffects;destroyPrisms(Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;)V"))
    private void aerospace$checkPrisms(
        Level level, BlockPos source, Direction direction, BlockPos target, Operation<Void> original,
        @Local(argsOnly = true) ILaserComponentOwner owner
    ) {
        LaserBeam.Hit hit = owner instanceof MovingLaser laser ? laser.aerospace$getBeam() : null;
        if (hit == null) {
            original.call(level, source, direction, target);
            return;
        }
        // 伽马束在首个不可替换方块处停止，只有多方块发射面位于追踪起点之前。
        BlockPos origin = owner.getLaserOrigin();
        if (!origin.equals(source) && level.getBlockState(origin).getBlock() instanceof RubyPrismBlock) {
            level.destroyBlock(origin, true);
        }
    }

    @WrapOperation(method = "onHitBlock", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/laser/GammaLaserEffects;heatEmberMetal(Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;II)V"))
    private void aerospace$heatAlongContact(
        Level level, BlockPos target, Direction direction, int strength, int flags, Operation<Void> original,
        @Local(argsOnly = true) ILaserComponentOwner owner
    ) {
        LaserBeam.Hit hit = owner instanceof MovingLaser laser ? laser.aerospace$getBeam() : null;
        original.call(level, target, hit == null ? direction : hit.incoming(), strength, flags);
    }
}
