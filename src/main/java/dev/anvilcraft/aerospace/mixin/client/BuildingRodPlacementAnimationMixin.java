package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Transformation;
import dev.anvilcraft.aerospace.client.ShipRender;
import dev.dubhe.anvilcraft.client.building.BuildingRodPlacementAnimation;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.pipeline.TransformingVertexPipeline;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BuildingRodPlacementAnimation.class, remap = false)
abstract class BuildingRodPlacementAnimationMixin {
    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD", ordinal = 0,
        target = "Ldev/dubhe/anvilcraft/client/building/BuildingRodPlacementAnimation$Batch;origin:Lnet/minecraft/core/BlockPos;"))
    private static BlockPos aerospace$batchSpace(
        BlockPos origin, @Local(argsOnly = true) ClientLevel level, @Local(argsOnly = true) RenderLevelStageEvent event,
        @Local LocalRef<Vec3> camera, @Local LocalRef<VertexConsumer> vertices, @Share("ship") LocalRef<Pose3dc> pose
    ) {
        Pose3dc frame = ShipRender.pose(level, origin.getCenter());
        pose.set(frame);
        Vec3 eye = event.getCamera().getPosition();
        camera.set(frame == null ? eye : frame.transformPositionInverse(eye));
        if (frame != null) {
            var scale = frame.scale();
            var transform = new Transformation(null, new Quaternionf(frame.orientation()),
                new Vector3f((float) scale.x(), (float) scale.y(), (float) scale.z()), null);
            vertices.set(new TransformingVertexPipeline(vertices.get(), transform));
        }
        return origin;
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V"))
    private static void aerospace$placedModel(
        PoseStack poses, double x, double y, double z, Operation<Void> original, @Share("ship") LocalRef<Pose3dc> pose
    ) {
        if (pose.get() != null) {
            ShipRender.rotate(poses, pose.get());
        }
        original.call(poses, x, y, z);
    }
}
