package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.anvilcraft.aerospace.physics.ShockPlane;
import dev.dubhe.anvilcraft.api.behavior.ExecutionContext;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.event.giantanvil.shock.GiantAnvilShockEventListener;
import dev.dubhe.anvilcraft.event.giantanvil.shock.ShockContext;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;

@Mixin(value = GiantAnvilShockEventListener.class, remap = false)
abstract class GiantAnvilShockMixin {
    @ModifyExpressionValue(method = "onLand", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;below(I)Lnet/minecraft/core/BlockPos;"))
    private static BlockPos aerospace$shockCenter(BlockPos original, @Local(argsOnly = true) AnvilEvent.GiantOnLand event) {
        return event.getPos().relative(AnvilLanding.support(event.getEntity()), 2);
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private static List<LivingEntity> aerospace$shockTargets(
        Level level, Class<LivingEntity> type, AABB box, Operation<List<LivingEntity>> original,
        @Local(argsOnly = true) ExecutionContext<ShockContext> action
    ) {
        ShockContext context = action.unwrap();
        AABB area = ShockPlane.range(context, box);
        return new StructureVolume(level, context.centerPos(), area).filter(original.call(level, type, area));
    }

    @ModifyExpressionValue(method = "*", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(DD)D"))
    private static double aerospace$distance(
        double distance, @Local LivingEntity living, @Local(argsOnly = true) ExecutionContext<ShockContext> action
    ) {
        return ShockPlane.distance(action.unwrap(), living, distance);
    }

    @ModifyExpressionValue(method = "onLand", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;atCenterOf(Lnet/minecraft/core/Vec3i;)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aerospace$shakeCenter(Vec3 center, @Local(argsOnly = true) AnvilEvent.GiantOnLand event) {
        return ShipCoordinates.world(Sable.HELPER.getContaining(event.getLevel(), event.getPos()), center);
    }

    @Unique
    private static final ThreadLocal<AnvilEvent.GiantOnLand> AEROSPACE_SHOCK = new ThreadLocal<>();

    @WrapMethod(method = "onLand")
    private static void aerospace$activePlane(AnvilEvent.GiantOnLand event, Operation<Void> original) {
        if (Sable.HELPER.getContaining(event.getLevel(), event.getPos()) == null) {
            original.call(event);
        } else {
            aerospace$withPlane(event, () -> original.call(event));
        }
    }

    @Unique
    private static void aerospace$withPlane(AnvilEvent.GiantOnLand event, Runnable action) {
        var previous = AEROSPACE_SHOCK.get();
        AEROSPACE_SHOCK.set(event);
        try {
            action.run();
        } finally {
            if (previous == null) {
                AEROSPACE_SHOCK.remove();
            } else {
                AEROSPACE_SHOCK.set(previous);
            }
        }
    }

    @ModifyArg(method = "*", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/TickTask;<init>(ILjava/lang/Runnable;)V"), index = 1)
    private static Runnable aerospace$passenger(Runnable action) {
        // 乘客先下车，再由上游延迟任务设置速度，该任务执行时原始撼地事件已经结束。
        var event = AEROSPACE_SHOCK.get();
        return event == null ? action : () -> aerospace$withPlane(event, action);
    }

    @WrapOperation(method = "*", at = {
        @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/entity/FallingSpectralBlockEntity;setDeltaMovement(DDD)V"),
        @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;setDeltaMovement(DDD)V"),
        @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(DDD)V"),
        @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(DDD)V")
    })
    private static void aerospace$bounce(@Coerce Entity entity, double x, double y, double z, Operation<Void> original) {
        var event = AEROSPACE_SHOCK.get();
        if (event == null) {
            original.call(entity, x, y, z);
            return;
        }
        Vec3 motion = ShockPlane.bounce(event, entity, y);
        original.call(entity, motion.x, motion.y, motion.z);
    }
}
