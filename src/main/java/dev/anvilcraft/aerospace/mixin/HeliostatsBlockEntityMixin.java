package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.HeliostatPath;
import dev.anvilcraft.aerospace.compat.ShipAnchor;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.block.entity.HeliostatsBlockEntity;
import dev.dubhe.anvilcraft.block.entity.HeliostatsBlockEntity.WorkResult;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = HeliostatsBlockEntity.class, remap = false)
abstract class HeliostatsBlockEntityMixin {
    @Unique
    private @Nullable ShipAnchor aerospace$target;

    @Shadow
    protected abstract Vec3 getSurfaceVec3(Vec3 target, Vec3 source);

    @Inject(method = "setIrritatePos", at = @At("HEAD"))
    private void aerospace$bind(@Nullable BlockPos target, CallbackInfoReturnable<Boolean> cir) {
        Level level = ((HeliostatsBlockEntity) (Object) this).getLevel();
        this.aerospace$target = target == null || level == null ? null : ShipAnchor.at(level, target);
    }

    @Inject(method = "saveAdditional", at = @At("RETURN"))
    private void aerospace$save(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        ShipAnchor.save(tag, this.aerospace$target);
    }

    @Inject(method = "loadAdditional", at = @At("RETURN"))
    private void aerospace$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        this.aerospace$target = ShipAnchor.load(tag);
    }

    @ModifyReturnValue(method = "getIrritatePos", at = @At("RETURN"))
    private @Nullable BlockPos aerospace$activeTarget(@Nullable BlockPos target) {
        Level level = ((HeliostatsBlockEntity) (Object) this).getLevel();
        if (level == null || target == null) {
            return target;
        }
        if (this.aerospace$target != null) {
            return this.aerospace$target.matches(level, target) ? target : null;
        }
        return Sable.HELPER.isInPlotGrid(level, target.getX() >> 4, target.getZ() >> 4) ? null : target;
    }

    @WrapOperation(method = "validatePos", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;distanceTo(Lnet/minecraft/world/phys/Vec3;)D"))
    private double aerospace$range(Vec3 start, Vec3 end, Operation<Double> original) {
        Level level = ((HeliostatsBlockEntity) (Object) this).getLevel();
        return level == null ? original.call(start, end)
            : original.call(Sable.HELPER.projectOutOfSubLevel(level, start), Sable.HELPER.projectOutOfSubLevel(level, end));
    }

    @Inject(method = "validatePos", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getHeightmapPos(Lnet/minecraft/world/level/levelgen/Heightmap$Types;"
            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;"), cancellable = true)
    private void aerospace$reflect(@Nullable BlockPos target, CallbackInfoReturnable<WorkResult> cir) {
        var mirror = (HeliostatsBlockEntity) (Object) this;
        Level level = mirror.getLevel();
        if (level == null || target == null) {
            return;
        }
        if (mirror.getIrritatePos() == null || !level.hasChunkAt(target)) {
            cir.setReturnValue(WorkResult.UNSPECIFIED_IRRADIATION_BLOCK);
            return;
        }
        var source = Sable.HELPER.getContaining(mirror);
        var receiver = Sable.HELPER.getContaining(level, target);
        if (source != null || receiver != null) {
            Vec3 localMirror = ShipCoordinates.local(receiver, ShipCoordinates.center(level, mirror.getBlockPos()));
            Vec3 surface = this.getSurfaceVec3(target.getCenter(), localMirror);
            cir.setReturnValue(HeliostatPath.validate(mirror, level, target, ShipCoordinates.world(receiver, surface)));
        }
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "FIELD",
        target = "Ldev/dubhe/anvilcraft/block/entity/HeliostatsBlockEntity;irritatePos:Lnet/minecraft/core/BlockPos;"))
    private @Nullable BlockPos aerospace$requestMissingShip(@Nullable BlockPos target) {
        var mirror = (HeliostatsBlockEntity) (Object) this;
        var level = mirror.getLevel();
        return level != null && level.isClientSide ? mirror.getIrritatePos() : target;
    }
}
