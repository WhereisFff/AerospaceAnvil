package dev.anvilcraft.aerospace.compat;

import dev.anvilcraft.aerospace.AerospaceAnvil;
import dev.dubhe.anvilcraft.api.power.DynamicPowerComponent;
import dev.dubhe.anvilcraft.api.power.IPowerComponent;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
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
import org.joml.Matrix4d;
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
    private final Map<IPowerComponent, SubLevel> detached = new HashMap<>();
    private final Set<DynamicPowerComponent> pendingLoads = new HashSet<>();
    private final Map<IPowerComponent, AABB> shoreBounds = new HashMap<>();
    private final Long2ObjectOpenHashMap<Set<IPowerComponent>> shoreChunks = new Long2ObjectOpenHashMap<>();
    private final Map<SubLevel, Frame> frames = new HashMap<>();
    private Frame[] indexed = new Frame[0];
    private final Long2ObjectOpenHashMap<Map<SubLevel, List<IPowerComponent>>> movingChunks = new Long2ObjectOpenHashMap<>();
    private Map<IPowerComponent, Set<IPowerComponent>> neighbors = new HashMap<>();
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
                // 拆网与并网会在同一电力刻重新登记同一元件，只需更新原船的范围。
                Frame frame = links.frames.get(ship);
                if (links.detached.remove(component) == ship && frame != null) {
                    frame.changed = true;
                } else {
                    links.changed = true;
                }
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
        SubLevel ship = links.ships.remove(component);
        if (ship != null) {
            links.detached.put(component, ship);
        }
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
        Set<IPowerComponent> neighbors = links.neighbors.get(component);
        if (neighbors == null) {
            return false;
        }
        for (IPowerComponent neighbor : neighbors) {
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
        Set<IPowerComponent> neighbors = links.neighbors.get(from);
        if (neighbors != null && neighbors.contains(to)) {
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
        var chunk = links.movingChunks.get(key);
        if (chunk == null) {
            return false;
        }
        for (var entry : chunk.entrySet()) {
            Vec3 local = null;
            for (IPowerComponent component : entry.getValue()) {
                if (component.getGrid() != grid || component instanceof BlockEntity entity && entity.isRemoved()) {
                    continue;
                }
                if (local == null) {
                    local = ShipCoordinates.local(entry.getKey(), point);
                }
                if (component.getShape().contains(local)) {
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
        StructureVolume area = null;
        int maxX = Mth.floor(box.maxX) >> 4;
        int maxZ = Mth.floor(box.maxZ) >> 4;
        for (int x = Mth.floor(box.minX) >> 4; x <= maxX; x++) {
            for (int z = Mth.floor(box.minZ) >> 4; z <= maxZ; z++) {
                var chunk = links.movingChunks.get(ChunkPos.asLong(x, z));
                if (chunk == null) {
                    continue;
                }
                for (var entry : chunk.entrySet()) {
                    for (IPowerComponent component : entry.getValue()) {
                        if (component.getGrid() != grid || component instanceof BlockEntity entity && entity.isRemoved()) {
                            continue;
                        }
                        if (area == null) {
                            area = new StructureVolume(grid.getLevel(), box, null);
                        }
                        if (area.intersects(component.getShape(), entry.getKey())) {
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
        if (!this.detached.isEmpty()) {
            this.changed = true;
            this.detached.clear();
        }
        if (this.ships.isEmpty()) {
            if (this.indexed.length == 0) {
                return;
            }
            this.frames.clear();
            this.indexed = new Frame[0];
            this.neighbors.clear();
            this.movingChunks.clear();
            this.changed = false;
            return;
        }
        List<Frame> moving = this.movingFrames();
        if (moving.isEmpty()) {
            return;
        }
        this.refreshLinks(level, moving);
    }

    private List<Frame> movingFrames() {
        if (this.changed) {
            this.frames.clear();
            this.ships.forEach((component, ship) -> this.frames.computeIfAbsent(ship, Frame::new).components.add(component));
            this.indexed = this.frames.values().toArray(Frame[]::new);
            this.changed = false;
            return List.of(this.indexed);
        }
        List<Frame> moving = List.of();
        for (Frame frame : this.indexed) {
            if (frame.moved()) {
                if (moving.isEmpty()) {
                    moving = new ArrayList<>();
                }
                moving.add(frame);
            }
        }
        return moving;
    }

    private void refreshLinks(ServerLevel level, List<Frame> moving) {
        // 先移除所有移动船的旧范围，随后每艘船只需与静止船及已更新的船比较。
        boolean rebuild = moving.size() == this.frames.size();
        if (rebuild) {
            this.movingChunks.clear();
        } else {
            for (Frame frame : moving) {
                frame.chunks.forEach((long key) -> {
                    var chunk = this.movingChunks.get(key);
                    chunk.remove(frame.ship);
                    if (chunk.isEmpty()) {
                        this.movingChunks.remove(key);
                    }
                });
            }
        }
        Map<IPowerComponent, Set<IPowerComponent>> next = new HashMap<>();
        Set<IPowerComponent> nearby = new HashSet<>();
        List<IPowerComponent> unloaded = new ArrayList<>();
        for (Frame frame : moving) {
            frame.chunks.clear();
            for (IPowerComponent component : frame.components) {
                if (frame.ship.isRemoved() || component instanceof BlockEntity entity && entity.isRemoved()) {
                    unloaded.add(component);
                    continue;
                }
                this.index(level, frame, component, nearby, next);
            }
        }
        Set<IPowerComponent> affected = this.updateLinks(moving, next, rebuild);
        for (IPowerComponent component : unloaded) {
            this.ships.remove(component);
            this.changed = true;
            PowerGrid.removeComponent(component);
        }
        if (!affected.isEmpty()) {
            this.reconnect(affected);
        }
    }

    private void index(ServerLevel level, Frame frame, IPowerComponent component, Set<IPowerComponent> nearby,
        Map<IPowerComponent, Set<IPowerComponent>> next) {
        AABB bounds = component.getShape();
        var world = new BoundingBox3d(bounds).transform(frame.matrix);
        nearby.clear();
        int maxX = Mth.floor(world.maxX) >> 4;
        int maxZ = Mth.floor(world.maxZ) >> 4;
        for (int x = Mth.floor(world.minX) >> 4; x <= maxX; x++) {
            for (int z = Mth.floor(world.minZ) >> 4; z <= maxZ; z++) {
                long key = ChunkPos.asLong(x, z);
                Set<IPowerComponent> shore = this.shoreChunks.get(key);
                if (shore != null) {
                    nearby.addAll(shore);
                }
                var chunk = this.movingChunks.computeIfAbsent(key, ignored -> new HashMap<>());
                var own = chunk.computeIfAbsent(frame.ship, ignored -> new ArrayList<>());
                if (chunk.size() > 1) {
                    for (var entry : chunk.entrySet()) {
                        if (entry.getKey() != frame.ship) {
                            nearby.addAll(entry.getValue());
                        }
                    }
                }
                own.add(component);
                frame.chunks.add(key);
            }
        }
        if (nearby.isEmpty()) {
            return;
        }
        StructureVolume area = new StructureVolume(level, bounds, frame.ship);
        for (IPowerComponent other : nearby) {
            if (other instanceof BlockEntity entity && entity.isRemoved()) {
                continue;
            }
            SubLevel owner = this.ships.get(other);
            AABB shape = other.getShape();
            if ((owner != null || world.intersects(shape)) && area.intersects(shape, owner)) {
                next.computeIfAbsent(component, ignored -> new HashSet<>()).add(other);
                next.computeIfAbsent(other, ignored -> new HashSet<>()).add(component);
            }
        }
    }

    private Set<IPowerComponent> updateLinks(List<Frame> moving, Map<IPowerComponent, Set<IPowerComponent>> next, boolean rebuild) {
        if (next.isEmpty() && this.neighbors.isEmpty()) {
            return Set.of();
        }
        Set<IPowerComponent> affected = new HashSet<>();
        for (Frame frame : moving) {
            for (IPowerComponent component : frame.components) {
                Set<IPowerComponent> before = this.neighbors.getOrDefault(component, Set.of());
                Set<IPowerComponent> after = next.getOrDefault(component, Set.of());
                if (before.equals(after)) {
                    continue;
                }
                affected.add(component);
                if (rebuild) {
                    continue;
                }
                // 局部更新时，另一端仍可能连接未移动的船，不能整体替换它的邻接表。
                for (IPowerComponent other : before) {
                    if (!after.contains(other)) {
                        Set<IPowerComponent> reverse = this.neighbors.get(other);
                        reverse.remove(component);
                        if (reverse.isEmpty()) {
                            this.neighbors.remove(other);
                        }
                        affected.add(other);
                    }
                }
                for (IPowerComponent other : after) {
                    if (!before.contains(other)) {
                        this.neighbors.computeIfAbsent(other, ignored -> new HashSet<>()).add(component);
                        affected.add(other);
                    }
                }
                if (after.isEmpty()) {
                    this.neighbors.remove(component);
                } else {
                    this.neighbors.put(component, after);
                }
            }
        }
        if (rebuild) {
            this.neighbors = next;
        }
        return affected;
    }

    private void reconnect(Set<IPowerComponent> affected) {
        // 先让旧图按上游规则拆分，再把移动端加入当前仍相交的网，避免在同一电力刻重复结算。
        Map<PowerGrid, List<IPowerComponent>> grids = new HashMap<>();
        for (IPowerComponent component : affected) {
            if (!this.ships.containsKey(component)) {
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

    private static final class Frame {
        private final SubLevel ship;
        private final Pose3d pose;
        private final Matrix4d matrix = new Matrix4d();
        private final List<IPowerComponent> components = new ArrayList<>();
        private final LongOpenHashSet chunks = new LongOpenHashSet();
        private boolean changed;

        private Frame(SubLevel ship) {
            this.ship = ship;
            this.pose = new Pose3d(ship.logicalPose());
            this.pose.bakeIntoMatrix(this.matrix);
        }

        private boolean moved() {
            Pose3d current = this.ship.logicalPose();
            if (!this.changed && !this.ship.isRemoved() && ShipCoordinates.samePose(this.pose, current)) {
                return false;
            }
            this.changed = false;
            this.pose.set(current).bakeIntoMatrix(this.matrix);
            return true;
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
