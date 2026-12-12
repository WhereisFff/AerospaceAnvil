package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.network.GravityShipPacket;
import dev.dubhe.anvilcraft.util.GravityManager;
import dev.dubhe.anvilcraft.util.GravityType;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = GravityManager.class, remap = false)
abstract class GravitySourceManagerMixin {
    @WrapMethod(method = "getNetGravityVectorForFallingBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;"
        + "Ldev/dubhe/anvilcraft/util/GravityType;)Lnet/minecraft/world/phys/Vec3;")
    private static Vec3 aerospace$localGravity(Level level, Vec3 position, GravityType type, Operation<Vec3> original) {
        SubLevel ship = Sable.HELPER.getContaining(level, position);
        if (ship == null) {
            return original.call(level, position, type);
        }
        // 方块的支撑面在船内判断，重力和天体引力都在世界位置采样。
        Vec3 world = ship.logicalPose().transformPosition(position);
        return ship.logicalPose().transformNormalInverse(original.call(level, world, type));
    }

    @ModifyArg(method = "syncTo", at = @At(value = "INVOKE",
        target = "Lnet/neoforged/neoforge/network/PacketDistributor;sendToPlayer(Lnet/minecraft/server/level/ServerPlayer;"
            + "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;"
            + "[Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"), index = 1)
    private static CustomPacketPayload aerospace$syncSources(CustomPacketPayload payload, @Local(argsOnly = true) ServerPlayer player) {
        return GravityShipPacket.forPlayer(player, GravityShipPacket.attach(player.level(), payload));
    }
}
