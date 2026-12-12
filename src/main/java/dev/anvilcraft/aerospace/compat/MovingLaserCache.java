package dev.anvilcraft.aerospace.compat;

import dev.dubhe.anvilcraft.block.entity.BaseLaserBlockEntity;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** 在客户端重建区块光束缓存时跳过已由动态方块实体渲染器绘制的激光器。 */
public final class MovingLaserCache {
    private static final Set<BaseLaserBlockEntity> MOVING = Collections.newSetFromMap(new WeakHashMap<>());

    private MovingLaserCache() {
    }

    public static boolean setMoving(BaseLaserBlockEntity laser, boolean moving) {
        return moving ? MOVING.add(laser) : MOVING.remove(laser);
    }

    public static boolean contains(BaseLaserBlockEntity laser) {
        return MOVING.contains(laser);
    }
}
