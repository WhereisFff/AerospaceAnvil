package dev.anvilcraft.aerospace.physics;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** 将引力源标识与服务端确认的船体关联，防止同一存储区的旧姿态影响新船。 */
public interface GravityOwnership {
    @Nullable UUID aerospace$owner(BlockPos source);

    void aerospace$bind(BlockPos source, UUID owner);
}
