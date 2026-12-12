package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = LargeCauldronBlockEntity.class, remap = false)
abstract class LargeCauldronBlockEntityMixin {
    @WrapOperation(method = {"applyFluidEffects", "hurtEntitiesInsideFromCampfire"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerLevel;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private <T extends Entity> List<T> aerospace$contents(ServerLevel level, Class<T> type, AABB box, Operation<List<T>> original) {
        var pos = ((LargeCauldronBlockEntity) (Object) this).getBlockPos();
        return new StructureVolume(level, pos, box).filter(original.call(level, type, box));
    }

    @WrapOperation(method = "applyFluidEffects", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/AABB;intersects(DDDDDD)Z"))
    private boolean aerospace$touchesLayer(
        AABB box, double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
        Operation<Boolean> original, @Local Entity entity
    ) {
        var pos = ((LargeCauldronBlockEntity) (Object) this).getBlockPos();
        SubLevel frame = Sable.HELPER.getContaining(entity);
        if (frame == Sable.HELPER.getContaining(entity.level(), pos)) {
            return original.call(box, minX, minY, minZ, maxX, maxY, maxZ);
        }
        return new StructureVolume(entity.level(), pos, new AABB(minX, minY, minZ, maxX, maxY, maxZ)).intersects(box, frame);
    }

    @WrapOperation(method = "ejectOverflow", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/item/ItemEntity;setPos(DDD)V"))
    private void aerospace$ejectPosition(ItemEntity item, double x, double y, double z, Operation<Void> original) {
        SubLevel ship = Sable.HELPER.getContaining((LargeCauldronBlockEntity) (Object) this);
        Vec3 point = ShipCoordinates.world(ship, new Vec3(x, y, z));
        original.call(item, point.x, point.y, point.z);
    }

    @WrapOperation(method = "ejectOverflow", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/item/ItemEntity;setDeltaMovement(DDD)V"))
    private void aerospace$ejectVelocity(ItemEntity item, double x, double y, double z, Operation<Void> original) {
        SubLevel ship = Sable.HELPER.getContaining((LargeCauldronBlockEntity) (Object) this);
        Vec3 motion = ShipCoordinates.worldVelocity(ship, ShipCoordinates.local(ship, item.position()), new Vec3(x, y, z));
        original.call(item, motion.x, motion.y, motion.z);
    }
}
