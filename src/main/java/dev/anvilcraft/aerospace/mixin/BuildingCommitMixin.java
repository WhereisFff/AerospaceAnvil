package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.dubhe.anvilcraft.building.BuildingCommit;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.SableCommonEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BuildingCommit.class, remap = false)
abstract class BuildingCommitMixin {
    @WrapOperation(method = "set", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;"
            + "Z)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState aerospace$updatePhysics(
        LevelChunkSection section, int x, int y, int z, BlockState state, boolean lock, Operation<BlockState> original,
        @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos, @Local LevelChunk chunk
    ) {
        BlockState previous = original.call(section, x, y, z, state, lock);
        if (level instanceof ServerLevel server && previous != state) {
            // 蓝图批量写入绕过 LevelChunk.setBlockState，必须补发同一份物理与结构变更通知。
            SableCommonEvents.handleBlockChange(server, chunk, pos.getX(), pos.getY(), pos.getZ(), previous, state);
            var ship = Sable.HELPER.getContaining(level, pos);
            if (ship != null && !ship.isRemoved()) {
                ship.getPlot().onBlockChange(pos, state);
                ship.updateBoundingBox();
            }
        }
        return previous;
    }
}
