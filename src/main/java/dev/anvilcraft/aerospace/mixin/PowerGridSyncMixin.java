package dev.anvilcraft.aerospace.mixin;

import dev.dubhe.anvilcraft.api.power.PowerGrid;
import dev.dubhe.anvilcraft.network.PowerGridSyncChunkPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PowerGridSyncChunkPacket.class, remap = false)
abstract class PowerGridSyncMixin {
    @Inject(method = "chunks", at = @At("HEAD"), cancellable = true)
    private static void aerospace$activeGrid(PowerGrid grid, CallbackInfoReturnable<PowerGridSyncChunkPacket[]> cir) {
        // 空支路尚未获得中心坐标，移除通知也不能被后续的更新包覆盖。
        if (grid.isEmpty() || grid.isMarkedRemoval()) {
            cir.setReturnValue(new PowerGridSyncChunkPacket[0]);
        }
    }
}
