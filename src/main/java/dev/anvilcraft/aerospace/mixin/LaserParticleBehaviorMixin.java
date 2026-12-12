package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.LaserBeam;
import dev.anvilcraft.aerospace.compat.MovingLaser;
import dev.dubhe.anvilcraft.api.laser.ILaserComponentOwner;
import dev.dubhe.anvilcraft.api.laser.LaserParticleBehavior;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LaserParticleBehavior.class, remap = false)
abstract class LaserParticleBehaviorMixin {
    @ModifyExpressionValue(method = "isLaserRelay", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/laser/ILaserComponentOwner;getLaserDirection()Lnet/minecraft/core/Direction;"))
    private static Direction aerospace$lensDirection(Direction direction, @Local(argsOnly = true) ILaserComponentOwner owner) {
        LaserBeam.Hit hit = owner instanceof MovingLaser laser ? laser.aerospace$getBeam() : null;
        return hit == null ? direction : hit.incoming();
    }

    @ModifyExpressionValue(method = "onHitBlock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aerospace$impactPosition(Vec3 original, @Local(argsOnly = true) ILaserComponentOwner owner) {
        LaserBeam.Hit hit = owner instanceof MovingLaser laser ? laser.aerospace$getBeam() : null;
        return hit == null ? original : hit.end().add(hit.start().subtract(hit.end()).normalize().scale(0.02));
    }
}
