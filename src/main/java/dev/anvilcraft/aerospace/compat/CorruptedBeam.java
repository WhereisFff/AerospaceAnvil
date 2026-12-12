package dev.anvilcraft.aerospace.compat;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * 按腐化信标的透明规则追踪各坐标系中的阻挡，保留信标局部向上的光束方向。
 */
public final class CorruptedBeam {
    private CorruptedBeam() {
    }

    public static OptionalInt height(Level level, BlockPos beacon) {
        Optional<Result> result = trace(level, beacon, false);
        return result.isPresent() ? OptionalInt.of(result.get().height()) : OptionalInt.empty();
    }

    public static Optional<Result> trace(Level level, BlockPos beacon, boolean finishProjection) {
        if (!finishProjection && !ShipCoordinates.hasShips(level)) {
            return Optional.empty();
        }
        SubLevel source = Sable.HELPER.getContaining(level, beacon);
        Vec3 localStart = beacon.getCenter().add(0, 0.5, 0);
        Vec3 localEnd = new Vec3(localStart.x, level.getMaxBuildHeight(), localStart.z);
        Vec3 start = source == null ? localStart : source.logicalPose().transformPosition(localStart);
        Vec3 end = source == null ? localEnd : source.logicalPose().transformPosition(localEnd);
        var structures = Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(start, end));
        boolean projected = source != null || structures.iterator().hasNext();
        if (!projected && !finishProjection) {
            return Optional.empty();
        }
        Vec3 nearest = end;
        Vec3 beaconCenter = source == null ? beacon.getCenter() : source.logicalPose().transformPosition(beacon.getCenter());
        BlockHitResult worldHit = traceFrame(level, BlockPos.containing(beaconCenter), start, end, null);
        if (worldHit != null) {
            nearest = worldHit.getLocation();
        }
        if (source != null) {
            nearest = traceShip(level, source, beaconCenter, start, end, nearest);
        }
        for (SubLevel structure : structures) {
            if (structure != source) {
                nearest = traceShip(level, structure, beaconCenter, start, end, nearest);
            }
        }
        Vec3 localHit = source == null ? nearest : source.logicalPose().transformPositionInverse(nearest);
        int height = Mth.clamp(Mth.floor(localHit.y + 1.0E-7), beacon.getY() + 1, level.getMaxBuildHeight());
        return Optional.of(new Result(height, projected));
    }

    private static Vec3 traceShip(Level level, SubLevel ship, Vec3 beacon, Vec3 start, Vec3 end, Vec3 nearest) {
        var pose = ship.logicalPose();
        var pos = BlockPos.containing(pose.transformPositionInverse(beacon));
        BlockHitResult hit = traceFrame(level, pos, pose.transformPositionInverse(start), pose.transformPositionInverse(end), ship);
        if (hit == null) {
            return nearest;
        }
        Vec3 world = pose.transformPosition(hit.getLocation());
        return world.distanceToSqr(start) < nearest.distanceToSqr(start) ? world : nearest;
    }

    /**
     * 在已确定的坐标系内追踪阻挡，跳过其他结构占用的存储区块。
     */
    public static @Nullable BlockHitResult traceFrame(
        Level level, BlockPos beacon, Vec3 start, Vec3 end, @Nullable SubLevel frame
    ) {
        // Sable 的 clip 会重建 ClipContext 并丢弃自定义透明规则，因此在每个已转换的坐标系内使用原版逐格射线。
        var blocks = new BeamBlocks(level, frame);
        return BlockGetter.traverseBlocks(start, end, blocks, (view, pos) -> {
            BlockState state = view.get(pos);
            if (state == null || state.is(Blocks.AIR) || state.getBeaconColorMultiplier(level, pos, beacon) != null
                || state.getLightBlock(level, pos) < 15 || state.is(Blocks.BEDROCK)) {
                return null;
            }
            return Shapes.block().clip(start, end, pos);
        }, view -> null);
    }

    /**
     * 区分本刻仍有结构参与与离开结构后的最后一次完整世界扫描。
     */
    public record Result(int height, boolean includesStructures) {
    }
}
