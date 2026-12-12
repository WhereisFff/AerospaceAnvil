package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.client.ShipRender;
import dev.dubhe.anvilcraft.network.ChargeCollectorIncomingChargePacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChargeCollectorIncomingChargePacket.class, remap = false)
abstract class ChargeCollectorIncomingChargePacketMixin {
    @ModifyExpressionValue(method = "handleOnClient", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;getCenter()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aerospace$particleEndpoint(Vec3 point, @Local(argsOnly = true) Player player) {
        return ShipRender.world(player.level(), point);
    }
}
