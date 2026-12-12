package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.block.multipart.AbstractMultiPartBlock;
import dev.dubhe.anvilcraft.event.anvil.AnvilEventListener;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AnvilEventListener.class, remap = false)
abstract class AnvilEventListenerMixin {
    @ModifyExpressionValue(method = "onLand", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;below()Lnet/minecraft/core/BlockPos;"))
    private static BlockPos aerospace$hit(BlockPos original, @Local(argsOnly = true) AnvilEvent.OnLand event) {
        return event.getPos().relative(AnvilLanding.support(event.getEntity()));
    }

    @ModifyExpressionValue(method = "handleNeoAnvilRecipe", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/event/AnvilEvent$OnLand;getPos()Lnet/minecraft/core/BlockPos;"))
    private static BlockPos aerospace$recipeOrigin(BlockPos original, @Local(argsOnly = true) AnvilEvent.OnLand event) {
        return AnvilLanding.recipeOrigin(event);
    }

    @WrapOperation(method = "onLand", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/event/anvil/AnvilEventListener;hasStonecutterBelow("
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private static boolean aerospace$stonecutter(
        Level level, BlockPos pos, BlockState state, Operation<Boolean> original, @Local(argsOnly = true) AnvilEvent.OnLand event
    ) {
        if (Sable.HELPER.getContaining(level, pos) == null) {
            return original.call(level, pos, state);
        }
        Direction down = AnvilLanding.support(event.getEntity());
        if (state.getBlock() instanceof AbstractMultiPartBlock<?> block) {
            return aerospace$underPart(level, pos, state, down, block);
        }
        BlockPos base = pos.relative(down);
        return ShipCoordinates.sameFrame(level, pos, base) && level.getBlockState(base).is(Blocks.STONECUTTER);
    }

    @Unique
    private static <P extends Enum<P>> boolean aerospace$underPart(
        Level level, BlockPos pos, BlockState state, Direction down, AbstractMultiPartBlock<P> block
    ) {
        for (P part : block.getParts()) {
            BlockPos cell = pos.offset(block.offsetFrom(state, part));
            BlockPos base = cell.relative(down);
            if (ShipCoordinates.sameFrame(level, pos, cell) && ShipCoordinates.sameFrame(level, pos, base)
                && level.getBlockState(cell).is(block) && level.getBlockState(base).is(Blocks.STONECUTTER)) {
                return true;
            }
        }
        return false;
    }
}
