package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.aerospace.physics.FallingAnvilPosition;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelRenderer.class, priority = 900)
abstract class LevelRendererMixin {
    @Inject(method = "renderEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getYRot()F",
        shift = At.Shift.AFTER))
    private void aerospace$positionAnvil(
        Entity entity, double cameraX, double cameraY, double cameraZ, float partialTick,
        PoseStack poses, MultiBufferSource buffers, CallbackInfo ci,
        @Local(ordinal = 3) LocalDoubleRef x, @Local(ordinal = 4) LocalDoubleRef y, @Local(ordinal = 5) LocalDoubleRef z
    ) {
        // 此时 Sable 已完成坐标转换，在最终世界位置上使用本帧路径，保留它提供的模型旋转。
        if (entity instanceof FallingAnvilPosition position && position.aerospace$getPositionFrame() instanceof ClientSubLevel ship) {
            Vec3 world = ship.renderPose(partialTick).transformPosition(position.aerospace$getLocalPosition(ship, partialTick));
            x.set(world.x);
            y.set(world.y);
            z.set(world.z);
        }
    }
}
