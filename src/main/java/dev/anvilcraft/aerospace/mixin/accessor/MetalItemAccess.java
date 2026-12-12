package dev.anvilcraft.aerospace.mixin.accessor;

import dev.dubhe.anvilcraft.entity.MagnetizedNodeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

/** 复用铁砧工艺的金属判定、涡流减速系数和填芯消耗规则。 */
@Mixin(value = ItemEntity.class, remap = false, priority = 900)
public interface MetalItemAccess {
    @Invoker("anvilcraft$getMaterialKey")
    @Nullable String aerospace$material(ItemStack item);

    @Invoker("anvilcraft$fillHollowMagnet")
    boolean aerospace$fillMagnet(BlockPos pos);

    @Accessor("MATERIAL_MAP")
    static Map<String, Double> aerospace$drag() {
        throw new AssertionError("金属减速系数访问器未应用");
    }

    @Accessor("anvilcraft$magnetizedNode")
    @Nullable MagnetizedNodeEntity aerospace$node();
}
