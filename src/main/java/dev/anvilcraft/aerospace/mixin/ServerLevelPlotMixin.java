package dev.anvilcraft.aerospace.mixin;

import dev.anvilcraft.aerospace.magnet.MagnetCapture;
import dev.anvilcraft.aerospace.magnet.MagnetIndex;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;
import java.util.Set;

@Mixin(value = ServerLevelPlot.class, remap = false)
abstract class ServerLevelPlotMixin implements MagnetIndex {
    @Unique
    private final Set<BlockPos> aerospace$activeMagnets = new HashSet<>();
    @Unique
    private BlockPos @Nullable [] aerospace$magnetSnapshot;

    @Shadow
    public abstract ServerSubLevel getSubLevel();

    @Inject(method = "onBlockChange", at = @At("TAIL"))
    private void aerospace$updateMagnets(BlockPos pos, BlockState state, CallbackInfo ci) {
        this.aerospace$updateMagnet(pos, state);
    }

    @Override
    public void aerospace$updateMagnet(BlockPos pos, BlockState state) {
        boolean changed = MagnetCapture.isActive(state) ? this.aerospace$activeMagnets.add(pos.immutable())
            : this.aerospace$activeMagnets.remove(pos);
        if (changed) {
            this.aerospace$magnetSnapshot = null;
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void aerospace$attractNearbyAnvils(CallbackInfo ci) {
        if (this.aerospace$activeMagnets.isEmpty()) {
            return;
        }
        // 吸附会重入邻居更新。本轮继续遍历原快照，集合变化后才为下一轮重建。
        if (this.aerospace$magnetSnapshot == null) {
            this.aerospace$magnetSnapshot = this.aerospace$activeMagnets.toArray(BlockPos[]::new);
        }
        ServerSubLevel subLevel = this.getSubLevel();
        for (BlockPos pos : this.aerospace$magnetSnapshot) {
            MagnetCapture.attract(subLevel.getLevel(), pos, subLevel);
        }
    }
}
