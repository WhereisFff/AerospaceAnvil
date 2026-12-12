package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.dubhe.anvilcraft.block.BlockDevourerBlock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3d;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = BlockDevourerBlock.class, remap = false)
abstract class BlockDevourerBlockMixin {
    @Inject(method = "devourSingleBlockInternalLogic", at = @At("HEAD"))
    private static void aerospace$beforeRemoval(
        CallbackInfo ci, @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) BlockPos pos,
        @Share("frame") LocalRef<Pose3d> frame
    ) {
        var ship = Sable.HELPER.getContaining(level, pos);
        if (ship != null) {
            // 破坏方块会改变质心并使物理引擎回写姿态，原有掉落物仍须按破坏前的格子归类。
            frame.set(new Pose3d(ship.logicalPose()));
        }
    }

    @WrapOperation(method = "devourSingleBlockInternalLogic", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/block/BlockDevourerBlock;collectItemDrops("
            + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Ljava/util/List;"))
    private static List<ItemStack> aerospace$dropCell(
        ServerLevel level, BlockPos pos, Operation<List<ItemStack>> original, @Share("frame") LocalRef<Pose3d> frame
    ) {
        if (frame.get() == null) {
            return original.call(level, pos);
        }
        AABB world = new BoundingBox3d(new AABB(pos)).transform(frame.get(), new BoundingBox3d()).toMojang();
        List<ItemStack> drops = new ArrayList<>();
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, world)) {
            if (item.isAlive() && Sable.HELPER.getContaining(item) == null
                && BlockPos.containing(frame.get().transformPositionInverse(item.position())).equals(pos)) {
                if (!item.getItem().isEmpty()) {
                    drops.add(item.getItem());
                }
                item.discard();
            }
        }
        return drops;
    }
}
