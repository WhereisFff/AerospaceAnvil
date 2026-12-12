package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.dubhe.anvilcraft.network.RedstoneWirePowerRequestPacket;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RedstoneWirePowerRequestPacket.class, remap = false)
abstract class RedstoneWirePowerRequestPacketMixin {
    @WrapOperation(method = "handleOnServer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;distSqr(Lnet/minecraft/core/Vec3i;)D"))
    private double aerospace$wireDistance(
        BlockPos observer, Vec3i wire, Operation<Double> original, @Local(argsOnly = true) Player player
    ) {
        SubLevel ship = Sable.HELPER.getContaining(player.level(), wire);
        return ship == null ? original.call(observer, wire)
            : observer.getCenter().distanceToSqr(ship.logicalPose().transformPosition(Vec3.atCenterOf(wire)));
    }
}
