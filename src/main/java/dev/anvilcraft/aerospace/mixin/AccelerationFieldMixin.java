package dev.anvilcraft.aerospace.mixin;

import com.google.common.collect.Iterables;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.aerospace.compat.RingTrace;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.block.AccelerationRingBlock;
import dev.dubhe.anvilcraft.block.entity.AccelerationRingBlockEntity;
import dev.dubhe.anvilcraft.block.entity.DeflectionRingBlockEntity;
import dev.dubhe.anvilcraft.util.AccelerateManager;
import dev.dubhe.anvilcraft.util.AccelerateManager.AccelerationEntry;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;

@Mixin(value = AccelerateManager.class, remap = false)
abstract class AccelerationFieldMixin {
    @Unique
    private static final String AEROSPACE_APPLY = "applyAcceleration(Lnet/minecraft/world/entity/Entity;"
        + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)V";

    @Shadow
    private static boolean isActiveAccelerationRing(BlockState state) {
        throw new AssertionError();
    }

    @WrapOperation(method = {"handleAcceleration", "isInsideAccelerationArea"}, at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/block/entity/AccelerationRingBlockEntity;getBlocksAt("
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;)Ljava/lang/Iterable;"))
    private static Iterable<BlockPos> aerospace$fields(Level level, Vec3 center, Operation<Iterable<BlockPos>> original) {
        Iterable<BlockPos> direct = original.call(level, center);
        if (Iterables.isEmpty(AccelerationRingBlockEntity.getAllBlocks(level))) {
            return direct;
        }
        ArrayList<BlockPos> merged = null;
        for (SubLevel ship : RingTrace.intersecting(level, center, Vec3.ZERO)) {
            Vec3 position = ship.lastPose().transformPositionInverse(center);
            for (BlockPos pos : original.call(level, position)) {
                if (Sable.HELPER.getContaining(level, pos) != ship) {
                    continue;
                }
                if (merged == null) {
                    merged = new ArrayList<>();
                    direct.forEach(merged::add);
                }
                merged.add(pos);
            }
        }
        return merged == null ? direct : merged;
    }

    @WrapOperation(method = {"handleAcceleration", "isInsideAccelerationArea"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/AABB;contains(Lnet/minecraft/world/phys/Vec3;)Z"))
    private static boolean aerospace$contains(
        AABB area, Vec3 center, Operation<Boolean> original, @Local(argsOnly = true) Entity entity
    ) {
        var ship = Sable.HELPER.getContaining(entity.level(), BlockPos.containing(area.getCenter()));
        return original.call(area, ship != null && Sable.HELPER.getContaining(entity) == null
            ? ship.lastPose().transformPositionInverse(center) : center);
    }

    @WrapOperation(method = "handleAcceleration", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;dot(Lnet/minecraft/world/phys/Vec3;)D"))
    private static double aerospace$alignment(
        Vec3 motion, Vec3 axis, Operation<Double> original, @Local(argsOnly = true) Entity entity, @Local AABB area
    ) {
        SubLevel ship = aerospace$movingRing(entity, BlockPos.containing(area.getCenter()));
        Vec3 local = aerospace$start(ship, AccelerateManager.getMovementCenter(entity));
        return original.call(ShipCoordinates.relativeVelocity(ship, local, motion), axis);
    }

    @ModifyReturnValue(method = "findFirstAccelerationEntry", at = @At("RETURN"))
    private static @Nullable AccelerationEntry aerospace$firstEntry(
        @Nullable AccelerationEntry best, Entity entity, Vec3 movement
    ) {
        if (Iterables.isEmpty(AccelerationRingBlockEntity.getAllBlocks(entity.level())) || !AccelerateManager.canBeAccelerated(entity)) {
            return best;
        }
        Level level = entity.level();
        Vec3 start = AccelerateManager.getMovementCenter(entity);
        double alignment = best == null ? Double.NEGATIVE_INFINITY : movement.dot(Vec3.atLowerCornerOf(best.direction().getNormal()));
        for (SubLevel ship : RingTrace.intersecting(level, start, movement)) {
            RingTrace trace = RingTrace.relative(ship, start, movement);
            for (BlockPos pos : AccelerationRingBlockEntity.getBlocksAlongMovement(level, trace.start(), trace.movement())) {
                AABB area = AccelerationRingBlockEntity.getAABB(level, pos);
                if (area == null || Sable.HELPER.getContaining(level, pos) != ship) {
                    continue;
                }
                BlockState state = level.getBlockState(pos);
                if (!isActiveAccelerationRing(state)) {
                    continue;
                }
                double hit = trace.entry(area);
                if (!Double.isFinite(hit) || best != null && hit > best.progress()) {
                    continue;
                }
                Direction direction = state.getValue(AccelerationRingBlock.FACING);
                double score = trace.movement().dot(Vec3.atLowerCornerOf(direction.getNormal()));
                if (best == null || hit < best.progress() || score > alignment) {
                    best = new AccelerationEntry(pos, direction, hit);
                    alignment = score;
                }
            }
        }
        return best;
    }

    @Shadow
    private static boolean isAnvil(Entity entity) {
        throw new AssertionError();
    }

    @Shadow
    private static double firstWaterloggedAccelerationRingProgress(Level level, Vec3 start, Vec3 movement, double lengthSqr) {
        throw new AssertionError();
    }

    @WrapOperation(method = "firstWaterloggedAccelerationRingProgress", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getBlockState("
            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState aerospace$ownRing(
        Level level, BlockPos pos, Operation<BlockState> original, @Local(argsOnly = true, ordinal = 0) Vec3 start
    ) {
        return RingTrace.owns(level, start, pos) ? original.call(level, pos) : Blocks.AIR.defaultBlockState();
    }

    @WrapOperation(method = "handleAcceleration", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/util/AccelerateManager;passesWaterloggedAccelerationRing("
            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Z"))
    private static boolean aerospace$wetChannel(
        Entity entity, Vec3 start, Vec3 motion, Operation<Boolean> original, @Share("water") LocalRef<SubLevel> water
    ) {
        Level level = entity.level();
        if (!isAnvil(entity) || Sable.HELPER.getContaining(entity) != null
            || Iterables.isEmpty(AccelerationRingBlockEntity.getAllBlocks(level))) {
            return original.call(entity, start, motion);
        }
        double lengthSqr = motion.lengthSqr();
        double first = lengthSqr < 1.0E-12 ? Double.POSITIVE_INFINITY
            : firstWaterloggedAccelerationRingProgress(level, start, motion, lengthSqr);
        for (SubLevel ship : RingTrace.intersecting(level, start, motion)) {
            RingTrace trace = RingTrace.relative(ship, start, motion);
            double length = trace.movement().lengthSqr();
            if (length < 1.0E-12) {
                continue;
            }
            double hit = trace.query(ship, (from, delta) -> firstWaterloggedAccelerationRingProgress(level, from, delta, length));
            if (hit < first) {
                first = hit;
                water.set(ship);
            }
        }
        if (!Double.isFinite(first)) {
            return false;
        }
        BlockPos turn = DeflectionRingBlockEntity.findFirstRing(entity, start, motion);
        if (turn == null) {
            return true;
        }
        // 两条轨迹分别以各自环道为参照，不能用末姿态环心反推相遇时刻。
        double progress = turn instanceof RingTrace.Target target ? target.progress()
            : new RingTrace(start, motion).progress(turn.getCenter());
        return first <= progress;
    }

    @WrapOperation(method = "handleAcceleration", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/util/AccelerateManager;limitAnvilSpeed("
            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aerospace$wetLimit(
        Entity entity, Vec3 movement, Operation<Vec3> original, @Share("water") LocalRef<SubLevel> water
    ) {
        return aerospace$limit(entity, movement, water.get(), original);
    }

    @WrapOperation(method = "applyAcceleration(Lnet/minecraft/world/entity/Entity;"
        + "Ldev/dubhe/anvilcraft/util/AccelerateManager$AccelerationEntry;)V", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/util/AccelerateManager;limitAnvilSpeed("
            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aerospace$entryLimit(
        Entity entity, Vec3 movement, Operation<Vec3> original, @Local(argsOnly = true) AccelerationEntry entry
    ) {
        return aerospace$limit(entity, movement, aerospace$movingRing(entity, entry.ringPos()), original);
    }

    @Unique
    private static Vec3 aerospace$limit(Entity entity, Vec3 motion, @Nullable SubLevel ship, Operation<Vec3> original) {
        if (ship == null) {
            return original.call(entity, motion);
        }
        Vec3 center = aerospace$start(ship, AccelerateManager.getMovementCenter(entity));
        Vec3 local = ShipCoordinates.relativeVelocity(ship, center, motion);
        return ShipCoordinates.worldVelocity(ship, center, original.call(entity, local));
    }

    @Unique
    private static Vec3 aerospace$start(@Nullable SubLevel ship, Vec3 point) {
        return ship == null ? point : ship.lastPose().transformPositionInverse(point);
    }

    @Unique
    private static @Nullable SubLevel aerospace$movingRing(Entity entity, BlockPos pos) {
        return Sable.HELPER.getContaining(entity) == null ? Sable.HELPER.getContaining(entity.level(), pos) : null;
    }

    @WrapOperation(method = AEROSPACE_APPLY, at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/util/AccelerateManager;getMovementCenter("
            + "Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aerospace$center(Entity entity, Operation<Vec3> original, @Local(argsOnly = true) BlockPos pos) {
        return aerospace$start(aerospace$movingRing(entity, pos), original.call(entity));
    }

    @WrapOperation(method = AEROSPACE_APPLY, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aerospace$relativeMotion(Entity entity, Operation<Vec3> original, @Local(argsOnly = true) BlockPos pos) {
        SubLevel ship = aerospace$movingRing(entity, pos);
        Vec3 center = aerospace$start(ship, AccelerateManager.getMovementCenter(entity));
        return ShipCoordinates.relativeVelocity(ship, center, original.call(entity));
    }

    @WrapOperation(method = AEROSPACE_APPLY, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;setPos(Lnet/minecraft/world/phys/Vec3;)V"))
    private static void aerospace$align(
        Entity entity, Vec3 position, Operation<Void> original, @Local(argsOnly = true) BlockPos pos
    ) {
        SubLevel ship = aerospace$movingRing(entity, pos);
        Vec3 correction = position.subtract(entity.position());
        original.call(entity, ship == null ? position : entity.position().add(ship.logicalPose().transformNormal(correction)));
    }

    @WrapOperation(method = AEROSPACE_APPLY, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private static void aerospace$accelerate(
        Entity entity, Vec3 velocity, Operation<Void> original, @Local(argsOnly = true) BlockPos pos
    ) {
        SubLevel ship = aerospace$movingRing(entity, pos);
        Vec3 center = aerospace$start(ship, AccelerateManager.getMovementCenter(entity));
        original.call(entity, ShipCoordinates.worldVelocity(ship, center, velocity));
    }
}
