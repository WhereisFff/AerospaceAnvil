package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.client.ShipRender;
import dev.dubhe.anvilcraft.block.entity.TeslaTowerBlockEntity;
import dev.dubhe.anvilcraft.client.renderer.blockentity.TeslaTowerRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TeslaTowerRenderer.class, remap = false)
abstract class TeslaTowerRendererMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;subtract(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aerospace$target(
        Vec3 end, Vec3 origin, Operation<Vec3> original, @Local(argsOnly = true) TeslaTowerBlockEntity tower
    ) {
        var level = tower.getLevel();
        if (level == null) {
            return original.call(end, origin);
        }
        var frame = ShipRender.pose(level, tower.getBlockPos().getCenter());
        Vec3 world = ShipRender.world(level, end);
        return original.call(frame == null ? world : frame.transformPositionInverse(world), origin);
    }

    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aerospace$localCamera(Vec3 camera, @Local(argsOnly = true) TeslaTowerBlockEntity tower) {
        var level = tower.getLevel();
        var frame = level == null ? null : ShipRender.pose(level, tower.getBlockPos().getCenter());
        return frame == null ? camera : frame.transformPositionInverse(camera);
    }
}
