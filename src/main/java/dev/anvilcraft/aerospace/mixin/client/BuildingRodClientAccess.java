package dev.anvilcraft.aerospace.mixin.client;

import dev.dubhe.anvilcraft.client.building.BuildingRodClient;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 材料预览以当前选区所属结构为参考系。 */
@Mixin(value = BuildingRodClient.class, remap = false)
public interface BuildingRodClientAccess {
    @Accessor("target")
    static @Nullable BlockPos aerospace$target() {
        throw new AssertionError("建筑杖目标访问器未应用");
    }
}
