package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.client.GridLines;
import dev.dubhe.anvilcraft.api.power.SimplePowerGrid;
import dev.dubhe.anvilcraft.client.renderer.Line;
import dev.dubhe.anvilcraft.client.support.PowerGridSupport;
import dev.dubhe.anvilcraft.network.PowerGridSyncChunkPacket;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Set;

@Mixin(value = PowerGridSupport.class, remap = false)
abstract class PowerGridSupportMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/power/SimplePowerGrid;requestGridOutline()V"))
    private static void aerospace$requestGroups(SimplePowerGrid grid, Operation<Void> original) {
        GridLines lines = GridLines.moving(Minecraft.getInstance().level, grid);
        if (lines == null) {
            original.call(grid);
        } else {
            lines.request();
        }
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/power/SimplePowerGrid;getPowerGridBoundLines()Ljava/util/List;"))
    private static List<Line> aerospace$drawOutlines(SimplePowerGrid grid, Operation<List<Line>> original) {
        GridLines lines = GridLines.moving(Minecraft.getInstance().level, grid);
        return lines == null ? original.call(grid) : lines.outlines(aerospace$partialTick());
    }

    @WrapOperation(method = {"renderTransmitterLine", "renderEnhancedTransmitterLine"}, at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/power/SimplePowerGrid;getPowerTransmitterLines()Ljava/util/Set;"))
    private static Set<Line> aerospace$drawConnections(SimplePowerGrid grid, Operation<Set<Line>> original) {
        GridLines lines = GridLines.moving(Minecraft.getInstance().level, grid);
        return lines == null ? original.call(grid) : lines.transmitters(aerospace$partialTick());
    }

    @Unique
    private static float aerospace$partialTick() {
        Minecraft client = Minecraft.getInstance();
        return client.getTimer().getGameTimeDeltaPartialTick(client.isPaused());
    }

    @Inject(method = "mergeSyncChunk", at = @At("HEAD"), cancellable = true)
    private static void aerospace$emptyUpdate(PowerGridSyncChunkPacket packet, CallbackInfo ci) {
        if (packet.totalChunks() == 1 && packet.chunkIndex() == 0 && packet.components().isEmpty()) {
            PowerGridSupport.removeGrid(packet.gridId());
            ci.cancel();
        }
    }
}
