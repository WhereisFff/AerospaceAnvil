package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.dubhe.anvilcraft.entity.MagnetizedNodeEntity;
import dev.dubhe.anvilcraft.event.PlayerEventListener;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = PlayerEventListener.class, remap = false)
abstract class MagnetizedNodeInteractionMixin {
    @ModifyExpressionValue(method = "playerRightClickMagnetizedNode", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private static List<MagnetizedNodeEntity> aerospace$clickedNode(
        List<MagnetizedNodeEntity> candidates, @Local(argsOnly = true) PlayerInteractEvent.RightClickBlock event
    ) {
        return candidates.isEmpty() ? candidates : candidates.stream().filter(node -> node.blockPos.equals(event.getPos())).toList();
    }
}
