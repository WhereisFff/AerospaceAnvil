package dev.anvilcraft.aerospace.compat;

import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.block.LensBlock;
import dev.dubhe.anvilcraft.block.cfa.CelestialForgingAnvilPortalBlock;
import dev.dubhe.anvilcraft.block.state.LensType;
import dev.dubhe.anvilcraft.init.block.ModBlockTags;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import org.jspecify.annotations.Nullable;

/** 在世界与相交的船体中追踪同一束激光，返回接收方的方块位置和入射方向。 */
public final class LaserBeam {
    private static final double HALF_WIDTH = 1d / 16;

    private LaserBeam() {
    }

    public static @Nullable Hit trace(
        Level level, BlockPos origin, Direction direction, int length, boolean gamma, float partialTick, @Nullable BlockPos syncedTarget
    ) {
        // 客户端的上一目标可能已经随船移走，下一次同步前仍需限制光束的显示长度。
        boolean waiting = syncedTarget != null && Sable.HELPER.isInPlotGrid(level, syncedTarget.getX() >> 4, syncedTarget.getZ() >> 4);
        if (!waiting && !ShipCoordinates.hasShips(level)) {
            return null;
        }
        SubLevel source = Sable.HELPER.getContaining(level, origin);
        Vec3 start = origin.getCenter();
        BlockPos limit = origin.relative(direction, length);
        Vec3 end = limit.getCenter();
        Vec3 forward = Vec3.atLowerCornerOf(direction.getNormal());
        Vec3 u = direction.getAxis() == Direction.Axis.Y ? new Vec3(HALF_WIDTH, 0, 0) : new Vec3(0, HALF_WIDTH, 0);
        Vec3 v = forward.cross(u);
        if (source != null) {
            Pose3dc pose = pose(source, partialTick);
            start = pose.transformPosition(start);
            end = pose.transformPosition(end);
            u = pose.transformNormal(u);
            v = pose.transformNormal(v);
        }
        Vec3 margin = extent(u, v);
        var ships = Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(new AABB(start, end).inflate(margin.x, margin.y, margin.z)));
        if (source == null && !waiting && !ships.iterator().hasNext()) {
            return null;
        }
        Hit nearest = traceFrame(level, origin, start, end, u, v, gamma, null, partialTick, null);
        if (source != null) {
            // 高速船在当前渲染帧的位置可能落在逻辑刻查询范围之外，本船始终参与遮挡。
            nearest = traceFrame(level, origin, start, end, u, v, gamma, source, partialTick, nearest);
        }
        for (SubLevel ship : ships) {
            if (ship != source && !ship.isRemoved()) {
                nearest = traceFrame(level, origin, start, end, u, v, gamma, ship, partialTick, nearest);
            }
        }
        return nearest != null ? nearest : new Hit(start, end, limit, direction, false, u, v);
    }

    private static Pose3dc pose(SubLevel ship, float partialTick) {
        return partialTick >= 0 && ship instanceof ClientSubLevelAccess client ? client.renderPose(partialTick) : ship.logicalPose();
    }

    private static @Nullable Hit traceFrame(
        Level level, BlockPos origin, Vec3 start, Vec3 end, Vec3 u, Vec3 v, boolean gamma, @Nullable SubLevel ship,
        float partialTick, @Nullable Hit nearest
    ) {
        Pose3dc pose = ship == null ? null : pose(ship, partialTick);
        Vec3 from = pose == null ? start : pose.transformPositionInverse(start);
        Vec3 to = pose == null ? end : pose.transformPositionInverse(end);
        Vec3 localU = pose == null ? u : pose.transformNormalInverse(u);
        Vec3 localV = pose == null ? v : pose.transformNormalInverse(v);
        Vec3 travel = to.subtract(from);
        var blocks = new BeamBlocks(level, ship);
        Vec3 margin = extent(localU, localV);
        int steps = Math.max(1, Mth.ceil(Math.max(Math.abs(travel.x), Math.max(Math.abs(travel.y), Math.abs(travel.z)))));
        // 保留整条射线的步长和入射方向，只截断已经被更近目标遮住的尾段。
        int last = nearest == null ? steps : Math.min(steps, Mth.ceil(steps * start.distanceTo(nearest.end) / start.distanceTo(end)) + 1);
        var previousMin = new BlockPos.MutableBlockPos();
        var previousMax = new BlockPos.MutableBlockPos();
        var pos = new BlockPos.MutableBlockPos();
        double prevX = from.x;
        double prevY = from.y;
        double prevZ = from.z;
        Sweep sweep = null;
        BlockPos target = null;
        for (int step = 1; step <= last; step++) {
            double fraction = (double) step / steps;
            double nextX = from.x + travel.x * fraction;
            double nextY = from.y + travel.y * fraction;
            double nextZ = from.z + travel.z * fraction;
            int minX = Mth.floor(Math.min(prevX, nextX) - margin.x);
            int minY = Mth.floor(Math.min(prevY, nextY) - margin.y);
            int minZ = Mth.floor(Math.min(prevZ, nextZ) - margin.z);
            int maxX = Mth.floor(Math.max(prevX, nextX) + margin.x);
            int maxY = Mth.floor(Math.max(prevY, nextY) + margin.y);
            int maxZ = Mth.floor(Math.max(prevZ, nextZ) + margin.z);
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int x = minX; x <= maxX; x++) {
                        // 直线在三个轴上都单调移动，同一格只会出现在连续的几段中。
                        if (step > 1 && x >= previousMin.getX() && x <= previousMax.getX()
                            && y >= previousMin.getY() && y <= previousMax.getY() && z >= previousMin.getZ() && z <= previousMax.getZ()) {
                            continue;
                        }
                        pos.set(x, y, z);
                        if (pos.equals(origin)) {
                            continue;
                        }
                        BlockState state = blocks.get(pos);
                        if (state == null || state.isAir()) {
                            continue;
                        }
                        if (sweep == null) {
                            sweep = new Sweep(from, travel, localU, localV);
                        }
                        if (sweep.check(pos, blockingShape(level, origin, pos, state, sweep.direction, gamma))) {
                            target = pos.immutable();
                        }
                    }
                }
            }
            if (target != null && sweep != null && sweep.first <= fraction) {
                break;
            }
            previousMin.set(minX, minY, minZ);
            previousMax.set(maxX, maxY, maxZ);
            prevX = nextX;
            prevY = nextY;
            prevZ = nextZ;
        }
        if (target == null || sweep == null) {
            return nearest;
        }
        Vec3 hit = start.lerp(end, sweep.first);
        return nearest != null && start.distanceToSqr(nearest.end) <= start.distanceToSqr(hit) ? nearest
            : new Hit(start, hit, target, sweep.incoming, true, u, v);
    }

    private static Vec3 extent(Vec3 u, Vec3 v) {
        return new Vec3(Math.abs(u.x) + Math.abs(v.x), Math.abs(u.y) + Math.abs(v.y), Math.abs(u.z) + Math.abs(v.z));
    }

    private static VoxelShape blockingShape(
        Level level, BlockPos origin, BlockPos pos, BlockState state, Direction direction, boolean gamma
    ) {
        if (gamma) {
            return state.is(BlockTags.REPLACEABLE) ? Shapes.empty() : Shapes.block();
        }
        if (state.getBlock() instanceof CelestialForgingAnvilPortalBlock
            && level.getBlockState(origin).getBlock() instanceof CelestialForgingAnvilPortalBlock) {
            // 锻星砧传送门互相对接时会接收穿过开口的光束。
            return Shapes.block();
        }
        if (state.is(BlockTags.REPLACEABLE) || state.is(ModBlockTags.LASER_CAN_PASS_THROUGH)
            || state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES)
            || state.getBlock() instanceof LensBlock && state.getValue(LensBlock.TYPE) == LensType.NONE
            && state.getValue(LensBlock.AXIS) == direction.getAxis()) {
            return Shapes.empty();
        }
        return AnvilCraft.CONFIG.equipment.laserImpactChecking ? state.getCollisionShape(level, pos) : Shapes.block();
    }

    private static final class Sweep {
        private final Vec3 from;
        private final Direction direction;
        private final Vec3[] axes;
        private final double[] speeds;
        private final double[] radii;
        private double first = 1;
        private Direction incoming;

        private Sweep(Vec3 from, Vec3 travel, Vec3 u, Vec3 v) {
            this.from = from;
            this.direction = Direction.getNearest(travel.x, travel.y, travel.z);
            this.incoming = this.direction;
            Vec3 x = new Vec3(1, 0, 0);
            Vec3 y = new Vec3(0, 1, 0);
            Vec3 z = new Vec3(0, 0, 1);
            // 方块盒的三个面法线、束截面法线和两者边的叉积是完整的分离轴。
            this.axes = new Vec3[]{x, y, z, u.cross(v), x.cross(u), y.cross(u), z.cross(u), x.cross(v), y.cross(v), z.cross(v)};
            this.speeds = new double[this.axes.length];
            this.radii = new double[this.axes.length];
            for (int i = 0; i < this.axes.length; i++) {
                Vec3 axis = this.axes[i];
                this.speeds[i] = travel.dot(axis);
                this.radii[i] = Math.abs(u.dot(axis)) + Math.abs(v.dot(axis));
            }
        }

        private boolean check(BlockPos pos, VoxelShape shape) {
            if (shape == Shapes.block()) {
                return this.check(new AABB(pos));
            }
            boolean hit = false;
            if (!shape.isEmpty()) {
                for (AABB box : shape.toAabbs()) {
                    hit |= this.check(box.move(pos));
                }
            }
            return hit;
        }

        private boolean check(AABB box) {
            Vec3 distance = box.getCenter().subtract(this.from);
            double enter = 0;
            double leave = this.first;
            Direction face = this.direction;
            for (int i = 0; i < this.axes.length; i++) {
                Vec3 axis = this.axes[i];
                if (axis.lengthSqr() < 1.0E-24) {
                    continue;
                }
                double radius = this.radii[i] + 0.5 * (Math.abs(axis.x) * box.getXsize()
                    + Math.abs(axis.y) * box.getYsize() + Math.abs(axis.z) * box.getZsize());
                double center = distance.dot(axis);
                double speed = this.speeds[i];
                if (Math.abs(speed) < 1.0E-12) {
                    if (Math.abs(center) >= radius) {
                        return false;
                    }
                    continue;
                }
                double t0 = (center - radius) / speed;
                double t1 = (center + radius) / speed;
                double near = Math.min(t0, t1);
                if (near > enter) {
                    enter = near;
                    Direction normal = Direction.getNearest(axis.x, axis.y, axis.z);
                    face = speed > 0 ? normal : normal.getOpposite();
                }
                leave = Math.min(leave, Math.max(t0, t1));
                if (enter >= leave) {
                    return false;
                }
            }
            this.first = enter;
            this.incoming = face;
            return true;
        }
    }

    /** 命中位置供方块查询，世界线段供粒子、实体和客户端渲染使用。 */
    public record Hit(Vec3 start, Vec3 end, BlockPos target, Direction incoming, boolean blocked, Vec3 u, Vec3 v) {
        public AABB bounds() {
            Vec3 margin = extent(this.u, this.v);
            return new AABB(this.start, this.end).inflate(margin.x, margin.y, margin.z);
        }

        public boolean crosses(Entity entity) {
            SubLevel frame = Sable.HELPER.getContaining(entity);
            Vec3 from = frame == null ? this.start : frame.logicalPose().transformPositionInverse(this.start);
            Vec3 to = frame == null ? this.end : frame.logicalPose().transformPositionInverse(this.end);
            Vec3 localU = frame == null ? this.u : frame.logicalPose().transformNormalInverse(this.u);
            Vec3 localV = frame == null ? this.v : frame.logicalPose().transformNormalInverse(this.v);
            return new Sweep(from, to.subtract(from), localU, localV).check(entity.getBoundingBox());
        }
    }
}
