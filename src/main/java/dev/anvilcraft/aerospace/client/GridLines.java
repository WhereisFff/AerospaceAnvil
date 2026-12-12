package dev.anvilcraft.aerospace.client;

import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.api.power.PowerComponentInfo;
import dev.dubhe.anvilcraft.api.power.PowerComponentType;
import dev.dubhe.anvilcraft.api.power.SimplePowerGrid;
import dev.dubhe.anvilcraft.client.renderer.Line;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** 分别缓存船内和岸上轮廓，绘制时投影顶点并检查船与船、船与岸之间的输电线。 */
public final class GridLines {
    private static final Map<SimplePowerGrid, Layout> CACHE = new WeakHashMap<>();
    private final Map<@Nullable SubLevel, SimplePowerGrid> sections = new HashMap<>();
    private final List<BlockPos> pending = new ArrayList<>();
    private final Level level;
    private final List<List<Pole>> transmitters = new ArrayList<>();
    private final Map<SubLevel, Pose3d> poses = new HashMap<>();
    private final List<Connection> connections = new ArrayList<>();
    private final Map<SubLevel, Pose3dc> renderPoses = new HashMap<>();
    private long lastTick = Long.MIN_VALUE;

    private GridLines(Level level, SimplePowerGrid grid) {
        this.level = level;
        Map<@Nullable SubLevel, List<PowerComponentInfo>> groups = new HashMap<>();
        var missing = new LongOpenHashSet();
        for (PowerComponentInfo info : grid.getPowerComponentInfoList()) {
            var pos = info.pos();
            SubLevel ship = Sable.HELPER.getContaining(level, pos);
            if (ship == null && Sable.HELPER.isInPlotGrid(level, pos.getX() >> 4, pos.getZ() >> 4)) {
                if (missing.add(ChunkPos.asLong(pos))) {
                    this.pending.add(pos);
                }
            } else {
                groups.computeIfAbsent(ship, ignored -> new ArrayList<>()).add(info);
            }
        }
        // 不把相隔数千万格的存储坐标和世界坐标放进同一份体素合并任务。
        for (var entry : groups.entrySet()) {
            var section = new SimplePowerGrid(grid.getId(), grid.getLevel(), entry.getValue().getFirst().pos(),
                entry.getValue(), grid.getGenerate(), grid.getConsume(), grid.isInfinitePower());
            section.rebuildTransmitterVisualLines(null);
            this.sections.put(entry.getKey(), section);
            var poles = entry.getValue().stream()
                .filter(info -> info.type() == PowerComponentType.TRANSMITTER)
                .map(info -> new Pole(entry.getKey(), info.pos(), new AABB(info.pos()).inflate(info.range())))
                .toList();
            if (!poles.isEmpty()) {
                this.transmitters.add(poles);
                if (entry.getKey() != null) {
                    this.poses.put(entry.getKey(), new Pose3d(entry.getKey().logicalPose()));
                }
            }
        }
    }

    public static List<PowerComponentInfo> aboard(Level level, SimplePowerGrid grid) {
        Layout layout = layout(level, grid);
        return layout == null ? List.of() : layout.aboard;
    }

    public static @Nullable GridLines moving(@Nullable Level level, SimplePowerGrid grid) {
        if (level == null) {
            return null;
        }
        Layout layout = layout(level, grid);
        if (layout == null || layout.aboard.isEmpty()) {
            return null;
        }
        if (layout.lines == null || !layout.lines.current()) {
            layout.clear();
            layout.lines = new GridLines(level, grid);
        }
        return layout.lines;
    }

    private static @Nullable Layout layout(Level level, SimplePowerGrid grid) {
        Layout layout = CACHE.get(grid);
        if (layout != null && layout.level.refersTo(level)) {
            return layout;
        }
        if (layout != null) {
            release(grid);
        }
        // 结构容器建立之前无法区分存储区和普通区块，不能把这次结果当作纯陆地电网。
        if (SubLevelContainer.getContainer(level) == null) {
            return null;
        }
        layout = new Layout(level, grid);
        CACHE.put(grid, layout);
        return layout;
    }

    private boolean current() {
        for (SubLevel frame : this.sections.keySet()) {
            if (frame != null && frame.isRemoved()) {
                return false;
            }
        }
        for (BlockPos pos : this.pending) {
            if (Sable.HELPER.getContaining(this.level, pos) != null) {
                return false;
            }
        }
        return true;
    }

    public static void release(SimplePowerGrid grid) {
        Layout layout = CACHE.remove(grid);
        if (layout != null) {
            layout.clear();
        }
    }

    public void request() {
        this.sections.values().forEach(SimplePowerGrid::requestGridOutline);
    }

    public List<Line> outlines(float partialTick) {
        List<Line> result = new ArrayList<>();
        for (var entry : this.sections.entrySet()) {
            Pose3dc pose = entry.getKey() == null ? null : pose(entry.getKey(), partialTick);
            for (Line line : entry.getValue().getPowerGridBoundLines()) {
                result.add(project(line, pose));
            }
        }
        return result;
    }

    public Set<Line> transmitters(float partialTick) {
        if (this.transmitters.isEmpty()) {
            return Set.of();
        }
        if (this.transmitters.size() > 1 && this.lastTick != this.level.getGameTime()) {
            boolean changed = this.lastTick == Long.MIN_VALUE;
            this.lastTick = this.level.getGameTime();
            for (var entry : this.poses.entrySet()) {
                var pose = entry.getKey().logicalPose();
                if (!ShipCoordinates.samePose(entry.getValue(), pose)) {
                    entry.getValue().set(pose);
                    changed = true;
                }
            }
            if (changed) {
                this.connect();
            }
        }
        // 同帧的所有线端点共享船体插值姿态，连接关系仍按逻辑刻判断。
        for (SubLevel ship : this.poses.keySet()) {
            this.renderPoses.put(ship, pose(ship, partialTick));
        }
        Set<Line> result = new HashSet<>();
        for (Connection link : this.connections) {
            Vec3 start = this.world(link.from);
            Vec3 end = this.world(link.to);
            if (start.distanceToSqr(end) > 1.0E-8) {
                result.add(new Line(start, end));
            }
        }
        for (var entry : this.sections.entrySet()) {
            Pose3dc pose = this.renderPoses.get(entry.getKey());
            for (Line line : entry.getValue().getPowerTransmitterLines()) {
                result.add(project(line, pose));
            }
        }
        return result;
    }

    private static Pose3dc pose(SubLevel ship, float partialTick) {
        return ship instanceof ClientSubLevelAccess client ? client.renderPose(partialTick) : ship.logicalPose();
    }

    private Vec3 world(Pole pole) {
        Pose3dc pose = this.renderPoses.get(pole.ship);
        Vec3 point = pole.pos.getCenter();
        return pose == null ? point : pose.transformPosition(point);
    }

    private void connect() {
        this.connections.clear();
        var chunks = new Long2ObjectOpenHashMap<List<Pole>>();
        Set<Pole> nearby = new HashSet<>();
        for (List<Pole> group : this.transmitters) {
            var additions = new Long2ObjectOpenHashMap<List<Pole>>();
            for (Pole pole : group) {
                var area = new StructureVolume(this.level, pole.pos, pole.bounds);
                nearby.clear();
                AABB bounds = area.worldBounds();
                for (int x = Mth.floor(bounds.minX) >> 4; x <= Mth.floor(bounds.maxX) >> 4; x++) {
                    for (int z = Mth.floor(bounds.minZ) >> 4; z <= Mth.floor(bounds.maxZ) >> 4; z++) {
                        long key = ChunkPos.asLong(x, z);
                        var candidates = chunks.get(key);
                        if (candidates != null) {
                            nearby.addAll(candidates);
                        }
                        additions.computeIfAbsent(key, ignored -> new ArrayList<>()).add(pole);
                    }
                }
                for (Pole other : nearby) {
                    if (area.intersects(other.bounds, other.ship)) {
                        this.connections.add(new Connection(pole, other));
                    }
                }
            }
            for (var entry : additions.long2ObjectEntrySet()) {
                chunks.computeIfAbsent(entry.getLongKey(), ignored -> new ArrayList<>()).addAll(entry.getValue());
            }
        }
    }

    private record Pole(@Nullable SubLevel ship, BlockPos pos, AABB bounds) {
    }

    private record Connection(Pole from, Pole to) {
    }

    private static final class Layout {
        private final WeakReference<Level> level;
        private final List<PowerComponentInfo> aboard;
        private @Nullable GridLines lines;

        private Layout(Level level, SimplePowerGrid grid) {
            this.level = new WeakReference<>(level);
            // 同步包替换整个电网快照，元件的存储坐标在快照存活期间不会改变。
            this.aboard = grid.getPowerComponentInfoList().stream().filter(info -> {
                var pos = info.pos();
                return Sable.HELPER.isInPlotGrid(level, pos.getX() >> 4, pos.getZ() >> 4);
            }).toList();
        }

        private void clear() {
            if (this.lines != null) {
                this.lines.sections.values().forEach(SimplePowerGrid::destroy);
                this.lines = null;
            }
        }
    }

    private static Line project(Line line, @Nullable Pose3dc pose) {
        return pose == null ? line : new Line(pose.transformPosition(line.start()), pose.transformPosition(line.end()), line.level());
    }
}
