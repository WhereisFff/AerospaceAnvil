package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.anvilcraft.aerospace.physics.PressGrid;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.event.giantanvil.GiantAnvilLandingEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GiantAnvilLandingEventListener.class, remap = false)
abstract class GiantAnvilCraftMixin {
    @ModifyExpressionValue(method = "handleMultiblock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;below(I)Lnet/minecraft/core/BlockPos;"))
    private static BlockPos aerospace$table(BlockPos original, @Local(argsOnly = true) AnvilEvent.GiantOnLand event) {
        Direction support = AnvilLanding.support(event.getEntity());
        return support == Direction.DOWN ? original : new PressGrid(event.getPos().relative(support, 2), support);
    }

    @ModifyExpressionValue(method = "handleMultiblock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;offset(III)Lnet/minecraft/core/BlockPos;"))
    private static BlockPos aerospace$inputCorner(BlockPos corner, @Local BlockPos table) {
        return PressGrid.corner(table, corner);
    }

    @WrapOperation(method = "findCraftingTableSize", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getBlockState("
            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState aerospace$tablePart(
        Level level, BlockPos pos, Operation<BlockState> original, @Local(argsOnly = true) BlockPos center
    ) {
        return ShipCoordinates.sameFrame(level, center, pos) ? original.call(level, pos) : Blocks.AIR.defaultBlockState();
    }

    @ModifyReturnValue(method = "findCraftingTableSize", at = @At("RETURN"))
    private static int aerospace$inputSize(int size, BlockPos center, Level level) {
        int half = size / 2;
        return size == 0 || ShipCoordinates.sameFrame(level, center, center.offset(-half, -size, -half))
            && ShipCoordinates.sameFrame(level, center, center.offset(half, -size, half)) ? size : 0;
    }
}
