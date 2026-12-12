package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.physics.PressGrid;
import dev.dubhe.anvilcraft.recipe.multiblock.MultiblockInput;
import dev.dubhe.anvilcraft.recipe.multiblock.MultiblockUtil;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MultiblockUtil.class, remap = false)
abstract class MultiblockMatchMixin {
    @ModifyExpressionValue(method = "match", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;offset(III)Lnet/minecraft/core/BlockPos;"))
    private static BlockPos aerospace$inputCorner(BlockPos corner, @Local(argsOnly = true) MultiblockInput input) {
        return PressGrid.corner(input.centerPos(), corner);
    }
}
