package dev.anvilcraft.aerospace.mixin;

import dev.anvilcraft.aerospace.physics.AnvilRenderPath;
import dev.anvilcraft.aerospace.physics.FallingAnvilPosition;
import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Mixin(FallingBlockEntity.class)
abstract class FallingAnvilPositionMixin extends Entity implements FallingAnvilPosition {
    @Unique
    private static final EntityDataAccessor<Optional<UUID>> AEROSPACE_SHIP = SynchedEntityData.defineId(
        FallingBlockEntity.class, EntityDataSerializers.OPTIONAL_UUID
    );
    @Unique
    private static final EntityDataAccessor<Vector3f> AEROSPACE_OFFSET = SynchedEntityData.defineId(
        FallingBlockEntity.class, EntityDataSerializers.VECTOR3
    );
    @Unique
    private static final EntityDataAccessor<Boolean> AEROSPACE_IN_PLOT = SynchedEntityData.defineId(
        FallingBlockEntity.class, EntityDataSerializers.BOOLEAN
    );
    @Unique
    private static final EntityDataAccessor<Optional<BlockPos>> AEROSPACE_LAST_TURN = SynchedEntityData.defineId(
        FallingBlockEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS
    );
    @Unique
    private @Nullable AnvilRenderPath aerospace$ringPath;
    @Unique
    private static final EntityDataAccessor<CompoundTag> AEROSPACE_EXIT_MOTION = SynchedEntityData.defineId(
        FallingBlockEntity.class, EntityDataSerializers.COMPOUND_TAG
    );
    @Unique
    private boolean aerospace$applyExitMotion;
    @Unique
    private boolean aerospace$receivedInPlot;
    @Unique
    private @Nullable SubLevel aerospace$sampleFrame;
    @Unique
    private Vec3 aerospace$previous = Vec3.ZERO;
    @Unique
    private Vec3 aerospace$current = Vec3.ZERO;

    protected FallingAnvilPositionMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void aerospace$defineFrame(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(AEROSPACE_SHIP, Optional.empty());
        builder.define(AEROSPACE_OFFSET, new Vector3f());
        builder.define(AEROSPACE_IN_PLOT, false);
        builder.define(AEROSPACE_LAST_TURN, Optional.empty());
        builder.define(AEROSPACE_EXIT_MOTION, new CompoundTag());
    }

    @Override
    public void aerospace$recordTurn(SubLevel ship, BlockPos ring) {
        this.aerospace$recordPosition(ship);
        this.entityData.set(AEROSPACE_LAST_TURN, Optional.of(ring.immutable()));
    }

    @Override
    public void aerospace$recordPosition(SubLevel ship) {
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        if (this.level().isClientSide || !FallingBlockPhysics.isSingleAnvil(entity)) {
            return;
        }
        boolean inPlot = Sable.HELPER.getContaining(this) == ship;
        Vec3 local = inPlot ? this.position() : ship.logicalPose().transformPositionInverse(this.position());
        // 存储区可位于两千万格以外，先减去整数原点才可用 float 表示格内偏移。
        Vec3 offset = local.subtract(Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock()));
        this.entityData.set(AEROSPACE_OFFSET, offset.toVector3f());
        this.entityData.set(AEROSPACE_SHIP, Optional.of(ship.getUniqueId()));
        this.entityData.set(AEROSPACE_IN_PLOT, inPlot);
        if (!inPlot) {
            this.entityData.set(AEROSPACE_LAST_TURN, Optional.empty());
        }
        this.aerospace$clearExitMotion();
    }

    @Unique
    private void aerospace$clearExitMotion() {
        if (!this.entityData.get(AEROSPACE_EXIT_MOTION).isEmpty()) {
            this.entityData.set(AEROSPACE_EXIT_MOTION, new CompoundTag());
        }
    }

    @Override
    public @Nullable SubLevel aerospace$getPositionFrame() {
        Optional<UUID> id = this.entityData.get(AEROSPACE_SHIP);
        if (id.isEmpty()) {
            return null;
        }
        var container = SubLevelContainer.getContainer(this.level());
        return container == null ? null : container.getSubLevel(id.get());
    }

    @Unique
    private Vec3 aerospace$latestPosition(SubLevel ship) {
        return Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock()).add(new Vec3(this.entityData.get(AEROSPACE_OFFSET)));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (accessor == AEROSPACE_EXIT_MOTION && this.level().isClientSide) {
            this.aerospace$applyExitMotion = !this.entityData.get(AEROSPACE_EXIT_MOTION).isEmpty();
        }
    }

    @Override
    public void onSyncedDataUpdated(List<SynchedEntityData.DataValue<?>> values) {
        super.onSyncedDataUpdated(values);
        SubLevel ship = this.aerospace$getPositionFrame();
        boolean inPlot = ship != null && this.entityData.get(AEROSPACE_IN_PLOT);
        if (!inPlot) {
            this.aerospace$ringPath = null;
        }
        if (ship != null) {
            Vec3 local = this.aerospace$latestPosition(ship);
            if (inPlot) {
                BlockPos turn = this.entityData.get(AEROSPACE_LAST_TURN).orElse(null);
                if (this.aerospace$ringPath == null || !this.aerospace$ringPath.belongsTo(ship)) {
                    this.aerospace$ringPath = new AnvilRenderPath(ship, local, turn);
                } else {
                    this.aerospace$ringPath.receive(local, turn, this.getBbHeight() / 2d);
                }
            }
            // 服务端可能已完成一次偏转，客户端的实体索引和视锥裁剪需要立即使用新位置。
            this.setPos(inPlot ? local : ship.logicalPose().transformPosition(local));
        }
        if (this.aerospace$receivedInPlot != inPlot) {
            this.aerospace$receivedInPlot = inPlot;
            this.setOldPosAndRot();
        }
    }

    @Override
    public Vec3 aerospace$getLocalPosition(SubLevel ship, float partialTick) {
        if (this.aerospace$ringPath != null && this.aerospace$ringPath.belongsTo(ship)) {
            return this.aerospace$ringPath.position(partialTick);
        }
        return ship == this.aerospace$sampleFrame ? this.aerospace$previous.lerp(this.aerospace$current, partialTick)
            : this.aerospace$latestPosition(ship);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void aerospace$applyShipPosition(CallbackInfo ci) {
        if (this.aerospace$applyClientPosition()) {
            ci.cancel();
        }
    }

    @Override
    public boolean aerospace$applyClientPosition() {
        if (!this.level().isClientSide) {
            return false;
        }
        SubLevel ship = this.aerospace$getPositionFrame();
        if (ship == null) {
            this.aerospace$sampleFrame = null;
            if (this.aerospace$applyExitMotion) {
                this.aerospace$applyExitMotion = false;
                CompoundTag motion = this.entityData.get(AEROSPACE_EXIT_MOTION);
                this.setDeltaMovement(motion.getDouble("x"), motion.getDouble("y"), motion.getDouble("z"));
            }
            return false;
        }
        Vec3 next = this.aerospace$latestPosition(ship);
        this.aerospace$previous = ship == this.aerospace$sampleFrame ? this.aerospace$current : next;
        this.aerospace$current = next;
        this.aerospace$sampleFrame = ship;
        boolean inPlot = this.entityData.get(AEROSPACE_IN_PLOT);
        if (inPlot && this.aerospace$ringPath != null) {
            this.aerospace$ringPath.tick();
        }
        Vec3 previous = inPlot ? this.aerospace$previous : ship.lastPose().transformPosition(this.aerospace$previous);
        Vec3 current = inPlot ? next : ship.logicalPose().transformPosition(next);
        this.setPos(current);
        this.xOld = previous.x;
        this.yOld = previous.y;
        this.zOld = previous.z;
        this.setDeltaMovement(current.subtract(previous));
        // 船姿态经过快照插值，按服务端世界坐标预测会提前碰到客户端显示的舱壁。
        return true;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void aerospace$syncShipPosition(CallbackInfo ci) {
        this.aerospace$syncPosition();
    }

    @Override
    public void aerospace$syncPosition() {
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        if (this.level().isClientSide || !this.isAlive() || !FallingBlockPhysics.isSingleAnvil(entity)) {
            return;
        }
        SubLevel plot = Sable.HELPER.getContaining(this);
        if (plot != null) {
            this.aerospace$recordPosition(plot);
            return;
        }
        Vec3 center = this.getBoundingBox().getCenter();
        SubLevel ship = this.aerospace$getPositionFrame();
        if (ship != null && ship.boundingBox().contains(center.x, center.y, center.z)) {
            this.aerospace$recordPosition(ship);
            return;
        }
        for (SubLevel candidate : Sable.HELPER.getAllIntersecting(this.level(), new BoundingBox3d(this.getBoundingBox()))) {
            if (!candidate.isRemoved() && candidate.boundingBox().contains(center.x, center.y, center.z)) {
                this.aerospace$recordPosition(candidate);
                return;
            }
        }
        Vec3 motion = this.getDeltaMovement();
        // 原版速度包把每轴截到 3.9 格/刻，离开参考系时同时交付真实速度，超限期间持续校正。
        if (this.entityData.get(AEROSPACE_SHIP).isPresent() || !this.entityData.get(AEROSPACE_EXIT_MOTION).isEmpty()
            && Math.max(Math.abs(motion.x), Math.max(Math.abs(motion.y), Math.abs(motion.z))) > 3.9) {
            CompoundTag tag = new CompoundTag();
            tag.putDouble("x", motion.x);
            tag.putDouble("y", motion.y);
            tag.putDouble("z", motion.z);
            this.entityData.set(AEROSPACE_EXIT_MOTION, tag);
        } else {
            this.aerospace$clearExitMotion();
        }
        this.entityData.set(AEROSPACE_IN_PLOT, false);
        this.entityData.set(AEROSPACE_SHIP, Optional.empty());
    }
}
