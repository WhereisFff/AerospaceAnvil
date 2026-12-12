package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipPowerLinks;
import dev.dubhe.anvilcraft.api.power.IPowerComponent;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

@Mixin(value = PowerGrid.class, remap = false)
abstract class PowerGridMixin {
    @Inject(method = "addRange", at = @At("RETURN"))
    private void aerospace$registerComponent(IPowerComponent component, CallbackInfo ci) {
        ShipPowerLinks.register(component);
    }

    @Inject(method = "detach", at = @At("RETURN"))
    private void aerospace$removeComponent(IPowerComponent component, CallbackInfoReturnable<Set<IPowerComponent>> cir) {
        ShipPowerLinks.unregister(component);
    }

    @Inject(method = "tickGrid", at = @At("HEAD"))
    private static void aerospace$updatePowerLinks(CallbackInfo ci) {
        ShipPowerLinks.refreshAll();
    }

    @Inject(method = "clear", at = @At("RETURN"))
    private static void aerospace$clearPowerLinks(CallbackInfo ci) {
        ShipPowerLinks.clear();
    }

    @WrapOperation(
        method = "connect",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;intersects(Lnet/minecraft/world/phys/AABB;)Z")
    )
    private boolean aerospace$connectFrames(AABB fromShape, AABB toShape, Operation<Boolean> original,
        @Local(argsOnly = true) IPowerComponent from, @Local(ordinal = 1) IPowerComponent to) {
        return ShipPowerLinks.connected(from, to, original.call(fromShape, toShape));
    }

    @WrapMethod(method = "collideFast")
    private boolean aerospace$dynamicRange(AABB box, Operation<Boolean> original) {
        var grid = (PowerGrid) (Object) this;
        return !grid.isEmpty() && !grid.isMarkedRemoval() && (original.call(box) || ShipPowerLinks.covers(grid, box));
    }

    @WrapMethod(method = "inRangeFast")
    private boolean aerospace$dynamicPosition(Vec3 position, Operation<Boolean> original) {
        var grid = (PowerGrid) (Object) this;
        return !grid.isEmpty() && !grid.isMarkedRemoval() && (original.call(position) || ShipPowerLinks.covers(grid, position));
    }
}
