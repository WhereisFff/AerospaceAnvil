package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.physics.AcceleratorImpact;
import dev.dubhe.anvilcraft.api.entity.IAnvilCraftEntityExtension;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
abstract class AcceleratorCollisionMixin {
    @WrapMethod(method = "move")
    private void aerospace$collectContacts(MoverType type, Vec3 movement, Operation<Void> original) {
        Entity entity = (Entity) (Object) this;
        if (!(entity instanceof FallingBlockEntity falling) || entity.level().isClientSide
            || entity instanceof IAnvilCraftEntityExtension extension && !extension.anvilcraft$canCollisionCraft()) {
            original.call(type, movement);
            return;
        }
        var impact = (AcceleratorImpact) falling;
        impact.aerospace$beginMove(entity.getDeltaMovement());
        boolean complete = false;
        try {
            original.call(type, movement);
            complete = true;
        } finally {
            impact.aerospace$finishMove(complete);
        }
    }

    @WrapOperation(
        method = "move",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;collide("
            + "Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;")
    )
    private Vec3 aerospace$recordContact(Entity entity, Vec3 movement, Operation<Vec3> original) {
        Vec3 resolved = original.call(entity, movement);
        if (entity instanceof AcceleratorImpact impact) {
            impact.aerospace$recordImpact(movement, resolved);
        }
        return resolved;
    }
}
