package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.CollectorRange;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.ryanhcode.sable.Sable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.Map;

// 目标方法由铁砧工艺以默认优先级加入实体，调用点注入需要更高的优先级。
@Mixin(value = {ItemEntity.class, ExperienceOrb.class}, priority = 1100)
abstract class CollectorEntityMixin {
    @WrapOperation(method = "anvilcraft$poach", remap = false, at = @At(value = "INVOKE", ordinal = 1,
        target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private <T extends BlockEntity> Object aerospace$collectors(Map<ChunkPos, List<T>> map, Object key, Operation<Object> original) {
        if (map.isEmpty()) {
            return List.of();
        }
        Entity entity = (Entity) (Object) this;
        Vec3 world = Sable.HELPER.projectOutOfSubLevel(entity.level(), entity.position());
        return List.copyOf(CollectorRange.nearby(entity.level(), world, 8, chunk -> map.getOrDefault(chunk, List.of())));
    }

    @WrapOperation(method = "anvilcraft$poach", remap = false, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/AABB;contains(Lnet/minecraft/world/phys/Vec3;)Z"))
    private boolean aerospace$inside(AABB area, Vec3 point, Operation<Boolean> original) {
        Entity entity = (Entity) (Object) this;
        var frame = Sable.HELPER.getContaining(entity.level(), area.getCenter());
        return original.call(area, ShipCoordinates.position(entity, frame, point));
    }
}
