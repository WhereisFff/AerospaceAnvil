package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.entity.CauldronOutletEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Predicate;

@Mixin(value = CauldronOutletEntity.class, remap = false)
abstract class CauldronOutletEntityMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;"
            + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private <T extends Entity> List<T> aerospace$insideCauldron(
        ServerLevel level, EntityTypeTest<Entity, T> type, AABB bounds, Predicate<? super T> predicate, Operation<List<T>> original
    ) {
        CauldronOutletEntity outlet = (CauldronOutletEntity) (Object) this;
        return new StructureVolume(level, outlet.getCauldronPos(), bounds).filter(original.call(level, type, bounds, predicate));
    }
}
