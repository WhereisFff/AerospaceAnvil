package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.entity.MagnetizedNodeEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Predicate;

@Mixin(value = MagnetizedNodeEntity.class, remap = false)
abstract class MagnetizedNodeMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;"
            + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<ItemEntity> aerospace$items(
        Level level, EntityTypeTest<Entity, ItemEntity> type, AABB area,
        Predicate<? super ItemEntity> filter, Operation<List<ItemEntity>> original
    ) {
        List<ItemEntity> items = original.call(level, type, area, filter);
        if (items.isEmpty()) {
            return items;
        }
        var node = (MagnetizedNodeEntity) (Object) this;
        return new StructureVolume(level, node.blockPos, area).filter(items);
    }
}
