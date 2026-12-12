package dev.anvilcraft.aerospace.mixin.accessor;

import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 读取原版禁止成块标记，让动态结构上的捕获遵守下落实体的放置限制。 */
@Mixin(FallingBlockEntity.class)
public interface FallingBlockAccess {
    @Accessor("cancelDrop")
    boolean aerospace$cancelDrop();
}
