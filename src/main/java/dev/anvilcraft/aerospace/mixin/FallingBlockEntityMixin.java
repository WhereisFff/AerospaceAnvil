package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.anvilcraft.aerospace.physics.FallingBlockOrientation;
import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.anvilcraft.aerospace.physics.FallingBlockRelease;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FallingBlockEntity.class)
abstract class FallingBlockEntityMixin extends Entity implements FallingBlockOrientation, FallingBlockRelease {
    @Unique
    private static final EntityDataAccessor<Quaternionf> AEROSPACE_ANVIL_ORIENTATION = SynchedEntityData.defineId(
        FallingBlockEntity.class, EntityDataSerializers.QUATERNION
    );

    @Shadow
    public BlockState blockState;

    @Unique
    private long aerospace$releaseTick = Long.MIN_VALUE;

    @Unique
    private Direction aerospace$support = Direction.DOWN;

    @Override
    public Direction aerospace$support() {
        return this.aerospace$support;
    }

    @Override
    public void aerospace$setSupport(Direction direction) {
        this.aerospace$support = direction;
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;below()Lnet/minecraft/core/BlockPos;"))
    private BlockPos aerospace$landingSupport(BlockPos original, @Local(ordinal = 0) BlockPos target) {
        return this.aerospace$support == Direction.DOWN ? original : target.relative(this.aerospace$support);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;onGround()Z"))
    private boolean aerospace$landingCell(
        boolean grounded, @Local(ordinal = 0) LocalRef<BlockPos> target, @Share("outside") LocalBooleanRef outside
    ) {
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        AnvilLanding landing = AnvilLanding.resolve(entity, grounded);
        this.aerospace$support = landing.support();
        if (landing.position() != null) {
            BlockPos cell = landing.position();
            outside.set(!ShipCoordinates.sameFrame(entity.level(), cell, cell.relative(landing.support())));
            target.set(outside.get() ? entity.blockPosition() : cell);
        }
        return landing.grounded();
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;"
        + "canBeReplaced(Lnet/minecraft/world/item/context/BlockPlaceContext;)Z"))
    private boolean aerospace$fitInPlot(boolean replaceable, @Share("outside") LocalBooleanRef outside) {
        // 接触面之外没有本船的放置空间时，让原版按物品掉落规则处理。
        return replaceable && !outside.get();
    }

    protected FallingBlockEntityMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Inject(method = "fall", at = @At("RETURN"))
    private static void aerospace$recordReleaseTick(
        Level level, BlockPos pos, BlockState state, CallbackInfoReturnable<FallingBlockEntity> cir
    ) {
        ((FallingBlockRelease) cir.getReturnValue()).aerospace$recordRelease(pos);
    }

    @Override
    public void aerospace$recordRelease(BlockPos pos) {
        if (Sable.HELPER.getContaining(this.level(), pos) != null) {
            this.aerospace$releaseTick = this.level().getGameTime();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void aerospace$alignFirstTick(CallbackInfo ci) {
        if (this.aerospace$consumeReleaseTick()) {
            ci.cancel();
        }
    }

    @Override
    public boolean aerospace$consumeReleaseTick() {
        long releaseTick = this.aerospace$releaseTick;
        this.aerospace$releaseTick = Long.MIN_VALUE;
        // 方块刻释放时飞艇已完成本刻运动，实体从当前姿态生成后应从下一刻开始积分。
        return releaseTick == this.level().getGameTime();
    }

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void aerospace$defineOrientation(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(AEROSPACE_ANVIL_ORIENTATION, new Quaternionf());
    }

    @Override
    public Quaternionf aerospace$getOrientation() {
        return new Quaternionf(this.entityData.get(AEROSPACE_ANVIL_ORIENTATION));
    }

    @Override
    public void aerospace$setOrientation(Quaternionf orientation) {
        this.entityData.set(AEROSPACE_ANVIL_ORIENTATION, new Quaternionf(orientation).normalize());
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void aerospace$saveOrientation(CompoundTag tag, CallbackInfo ci) {
        Quaternionf orientation = this.aerospace$getOrientation();
        ListTag components = new ListTag();
        components.add(FloatTag.valueOf(orientation.x));
        components.add(FloatTag.valueOf(orientation.y));
        components.add(FloatTag.valueOf(orientation.z));
        components.add(FloatTag.valueOf(orientation.w));
        tag.put("aerospace_anvil:orientation", components);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void aerospace$loadOrientation(CompoundTag tag, CallbackInfo ci) {
        ListTag components = tag.getList("aerospace_anvil:orientation", Tag.TAG_FLOAT);
        if (components.size() == 4) {
            Quaternionf orientation = new Quaternionf(
                components.getFloat(0), components.getFloat(1), components.getFloat(2), components.getFloat(3)
            );
            if (orientation.isFinite() && orientation.lengthSquared() > 1.0E-6f) {
                this.aerospace$setOrientation(orientation);
            }
        }
    }

    @WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;")
    )
    private Vec3 aerospace$applyRelativeDrag(Vec3 velocity, double drag, Operation<Vec3> original) {
        Vec3 air = FallingBlockPhysics.airVelocity((FallingBlockEntity) (Object) this);
        return original.call(velocity.subtract(air), drag).add(air);
    }

    @WrapOperation(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/world/level/block/state/BlockState;I)Z"
        )
    )
    private boolean aerospace$orientLanding(
        Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original
    ) {
        this.blockState = FallingBlockPhysics.stateForPlacement(
            (FallingBlockEntity) (Object) this, Sable.HELPER.getContaining(level, pos)
        );
        this.aerospace$setOrientation(new Quaternionf());
        return original.call(level, pos, this.blockState, flags);
    }
}
