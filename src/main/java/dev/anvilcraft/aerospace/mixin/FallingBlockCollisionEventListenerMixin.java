package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.physics.AcceleratorImpact;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.event.FallingBlockCollisionEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = FallingBlockCollisionEventListener.class, remap = false)
abstract class FallingBlockCollisionEventListenerMixin {
    @WrapOperation(method = "anvilCollisionCraft", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;position()Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aerospace$contactPosition(
        FallingBlockEntity anvil, Operation<Vec3> original, @Local(argsOnly = true) AnvilEvent.CollisionBlock event
    ) {
        var contact = ((AcceleratorImpact) anvil).aerospace$getContact();
        return contact != null && event.getPos().equals(contact.block()) ? contact.anvil() : original.call(anvil);
    }

    @WrapOperation(method = {"anvilCollisionCraft", "executeRecipe"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;getCenter()Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aerospace$targetCenter(
        BlockPos pos, Operation<Vec3> original, @Local(argsOnly = true) AnvilEvent.CollisionBlock event
    ) {
        var contact = ((AcceleratorImpact) event.getEntity()).aerospace$getContact();
        return contact != null && pos.equals(contact.block()) ? contact.center() : ShipCoordinates.center(event.getLevel(), pos);
    }

    @ModifyArg(method = "executeRecipe", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/item/ItemEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private static Vec3 aerospace$dropMotion(Vec3 motion, @Local(argsOnly = true) AnvilEvent.CollisionBlock event) {
        var contact = ((AcceleratorImpact) event.getEntity()).aerospace$getContact();
        return contact != null && event.getPos().equals(contact.block()) ? motion.add(contact.platform()) : motion;
    }
}
