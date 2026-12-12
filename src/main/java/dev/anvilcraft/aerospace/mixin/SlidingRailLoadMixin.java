package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.api.sliding.SlidingRailLoad;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = SlidingRailLoad.class, remap = false)
abstract class SlidingRailLoadMixin {
    @WrapOperation(method = {"hasBlockLoad", "hasItemLoad"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerLevel;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private static <T extends Entity> List<T> aerospace$actualLoad(
        ServerLevel level, Class<T> type, AABB bounds, Operation<List<T>> original, @Local(argsOnly = true) BlockPos pos
    ) {
        return new StructureVolume(level, pos, bounds).filter(original.call(level, type, bounds));
    }
}
