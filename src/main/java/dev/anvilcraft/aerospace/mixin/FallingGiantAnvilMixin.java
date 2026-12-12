package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.anvilcraft.aerospace.physics.FallingBlockOrientation;
import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.anvilcraft.aerospace.physics.FallingBlockRelease;
import dev.dubhe.anvilcraft.entity.FallingGiantAnvilEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FallingGiantAnvilEntity.class, remap = false)
abstract class FallingGiantAnvilMixin {
    @Inject(method = "fall", at = @At("RETURN"))
    private static void aerospace$recordRelease(
        Level level, BlockPos pos, BlockState state, boolean updateBlock, CallbackInfoReturnable<FallingGiantAnvilEntity> cir
    ) {
        ((FallingBlockRelease) cir.getReturnValue()).aerospace$recordRelease(pos);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void aerospace$alignRelease(CallbackInfo ci) {
        if (((FallingBlockRelease) this).aerospace$consumeReleaseTick()) {
            ci.cancel();
        }
    }

    @WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;containing(DDD)Lnet/minecraft/core/BlockPos;")
    )
    private BlockPos aerospace$landingCenter(double x, double y, double z, Operation<BlockPos> original) {
        FallingGiantAnvilEntity entity = (FallingGiantAnvilEntity) (Object) this;
        SubLevel ship = Sable.HELPER.getTrackingSubLevel(entity);
        if (ship == null) {
            return original.call(x, y, z);
        }
        // 多方块结构的中层中心格由碰撞箱中心确定，船倾转后实体世界竖轴不等于局部竖轴。
        return BlockPos.containing(ship.logicalPose().transformPositionInverse(entity.getBoundingBox().getCenter()));
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/entity/FallingGiantAnvilEntity;"
        + "anvilcraft$hasBlockCollision(Lnet/minecraft/core/Direction;)Z"))
    private boolean aerospace$localSupport(
        boolean landed, @Local(ordinal = 0) LocalRef<Vec3> gravity, @Local LocalRef<Direction> direction,
        @Share("worldDirection") LocalRef<Direction> worldDirection
    ) {
        FallingGiantAnvilEntity entity = (FallingGiantAnvilEntity) (Object) this;
        SubLevel ship = Sable.HELPER.getTrackingSubLevel(entity);
        if (landed && ship != null) {
            worldDirection.set(direction.get());
            Vec3 force = ship.logicalPose().transformNormalInverse(gravity.get());
            gravity.set(force);
            Vec3 normal = force.lengthSqr() < 1.0E-5
                ? ship.logicalPose().transformNormalInverse(Vec3.atLowerCornerOf(direction.get().getNormal())) : force;
            direction.set(Direction.getNearest(normal.x, normal.y, normal.z));
        }
        ((FallingBlockOrientation) entity).aerospace$setSupport(landed && ship != null ? direction.get() : Direction.DOWN);
        return landed;
    }

    @ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/entity/FallingGiantAnvilEntity;"
        + "anvilcraft$reflectVelocity(Lnet/minecraft/core/Direction;)V"))
    private Direction aerospace$worldVelocityAxis(Direction local, @Share("worldDirection") LocalRef<Direction> worldDirection) {
        // 放置与摩擦查询使用局部重力，实体仍保存世界速度。
        return worldDirection.get() != null ? worldDirection.get() : local;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;lengthSqr()D", ordinal = 1))
    private double aerospace$deckSpeed(Vec3 motion, Operation<Double> original) {
        FallingGiantAnvilEntity entity = (FallingGiantAnvilEntity) (Object) this;
        SubLevel ship = Sable.HELPER.getTrackingSubLevel(entity);
        if (ship != null) {
            // 倾斜甲板的静摩擦判定需要铁砧相对于接触结构的运动速度。
            Vec3 local = ship.logicalPose().transformPositionInverse(entity.getBoundingBox().getCenter());
            motion = motion.subtract(FallingBlockPhysics.velocityAt(entity.level(), ship, local));
        }
        return original.call(motion);
    }

    @WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;")
    )
    private Vec3 aerospace$relativeDrag(Vec3 motion, double drag, Operation<Vec3> original) {
        Vec3 air = FallingBlockPhysics.airVelocity((FallingGiantAnvilEntity) (Object) this);
        return original.call(motion.subtract(air), drag).add(air);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/state/BlockState;canSurvive("
            + "Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean aerospace$fitsInShip(boolean fits, @Local(ordinal = 0) BlockPos center) {
        var entity = (FallingGiantAnvilEntity) (Object) this;
        SubLevel ship = Sable.HELPER.getTrackingSubLevel(entity);
        if (!fits || ship == null) {
            return fits;
        }
        BlockPos base = center.relative(AnvilLanding.support(entity), 2);
        return Sable.HELPER.getContaining(entity.level(), center.offset(-1, -1, -1)) == ship
            && Sable.HELPER.getContaining(entity.level(), center.offset(1, 1, 1)) == ship
            && Sable.HELPER.getContaining(entity.level(), base) == ship;
    }
}
