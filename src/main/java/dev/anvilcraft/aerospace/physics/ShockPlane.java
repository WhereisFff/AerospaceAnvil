package dev.anvilcraft.aerospace.physics;

import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.event.giantanvil.shock.ShockContext;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 巨型铁砧的撼地范围沿接触面展开，法向只影响高度，不参与弹跳距离计算。 */
public final class ShockPlane {
    private ShockPlane() {
    }

    public static AABB range(ShockContext context, AABB original) {
        Direction down = AnvilLanding.support(context.fallingGiantAnvil());
        Vec3 center = context.centerPos().relative(down.getOpposite()).getCenter();
        double width = original.getXsize();
        double height = original.getYsize();
        return switch (down.getAxis()) {
            case X -> AABB.ofSize(center, height, width, width);
            case Y -> AABB.ofSize(center, width, height, width);
            case Z -> AABB.ofSize(center, width, width, height);
        };
    }

    public static double distance(ShockContext context, Entity entity, double original) {
        var ship = Sable.HELPER.getContaining(entity.level(), context.centerPos());
        if (ship == null) {
            return original;
        }
        Vec3 offset = ShipCoordinates.position(entity, ship, entity.position()).subtract(context.centerPos().getCenter());
        return switch (AnvilLanding.support(context.fallingGiantAnvil()).getAxis()) {
            case X -> Math.max(Math.abs(offset.y), Math.abs(offset.z));
            case Y -> Math.max(Math.abs(offset.x), Math.abs(offset.z));
            case Z -> Math.max(Math.abs(offset.x), Math.abs(offset.y));
        };
    }

    public static Vec3 bounce(AnvilEvent.GiantOnLand event, Entity entity, double speed) {
        var ship = Sable.HELPER.getContaining(event.getLevel(), event.getPos());
        var owner = Sable.HELPER.getContaining(entity);
        Direction up = AnvilLanding.support(event.getEntity()).getOpposite();
        Vec3 point = ShipCoordinates.position(entity, ship, entity.position());
        Vec3 local = entity.getDeltaMovement();
        if (entity instanceof FallingBlockEntity) {
            // 普通铁砧尚未加入世界，幻灵虚影可能已经由 Sable 转到世界并继承了船速。
            local = Vec3.ZERO;
        } else if (owner != ship) {
            Vec3 velocity = ShipCoordinates.worldVelocity(owner, entity.position(), local);
            local = ShipCoordinates.relativeVelocity(ship, point, velocity);
        }
        local = local.with(up.getAxis(), speed * up.getAxisDirection().getStep());
        if (owner == ship) {
            return local;
        }
        Vec3 world = ShipCoordinates.worldVelocity(ship, point, local);
        return ShipCoordinates.relativeVelocity(owner, entity.position(), world);
    }
}
