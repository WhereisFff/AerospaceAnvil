package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.anvilcraft.aerospace.magnet.MetalAttraction;
import dev.anvilcraft.aerospace.mixin.accessor.MetalItemAccess;
import dev.anvilcraft.aerospace.physics.NeutroniumLoad;
import dev.dubhe.anvilcraft.block.ChuteBlock;
import dev.dubhe.anvilcraft.entity.MagnetizedNodeEntity;
import dev.dubhe.anvilcraft.init.ModDataAttachments;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ItemEntity.class, priority = 1100)
abstract class ItemEntityMixin {
    @Unique
    private @Nullable MetalAttraction aerospace$anchor;
    @Unique
    private boolean aerospace$filled;
    @Unique
    private @Nullable Vec3 aerospace$start;
    @Unique
    private @Nullable BlockPos aerospace$hollow;

    @Unique
    private boolean aerospace$attachedOnShip;

    @Inject(method = "anvilcraft$attachToMagnetizedNode", at = @At("HEAD"), remap = false)
    private void aerospace$attachment(MagnetizedNodeEntity node, CallbackInfo ci) {
        this.aerospace$attachedOnShip = Sable.HELPER.getContaining(node) != null;
        this.aerospace$anchor = null;
    }

    // Sable 在实体移动时会把已进入溜槽的物品推出碰撞体，移动前也要检查一次。
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void aerospace$beforeMove(CallbackInfo ci) {
        final ItemEntity item = (ItemEntity) (Object) this;
        this.aerospace$filled = false;
        this.aerospace$start = null;
        this.aerospace$hollow = null;
        if (item.getItem().is(ModItems.NEUTRONIUM_INGOT)) {
            this.aerospace$anchor = null;
            return;
        }
        if (this.aerospace$anchor != null && !this.aerospace$anchor.follow(item)) {
            this.aerospace$anchor = null;
        }
        if (((MetalItemAccess) item).aerospace$node() == null) {
            this.aerospace$pickup(item);
            if (item.isRemoved()) {
                ci.cancel();
            }
        }
    }

    @Inject(method = "anvilcraft$collectInsideChute", at = @At("TAIL"), remap = false)
    private void aerospace$shipChutes(CallbackInfo ci) {
        this.aerospace$pickup((ItemEntity) (Object) this);
    }

    @Unique
    private void aerospace$pickup(ItemEntity item) {
        if (item.isRemoved() || item.level().isClientSide || item.getItem().is(ModItems.NEUTRONIUM_INGOT)
            || !ShipCoordinates.hasShips(item.level())) {
            return;
        }
        var volume = new StructureVolume(item.level(), item.blockPosition(), item.getBoundingBox());
        for (var pos : volume.blocks(false, block -> ChuteBlock.isChuteBlock(item.level().getBlockState(block)))) {
            var state = item.level().getBlockState(pos);
            if (ChuteBlock.isChuteBlock(state)) {
                ChuteBlock.pickupItem(state, item.level(), pos, item);
                if (item.isRemoved()) {
                    return;
                }
            }
        }
    }

    @WrapMethod(method = "anvilcraft$updateMagnetOutputOrigin", remap = false)
    private void aerospace$magnetOrigin(BlockPos pos, BlockState state, Operation<Void> original) {
        ItemEntity item = (ItemEntity) (Object) this;
        BlockPos hollow = item.level().isClientSide ? null : MetalAttraction.hollow(item.level(), item.position());
        this.aerospace$hollow = hollow;
        if (hollow != null) {
            original.call(hollow, item.level().getBlockState(hollow));
        } else {
            original.call(pos, state);
        }
    }

    @WrapMethod(method = "anvilcraft$fillHollowMagnet", remap = false)
    private boolean aerospace$fillFirst(BlockPos pos, Operation<Boolean> original) {
        if (this.aerospace$filled) {
            return true;
        }
        ItemEntity item = (ItemEntity) (Object) this;
        Vec3 start = this.aerospace$start;
        this.aerospace$start = null;
        if (start != null && ShipCoordinates.hasShips(item.level())) {
            var sweep = new AABB(start, item.position()).inflate(0.5);
            var ships = Sable.HELPER.getAllIntersecting(item.level(), new BoundingBox3d(sweep));
            if (ships.iterator().hasNext()) {
                this.aerospace$filled = MetalAttraction.fillAlongMotion(item, start, ships, block -> original.call(block));
                return this.aerospace$filled;
            }
        }
        this.aerospace$filled = original.call(pos);
        if (!this.aerospace$filled && this.aerospace$hollow != null) {
            this.aerospace$filled = original.call(this.aerospace$hollow);
            this.aerospace$hollow = null;
        }
        return this.aerospace$filled;
    }

    @Inject(method = "anvilcraft$magnetAttraction", at = @At("HEAD"), cancellable = true, remap = false)
    private void aerospace$combineAttraction(CallbackInfoReturnable<Vec3> cir) {
        if (MetalAttraction.nearShip((ItemEntity) (Object) this)) {
            cir.setReturnValue(Vec3.ZERO);
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"), cancellable = true)
    private void aerospace$magneticForces(CallbackInfo ci) {
        ItemEntity item = (ItemEntity) (Object) this;
        // 等铁砧工艺把节点物品送到新锚点后再检查溜槽，避免按上一刻的世界位置拾取。
        if (((MetalItemAccess) item).aerospace$node() != null) {
            this.aerospace$pickup(item);
            if (item.isRemoved()) {
                ci.cancel();
            }
            return;
        }
        if (!item.level().isClientSide && !this.aerospace$filled && item.getItem().getDescriptionId().contains("ingot")) {
            this.aerospace$start = item.position();
        }
        this.aerospace$anchor = this.aerospace$filled ? null : MetalAttraction.attract(item);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void aerospace$afterMove(CallbackInfo ci) {
        ItemEntity item = (ItemEntity) (Object) this;
        if (item.isRemoved()) {
            return;
        }
        if (this.aerospace$anchor != null) {
            this.aerospace$anchor.follow(item);
        }
        if (this.aerospace$start != null && !this.aerospace$filled) {
            ((MetalItemAccess) item).aerospace$fillMagnet(item.blockPosition());
        }
        var ship = NeutroniumLoad.support(item);
        if (ship != null) {
            ((NeutroniumLoad) ship.getMassTracker()).aerospace$track(item);
        }
    }

    @WrapOperation(method = {"anvilcraft$attachToMagnetizedNode", "anvilcraft$magnetizedItemPosition"}, remap = false,
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/entity/MagnetizedNodeEntity;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aerospace$nodePosition(MagnetizedNodeEntity node, Operation<Vec3> original) {
        return ShipCoordinates.position(node, Sable.HELPER.getContaining((ItemEntity) (Object) this), original.call(node));
    }

    @WrapOperation(method = "anvilcraft$magnetizedItemPosition", remap = false, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/AABB;intersects(Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean aerospace$stillAttached(
        AABB area, AABB box, Operation<Boolean> original, @Local MagnetizedNodeEntity node
    ) {
        ItemEntity item = (ItemEntity) (Object) this;
        if (!this.aerospace$attachedOnShip && Sable.HELPER.getContaining(node) == null) {
            return original.call(area, box);
        }
        // 船体移动或拆船对齐网格后，仍在上次同步位置的物品跟随节点。已被移走的物品按实际范围检查。
        return item.position().equals(item.getExistingDataOrNull(ModDataAttachments.MAGNETIZED_ITEM_POSITION))
            || new StructureVolume(item.level(), node.blockPos, area).intersects(item);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/item/ItemEntity;move("
            + "Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
    private void aerospace$holdPosition(ItemEntity item, MoverType type, Vec3 motion, Operation<Void> original) {
        var node = ((MetalItemAccess) item).aerospace$node();
        // 节点已经把物品送至本刻的世界位置，Sable 碰撞跟随会再次叠加本刻船体位移。
        if (node != null && !node.isRemoved() && Sable.HELPER.getContaining(node) != null
            && item.position().equals(item.getExistingDataOrNull(ModDataAttachments.MAGNETIZED_ITEM_POSITION))) {
            item.setDeltaMovement(Vec3.ZERO);
            return;
        }
        original.call(item, type, motion);
    }
}
