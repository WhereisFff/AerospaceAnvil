package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.client.ShipRender;
import dev.dubhe.anvilcraft.client.renderer.blockentity.HeliostatsBeam;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = HeliostatsBeam.class, remap = false)
abstract class HeliostatsBeamMixin {
    @ModifyExpressionValue(method = "forEachVisible", at = {
        @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;getCenter()Lnet/minecraft/world/phys/Vec3;"),
        @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;")
    })
    private static Vec3 aerospace$beamEnd(Vec3 point, @Local(argsOnly = true) ClientLevel level) {
        return ShipRender.world(level, point);
    }
}
