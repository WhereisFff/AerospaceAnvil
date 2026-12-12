package dev.anvilcraft.aerospace.mixin.client;

import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "dev.dubhe.anvilcraft.client.building.BuildingRodAnimation", remap = false)
abstract class BuildingRodAnimationMixin {
    @Shadow
    private boolean initialized;
    @Shadow
    private double displayedX;
    @Shadow
    private double displayedY;
    @Shadow
    private double displayedZ;

    @Inject(method = "sample", at = @At("HEAD"))
    private void aerospace$switchFrame(
        double x, double y, double z, double yaw, double mirrorX, double mirrorZ, long now, CallbackInfoReturnable<?> cir
    ) {
        var level = Minecraft.getInstance().level;
        if (this.initialized && level != null) {
            var previous = BlockPos.containing(this.displayedX, this.displayedY, this.displayedZ);
            if (!ShipCoordinates.sameFrame(level, previous, BlockPos.containing(x, y, z))) {
                this.initialized = false;
            }
        }
    }
}
