package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.aerospace.client.ShipRender;
import dev.dubhe.anvilcraft.client.building.BuildingRodRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BuildingRodRenderer.class, remap = false)
abstract class BuildingRodRendererMixin {
    @WrapOperation(method = "renderCopy", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V"))
    private static void aerospace$blueprint(PoseStack poses, double x, double y, double z, Operation<Void> original) {
        ShipRender.translate(poses, x, y, z);
    }

    @WrapMethod(method = "renderMaterial")
    private static void aerospace$material(RenderLevelStageEvent event, ClientLevel level, Operation<Void> original) {
        BlockPos target = BuildingRodClientAccess.aerospace$target();
        var frame = target == null ? null : ShipRender.pose(level, target.getCenter());
        if (frame == null) {
            original.call(event, level);
            return;
        }
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        try {
            ShipRender.rotate(poses, frame);
            original.call(event, level);
        } finally {
            poses.popPose();
        }
    }

    @ModifyExpressionValue(method = "renderMaterial", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aerospace$localCamera(Vec3 camera) {
        var level = Minecraft.getInstance().level;
        BlockPos target = BuildingRodClientAccess.aerospace$target();
        var frame = level == null || target == null ? null : ShipRender.pose(level, target.getCenter());
        return frame == null ? camera : frame.transformPositionInverse(camera);
    }

    @WrapOperation(method = "renderProjection", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLineBox(Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/phys/AABB;FFFF)V"))
    private static void aerospace$selection(
        PoseStack poses, VertexConsumer vertices, AABB box, float red, float green, float blue, float alpha, Operation<Void> original
    ) {
        Minecraft client = Minecraft.getInstance();
        Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
        var frame = client.level == null ? null : ShipRender.pose(client.level, box.getCenter().add(camera));
        if (frame == null) {
            original.call(poses, vertices, box, red, green, blue, alpha);
            return;
        }
        poses.pushPose();
        try {
            ShipRender.rotate(poses, frame);
            AABB local = box.move(camera.subtract(frame.transformPositionInverse(camera)));
            original.call(poses, vertices, local, red, green, blue, alpha);
        } finally {
            poses.popPose();
        }
    }
}
