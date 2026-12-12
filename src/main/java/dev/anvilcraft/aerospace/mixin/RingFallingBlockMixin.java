package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.ShipAccelerator;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.anvilcraft.aerospace.physics.AcceleratorImpact;
import dev.anvilcraft.aerospace.physics.AnvilContact;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.api.injection.entity.IEntityExtension;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FallingBlockEntity.class)
abstract class RingFallingBlockMixin implements AcceleratorImpact {
    @Unique
    private static final EntityDataAccessor<Boolean> AEROSPACE_LAUNCHED =
        SynchedEntityData.defineId(FallingBlockEntity.class, EntityDataSerializers.BOOLEAN);
    @Unique
    private @Nullable BlockPos aerospace$impact;
    @Unique
    private @Nullable StructureVolume aerospace$impactSweep;

    @Unique
    private @Nullable Vec3 aerospace$incoming;
    @Unique
    private @Nullable AnvilContact aerospace$contact;
    @Unique
    private boolean aerospace$reported;

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void aerospace$defineLaunch(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(AEROSPACE_LAUNCHED, false);
    }

    @WrapMethod(method = "tick")
    private void aerospace$enterRing(Operation<Void> original) {
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        ShipAccelerator.enter(entity);
        if (!entity.level().isClientSide && entity.getEntityData().get(AEROSPACE_LAUNCHED) && Sable.HELPER.getContaining(entity) != null) {
            entity.getEntityData().set(AEROSPACE_LAUNCHED, false);
        }
        original.call();
    }

    @WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;"
            + "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V")
    )
    private void aerospace$leaveRing(FallingBlockEntity entity, MoverType type, Vec3 movement, Operation<Void> original) {
        Vec3 exit = ShipAccelerator.exitMovement(entity, movement);
        if (exit != null && !entity.level().isClientSide) {
            entity.getEntityData().set(AEROSPACE_LAUNCHED, true);
        }
        original.call(entity, type, exit != null ? exit : movement);
        this.aerospace$impact = null;
        this.aerospace$impactSweep = null;
        if (exit != null) {
            ShipAccelerator.checkExitSupport(entity);
        }
    }

    @Override
    public void aerospace$beginMove(Vec3 velocity) {
        this.aerospace$incoming = velocity;
        this.aerospace$contact = null;
        this.aerospace$reported = false;
    }

    @Override
    public void aerospace$contact(SubLevel ship, LevelReusedVectors sink) {
        if (this.aerospace$incoming == null || this.aerospace$contact != null && this.aerospace$contact.sufficient()) {
            return;
        }
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        var hit = AnvilContact.capture(entity, this.aerospace$incoming, ship, sink);
        if (hit.normalSpeed() > 1.0E-7 && (this.aerospace$contact == null || hit.sufficient())) {
            this.aerospace$contact = hit;
        }
    }

    @Override
    public @Nullable AnvilContact aerospace$getContact() {
        return this.aerospace$contact;
    }

    @Override
    public void aerospace$finishMove(boolean completed) {
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        var contact = this.aerospace$contact;
        try {
            if (completed && contact != null && !this.aerospace$reported && entity.isAlive()
                && !((IEntityExtension) entity).anvilcraft$isDeflected()) {
                NeoForge.EVENT_BUS.post(new AnvilEvent.CollisionBlock(
                    entity.level(), contact.block(), entity, contact.speed(), contact.normalSpeed()
                ));
            }
        } finally {
            this.aerospace$incoming = null;
            this.aerospace$contact = null;
            this.aerospace$impact = null;
            this.aerospace$impactSweep = null;
        }
    }

    @Override
    public void aerospace$recordImpact(Vec3 requested, Vec3 resolved) {
        if (this.aerospace$incoming == null) {
            return;
        }
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        this.aerospace$impact = entity.getEntityData().get(AEROSPACE_LAUNCHED) && !requested.equals(resolved)
            ? ShipAccelerator.impactBlock(entity, requested, resolved) : null;
        this.aerospace$impactSweep = this.aerospace$impact == null ? null : new StructureVolume(
            entity.level(), entity.blockPosition(), entity.getBoundingBox().expandTowards(resolved).inflate(1.0E-5)
        );
    }

    @Override
    public BlockPos aerospace$impactBlock(BlockPos original) {
        this.aerospace$reported = true;
        // 原版方块可能先挡住指向船体的运动，优先保留实际抵达的世界接触。
        if (this.aerospace$contact != null && original.equals(this.aerospace$contact.block())) {
            return original;
        }
        // 若铁砧工艺已定位到实际触及的方块，保留它在同刻多处接触时的命中顺序。
        if (this.aerospace$impact != null && !original.equals(this.aerospace$impact) && this.aerospace$impactSweep != null
            && !this.aerospace$impactSweep.touchesBlock((FallingBlockEntity) (Object) this, original)) {
            return this.aerospace$impact;
        }
        return original;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void aerospace$saveLaunch(CompoundTag tag, CallbackInfo ci) {
        if (((FallingBlockEntity) (Object) this).getEntityData().get(AEROSPACE_LAUNCHED)) {
            tag.putBoolean("aerospace_anvil:launched", true);
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void aerospace$loadLaunch(CompoundTag tag, CallbackInfo ci) {
        ((FallingBlockEntity) (Object) this).getEntityData().set(AEROSPACE_LAUNCHED, tag.getBoolean("aerospace_anvil:launched"));
    }
}
