package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.block.ChuteBlock;
import dev.dubhe.anvilcraft.block.ChutePlateFit;
import dev.dubhe.anvilcraft.block.entity.ChutePlates;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChuteBlock.class, remap = false)
abstract class ChuteBlockMixin {
    @WrapOperation(method = "pickupItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/shapes/Shapes;joinIsNotEmpty(Lnet/minecraft/world/phys/shapes/VoxelShape;"
            + "Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Z"))
    private static boolean aerospace$contact(
        VoxelShape body, VoxelShape shape, BooleanOp op, Operation<Boolean> original, @Local(argsOnly = true) BlockPos pos,
        @Local(argsOnly = true) Entity item
    ) {
        if (Sable.HELPER.getContaining(item) == Sable.HELPER.getContaining(item.level(), pos)) {
            return original.call(body, shape, op);
        }
        return new StructureVolume(item.level(), item.blockPosition(), item.getBoundingBox().deflate(1.0E-7)).touchesShape(body, pos);
    }

    @WrapOperation(method = "pickupItem", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/block/entity/ChutePlates;intersectsPlate(Lnet/minecraft/world/phys/shapes/VoxelShape;)Z"))
    private static boolean aerospace$plate(
        ChutePlates plates, VoxelShape shape, Operation<Boolean> original, @Local(argsOnly = true) BlockPos pos,
        @Local(argsOnly = true) Entity item
    ) {
        if (Sable.HELPER.getContaining(item) == Sable.HELPER.getContaining(item.level(), pos)) {
            return original.call(plates, shape);
        }
        var volume = new StructureVolume(item.level(), item.blockPosition(), item.getBoundingBox().deflate(1.0E-7));
        return plates.getPlates().stream().anyMatch(face -> volume.touchesShape(ChutePlateFit.UNCUT.panel(face), pos));
    }
}
