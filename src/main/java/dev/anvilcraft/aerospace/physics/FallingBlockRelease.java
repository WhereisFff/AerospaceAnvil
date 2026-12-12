package dev.anvilcraft.aerospace.physics;

import net.minecraft.core.BlockPos;

/** 记录船上方块脱离的游戏刻，使普通和巨型下落方块从下一刻开始积分。 */
public interface FallingBlockRelease {
    void aerospace$recordRelease(BlockPos pos);

    boolean aerospace$consumeReleaseTick();
}
