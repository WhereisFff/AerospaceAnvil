package dev.anvilcraft.aerospace.compat;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 在一次查询中复用机器和候选结构的姿态。任一结构移动后，下一次查询须重新创建范围。
 */
public final class StructureVolume {
    private final Level level;
    private final @Nullable SubLevel source;
    private final AABB localBounds;
    private @Nullable AABB worldBounds;
    private @Nullable Geometry geometry;

    public StructureVolume(Level level, BlockPos origin, AABB bounds) {
        this(level, bounds, Sable.HELPER.getContaining(level, origin));
    }

    StructureVolume(Level level, AABB bounds, @Nullable SubLevel source) {
        this.level = level;
        this.source = source;
        this.localBounds = bounds;
    }

    public <T extends Entity> List<T> filter(List<T> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        if (entities.size() == 1) {
            T entity = entities.getFirst();
            return this.intersects(entity) ? List.of(entity) : List.of();
        }
        return entities.stream().filter(this::intersects).distinct().toList();
    }

    public boolean touchesBlock(Entity entity, BlockPos pos) {
        return this.touchesShape(this.level.getBlockState(pos).getCollisionShape(this.level, pos, CollisionContext.of(entity)), pos);
    }

    public boolean touchesShape(VoxelShape shape, BlockPos pos) {
        SubLevel frame = Sable.HELPER.getContaining(this.level, pos);
        for (AABB part : shape.toAabbs()) {
            if (this.intersects(part.move(pos), frame)) {
                return true;
            }
        }
        return false;
    }

    public Iterable<BlockPos> blocks() {
        return this.blocks(true);
    }

    public Iterable<BlockPos> blocks(boolean includeWorld) {
        return this.blocks(includeWorld, pos -> true);
    }

    /** 在计算旋转方块的相交范围前筛掉无关方块。筛选函数接收循环复用的坐标。 */
    public Iterable<BlockPos> blocks(boolean includeWorld, Predicate<BlockPos> matches) {
        AABB world = this.worldBounds();
        List<BlockPos> result = new ArrayList<>();
        if (includeWorld) {
            this.collectBlocks(null, world, matches, result);
        }
        if (this.source != null) {
            this.collectBlocks(this.source, this.localBounds, matches, result);
        }
        for (SubLevel subLevel : Sable.HELPER.getAllIntersecting(this.level, new BoundingBox3d(world))) {
            if (subLevel != this.source) {
                AABB local = new BoundingBox3d(world).transformInverse(subLevel.logicalPose()).toMojang();
                this.collectBlocks(subLevel, local, matches, result);
            }
        }
        return result;
    }

    @Nullable BlockPos firstBlockCollision(Entity entity) {
        AABB world = this.worldBounds();
        BlockPos hit = this.firstBlockCollision(entity, world, null);
        if (hit != null) {
            return hit;
        }
        for (SubLevel frame : Sable.HELPER.getAllIntersecting(this.level, new BoundingBox3d(world))) {
            AABB local = new BoundingBox3d(world).transformInverse(frame.logicalPose()).toMojang();
            hit = this.firstBlockCollision(entity, local, frame);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    private @Nullable BlockPos firstBlockCollision(Entity entity, AABB bounds, @Nullable SubLevel frame) {
        var collisions = new BlockCollisions<>(this.level, entity, bounds, false,
            (pos, shape) -> Map.entry(pos.immutable(), shape));
        while (collisions.hasNext()) {
            var block = collisions.next();
            for (AABB part : block.getValue().toAabbs()) {
                if (this.intersects(part, frame)) {
                    return block.getKey();
                }
            }
        }
        return null;
    }

    private void collectBlocks(@Nullable SubLevel frame, AABB bounds, Predicate<BlockPos> matches, List<BlockPos> result) {
        long lastChunk = ChunkPos.INVALID_CHUNK_POS;
        boolean loaded = false;
        for (BlockPos pos : BlockPos.betweenClosed(
            Mth.floor(bounds.minX), Mth.floor(bounds.minY), Mth.floor(bounds.minZ),
            Mth.ceil(bounds.maxX) - 1, Mth.ceil(bounds.maxY) - 1, Mth.ceil(bounds.maxZ) - 1
        )) {
            // 存储区按区块划分。每个方块只属于一个坐标系，逐区块校验即可排除相邻船和重复坐标。
            long chunk = ChunkPos.asLong(pos);
            if (lastChunk != chunk) {
                lastChunk = chunk;
                loaded = Sable.HELPER.getContaining(this.level, pos) == frame && this.level.hasChunkAt(pos);
            }
            if (loaded && matches.test(pos) && (frame == this.source || this.geometry(frame).intersects(pos))) {
                result.add(pos.immutable());
            }
        }
    }

    public AABB worldBounds() {
        if (this.source == null) {
            return this.localBounds;
        }
        if (this.worldBounds == null) {
            this.worldBounds = new BoundingBox3d(this.localBounds).transform(this.source.logicalPose()).toMojang();
        }
        return this.worldBounds;
    }

    public boolean intersects(Entity entity) {
        return this.intersects(entity.getBoundingBox(), Sable.HELPER.getContaining(entity));
    }

    public boolean intersects(AABB bounds, @Nullable SubLevel frame) {
        if (frame == this.source) {
            return this.localBounds.intersects(bounds);
        }
        return this.geometry(frame).intersects(bounds);
    }

    private Geometry geometry(@Nullable SubLevel frame) {
        if (this.geometry == null || this.geometry.frame != frame) {
            this.geometry = new Geometry(this.localBounds, this.source, frame);
        }
        return this.geometry;
    }

    private static final class Geometry {
        private static final Vec3 X = new Vec3(1, 0, 0);
        private static final Vec3 Y = new Vec3(0, 1, 0);
        private static final Vec3 Z = new Vec3(0, 0, 1);
        private final @Nullable SubLevel frame;
        private final Vec3 pivot;
        private final Vec3 center;
        private final Vec3[] axes;
        private final double[] radii;
        private final double[] blockRadii;
        private final int count;

        private Geometry(AABB bounds, @Nullable SubLevel source, @Nullable SubLevel frame) {
            this.frame = frame;
            Vec3 world = ShipCoordinates.world(source, bounds.getCenter());
            if (frame == null) {
                this.pivot = Vec3.ZERO;
                this.center = world;
            } else {
                // 保留相对旋转中心的偏移，避免把格内小数加到数千万格的存储坐标后再相减。
                var pose = frame.logicalPose();
                var origin = pose.position();
                var local = pose.rotationPoint();
                this.pivot = new Vec3(local.x(), local.y(), local.z());
                this.center = pose.transformNormalInverse(world.subtract(origin.x(), origin.y(), origin.z()));
            }
            Vec3 x = ShipCoordinates.direction(source, frame, X);
            Vec3 y = ShipCoordinates.direction(source, frame, Y);
            Vec3 z = ShipCoordinates.direction(source, frame, Z);
            // 同一坐标系内的候选盒共用六个面法线和九个边叉积，只需比较投影区间，无需求碰撞位移。
            this.axes = new Vec3[]{X, Y, Z, y.cross(z), z.cross(x), x.cross(y),
                X.cross(x), X.cross(y), X.cross(z), Y.cross(x), Y.cross(y), Y.cross(z), Z.cross(x), Z.cross(y), Z.cross(z)};
            this.radii = new double[this.axes.length];
            this.blockRadii = new double[this.axes.length];
            int index = 0;
            for (Vec3 axis : this.axes) {
                if (axis.lengthSqr() < 1.0E-24) {
                    continue;
                }
                this.axes[index] = axis;
                this.radii[index] = 0.5 * (Math.abs(axis.dot(x)) * bounds.getXsize() + Math.abs(axis.dot(y)) * bounds.getYsize()
                    + Math.abs(axis.dot(z)) * bounds.getZsize());
                this.blockRadii[index] = this.radius(index, 0.5, 0.5, 0.5);
                index++;
            }
            this.count = index;
        }

        private boolean intersects(BlockPos pos) {
            double x = pos.getX() + 0.5 - this.pivot.x - this.center.x;
            double y = pos.getY() + 0.5 - this.pivot.y - this.center.y;
            double z = pos.getZ() + 0.5 - this.pivot.z - this.center.z;
            for (int i = 0; i < this.count; i++) {
                Vec3 axis = this.axes[i];
                if (Math.abs(x * axis.x + y * axis.y + z * axis.z) >= this.blockRadii[i]) {
                    return false;
                }
            }
            return true;
        }

        private boolean intersects(AABB box) {
            Vec3 delta = box.getCenter().subtract(this.pivot).subtract(this.center);
            for (int i = 0; i < this.count; i++) {
                if (Math.abs(this.axes[i].dot(delta)) >= this.radius(i, box.getXsize() / 2, box.getYsize() / 2, box.getZsize() / 2)) {
                    return false;
                }
            }
            return true;
        }

        private double radius(int index, double halfX, double halfY, double halfZ) {
            Vec3 axis = this.axes[index];
            double radius = this.radii[index] + Math.abs(axis.x) * halfX + Math.abs(axis.y) * halfY + Math.abs(axis.z) * halfZ;
            // 直角转动会在零分量上留下舍入误差，贴面的方块没有相交体积。
            return radius - 8 * Math.ulp(radius);
        }
    }
}
