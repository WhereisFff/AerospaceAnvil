package dev.anvilcraft.aerospace.client;

import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.api.power.PowerComponentInfo;
import dev.dubhe.anvilcraft.api.power.PowerComponentType;
import dev.dubhe.anvilcraft.api.power.SimplePowerGrid;
import dev.dubhe.anvilcraft.client.renderer.Line;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** 分别缓存船内和岸上轮廓，绘制时投影顶点并检查船与船、船与岸之间的输电线。 */
public final class GridLines {
    private static final Map<SimplePowerGrid, GridLines> CACHE = new WeakHashMap<>();
    private final Map<@Nullable SubLevel, SimplePowerGrid> sections = new HashMap<>();
    private final List<PowerComponentInfo> pending = new ArrayList<>();
    private final Level level;
    private final List<List<PowerComponentInfo>> transmitters = new ArrayList<>();
    private final Set<Line> connections = new HashSet<>();
    private long lastTick = Long.MIN_VALUE;

    private GridLines(Level level, SimplePowerGrid grid) {
        this.level = level;
        Map<@Nullable SubLevel, List<PowerComponentInfo>> groups = new HashMap<>();
        for (PowerComponentInfo info : grid.getPowerComponentInfoList()) {
            var pos = info.pos();
            SubLevel ship = Sable.HELPER.getContaining(level, pos);
            if (ship == null && Sable.HELPER.isInPlotGrid(level, pos.getX() >> 4, pos.getZ() >> 4)) {
                this.pending.add(info);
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
            this.transmitters.add(entry.getValue().stream().filter(pole -> pole.type() == PowerComponentType.TRANSMITTER).toList());
        }
    }

    public static @Nullable GridLines moving(SimplePowerGrid grid) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        GridLines lines = CACHE.get(grid);
        if (lines != null && lines.current(level)) {
            return lines;
        }
        if (lines != null) {
            release(grid);
        }
        for (var info : grid.getPowerComponentInfoList()) {
            var pos = info.pos();
            if (Sable.HELPER.isInPlotGrid(level, pos.getX() >> 4, pos.getZ() >> 4)) {
                lines = new GridLines(level, grid);
                CACHE.put(grid, lines);
                return lines;
            }
        }
        return null;
    }

    private boolean current(Level current) {
        if (current != this.level) {
            return false;
        }
        for (SubLevel frame : this.sections.keySet()) {
            if (frame != null && frame.isRemoved()) {
                return false;
            }
        }
        for (var info : this.pending) {
            if (Sable.HELPER.getContaining(current, info.pos()) != null) {
                return false;
            }
        }
        return true;
    }

    public static void release(SimplePowerGrid grid) {
        GridLines lines = CACHE.remove(grid);
        if (lines != null) {
            lines.sections.values().forEach(SimplePowerGrid::destroy);
        }
    }

    public void request() {
        this.sections.values().forEach(SimplePowerGrid::requestGridOutline);
    }

    public List<Line> outlines() {
        List<Line> result = new ArrayList<>();
        for (SimplePowerGrid part : this.sections.values()) {
            Pose3dc pose = ShipRender.pose(this.level, part.getPos().getCenter());
            for (Line line : part.getPowerGridBoundLines()) {
                result.add(project(line, pose));
            }
        }
        return result;
    }

    public Set<Line> transmitters() {
        Set<Line> result = new HashSet<>();
        if (this.sections.size() > 1 && this.lastTick != this.level.getGameTime()) {
            this.lastTick = this.level.getGameTime();
            this.connect();
        }
        for (Line link : this.connections) {
            Vec3 start = ShipRender.world(this.level, link.start());
            Vec3 end = ShipRender.world(this.level, link.end());
            if (start.distanceToSqr(end) > 1.0E-8) {
                result.add(new Line(start, end));
            }
        }
        for (SimplePowerGrid part : this.sections.values()) {
            Pose3dc pose = ShipRender.pose(this.level, part.getPos().getCenter());
            for (Line line : part.getPowerTransmitterLines()) {
                result.add(project(line, pose));
            }
        }
        return result;
    }

    private void connect() {
        this.connections.clear();
        Map<Long, List<PowerComponentInfo>> chunks = new HashMap<>();
        for (List<PowerComponentInfo> group : this.transmitters) {
            Map<Long, List<PowerComponentInfo>> additions = new HashMap<>();
            for (PowerComponentInfo pole : group) {
                var area = new StructureVolume(this.level, pole.pos(), new AABB(pole.pos()).inflate(pole.range()));
                Set<PowerComponentInfo> nearby = new HashSet<>();
                AABB bounds = area.worldBounds();
                for (int x = Mth.floor(bounds.minX) >> 4; x <= Mth.floor(bounds.maxX) >> 4; x++) {
                    for (int z = Mth.floor(bounds.minZ) >> 4; z <= Mth.floor(bounds.maxZ) >> 4; z++) {
                        long key = ChunkPos.asLong(x, z);
                        nearby.addAll(chunks.getOrDefault(key, List.of()));
                        additions.computeIfAbsent(key, ignored -> new ArrayList<>()).add(pole);
                    }
                }
                for (PowerComponentInfo other : nearby) {
                    SubLevel frame = Sable.HELPER.getContaining(this.level, other.pos());
                    if (area.intersects(new AABB(other.pos()).inflate(other.range()), frame)) {
                        this.connections.add(new Line(pole.pos().getCenter(), other.pos().getCenter()));
                    }
                }
            }
            additions.forEach((key, poles) -> chunks.computeIfAbsent(key, ignored -> new ArrayList<>()).addAll(poles));
        }
    }

    private static Line project(Line line, @Nullable Pose3dc pose) {
        return pose == null ? line : new Line(pose.transformPosition(line.start()), pose.transformPosition(line.end()), line.level());
    }
}
