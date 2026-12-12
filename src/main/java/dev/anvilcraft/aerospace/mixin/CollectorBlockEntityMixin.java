package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.block.entity.ExpCollectorBlockEntity;
import dev.dubhe.anvilcraft.block.entity.ItemCollectorBlockEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = {ItemCollectorBlockEntity.class, ExpCollectorBlockEntity.class}, remap = false)
abstract class CollectorBlockEntityMixin {
    @WrapOperation(method = "gridTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private <T extends Entity> List<T> aerospace$itemsInRange(Level level, Class<T> type, AABB box, Operation<List<T>> original) {
        BlockEntity collector = (BlockEntity) (Object) this;
        return new StructureVolume(level, collector.getBlockPos(), box).filter(original.call(level, type, box));
    }
}
