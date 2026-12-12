package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.aerospace.compat.ShipPowerLinks;
import dev.dubhe.anvilcraft.api.power.FastCollisionConnectivityChecker;
import dev.dubhe.anvilcraft.api.power.IPowerComponent;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import net.neoforged.neoforge.common.util.TriState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FastCollisionConnectivityChecker.class, remap = false)
abstract class FastCollisionConnectivityCheckerMixin {
    @ModifyReturnValue(method = "checkInRange", at = @At("RETURN"))
    private TriState aerospace$physicalRange(TriState result, PowerGrid grid, IPowerComponent component) {
        if (ShipPowerLinks.touchesGrid(grid, component)) {
            return TriState.TRUE;
        }
        return result == TriState.TRUE && !ShipPowerLinks.acceptsNativeOverlap(grid, component) ? TriState.DEFAULT : result;
    }
}
