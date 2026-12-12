package dev.anvilcraft.aerospace.compat;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 从飘升机上升时扫过的空间中逐个扣除供电范围，保留旋转平面和相邻电网共同覆盖的区域。 */
public final class GridAscent {
    private static final double EPSILON = 1.0E-7;
    private static final Direction[] SIDES = Direction.values();

    private GridAscent() {
    }

    public static boolean hasMovingRange(Level level, List<AABB> ranges) {
        for (AABB range : ranges) {
            if (Sable.HELPER.getContaining(level, range.getCenter()) != null) {
                return true;
            }
        }
        return false;
    }

    public static double limit(Level level, AABB box, double ascent, double gap, List<AABB> ranges) {
        AABB probe = new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY + ascent + gap, box.maxZ);
        var volume = new StructureVolume(level, probe, null);
        SubLevel previous = null;
        AABB local = probe;
        List<Solid> remaining = List.of();
        for (AABB range : ranges) {
            SubLevel frame = Sable.HELPER.getContaining(level, range.getCenter());
            if (frame != previous) {
                local = frame == null ? probe : new BoundingBox3d(probe).transformInverse(frame.logicalPose()).toMojang();
                previous = frame;
            }
            if (!range.intersects(local)) {
                continue;
            }
            // 供电范围包含局部外包盒时，整个上升空间都已通电。只有部分覆盖才需要裁剪各个面。
            if (range.minX <= local.minX && range.maxX >= local.maxX && range.minY <= local.minY
                && range.maxY >= local.maxY && range.minZ <= local.minZ && range.maxZ >= local.maxZ) {
                return ascent;
            }
            if (frame != null && !volume.intersects(range, frame)) {
                continue;
            }
            if (remaining.isEmpty()) {
                remaining = List.of(Solid.box(probe));
            }
            List<Solid> next = new ArrayList<>();
            for (Solid piece : remaining) {
                piece.subtract(frame, range, next);
            }
            if (next.isEmpty()) {
                return ascent;
            }
            remaining = next;
        }
        if (remaining.isEmpty()) {
            return 0;
        }
        double floor = probe.maxY;
        for (Solid piece : remaining) {
            for (List<Vec3> face : piece.faces) {
                for (Vec3 point : face) {
                    floor = Math.min(floor, point.y);
                }
            }
        }
        return Math.clamp(floor - box.maxY - gap, 0, ascent);
    }

    private record Solid(List<List<Vec3>> faces) {
        private static Solid box(AABB box) {
            Vec3 a = box.getMinPosition();
            Vec3 b = new Vec3(box.maxX, box.minY, box.minZ);
            Vec3 c = new Vec3(box.maxX, box.minY, box.maxZ);
            Vec3 d = new Vec3(box.minX, box.minY, box.maxZ);
            Vec3 e = new Vec3(box.minX, box.maxY, box.minZ);
            Vec3 f = new Vec3(box.maxX, box.maxY, box.minZ);
            Vec3 g = box.getMaxPosition();
            Vec3 h = new Vec3(box.minX, box.maxY, box.maxZ);
            return new Solid(List.of(List.of(a, b, c, d), List.of(e, f, g, h), List.of(a, b, f, e),
                List.of(b, c, g, f), List.of(c, d, h, g), List.of(d, a, e, h)));
        }

        private void subtract(@Nullable SubLevel frame, AABB range, List<Solid> result) {
            Solid inside = this;
            for (Direction side : SIDES) {
                Vec3 normal = ShipCoordinates.direction(frame, null, Vec3.atLowerCornerOf(side.getNormal()));
                Vec3 corner = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? range.getMaxPosition() : range.getMinPosition();
                inside = inside.cut(ShipCoordinates.world(frame, corner), normal, result);
                if (inside == null) {
                    return;
                }
            }
        }

        private @Nullable Solid cut(Vec3 origin, Vec3 normal, List<Solid> result) {
            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for (List<Vec3> face : this.faces) {
                for (Vec3 point : face) {
                    double d = distance(point, origin, normal);
                    min = Math.min(min, d);
                    max = Math.max(max, d);
                }
            }
            if (max <= EPSILON) {
                return this;
            }
            if (min >= -EPSILON) {
                result.add(this);
                return null;
            }
            List<List<Vec3>> inside = new ArrayList<>();
            List<List<Vec3>> outside = new ArrayList<>();
            List<Vec3> cap = new ArrayList<>();
            for (List<Vec3> face : this.faces) {
                List<Vec3> inner = new ArrayList<>();
                List<Vec3> outer = new ArrayList<>();
                Vec3 previous = face.getLast();
                double before = distance(previous, origin, normal);
                for (Vec3 point : face) {
                    double after = distance(point, origin, normal);
                    if ((before > 0) != (after > 0)) {
                        Vec3 cross = previous.lerp(point, before / (before - after));
                        inner.add(cross);
                        outer.add(cross);
                        addCorner(cap, cross);
                    }
                    (after > 0 ? outer : inner).add(point);
                    before = after;
                    previous = point;
                }
                if (inner.size() >= 3) {
                    inside.add(inner);
                }
                if (outer.size() >= 3) {
                    outside.add(outer);
                }
            }
            // 交线端点按截面内的极角排序，两个子块共用闭合面，后续裁剪才能保留接缝。
            if (cap.size() >= 3) {
                Vec3 sum = Vec3.ZERO;
                for (Vec3 point : cap) {
                    sum = sum.add(point);
                }
                Vec3 center = sum.scale(1d / cap.size());
                Vec3 u = cap.getFirst().subtract(center).normalize();
                Vec3 v = normal.cross(u);
                cap.sort(Comparator.comparingDouble(p -> Math.atan2(distance(p, center, v), distance(p, center, u))));
                inside.add(cap);
                outside.add(cap);
            }
            result.add(new Solid(outside));
            return new Solid(inside);
        }

        private static double distance(Vec3 point, Vec3 origin, Vec3 normal) {
            return (point.x - origin.x) * normal.x + (point.y - origin.y) * normal.y + (point.z - origin.z) * normal.z;
        }

        private static void addCorner(List<Vec3> cap, Vec3 cross) {
            for (Vec3 point : cap) {
                if (point.distanceToSqr(cross) < EPSILON * EPSILON) {
                    return;
                }
            }
            cap.add(cross);
        }
    }
}
