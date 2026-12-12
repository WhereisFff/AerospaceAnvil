package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import dev.anvilcraft.aerospace.compat.LaserBeam;
import dev.anvilcraft.aerospace.compat.MovingLaserCache;
import dev.dubhe.anvilcraft.api.rendering.CacheableBERenderingPipeline;
import dev.dubhe.anvilcraft.block.entity.BaseLaserBlockEntity;
import dev.dubhe.anvilcraft.client.renderer.blockentity.LaserBlockRenderer;
import dev.dubhe.anvilcraft.client.renderer.laser.LaserState;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LaserBlockRenderer.class, remap = false)
abstract class LaserBlockRendererMixin {
    @Unique
    private static final String RENDER = "render(Ldev/dubhe/anvilcraft/block/entity/BaseLaserBlockEntity;F"
        + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V";

    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/client/renderer/RenderState;isEnhancedRenderingAvailable()Z"))
    private boolean aerospace$drawMovingBeam(
        boolean enhanced, @Local(argsOnly = true) BaseLaserBlockEntity laser, @Local(argsOnly = true) float partialTick,
        @Share("beamLength") LocalFloatRef length
    ) {
        Level level = laser.getLevel();
        float value = Float.NaN;
        if (level != null && laser.getIrradiateBlockPos() != null && laser.getLaserLevel() > 0) {
            Direction facing = laser.getFacing();
            BlockPos pos = laser.getBlockPos();
            // 部分多方块发射面在前一格，客户端朝向以同步的方块状态为准。
            BlockPos origin = pos.equals(laser.getLaserOrigin()) ? pos : pos.relative(facing);
            LaserBeam.Hit hit = LaserBeam.trace(level, origin, facing, laser.getLaserMaxLength(), laser.isEmittingGamma(),
                partialTick, laser.getIrradiateBlockPos());
            if (hit != null) {
                Vec3 end = Sable.HELPER.getContaining(level, pos) instanceof ClientSubLevel ship
                    ? ship.renderPose(partialTick).transformPositionInverse(hit.end()) : hit.end();
                // 光束编译器将模型终点再沿发射轴平移半格。
                value = (float) (end.distanceTo(pos.getCenter()) - 0.5);
            }
        }
        length.set(value);
        boolean moving = !Float.isNaN(value);
        if (MovingLaserCache.setMoving(laser, moving)) {
            CacheableBERenderingPipeline.getInstance().update(laser);
        }
        return enhanced && !moving;
    }

    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/client/renderer/laser/LaserState;create("
            + "Ldev/dubhe/anvilcraft/block/entity/BaseLaserBlockEntity;Lcom/mojang/blaze3d/vertex/PoseStack;)"
            + "Ldev/dubhe/anvilcraft/client/renderer/laser/LaserState;"))
    private @Nullable LaserState aerospace$clipBeam(@Nullable LaserState state, @Share("beamLength") LocalFloatRef length) {
        if (state == null || Float.isNaN(length.get())) {
            return state;
        }
        return new LaserState(state.blockEntity(), state.pos(), length.get(), state.offset(), state.laserLevel(),
            state.gamma(), state.lensType(), state.pose(), state.laserAtlasSprite(), state.concreteAtlasSprite());
    }
}
