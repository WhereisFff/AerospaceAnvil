package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.recipe.anvil.procedural.ProceduralProcessStepManager;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ProceduralProcessStepManager.class, remap = false)
abstract class ProceduralProcessStepMixin {
    @ModifyExpressionValue(method = "checkAnyMatches", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/event/AnvilEvent$OnLand;getPos()Lnet/minecraft/core/BlockPos;"))
    private static BlockPos aerospace$recipeOrigin(BlockPos original, @Local(argsOnly = true) AnvilEvent.OnLand event) {
        return AnvilLanding.recipeOrigin(event);
    }
}
