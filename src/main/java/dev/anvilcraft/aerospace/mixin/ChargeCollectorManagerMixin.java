package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.CollectorRange;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.chargecollector.ChargeCollectorManager;
import dev.dubhe.anvilcraft.block.entity.ChargeCollectorBlockEntity;
import dev.dubhe.anvilcraft.block.entity.InfiniteCollectorBlockEntity;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.Set;

@Mixin(value = ChargeCollectorManager.class, remap = false)
abstract class ChargeCollectorManagerMixin {
    @Shadow
    @Final
    private Level level;

    @WrapOperation(method = "getChargeCandidates", at = @At(value = "INVOKE",
        target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private <T extends BlockEntity> Object aerospace$chargeCandidates(
        Map<Long, Set<T>> map, Object key, Operation<Object> original, @Local(argsOnly = true) BlockPos source
    ) {
        if (map.isEmpty()) {
            return Set.of();
        }
        int radius = Math.max(2, AnvilCraft.CONFIG.machines.infiniteCollectorRange);
        return CollectorRange.nearby(this.level, ShipCoordinates.center(this.level, source), radius,
            chunk -> map.getOrDefault(chunk.toLong(), Set.of()));
    }

    @WrapOperation(method = {"getChargeCandidates", "getNearestChargeCollect"}, at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/chargecollector/ChargeCollectorManager;distance("
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)D"))
    private double aerospace$distance(BlockPos first, BlockPos second, Operation<Double> original) {
        return ShipCoordinates.center(this.level, first).distanceTo(ShipCoordinates.center(this.level, second));
    }

    @Inject(method = "canCollect(Ldev/dubhe/anvilcraft/block/entity/ChargeCollectorBlockEntity;Lnet/minecraft/core/BlockPos;)Z",
        at = @At("HEAD"), cancellable = true)
    private void aerospace$canCharge(ChargeCollectorBlockEntity collector, BlockPos source, CallbackInfoReturnable<Boolean> cir) {
        this.aerospace$check(collector.getPos(), collector.getRange(), source, cir);
    }

    @Inject(method = "canCollect(Ldev/dubhe/anvilcraft/block/entity/InfiniteCollectorBlockEntity;Lnet/minecraft/core/BlockPos;)Z",
        at = @At("HEAD"), cancellable = true)
    private void aerospace$canSupply(InfiniteCollectorBlockEntity collector, BlockPos source, CallbackInfoReturnable<Boolean> cir) {
        this.aerospace$check(collector.getPos(), collector.getRange(), source, cir);
    }

    @Unique
    private void aerospace$check(BlockPos pos, int range, BlockPos source, CallbackInfoReturnable<Boolean> cir) {
        var frame = Sable.HELPER.getContaining(this.level, pos);
        if (frame != Sable.HELPER.getContaining(this.level, source)) {
            var point = ShipCoordinates.local(frame, ShipCoordinates.center(this.level, source));
            cir.setReturnValue(new AABB(pos).inflate(range).contains(point));
        }
    }
}
