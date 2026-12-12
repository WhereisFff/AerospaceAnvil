package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.aerospace.client.ShipRender;
import dev.dubhe.anvilcraft.api.tooltip.TooltipRenderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = TooltipRenderHelper.class, remap = false)
abstract class TooltipRenderHelperMixin {
    @WrapMethod(method = "renderOutline")
    private static void aerospace$projectOutline(
        PoseStack poses, VertexConsumer buffer, double x, double y, double z, BlockPos offset, VoxelShape shape, int color,
        Operation<Void> original
    ) {
        var level = Minecraft.getInstance().level;
        var frame = level == null || shape.isEmpty() ? null : ShipRender.pose(level, shape.bounds().move(offset).getCenter());
        if (frame == null) {
            original.call(poses, buffer, x, y, z, offset, shape, color);
            return;
        }
        Vec3 camera = frame.transformPositionInverse(new Vec3(x, y, z));
        poses.pushPose();
        try {
            ShipRender.rotate(poses, frame);
            original.call(poses, buffer, camera.x, camera.y, camera.z, offset, shape, color);
        } finally {
            poses.popPose();
        }
    }
}
