package dev.anvilcraft.aerospace.physics;

import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 在一次实体移动期间收集 Sable 接触，沿用铁砧工艺的碰撞事件和配方处理。
 */
public interface AcceleratorImpact {
    void aerospace$beginMove(Vec3 velocity);

    void aerospace$contact(SubLevel ship, LevelReusedVectors sink);

    @Nullable AnvilContact aerospace$getContact();

    void aerospace$finishMove(boolean completed);

    void aerospace$recordImpact(Vec3 requested, Vec3 resolved);

    BlockPos aerospace$impactBlock(BlockPos original);
}
