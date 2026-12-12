package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.anvilcraft.aerospace.physics.FallingAnvilPosition;
import dev.anvilcraft.aerospace.physics.FallingBlockOrientation;
import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.anvilcraft.aerospace.physics.FallingBlockRelease;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.entity.FallingSpectralBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FallingSpectralBlockEntity.class, remap = false)
abstract class FallingSpectralBlockMixin {
    @Inject(method = "fall", at = @At("RETURN"))
    private static void aerospace$recordRelease(
        Level level, BlockPos pos, BlockState state, boolean updateBlock, boolean ghost,
        CallbackInfoReturnable<FallingSpectralBlockEntity> cir
    ) {
        ((FallingBlockRelease) cir.getReturnValue()).aerospace$recordRelease(pos);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void aerospace$alignRelease(CallbackInfo ci) {
        if (((FallingBlockRelease) this).aerospace$consumeReleaseTick() || ((FallingAnvilPosition) this).aerospace$applyClientPosition()) {
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void aerospace$syncPosition(CallbackInfo ci) {
        ((FallingAnvilPosition) this).aerospace$syncPosition();
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/entity/FallingSpectralBlockEntity;onGround()Z"))
    private boolean aerospace$checkSupport(FallingSpectralBlockEntity entity, Operation<Boolean> original,
                                           @Share("landing") LocalRef<BlockPos> position) {
        AnvilLanding landing = AnvilLanding.resolve(entity, original.call(entity));
        ((FallingBlockOrientation) entity).aerospace$setSupport(landing.support());
        position.set(landing.position());
        return landing.grounded();
    }

    @ModifyArg(
        method = "tick",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/api/event/AnvilEvent$OnLand;"
            + "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/entity/item/FallingBlockEntity;F)V"),
        index = 1
    )
    private BlockPos aerospace$landingPos(BlockPos original, @Share("landing") LocalRef<BlockPos> position) {
        return position.get() == null ? original : position.get();
    }

    @WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;")
    )
    private Vec3 aerospace$relativeDrag(Vec3 motion, double drag, Operation<Vec3> original) {
        Vec3 air = FallingBlockPhysics.airVelocity((FallingSpectralBlockEntity) (Object) this);
        return original.call(motion.subtract(air), drag).add(air);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"))
    private Event aerospace$localPress(IEventBus bus, Event event, Operation<Event> original) {
        if (event instanceof AnvilEvent.OnLand hit && !ShipCoordinates.sameFrame(hit.getLevel(),
            hit.getPos(), hit.getPos().relative(AnvilLanding.support(hit.getEntity())))) {
            return event;
        }
        return original.call(bus, event);
    }
}
