package dev.anvilcraft.aerospace.physics;

import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 同步下落铁砧相对于飞艇的位置，使客户端可以使用甲板的姿态还原实体位置。
 */
public interface FallingAnvilPosition {
    void aerospace$recordPosition(SubLevel ship);

    void aerospace$recordTurn(SubLevel ship, BlockPos ring);

    boolean aerospace$applyClientPosition();

    void aerospace$syncPosition();

    @Nullable SubLevel aerospace$getPositionFrame();

    Vec3 aerospace$getLocalPosition(SubLevel frame, float partialTick);
}
