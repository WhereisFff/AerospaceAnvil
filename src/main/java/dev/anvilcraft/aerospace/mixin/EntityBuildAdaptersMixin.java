package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.aerospace.compat.BlueprintCoordinates;
import dev.dubhe.anvilcraft.building.BuildingEntityOp;
import dev.dubhe.anvilcraft.building.EntityBuildAdapters;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = EntityBuildAdapters.class, remap = false)
abstract class EntityBuildAdaptersMixin {
    @ModifyReturnValue(method = "spawn", at = @At("RETURN"))
    private static @Nullable Entity aerospace$release(@Nullable Entity entity, ServerLevel level, BuildingEntityOp plan) {
        if (entity != null && plan.entityNbt() != null) {
            BlueprintCoordinates.restoreMotion(entity, plan.entityNbt());
        }
        return entity;
    }
}
