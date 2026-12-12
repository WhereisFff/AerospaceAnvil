package dev.anvilcraft.aerospace.mixin;

import com.google.common.collect.LinkedHashMultiset;
import com.google.common.collect.Multiset;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.mixin.accessor.GravityFieldsAccess;
import dev.anvilcraft.aerospace.network.GravityShipPacket;
import dev.anvilcraft.aerospace.physics.GravityOwnership;
import dev.dubhe.anvilcraft.network.GravitySourcesSyncPacket;
import dev.dubhe.anvilcraft.util.GravityManager.GravitySource;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@Mixin(targets = "dev.dubhe.anvilcraft.util.GravityManager$GravityFieldIndex", remap = false)
abstract class GravityFieldIndexMixin implements GravityOwnership {
    @Shadow
    @Final
    private Map<Long, Set<GravitySource>> sourcesByChunk;
    @Shadow
    @Final
    private Map<BlockPos, GravitySource> sourcesById;
    @Unique
    private final Map<BlockPos, @Nullable UUID> aerospace$owners = new HashMap<>();
    @Unique
    private final Multiset<UUID> aerospace$frames = LinkedHashMultiset.create();
    @Unique
    private final Set<BlockPos> aerospace$pending = new LinkedHashSet<>();
    @Unique
    private @Nullable Level aerospace$level;
    @Unique
    private long aerospace$lastBind = Long.MIN_VALUE;

    @Override
    public @Nullable UUID aerospace$owner(BlockPos source) {
        return this.aerospace$owners.get(source);
    }

    @Override
    public void aerospace$bind(BlockPos source, UUID owner) {
        if (this.sourcesById.containsKey(source) && !owner.equals(this.aerospace$owners.get(source))) {
            this.aerospace$forget(source);
            this.aerospace$owners.put(source, owner);
            this.aerospace$frames.add(owner);
        }
    }

    @ModifyReturnValue(method = "upsert", at = @At("RETURN"))
    private @Nullable GravitySource aerospace$register(@Nullable GravitySource previous, GravitySource source) {
        if (this.aerospace$level == null) {
            for (var entry : GravityFieldsAccess.aerospace$fields().entrySet()) {
                if (entry.getValue() == this) {
                    this.aerospace$level = entry.getKey();
                    break;
                }
            }
        }
        Level level = this.aerospace$level;
        BlockPos pos = source.id();
        if (level != null && Sable.HELPER.isInPlotGrid(level, pos.getX() >> 4, pos.getZ() >> 4)) {
            // 初次同步可能早于船区块到达，等结构可用后再绑定，并防止存储区复用时串船。
            SubLevel ship = Sable.HELPER.getContaining(level, pos);
            if (ship == null) {
                this.aerospace$forget(pos);
                this.aerospace$pending.add(pos);
                this.aerospace$owners.put(pos, null);
            } else {
                UUID owner = ship.getUniqueId();
                UUID old = this.aerospace$owners.get(pos);
                this.aerospace$bind(pos, owner);
                // 同址新船即使恰好有相同参数，也需要通知客户端替换旧船标识。
                if (!owner.equals(old) && source.equals(previous)) {
                    return null;
                }
            }
        }
        return previous;
    }

    @ModifyReturnValue(method = "remove", at = @At("RETURN"))
    private @Nullable GravitySource aerospace$remove(@Nullable GravitySource previous, BlockPos id) {
        this.aerospace$forget(id);
        return previous;
    }

    @Unique
    private void aerospace$forget(BlockPos pos) {
        UUID id = this.aerospace$owners.remove(pos);
        if (id == null) {
            this.aerospace$pending.remove(pos);
        } else {
            this.aerospace$frames.remove(id);
        }
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void aerospace$clear(CallbackInfo ci) {
        this.aerospace$owners.clear();
        this.aerospace$frames.clear();
        this.aerospace$pending.clear();
        this.aerospace$lastBind = Long.MIN_VALUE;
    }

    @ModifyReturnValue(method = "sourcesAt", at = @At("RETURN"))
    private Collection<GravitySource> aerospace$at(Collection<GravitySource> sources, Vec3 position) {
        return this.aerospace$project(sources, position, null, null);
    }

    @WrapMethod(method = "sourcesAlong")
    private Collection<GravitySource> aerospace$along(Vec3 start, Vec3 end, Operation<Collection<GravitySource>> original) {
        Collection<GravitySource> sources = original.call(start, end);
        Level level = this.aerospace$level;
        if (level == null) {
            return sources;
        }
        SubLevel frame = Sable.HELPER.getContaining(level, start);
        if (frame == null && this.aerospace$owners.isEmpty()) {
            return sources;
        }
        Vec3 first = ShipCoordinates.world(frame, start);
        Vec3 last = ShipCoordinates.world(frame, end);
        return this.aerospace$project(sources, start, new AABB(start, end),
            ship -> original.call(ShipCoordinates.local(ship, first), ShipCoordinates.local(ship, last)));
    }

    @ModifyReturnValue(method = "sourcesIntersecting", at = @At("RETURN"))
    private Collection<GravitySource> aerospace$intersecting(Collection<GravitySource> sources, AABB box) {
        return this.aerospace$project(sources, box.getCenter(), box, null);
    }

    @Unique
    private Collection<GravitySource> aerospace$project(
        Collection<GravitySource> sources, Vec3 point, @Nullable AABB box,
        @Nullable Function<@Nullable SubLevel, Collection<GravitySource>> ray
    ) {
        Level level = this.aerospace$level;
        if (level == null) {
            return sources;
        }
        SubLevel frame = Sable.HELPER.getContaining(level, point);
        if (frame == null && this.aerospace$owners.isEmpty()) {
            return sources;
        }
        if (frame == null && this.aerospace$owners.size() == 1 && this.aerospace$pending.isEmpty() && sources.isEmpty()) {
            // 单源不必投影查询范围和访问区块索引，直接变换唯一的引力中心。
            var entry = this.aerospace$owners.entrySet().iterator().next();
            var ship = Sable.HELPER.getContaining(level, entry.getKey());
            if (ship == null || ship.isRemoved() || !ship.getUniqueId().equals(entry.getValue())) {
                return sources;
            }
            var source = this.aerospace$projectSource(this.sourcesById.get(entry.getKey()), ship, null, point, box);
            return source == null ? sources : List.of(source);
        }
        var container = SubLevelContainer.getContainer(level);
        if (container == null) {
            return sources;
        }
        if (!this.aerospace$pending.isEmpty() && this.aerospace$lastBind != level.getGameTime()) {
            this.aerospace$lastBind = level.getGameTime();
            this.aerospace$resolvePending(level);
        }
        Vec3 worldPoint = ShipCoordinates.world(frame, point);
        AABB worldBox = ray == null && frame != null && box != null
            ? new BoundingBox3d(box).transform(frame.logicalPose(), new BoundingBox3d()).toMojang() : box;
        var result = new ArrayList<GravitySource>(sources.size());
        Collection<GravitySource> world = frame == null ? sources
            : ray == null ? this.aerospace$candidates(worldPoint, worldBox) : ray.apply(null);
        for (var source : world) {
            if (!this.aerospace$owners.containsKey(source.id())) {
                Vec3 center = ShipCoordinates.local(frame, source.center());
                result.add(frame == null ? source : new GravitySource(source.id(), center, source.type()));
            }
        }
        // 每艘船只逆变换一次查询范围，再复用铁砧工艺按引力半径建立的区块索引。
        for (UUID id : this.aerospace$frames.elementSet()) {
            SubLevel owner = container.getSubLevel(id);
            if (owner == null || owner.isRemoved()) {
                continue;
            }
            Collection<GravitySource> nearby = sources;
            if (frame != owner && ray != null) {
                nearby = ray.apply(owner);
            } else if (frame != owner) {
                AABB localBox = worldBox == null ? null : new BoundingBox3d(worldBox)
                    .transformInverse(owner.logicalPose(), new BoundingBox3d()).toMojang();
                nearby = this.aerospace$candidates(ShipCoordinates.local(owner, worldPoint), localBox);
            }
            for (var source : nearby) {
                if (!id.equals(this.aerospace$owners.get(source.id()))) {
                    continue;
                }
                if (frame == owner) {
                    result.add(source);
                    continue;
                }
                var projected = this.aerospace$projectSource(source, owner, frame, point, box);
                if (projected != null) {
                    result.add(projected);
                }
            }
        }
        return result;
    }

    @Unique
    private void aerospace$resolvePending(Level level) {
        var confirmed = new HashMap<BlockPos, UUID>();
        this.aerospace$pending.removeIf(pos -> {
            var ship = Sable.HELPER.getContaining(level, pos);
            if (ship == null || ship.isRemoved()) {
                return false;
            }
            UUID id = ship.getUniqueId();
            this.aerospace$owners.put(pos, id);
            this.aerospace$frames.add(id);
            confirmed.put(pos, id);
            return true;
        });
        if (confirmed.isEmpty() || !(level instanceof ServerLevel server) || server.players().isEmpty()) {
            return;
        }
        // 方块先于船体注册时，原同步包还没有船体标识。确认后只补发这批源，避免覆盖其他引力场。
        var data = confirmed.keySet().stream().map(this.sourcesById::get).map(GravitySourcesSyncPacket.SourceData::from).toList();
        new GravityShipPacket(new GravitySourcesSyncPacket(false, data, List.of()), confirmed).send(server);
    }

    @Unique
    private @Nullable GravitySource aerospace$projectSource(
        GravitySource source, SubLevel owner, @Nullable SubLevel frame, Vec3 point, @Nullable AABB box
    ) {
        Vec3 center = ShipCoordinates.local(frame, ShipCoordinates.world(owner, source.center()));
        double distance = box == null ? point.distanceToSqr(center) : box.distanceToSqr(center);
        double radius = source.type().radius();
        return distance <= radius * radius ? new GravitySource(source.id(), center, source.type()) : null;
    }

    @Unique
    private Collection<GravitySource> aerospace$candidates(Vec3 point, @Nullable AABB bounds) {
        if (bounds == null) {
            long chunk = ChunkPos.asLong(Mth.floor(point.x) >> 4, Mth.floor(point.z) >> 4);
            return this.sourcesByChunk.getOrDefault(chunk, Set.of());
        }
        Set<GravitySource> candidates = new LinkedHashSet<>();
        for (int x = Mth.floor(bounds.minX) >> 4; x <= Mth.floor(bounds.maxX) >> 4; x++) {
            for (int z = Mth.floor(bounds.minZ) >> 4; z <= Mth.floor(bounds.maxZ) >> 4; z++) {
                candidates.addAll(this.sourcesByChunk.getOrDefault(ChunkPos.asLong(x, z), Set.of()));
            }
        }
        return candidates;
    }
}
