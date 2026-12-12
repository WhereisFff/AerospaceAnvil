package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.aerospace.client.ShipRender;
import dev.dubhe.anvilcraft.client.event.LargeBlockPlacePreviewEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LargeBlockPlacePreviewEventListener.class, remap = false)
abstract class LargeBlockPreviewMixin {
    @WrapOperation(method = {"renderGhost", "renderOutline", "renderMissingAmplifierGlass", "renderMissingAmplifierOutlines"},
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V"))
    private static void aerospace$placeOnShip(PoseStack poses, double x, double y, double z, Operation<Void> original) {
        ShipRender.translate(poses, x, y, z);
    }
}
