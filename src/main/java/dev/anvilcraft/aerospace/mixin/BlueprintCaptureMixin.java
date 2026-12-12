package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.BlueprintCoordinates;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.building.BlueprintCapture;
import dev.dubhe.anvilcraft.building.BlueprintNormalizer;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

@Mixin(value = BlueprintCapture.class, remap = false)
abstract class BlueprintCaptureMixin {
    @WrapOperation(method = "capture", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getEntities("
        + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static List<Entity> aerospace$scan(
        ServerLevel level, @Nullable Entity excluded, AABB area, Predicate<Entity> predicate, Operation<List<Entity>> original
    ) {
        return BlueprintCoordinates.entities(level, area, original.call(level, excluded, area, predicate));
    }

    @WrapOperation(method = "capture", at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/building/BlueprintCapture;"
        + "captureEntity(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/nbt/CompoundTag;"))
    private static @Nullable CompoundTag aerospace$localTag(
        Entity entity, Operation<CompoundTag> original, @Local(argsOnly = true) AABB area
    ) {
        var frame = Sable.HELPER.getContaining(entity.level(), area.getCenter());
        return BlueprintCoordinates.capture(entity, frame, original.call(entity));
    }

    @WrapOperation(method = "capture", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;position()Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aerospace$localPosition(Entity entity, Operation<Vec3> original, @Local(argsOnly = true) AABB area) {
        var frame = Sable.HELPER.getContaining(entity.level(), area.getCenter());
        return ShipCoordinates.position(entity, frame, original.call(entity));
    }

    @Inject(method = "capture", at = @At("HEAD"))
    private static void aerospace$bounds(ServerLevel level, AABB area, CallbackInfoReturnable<BlueprintNormalizer.Result> cir) {
        if (!BlueprintCoordinates.contains(level, BlockPos.containing(area.getMinPosition()), area)) {
            throw new IllegalArgumentException("蓝图选区跨越结构边界 " + area);
        }
    }

    @WrapOperation(method = "capture", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/building/BlueprintMultiblocks;forEachPart(Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Ljava/util/function/BiConsumer;)V"))
    private static void aerospace$completeParts(
        BlockPos pos, BlockState state, BiConsumer<BlockPos, BlockState> part, Operation<Void> original,
        @Local(argsOnly = true) ServerLevel level
    ) {
        if (BlueprintCoordinates.includesParts(level, pos, state)) {
            original.call(pos, state, part);
        }
    }
}
