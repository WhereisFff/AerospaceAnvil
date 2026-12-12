package dev.anvilcraft.aerospace.physics;

import net.minecraft.core.Direction;
import org.joml.Quaternionf;

/**
 * 保存下落方块脱离结构时的模型朝向，使服务端放置和客户端渲染使用同一旋转。
 */
public interface FallingBlockOrientation {
    Quaternionf aerospace$getOrientation();

    void aerospace$setOrientation(Quaternionf orientation);

    /** 接触方向独立于模型，铁砧落成方块后仍需按实际支撑面处理砸制事件。 */
    Direction aerospace$support();

    void aerospace$setSupport(Direction direction);
}
