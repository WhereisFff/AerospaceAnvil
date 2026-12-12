package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "dev.dubhe.anvilcraft.api.laser.GammaLaserEffects", remap = false)
abstract class GammaLaserEffectsMixin {
    @WrapOperation(method = "heatEmberMetal", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/laser/GammaLaserEffects;heatEmberMetalAt("
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;I)V"))
    private static void aerospace$heatTarget(
        Level level, BlockPos pos, int flags, Operation<Void> original, @Local(argsOnly = true) BlockPos target
    ) {
        if (Sable.HELPER.getContaining(level, target) == Sable.HELPER.getContaining(level, pos) && level.hasChunkAt(pos)) {
            original.call(level, pos, flags);
        }
    }
}
