package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.CorruptedBeam;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.block.entity.CorruptedBeaconBlockEntity;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Optional;

@Mixin(value = CorruptedBeaconBlockEntity.class, remap = false)
abstract class CorruptedBeaconBlockEntityMixin {
    @Shadow
    private int checkingBeamHeight;
    @Shadow
    private int lastCheckY;
    @Unique
    private boolean aerospace$wasProjected;
    @Unique
    private @Nullable List<LivingEntity> aerospace$activationTargets;

    @Inject(method = "tick", at = @At("HEAD"))
    private static void aerospace$checkMovingObstructions(
        Level level, BlockPos pos, BlockState state, CorruptedBeaconBlockEntity blockEntity, CallbackInfo ci
    ) {
        CorruptedBeaconBlockEntityMixin thiz = (CorruptedBeaconBlockEntityMixin) (Object) blockEntity;
        thiz.aerospace$activationTargets = null;
        Optional<CorruptedBeam.Result> result = CorruptedBeam.trace(level, pos, thiz.aerospace$wasProjected);
        thiz.aerospace$wasProjected = result.isPresent() && result.get().includesStructures();
        if (result.isPresent()) {
            thiz.checkingBeamHeight = result.get().height();
            thiz.lastCheckY = level.getMaxBuildHeight();
        }
    }

    @Inject(method = "setBeaconStatus", at = @At("HEAD"))
    private static void aerospace$captureActivation(
        Level level, BlockPos pos, BlockState state, CorruptedBeaconBlockEntity beacon, boolean status, CallbackInfo ci
    ) {
        if (!status || level.isClientSide || Sable.HELPER.getContaining(level, pos) == null) {
            return;
        }
        // 点亮信标会让 Sable 从物理引擎回读姿态。用变更前的同一姿态判定遮挡和受影响实体。
        CorruptedBeaconBlockEntityMixin thiz = (CorruptedBeaconBlockEntityMixin) (Object) beacon;
        AABB beam = new AABB(pos).expandTowards(0, thiz.checkingBeamHeight - pos.getY(), 0);
        thiz.aerospace$activationTargets = new StructureVolume(level, pos, beam)
            .filter(level.getEntitiesOfClass(LivingEntity.class, beam));
    }

    @WrapOperation(
        method = "affectEntities",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;")
    )
    private static List<LivingEntity> aerospace$filterAffectedEntities(
        Level level, Class<LivingEntity> type, AABB bounds, Operation<List<LivingEntity>> original,
        @Local(argsOnly = true) BlockPos pos
    ) {
        if (level.getBlockEntity(pos) instanceof CorruptedBeaconBlockEntity blockEntity) {
            CorruptedBeaconBlockEntityMixin beacon = (CorruptedBeaconBlockEntityMixin) (Object) blockEntity;
            @Nullable List<LivingEntity> targets = beacon.aerospace$activationTargets;
            beacon.aerospace$activationTargets = null;
            if (targets != null) {
                return targets;
            }
        }
        return new StructureVolume(level, pos, bounds).filter(original.call(level, type, bounds));
    }

    @WrapOperation(
        method = "setBeaconStatus",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;")
    )
    private static <T extends Entity> List<T> aerospace$filterAdvancementPlayers(
        Level level, Class<T> type, AABB bounds, Operation<List<T>> original,
        @Local(argsOnly = true) BlockPos pos
    ) {
        return new StructureVolume(level, pos, bounds).filter(original.call(level, type, bounds));
    }
}
