package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.physics.PressGrid;
import dev.dubhe.anvilcraft.recipe.multiblock.MultiblockConversionRecipe;
import dev.dubhe.anvilcraft.recipe.multiblock.MultiblockInput;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = MultiblockConversionRecipe.class, remap = false)
abstract class MultiblockConversionMixin {
    @ModifyVariable(method = "assemble", argsOnly = true, ordinal = 1,
        at = @At(value = "NEW", target = "net/minecraft/core/BlockPos$MutableBlockPos", ordinal = 0))
    private BlockPos aerospace$outputOrigin(BlockPos corner, @Local(argsOnly = true) MultiblockInput input) {
        // 读取输入方块实体后再切换原点。成品的部件编号始终按船内的上下层定义。
        return corner instanceof PressGrid grid ? grid.lowerCorner(input.size()) : corner;
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/recipe/multiblock/MultiblockInput;"
            + "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState aerospace$previousState(
        MultiblockInput input, int x, int y, int z, Operation<BlockState> original
    ) {
        if (input.centerPos() instanceof PressGrid grid) {
            BlockPos cell = grid.inputCell(input.size(), x, y, z);
            return original.call(input, cell.getX(), cell.getY(), cell.getZ());
        }
        return original.call(input, x, y, z);
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getBlockState("
            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState aerospace$neighbor(
        Level level, BlockPos pos, Operation<BlockState> original, @Local(argsOnly = true) MultiblockInput input
    ) {
        return ShipCoordinates.sameFrame(level, input.centerPos(), pos) ? original.call(level, pos) : Blocks.AIR.defaultBlockState();
    }

    @WrapWithCondition(method = "*", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;neighborShapeChanged(Lnet/minecraft/core/Direction;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;II)V"))
    private static boolean aerospace$connected(
        Level level, Direction face, BlockState neighbor, BlockPos pos, BlockPos source, int flags, int depth
    ) {
        return ShipCoordinates.sameFrame(level, pos, source);
    }
}
