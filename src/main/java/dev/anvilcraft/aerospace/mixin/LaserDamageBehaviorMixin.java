package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.LaserBeam;
import dev.anvilcraft.aerospace.compat.MovingLaser;
import dev.dubhe.anvilcraft.api.laser.ILaserComponentOwner;
import dev.dubhe.anvilcraft.api.laser.LaserDamageBehavior;
import dev.dubhe.anvilcraft.init.entity.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Predicate;

@Mixin(value = LaserDamageBehavior.class, remap = false)
abstract class LaserDamageBehaviorMixin {
    @WrapOperation(method = "onHitBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntities("
        + "Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;"
        + "Ljava/util/function/Predicate;)Ljava/util/List;"))
    private <T extends Entity> List<T> aerospace$beamEntities(
        Level level, EntityTypeTest<Entity, T> type, AABB bounds, Predicate<? super T> predicate, Operation<List<T>> original,
        @Local(argsOnly = true) ILaserComponentOwner owner
    ) {
        LaserBeam.Hit hit = owner instanceof MovingLaser laser ? laser.aerospace$getBeam() : null;
        if (hit == null) {
            return original.call(level, type, bounds, predicate);
        }
        // 上游长方体的两端可能来自相隔数千万格的存储区，必须先转换再查询。
        return original.call(level, type, hit.bounds(), predicate).stream()
            .filter(hit::crosses).distinct().toList();
    }

    @WrapOperation(method = "onHitBlock", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/laser/GammaLaserEffects;damageEntities(Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;I)V"))
    private void aerospace$gammaEntities(
        Level level, BlockPos origin, BlockPos target, Direction direction, int strength, Operation<Void> original,
        @Local(argsOnly = true) ILaserComponentOwner owner
    ) {
        LaserBeam.Hit hit = owner instanceof MovingLaser laser ? laser.aerospace$getBeam() : null;
        if (hit == null) {
            original.call(level, origin, target, direction, strength);
            return;
        }
        int damage = Math.min(16, strength - 4) * 16;
        if (damage > 0) {
            level.getEntitiesOfClass(LivingEntity.class, hit.bounds(), Entity::isAlive).stream()
                .filter(hit::crosses).distinct().forEach(entity -> entity.hurt(ModDamageTypes.gammaLaser(level), damage));
        }
    }
}
