package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.anvilcraft.aerospace.compat.LaserBeam;
import dev.anvilcraft.aerospace.compat.MovingLaser;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.api.laser.ILaserComponentOwner;
import dev.dubhe.anvilcraft.api.laser.LaserComponentMap;
import dev.dubhe.anvilcraft.api.laser.LaserDamageBehavior;
import dev.dubhe.anvilcraft.api.laser.LaserTypeComponent;
import dev.dubhe.anvilcraft.block.entity.BaseLaserBlockEntity;
import dev.dubhe.anvilcraft.block.entity.CelestialForgingAnvilLaserInterfaceBlockEntity;
import dev.dubhe.anvilcraft.block.entity.CelestialForgingAnvilPortalBlockEntity;
import dev.dubhe.anvilcraft.block.entity.CreativeLaserBlockEntity;
import dev.dubhe.anvilcraft.block.multipart.FlexibleMultiPartBlock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = BaseLaserBlockEntity.class, remap = false)
abstract class BaseLaserBlockEntityMixin extends BlockEntity implements MovingLaser {
    @Unique
    private static final String AEROSPACE_TARGET = "aerospace_anvil:beam_target";
    @Unique
    private static final String AEROSPACE_STRENGTH = "aerospace_anvil:beam_strength";
    @Unique
    private static final String AEROSPACE_GAMMA = "aerospace_anvil:beam_gamma";
    @Shadow
    protected int maxTransmissionDistance;
    @Shadow
    protected @Nullable BaseLaserBlockEntity irradiatedLaserTarget;
    @Unique
    private LaserBeam.@Nullable Hit aerospace$beam;

    protected BaseLaserBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        BaseLaserBlockEntity laser = (BaseLaserBlockEntity) (Object) this;
        BlockPos target = laser.getIrradiateBlockPos();
        if (this.level != null && target != null && laser.getLaserLevel() > 0
            && Sable.HELPER.getContaining(this.level, this.worldPosition) != null) {
            // Sable 的初次船区块同步会发送方块实体标签，但不触发上游的普通区块追踪事件。
            tag.putLong(AEROSPACE_TARGET, target.asLong());
            tag.putInt(AEROSPACE_STRENGTH, laser.getLaserLevel());
            tag.putBoolean(AEROSPACE_GAMMA, laser.isEmittingGamma());
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (tag.contains(AEROSPACE_TARGET, Tag.TAG_LONG)) {
            BaseLaserBlockEntity laser = (BaseLaserBlockEntity) (Object) this;
            int strength = tag.getInt(AEROSPACE_STRENGTH);
            boolean gamma = tag.getBoolean(AEROSPACE_GAMMA);
            BlockPos target = BlockPos.of(tag.getLong(AEROSPACE_TARGET));
            laser.clientUpdateComponents(strength, gamma);
            switch (laser) {
                case CelestialForgingAnvilLaserInterfaceBlockEntity port when gamma -> port.clientUpdateGamma(target, strength);
                case CelestialForgingAnvilPortalBlockEntity gate when gamma -> gate.clientUpdateGamma(target, strength);
                case CreativeLaserBlockEntity creative when gamma -> creative.clientUpdateGamma(target, strength);
                default -> laser.clientUpdate(target, strength);
            }
        }
    }

    @Override
    public LaserBeam.@Nullable Hit aerospace$getBeam() {
        return this.aerospace$beam;
    }

    @WrapOperation(
        method = "emitLaserComponents",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/block/entity/BaseLaserBlockEntity;getIrradiateBlockPos("
            + "ILnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;")
    )
    private BlockPos aerospace$traceBeam(
        BaseLaserBlockEntity source, int length, Direction direction, BlockPos origin, Operation<BlockPos> original,
        @Share("miss") LocalBooleanRef previousMiss
    ) {
        Level level = source.getLevel();
        LaserBeam.Hit previous = this.aerospace$beam;
        previousMiss.set(previous != null && !previous.blocked());
        this.aerospace$beam = level == null ? null
            : LaserBeam.trace(level, origin, direction, length, source.isEmittingGamma(), -1, null);
        LaserBeam.Hit hit = this.aerospace$beam;
        // 同一接收器可以原地转向。强制重新检查入射面，即使方块实体和存储坐标都没变。
        if ((previous == null ? direction : previous.incoming()) != (hit == null ? direction : hit.incoming())
            && this.irradiatedLaserTarget != null) {
            this.irradiatedLaserTarget.onCancelingIrradiation(source);
            this.irradiatedLaserTarget = null;
        }
        return hit == null ? original.call(source, length, direction, origin) : hit.target();
    }

    @ModifyArg(method = "emitLaserComponents", at = @At(value = "INVOKE", target = "Ljava/util/Set;contains(Ljava/lang/Object;)Z"))
    private Object aerospace$incomingFace(Object direction) {
        return this.aerospace$beam == null ? direction : this.aerospace$beam.incoming();
    }

    @Inject(method = "clientUpdateComponents", at = @At("RETURN"))
    private void aerospace$syncLength(int strength, boolean gamma, CallbackInfo ci) {
        BaseLaserBlockEntity laser = (BaseLaserBlockEntity) (Object) this;
        laser.setLaserMaxLength(this.maxTransmissionDistance);
        new LaserTypeComponent(gamma).onEmitPre(laser);
    }

    @WrapOperation(method = "emitLaserComponents", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)"
            + "Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private @Nullable BlockEntity aerospace$receiver(Level level, BlockPos pos, Operation<BlockEntity> original) {
        return this.aerospace$beam != null && !this.aerospace$beam.blocked() ? null : original.call(level, pos);
    }

    @WrapOperation(method = "emitLaserComponents", at = @At(value = "INVOKE", ordinal = 1,
        target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)"
            + "Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private @Nullable BlockEntity aerospace$previousReceiver(
        Level level, BlockPos pos, Operation<BlockEntity> original, @Share("miss") LocalBooleanRef previousMiss
    ) {
        return previousMiss.get() || !level.hasChunkAt(pos) ? null : original.call(level, pos);
    }

    @WrapOperation(method = "emitLaserComponents", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/api/laser/LaserComponentMap;onHitBlock("
            + "Ldev/dubhe/anvilcraft/api/laser/ILaserComponentOwner;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
    private void aerospace$applyBeam(
        LaserComponentMap components, ILaserComponentOwner source, Level level, BlockPos target, Operation<Void> original
    ) {
        if (this.aerospace$beam == null || this.aerospace$beam.blocked()) {
            original.call(components, source, level, target);
            return;
        }
        // 未命中时的终点仅供显示，可能恰好位于另一艘船的存储区。
        for (var component : components.allComponents()) {
            if (component instanceof LaserDamageBehavior damage) {
                damage.onHitBlock(source, level, target);
            } else {
                component.onEmissionStopped(source);
            }
        }
    }

    @Inject(method = "deliverItem", at = @At("HEAD"), cancellable = true)
    private void aerospace$outputEdge(List<ItemStack> drops, Direction direction, BlockPos source, CallbackInfo ci) {
        Level level = this.getLevel();
        if (level == null) {
            return;
        }
        SubLevel ship = Sable.HELPER.getContaining(this);
        if (ship == null) {
            return;
        }
        Direction back = ((BaseLaserBlockEntity) (Object) this).getFacing().getOpposite();
        int distance = this.getBlockState().getBlock() instanceof FlexibleMultiPartBlock<?, ?, ?> ? 2 : 1;
        BlockPos port = this.getBlockPos().relative(back, distance);
        if (Sable.HELPER.getContaining(level, port) == ship && level.hasChunkAt(port)) {
            return;
        }
        // 输出面超出存储区时不能访问相邻船上的容器或激光器。
        Vec3 local = this.getBlockPos().relative(direction.getOpposite(), distance).getCenter();
        Vec3 point = ship.logicalPose().transformPosition(local);
        for (ItemStack stack : drops) {
            if (!stack.isEmpty()) {
                var item = new ItemEntity(level, point.x, point.y, point.z, stack);
                item.setDeltaMovement(ShipCoordinates.worldVelocity(ship, local, item.getDeltaMovement()));
                level.addFreshEntity(item);
            }
        }
        ci.cancel();
    }
}
