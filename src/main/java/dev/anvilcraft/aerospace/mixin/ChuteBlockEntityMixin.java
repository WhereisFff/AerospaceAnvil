package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.block.entity.BaseChuteBlockEntity;
import dev.dubhe.anvilcraft.block.entity.SimpleChuteBlockEntity;
import dev.dubhe.anvilcraft.block.entity.SimpleMagneticChuteBlockEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Predicate;

@Mixin(value = {BaseChuteBlockEntity.class, SimpleChuteBlockEntity.class, SimpleMagneticChuteBlockEntity.class}, remap = false)
abstract class ChuteBlockEntityMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private <T extends Entity> List<T> aerospace$portItems(
        Level level, Class<T> type, AABB bounds, Predicate<? super T> filter, Operation<List<T>> original
    ) {
        BlockEntity chute = (BlockEntity) (Object) this;
        return new StructureVolume(level, chute.getBlockPos(), bounds).filter(original.call(level, type, bounds, filter));
    }
}
