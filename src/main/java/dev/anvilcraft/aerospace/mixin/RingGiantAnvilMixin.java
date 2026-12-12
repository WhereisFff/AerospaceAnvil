package dev.anvilcraft.aerospace.mixin;

import dev.anvilcraft.aerospace.compat.ShipAccelerator;
import dev.dubhe.anvilcraft.block.entity.AccelerationRingBlockEntity;
import dev.dubhe.anvilcraft.block.entity.DeflectionRingBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {AccelerationRingBlockEntity.class, DeflectionRingBlockEntity.class}, remap = false)
abstract class RingGiantAnvilMixin {
    @Inject(method = "attractGianAnvil", at = @At("HEAD"), cancellable = true)
    private void aerospace$liftGiant(CallbackInfo ci) {
        BlockEntity ring = (BlockEntity) (Object) this;
        if (ring.getLevel() != null && Sable.HELPER.getContaining(ring.getLevel(), ring.getBlockPos()) instanceof ServerSubLevel ship
            && ShipAccelerator.liftGiant(ship, ring.getBlockPos())) {
            ci.cancel();
        }
    }
}
