package dev.anvilcraft.aerospace.mixin;

import dev.anvilcraft.aerospace.compat.ShipPowerLinks;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import dev.dubhe.anvilcraft.api.power.PowerGridManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PowerGridManager.class, remap = false)
abstract class PowerGridManagerMixin {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Ljava/util/Map;values()Ljava/util/Collection;"))
    private void aerospace$restoreDynamicLoads(CallbackInfo ci) {
        // 添加队列处理完成后，新电网已经建立，须在结算功率之前恢复仍被覆盖的动态负载。
        ShipPowerLinks.reconnectLoads();
    }

    @Inject(method = "addGrid", at = @At("HEAD"), cancellable = true)
    private void aerospace$skipEmptyBranch(PowerGrid grid, CallbackInfo ci) {
        // 分网前仍在连接图中的元件可能随区块卸载而失效，不能把没有元件的支路再加入待处理队列。
        if (grid.isEmpty() || grid.isMarkedRemoval()) {
            ci.cancel();
        }
    }
}
