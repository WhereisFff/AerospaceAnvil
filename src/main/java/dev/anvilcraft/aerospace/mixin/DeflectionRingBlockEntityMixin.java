package dev.anvilcraft.aerospace.mixin;

import com.google.common.collect.Iterables;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.RingTrace;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.anvilcraft.aerospace.physics.FallingAnvilPosition;
import dev.dubhe.anvilcraft.block.entity.DeflectionRingBlockEntity;
import dev.dubhe.anvilcraft.util.AccelerateManager;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Predicate;

@Mixin(value = DeflectionRingBlockEntity.class, remap = false)
abstract class DeflectionRingBlockEntityMixin {
    @WrapOperation(
        method = "accelerate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;")
    )
    private List<Entity> aerospace$ringOccupants(
        Level level, Class<Entity> type, AABB area, Predicate<Entity> filter, Operation<List<Entity>> original
    ) {
        List<Entity> entities = original.call(level, type, area, filter);
        DeflectionRingBlockEntity ring = (DeflectionRingBlockEntity) (Object) this;
        SubLevel frame = Sable.HELPER.getContaining(level, ring.getBlockPos());
        boolean center = frame != null && area.getSize() == 1;
        if (entities.isEmpty() && !center) {
            return entities;
        }
        StructureVolume volume = new StructureVolume(level, ring.getBlockPos(), area);
        // Sable 的范围查询还会返回其他坐标系的实体，直接偏转会把世界位置改写为存储坐标。
        var inside = volume.filter(entities).stream().filter(entity -> {
            SubLevel owner = Sable.HELPER.getContaining(entity);
            if (entity.getType() != EntityType.FALLING_BLOCK) {
                return owner == null || owner == frame;
            }
            if (owner != frame) {
                return false;
            }
            return !level.isClientSide || frame == null || ((FallingAnvilPosition) entity).aerospace$getPositionFrame() == null;
        }).toList();
        return center ? RingTrace.sweptOccupants(frame, ring.getBlockPos(), inside, filter) : inside;
    }

    @Unique
    private @Nullable SubLevel aerospace$movingRing(Entity entity) {
        if (Sable.HELPER.getContaining(entity) != null) {
            return null;
        }
        return Sable.HELPER.getContaining(entity.level(), ((DeflectionRingBlockEntity) (Object) this).getBlockPos());
    }

    @WrapOperation(method = "accelerate", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aerospace$relativeMotion(Entity entity, Operation<Vec3> original) {
        SubLevel ring = this.aerospace$movingRing(entity);
        Vec3 velocity = original.call(entity);
        return ring == null ? velocity : ShipCoordinates.relativeVelocity(ring,
            ShipCoordinates.local(ring, AccelerateManager.getMovementCenter(entity)), velocity);
    }

    @WrapOperation(method = "accelerate", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void aerospace$worldMotion(Entity entity, Vec3 velocity, Operation<Void> original) {
        SubLevel ring = this.aerospace$movingRing(entity);
        original.call(entity, ring == null ? velocity : ShipCoordinates.worldVelocity(ring,
            ShipCoordinates.local(ring, AccelerateManager.getMovementCenter(entity)), velocity));
    }

    @WrapOperation(method = "accelerate", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/util/AccelerateManager;getMovementCenter("
            + "Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aerospace$localCenter(Entity entity, Operation<Vec3> original) {
        return ShipCoordinates.local(this.aerospace$movingRing(entity), original.call(entity));
    }

    @WrapOperation(
        method = "accelerate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setPos(Lnet/minecraft/world/phys/Vec3;)V")
    )
    private void aerospace$recordTurn(Entity entity, Vec3 position, Operation<Void> original) {
        SubLevel frame = this.aerospace$movingRing(entity);
        if (frame != null) {
            Vec3 offset = AccelerateManager.getMovementOffset(entity);
            Vec3 exit = position.add(offset);
            Vec3 local = ShipCoordinates.local(frame, AccelerateManager.getMovementCenter(entity));
            Vec3 velocity = ShipCoordinates.relativeVelocity(frame, local, entity.getDeltaMovement());
            Vec3 world = ShipCoordinates.world(frame, exit).subtract(offset);
            original.call(entity, world);
            entity.setDeltaMovement(ShipCoordinates.worldVelocity(frame, exit, velocity));
            entity.hasImpulse = true;
            if (entity instanceof Player player) {
                Vec3 look = frame.logicalPose().transformNormal(player.getLookAngle());
                player.setXRot((float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
                player.setYRot((float) Math.toDegrees(Math.atan2(-look.x, look.z)));
                player.setYHeadRot(player.getYRot());
            }
            return;
        }
        original.call(entity, position);
        if (!entity.level().isClientSide && entity.getType() == EntityType.FALLING_BLOCK) {
            SubLevel ship = Sable.HELPER.getContaining(entity);
            if (ship != null) {
                ((FallingAnvilPosition) entity).aerospace$recordTurn(ship, ((DeflectionRingBlockEntity) (Object) this).getBlockPos());
            }
        }
    }

    @WrapMethod(method = "findFirstRing")
    private static @Nullable BlockPos aerospace$firstTurn(
        Entity entity, Vec3 start, Vec3 movement, Operation<BlockPos> original
    ) {
        BlockPos best = original.call(entity, start, movement);
        if (Iterables.isEmpty(DeflectionRingBlockEntity.getAllBlocks(entity.level()))
            || !AccelerateManager.canBeAccelerated(entity)) {
            return best;
        }
        double progress = best == null ? Double.POSITIVE_INFINITY : new RingTrace(start, movement).progress(best.getCenter());
        for (SubLevel ship : RingTrace.intersecting(entity.level(), start, movement)) {
            RingTrace trace = RingTrace.relative(ship, start, movement);
            BlockPos ring = trace.query(ship, (from, delta) -> original.call(entity, from, delta));
            if (ring == null || Sable.HELPER.getContaining(entity.level(), ring) != ship) {
                continue;
            }
            double hit = trace.progress(ring.getCenter());
            if (hit < progress) {
                best = new RingTrace.Target(ring, ship, hit);
                progress = hit;
            }
        }
        return best;
    }

    @WrapOperation(method = "findFirstRing", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getBlockState("
            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState aerospace$ownRing(
        Level level, BlockPos pos, Operation<BlockState> original, @Local(argsOnly = true, ordinal = 0) Vec3 start
    ) {
        return RingTrace.owns(level, start, pos) ? original.call(level, pos) : Blocks.AIR.defaultBlockState();
    }

    @ModifyReturnValue(method = "isInsideWorkingRing", at = @At("RETURN"))
    private static boolean aerospace$insideRing(boolean result, Entity entity) {
        if (result || Sable.HELPER.getContaining(entity) != null) {
            return result;
        }
        var indexed = DeflectionRingBlockEntity.getAllBlocks(entity.level());
        if (Iterables.isEmpty(indexed)) {
            return false;
        }
        var area = new StructureVolume(entity.level(), entity.blockPosition(), entity.getBoundingBox());
        for (BlockPos pos : area.blocks(false)) {
            if (Iterables.contains(indexed, pos) && entity.level().getBlockEntity(pos) instanceof DeflectionRingBlockEntity ring
                && ring.isWork()) {
                return true;
            }
        }
        return false;
    }
}
