package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.block.GiantAnvilBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = GiantAnvilBlock.class, remap = false)
abstract class GiantAnvilBlockMixin {
    @ModifyArg(method = "onLand", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/event/AnvilEvent$OnLand;<init>(Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/item/FallingBlockEntity;F)V"), index = 1)
    private BlockPos aerospace$pressFace(
        BlockPos bottom, @Local(argsOnly = true) BlockPos center, @Local(argsOnly = true) FallingBlockEntity anvil
    ) {
        return AnvilLanding.offset(center, AnvilLanding.support(anvil), bottom.getX() - center.getX(), -1, bottom.getZ() - center.getZ());
    }
}
