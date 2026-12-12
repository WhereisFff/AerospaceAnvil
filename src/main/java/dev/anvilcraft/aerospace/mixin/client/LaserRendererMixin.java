package dev.anvilcraft.aerospace.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.aerospace.compat.MovingLaserCache;
import dev.dubhe.anvilcraft.block.entity.BaseLaserBlockEntity;
import dev.dubhe.anvilcraft.client.renderer.laser.LaserRenderer;
import dev.ryanhcode.sable.Sable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LaserRenderer.class, remap = false)
abstract class LaserRendererMixin {
    @Inject(method = "render(Ldev/dubhe/anvilcraft/block/entity/BaseLaserBlockEntity;"
        + "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
        at = @At("HEAD"), cancellable = true)
    private void aerospace$skipMovingBeam(
        BaseLaserBlockEntity laser, MultiBufferSource.BufferSource buffer, PoseStack poses, CallbackInfo ci
    ) {
        Level level = laser.getLevel();
        BlockPos target = laser.getIrradiateBlockPos();
        // 静态缓存可能先于首帧构建，跨存储区的两个坐标直接相减会绘制数千万格的光束。
        if (MovingLaserCache.contains(laser) || level != null && target != null
            && (Sable.HELPER.getContaining(level, laser.getBlockPos()) != null
            || Sable.HELPER.isInPlotGrid(level, target.getX() >> 4, target.getZ() >> 4))) {
            ci.cancel();
        }
    }
}
