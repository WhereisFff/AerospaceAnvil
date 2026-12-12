package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.BlueprintCoordinates;
import dev.anvilcraft.aerospace.compat.ShipAnchor;
import dev.ryanhcode.sable.Sable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

@Mixin(targets = "dev.dubhe.anvilcraft.building.BuildingRegionSnapshot", remap = false)
abstract class BuildingRegionSnapshotMixin {
    @Shadow
    @Final
    private ServerLevel level;
    @Shadow
    @Final
    private BoundingBox bounds;
    @Unique
    private @Nullable ShipAnchor aerospace$owner;
    @Unique
    private final Map<UUID, BlueprintCoordinates.Pose> aerospace$poses = new HashMap<>();

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getEntities("
        + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<Entity> aerospace$remember(
        ServerLevel level, @Nullable Entity excluded, AABB area, Predicate<Entity> filter, Operation<List<Entity>> original
    ) {
        var captured = BlueprintCoordinates.entities(level, area, original.call(level, excluded, area, filter));
        var ship = Sable.HELPER.getContaining(level, area.getCenter());
        if (ship != null) {
            this.aerospace$owner = ShipAnchor.at(level, this.bounds.getCenter());
            for (Entity entity : captured) {
                if (Sable.HELPER.getContaining(entity) == null) {
                    this.aerospace$poses.put(entity.getUUID(), BlueprintCoordinates.Pose.capture(entity, ship));
                }
            }
        }
        return captured;
    }

    @Inject(method = "canRestore", at = @At("HEAD"), cancellable = true)
    private void aerospace$originalShip(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (this.aerospace$owner != null && !this.aerospace$owner.matches(this.level, this.bounds.getCenter())) {
            cir.setReturnValue(false);
        }
    }

    @ModifyExpressionValue(method = "restore", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/building/BuildingRegionSnapshot$SavedEntity;data()Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag aerospace$restoreWorldTag(CompoundTag data) {
        if (this.aerospace$owner == null || !data.hasUUID("UUID")) {
            return data;
        }
        var pose = this.aerospace$poses.get(data.getUUID("UUID"));
        var ship = Sable.HELPER.getContaining(this.level, this.bounds.getCenter());
        return pose == null || ship == null ? data : pose.restore(data, ship);
    }
}
