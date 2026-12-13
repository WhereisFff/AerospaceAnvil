package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.anvilcraft.aerospace.physics.FallingBlockOrientation;
import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.anvilcraft.aerospace.physics.FallingBlockRelease;
import dev.dubhe.anvilcraft.entity.FallingGiantAnvilEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FallingGiantAnvilEntity.class, remap = false)
abstract class FallingGiantAnvilMixin {
    @Unique
    private Vec3 aerospace$slide = Vec3.ZERO;

    @ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/entity/FallingGiantAnvilEntity;"
        + "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"), index = 1)
    private Vec3 aerospace$slidePastEdge(Vec3 movement, @Share("incoming") LocalRef<Vec3> incoming) {
        incoming.set(movement);
        Vec3 requested = this.aerospace$slide == Vec3.ZERO ? movement : movement.add(this.aerospace$slide);
        this.aerospace$slide = Vec3.ZERO;
        return requested;
    }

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

    @ModifyExpressionValue(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;containing(DDD)Lnet/minecraft/core/BlockPos;")
    )
    private BlockPos aerospace$landingCenter(BlockPos original) {
        FallingGiantAnvilEntity entity = (FallingGiantAnvilEntity) (Object) this;
        SubLevel ship = Sable.HELPER.getTrackingSubLevel(entity);
        if (ship == null) {
            return original;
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

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/entity/FallingGiantAnvilEntity;"
        + "anvilcraft$getBlockingFacePos(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Lnet/minecraft/core/BlockPos;"))
    private @Nullable BlockPos aerospace$requireSupport(
        @Nullable BlockPos support, @Local(ordinal = 1) LocalBooleanRef landed,
        @Local(ordinal = 0) BlockPos center, @Local Direction direction, @Share("incoming") LocalRef<Vec3> incoming
    ) {
        if (landed.get() && support != null) {
            return support;
        }
        var entity = (FallingGiantAnvilEntity) (Object) this;
        var info = ((EntityMovementExtension) entity).sable$getCollisionInfo();
        if (info == null || info.firstCollisions == null || info.firstCollisions.isEmpty()) {
            return support;
        }
        // 擦过船体也可能触发接地，重力方向的九格没有支撑时仍应下落。
        final boolean caughtEdge = landed.get();
        landed.set(false);
        if (info.firstCollisions.size() != 1) {
            return support;
        }
        var contact = info.firstCollisions.entrySet().iterator().next();
        var hit = contact.getValue();
        if (hit.bouncy()) {
            return support;
        }
        SubLevel ship = contact.getKey();
        if (caughtEdge && ship == Sable.HELPER.getTrackingSubLevel(entity)) {
            // 让卡在坡沿的棱角回到空出的三格宽通道内，下一刻由正常碰撞限制位移。
            Vec3 local = ship.logicalPose().transformPositionInverse(entity.getBoundingBox().getCenter());
            Vec3 offset = center.getCenter().subtract(local).with(direction.getAxis(), 0);
            this.aerospace$slide = ship.logicalPose().transformNormal(offset);
            entity.setDeltaMovement(incoming.get());
        } else if (!entity.verticalCollision && hit.horizontal()) {
            // 擦过斜壁时只消除相对船体朝向壁面的速度，保留沿壁下滑的速度和船速。
            var axis = hit.globalDirection();
            Vec3 normal = new Vec3(axis.x(), axis.y(), axis.z());
            Vec3 local = ship.logicalPose().transformPositionInverse(entity.getBoundingBox().getCenter());
            Vec3 relative = incoming.get().subtract(FallingBlockPhysics.velocityAt(entity.level(), ship, local));
            entity.setDeltaMovement(incoming.get().subtract(normal.scale(Math.min(0, relative.dot(normal)))));
        }
        return support;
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
