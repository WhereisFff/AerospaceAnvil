package dev.anvilcraft.aerospace.compat;

import dev.anvilcraft.aerospace.AerospaceAnvil;
import dev.dubhe.anvilcraft.api.power.DynamicPowerComponent;
import dev.dubhe.anvilcraft.api.power.IPowerComponent;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongConsumer;

/**
 * 根据船岸元件在物理空间的输电范围维护跨坐标系的连接，由铁砧工艺电网负责功率分配与储能。
 */
@EventBusSubscriber(modid = AerospaceAnvil.MOD_ID)
public final class ShipPowerLinks {
    private static final Map<ServerLevel, ShipPowerLinks> LEVELS = new HashMap<>();
    private final Map<IPowerComponent, SubLevel> ships = new HashMap<>();
    private final Set<DynamicPowerComponent> pendingLoads = new HashSet<>();
    private final Map<IPowerComponent, AABB> shoreBounds = new HashMap<>();
    private final Map<Long, Set<IPowerComponent>> shoreChunks = new HashMap<>();
    private final Map<SubLevel, Pose3d> poses = new HashMap<>();
    private final Map<Long, Map<SubLevel, List<IPowerComponent>>> movingChunks = new HashMap<>();
    private Map<IPowerComponent, Set<IPowerComponent>> neighbors = Map.of();
    private boolean changed;

    private ShipPowerLinks() {
    }

    public static void register(IPowerComponent component) {
        if (!(component.getCurrentLevel() instanceof ServerLevel level)) {
            return;
        }
        ShipPowerLinks links = LEVELS.computeIfAbsent(level, ignored -> new ShipPowerLinks());
        SubLevel ship = Sable.HELPER.getContaining(level, component.getPos());
        if (ship != null) {
            if (links.ships.put(component, ship) != ship) {
                links.changed = true;
            }
        } else if (!links.shoreBounds.containsKey(component)) {
            AABB bounds = component.getShape();
            links.shoreBounds.put(component, bounds);
            links.changed = true;
            chunks(bounds, key -> links.shoreChunks.computeIfAbsent(key, ignored -> new HashSet<>()).add(component));
        }
    }

    public static void unregister(IPowerComponent component) {
        ShipPowerLinks links = forLevel(component.getCurrentLevel());
        if (links == null) {
            return;
        }
        links.changed |= links.ships.remove(component) != null;
        AABB bounds = links.shoreBounds.remove(component);
        if (bounds != null) {
            links.changed = true;
            chunks(bounds, key -> {
                Set<IPowerComponent> chunk = links.shoreChunks.get(key);
                chunk.remove(component);
                if (chunk.isEmpty()) {
                    links.shoreChunks.remove(key);
                }
            });
        }
    }

    public static boolean touchesGrid(PowerGrid grid, IPowerComponent component) {
        ShipPowerLinks links = forLevel(grid.getLevel());
        if (links == null) {
            return false;
        }
        for (IPowerComponent neighbor : links.neighbors.getOrDefault(component, Set.of())) {
            if (neighbor.getGrid() == grid) {
                return true;
            }
        }
        return false;
    }

    public static boolean connected(IPowerComponent from, IPowerComponent to, boolean nativeOverlap) {
        Level level = from.getCurrentLevel();
        ShipPowerLinks links = forLevel(level);
        if (links == null || level == null) {
            return nativeOverlap;
        }
        if (links.neighbors.getOrDefault(from, Set.of()).contains(to)) {
            return true;
        }
        return nativeOverlap && (links.ships.isEmpty()
            || Sable.HELPER.getContaining(level, from.getPos()) == Sable.HELPER.getContaining(level, to.getPos()));
    }

    public static boolean acceptsNativeOverlap(PowerGrid grid, IPowerComponent component) {
        Level level = grid.getLevel();
        ShipPowerLinks links = forLevel(level);
        if (links == null || links.ships.isEmpty()) {
            return true;
        }
        SubLevel frame = Sable.HELPER.getContaining(level, component.getPos());
        AABB area = component.getShape();
        for (IPowerComponent other : grid.getComponents()) {
            if (area.intersects(other.getShape()) && Sable.HELPER.getContaining(level, other.getPos()) == frame) {
                return true;
            }
        }
        return false;
    }

    public static boolean covers(PowerGrid grid, Vec3 point) {
        ShipPowerLinks links = forLevel(grid.getLevel());
        if (links == null || links.ships.isEmpty()) {
            return false;
        }
        long key = ChunkPos.asLong(Mth.floor(point.x) >> 4, Mth.floor(point.z) >> 4);
        for (var entry : links.movingChunks.getOrDefault(key, Map.of()).entrySet()) {
            Vec3 local = ShipCoordinates.local(entry.getKey(), point);
            for (IPowerComponent component : entry.getValue()) {
                if (component.getGrid() == grid && component.getShape().contains(local)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean covers(PowerGrid grid, AABB box) {
        ShipPowerLinks links = forLevel(grid.getLevel());
        if (links == null || links.ships.isEmpty()) {
            return false;
        }
        int maxX = Mth.floor(box.maxX) >> 4;
        int maxZ = Mth.floor(box.maxZ) >> 4;
        for (int x = Mth.floor(box.minX) >> 4; x <= maxX; x++) {
            for (int z = Mth.floor(box.minZ) >> 4; z <= maxZ; z++) {
                var chunk = links.movingChunks.get(ChunkPos.asLong(x, z));
                if (chunk == null) {
                    continue;
                }
                for (List<IPowerComponent> components : chunk.values()) {
                    for (IPowerComponent component : components) {
                        if (component.getGrid() == grid && new StructureVolume(grid.getLevel(), component.getPos(),
                            component.getShape()).intersects(box, null)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    public static void refreshAll() {
        LEVELS.forEach((level, links) -> links.refresh(level));
    }

    public static void reconnectLoads() {
        LEVELS.forEach((level, links) -> {
            for (var load : links.pendingLoads) {
                if (load.getPowerGrid() == null && !load.getOwner().isRemoved() && load.getOwner().level() == level) {
                    PowerGrid.findPowerGridContains(level, load.boundingBox()).ifPresent(load::switchTo);
                }
            }
            links.pendingLoads.clear();
        });
    }

    private void refresh(ServerLevel level) {
        if (this.ships.isEmpty() && this.neighbors.isEmpty()) {
            this.poses.clear();
            this.movingChunks.clear();
            return;
        }
        if (this.changed) {
            Set<SubLevel> frames = new HashSet<>(this.ships.values());
            this.poses.keySet().retainAll(frames);
            for (SubLevel frame : frames) {
                this.poses.computeIfAbsent(frame, ignored -> new Pose3d(frame.logicalPose()));
            }
        }
        boolean dirty = this.changed;
        this.changed = false;
        for (var entry : this.poses.entrySet()) {
            SubLevel frame = entry.getKey();
            Pose3d pose = frame.logicalPose();
            Pose3d previous = entry.getValue();
            if (frame.isRemoved() || !previous.position().equals(pose.position()) || !previous.orientation().equals(pose.orientation())
                || !previous.rotationPoint().equals(pose.rotationPoint()) || !previous.scale().equals(pose.scale())) {
                previous.set(pose);
                dirty = true;
            }
        }
        if (!dirty) {
            return;
        }
        Map<IPowerComponent, Set<IPowerComponent>> next = new HashMap<>();
        this.movingChunks.clear();
        List<IPowerComponent> unloaded = new ArrayList<>();
        for (var entry : this.ships.entrySet()) {
            IPowerComponent component = entry.getKey();
            if (entry.getValue().isRemoved() || component instanceof BlockEntity entity && entity.isRemoved()) {
                unloaded.add(component);
                continue;
            }
            SubLevel owner = entry.getValue();
            StructureVolume area = new StructureVolume(level, component.getPos(), component.getShape());
            Set<IPowerComponent> nearby = new HashSet<>();
            // 只与先登记的其他船比较，每对元件只做一次精确相交检查。
            chunks(area.worldBounds(), key -> {
                nearby.addAll(this.shoreChunks.getOrDefault(key, Set.of()));
                var chunk = this.movingChunks.computeIfAbsent(key, ignored -> new HashMap<>());
                chunk.forEach((frame, components) -> {
                    if (frame != owner) {
                        nearby.addAll(components);
                    }
                });
                chunk.computeIfAbsent(owner, ignored -> new ArrayList<>()).add(component);
            });
            for (IPowerComponent other : nearby) {
                if (area.intersects(other.getShape(), this.ships.get(other))) {
                    next.computeIfAbsent(component, ignored -> new HashSet<>()).add(other);
                    next.computeIfAbsent(other, ignored -> new HashSet<>()).add(component);
                }
            }
        }
        Map<IPowerComponent, Set<IPowerComponent>> previousLinks = this.neighbors;
        this.neighbors = next;
        for (IPowerComponent component : unloaded) {
            this.ships.remove(component);
            this.changed = true;
            PowerGrid.removeComponent(component);
        }
        // 先让旧图按上游规则拆分，再把移动端加入当前仍相交的网，避免在同一电力刻重复结算。
        Map<PowerGrid, List<IPowerComponent>> grids = new HashMap<>();
        for (IPowerComponent component : this.ships.keySet()) {
            if (next.getOrDefault(component, Set.of()).equals(previousLinks.getOrDefault(component, Set.of()))) {
                continue;
            }
            PowerGrid grid = component.getGrid();
            if (grid != null) {
                grids.computeIfAbsent(grid, ignored -> new ArrayList<>()).add(component);
            }
        }
        for (var entry : grids.entrySet()) {
            IPowerComponent[] components = entry.getValue().toArray(IPowerComponent[]::new);
            this.pendingLoads.addAll(entry.getKey().getDynamicComponents());
            entry.getKey().remove(components);
            PowerGrid.addComponent(components);
        }
    }

    private static void chunks(AABB bounds, LongConsumer consumer) {
        int maxX = Mth.floor(bounds.maxX) >> 4;
        int maxZ = Mth.floor(bounds.maxZ) >> 4;
        for (int x = Mth.floor(bounds.minX) >> 4; x <= maxX; x++) {
            for (int z = Mth.floor(bounds.minZ) >> 4; z <= maxZ; z++) {
                consumer.accept(ChunkPos.asLong(x, z));
            }
        }
    }

    private static @Nullable ShipPowerLinks forLevel(@Nullable Level level) {
        return level instanceof ServerLevel server ? LEVELS.get(server) : null;
    }

    public static void clear() {
        LEVELS.clear();
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            LEVELS.remove(level);
        }
    }
}
