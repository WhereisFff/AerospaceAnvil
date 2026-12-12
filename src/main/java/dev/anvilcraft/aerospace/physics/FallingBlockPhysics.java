package dev.anvilcraft.aerospace.physics;

import dev.dubhe.anvilcraft.block.SpectralAnvilBlock;
import dev.dubhe.anvilcraft.entity.FallingGiantAnvilEntity;
import dev.dubhe.anvilcraft.entity.FallingSpectralBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * 按飞艇范围计算下落方块的阻力与碰撞参考速度，并转换放置朝向。
 */
public final class FallingBlockPhysics {
    private FallingBlockPhysics() {
    }

    public static boolean isSingleAnvil(FallingBlockEntity entity) {
        return entity.getType() == EntityType.FALLING_BLOCK && entity.getBlockState().is(BlockTags.ANVIL)
            || entity instanceof FallingSpectralBlockEntity && entity.getBlockState().getBlock() instanceof SpectralAnvilBlock;
    }

    public static Vec3 airVelocity(FallingBlockEntity entity) {
        return structureVelocity(entity, Vec3.ZERO, false);
    }

    public static Vec3 collisionVelocity(FallingBlockEntity entity, Vec3 motion) {
        return structureVelocity(entity, motion, true);
    }

    private static Vec3 structureVelocity(FallingBlockEntity entity, Vec3 motion, boolean beforeMovement) {
        Vec3 center = entity.getBoundingBox().getCenter();
        for (SubLevel subLevel : Sable.HELPER.getAllIntersecting(
            entity.level(), new BoundingBox3d(entity.getBoundingBox().expandTowards(motion))
        )) {
            if (subLevel.isRemoved()) {
                continue;
            }
            // 碰撞前实体仍处于上一刻的位置，需按上一姿态判断后缘方块是否随船运动。
            Vec3 local = beforeMovement ? subLevel.lastPose().transformPositionInverse(center)
                : subLevel.logicalPose().transformPositionInverse(center);
            Vec3 probe = beforeMovement ? subLevel.logicalPose().transformPosition(local) : center;
            // 巨型铁砧高近三格，坠入开放甲板时底层会先于中心进入船的范围。
            boolean inside = entity instanceof FallingGiantAnvilEntity
                ? entity.getBoundingBox().move(probe.subtract(center)).intersects(subLevel.boundingBox().toMojang())
                : subLevel.boundingBox().contains(probe.x, probe.y, probe.z);
            if (!inside) {
                continue;
            }
            // 速度接口接收结构局部坐标；每刻重新查询范围，离船后立即恢复世界空气阻力。
            return velocityAt(entity.level(), subLevel, local);
        }
        return Vec3.ZERO;
    }

    public static Vec3 velocityAt(Level level, SubLevel ship, Vec3 local) {
        Vector3d velocity = Sable.HELPER.getVelocity(level, ship, new Vector3d(local.x, local.y, local.z), new Vector3d());
        return new Vec3(velocity.x / 20, velocity.y / 20, velocity.z / 20);
    }

    public static BlockState stateForPlacement(FallingBlockEntity entity, @Nullable SubLevel destination) {
        Quaternionf orientation = ((FallingBlockOrientation) entity).aerospace$getOrientation();
        if (destination != null) {
            orientation = new Quaternionf(destination.logicalPose().orientation()).invert().mul(orientation);
        }
        Vector3f north = orientation.transform(new Vector3f(0, 0, -1));
        // 方块只能按格子轴放置，垂直朝向使用模型右侧的水平投影确定最近的四分之一圈。
        if (north.x * north.x + north.z * north.z < 1.0E-6f) {
            Vector3f east = orientation.transform(new Vector3f(1, 0, 0));
            north.set(east.z, 0, -east.x);
        }
        Direction direction = Direction.getNearest(north.x, 0, north.z);
        Rotation rotation = switch (direction) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        return entity.getBlockState().rotate(rotation);
    }
}
