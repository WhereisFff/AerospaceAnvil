package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.dubhe.anvilcraft.network.HammerChangeBlockPacket;
import dev.ryanhcode.sable.Sable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = HammerChangeBlockPacket.class, remap = false)
abstract class HammerChangeBlockPacketMixin {
    @WrapOperation(method = "handleOnServer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
    private double aerospace$hammerReach(Vec3 target, Vec3 eye, Operation<Double> original, @Local(argsOnly = true) Player player) {
        return original.call(Sable.HELPER.projectOutOfSubLevel(player.level(), target), eye);
    }
}
