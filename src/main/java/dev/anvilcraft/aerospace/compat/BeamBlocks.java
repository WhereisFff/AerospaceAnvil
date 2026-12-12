package dev.anvilcraft.aerospace.compat;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.Nullable;

/** 光束在一个坐标系内连续读方块，只在跨区块时校验归属，不为追踪加载区块。 */
final class BeamBlocks {
    private final Level level;
    private final @Nullable SubLevel frame;
    private long lastChunk = ChunkPos.INVALID_CHUNK_POS;
    private @Nullable ChunkAccess chunk;

    BeamBlocks(Level level, @Nullable SubLevel frame) {
        this.level = level;
        this.frame = frame;
    }

    @Nullable BlockState get(BlockPos pos) {
        if (this.level.isOutsideBuildHeight(pos)) {
            return null;
        }
        long key = ChunkPos.asLong(pos);
        if (key != this.lastChunk) {
            this.lastChunk = key;
            this.chunk = Sable.HELPER.getContaining(this.level, pos) == this.frame && this.level.hasChunkAt(pos)
                ? this.level.getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), ChunkStatus.FULL, false) : null;
        }
        return this.chunk == null ? null : this.chunk.getBlockState(pos);
    }
}
