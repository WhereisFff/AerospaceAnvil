package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.LaserBeam;
import dev.anvilcraft.aerospace.compat.MovingLaser;
import dev.dubhe.anvilcraft.block.LensBlock;
import dev.dubhe.anvilcraft.block.entity.BaseLaserBlockEntity;
import dev.dubhe.anvilcraft.block.entity.LensBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = LensBlockEntity.class, remap = false)
abstract class LensBlockEntityMixin {
    @Shadow
    private Direction emittingDirection;

    @Inject(method = "determineEmissionDirection", at = @At("HEAD"), cancellable = true)
    private void aerospace$receiveBeam(BaseLaserBlockEntity source, CallbackInfoReturnable<Boolean> cir) {
        LensBlockEntity lens = (LensBlockEntity) (Object) this;
        LaserBeam.Hit hit = ((MovingLaser) source).aerospace$getBeam();
        if (hit != null && hit.blocked() && hit.target().equals(lens.getBlockPos())) {
            if (hit.incoming().getAxis() == lens.getBlockState().getValue(LensBlock.AXIS)) {
                this.emittingDirection = hit.incoming();
                cir.setReturnValue(true);
            } else {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "getFacing", at = @At("HEAD"), cancellable = true)
    private void aerospace$projectTarget(CallbackInfoReturnable<Direction> cir) {
        LensBlockEntity lens = (LensBlockEntity) (Object) this;
        Level level = lens.getLevel();
        BlockPos target = lens.getIrradiateBlockPos();
        if (level == null || target == null) {
            return;
        }
        SubLevel source = Sable.HELPER.getContaining(level, lens.getBlockPos());
        SubLevel destination = Sable.HELPER.getContaining(level, target);
        if (source != destination) {
            Vec3 point = destination == null ? target.getCenter() : destination.logicalPose().transformPosition(target.getCenter());
            Vec3 local = source == null ? point : source.logicalPose().transformPositionInverse(point);
            Direction.Axis axis = lens.getBlockState().getValue(LensBlock.AXIS);
            double distance = local.subtract(lens.getBlockPos().getCenter()).get(axis);
            cir.setReturnValue(Direction.fromAxisAndDirection(axis, distance > 0 ? Direction.AxisDirection.POSITIVE
                : Direction.AxisDirection.NEGATIVE));
        }
    }

    @WrapOperation(method = "deliverItem", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/block/entity/BaseLaserBlockEntity;deliverItem("
            + "Ljava/util/List;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;)V", ordinal = 0))
    private void aerospace$returnToSource(
        BaseLaserBlockEntity upstream, List<ItemStack> drops, Direction direction, BlockPos source, Operation<Void> original
    ) {
        LensBlockEntity lens = (LensBlockEntity) (Object) this;
        Level level = lens.getLevel();
        if (level != null && Sable.HELPER.getContaining(level, upstream.getBlockPos())
            != Sable.HELPER.getContaining(level, lens.getBlockPos())) {
            direction = upstream.getLaserDirection();
        }
        original.call(upstream, drops, direction, source);
    }
}
