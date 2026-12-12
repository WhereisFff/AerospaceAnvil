package dev.anvilcraft.aerospace.magnet;

import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.anvilcraft.aerospace.mixin.accessor.MetalItemAccess;
import dev.dubhe.anvilcraft.block.HollowMagnetBlock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** 记录吸附点在船上的局部位置，使用铁砧工艺自身的材质表和空心磁铁配方。 */
public record MetalAttraction(SubLevel ship, BlockPos magnet, Vec3 local) {
    public boolean follow(ItemEntity item) {
        if (this.ship.isRemoved() || this.ship.getLevel() != item.level()
            || Sable.HELPER.getContaining(item.level(), this.magnet) != this.ship
            || !MagnetCapture.isActive(item.level().getBlockState(this.magnet))) {
            return false;
        }
        Vec3 point = this.ship.logicalPose().transformPosition(this.local);
        if (item.position().distanceToSqr(point) > 0.04
            && item.position().distanceToSqr(this.ship.lastPose().transformPosition(this.local)) > 0.04) {
            return false;
        }
        item.setPos(point);
        item.setDeltaMovement(Vec3.ZERO);
        item.setNoGravity(true);
        item.setOnGround(true);
        return true;
    }

    public static @Nullable BlockPos hollow(Level level, Vec3 world) {
        if (!ShipCoordinates.hasShips(level)) {
            return null;
        }
        for (SubLevel ship : Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(new AABB(world, world).inflate(1.0E-6)))) {
            BlockPos pos = BlockPos.containing(ship.logicalPose().transformPositionInverse(world));
            if (isHollow(level, ship, pos)) {
                return pos;
            }
        }
        return null;
    }

    private static boolean isHollow(Level level, @Nullable SubLevel ship, BlockPos pos) {
        return (ship == null || !ship.isRemoved()) && Sable.HELPER.getContaining(level, pos) == ship && level.hasChunkAt(pos)
            && level.getBlockState(pos).getBlock() instanceof HollowMagnetBlock;
    }

    public static boolean nearShip(ItemEntity item) {
        return ShipCoordinates.hasShips(item.level()) && Sable.HELPER.getAllIntersecting(
            item.level(), new BoundingBox3d(item.getBoundingBox().inflate(0.5))).iterator().hasNext();
    }

    public static @Nullable MetalAttraction attract(ItemEntity item) {
        Level level = item.level();
        if (!nearShip(item)) {
            return null;
        }
        String material = ((MetalItemAccess) item).aerospace$material(item.getItem());
        if (material == null) {
            return null;
        }
        AABB area = item.getBoundingBox().inflate(0.5);
        Vec3 center = item.getBoundingBox().getCenter();
        boolean magnetic = material.equals("iron") || material.equals("magnet");
        var contact = new StructureVolume(level, item.blockPosition(), item.getBoundingBox().inflate(0.01));
        Vec3 closest = null;
        double distance = Double.POSITIVE_INFINITY;
        var nearby = new StructureVolume(level, item.blockPosition(), area);
        for (BlockPos pos : nearby.blocks(true, block -> MagnetCapture.isActive(level.getBlockState(block)))) {
            var state = level.getBlockState(pos);
            SubLevel ship = Sable.HELPER.getContaining(level, pos);
            Vec3 point = ShipCoordinates.local(ship, item.position());
            if (ship != null && state.getBlock() instanceof HollowMagnetBlock && new AABB(pos).contains(point)) {
                Double factor = MetalItemAccess.aerospace$drag().get(material);
                if (factor != null) {
                    Vec3 relative = ShipCoordinates.relativeVelocity(ship, point, item.getDeltaMovement());
                    item.setDeltaMovement(ShipCoordinates.worldVelocity(ship, point, relative.scale(factor)));
                }
            }
            if (!magnetic) {
                continue;
            }
            if (contact.touchesBlock(item, pos)) {
                if (ship == null) {
                    return null;
                }
                MetalAttraction anchor = new MetalAttraction(ship, pos, point);
                anchor.follow(item);
                return anchor;
            }
            Vec3 localCenter = ShipCoordinates.local(ship, center);
            for (AABB part : state.getCollisionShape(level, pos).toAabbs()) {
                AABB box = part.move(pos);
                Vec3 surface = new Vec3(Mth.clamp(localCenter.x, box.minX, box.maxX),
                    Mth.clamp(localCenter.y, box.minY, box.maxY), Mth.clamp(localCenter.z, box.minZ, box.maxZ));
                Vec3 world = ShipCoordinates.world(ship, surface);
                double squared = world.distanceToSqr(center);
                if (squared < distance) {
                    distance = squared;
                    closest = world;
                }
            }
        }
        if (closest != null && distance > 1.0E-7) {
            item.addDeltaMovement(closest.subtract(center).normalize().scale(0.05));
        }
        return null;
    }

    public static boolean fillAlongMotion(ItemEntity item, Vec3 start, Iterable<? extends SubLevel> ships, Predicate<BlockPos> fill) {
        Level level = item.level();
        Vec3 end = item.position();
        List<Crossing> hits = new ArrayList<>();
        trace(level, null, start, end, hits);
        for (SubLevel ship : ships) {
            Vec3 from = ship.lastPose().transformPositionInverse(start);
            Vec3 to = ship.logicalPose().transformPositionInverse(end);
            trace(level, ship, from, to, hits);
        }
        // 来源磁铁可以拒绝填芯，沿物品的实际运动顺序继续寻找下一格。
        hits.sort(Comparator.comparingDouble(Crossing::progress));
        for (Crossing hit : hits) {
            if (fill.test(hit.pos())) {
                return true;
            }
        }
        return false;
    }

    private static void trace(Level level, @Nullable SubLevel ship, Vec3 from, Vec3 to, List<Crossing> hits) {
        double length = from.distanceToSqr(to);
        if (length < 1.0E-12) {
            BlockPos pos = BlockPos.containing(to);
            if (isHollow(level, ship, pos)) {
                hits.add(new Crossing(pos, 0));
            }
            return;
        }
        BlockGetter.traverseBlocks(from, to, level, (view, pos) -> {
            if (isHollow(view, ship, pos)) {
                AABB bounds = new AABB(pos).deflate(1.0E-7);
                if (bounds.contains(from)) {
                    hits.add(new Crossing(pos.immutable(), 0));
                } else {
                    bounds.clip(from, to).ifPresent(cross -> hits.add(new Crossing(pos.immutable(), from.distanceToSqr(cross) / length)));
                }
            }
            return null;
        }, view -> false);
    }

    private record Crossing(BlockPos pos, double progress) {
    }
}
