package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.PortalTransit;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.block.cfa.CelestialForgingAnvilPortalBlock;
import dev.dubhe.anvilcraft.block.entity.CelestialForgingAnvilPortalBlockEntity;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Mixin(value = CelestialForgingAnvilPortalBlockEntity.class, remap = false)
abstract class CelestialPortalMixin {
    @Shadow
    @Final
    private Set<UUID> touchingEntities;

    @WrapOperation(method = {"tick", "tickLandingPortal"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> aerospace$inDoor(Level level, Class<Entity> type, AABB box, Operation<List<Entity>> original) {
        BlockPos pos = ((CelestialForgingAnvilPortalBlockEntity) (Object) this).getBlockPos();
        return new StructureVolume(level, pos, box).filter(original.call(level, type, box));
    }

    @Inject(method = "tryTouchTeleport", at = @At("HEAD"), cancellable = true)
    private void aerospace$checkOpening(Entity entity, CallbackInfo ci) {
        var door = (CelestialForgingAnvilPortalBlockEntity) (Object) this;
        BlockPos pos = door.getBlockPos();
        if (entity.level() != door.getLevel()
            || !new StructureVolume(entity.level(), pos, new AABB(pos).expandTowards(0, 1, 0)).intersects(entity)) {
            ci.cancel();
        }
    }

    @Inject(method = "tryTouchTeleport", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getX()D"),
        cancellable = true)
    private void aerospace$transit(
        Entity entity, CallbackInfo ci, @Local(ordinal = 1) ServerLevel destination,
        @Local BlockPos exitPos, @Local Direction facing, @Local(ordinal = 1) UUID network
    ) {
        var door = (CelestialForgingAnvilPortalBlockEntity) (Object) this;
        var entrance = Sable.HELPER.getContaining(door);
        var exit = Sable.HELPER.getContaining(destination, exitPos);
        if (entrance == null && exit == null && !Sable.HELPER.isInPlotGrid(destination, exitPos.getX() >> 4, exitPos.getZ() >> 4)) {
            return;
        }
        ci.cancel();
        if (exit == null && Sable.HELPER.isInPlotGrid(destination, exitPos.getX() >> 4, exitPos.getZ() >> 4)
            || !destination.hasChunkAt(exitPos)
            || !(destination.getBlockEntity(exitPos) instanceof CelestialForgingAnvilPortalBlockEntity other)
            || other.getFacing() != facing || !other.getBlockState().getValue(CelestialForgingAnvilPortalBlock.OPEN)) {
            return;
        }
        var controller = other.findParentCfa();
        if (controller == null || !network.equals(controller.getWormholeParamsHash())) {
            return;
        }
        Vec3 point = ShipCoordinates.position(entity, entrance, entity.position());
        Vec3 offset = point.subtract(Vec3.atLowerCornerOf(door.getBlockPos()));
        Vec3 local = Vec3.atLowerCornerOf(exitPos.relative(facing)).add(offset);
        if (entity instanceof ItemEntity || entity instanceof Projectile) {
            local = local.add(0, 1, 0);
        }
        if (PortalTransit.move(entity, entrance, destination, exit, local, facing) != null) {
            this.touchingEntities.add(entity.getUUID());
        }
    }
}
