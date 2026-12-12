package dev.anvilcraft.aerospace.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.aerospace.client.GridLines;
import dev.anvilcraft.aerospace.client.ShipRender;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.api.power.SimplePowerGrid;
import dev.ryanhcode.sable.Sable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SimplePowerGrid.class, remap = false)
abstract class SimplePowerGridMixin {
    @Inject(method = "collideFast", at = @At("HEAD"), cancellable = true)
    private void aerospace$activeDimension(AABB box, CallbackInfoReturnable<Boolean> cir, @Share("land") LocalBooleanRef land) {
        var level = Minecraft.getInstance().level;
        var grid = (SimplePowerGrid) (Object) this;
        if (level == null || !level.dimension().location().toString().equals(grid.getLevel())) {
            cir.setReturnValue(false);
        } else {
            land.set(GridLines.aboard(level, grid).isEmpty());
        }
    }

    @WrapOperation(method = "collideFast", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/AABB;intersects(Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean aerospace$clientRange(AABB range, AABB box, Operation<Boolean> original, @Share("land") LocalBooleanRef land,
        @Share("query") LocalRef<StructureVolume> query) {
        if (land.get()) {
            return original.call(range, box);
        }
        var level = Minecraft.getInstance().level;
        var ship = level == null ? null : Sable.HELPER.getContaining(level, range.getCenter());
        if (level == null || ship == null) {
            return original.call(range, box);
        }
        if (query.get() == null) {
            query.set(new StructureVolume(level, BlockPos.containing(box.getCenter()), box));
        }
        return query.get().intersects(range, ship);
    }

    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private void aerospace$visibleFromWorld(Vec3 camera, CallbackInfoReturnable<Boolean> cir) {
        Minecraft minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (cir.getReturnValueZ() || level == null) {
            return;
        }
        int distance = minecraft.options.getEffectiveRenderDistance() * 16;
        SimplePowerGrid grid = (SimplePowerGrid) (Object) this;
        for (var info : GridLines.aboard(level, grid)) {
            if (ShipRender.world(level, info.pos().getCenter()).closerThan(camera, distance)) {
                cir.setReturnValue(true);
                return;
            }
        }
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void aerospace$clearOutlines(CallbackInfo ci) {
        GridLines.release((SimplePowerGrid) (Object) this);
    }
}
