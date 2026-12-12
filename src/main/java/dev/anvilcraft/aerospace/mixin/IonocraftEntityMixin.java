package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.GridAscent;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.entity.IonocraftEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.stream.Stream;

@Mixin(value = IonocraftEntity.class, remap = false)
abstract class IonocraftEntityMixin {
    @Shadow
    @Final
    private static double ASCENT_GAP;

    @WrapOperation(method = "limitGridAscent", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/entity/IonocraftEntity;getGridAscent("
            + "Lnet/minecraft/world/phys/AABB;DLjava/util/stream/Stream;)D"))
    private double aerospace$limitAscent(AABB box, double ascent, Stream<AABB> ranges, Operation<Double> original) {
        var level = ((IonocraftEntity) (Object) this).level();
        if (!ShipCoordinates.hasShips(level)) {
            return original.call(box, ascent, ranges);
        }
        var areas = ranges.toList();
        if (!GridAscent.hasMovingRange(level, areas)) {
            return original.call(box, ascent, areas.stream());
        }
        return GridAscent.limit(level, box, ascent, ASCENT_GAP, areas);
    }
}
