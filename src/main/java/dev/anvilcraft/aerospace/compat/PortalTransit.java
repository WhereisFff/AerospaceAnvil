package dev.anvilcraft.aerospace.compat;

import dev.dubhe.anvilcraft.block.entity.celestial.CelestialTravelManager;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.index.SableTags;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/** 在两扇门的局部空间中保留切向速度，反转法向速度，最后恢复出口所在点的运动。 */
public final class PortalTransit {
    private PortalTransit() {
    }

    public static @Nullable Entity move(
        Entity entity, @Nullable SubLevel entrance, ServerLevel destination, @Nullable SubLevel exit, Vec3 localExit, Direction facing
    ) {
        SubLevel owner = Sable.HELPER.getContaining(entity);
        Vec3 point = ShipCoordinates.position(entity, entrance, entity.position());
        Vec3 localMotion = entity.getDeltaMovement();
        if (owner != entrance) {
            Vec3 worldVelocity = ShipCoordinates.worldVelocity(owner, entity.position(), localMotion);
            localMotion = ShipCoordinates.relativeVelocity(entrance, point, worldVelocity);
        }
        Vec3 reflected = localMotion.with(facing.getAxis(), -localMotion.get(facing.getAxis()));
        boolean retain = exit != null && entity.getType().is(SableTags.RETAIN_IN_SUB_LEVEL);
        Vec3 worldExit = ShipCoordinates.world(exit, localExit);
        if (!destination.getWorldBorder().isWithinBounds(BlockPos.containing(worldExit))) {
            return null;
        }
        Vec3 position = retain ? localExit : worldExit;
        Vec3 velocity = retain ? reflected : ShipCoordinates.worldVelocity(exit, localExit, reflected);
        Vec3 view = ShipCoordinates.direction(owner, entrance, entity.getLookAngle()).multiply(-1, 1, -1);
        Vec3 look = retain ? view : ShipCoordinates.direction(exit, null, view);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()));
        Entity moved = entity;
        if (entity instanceof ServerPlayer player) {
            player.teleportTo(destination, position.x, position.y, position.z, yaw, pitch);
        } else if (destination == entity.level()) {
            if (!entity.teleportTo(destination, position.x, position.y, position.z, Set.of(), yaw, pitch)) {
                return null;
            }
        } else {
            moved = entity.changeDimension(new DimensionTransition(
                destination, position, velocity, yaw, pitch, DimensionTransition.DO_NOTHING
            ));
            if (moved == null) {
                return null;
            }
        }
        ((EntityMovementExtension) moved).sable$setTrackingSubLevel(null);
        moved.setDeltaMovement(velocity);
        moved.hasImpulse = true;
        if (moved instanceof ServerPlayer player) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
        CelestialTravelManager.playPortalTravelSound(moved);
        return moved;
    }

    public static @Nullable Vec3 landing(ServerLevel level, SubLevel ship, BlockPos desired, Entity entity) {
        // 返回船上时只搜索已加载的本船甲板，不能让世界应急平台生成在船体存储区。
        for (BlockPos column : BlockPos.spiralAround(desired, 16, Direction.EAST, Direction.SOUTH)) {
            if (Sable.HELPER.getContaining(level, column) != ship || !level.hasChunkAt(column)) {
                continue;
            }
            for (int i = 0; i <= 16; i++) {
                BlockPos feet = column.above(i % 2 == 0 ? -i / 2 : (i + 1) / 2);
                if (!level.getBlockState(feet.below()).isSolid() || !level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above())) {
                    continue;
                }
                Vec3 world = ShipCoordinates.world(ship, feet.getBottomCenter());
                if (level.noCollision(entity, entity.getBoundingBox().move(world.subtract(entity.position())).deflate(1.0E-6))) {
                    return feet.getBottomCenter();
                }
            }
        }
        return null;
    }
}
