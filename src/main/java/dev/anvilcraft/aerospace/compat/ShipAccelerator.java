package dev.anvilcraft.aerospace.compat;

import dev.anvilcraft.aerospace.mixin.accessor.FallingBlockAccess;
import dev.anvilcraft.aerospace.physics.FallingBlockOrientation;
import dev.dubhe.anvilcraft.api.power.IPowerComponent;
import dev.dubhe.anvilcraft.block.AccelerationRingBlock;
import dev.dubhe.anvilcraft.block.DeflectionRingBlock;
import dev.dubhe.anvilcraft.block.GiantAnvilBlock;
import dev.dubhe.anvilcraft.block.entity.AccelerationRingBlockEntity;
import dev.dubhe.anvilcraft.block.entity.DeflectionRingBlockEntity;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.block.state.GiantAnvilCube;
import dev.dubhe.anvilcraft.entity.FallingGiantAnvilEntity;
import dev.dubhe.anvilcraft.util.AccelerateManager;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.entity.EntitySubLevelUtil;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.index.SableTags;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * 工作环使用飞艇局部坐标计算速度和偏转，出膛后由世界实体处理整段飞行和撞击。
 */
public final class ShipAccelerator {
    private ShipAccelerator() {
    }

    public static boolean shouldRetain(Entity entity) {
        if (entity.getType() != EntityType.FALLING_BLOCK || !AccelerateManager.canBeAccelerated(entity)) {
            return false;
        }
        SubLevel ship = Sable.HELPER.getContaining(entity);
        return ship != null && inField(entity.level(), ship, entity.getBoundingBox().getCenter());
    }

    public static void enter(FallingBlockEntity entity) {
        // 实体换到存储区时会同步绝对位置，客户端提前换区会跳过本刻的世界位置样本。
        if (entity.level().isClientSide || entity.getType() != EntityType.FALLING_BLOCK || !AccelerateManager.canBeAccelerated(entity)
            || Sable.HELPER.getContaining(entity) != null) {
            return;
        }
        Vec3 center = entity.getBoundingBox().getCenter();
        Vec3 movement = entity.getDeltaMovement();
        BoundingBox3d bounds = new BoundingBox3d(entity.getBoundingBox().expandTowards(movement));
        for (SubLevel ship : Sable.HELPER.getAllIntersecting(entity.level(), bounds)) {
            // 实体在本刻开始时仍处于上一姿态，直接用当前姿态会把高速船上的铁砧投到相邻格。
            Vec3 local = ship.lastPose().transformPositionInverse(center);
            if (ship.isRemoved() || !inField(entity.level(), ship, local)) {
                continue;
            }
            FallingBlockOrientation model = (FallingBlockOrientation) entity;
            model.aerospace$setOrientation(
                new Quaternionf(ship.logicalPose().orientation()).invert().mul(model.aerospace$getOrientation())
            );
            ((EntityMovementExtension) entity).sable$setTrackingSubLevel(null);
            entity.moveTo(local.subtract(0, entity.getBbHeight() / 2d, 0));
            Vector3d velocity = Sable.HELPER.getVelocity(entity.level(), ship,
                new Vector3d(local.x, local.y, local.z), new Vector3d());
            Vec3 relative = movement.subtract(velocity.x / 20, velocity.y / 20, velocity.z / 20);
            entity.setDeltaMovement(ship.logicalPose().transformNormalInverse(relative));
            entity.hasImpulse = true;
            return;
        }
    }

    public static @Nullable Vec3 exitMovement(FallingBlockEntity entity, Vec3 movement) {
        if (entity.getType() != EntityType.FALLING_BLOCK || entity.getType().is(SableTags.RETAIN_IN_SUB_LEVEL)) {
            return null;
        }
        SubLevel ship = Sable.HELPER.getContaining(entity);
        if (ship == null) {
            return null;
        }
        Vec3 center = entity.getBoundingBox().getCenter();
        if (inField(entity.level(), ship, center.add(movement))) {
            return null;
        }
        BlockPos deflector = DeflectionRingBlockEntity.findFirstRing(entity, center, movement);
        if (deflector != null && Sable.HELPER.getContaining(entity.level(), deflector) == ship) {
            return null;
        }
        Vec3 previous = ship.lastPose().transformPosition(center);
        EntitySubLevelUtil.kickEntity(ship, entity);
        // 从上一姿态的膛口做世界碰撞扫掠，本刻船体位移已经计入出膛速度。
        entity.moveTo(previous.subtract(0, entity.getBbHeight() / 2d, 0));
        entity.hasImpulse = true;
        return entity.getDeltaMovement();
    }

    public static void checkExitSupport(FallingBlockEntity entity) {
        if (!entity.onGround() || entity.isRemoved()) {
            return;
        }
        AABB box = entity.getBoundingBox();
        AABB feet = new AABB(box.minX, box.minY - 0.01, box.minZ, box.maxX, box.minY, box.maxZ).deflate(1.0E-6, 0, 1.0E-6);
        Level level = entity.level();
        StructureVolume support = new StructureVolume(level, BlockPos.containing(entity.position()), feet);
        if (level.getEntityCollisions(entity, feet).isEmpty() && support.firstBlockCollision(entity) == null) {
            // Sable 会保留途中擦过环底的接触标记，铁砧仅在终点仍有支撑时才能落成方块。
            entity.setOnGround(false);
            entity.verticalCollisionBelow = false;
            ((EntityMovementExtension) entity).sable$setTrackingSubLevel(null);
        }
    }

    public static @Nullable BlockPos impactBlock(FallingBlockEntity entity, Vec3 requested, Vec3 resolved) {
        AABB box = entity.getBoundingBox().move(0, resolved.y, 0);
        // 船环下沿可能在本刻托过铁砧；水平撞击应取完成竖轴移动后实际受阻的侧面。
        var axes = Math.abs(requested.x) < Math.abs(requested.z)
            ? new Direction.Axis[]{Direction.Axis.Z, Direction.Axis.X}
            : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z};
        for (Direction.Axis axis : axes) {
            box = box.move(Vec3.ZERO.with(axis, resolved.get(axis)));
            if (!Mth.equal(requested.get(axis), resolved.get(axis))) {
                double normal = Math.copySign(1.0E-5, requested.get(axis));
                AABB contact = box.deflate(1.0E-7).move(Vec3.ZERO.with(axis, normal));
                BlockPos hit = new StructureVolume(entity.level(), entity.blockPosition(), contact).firstBlockCollision(entity);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    public static boolean liftGiant(ServerSubLevel ship, BlockPos ring) {
        Level level = ship.getLevel();
        Vec3 center = ring.getCenter();
        AABB area = AABB.encapsulatingFullBlocks(ring.below(12), ring.below(3));
        FallingGiantAnvilEntity candidate = null;
        double closest = Double.POSITIVE_INFINITY;
        for (FallingGiantAnvilEntity entity : level.getEntitiesOfClass(FallingGiantAnvilEntity.class, area)) {
            if (!entity.isAlive() || ((FallingBlockAccess) entity).aerospace$cancelDrop()) {
                continue;
            }
            Vec3 local = ShipCoordinates.position(entity, ship, entity.getBoundingBox().getCenter());
            Vec3 offset = local.subtract(center);
            if (area.contains(local) && offset.horizontalDistanceSqr() <= 0.25 * 0.25 && -offset.y < closest) {
                candidate = entity;
                closest = -offset.y;
            }
        }
        if (candidate == null) {
            return false;
        }
        for (int offset = 2; offset <= closest; offset++) {
            BlockState state = level.getBlockState(ring.below(offset));
            if (state.hasProperty(GiantAnvilBlock.HALF) && state.getValue(GiantAnvilBlock.HALF) == Cube3x3PartHalf.MID_CENTER) {
                return false;
            }
        }
        // 先核对整个提升通道，再移除实体。检查失败时不允许另一条路径重复回收同一铁砧。
        BlockPos bottom = ring.below(4);
        for (BlockPos pos : BlockPos.betweenClosed(ring.offset(-1, -(int) Math.ceil(closest) - 1, -1), ring.offset(1, -2, 1))) {
            if (Sable.HELPER.getContaining(level, pos) != ship || !level.getBlockState(pos).canBeReplaced()) {
                return true;
            }
        }
        BlockState base = candidate.getBlockState();
        candidate.discard();
        for (Cube3x3PartHalf part : Cube3x3PartHalf.values()) {
            GiantAnvilCube cube = part == Cube3x3PartHalf.MID_CENTER ? GiantAnvilCube.CENTER : GiantAnvilCube.CORNER;
            level.setBlockAndUpdate(bottom.offset(part.getOffset()), base.setValue(GiantAnvilBlock.HALF, part)
                .setValue(GiantAnvilBlock.CUBE, cube));
        }
        return true;
    }

    private static boolean inField(Level level, SubLevel ship, Vec3 center) {
        BlockPos cell = BlockPos.containing(center);
        if (Sable.HELPER.getContaining(level, cell) != ship || !level.hasChunkAt(cell)) {
            return false;
        }
        for (BlockPos pos : AccelerationRingBlockEntity.getBlocksAt(level, center)) {
            AABB area = AccelerationRingBlockEntity.getAABB(level, pos);
            if (area != null && area.contains(center)) {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof AccelerationRingBlock
                    && state.getValue(AccelerationRingBlock.SWITCH) == IPowerComponent.Switch.ON
                    && !state.getValue(AccelerationRingBlock.OVERLOAD)) {
                    return true;
                }
            }
        }
        BlockState state = level.getBlockState(cell);
        if (!(state.getBlock() instanceof DeflectionRingBlock)
            || state.getValue(DeflectionRingBlock.SWITCH) != IPowerComponent.Switch.ON
            || state.getValue(DeflectionRingBlock.OVERLOAD)) {
            return false;
        }
        Vec3i offset = state.getValue(DeflectionRingBlock.HALF).getOffset().below();
        return offset.get(state.getValue(DeflectionRingBlock.FACING).getAxis()) == 0;
    }
}
