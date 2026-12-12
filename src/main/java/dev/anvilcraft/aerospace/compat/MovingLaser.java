package dev.anvilcraft.aerospace.compat;

import org.jspecify.annotations.Nullable;

/** 供激光组件读取本次发射实际使用的跨结构线段。 */
public interface MovingLaser {
    LaserBeam.@Nullable Hit aerospace$getBeam();
}
