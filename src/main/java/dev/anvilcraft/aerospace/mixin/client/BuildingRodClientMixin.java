package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.client.ShipRender;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.client.building.BuildingRodClient;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BuildingRodClient.class, remap = false)
abstract class BuildingRodClientMixin {
    @Shadow
    private static @Nullable BlockPos first;
    @Shadow
    private static @Nullable BlockPos target;
    @Shadow
    private static @Nullable BlockHitResult currentHit;
    @Shadow
    private static BlockPos blueprintOffset;

    @WrapOperation(method = "updateTarget", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;distanceTo(Lnet/minecraft/world/phys/Vec3;)D"))
    private static double aerospace$distance(Vec3 eye, Vec3 hit, Operation<Double> original) {
        var level = Minecraft.getInstance().level;
        return original.call(eye, level == null ? hit : ShipRender.world(level, hit));
    }

    @ModifyExpressionValue(method = "viewRotation", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;getDirection()Lnet/minecraft/core/Direction;"))
    private static Direction aerospace$localFacing(Direction original) {
        Minecraft client = Minecraft.getInstance();
        if (target == null || client.level == null || client.player == null) {
            return original;
        }
        var pose = ShipRender.pose(client.level, target.getCenter());
        if (pose == null) {
            return original;
        }
        Vec3 local = pose.transformNormalInverse(client.player.getLookAngle());
        return Direction.getNearest(local.x, 0, local.z);
    }

    @Inject(method = "updateTarget", at = @At("RETURN"))
    private static void aerospace$checkSelection(CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (first != null && target != null && level != null && !ShipCoordinates.sameFrame(level, first, target)) {
            target = null;
            currentHit = null;
            blueprintOffset = BlockPos.ZERO;
        }
    }
}
