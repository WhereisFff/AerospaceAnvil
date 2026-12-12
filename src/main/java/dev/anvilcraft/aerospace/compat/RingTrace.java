package dev.anvilcraft.aerospace.compat;

import com.google.common.collect.Iterables;
import dev.dubhe.anvilcraft.block.entity.DeflectionRingBlockEntity;
import dev.dubhe.anvilcraft.util.AccelerateManager;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** 用前后两个姿态还原实体相对环道的轨迹，跨结构比较时只使用同一刻内的进度。 */
public record RingTrace(Vec3 start, Vec3 movement) {
    private static final ThreadLocal<SubLevel> FRAME = new ThreadLocal<>();

    /** 局部射线可能从相邻存储区开始，必须在上游选择最近环之前排除不属于当前船的候选。 */
    public <T> T query(SubLevel ship, BiFunction<Vec3, Vec3, T> query) {
        SubLevel previous = FRAME.get();
        FRAME.set(ship);
        try {
            return query.apply(this.start, this.movement);
        } finally {
            if (previous == null) {
                FRAME.remove();
            } else {
                FRAME.set(previous);
            }
        }
    }

    public static boolean owns(Level level, Vec3 start, BlockPos pos) {
        SubLevel frame = FRAME.get();
        if (frame == null) {
            return ShipCoordinates.sameFrame(level, BlockPos.containing(start), pos);
        }
        return Sable.HELPER.getContaining(level, pos) == frame;
    }

    public static Iterable<? extends SubLevel> intersecting(Level level, Vec3 start, Vec3 movement) {
        if (!Double.isFinite(movement.lengthSqr()) || Sable.HELPER.getContaining(level, BlockPos.containing(start)) != null) {
            return List.of();
        }
        var container = SubLevelContainer.getContainer(level);
        if (container == null) {
            return List.of();
        }
        var ships = container.getAllSubLevels();
        if (Iterables.isEmpty(ships)) {
            return List.of();
        }
        var path = new BoundingBox3d(new AABB(start, start.add(movement)).inflate(1));
        return Iterables.filter(ships, ship -> ship != null && !ship.isRemoved() && overlaps(ship, path));
    }

    private static boolean overlaps(SubLevel ship, BoundingBox3d path) {
        if (ship.boundingBox().intersects(path)) {
            return true;
        }
        // 高速横移时，实体仍在前一刻的环心，当前包围盒可能已经完全越过它。
        var first = ship.lastPose().position();
        var last = ship.logicalPose().position();
        double x = first.x() - last.x();
        double y = first.y() - last.y();
        double z = first.z() - last.z();
        var box = ship.boundingBox();
        return box.minX() + Math.min(0, x) <= path.maxX && box.maxX() + Math.max(0, x) >= path.minX
            && box.minY() + Math.min(0, y) <= path.maxY && box.maxY() + Math.max(0, y) >= path.minY
            && box.minZ() + Math.min(0, z) <= path.maxZ && box.maxZ() + Math.max(0, z) >= path.minZ;
    }

    public static RingTrace relative(SubLevel ship, Vec3 start, Vec3 movement) {
        Vec3 from = ship.lastPose().transformPositionInverse(start);
        Vec3 to = ship.logicalPose().transformPositionInverse(start.add(movement));
        return new RingTrace(from, to.subtract(from));
    }

    public static List<Entity> sweptOccupants(SubLevel ship, BlockPos ring, List<Entity> inside, Predicate<Entity> filter) {
        Vec3 first = ship.lastPose().transformPosition(ring.getCenter());
        Vec3 last = ship.logicalPose().transformPosition(ring.getCenter());
        if (first.distanceToSqr(last) < 1.0E-12) {
            return inside;
        }
        // 上游按实体自身位移截断高速移动，低速实体还可能被横移的环心扫过。
        var swept = new AABB(first, last).inflate(1.6);
        List<Entity> candidates = ship.getLevel().getEntitiesOfClass(Entity.class, swept, entity -> {
            if (Sable.HELPER.getContaining(entity) != null || !filter.test(entity)) {
                return false;
            }
            Vec3 movement = entity.position().subtract(entity.xo, entity.yo, entity.zo);
            if (movement.lengthSqr() > 0.98 * 0.98) {
                return false;
            }
            Vec3 start = AccelerateManager.getMovementCenter(entity).subtract(movement);
            return ring.equals(DeflectionRingBlockEntity.findFirstRing(entity, start, movement));
        });
        if (candidates.isEmpty()) {
            return inside;
        }
        var result = new LinkedHashSet<>(inside);
        result.addAll(candidates);
        return List.copyOf(result);
    }

    public double progress(Vec3 point) {
        return point.subtract(this.start).dot(this.movement) / this.movement.lengthSqr();
    }

    public double entry(AABB area) {
        if (area.contains(this.start)) {
            return 0;
        }
        if (this.movement.lengthSqr() < 1.0E-12) {
            return Double.POSITIVE_INFINITY;
        }
        var clip = area.clip(this.start, this.start.add(this.movement));
        if (clip.isEmpty()) {
            return Double.POSITIVE_INFINITY;
        }
        double progress = this.progress(clip.get());
        double inside = Math.min(progress + 1.0E-7, 1);
        return progress >= 0 && progress <= 1 && (inside == progress || area.contains(this.start.add(this.movement.scale(inside))))
            ? progress : Double.POSITIVE_INFINITY;
    }

    /**
     * {@link DeflectionRingBlockEntity#findFirstRing} 的调用方用方块坐标查环，用中心点截断世界移动。
     * 保留环的存储格，避免倾斜环心按世界整格取整后偏出有效半径。
     */
    public static final class Target extends BlockPos {
        private final Vec3 center;

        private final double progress;

        public Target(BlockPos pos, SubLevel ship, double progress) {
            super(pos.getX(), pos.getY(), pos.getZ());
            this.center = ship.logicalPose().transformPosition(pos.getCenter());
            this.progress = progress;
        }

        public double progress() {
            return this.progress;
        }

        @Override
        public Vec3 getCenter() {
            return this.center;
        }
    }
}
