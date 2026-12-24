package dev.anvilcraft.aerospace.physics;

import dev.anvilcraft.aerospace.mixin.accessor.SpectralCollisionAccess;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.entity.FallingSpectralBlockEntity;
import dev.dubhe.anvilcraft.util.GravityManager;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.api.math.OrientedBoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/** 以移动终点的支撑面确定普通铁砧的放置格和幻灵铁砧的砸制位置。 */
public record AnvilLanding(boolean grounded, @Nullable BlockPos position, Direction support) {
    private static final AnvilLanding FALLING = new AnvilLanding(false, null, Direction.DOWN);
    private static final AnvilLanding LANDED = new AnvilLanding(true, null, Direction.DOWN);

    public static Direction support(FallingBlockEntity entity) {
        return ((FallingBlockOrientation) entity).aerospace$support();
    }

    public static BlockPos recipeOrigin(AnvilEvent.OnLand event) {
        // 配方按目标方块上表面定义原点，修改配方输入时保留事件本身的铁砧放置格。
        return event.getPos().relative(support(event.getEntity())).above();
    }

    public static BlockPos offset(BlockPos center, Direction support, int x, int y, int z) {
        // 将砸制平面的局部负 Y 轴转至接触面，保持三个坐标轴的手性。
        return switch (support) {
            case DOWN -> center.offset(x, y, z);
            case UP -> center.offset(x, -y, -z);
            case WEST -> center.offset(y, -x, z);
            case EAST -> center.offset(-y, x, z);
            case NORTH -> center.offset(x, -z, y);
            case SOUTH -> center.offset(x, z, -y);
        };
    }

    public static AnvilLanding resolve(FallingBlockEntity entity, boolean grounded) {
        if (!FallingBlockPhysics.isSingleAnvil(entity)) {
            return grounded ? LANDED : FALLING;
        }
        var info = ((EntityMovementExtension) entity).sable$getCollisionInfo();
        if (info == null || info.firstCollisions == null || info.firstCollisions.isEmpty()) {
            return grounded ? LANDED : FALLING;
        }
        Vec3 down = GravityManager.getNetGravityVectorForFallingBlock(entity).normalize();
        if (!grounded) {
            // Sable 按行走坡度判定接地，铁砧在 45 度甲板上仍能由接触面支撑。
            for (var contact : info.firstCollisions.entrySet()) {
                var hit = contact.getValue();
                if (hit.horizontal() && !hit.bouncy() && hit.globalDirection().dot(down.x, down.y, down.z) <= -Math.sqrt(0.5) + 1e-7) {
                    AnvilLanding cell = supportedCell(entity, contact.getKey(), down);
                    if (cell != null) {
                        return cell;
                    }
                }
            }
            return FALLING;
        }
        SubLevel tracked = Sable.HELPER.getTrackingSubLevel(entity);
        if (tracked != null) {
            AnvilLanding cell = supportedCell(entity, tracked, down);
            if (cell != null) {
                return cell;
            }
        }
        // 同一刻擦到船壁又落到世界地板时，保留世界方块对实体的支撑。
        AABB box = entity.getBoundingBox();
        AABB feet = new AABB(box.minX, box.minY - 1.0E-4, box.minZ, box.maxX, box.minY, box.maxZ);
        BlockCollisions<BlockPos> blocks = new BlockCollisions<>(entity.level(), entity, feet, false, (block, shape) -> block);
        while (blocks.hasNext()) {
            BlockPos pos = blocks.next();
            if (Sable.HELPER.getContaining(entity.level(), pos) == null && !passesThrough(entity, entity.level().getBlockState(pos))) {
                return tracked == null ? LANDED : new AnvilLanding(true, entity.blockPosition(), Direction.DOWN);
            }
        }
        for (SubLevel ship : info.firstCollisions.keySet()) {
            if (ship != tracked) {
                AnvilLanding cell = supportedCell(entity, ship, down);
                if (cell != null) {
                    return cell;
                }
            }
        }
        return FALLING;
    }

    private static @Nullable AnvilLanding supportedCell(FallingBlockEntity entity, SubLevel ship, Vec3 down) {
        if (ship.isRemoved()) {
            return null;
        }
        AABB bounds = entity.getBoundingBox();
        Vec3 center = bounds.getCenter();
        // 沿重力探入约一个碰撞子步，判断实体终点是否仍压在支撑面上。
        Vec3 probe = center.add(down.scale(1d / 64));
        LevelReusedVectors vectors = new LevelReusedVectors();
        OrientedBoundingBox3d anvil = new OrientedBoundingBox3d(
            probe.x, probe.y, probe.z, bounds.getXsize(), bounds.getYsize(), bounds.getZsize(),
            new Quaterniond(((FallingBlockOrientation) entity).aerospace$getOrientation()), vectors);
        OrientedBoundingBox3d part = new OrientedBoundingBox3d(vectors);
        double radius = bounds.getMinPosition().distanceTo(bounds.getMaxPosition()) / 2;
        AABB local = new BoundingBox3d(new AABB(probe, probe).inflate(radius)).transformInverse(
            ship.logicalPose(), new BoundingBox3d()).toMojang();
        Vec3 localCenter = ship.logicalPose().transformPositionInverse(center);
        Vector3d mtv = new Vector3d();
        AnvilLanding best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        BlockPos min = BlockPos.containing(local.getMinPosition());
        BlockPos max = BlockPos.containing(local.getMaxPosition());
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (Sable.HELPER.getContaining(entity.level(), pos) != ship || !entity.level().hasChunkAt(pos)) {
                continue;
            }
            BlockState state = entity.level().getBlockState(pos);
            if (state.isAir() || passesThrough(entity, state)) {
                continue;
            }
            for (AABB shape : state.getCollisionShape(entity.level(), pos, CollisionContext.of(entity)).toAabbs()) {
                Vec3 middle = ship.logicalPose().transformPosition(shape.move(pos).getCenter());
                part.set(new Vector3d(middle.x, middle.y, middle.z),
                    new Vector3d(shape.getXsize(), shape.getYsize(), shape.getZsize()).mul(ship.logicalPose().scale()),
                    ship.logicalPose().orientation());
                OrientedBoundingBox3d.sat(anvil, part, mtv);
                if (mtv.dot(down.x, down.y, down.z) >= -1.0E-8) {
                    continue;
                }
                Vector3d normal = ship.logicalPose().transformNormalInverse(mtv);
                Direction face = Direction.getNearest(normal.x, normal.y, normal.z);
                BlockPos cell = pos.relative(face);
                double distance = localCenter.distanceToSqr(cell.getCenter());
                if (distance < bestDistance) {
                    best = new AnvilLanding(true, cell, face.getOpposite());
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    private static boolean passesThrough(FallingBlockEntity entity, BlockState state) {
        return entity instanceof FallingSpectralBlockEntity && SpectralCollisionAccess.aerospace$ignores(state);
    }
}
