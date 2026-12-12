package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.ShipAnchor;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.block.entity.CelestialBackGateBlockEntity;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = CelestialBackGateBlockEntity.class, remap = false)
abstract class CelestialBackGateMixin {
    @Unique
    private @Nullable ShipAnchor aerospace$entrance;

    @Inject(method = "configure", at = @At("HEAD"))
    private void aerospace$bind(ResourceKey<Level> dimension, BlockPos pos, Direction facing, CallbackInfo ci) {
        var gate = (CelestialBackGateBlockEntity) (Object) this;
        if (gate.getLevel() instanceof ServerLevel level) {
            var target = level.getServer().getLevel(dimension);
            this.aerospace$entrance = target == null ? null : ShipAnchor.at(target, pos);
        }
    }

    @Inject(method = "saveAdditional", at = @At("RETURN"))
    private void aerospace$save(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        ShipAnchor.save(tag, this.aerospace$entrance);
    }

    @Inject(method = "loadAdditional", at = @At("RETURN"))
    private void aerospace$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        this.aerospace$entrance = ShipAnchor.load(tag);
    }

    @ModifyReturnValue(method = "getReturnPortalPos", at = @At("RETURN"))
    private @Nullable BlockPos aerospace$validate(@Nullable BlockPos pos) {
        var gate = (CelestialBackGateBlockEntity) (Object) this;
        var dimension = gate.getReturnDimension();
        if (pos == null || dimension == null || !(gate.getLevel() instanceof ServerLevel level)) {
            return pos;
        }
        ServerLevel target = level.getServer().getLevel(dimension);
        if (target == null) {
            return null;
        }
        if (this.aerospace$entrance != null) {
            return this.aerospace$entrance.matches(target, pos) ? pos : null;
        }
        return Sable.HELPER.isInPlotGrid(target, pos.getX() >> 4, pos.getZ() >> 4) ? null : pos;
    }

    @Inject(method = {"tick", "syncWaterloggedState"}, at = @At("HEAD"), cancellable = true)
    private void aerospace$skipDetached(CallbackInfo ci) {
        if (((CelestialBackGateBlockEntity) (Object) this).getReturnPortalPos() == null) {
            ci.cancel();
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/AABB;intersects(Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean aerospace$touching(AABB gate, AABB box, Operation<Boolean> original) {
        var door = (CelestialBackGateBlockEntity) (Object) this;
        Level level = door.getLevel();
        return level == null ? original.call(gate, box) : new StructureVolume(level, door.getBlockPos(), gate)
            .intersects(box, Sable.HELPER.getContaining(level, box.getCenter()));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerLevel;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> aerospace$withinDoor(ServerLevel level, Class<Entity> type, AABB bounds, Operation<List<Entity>> original) {
        var pos = ((CelestialBackGateBlockEntity) (Object) this).getBlockPos();
        return new StructureVolume(level, pos, bounds).filter(original.call(level, type, bounds));
    }

    @Inject(method = "tryTouch", at = @At("HEAD"), cancellable = true)
    private void aerospace$validateTouch(Entity entity, CallbackInfo ci) {
        var pos = ((CelestialBackGateBlockEntity) (Object) this).getBlockPos();
        if (!new StructureVolume(entity.level(), pos, new AABB(pos)).intersects(entity)) {
            ci.cancel();
        }
    }
}
