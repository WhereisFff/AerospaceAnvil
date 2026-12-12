package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.building.BuildingRodObstructions;
import dev.dubhe.anvilcraft.building.BuildingRodService;
import dev.ryanhcode.sable.Sable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BuildingRodObstructions.class, remap = false)
abstract class BuildingRodObstructionsMixin {
    @WrapOperation(method = "find", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/shapes/Shapes;joinIsNotEmpty(Lnet/minecraft/world/phys/shapes/VoxelShape;"
            + "Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Z"))
    private static boolean aerospace$blocksPlacement(
        VoxelShape shape, VoxelShape other, BooleanOp op, Operation<Boolean> original,
        @Local BuildingRodService.Cell cell, @Local Entity entity
    ) {
        if (Sable.HELPER.getContaining(entity.level(), cell.pos()) == Sable.HELPER.getContaining(entity)) {
            return original.call(shape, other, op);
        }
        return shape.toAabbs().stream().anyMatch(box -> new StructureVolume(entity.level(), cell.pos(), box).intersects(entity));
    }
}
