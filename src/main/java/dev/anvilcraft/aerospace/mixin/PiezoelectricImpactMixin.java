package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.event.anvil.AnvilHitPiezoelectricCrystalBlockEventListener;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AnvilHitPiezoelectricCrystalBlockEventListener.class, remap = false)
abstract class PiezoelectricImpactMixin {
    @ModifyExpressionValue(method = "onLand(Ldev/dubhe/anvilcraft/api/event/AnvilEvent$OnLand;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;below()Lnet/minecraft/core/BlockPos;"))
    private static BlockPos aerospace$hit(BlockPos original, @Local(argsOnly = true) AnvilEvent.OnLand event) {
        return event.getPos().relative(AnvilLanding.support(event.getEntity()));
    }

    @ModifyExpressionValue(method = "onLand(Ldev/dubhe/anvilcraft/api/event/AnvilEvent$GiantOnLand;)V",
        at = @At(value = "NEW", target = "net/minecraft/core/BlockPos"))
    private static BlockPos aerospace$giantHit(BlockPos original, @Local(argsOnly = true) AnvilEvent.GiantOnLand event) {
        BlockPos center = event.getPos();
        return AnvilLanding.offset(center, AnvilLanding.support(event.getEntity()),
            original.getX() - center.getX(), -2, original.getZ() - center.getZ());
    }
}
