package dev.anvilcraft.aerospace.compat;

import com.google.common.collect.Iterables;
import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 在方块所属结构和世界之间换算位置、方向与相对速度，空结构代表世界。 */
public final class ShipCoordinates {
    private ShipCoordinates() {
    }

    public static boolean hasShips(Level level) {
        var container = SubLevelContainer.getContainer(level);
        return container != null && !Iterables.isEmpty(container.getAllSubLevels());
    }

    public static Vec3 world(@Nullable SubLevel ship, Vec3 point) {
        return ship == null ? point : ship.logicalPose().transformPosition(point);
    }

    public static boolean samePose(Pose3dc first, Pose3dc second) {
        return first.position().equals(second.position()) && first.orientation().equals(second.orientation())
            && first.rotationPoint().equals(second.rotationPoint()) && first.scale().equals(second.scale());
    }

    public static boolean sameFrame(Level level, BlockPos first, BlockPos last) {
        SubLevel ship = Sable.HELPER.getContaining(level, first);
        if (ship != Sable.HELPER.getContaining(level, last)) {
            return false;
        }
        return ship != null ? !ship.isRemoved() : !Sable.HELPER.isInPlotGrid(level, first.getX() >> 4, first.getZ() >> 4)
            && !Sable.HELPER.isInPlotGrid(level, last.getX() >> 4, last.getZ() >> 4);
    }

    public static Vec3 center(Level level, BlockPos pos) {
        return world(Sable.HELPER.getContaining(level, pos), pos.getCenter());
    }

    public static Vec3 local(@Nullable SubLevel ship, Vec3 point) {
        return ship == null ? point : ship.logicalPose().transformPositionInverse(point);
    }

    public static Vec3 position(Entity entity, @Nullable SubLevel destination, Vec3 point) {
        SubLevel source = Sable.HELPER.getContaining(entity);
        return source == destination ? point : local(destination, world(source, point));
    }

    public static Vec3 direction(@Nullable SubLevel source, @Nullable SubLevel destination, Vec3 vector) {
        if (source == destination) {
            return vector;
        }
        Vec3 world = source == null ? vector : source.logicalPose().transformNormal(vector);
        return destination == null ? world : destination.logicalPose().transformNormalInverse(world);
    }

    public static Direction nearest(Vec3 vector) {
        return Direction.getNearest(vector.x, vector.y, vector.z);
    }

    public static Vec3 relativeVelocity(@Nullable SubLevel ship, Vec3 localPoint, Vec3 worldVelocity) {
        if (ship == null) {
            return worldVelocity;
        }
        Vec3 platform = FallingBlockPhysics.velocityAt(ship.getLevel(), ship, localPoint);
        return ship.logicalPose().transformNormalInverse(worldVelocity.subtract(platform));
    }

    public static Vec3 worldVelocity(@Nullable SubLevel ship, Vec3 localPoint, Vec3 relativeVelocity) {
        if (ship == null) {
            return relativeVelocity;
        }
        Vec3 platform = FallingBlockPhysics.velocityAt(ship.getLevel(), ship, localPoint);
        return ship.logicalPose().transformNormal(relativeVelocity).add(platform);
    }
}
