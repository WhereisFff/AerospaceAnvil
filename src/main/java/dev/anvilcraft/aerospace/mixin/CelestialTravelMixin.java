package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.PortalTransit;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.block.entity.CelestialBackGateBlockEntity;
import dev.dubhe.anvilcraft.block.entity.CelestialForgingAnvilPortalBlockEntity;
import dev.dubhe.anvilcraft.block.entity.celestial.CelestialTravelData;
import dev.dubhe.anvilcraft.block.entity.celestial.CelestialTravelManager;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CelestialTravelManager.class, remap = false)
abstract class CelestialTravelMixin {
    @Shadow
    @Final
    private static int PORTAL_COOLDOWN_TICKS;
    @Unique
    private static final String MOVE = "Ldev/dubhe/anvilcraft/block/entity/celestial/CelestialTravelManager;move("
        + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerLevel;"
        + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/Entity;";

    @Inject(method = "tryReturn", at = @At("HEAD"), cancellable = true)
    private static void aerospace$returnToDeck(Entity entity, CelestialBackGateBlockEntity gate, CallbackInfoReturnable<Boolean> cir) {
        var key = gate.getReturnDimension();
        BlockPos portal = gate.getReturnPortalPos();
        if (entity.isOnPortalCooldown() || key == null || portal == null || !(gate.getLevel() instanceof ServerLevel source)) {
            return;
        }
        ServerLevel destination = source.getServer().getLevel(key);
        if (destination == null) {
            return;
        }
        SubLevel ship = Sable.HELPER.getContaining(destination, portal);
        if (ship == null) {
            return;
        }
        cir.setReturnValue(false);
        if (!destination.hasChunkAt(portal)
            || !(destination.getBlockEntity(portal) instanceof CelestialForgingAnvilPortalBlockEntity)) {
            return;
        }
        Direction facing = gate.getReturnFacing();
        Vec3 point = PortalTransit.landing(destination, ship, portal.relative(facing), entity);
        if (point == null) {
            return;
        }
        Entity moved = PortalTransit.move(entity, Sable.HELPER.getContaining(gate), destination, ship, point, facing);
        if (moved != null) {
            moved.setPortalCooldown(PORTAL_COOLDOWN_TICKS);
            cir.setReturnValue(true);
        }
    }

    @WrapOperation(method = "travelThroughGate", at = @At(value = "INVOKE", target = MOVE))
    private static @Nullable Entity aerospace$depart(
        Entity entity, ServerLevel source, ServerLevel destination, Vec3 point, Vec3 momentum, Operation<Entity> original,
        @Local(argsOnly = true, ordinal = 2) BlockPos entrance, @Local(argsOnly = true) Direction direction
    ) {
        var ship = Sable.HELPER.getContaining(source, entrance);
        return ship == null ? original.call(entity, source, destination, point, momentum)
            : PortalTransit.move(entity, ship, destination, null, point, direction);
    }

    @WrapOperation(method = "tryReturn", at = @At(value = "INVOKE", target = MOVE))
    private static @Nullable Entity aerospace$leaveGate(
        Entity entity, ServerLevel source, ServerLevel destination, Vec3 position, Vec3 velocity, Operation<Entity> original,
        @Local(argsOnly = true) CelestialBackGateBlockEntity gate
    ) {
        var ship = Sable.HELPER.getContaining(gate);
        return ship == null ? original.call(entity, source, destination, position, velocity)
            : PortalTransit.move(entity, ship, destination, null, position, gate.getReturnFacing());
    }

    @Inject(method = "isMatchingGate", at = @At("HEAD"), cancellable = true)
    private static void aerospace$matchGate(
        CelestialBackGateBlockEntity gate, ResourceKey<Level> source, BlockPos portal, Direction facing, boolean nearby,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (gate.getReturnDimension() == null) {
            return;
        }
        BlockPos bound = gate.getReturnPortalPos();
        if (bound == null) {
            // 原船暂时卸载时保留原有绑定，其他船不得把它当作未配置的回程门。
            cir.setReturnValue(false);
            return;
        }
        if (gate.getLevel() instanceof ServerLevel level) {
            var origin = level.getServer().getLevel(source);
            if (origin != null && !ShipCoordinates.sameFrame(origin, bound, portal)) {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "tryLand", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/block/entity/celestial/CelestialTravelManager;landingOrigin(Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/server/level/ServerLevel;Ldev/dubhe/anvilcraft/block/entity/celestial/CelestialTravelData$CoordinateRule;)"
            + "Lnet/minecraft/core/BlockPos;"), cancellable = true)
    private static void aerospace$checkDestination(
        Entity entity, ServerLevel source, BlockPos portal, Direction facing, CelestialTravelData travel,
        CallbackInfoReturnable<Boolean> cir, @Local(ordinal = 1) ServerLevel destination
    ) {
        var rule = travel.coordinateRule();
        Vec3 world = Sable.HELPER.projectOutOfSubLevel(source, entity.position());
        var point = switch (rule.type()) {
            case FIXED, FIXED_SURFACE -> new BlockPos(rule.x(), rule.y(), rule.z());
            case SAME, SAME_3D -> BlockPos.containing(world);
            case SCALED -> BlockPos.containing(world.scale(rule.scale()));
            default -> destination.getSharedSpawnPos();
        };
        var gate = travel.returnRule();
        if (Sable.HELPER.isInPlotGrid(destination, point.getX() >> 4, point.getZ() >> 4)
            || gate.type() == CelestialTravelData.ReturnRule.Type.FIXED_PORTAL
            && Sable.HELPER.isInPlotGrid(destination, gate.x() >> 4, gate.z() >> 4)) {
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(method = "landingOrigin", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getX()D"))
    private static double aerospace$landingX(Entity entity, Operation<Double> original) {
        return Sable.HELPER.projectOutOfSubLevel(entity.level(), entity.position()).x;
    }

    @WrapOperation(method = "landingOrigin", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getY()D"))
    private static double aerospace$landingY(Entity entity, Operation<Double> original) {
        return Sable.HELPER.projectOutOfSubLevel(entity.level(), entity.position()).y;
    }

    @WrapOperation(method = "landingOrigin", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getZ()D"))
    private static double aerospace$landingZ(Entity entity, Operation<Double> original) {
        return Sable.HELPER.projectOutOfSubLevel(entity.level(), entity.position()).z;
    }

    @Inject(method = {"findSafeLandingInColumn", "findSafeGateInColumn"}, at = @At("HEAD"), cancellable = true)
    private static void aerospace$avoidPlot(
        CallbackInfoReturnable<BlockPos> cir, @Local(argsOnly = true) ServerLevel destination,
        @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int z
    ) {
        if (Sable.HELPER.isInPlotGrid(destination, x >> 4, z >> 4)) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "canCreateEmergencyPlatform", at = @At("HEAD"), cancellable = true)
    private static void aerospace$worldPlatform(
        CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) BlockPos center
    ) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
            if (Sable.HELPER.isInPlotGrid(level, pos.getX() >> 4, pos.getZ() >> 4)) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}
