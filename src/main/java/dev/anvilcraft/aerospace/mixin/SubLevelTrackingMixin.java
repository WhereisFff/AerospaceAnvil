package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.network.udp.SableUDPServer;
import dev.ryanhcode.sable.sublevel.system.SubLevelTrackingSystem;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Mixin(value = SubLevelTrackingSystem.class, remap = false)
abstract class SubLevelTrackingMixin {
    @Unique
    private final Set<UUID> aerospace$starting = new HashSet<>();

    @Inject(method = "tick", at = @At("HEAD"))
    private void aerospace$beginTick(CallbackInfo ci) {
        this.aerospace$starting.clear();
    }

    @Inject(method = "sendFullSync", at = @At("RETURN"))
    private void aerospace$initialSync(CallbackInfo ci, @Local(argsOnly = true) ServerPlayer player) {
        this.aerospace$starting.add(player.getUUID());
    }

    @WrapOperation(method = "sendMovementUpdates", at = @At(value = "INVOKE",
        target = "Ldev/ryanhcode/sable/network/udp/SableUDPServer;isConnectedTo(Lnet/minecraft/server/level/ServerPlayer;)Z"))
    private boolean aerospace$orderedFirstPose(SableUDPServer server, ServerPlayer player, Operation<Boolean> original) {
        // 首次追踪时让姿态与建船、区块数据走同一个有序通道，避免客户端先收到缺少船体身份的移动包。
        return !this.aerospace$starting.contains(player.getUUID()) && original.call(server, player);
    }
}
