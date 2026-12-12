package dev.anvilcraft.aerospace.mixin.accessor;

import dev.dubhe.anvilcraft.entity.FallingSpectralBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 在船体碰撞与落地位置查询中复用幻灵方块自身的穿透规则。 */
@Mixin(value = FallingSpectralBlockEntity.class, remap = false)
public interface SpectralCollisionAccess {
    @Invoker("shouldIgnoreBlockInMovement")
    static boolean aerospace$ignores(BlockState state) {
        throw new AssertionError();
    }
}
