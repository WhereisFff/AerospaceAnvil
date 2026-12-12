package dev.anvilcraft.aerospace.compat;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;

/** 将同一世界位置投影到相交的收集范围，复用上游按区块登记的候选表。 */
public final class CollectorRange {
    private CollectorRange() {
    }

    public static <T extends BlockEntity> Set<T> nearby(
        Level level, Vec3 world, double radius, Function<ChunkPos, ? extends Collection<T>> lookup
    ) {
        Set<T> result = new LinkedHashSet<>();
        collect(level, lookup.apply(new ChunkPos(BlockPos.containing(world))), result);
        if (!ShipCoordinates.hasShips(level)) {
            return result;
        }
        // 旋转后的立方体对角线可以越过轴向半径，机器自身仍按原范围判定。
        AABB area = new AABB(world, world).inflate((radius + 0.5) * Math.sqrt(3));
        for (SubLevel ship : Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(area))) {
            if (!ship.isRemoved()) {
                Vec3 point = ship.logicalPose().transformPositionInverse(world);
                collect(level, lookup.apply(new ChunkPos(BlockPos.containing(point))), result);
            }
        }
        return result;
    }

    private static <T extends BlockEntity> void collect(Level level, Collection<T> candidates, Set<T> result) {
        for (T collector : candidates) {
            if (!collector.isRemoved() && level.hasChunkAt(collector.getBlockPos())
                && level.getBlockEntity(collector.getBlockPos()) == collector) {
                result.add(collector);
            }
        }
    }
}
