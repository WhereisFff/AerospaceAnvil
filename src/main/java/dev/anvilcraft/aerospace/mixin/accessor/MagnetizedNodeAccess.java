package dev.anvilcraft.aerospace.mixin.accessor;

import dev.dubhe.anvilcraft.entity.MagnetizedNodeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 组装移动支撑方块时复用节点自身的同步数据更新。 */
@Mixin(value = MagnetizedNodeEntity.class, remap = false)
public interface MagnetizedNodeAccess {
    @Invoker("setSupport")
    void aerospace$setSupport(BlockPos pos, BlockState state);
}
