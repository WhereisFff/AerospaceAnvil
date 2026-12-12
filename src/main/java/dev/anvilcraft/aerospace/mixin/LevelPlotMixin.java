package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LevelPlot.class, remap = false)
abstract class LevelPlotMixin {
    @WrapOperation(method = "expandIfNecessary", at = @At(value = "INVOKE",
        target = "Ldev/ryanhcode/sable/sublevel/plot/LevelPlot;newEmptyChunk(Lnet/minecraft/world/level/ChunkPos;)V"))
    private void aerospace$lightingMargin(LevelPlot plot, ChunkPos chunk, Operation<Void> original) {
        // Sable 给新方块留两格光照边距，越过存储区后相邻区块的索引超出当前船的区块数组。
        if (plot.contains(chunk)) {
            original.call(plot, chunk);
        }
    }
}
