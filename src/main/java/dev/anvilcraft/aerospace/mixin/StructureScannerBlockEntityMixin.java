package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.BlueprintCoordinates;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.block.entity.StructureScannerBlockEntity;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

@Mixin(value = StructureScannerBlockEntity.class, remap = false)
abstract class StructureScannerBlockEntityMixin {
    @WrapOperation(method = "captureWorldEntities", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<Entity> aerospace$scan(
        Level level, Class<Entity> type, AABB area, Predicate<Entity> filter, Operation<List<Entity>> original
    ) {
        return BlueprintCoordinates.entities(level, area, original.call(level, type, area, filter));
    }

    @WrapOperation(method = "captureWorldEntities", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/building/BlueprintCapture;captureEntity("
            + "Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/nbt/CompoundTag;"))
    private @Nullable CompoundTag aerospace$localTag(Entity entity, Operation<CompoundTag> original) {
        var frame = Sable.HELPER.getContaining((StructureScannerBlockEntity) (Object) this);
        return BlueprintCoordinates.capture(entity, frame, original.call(entity));
    }

    @WrapOperation(method = "captureWorldEntities", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aerospace$localPosition(Entity entity, Operation<Vec3> original) {
        var frame = Sable.HELPER.getContaining((StructureScannerBlockEntity) (Object) this);
        return ShipCoordinates.position(entity, frame, original.call(entity));
    }

    @Unique
    private boolean aerospace$validBounds() {
        var scanner = (StructureScannerBlockEntity) (Object) this;
        Level level = scanner.getLevel();
        return level != null && BlueprintCoordinates.contains(level, scanner.getBlockPos(), scanner.getScanBounds());
    }

    @Inject(method = {"startScanning", "scanNextLayer", "scanOnSignal"}, at = @At("HEAD"), cancellable = true)
    private void aerospace$checkScan(CallbackInfo ci) {
        if (!this.aerospace$validBounds()) {
            var scanner = (StructureScannerBlockEntity) (Object) this;
            if (scanner.hasStartedScanning()) {
                scanner.clearScan();
            }
            ci.cancel();
        }
    }

    @Inject(method = "captureWorldEntities", at = @At("HEAD"), cancellable = true)
    private void aerospace$checkEntities(CallbackInfoReturnable<List<StructureScannerBlockEntity.CapturedEntityData>> cir) {
        if (!this.aerospace$validBounds()) {
            cir.setReturnValue(List.of());
        }
    }

    @ModifyReturnValue(method = "isScanComplete", at = @At("RETURN"))
    private boolean aerospace$canSave(boolean complete) {
        return complete && this.aerospace$validBounds();
    }

    @WrapOperation(method = "scanLayer", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/building/BlueprintMultiblocks;forEachPart(Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Ljava/util/function/BiConsumer;)V"))
    private void aerospace$completeParts(
        BlockPos pos, BlockState state, BiConsumer<BlockPos, BlockState> part, Operation<Void> original,
        @Local(argsOnly = true) Level level
    ) {
        if (BlueprintCoordinates.includesParts(level, pos, state)) {
            original.call(pos, state, part);
        }
    }
}
