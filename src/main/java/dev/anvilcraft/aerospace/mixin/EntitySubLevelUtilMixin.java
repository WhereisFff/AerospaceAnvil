package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipAccelerator;
import dev.anvilcraft.aerospace.physics.FallingAnvilPosition;
import dev.anvilcraft.aerospace.physics.FallingBlockOrientation;
import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.dubhe.anvilcraft.entity.FallingGiantAnvilEntity;
import dev.ryanhcode.sable.api.entity.EntitySubLevelUtil;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = EntitySubLevelUtil.class, remap = false)
abstract class EntitySubLevelUtilMixin {
    @ModifyReturnValue(method = "shouldKick", at = @At("RETURN"))
    private static boolean aerospace$retainRingAnvil(boolean shouldKick, Entity entity) {
        return shouldKick && !ShipAccelerator.shouldRetain(entity);
    }

    @ModifyExpressionValue(method = "kickEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBbHeight()F"))
    private static float aerospace$giantAnvilHeight(float height, @Local(argsOnly = true) Entity entity) {
        // Sable 以半高作为投影锚点，巨型铁砧的实际模型中心位于自定义碰撞箱中心。
        return entity instanceof FallingGiantAnvilEntity ? (float) (2 * (entity.getBoundingBox().getCenter().y - entity.getY())) : height;
    }

    @WrapMethod(method = "kickEntity")
    private static void aerospace$inheritMotion(SubLevel subLevel, Entity entity, Operation<Void> original) {
        if (!(entity instanceof FallingBlockEntity)) {
            original.call(subLevel, entity);
            return;
        }
        Vec3 center = entity instanceof FallingGiantAnvilEntity ? entity.getBoundingBox().getCenter()
            : entity.position().add(0, entity.getBbHeight() / 2d, 0);
        Vec3 velocity = FallingBlockPhysics.velocityAt(entity.level(), subLevel, center);
        Quaternionf orientation = new Quaternionf(subLevel.logicalPose().orientation());
        original.call(subLevel, entity);
        // 原方法已经旋转了实体自身的速度，此处只叠加该点的船体速度。
        entity.setDeltaMovement(entity.getDeltaMovement().add(velocity));
        FallingBlockOrientation falling = (FallingBlockOrientation) entity;
        falling.aerospace$setOrientation(orientation.mul(falling.aerospace$getOrientation()));
        ((FallingAnvilPosition) entity).aerospace$recordPosition(subLevel);
    }
}
